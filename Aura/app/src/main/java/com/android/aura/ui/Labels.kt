/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.android.aura.R
import com.android.aura.audio.AudioRoute
import com.android.aura.core.Character
import com.android.aura.core.EqualizerPreset
import com.android.aura.core.Mode

@StringRes
private fun nameOf(id: String): Int = when (id) {
    Mode.MUSIC -> R.string.mode_music
    Mode.MOVIE -> R.string.mode_movie
    Mode.GAME -> R.string.mode_game
    Mode.VOICE -> R.string.mode_voice
    Mode.NIGHT -> R.string.mode_night
    else -> R.string.mode_dynamic
}

fun Mode.label(context: Context): String = name ?: context.getString(nameOf(id))

@Composable
fun Mode.label(): String = name ?: stringResource(nameOf(id))

val Mode.icon: ImageVector
    get() = when (id) {
        Mode.DYNAMIC -> Icons.Rounded.AutoAwesome
        Mode.MUSIC -> Icons.Rounded.MusicNote
        Mode.MOVIE -> Icons.Rounded.Movie
        Mode.GAME -> Icons.Rounded.SportsEsports
        Mode.VOICE -> Icons.Rounded.RecordVoiceOver
        Mode.NIGHT -> Icons.Rounded.Bedtime
        else -> Icons.Rounded.Tune
    }

val AudioRoute.Kind.icon: ImageVector
    get() = when (this) {
        AudioRoute.Kind.SPEAKER -> Icons.Rounded.Speaker
        AudioRoute.Kind.BLUETOOTH -> Icons.Rounded.Bluetooth
        AudioRoute.Kind.WIRED -> Icons.Rounded.Headphones
        AudioRoute.Kind.OTHER -> Icons.Rounded.SpeakerGroup
    }

@get:StringRes
val Character.label: Int
    get() = when (this) {
        Character.OFF -> R.string.off
        Character.DETAILED -> R.string.character_detailed
        Character.BALANCED -> R.string.character_balanced
        Character.WARM -> R.string.character_warm
    }

@get:StringRes
val EqualizerPreset.label: Int
    get() = when (this) {
        EqualizerPreset.FLAT -> R.string.preset_flat
        EqualizerPreset.PUNCH -> R.string.preset_punch
        EqualizerPreset.LOUDNESS -> R.string.preset_loudness
        EqualizerPreset.CLEAR -> R.string.preset_clear
        EqualizerPreset.VOCAL -> R.string.preset_vocal
        EqualizerPreset.WARM -> R.string.preset_warm
        EqualizerPreset.ROCK -> R.string.preset_rock
        EqualizerPreset.ELECTRONIC -> R.string.preset_electronic
        EqualizerPreset.ACOUSTIC -> R.string.preset_acoustic
    }
