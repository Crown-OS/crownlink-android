package com.crownos.link.privileged

import android.util.Log
import com.crownos.link.util.readAtMost
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.lang.reflect.Method
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "ShizukuShell"
private const val COMMAND_TIMEOUT_SECONDS = 10L

@Singleton
class ShizukuShell @Inject constructor(private val access: ShizukuAccess) {
    private val newProcess: Method? by lazy {
        runCatching {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            ).apply { isAccessible = true }
        }.onFailure { Log.w(TAG, "Shizuku cannot start processes", it) }.getOrNull()
    }

    fun run(vararg command: String): Boolean {
        val process = start(command) ?: return false
        return try {
            val finished = process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            finished && process.exitValue() == 0
        } finally {
            process.destroy()
        }
    }

    /**
     * Runs `command` as argv and returns its standard output as UTF-8, or `null` when Shizuku is
     * unavailable, the command fails or its output passes `limitBytes`.
     */
    fun output(vararg command: String, limitBytes: Int = DEFAULT_OUTPUT_LIMIT): String? {
        val process = start(command) ?: return null
        return try {
            val bytes = process.inputStream.use { it.readAtMost(limitBytes + 1) }
            val finished = process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            when {
                bytes.size > limitBytes -> null.also { Log.w(TAG, "${describe(command)} printed more than $limitBytes bytes") }
                !finished || process.exitValue() != 0 -> null.also { Log.w(TAG, "${describe(command)} failed") }
                else -> bytes.toString(Charsets.UTF_8)
            }
        } catch (failure: java.io.IOException) {
            Log.w(TAG, "${describe(command)} could not be read", failure)
            null
        } finally {
            process.destroy()
        }
    }

    private fun start(command: Array<out String>): ShizukuRemoteProcess? {
        if (!access.isReady) return null
        return runCatching { newProcess?.invoke(null, command, null, null) as? ShizukuRemoteProcess }
            .onFailure { Log.w(TAG, "starting ${describe(command)} failed", it) }
            .getOrNull()
    }

    /** The program and its subcommand only: the remaining arguments may carry user data. */
    private fun describe(command: Array<out String>) = command.take(2).joinToString(" ")

    private companion object {
        const val DEFAULT_OUTPUT_LIMIT = 1 shl 20
    }
}
