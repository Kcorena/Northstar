package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.R

// Only read provider headers. dumpsys also includes private location history.
internal const val PROVIDER_HEADERS =
    "dumpsys location | grep -E '^[[:space:]]*(gps|network) provider( \\[mock\\])?:[[:space:]]*$'"

internal fun verifyProviders(
    execute: (String) -> RootCommandResult,
    waitBeforeRetry: () -> Unit = { Thread.sleep(250L) },
) {
    var failure = R.string.check_providers
    repeat(3) { attempt ->
        if (attempt > 0) waitBeforeRetry()
        val headers = execute(PROVIDER_HEADERS)
        val lines = headers.output.lineSequence().map { it.trim() }.toSet()
        if (headers.exitCode != 0 || "gps provider:" !in lines && "gps provider [mock]:" !in lines) {
            failure = R.string.check_providers
            return@repeat
        }
        val mocked = listOf("gps", "network").filter { "$it provider [mock]:" in lines }
        if (mocked.isEmpty()) return
        failure = R.string.mock_provider
        if (attempt < 2) {
            RootLocationCommands.stop.filter { it.substringAfterLast(' ') in mocked }.forEach {
                if (execute(it).exitCode != 0) failure = R.string.remove_failed
            }
        }
    }
    throw RootCommandException(failure)
}
