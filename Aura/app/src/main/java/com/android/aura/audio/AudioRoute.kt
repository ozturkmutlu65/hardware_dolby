/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.android.aura.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where media plays, and which app plays it.
 */
class AudioRoute(private val context: Context, private val onMoved: () -> Unit) {
    enum class Kind { SPEAKER, BLUETOOTH, WIRED, OTHER }

    data class Output(val key: String, val kind: Kind, val name: String)

    private val manager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private val _output = MutableStateFlow(readOutput())
    val output: StateFlow<Output> = _output.asStateFlow()

    /** The packages that play media now. */
    private val _playing = MutableStateFlow<Set<String>>(setOf())
    val playing: StateFlow<Set<String>> = _playing.asStateFlow()

    private val settle = Runnable {
        _output.value = readOutput()
        report()
    }
    private var reportPending = false
    private var reported = 0L
    private val report = Runnable {
        reportPending = false
        reported = SystemClock.uptimeMillis()
        onMoved()
    }
    private val silence = Runnable { _playing.value = setOf() }

    init {
        manager.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = moved()
                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = moved()
            },
            handler,
        )
        manager.registerAudioPlaybackCallback(
            object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(
                    configs: MutableList<AudioPlaybackConfiguration>,
                ) = played(configs)
            },
            handler,
        )
        played(manager.activePlaybackConfigurations)
    }

    private fun moved() {
        _output.value = readOutput()
        // The route settles a moment after the device shows up
        handler.removeCallbacks(settle)
        handler.postDelayed(settle, 1000)
    }

    private fun played(configs: List<AudioPlaybackConfiguration>) {
        val packages = configs
            .filter { it.audioAttributes.usage in MEDIA_USAGES }
            .mapNotNull(Hidden::activeUid)
            .distinct()
            .flatMap { context.packageManager.getPackagesForUid(it)?.toList().orEmpty() }
            .toSet()
        handler.removeCallbacks(silence)
        // Between two songs it's silent for a moment, the mode of the app must not go and come back
        if (packages.isEmpty()) handler.postDelayed(silence, 3000) else _playing.value = packages
        // The output can also be chosen by hand, without a device coming or going
        _output.value = readOutput()
        if (packages.isNotEmpty()) report()
    }

    /**
     * The effect may be on another output now. A little later, when the move is through, and not
     * for each of the many short sounds of a game.
     */
    private fun report() {
        if (reportPending) return
        reportPending = true
        handler.postAtTime(
            report, maxOf(SystemClock.uptimeMillis() + 500, reported + 3000),
        )
    }

    private fun readOutput(): Output {
        val devices = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        val (type, address) = Hidden.output(manager, MEDIA)
            ?: devices.maxByOrNull { kindOf(it.type).let(PRIORITY::indexOf) }
                ?.let { it.type to it.address }
            ?: (AudioDeviceInfo.TYPE_BUILTIN_SPEAKER to "")
        val name = devices.find { it.type == type && (address.isEmpty() || it.address == address) }
            ?.productName?.toString().orEmpty()

        return when (val kind = kindOf(type)) {
            Kind.SPEAKER -> Output("speaker", kind, context.getString(R.string.output_speaker))
            Kind.WIRED -> Output("wired", kind, context.getString(R.string.output_wired))
            Kind.BLUETOOTH -> Output(
                "bt_$address", kind, name.ifBlank { context.getString(R.string.output_bluetooth) },
            )
            Kind.OTHER -> Output(
                "other_$type", kind, name.ifBlank { context.getString(R.string.output_other) },
            )
        }
    }

    private companion object {
        val PRIORITY = listOf(Kind.OTHER, Kind.SPEAKER, Kind.WIRED, Kind.BLUETOOTH)

        val MEDIA: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val MEDIA_USAGES = setOf(
            AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_GAME, AudioAttributes.USAGE_UNKNOWN,
        )

        fun kindOf(type: Int): Kind = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> Kind.SPEAKER

            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST -> Kind.BLUETOOTH

            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE -> Kind.WIRED

            else -> Kind.OTHER
        }
    }
}
