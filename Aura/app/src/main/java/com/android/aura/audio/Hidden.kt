/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.AudioEffect
import java.lang.reflect.InvocationTargetException
import java.util.UUID

/**
 * The parts of the platform that aren't in the public SDK. The ROM signs the app with the
 * platform key, so it may use them; they're looked up by name so that it also builds with Gradle.
 */
@SuppressLint("PrivateApi", "SoonBlockedPrivateApi", "DiscouragedPrivateApi", "BlockedPrivateApi")
object Hidden {
    private val int = Int::class.javaPrimitiveType!!

    private val newEffect by lazy {
        AudioEffect::class.java
            .getDeclaredConstructor(UUID::class.java, UUID::class.java, int, int)
            .apply { isAccessible = true }
    }
    private val setParameter by lazy {
        AudioEffect::class.java
            .getDeclaredMethod("setParameter", ByteArray::class.java, ByteArray::class.java)
            .apply { isAccessible = true }
    }
    private val getParameter by lazy {
        AudioEffect::class.java
            .getDeclaredMethod("getParameter", int, ByteArray::class.java)
            .apply { isAccessible = true }
    }
    private val devicesForAttributes by lazy {
        AudioManager::class.java
            .getMethod("getDevicesForAttributes", AudioAttributes::class.java)
    }
    private val isActive by lazy { AudioPlaybackConfiguration::class.java.getMethod("isActive") }
    private val clientUid by lazy {
        AudioPlaybackConfiguration::class.java.getMethod("getClientUid")
    }

    private val typeNull: UUID = UUID.fromString("ec7178ec-e5e1-4432-a3f4-4657e6795210")

    /** An effect on the output mix. */
    fun effect(uuid: UUID, priority: Int): AudioEffect = unwrap {
        newEffect.newInstance(typeNull, uuid, priority, 0)
    }

    fun setParameter(effect: AudioEffect, param: ByteArray, value: ByteArray): Int = unwrap {
        setParameter.invoke(effect, param, value) as Int
    }

    /** @return The size of the value, or an error below 0 */
    fun getParameter(effect: AudioEffect, param: Int, value: ByteArray): Int = unwrap {
        getParameter.invoke(effect, param, value) as Int
    }

    /** Type and address of the output that plays [attributes], or null if it isn't known. */
    fun output(manager: AudioManager, attributes: AudioAttributes): Pair<Int, String>? =
        runCatching {
            val device = (devicesForAttributes.invoke(manager, attributes) as List<*>).first()!!
            val type = device.javaClass.getMethod("getType").invoke(device) as Int
            val address = device.javaClass.getMethod("getAddress").invoke(device) as String?
            type to address.orEmpty()
        }.getOrNull()

    /** The UID that plays, or null when it's paused or not known. */
    fun activeUid(playback: AudioPlaybackConfiguration): Int? = runCatching {
        if (isActive.invoke(playback) as Boolean) clientUid.invoke(playback) as Int else null
    }.getOrNull()

    private fun <T> unwrap(block: () -> T): T = try {
        block()
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }
}
