/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura

import com.android.aura.core.Bands
import com.android.aura.core.EqualizerPreset
import com.android.aura.core.Mode
import com.android.aura.core.Tuning
import com.android.aura.data.Settings
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
    private val mine = Mode("x", Tuning(base = 3, equalizer = EqualizerPreset.ROCK.gains), "Mine")
    private val full = Settings(
        enabled = false,
        corrections = mapOf("bt_1" to Settings.Correction("Buds", EqualizerPreset.CLEAR.gains)),
        custom = listOf(mine),
        appModes = mapOf("com.android.rhythm" to "x"),
        pureBlack = true,
        themeMode = Settings.ThemeMode.DARK,
    ).select("bt_1", "x").tune(Mode.GAME, Mode.builtIn(Mode.GAME)!!.tuning.copy(bass = 70))

    @Test
    fun survivesTheFile() {
        assertEquals(full, Settings.fromJson(JSONObject(full.toJson().toString())))
        assertEquals(Settings(), Settings.fromJson(JSONObject(Settings().toJson().toString())))
    }

    @Test
    fun badFiles() {
        assertThrows(JSONException::class.java) { Settings.fromJson(JSONObject("{}")) }
        val wild = full.toJson().toString()
            .replace("\"bass\":70", "\"bass\":7000")
        assertEquals(100, Settings.fromJson(JSONObject(wild)).mode(Mode.GAME)!!.tuning.bass)
        val short = full.copy(custom = listOf(mine.copy(tuning = Tuning(3, listOf(1, 2)))))
        assertThrows(JSONException::class.java) {
            Settings.fromJson(JSONObject(short.toJson().toString()))
        }
    }

    @Test
    fun whichModeIsUsed() {
        assertEquals("x", full.modeOf("bt_1").id)
        assertEquals("x", full.modeOf("speaker").id)
        val both = full.select("speaker", Mode.MOVIE)
        assertEquals("x", both.modeOf("bt_1").id)
        assertEquals(Mode.MOVIE, both.modeOf("speaker").id)
        assertEquals(Mode.MOVIE, both.copy(rememberOutputs = false).modeOf("bt_1").id)
        assertEquals("x", both.appMode(setOf("other", "com.android.rhythm"))?.id)
        assertEquals(null, both.appMode(setOf("other")))
    }

    @Test
    fun deletedModesLeaveNothingBehind() {
        val left = full.remove("x")
        assertEquals(Mode.DYNAMIC, left.modeOf("bt_1").id)
        assertTrue(left.appModes.isEmpty())
    }

    @Test
    fun backToTheOriginalIsNotAChange() {
        assertTrue(Mode.GAME in full.changed)
        val original = Mode.builtIn(Mode.GAME)!!.tuning
        assertTrue(full.tune(Mode.GAME, original).changed.isEmpty())
        assertEquals(Bands.FLAT, full.correctionOf("speaker"))
    }
}
