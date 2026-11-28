package io.github.flypatang.jotter.core.logging

import okio.IOException
import okio.Path.Companion.toPath
import java.nio.file.Files
import java.nio.file.Paths

private const val START_TIMEOUT_MILLIS = 60_000L

/**
 * A process of [SharedLogTest]: writes the given number of lines to the log `shared` in the given
 * directory, through a sink of its own, as a CLI command does. Files are small and many are kept,
 * so it rotates often and nothing is deleted.
 *
 * Logging drops a line whose write throws, so this process says on stderr which line it lost and
 * why, for the test to show. Given a third argument, a directory, it first creates `ready-<pid>`
 * there and then waits for `go` to appear, so that the test can start every process's first line
 * at once.
 */
fun main(args: Array<String>) {
    val file = RotatingFileSink(args[0].toPath(), "shared", maxFileBytes = 4_096, files = 1_000)
    val sink =
        LogSink { record ->
            try {
                file.write(record)
            } catch (failure: IOException) {
                System.err.println("Lost \"${record.message.take(20)}\": $failure")
                throw failure
            }
        }
    args.getOrNull(2)?.let(::awaitStart)
    Logging.install(sink, LogLevel.INFO)
    val log = Logger("writer")
    repeat(args[1].toInt()) { log.info { "line $it " + "x".repeat(100) } }
}

/**
 * Spins rather than sleeps, so that the processes leave their wait as close together as they
 * can. The process id, which the first line needs, is read before.
 */
private fun awaitStart(directory: String) {
    Files.createFile(Paths.get(directory, "ready-$processId"))
    val go = Paths.get(directory, "go")
    val deadline = System.currentTimeMillis() + START_TIMEOUT_MILLIS
    while (!Files.exists(go)) {
        check(System.currentTimeMillis() < deadline) { "Never told to start" }
        Thread.onSpinWait()
    }
}
