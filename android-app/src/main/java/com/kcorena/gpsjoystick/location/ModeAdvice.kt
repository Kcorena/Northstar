package com.kcorena.gpsjoystick.location

import java.io.File

// Match the executable lookup used by RootShellSession, without running su or
// querying installed apps. Visibility depends on the device and app profile.
internal fun rootToolVisible(path: String? = System.getenv("PATH")): Boolean =
    path.orEmpty().splitToSequence(File.pathSeparatorChar)
        .filter { File(it).isAbsolute }
        .any { directory ->
            val tool = File(directory, "su")
            try {
                tool.isFile && tool.canExecute()
            } catch (_: SecurityException) {
                false
            }
        }

internal enum class RootStatus { CHECKING, NOT_SEEN, VISIBLE, RUNNING, FAILED }

// Recommendations never change the user's selection. Prefer a working Android
// grant to a visible executable, which tells us nothing about authorization.
internal fun recommendMode(mockAllowed: Boolean, root: RootStatus): LocationMode? = when {
    root == RootStatus.RUNNING -> LocationMode.ROOT
    mockAllowed -> LocationMode.ANDROID
    root == RootStatus.CHECKING -> null
    root == RootStatus.VISIBLE -> LocationMode.ROOT
    else -> LocationMode.ANDROID
}
