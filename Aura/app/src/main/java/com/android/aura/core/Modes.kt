/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.core

import com.android.aura.core.Bands.UNITS_PER_DB
import kotlin.math.roundToInt

/**
 * A sound mode. The built-in ones have no name here, the UI has their translations.
 */
data class Mode(
    val id: String,
    val tuning: Tuning,
    val name: String? = null,
) {
    val isCustom get() = name != null

    companion object {
        const val DYNAMIC = "dynamic"
        const val MUSIC = "music"
        const val MOVIE = "movie"
        const val GAME = "game"
        const val VOICE = "voice"
        const val NIGHT = "night"

        /**
         * dax-default.xml only has dynamic, movie, music, custom and some travel profiles, so
         * game, voice and night are made here out of those.
         */
        val BUILT_IN = listOf(
            Mode(DYNAMIC, Tuning(base = Tuning.BASE_DYNAMIC, deepBass = true)),
            Mode(MUSIC, Tuning(base = Tuning.BASE_MUSIC, deepBass = true, bass = 10, treble = 10)),
            Mode(
                MOVIE,
                Tuning(
                    base = Tuning.BASE_MOVIE,
                    deepBass = true,
                    surround = true,
                    dialogue = 4,
                    character = Character.BALANCED,
                ),
            ),
            Mode(
                GAME,
                Tuning(
                    base = Tuning.BASE_MOVIE,
                    surround = true,
                    width = 48,
                    // Footsteps are in the upper mids, explosions would cover them
                    bass = -15,
                    vocal = 20,
                    treble = 25,
                    character = Character.DETAILED,
                ),
            ),
            Mode(
                VOICE,
                Tuning(
                    base = Tuning.BASE_CUSTOM,
                    bass = -30,
                    vocal = 45,
                    dialogue = 9,
                    leveler = true,
                ),
            ),
            Mode(
                NIGHT,
                Tuning(
                    base = Tuning.BASE_CUSTOM,
                    bass = -45,
                    vocal = 15,
                    treble = -15,
                    dialogue = 6,
                    leveler = true,
                    character = Character.WARM,
                ),
            ),
        )
        val DEFAULT = BUILT_IN.first()

        fun builtIn(id: String): Mode? = BUILT_IN.find { it.id == id }
    }
}

/**
 * Starting points for the equalizer.
 */
enum class EqualizerPreset(private vararg val points: Pair<Double, Double>) {
    FLAT(1000.0 to 0.0),
    PUNCH(47.0 to 5.0, 141.0 to 4.0, 328.0 to 0.0, 1000.0 to -1.0, 5000.0 to 1.0, 19688.0 to 2.0),
    LOUDNESS(47.0 to 6.0, 234.0 to 1.5, 1000.0 to -1.5, 4688.0 to 1.0, 9000.0 to 4.0, 19688.0 to 5.0),
    CLEAR(47.0 to -1.0, 328.0 to -2.0, 1000.0 to 0.0, 3000.0 to 2.5, 9000.0 to 4.0, 19688.0 to 3.0),
    VOCAL(47.0 to -4.0, 234.0 to -1.5, 844.0 to 2.0, 2250.0 to 4.0, 5813.0 to 1.0, 19688.0 to -1.0),
    WARM(47.0 to 3.0, 234.0 to 3.0, 1000.0 to 1.0, 4688.0 to -1.5, 19688.0 to -3.0),
    ROCK(47.0 to 4.0, 234.0 to 1.5, 656.0 to -2.0, 2250.0 to 1.0, 5813.0 to 3.5, 19688.0 to 4.0),
    ELECTRONIC(47.0 to 6.0, 141.0 to 4.5, 656.0 to -1.0, 2250.0 to 0.5, 9000.0 to 4.0, 19688.0 to 4.5),
    ACOUSTIC(47.0 to 1.5, 234.0 to 2.0, 1000.0 to 0.5, 3000.0 to 1.5, 7125.0 to 2.5, 19688.0 to 1.0);

    val gains: List<Int> by lazy { Bands.fromPoints(points.toList()) }

    companion object {
        fun matching(gains: List<Int>): EqualizerPreset? = entries.find { it.gains == gains }
    }
}

/**
 * Headphone corrections of the AutoEq project (MIT, github.com/jaakkopasanen/AutoEq).
 */
object AutoEq {
    const val ROOT = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"
    const val INDEX = "$ROOT/INDEX.md"

    data class Entry(val name: String, val source: String, private val path: String) {
        /** The path is URL encoded in the index already. */
        val url get() = "$ROOT/$path/${path.substringAfterLast('/')}%20GraphicEQ.txt"
    }

    // The name and the path can both have parentheses in them
    private val LINE = Regex("""^- \[(.+)]\(\./(.+)\) by (.+)$""")

    fun parseIndex(text: String): List<Entry> = text.lineSequence().mapNotNull { line ->
        LINE.find(line.trim())?.destructured?.let { (name, path, source) ->
            Entry(name, source, path)
        }
        // The screen crashes on the same one twice
    }.distinctBy { it.url }.toList()

    fun search(entries: List<Entry>, query: String, limit: Int = 60): List<Entry> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return listOf()
        return entries.asSequence()
            .filter { entry -> entry.name.lowercase().let { name -> words.all { it in name } } }
            .sortedWith(
                compareBy(
                    { !it.name.lowercase().startsWith(words.first()) },
                    { it.name.length },
                    { it.name },
                )
            )
            .take(limit)
            .toList()
    }

    /**
     * Gains from "GraphicEQ: 20 -0.2; 21 -0.2; ...", or null if it isn't one.
     */
    fun parseGains(text: String): List<Int>? {
        val points = text.substringAfter("GraphicEQ:", "").split(';').mapNotNull { point ->
            val parts = point.trim().split(' ').mapNotNull { it.toDoubleOrNull() }
            if (parts.size == 2 && parts[0] > 0) parts[0] to parts[1] else null
        }.sortedBy { it.first }
        if (points.size < 10) return null

        // The file has a preamp in it that makes every band a cut. Center it, or it would only
        // sound quieter
        val bands = Bands.FREQUENCIES.map { frequency ->
            points.minBy { kotlin.math.abs(it.first - frequency) }.second
        }
        val average = bands.average()
        return Bands.fromPoints(points.map { (hz, db) -> hz to db - average })
    }
}

/**
 * "+3.5 dB"
 */
fun formatDb(gain: Int): String {
    val tenths = (gain * 10f / UNITS_PER_DB).roundToInt()
    val sign = if (tenths > 0) "+" else if (tenths < 0) "−" else ""
    return "$sign${kotlin.math.abs(tenths) / 10}.${kotlin.math.abs(tenths) % 10} dB"
}

fun formatHz(hz: Int): String = when {
    hz < 1000 -> "$hz"
    else -> "${((hz / 100f).roundToInt() / 10f).toString().removeSuffix(".0")}k"
}
