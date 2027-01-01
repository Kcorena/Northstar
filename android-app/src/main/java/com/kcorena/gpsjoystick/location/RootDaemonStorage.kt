package com.kcorena.gpsjoystick.location

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class RootDaemonStorage(filesDir: File) {
    val directory = File(filesDir, "root-daemon").apply { mkdirs() }
    val controlFile = File(directory, "control")
    val stateFile = File(directory, "state")
    val errorFile = File(directory, "error")
    val pidFile = File(directory, "pid")
    val repositionFile = File(directory, "reposition")
    val routeFile = File(directory, "route")
    private val fixDeadline = File(directory, "device-fix-until")
    private val fixReady = File(directory, "device-fix-ready")

    fun setFixDeadline(deadline: Long) {
        if (deadline != 0L) fixReady.writeText("")
        writeAtomically(fixDeadline, deadline.toString())
    }

    fun releasedFor(deadline: Long): Boolean =
        deadline > 0L && fixReady.readText().toLongOrNull() == deadline

    init {
        listOf(controlFile, stateFile, errorFile, pidFile, repositionFile, routeFile).forEach {
            it.createNewFile()
        }
    }

    fun writeControl(control: DaemonControl) {
        writeAtomically(controlFile, control.encode())
    }

    fun writeReposition(reposition: DaemonReposition) {
        writeAtomically(repositionFile, reposition.encode())
    }

    fun writeRoute(route: DaemonRoute) {
        writeAtomically(routeFile, route.encode())
    }

    fun writeInitialState(snapshot: DaemonSnapshot) {
        if (readSnapshot() == null) {
            writeSnapshot(snapshot)
        }
    }

    fun writeSnapshot(snapshot: DaemonSnapshot) {
        stateFile.writeText(snapshot.encode())
    }

    fun readSnapshot(): DaemonSnapshot? = runCatching {
        DaemonSnapshot.decode(stateFile.readText())
    }.getOrNull()

    fun readError(): String? = runCatching {
        errorFile.readText().trim().ifBlank { null }
    }.getOrNull()

    fun clearError() {
        errorFile.writeText("")
    }

    private fun writeAtomically(target: File, value: String) {
        val temporary = File(target.parentFile, "${target.name}.tmp")
        temporary.writeText(value)
        Files.move(temporary.toPath(), target.toPath(),
            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
