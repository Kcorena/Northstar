package com.kcorena.gpsjoystick.location

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.util.concurrent.atomic.AtomicLong

data class RootCommandResult(
    val exitCode: Int,
    val output: String,
)

class RootCommandException(message: String) : Exception(message)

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
                if (!process.isAlive) throw RootCommandException("Root 会话已退出")
                if (android.os.SystemClock.elapsedRealtime() >= deadline) {
                    process.destroy()
                    throw RootCommandException("Root 授权超时，请在 Magisk 中允许本应用后重试")
                }
                Thread.sleep(15L)
            }
            val line = reader.readLine() ?: throw RootCommandException("root shell 已意外退出")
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
