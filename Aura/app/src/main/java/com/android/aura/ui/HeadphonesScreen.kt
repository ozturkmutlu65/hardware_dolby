/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.aura.Aura
import com.android.aura.R
import com.android.aura.audio.AudioRoute
import com.android.aura.core.AutoEq
import com.android.aura.data.Settings
import com.android.aura.ui.components.MiniCurve
import com.android.aura.ui.components.Screen
import com.android.aura.ui.components.Section
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface Entries {
    data object Loading : Entries
    data object Failed : Entries
    class Loaded(val all: List<AutoEq.Entry>) : Entries
}

/**
 * Finds the correction of the headphones in use.
 */
@Composable
fun HeadphonesScreen(onBack: () -> Unit) {
    val settings by Aura.settings.values.collectAsStateWithLifecycle()
    val output by Aura.route.output.collectAsStateWithLifecycle()
    val correction = settings.corrections[output.key]

    var entries by remember { mutableStateOf<Entries>(Entries.Loading) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        entries = Entries.Loading
        entries = try {
            Entries.Loaded(Aura.autoEq.entries())
        } catch (_: IOException) {
            Entries.Failed
        }
    }

    // The name of a Bluetooth headset is a good first guess
    var query by rememberSaveable(output.key) {
        mutableStateOf(if (output.kind == AudioRoute.Kind.BLUETOOTH) output.name else "")
    }
    val loaded = entries as? Entries.Loaded
    val found by produceState(listOf<AutoEq.Entry>(), loaded, query) {
        value = withContext(Dispatchers.Default) { AutoEq.search(loaded?.all.orEmpty(), query) }
    }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var busy by remember { mutableStateOf<AutoEq.Entry?>(null) }

    Screen(
        title = stringResource(R.string.correction),
        onBack = onBack,
        snackbar = snackbar,
    ) {
        // It would only make the phone's own speakers worse
        if (output.kind == AudioRoute.Kind.SPEAKER) {
            item(key = "speaker") {
                Text(
                    text = stringResource(R.string.correction_connect),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                )
            }
            return@Screen
        }

        item(key = "about") {
            Text(
                text = stringResource(R.string.correction_about, output.name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        if (correction != null) {
            item(key = "current") {
                Current(output.key, correction)
            }
        }

        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.correction_search)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        when (entries) {
            Entries.Loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            Entries.Failed -> item(key = "failed") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.correction_offline), textAlign = TextAlign.Center)
                    TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
                }
            }

            is Entries.Loaded -> {
                if (found.isEmpty() && query.isNotBlank()) {
                    item(key = "none") {
                        Text(
                            text = stringResource(R.string.correction_not_found),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                items(found, key = { it.url }) { entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable(enabled = busy == null) {
                                val key = output.key
                                busy = entry
                                scope.launch {
                                    try {
                                        val gains = Aura.autoEq.gains(entry)
                                        val new = Settings.Correction(entry.name, gains)
                                        Aura.settings.update {
                                            copy(corrections = corrections + (key to new))
                                        }
                                    } catch (_: IOException) {
                                        launch {
                                            snackbar.showSnackbar(
                                                context.getString(R.string.correction_offline),
                                            )
                                        }
                                    } finally {
                                        busy = null
                                    }
                                }
                            }
                            .padding(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = entry.source,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (busy == entry) CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

@Composable
private fun Current(output: String, correction: Settings.Correction) {
    Section(null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 20.dp, end = 12.dp),
        ) {
            Text(
                text = correction.name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = correction.enabled,
                onCheckedChange = { on ->
                    Aura.settings.update {
                        copy(corrections = corrections + (output to correction.copy(enabled = on)))
                    }
                },
            )
            IconButton(
                onClick = {
                    Aura.settings.update { copy(corrections = corrections - output) }
                },
            ) {
                Icon(Icons.Rounded.Delete, stringResource(R.string.delete))
            }
        }
        MiniCurve(
            gains = correction.gains,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 20.dp),
        )
    }
}
