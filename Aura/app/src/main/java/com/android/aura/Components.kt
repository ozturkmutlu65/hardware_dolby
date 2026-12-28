/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.android.aura.ui.label

/**
 * The process is running by now, this only makes sure the sound is applied after the boot.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Aura.engine.refresh()
}

class AuraTileService : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        Aura.toggle()
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val enabled = Aura.settings.values.value.enabled
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        tile.subtitle = when (enabled) {
            true -> Aura.active.value.mode.label(this)
            false -> getString(R.string.off)
        }
        tile.updateTile()
    }
}
