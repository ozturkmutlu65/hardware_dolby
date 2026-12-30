/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura

import com.android.aura.core.AutoEq
import com.android.aura.core.Bands
import com.android.aura.core.EqualizerPreset
import com.android.aura.core.Mode
import com.android.aura.core.Tone
import com.android.aura.core.Tuning
import com.android.aura.core.formatDb
import com.android.aura.core.formatHz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    @Test
    fun tonesDoNotTouchTheEqualizer() {
        val eq = EqualizerPreset.LOUDNESS.gains
        val tuning = Tuning(base = 0, equalizer = eq)
        // Far enough to clamp, which is where writing the bass into the gains would lose them
        assertEquals(Bands.MAX, tuning.copy(bass = 100).gains()[0])
        assertEquals(eq, tuning.copy(bass = 100).copy(bass = 0).gains())
    }

    @Test
    fun toneShapes() {
        val bass = Tone.BASS.gains(100)
        assertEquals(8 * 16, bass[0])
        assertTrue(bass.drop(5).all { it == 0 })
        assertEquals(bass.map { -it }, Tone.BASS.gains(-100))
        val treble = Tone.TREBLE.gains(100)
        assertTrue(treble.take(12).all { it == 0 })
        assertEquals(7 * 16, treble.last())
        assertEquals(Bands.FLAT, Tone.VOCAL.gains(0))
    }

    @Test
    fun simpleEqualizerFillsOnlyBetween() {
        assertEquals(10, Bands.SIMPLE.size)
        val once = Bands.set(Bands.FLAT, 7, 100, simple = true)
        assertEquals(100, once[7])
        assertEquals(0, once[5])
        assertEquals(0, once[9])
        assertTrue(once[6] in 1..99 && once[8] in 1..99)
        val precise = Bands.set(Bands.FLAT, 6, 999, simple = false)
        assertEquals(Bands.MAX, precise[6])
        assertEquals(1, precise.count { it != 0 })
    }

    @Test
    fun modes() {
        assertEquals(Mode.BUILT_IN.size, Mode.BUILT_IN.map { it.id }.toSet().size)
        // No two may sound the same
        assertEquals(Mode.BUILT_IN.size, Mode.BUILT_IN.map { it.tuning }.toSet().size)
        for (mode in Mode.BUILT_IN) {
            assertEquals(Bands.COUNT, mode.tuning.gains().size)
            assertTrue(mode.tuning.width in Tuning.WIDTH)
            assertTrue(mode.tuning.dialogue in Tuning.DIALOGUE)
        }
        assertEquals(
            EqualizerPreset.entries.size,
            EqualizerPreset.entries.map { it.gains }.toSet().size,
        )
        assertEquals(EqualizerPreset.FLAT, EqualizerPreset.matching(Bands.FLAT))
    }

    @Test
    fun autoEq() {
        val index = """
            # Index
            This is a list of all equalization profiles.

            - [1MORE Aero (ANC On)](./HypetheSonics/GRAS%20in-ear/1MORE%20Aero%20(ANC%20On)) by HypetheSonics on GRAS
            - [Redmi Buds 6 Pro](./Regan%20Cipher/in-ear/Redmi%20Buds%206%20Pro) by Regan Cipher
        """.trimIndent()
        val entries = AutoEq.parseIndex(index)
        assertEquals(listOf("1MORE Aero (ANC On)", "Redmi Buds 6 Pro"), entries.map { it.name })
        assertEquals(
            AutoEq.ROOT + "/HypetheSonics/GRAS%20in-ear/1MORE%20Aero%20(ANC%20On)" +
                "/1MORE%20Aero%20(ANC%20On)%20GraphicEQ.txt",
            entries[0].url,
        )
        assertEquals(entries[1], AutoEq.search(entries, " buds redmi").single())
        assertTrue(AutoEq.search(entries, " ").isEmpty())

        val file = "GraphicEQ: " + (0..20).joinToString("; ") { "${20 + it * 1000} -6.0" }
        assertEquals(Bands.FLAT, AutoEq.parseGains(file))
        assertNull(AutoEq.parseGains("404: Not Found"))
        assertNotNull(AutoEq.parseGains(file.replace("-6.0", "-6")))
    }

    @Test
    fun formats() {
        assertEquals("+3.5 dB", formatDb(56))
        assertEquals("−0.5 dB", formatDb(-8))
        assertEquals("0.0 dB", formatDb(0))
        assertEquals("47", formatHz(47))
        assertEquals("1k", formatHz(1031))
        assertEquals("2.3k", formatHz(2250))
        assertEquals("19.7k", formatHz(19688))
    }

    @Test
    fun theSameHeadphonesAreListedOnce() {
        val line = "- [A B](./x/A%20B) by x"
        assertEquals(1, AutoEq.parseIndex("$line\n$line").size)
    }
}
