/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura

import android.app.Application
import android.content.ComponentName
import android.service.quicksettings.TileService
import com.android.aura.audio.AudioRoute
import com.android.aura.audio.DolbyEngine
import com.android.aura.core.Mode
import com.android.aura.data.AutoEqSource
import com.android.aura.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AuraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Aura.init(this)
    }
}

/**
 * App-wide objects. The process is persistent: it keeps the sound applied.
 */
object Aura {
    /**
     * @param byApp Whether the app that plays chose the mode, and not the user
     */
    data class Active(val mode: Mode, val byApp: Boolean)

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var settings: SettingsStore
        private set
    lateinit var route: AudioRoute
        private set
    lateinit var engine: DolbyEngine
        private set
    lateinit var autoEq: AutoEqSource
        private set
    lateinit var active: StateFlow<Active>
        private set

    /** Other apps can ask the provider before [init] is through. */
    val ready get() = ::active.isInitialized

    /** The effect is off while this is held, to hear the difference. */
    val comparing = MutableStateFlow(false)

    fun init(app: Application) {
        settings = SettingsStore(app, scope)
        engine = DolbyEngine(scope)
        // Another app may have changed the effect since the last time something played
        route = AudioRoute(app, onPlaybackStarted = { engine.refresh() })
        autoEq = AutoEqSource(app)

        active = combine(settings.values, route.output, route.playing) { values, output, playing ->
            val byApp = values.appMode(playing)
            Active(byApp ?: values.modeOf(output.key), byApp != null)
        }.stateIn(
            scope,
            SharingStarted.Eagerly,
            Active(settings.values.value.modeOf(route.output.value.key), false),
        )

        scope.launch {
            combine(
                settings.values, route.output, active, comparing,
            ) { values, output, active, comparing ->
                DolbyEngine.Target(
                    enabled = values.enabled && !comparing,
                    tuning = active.mode.tuning,
                    correction = values.correctionOf(output.key),
                )
            }.distinctUntilChanged().collect { engine.set(it) }
        }

        // The audio server can also restart, or another app take the effect, in the middle of a song
        scope.launch {
            route.playing.map { it.isNotEmpty() }.distinctUntilChanged().collectLatest { playing ->
                while (playing) {
                    delay(20_000)
                    engine.refresh()
                }
            }
        }

        // The quick settings tile follows
        scope.launch {
            combine(settings.values, active) { values, active -> values.enabled to active.mode.id }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    runCatching {
                        TileService.requestListeningState(
                            app, ComponentName(app, AuraTileService::class.java),
                        )
                    }
                }
        }
    }

    /** Picks a mode for the output in use. */
    fun select(id: String) = settings.update { select(route.output.value.key, id) }

    fun toggle() = settings.update { copy(enabled = !enabled) }
}
