/*
 * This file is part of Campfire.
 * Copyright (c) Pandula Péter 2017-2026.
 * https://github.com/pandulapeter/campfire
 *
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at
 * https://mozilla.org/MPL/2.0/.
 */
package com.pandulapeter.campfire.presentation.ui.platform

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.URI
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** What VLC says about what it is playing. */
internal data class VlcStatus(
    /** `playing`, `paused`, or `stopped`. */
    val state: String,
    val lengthSeconds: Long,
    /** How far into the track, from 0 to 1, which is finer than the whole seconds VLC counts its time in. */
    val position: Double,
    val rate: Double,
)

/** VLC's `status.json`, null where [text] is not one. */
internal fun parseVlcStatus(text: String): VlcStatus? {
    val fields = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
    return VlcStatus(
        state = fields["state"]?.jsonPrimitive?.content ?: return null,
        lengthSeconds = fields["length"]?.jsonPrimitive?.longOrNull?.coerceAtLeast(0L) ?: 0L,
        position = fields["position"]?.jsonPrimitive?.doubleOrNull?.coerceIn(0.0, 1.0) ?: 0.0,
        rate = fields["rate"]?.jsonPrimitive?.doubleOrNull ?: 1.0,
    )
}

/**
 * A VLC without a window that the app starts for itself and speaks to over its HTTP interface, on a port of this computer only
 * and behind a password made up for the occasion. That interface is the one of VLC's that can change the speed and jump in a
 * paused track.
 */
internal class VlcConnection private constructor(
    private val process: Process,
    private val port: Int,
    password: String,
) {
    private val authorization = "Basic " + Base64.getEncoder().encodeToString(":$password".toByteArray())

    val isAlive get() = process.isAlive

    /** Sends [command], if any, and answers where VLC stands, which may still be from before the command; null where VLC does not answer. */
    fun request(command: String? = null, vararg parameters: Pair<String, String>): VlcStatus? {
        val query = (listOfNotNull(command?.let { "command" to it }) + parameters)
            .joinToString("&") { (name, value) -> "$name=" + URLEncoder.encode(value, "UTF-8").replace("+", "%20") }
        return try {
            val url = URI("http://127.0.0.1:$port/requests/status.json" + if (query.isEmpty()) "" else "?$query").toURL()
            // Without it a proxy set up for the system would be asked for this computer's own port.
            val connection = url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("Authorization", authorization)
            connection.inputStream.bufferedReader().use { parseVlcStatus(it.readText()) }
        } catch (_: IOException) {
            null
        }
    }

    fun close() {
        process.destroy()
    }

    companion object {

        /** VLC where its installer puts it, null where it is not installed. */
        fun findExecutable(): File? {
            val windows = listOf("ProgramFiles", "ProgramW6432", "ProgramFiles(x86)")
                .mapNotNull { System.getenv(it) }
                .map { File(it, "VideoLAN/VLC/vlc.exe") }
            val others = listOf("/Applications/VLC.app/Contents/MacOS/VLC", "/usr/bin/vlc", "/usr/local/bin/vlc", "/snap/bin/vlc").map(::File)
            return (windows + others).firstOrNull { it.isFile }
        }

        /** Starts [executable] and waits for it to answer, null where it does not. */
        suspend fun start(executable: File): VlcConnection? {
            val port = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
            val password = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
            val command = mutableListOf(
                executable.absolutePath,
                "-I", "dummy",
                "--extraintf", "http",
                "--http-host", "127.0.0.1",
                "--http-port", port.toString(),
                "--http-password", password,
                "--no-video",
                "--no-one-instance",
                "--ignore-config",
            )
            // An option only the Windows build knows, and VLC does not start with one it does not know.
            if (executable.name.endsWith(".exe")) command += "--dummy-quiet"
            val process = try {
                ProcessBuilder(command)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start()
            } catch (exception: IOException) {
                println("Could not start VLC: ${exception.message}")
                return null
            }
            // VLC is a process of its own, which would otherwise go on playing after the app is closed.
            Runtime.getRuntime().addShutdownHook(Thread { process.destroy() })
            val connection = VlcConnection(process, port, password)
            repeat(START_ATTEMPTS) {
                if (connection.request() != null) return connection
                if (!process.isAlive) return null
                delay(START_POLL_MILLIS)
            }
            connection.close()
            return null
        }

        private const val TIMEOUT_MILLIS = 2_000
        private const val START_ATTEMPTS = 80
        private const val START_POLL_MILLIS = 100L
    }
}
