package io.chronoscore

import java.util.Base64

/**
 * Keeps the display awake on the desktop while a match is played. The JVM has no API for it, so
 * a small helper process holds the request with the operating system's own tool, and lets go
 * when it is stopped or its input closes (including when Chronoscore exits or crashes):
 *
 * - Windows: PowerShell calls SetThreadExecutionState(ES_CONTINUOUS | ES_DISPLAY_REQUIRED | ES_SYSTEM_REQUIRED).
 * - Linux: systemd-inhibit holds an idle and sleep lock.
 * - macOS: caffeinate.
 *
 * Best effort: where the tool is missing nothing happens, and the screen sleeps as usual.
 */
internal class ScreenAwake(private val os: String = System.getProperty("os.name").orEmpty()) : AutoCloseable {
    private var helper: Process? = null

    @Synchronized
    fun set(on: Boolean) {
        val running = helper?.isAlive == true
        if (on && !running) helper = start()
        if (!on) release()
    }

    @Synchronized
    override fun close() = release()

    private fun start(): Process? {
        val command = command() ?: return null
        return runCatching {
            ProcessBuilder(command)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }.getOrNull()
    }

    private fun release() {
        val process = helper ?: return
        helper = null
        // Closing its input ends the helper; destroy covers one that doesn't read it.
        runCatching { process.outputStream.close() }
        process.destroy()
    }

    internal fun command(): List<String>? = when {
        os.startsWith("Windows", ignoreCase = true) -> listOf(
            "powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encode(WINDOWS_SCRIPT),
        )
        os.contains("Linux", ignoreCase = true) -> listOf(
            "systemd-inhibit", "--what=idle:sleep", "--who=Chronoscore", "--why=Match in progress", "--mode=block", "cat",
        )
        os.contains("Mac", ignoreCase = true) -> listOf(
            "caffeinate", "-d", "-i", "-w", ProcessHandle.current().pid().toString(),
        )
        else -> null
    }

    private companion object {
        /** The request lasts as long as the thread that made it, which waits here for its input to close. */
        val WINDOWS_SCRIPT = """
            ${'$'}k = Add-Type -Name Awake -Namespace Chronoscore -PassThru -MemberDefinition '[DllImport("kernel32.dll")] public static extern uint SetThreadExecutionState(uint flags);'
            [void]${'$'}k::SetThreadExecutionState([uint32]2147483651)
            [void][Console]::In.ReadLine()
        """.trimIndent()

        /** PowerShell's -EncodedCommand takes Base64 of UTF-16LE, which sidesteps Windows argument quoting. */
        fun encode(script: String): String = Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
    }
}
