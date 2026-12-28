/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.aura.Aura
import com.android.aura.R
import com.android.aura.audio.AudioRoute
import com.android.aura.audio.DolbyEngine
import com.android.aura.core.Bands
import com.android.aura.core.Character
import com.android.aura.core.EqualizerPreset
import com.android.aura.core.Mode
import com.android.aura.core.Tuning
import com.android.aura.ui.components.AuraOrb
import com.android.aura.ui.components.CardShape
import com.android.aura.ui.components.LinkCard
import com.android.aura.ui.components.Screen
import com.android.aura.ui.components.Section
import com.android.aura.ui.components.SliderRow
import com.android.aura.ui.components.SwitchRow
import java.util.UUID

@Composable
fun HomeScreen(onBack: () -> Unit, onOpen: (Page) -> Unit) {
    val settings by Aura.settings.values.collectAsStateWithLifecycle()
    val output by Aura.route.output.collectAsStateWithLifecycle()
    val playing by Aura.route.playing.collectAsStateWithLifecycle()
    val active by Aura.active.collectAsStateWithLifecycle()
    val engine by Aura.engine.state.collectAsStateWithLifecycle()
    val comparing by Aura.comparing.collectAsStateWithLifecycle()

    val mode = active.mode
    val tuning = mode.tuning
    val tune = { new: Tuning -> Aura.settings.update { tune(mode.id, new) } }
    var naming by rememberSaveable { mutableStateOf<Naming?>(null) }

    Screen(
        title = stringResource(R.string.app_name),
        onBack = onBack,
        actions = {
            IconButton(onClick = { onOpen(Page.SETTINGS) }) {
                Icon(Icons.Rounded.Settings, stringResource(R.string.settings))
            }
        },
    ) {
        item(key = "orb") {
            Header(
                mode = mode,
                output = output,
                enabled = settings.enabled && !comparing,
                playing = playing.isNotEmpty(),
                byApp = active.byApp,
            )
        }

        // Not above the header: the list would stay where it is and hide it
        if (engine == DolbyEngine.State.MISSING) {
            item(key = "missing") { Notice(stringResource(R.string.engine_missing)) }
        }

        item(key = "modes") {
            Modes(settings.modes, mode.id, onNew = { naming = Naming.NEW })
        }

        item(key = "actions") {
            Actions(
                mode = mode,
                changed = mode.id in settings.changed,
                onRename = { naming = Naming.RENAME },
            )
        }

        item(key = "tone") {
            Section(stringResource(R.string.section_tone)) {
                ToneSlider(R.string.bass, tuning.bass) { tune(tuning.copy(bass = it)) }
                ToneSlider(R.string.vocal, tuning.vocal) { tune(tuning.copy(vocal = it)) }
                ToneSlider(R.string.treble, tuning.treble) { tune(tuning.copy(treble = it)) }
                SwitchRow(
                    title = stringResource(R.string.deep_bass),
                    summary = stringResource(R.string.deep_bass_summary),
                    checked = tuning.deepBass,
                    onChange = { tune(tuning.copy(deepBass = it)) },
                )
            }
        }

        item(key = "equalizer") {
            val preset = EqualizerPreset.matching(tuning.equalizer)
            LinkCard(
                icon = Icons.Rounded.Equalizer,
                title = stringResource(R.string.equalizer),
                summary = stringResource(preset?.label ?: R.string.preset_custom),
                onClick = { onOpen(Page.EQUALIZER) },
            )
        }

        item(key = "space") {
            Section(stringResource(R.string.section_space)) {
                SwitchRow(
                    title = stringResource(R.string.surround),
                    summary = stringResource(
                        when (output.kind) {
                            AudioRoute.Kind.SPEAKER -> R.string.surround_speaker
                            else -> R.string.surround_headphones
                        },
                    ),
                    checked = tuning.surround,
                    onChange = { tune(tuning.copy(surround = it)) },
                )
                SliderRow(
                    title = stringResource(R.string.width),
                    value = tuning.width,
                    range = Tuning.WIDTH,
                    text = percent(tuning.width, Tuning.WIDTH),
                    enabled = tuning.surround,
                    onChange = { tune(tuning.copy(width = it)) },
                )
            }
        }

        item(key = "clarity") {
            Section(stringResource(R.string.section_clarity)) {
                SliderRow(
                    title = stringResource(R.string.dialogue),
                    value = tuning.dialogue,
                    range = Tuning.DIALOGUE,
                    text = when (tuning.dialogue) {
                        0 -> stringResource(R.string.off)
                        else -> percent(tuning.dialogue, Tuning.DIALOGUE)
                    },
                    onChange = { tune(tuning.copy(dialogue = it)) },
                )
                SwitchRow(
                    title = stringResource(R.string.leveler),
                    summary = stringResource(R.string.leveler_summary),
                    checked = tuning.leveler,
                    onChange = { tune(tuning.copy(leveler = it)) },
                )
                Text(
                    text = stringResource(R.string.character),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(
                        horizontal = 20.dp, vertical = 4.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(Character.entries, key = { it.name }) { character ->
                        FilterChip(
                            selected = tuning.character == character,
                            onClick = { tune(tuning.copy(character = character)) },
                            label = { Text(stringResource(character.label)) },
                        )
                    }
                }
            }
        }

        item(key = "headphones") {
            LinkCard(
                icon = Icons.Rounded.Headphones,
                title = stringResource(R.string.correction),
                summary = settings.corrections[output.key]?.takeIf { it.enabled }?.name
                    ?: stringResource(R.string.correction_none),
                onClick = { onOpen(Page.HEADPHONES) },
            )
        }

        item(key = "apps") {
            LinkCard(
                icon = Icons.Rounded.Apps,
                title = stringResource(R.string.app_modes),
                summary = when (val count = settings.appModes.size) {
                    0 -> stringResource(R.string.app_modes_none)
                    else -> pluralStringResource(R.plurals.app_modes_count, count, count)
                },
                onClick = { onOpen(Page.APPS) },
            )
        }
    }

    naming?.let { what ->
        NameDialog(
            title = stringResource(
                if (what == Naming.NEW) R.string.new_mode else R.string.rename,
            ),
            initial = if (what == Naming.RENAME) mode.name.orEmpty() else "",
            onDismiss = { naming = null },
            onDone = { name ->
                naming = null
                when (what) {
                    Naming.RENAME -> Aura.settings.update {
                        copy(custom = custom.map { if (it.id == mode.id) it.copy(name = name) else it })
                    }

                    Naming.NEW -> {
                        val new = Mode(UUID.randomUUID().toString(), tuning, name)
                        Aura.settings.update { copy(custom = custom + new) }
                        Aura.select(new.id)
                    }
                }
            },
        )
    }
}

private enum class Naming { NEW, RENAME }

@Composable
private fun percent(value: Int, range: IntRange): String = stringResource(
    R.string.percent, (value - range.first) * 100 / (range.last - range.first),
)

@Composable
private fun Header(
    mode: Mode,
    output: AudioRoute.Output,
    enabled: Boolean,
    playing: Boolean,
    byApp: Boolean,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        val shape = remember(mode.tuning) {
            mode.tuning.gains().map { it.toFloat() / Bands.MAX }
        }
        AuraOrb(
            enabled = enabled,
            playing = playing,
            icon = mode.icon,
            shape = shape,
            description = stringResource(R.string.effect),
            onToggle = { Aura.toggle() },
        )
        Text(
            text = if (enabled) mode.label() else stringResource(R.string.off),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                output.kind.icon,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = output.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (byApp) {
            Text(
                text = stringResource(R.string.chosen_by_app),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun Modes(modes: List<Mode>, selected: String, onNew: () -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(selected) {
        val index = modes.indexOfFirst { it.id == selected }
        val layout = state.layoutInfo
        val whole = layout.visibleItemsInfo.any {
            it.index == index && it.offset >= 0 && it.offset + it.size <= layout.viewportEndOffset
        }
        if (index >= 0 && !whole) state.animateScrollToItem((index - 1).coerceAtLeast(0))
    }
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.selectableGroup(),
    ) {
        items(modes, key = { it.id }) { mode ->
            ModeTile(
                icon = mode.icon,
                label = mode.label(),
                selected = mode.id == selected,
                onClick = { Aura.select(mode.id) },
            )
        }
        item(key = "+") {
            ModeTile(Icons.Rounded.Add, stringResource(R.string.new_mode), false, onNew)
        }
    }
}

@Composable
private fun ModeTile(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = if (selected) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier
            .width(96.dp)
            .clip(shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 14.dp),
        ) {
            Icon(icon, null)
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Hold to compare, and what can be done with the mode.
 */
@Composable
private fun Actions(mode: Mode, changed: Boolean, onRename: () -> Unit) {
    val comparing by Aura.comparing.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = CircleShape,
            color = if (comparing) colors.tertiaryContainer else colors.surfaceContainerHigh,
            modifier = Modifier
                .weight(1f)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            Aura.comparing.value = true
                            try {
                                tryAwaitRelease()
                            } finally {
                                Aura.comparing.value = false
                            }
                        },
                    )
                },
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Icon(Icons.Rounded.Hearing, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(if (comparing) R.string.comparing else R.string.compare),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        if (changed) {
            IconButton(
                onClick = {
                    Mode.builtIn(mode.id)?.let { original ->
                        Aura.settings.update { tune(mode.id, original.tuning) }
                    }
                },
            ) {
                Icon(Icons.Rounded.RestartAlt, stringResource(R.string.reset_mode))
            }
        }
        if (mode.isCustom) {
            IconButton(onClick = onRename) {
                Icon(Icons.Rounded.Edit, stringResource(R.string.rename))
            }
            var asking by remember { mutableStateOf(false) }
            IconButton(onClick = { asking = true }) {
                Icon(Icons.Rounded.Delete, stringResource(R.string.delete))
            }
            if (asking) {
                ConfirmDialog(
                    text = stringResource(R.string.delete_mode_question, mode.label()),
                    confirm = stringResource(R.string.delete),
                    onDismiss = { asking = false },
                    onConfirm = {
                        asking = false
                        Aura.settings.update { remove(mode.id) }
                    },
                )
            }
        }
    }
}

@Composable
private fun ToneSlider(title: Int, value: Int, onChange: (Int) -> Unit) = SliderRow(
    title = stringResource(title),
    value = value,
    range = -100..100,
    text = if (value > 0) "+$value" else "$value",
    centered = true,
    // Zero is hard to hit otherwise
    onChange = { onChange(if (it in -4..4) 0 else it) },
)

@Composable
fun Notice(text: String) {
    Card(
        shape = CardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Icon(Icons.Rounded.Warning, null)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun ConfirmDialog(
    text: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    text = { Text(text) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
    dismissButton = {
        TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
    },
)

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(24) },
                label = { Text(stringResource(R.string.name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onDone(name.trim()) }, enabled = name.isNotBlank()) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
