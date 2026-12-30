/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.audio

import android.media.audiofx.AudioEffect
import android.util.Log
import com.android.aura.core.Bands
import com.android.aura.core.Tuning
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The Dolby effect on the output mix. It takes the wanted sound as a whole and sends what is
 * different from the last time.
 */
class DolbyEngine(scope: CoroutineScope) {
    data class Target(val enabled: Boolean, val tuning: Tuning, val correction: List<Int>)

    enum class State { CONNECTING, READY, MISSING }

    private val target = MutableStateFlow<Target?>(null)
    /** Changes when everything has to be sent again. */
    private val round = MutableStateFlow(0)
    /** Changes when the effect has to be looked at. */
    private val look = MutableStateFlow(0)

    private val _state = MutableStateFlow(State.CONNECTING)
    val state: StateFlow<State> = _state.asStateFlow()

    // Only touched on the one thread below
    private var effect: AudioEffect? = null
    private var sentEnabled: Boolean? = null
    private var sentProfile: Int? = null
    private val sent = mutableMapOf<Param, List<Int>>()

    init {
        @OptIn(ExperimentalCoroutinesApi::class)
        scope.launch(Dispatchers.IO.limitedParallelism(1)) {
            var seen = 0
            var looked = 0
            combine(target, round, look, ::Triple)
                .collectLatest { (wanted, number, lookNumber) ->
                    if (wanted == null) return@collectLatest
                    if (number != seen) {
                        seen = number
                        forget()
                    }
                    if (lookNumber != looked) {
                        looked = lookNumber
                        inspect()
                    }
                    apply(wanted)
                }
        }
    }

    fun set(wanted: Target) {
        target.value = wanted
    }

    /**
     * Sends everything again. Android moves the effect between its outputs when a player or a
     * device comes or goes, and the engine is set up anew there. The sound of the mode can get lost
     * in that, and there is no event for it.
     */
    fun refresh() = round.update { it + 1 }

    /** Looks whether the effect is still there and ours, which can't be heard. */
    fun check() = look.update { it + 1 }

    private suspend fun apply(wanted: Target) {
        var attempt = 0
        while (true) {
            try {
                send(wanted)
                _state.value = State.READY
                return
            } catch (e: Exception) {
                // The audio server isn't there yet at boot, and takes the effect along when it dies
                disconnect()
                if (++attempt <= 3) Log.w(TAG, "Attempt $attempt failed", e)
                if (attempt >= 3) _state.value = State.MISSING
                delay((500L shl attempt.coerceAtMost(6)).coerceAtMost(30_000))
            }
        }
    }

    private fun inspect() {
        val effect = effect ?: return
        try {
            // No answer isn't a difference, or everything would be sent again each time
            fun same(param: Int, sent: Int?) = read(effect, param).let { it == null || it == sent }
            val same = effect.hasControl() && same(ENABLE, sentEnabled?.toInt()) &&
                (sentEnabled == false || same(PROFILE, sentProfile))
            if (!same) forget()
        } catch (e: Exception) {
            Log.w(TAG, "The effect is gone", e)
            disconnect()
        }
    }

    /** @return null if the engine doesn't tell */
    private fun read(effect: AudioEffect, param: Int): Int? {
        val value = ByteArray(12)
        val status = Hidden.getParameter(effect, VALUES + param, value)
        check(status != AudioEffect.ERROR_DEAD_OBJECT) { "The effect died" }
        if (status < 0) return null
        return ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN).getInt()
    }

    private fun send(wanted: Target) {
        if (effect?.hasControl() == false) disconnect()
        val effect = effect ?: Hidden.effect(DAP, PRIORITY).also { effect = it }

        if (!wanted.enabled) {
            if (sentEnabled != false) enable(effect, false)
            return
        }

        val tuning = wanted.tuning
        if (sentProfile != tuning.base) {
            // The engine does nothing for a profile that it believes to have already, so it gets
            // another one first when that isn't known
            if (sentProfile == null) {
                write(effect, intArrayOf(PROFILE, 1, (tuning.base + 1) % PROFILES))
            }
            write(effect, intArrayOf(PROFILE, 1, tuning.base))
            sentProfile = tuning.base
            // The engine keeps the values per profile, and modes can share one
            sent.clear()
        }
        val values = mapOf(
            Param.HEADPHONE_SURROUND to listOf(tuning.surround.toInt()),
            Param.SPEAKER_SURROUND to listOf(tuning.surround.toInt()),
            Param.WIDTH to listOf(tuning.width),
            Param.LEVELER to listOf(tuning.leveler.toInt()),
            Param.CHARACTER to listOf(tuning.character.ordinal),
            Param.DIALOGUE to listOf((tuning.dialogue > 0).toInt()),
            Param.DIALOGUE_AMOUNT to listOf(tuning.dialogue.coerceAtLeast(1)),
            Param.DEEP_BASS to listOf(tuning.deepBass.toInt()),
            Param.EQUALIZER to tuning.gains(wanted.correction),
        )
        for ((param, value) in values) {
            if (sent[param] == value) continue
            val message = intArrayOf(SET_PROFILE_PARAM, value.size + 1, tuning.base, param.id)
            val status = send(effect, message + value.toIntArray())
            // One it doesn't know must not take the others down, but a dead effect has to
            check(status != AudioEffect.ERROR_DEAD_OBJECT) { "The effect died" }
            if (status < 0) Log.w(TAG, "$param was refused: $status")
            sent[param] = value
        }
        // Last, so that it doesn't start with the old sound
        if (sentEnabled != true) enable(effect, true)
    }

    private fun enable(effect: AudioEffect, on: Boolean) {
        write(effect, intArrayOf(ENABLE, 1, on.toInt()))
        check(effect.setEnabled(on) == AudioEffect.SUCCESS) { "Can't switch the effect" }
        sentEnabled = on
    }

    private fun write(effect: AudioEffect, values: IntArray) {
        val status = send(effect, values)
        check(status >= 0) { "Status $status for ${values.toList()}" }
    }

    private fun send(effect: AudioEffect, values: IntArray): Int =
        Hidden.setParameter(effect, intArrayOf(VALUES).toBytes(), values.toBytes())

    private fun disconnect() {
        runCatching { effect?.release() }
        effect = null
        forget()
    }

    private fun forget() {
        sentEnabled = null
        sentProfile = null
        sent.clear()
    }

    private enum class Param(val id: Int) {
        HEADPHONE_SURROUND(101),
        SPEAKER_SURROUND(102),
        LEVELER(103),
        CHARACTER(104),
        DIALOGUE(105),
        DIALOGUE_AMOUNT(108),
        EQUALIZER(110),
        DEEP_BASS(111),
        WIDTH(113),
    }

    private companion object {
        const val TAG = "Aura"
        const val PRIORITY = 100
        val DAP: UUID = UUID.fromString("9d4921da-8225-4f29-aefa-39537a04bcaa")

        const val VALUES = 5
        const val ENABLE = 0
        const val PROFILE = 0xA000000
        const val PROFILES = Tuning.BASE_CUSTOM + 1
        const val SET_PROFILE_PARAM = 0x1000000

        init {
            check(Bands.COUNT == 20)
        }

        fun Boolean.toInt() = if (this) 1 else 0

        fun IntArray.toBytes(): ByteArray =
            ByteBuffer.allocate(size * 4).order(ByteOrder.LITTLE_ENDIAN)
                .also { buffer -> forEach(buffer::putInt) }
                .array()
    }
}
