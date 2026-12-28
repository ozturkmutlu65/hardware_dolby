/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.aura.Aura
import com.android.aura.R
import com.android.aura.core.Mode
import com.android.aura.ui.components.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class App(val id: String, val name: String)

private fun installedApps(context: Context): List<App> {
    val packages = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return packages.queryIntentActivities(launcher, 0)
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .map { App(it.packageName, it.loadLabel(packages).toString()) }
        .sortedBy { it.name.lowercase() }
}

/**
 * Picks the mode an app gets while it plays.
 */
@Composable
fun AppsScreen(onBack: () -> Unit) {
    val settings by Aura.settings.values.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val apps by produceState<List<App>?>(null) {
        value = withContext(Dispatchers.IO) { installedApps(context) }
    }
    var query by rememberSaveable { mutableStateOf("") }

    // Those with a mode go first, but don't jump there while the screen is open
    val first = remember { settings.appModes.keys }
    val shown = remember(apps, query) {
        apps?.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
            ?.sortedBy { it.id !in first }
    }

    Screen(title = stringResource(R.string.app_modes), onBack = onBack) {
        item(key = "about") {
            Text(
                text = stringResource(R.string.app_modes_about),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.app_search)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (shown == null) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        items(shown.orEmpty(), key = { it.id }) { app ->
            AppRow(app, settings.mode(settings.appModes[app.id]), settings.modes)
        }
    }
}

@Composable
private fun AppRow(app: App, mode: Mode?, modes: List<Mode>) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app.id) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(app.id).toBitmap(120, 120).asImageBitmap()
            }.getOrNull()
        }
    }
    var choosing by remember { mutableStateOf(false) }

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .clickable { choosing = true }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Box(Modifier.size(40.dp)) {
                icon?.let { Image(it, null, Modifier.size(40.dp)) }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(app.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                Text(
                    text = mode?.label() ?: stringResource(R.string.app_mode_default),
                    style = MaterialTheme.typography.bodyMedium,
                    color = when (mode) {
                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    },
                )
            }
        }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.app_mode_default)) },
                onClick = {
                    choosing = false
                    Aura.settings.update { copy(appModes = appModes - app.id) }
                },
            )
            for (option in modes) {
                DropdownMenuItem(
                    text = { Text(option.label()) },
                    leadingIcon = { Icon(option.icon, null) },
                    onClick = {
                        choosing = false
                        Aura.settings.update { copy(appModes = appModes + (app.id to option.id)) }
                    },
                )
            }
        }
    }
}
