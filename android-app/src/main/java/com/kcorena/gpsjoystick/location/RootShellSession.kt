package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.R
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.util.concurrent.atomic.AtomicLong

data class RootCommandResult(
    val exitCode: Int,
    val output: String,
)

class RootCommandException(
    @androidx.annotation.StringRes val reason: Int,
    detail: String? = null,
) : Exception(detail) {
    constructor(raw: String) : this(R.string.cleanup_failed, raw.takeUnless { it == "Mock provider cleanup failed" })
}

class RootShellSession private constructor(
    private val process: Process,
    private val reader: BufferedReader,
    private val writer: BufferedWriter,
) : Closeable {
    private val sequence = AtomicLong()

    @Synchronized
    fun execute(command: String): RootCommandResult {
        val marker = "__NORTHSTAR_${sequence.incrementAndGet()}__"
        writer.write(command)
        writer.newLine()
        writer.write("printf '$marker%s\\n' \"\$?\"")
        writer.newLine()
        writer.flush()

        val output = StringBuilder()
        val deadline = android.os.SystemClock.elapsedRealtime() + 15_000L
        while (true) {
            while (!reader.ready()) {
                if (!process.isAlive) throw RootCommandException(R.string.root_ended)
                if (android.os.SystemClock.elapsedRealtime() >= deadline) {
                    process.destroy()
                    throw RootCommandException(R.string.root_timeout)
                }
                Thread.sleep(15L)
            }
            val line = reader.readLine() ?: throw RootCommandException(R.string.root_exit)
            if (line.startsWith(marker)) {
                return RootCommandResult(
                    exitCode = line.removePrefix(marker).toIntOrNull() ?: -1,
                    output = output.toString().trim(),
                )
            }
            if (output.isNotEmpty()) output.append('\n')
            output.append(line)
        }
    }

    override fun close() {
        try {
            writer.write("exit")
            writer.newLine()
            writer.flush()
        } catch (_: Exception) {
            // The process may already have exited after root was denied.
        }
        process.destroy()
    }

    companion object {
        fun open(): RootShellSession {
            val process = ProcessBuilder("su")
                .redirectErrorStream(true)
                .start()
            return RootShellSession(
                process = process,
                reader = process.inputStream.bufferedReader(),
                writer = process.outputStream.bufferedWriter(),
            )
        }
    }
}
