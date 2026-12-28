/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.data

import com.android.aura.core.Bands
import com.android.aura.core.Character
import com.android.aura.core.Mode
import com.android.aura.core.Tuning
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Everything the user has set.
 */
data class Settings(
    val enabled: Boolean = true,
    /** The mode of an output that has none of its own. */
    val lastMode: String = Mode.DYNAMIC,
    val rememberOutputs: Boolean = true,
    /** Output key to mode ID */
    val outputModes: Map<String, String> = mapOf(),
    val corrections: Map<String, Correction> = mapOf(),
    /** Package to mode ID */
    val appModes: Map<String, String> = mapOf(),
    /** The built-in modes that were changed */
    val changed: Map<String, Tuning> = mapOf(),
    val custom: List<Mode> = listOf(),
    val simpleEqualizer: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val pureBlack: Boolean = false,
) {
    enum class ThemeMode { SYSTEM, LIGHT, DARK }

    /** An AutoEq correction of the headphones on an output. */
    data class Correction(val name: String, val gains: List<Int>, val enabled: Boolean = true)

    val modes: List<Mode> by lazy {
        Mode.BUILT_IN.map { mode -> changed[mode.id]?.let { mode.copy(tuning = it) } ?: mode } +
            custom
    }

    fun mode(id: String?): Mode? = modes.find { it.id == id }

    fun modeOf(output: String): Mode =
        mode(if (rememberOutputs) outputModes[output] ?: lastMode else lastMode) ?: modes.first()

    fun appMode(packages: Set<String>): Mode? =
        packages.sorted().firstNotNullOfOrNull { mode(appModes[it]) }

    fun correctionOf(output: String): List<Int> =
        corrections[output]?.takeIf { it.enabled }?.gains ?: Bands.FLAT

    fun select(output: String, id: String) =
        copy(lastMode = id, outputModes = outputModes + (output to id))

    fun tune(id: String, tuning: Tuning): Settings = when (val original = Mode.builtIn(id)) {
        null -> copy(custom = custom.map { if (it.id == id) it.copy(tuning = tuning) else it })
        // The base isn't the user's to change, and what's back to the original isn't a change
        else -> when (tuning) {
            original.tuning -> copy(changed = changed - id)
            else -> copy(changed = changed + (id to tuning))
        }
    }

    fun remove(id: String) = copy(
        lastMode = if (lastMode == id) Mode.DYNAMIC else lastMode,
        outputModes = outputModes.filterValues { it != id },
        appModes = appModes.filterValues { it != id },
        custom = custom.filter { it.id != id },
    )

    fun toJson(): JSONObject = JSONObject()
        .put("version", 1)
        .put("enabled", enabled)
        .put("lastMode", lastMode)
        .put("rememberOutputs", rememberOutputs)
        .put("outputModes", JSONObject(outputModes))
        .put(
            "corrections",
            JSONObject().also { json ->
                corrections.forEach { (output, correction) ->
                    json.put(
                        output,
                        JSONObject()
                            .put("name", correction.name)
                            .put("gains", JSONArray(correction.gains))
                            .put("enabled", correction.enabled),
                    )
                }
            },
        )
        .put("appModes", JSONObject(appModes))
        .put(
            "changed",
            JSONObject().also { json ->
                changed.forEach { (id, tuning) -> json.put(id, tuning.toJson()) }
            },
        )
        .put(
            "custom",
            JSONArray().also { json ->
                custom.forEach { mode ->
                    json.put(
                        JSONObject()
                            .put("id", mode.id)
                            .put("name", mode.name)
                            .put("tuning", mode.tuning.toJson()),
                    )
                }
            },
        )
        .put("simpleEqualizer", simpleEqualizer)
        .put("themeMode", themeMode.name)
        .put("dynamicColor", dynamicColor)
        .put("pureBlack", pureBlack)

    companion object {
        /**
         * @throws JSONException if it isn't a file of this app
         */
        fun fromJson(json: JSONObject): Settings {
            if (json.getInt("version") != 1) throw JSONException("Unknown version")
            val defaults = Settings()
            return Settings(
                enabled = json.optBoolean("enabled", defaults.enabled),
                lastMode = json.optString("lastMode", defaults.lastMode),
                rememberOutputs = json.optBoolean("rememberOutputs", defaults.rememberOutputs),
                outputModes = json.optJSONObject("outputModes").toMap { getString(it) },
                corrections = json.optJSONObject("corrections").toMap { key ->
                    val item = getJSONObject(key)
                    Correction(
                        name = item.getString("name"),
                        gains = item.getJSONArray("gains").toGains(),
                        enabled = item.optBoolean("enabled", true),
                    )
                },
                appModes = json.optJSONObject("appModes").toMap { getString(it) },
                changed = json.optJSONObject("changed").toMap { id ->
                    getJSONObject(id).toTuning()
                        .copy(base = Mode.builtIn(id)?.tuning?.base ?: Tuning.BASE_CUSTOM)
                }.filterKeys { Mode.builtIn(it) != null },
                custom = (json.optJSONArray("custom") ?: JSONArray()).let { array ->
                    List(array.length()) { i ->
                        val item = array.getJSONObject(i)
                        Mode(
                            id = item.getString("id"),
                            tuning = item.getJSONObject("tuning").toTuning(),
                            name = item.getString("name"),
                        )
                    }
                }.filter { Mode.builtIn(it.id) == null }.distinctBy { it.id },
                simpleEqualizer = json.optBoolean("simpleEqualizer", defaults.simpleEqualizer),
                themeMode = ThemeMode.entries.find { it.name == json.optString("themeMode") }
                    ?: defaults.themeMode,
                dynamicColor = json.optBoolean("dynamicColor", defaults.dynamicColor),
                pureBlack = json.optBoolean("pureBlack", defaults.pureBlack),
            )
        }

        private fun <T> JSONObject?.toMap(value: JSONObject.(String) -> T): Map<String, T> {
            if (this == null) return mapOf()
            return keys().asSequence().toList().associateWith { value(it) }
        }

        private fun Tuning.toJson() = JSONObject()
            .put("base", base)
            .put("equalizer", JSONArray(equalizer))
            .put("bass", bass)
            .put("vocal", vocal)
            .put("treble", treble)
            .put("deepBass", deepBass)
            .put("surround", surround)
            .put("width", width)
            .put("dialogue", dialogue)
            .put("leveler", leveler)
            .put("character", character.name)

        // The file can come from anywhere, so nothing out of range may reach the engine
        private fun JSONObject.toTuning() = Tuning(
            base = getInt("base").coerceIn(Tuning.BASE_DYNAMIC, Tuning.BASE_CUSTOM),
            equalizer = getJSONArray("equalizer").toGains(),
            bass = optInt("bass").coerceIn(-100, 100),
            vocal = optInt("vocal").coerceIn(-100, 100),
            treble = optInt("treble").coerceIn(-100, 100),
            deepBass = optBoolean("deepBass"),
            surround = optBoolean("surround"),
            width = optInt("width", 32).coerceIn(Tuning.WIDTH),
            dialogue = optInt("dialogue").coerceIn(Tuning.DIALOGUE),
            leveler = optBoolean("leveler"),
            character = Character.entries.find { it.name == optString("character") }
                ?: Character.OFF,
        )

        private fun JSONArray.toGains(): List<Int> {
            if (length() != Bands.COUNT) throw JSONException("${length()} bands")
            return List(length()) { getInt(it).coerceIn(-Bands.MAX, Bands.MAX) }
        }
    }
}
