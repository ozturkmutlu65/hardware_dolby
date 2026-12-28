/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.data

import android.content.Context
import com.android.aura.core.AutoEq
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Gets the headphone corrections from GitHub. The list is kept for a month.
 */
class AutoEqSource(context: Context) {
    private val cache = File(context.cacheDir, "autoeq_index.md")

    private var entries: List<AutoEq.Entry>? = null

    suspend fun entries(): List<AutoEq.Entry> = entries ?: withContext(Dispatchers.IO) {
        val age = System.currentTimeMillis() - cache.lastModified()
        if (!cache.exists() || age > TimeUnit.DAYS.toMillis(30)) {
            try {
                val text = get(AutoEq.INDEX)
                if (AutoEq.parseIndex(text).isEmpty()) throw IOException("The list is empty")
                cache.writeText(text)
            } catch (e: IOException) {
                // An old list is better than none
                if (!cache.exists()) throw e
            }
        }
        AutoEq.parseIndex(cache.readText())
    }.also { entries = it }

    suspend fun gains(entry: AutoEq.Entry): List<Int> = withContext(Dispatchers.IO) {
        AutoEq.parseGains(get(entry.url)) ?: throw IOException("Not an equalizer file")
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
