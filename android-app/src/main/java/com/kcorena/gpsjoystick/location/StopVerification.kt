package com.kcorena.gpsjoystick.location

// Only read provider headers. dumpsys also includes private location history.
internal const val PROVIDER_HEADERS =
    "dumpsys location | grep -E '^[[:space:]]*(gps|network) provider( \\[mock\\])?:[[:space:]]*$'"

internal fun verifyProviders(
    execute: (String) -> RootCommandResult,
    waitBeforeRetry: () -> Unit = { Thread.sleep(250L) },
) {
    var failure = "无法核实系统定位源"
    repeat(3) { attempt ->
        if (attempt > 0) waitBeforeRetry()
        val headers = execute(PROVIDER_HEADERS)
        val lines = headers.output.lineSequence().map { it.trim() }.toSet()
        if (headers.exitCode != 0 || "gps provider:" !in lines && "gps provider [mock]:" !in lines) {
            failure = "无法核实系统定位源"
            return@repeat
        }
        val mocked = listOf("gps", "network").filter { "$it provider [mock]:" in lines }
        if (mocked.isEmpty()) return
        failure = "系统仍在使用模拟定位源"
        if (attempt < 2) {
            RootLocationCommands.stop.filter { it.substringAfterLast(' ') in mocked }.forEach {
                if (execute(it).exitCode != 0) failure = "移除模拟定位源失败"
            }
        }
    }
    throw RootCommandException(failure)
}
