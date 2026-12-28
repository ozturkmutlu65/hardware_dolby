/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.aura.Aura
import com.android.aura.R
import com.android.aura.core.Bands
import com.android.aura.core.EqualizerPreset
import com.android.aura.core.formatDb
import com.android.aura.core.formatHz
import com.android.aura.ui.components.EqualizerGraph
import com.android.aura.ui.components.Screen
import com.android.aura.ui.components.Section
import com.android.aura.ui.components.SwitchRow

@Composable
fun EqualizerScreen(onBack: () -> Unit) {
    val settings by Aura.settings.values.collectAsStateWithLifecycle()
    val output by Aura.route.output.collectAsStateWithLifecycle()
    val active by Aura.active.collectAsStateWithLifecycle()

    val mode = active.mode
    val gains = mode.tuning.equalizer
    val result = mode.tuning.gains(settings.correctionOf(output.key))
    val points = if (settings.simpleEqualizer) Bands.SIMPLE else Bands.FREQUENCIES.indices.toList()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    if (selected !in points) selected = points.first()

    // The mode and its other settings may have changed since this was composed
    val set = { change: (List<Int>) -> List<Int> ->
        Aura.settings.update {
            val tuning = mode(mode.id)?.tuning ?: return@update this
            tune(mode.id, tuning.copy(equalizer = change(tuning.equalizer)))
        }
    }

    Screen(
        title = stringResource(R.string.equalizer_of, mode.label()),
        onBack = onBack,
        actions = {
            IconButton(onClick = { set { Bands.FLAT } }, enabled = gains != Bands.FLAT) {
                Icon(Icons.Rounded.RestartAlt, stringResource(R.string.reset_equalizer))
            }
        },
    ) {
        item(key = "presets") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EqualizerPreset.entries, key = { it.name }) { preset ->
                    FilterChip(
                        selected = gains == preset.gains,
                        onClick = { set { preset.gains } },
                        label = { Text(stringResource(preset.label)) },
                    )
                }
            }
        }

        item(key = "graph") {
            Section(null) {
                EqualizerGraph(
                    gains = gains,
                    result = result,
                    points = points,
                    selected = selected,
                    onSelect = { selected = it },
                    onChange = { band, gain ->
                        set { Bands.set(it, band, gain, settings.simpleEqualizer) }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp)),
                ) {
                    val step = Bands.UNITS_PER_DB / 2
                    FilledTonalIconButton(
                        onClick = {
                            set { Bands.set(it, selected, it[selected] - step, settings.simpleEqualizer) }
                        },
                        enabled = gains[selected] > -Bands.MAX,
                    ) {
                        Icon(Icons.Rounded.Remove, stringResource(R.string.lower))
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = formatDb(gains[selected]),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "${formatHz(Bands.FREQUENCIES[selected])} Hz".replace("k Hz", " kHz"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalIconButton(
                        onClick = {
                            set { Bands.set(it, selected, it[selected] + step, settings.simpleEqualizer) }
                        },
                        enabled = gains[selected] < Bands.MAX,
                    ) {
                        Icon(Icons.Rounded.Add, stringResource(R.string.raise))
                    }
                }
            }
        }

        if (result != gains) {
            item(key = "result") {
                Text(
                    text = stringResource(R.string.equalizer_result),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }
        }

        item(key = "precise") {
            Section(null) {
                SwitchRow(
                    title = stringResource(R.string.precise),
                    summary = stringResource(R.string.precise_summary),
                    checked = !settings.simpleEqualizer,
                    onChange = { Aura.settings.update { copy(simpleEqualizer = !it) } },
                )
            }
        }
    }
}
