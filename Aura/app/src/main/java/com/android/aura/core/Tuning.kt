/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.core

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * The graphic equalizer of the Dolby engine: 20 bands, gains in 1/16 dB.
 */
object Bands {
    /** The band centers of dax-default.xml, in Hz. */
    val FREQUENCIES = listOf(
        47, 141, 234, 328, 469, 656, 844, 1031, 1313, 1688,
        2250, 3000, 3750, 4688, 5813, 7125, 9000, 11250, 13875, 19688,
    )
    val COUNT = FREQUENCIES.size
    const val UNITS_PER_DB = 16

    /** ±10 dB */
    const val MAX = 10 * UNITS_PER_DB

    val FLAT: List<Int> = List(COUNT) { 0 }

    /** The bands shown in the simple equalizer. The others are filled in between them. */
    val SIMPLE = listOf(0, 1, 3, 5, 7, 9, 11, 13, 16, 19)

    fun toDb(gain: Int): Float = gain.toFloat() / UNITS_PER_DB

    /**
     * Sets a band. In the simple equalizer the hidden neighbours follow it, the visible ones
     * stay where they are.
     */
    fun set(gains: List<Int>, band: Int, gain: Int, simple: Boolean): List<Int> {
        val result = gains.toMutableList()
        result[band] = gain.coerceIn(-MAX, MAX)
        if (simple) {
            val at = SIMPLE.indexOf(band)
            require(at >= 0) { "Band $band isn't in the simple equalizer" }
            if (at > 0) fillBetween(result, SIMPLE[at - 1], band)
            if (at < SIMPLE.lastIndex) fillBetween(result, band, SIMPLE[at + 1])
        }
        return result
    }

    private fun fillBetween(gains: MutableList<Int>, from: Int, to: Int) {
        for (i in from + 1 until to) {
            gains[i] = interpolate(
                ln(FREQUENCIES[from].toDouble()), gains[from].toDouble(),
                ln(FREQUENCIES[to].toDouble()), gains[to].toDouble(),
                ln(FREQUENCIES[i].toDouble()),
            ).roundToInt()
        }
    }

    /**
     * Gains for all bands from (Hz, dB) points sorted by frequency.
     */
    fun fromPoints(points: List<Pair<Double, Double>>): List<Int> {
        require(points.isNotEmpty())
        return FREQUENCIES.map { frequency ->
            val next = points.indexOfFirst { it.first >= frequency }
            val db = when (next) {
                -1 -> points.last().second
                0 -> points.first().second
                else -> {
                    val (f0, g0) = points[next - 1]
                    val (f1, g1) = points[next]
                    interpolate(ln(f0), g0, ln(f1), g1, ln(frequency.toDouble()))
                }
            }
            (db * UNITS_PER_DB).roundToInt().coerceIn(-MAX, MAX)
        }
    }

    private fun interpolate(x0: Double, y0: Double, x1: Double, y1: Double, x: Double): Double =
        if (abs(x1 - x0) < 1e-9) y1 else y0 + (y1 - y0) * (x - x0) / (x1 - x0)
}

/**
 * Bass, mid and treble controls: each is a smooth curve on top of the equalizer. They are never
 * written into it, so moving one back to zero always gives the same sound as before.
 */
enum class Tone(private val maxDb: Double, private vararg val points: Pair<Double, Double>) {
    BASS(8.0, 47.0 to 1.0, 141.0 to 0.9, 328.0 to 0.35, 656.0 to 0.0),
    VOCAL(5.0, 328.0 to 0.0, 844.0 to 0.45, 1688.0 to 1.0, 3000.0 to 1.0, 5813.0 to 0.0),
    TREBLE(7.0, 3000.0 to 0.0, 5813.0 to 0.5, 9000.0 to 1.0, 19688.0 to 1.0);

    /** @param amount -100..100 */
    fun gains(amount: Int): List<Int> {
        val scale = maxDb * amount.coerceIn(-100, 100) / 100
        return Bands.fromPoints(points.map { (hz, share) -> hz to share * scale })
    }
}

/**
 * Everything that makes the sound of a mode.
 */
data class Tuning(
    /** The profile of dax-default.xml it's built on: that one has the settings no app can reach. */
    val base: Int,
    val equalizer: List<Int> = Bands.FLAT,
    val bass: Int = 0,
    val vocal: Int = 0,
    val treble: Int = 0,
    val deepBass: Boolean = false,
    val surround: Boolean = false,
    /** Stereo width with the surround, 4..64 */
    val width: Int = 32,
    /** 0 is off, up to 12 */
    val dialogue: Int = 0,
    val leveler: Boolean = false,
    val character: Character = Character.OFF,
) {
    /**
     * The gains the engine gets.
     *
     * @param correction Of the headphones
     */
    fun gains(correction: List<Int> = Bands.FLAT): List<Int> {
        val tones = listOf(
            Tone.BASS.gains(bass), Tone.VOCAL.gains(vocal), Tone.TREBLE.gains(treble),
        )
        return List(Bands.COUNT) { i ->
            (equalizer[i] + correction[i] + tones.sumOf { it[i] }).coerceIn(-Bands.MAX, Bands.MAX)
        }
    }

    companion object {
        const val BASE_DYNAMIC = 0
        const val BASE_MOVIE = 1
        const val BASE_MUSIC = 2
        const val BASE_CUSTOM = 3
        val WIDTH = 4..64
        val DIALOGUE = 0..12
    }
}

/** The intelligent equalizer of the engine. The order is that of its values. */
enum class Character { OFF, DETAILED, BALANCED, WARM }
