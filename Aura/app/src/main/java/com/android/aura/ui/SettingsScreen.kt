/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.aura.Aura
import com.android.aura.R
import com.android.aura.data.Settings
import com.android.aura.ui.components.Screen
import com.android.aura.ui.components.Section
import com.android.aura.ui.components.SwitchRow
import com.android.aura.ui.theme.isDark
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val settings by Aura.settings.values.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var resetting by remember { mutableStateOf(false) }

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val done = withContext(Dispatchers.IO) {
                runCatching {
                    val text = Aura.settings.values.value.toJson().toString(2)
                    val stream = context.contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("No stream")
                    stream.use { it.write(text.encodeToByteArray()) }
                }.isSuccess
            }
            snackbar.showSnackbar(
                context.getString(if (done) R.string.backup_saved else R.string.backup_failed),
            )
        }
    }
    val import = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                try {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: throw IOException("No stream")
                    val text = stream.use { it.readBytes().decodeToString() }
                    Settings.fromJson(JSONObject(text))
                } catch (_: IOException) {
                    null
                } catch (_: JSONException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            if (loaded != null) Aura.settings.update { loaded }
            snackbar.showSnackbar(
                context.getString(
                    if (loaded != null) R.string.restore_done else R.string.restore_failed,
                ),
            )
        }
    }

    Screen(title = stringResource(R.string.settings), onBack = onBack, snackbar = snackbar) {
        item(key = "sound") {
            Section(stringResource(R.string.section_sound)) {
                SwitchRow(
                    title = stringResource(R.string.remember_outputs),
                    summary = stringResource(R.string.remember_outputs_summary),
                    checked = settings.rememberOutputs,
                    onChange = { Aura.settings.update { copy(rememberOutputs = it) } },
                )
            }
        }

        item(key = "look") {
            Section(stringResource(R.string.section_look)) {
                for (theme in Settings.ThemeMode.entries) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(settings.themeMode == theme, role = Role.RadioButton) {
                                Aura.settings.update { copy(themeMode = theme) }
                            }
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        RadioButton(selected = settings.themeMode == theme, onClick = null)
                        Text(
                            text = stringResource(
                                when (theme) {
                                    Settings.ThemeMode.SYSTEM -> R.string.theme_system
                                    Settings.ThemeMode.LIGHT -> R.string.theme_light
                                    Settings.ThemeMode.DARK -> R.string.theme_dark
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 16.dp),
                        )
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchRow(
                        title = stringResource(R.string.dynamic_color),
                        summary = stringResource(R.string.dynamic_color_summary),
                        checked = settings.dynamicColor,
                        onChange = { Aura.settings.update { copy(dynamicColor = it) } },
                    )
                }
                SwitchRow(
                    title = stringResource(R.string.pure_black),
                    summary = null,
                    checked = settings.pureBlack,
                    enabled = settings.isDark(),
                    onChange = { Aura.settings.update { copy(pureBlack = it) } },
                )
            }
        }

        item(key = "backup") {
            Section(stringResource(R.string.section_backup)) {
                ActionRow(R.string.backup, R.string.backup_summary) {
                    export.launch("aura.json")
                }
                ActionRow(R.string.restore, R.string.restore_summary) {
                    // Some file managers don't know JSON
                    import.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
                }
                ActionRow(R.string.reset_all, R.string.reset_all_summary) { resetting = true }
            }
        }

        item(key = "about") {
            Text(
                text = stringResource(R.string.about),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }

    if (resetting) {
        ConfirmDialog(
            text = stringResource(R.string.reset_all_question),
            confirm = stringResource(R.string.reset_all),
            onDismiss = { resetting = false },
            onConfirm = {
                resetting = false
                Aura.settings.update { Settings() }
            },
        )
    }
}

@Composable
private fun ActionRow(title: Int, summary: Int, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
        Text(
            text = stringResource(summary),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
