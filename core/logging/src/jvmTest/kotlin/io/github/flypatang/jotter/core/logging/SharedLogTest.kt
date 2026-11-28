@file:OptIn(ExperimentalPathApi::class)

package io.github.flypatang.jotter.core.logging

import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.TimeUnit
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val WRITERS = 4
private const val LINES = 250

/** The log file as several processes share it, and its modes, on the JVM. */
class SharedLogTest {
    private val root = createTempDirectory("jotter-shared-log")
    private val logs = root.resolve("logs")

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun mode(path: java.nio.file.Path) =
        PosixFilePermissions.toString(Files.getPosixFilePermissions(path))

    private fun record(text: String) =
        LogRecord(Instant.fromEpochMilliseconds(0), LogLevel.INFO, "t", text, null)

    @Test
    fun theDirectoryAndFilesAreTheUsersAlone() {
        RotatingFileSink(logs.toOkioPath(), "cli").write(record("x"))
        assertEquals("rwx------", mode(logs))
        assertEquals("rw-------", mode(logs.resolve("cli.log")))
        assertEquals("rw-------", mode(logs.resolve("cli.lock")))
    }

    @Test
    fun widerModesOfOursAreNarrowed() {
        logs.createDirectories()
        Files.setPosixFilePermissions(logs, PosixFilePermissions.fromString("rwxr-xr-x"))
        val file = logs.resolve("cli.log")
        file.writeText("old\n")
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-r--r--"))
        RotatingFileSink(logs.toOkioPath(), "cli").write(record("x"))
        assertEquals("rwx------", mode(logs))
        assertEquals("rw-------", mode(file))
        // Rotated files keep the mode.
        RotatingFileSink(logs.toOkioPath(), "cli", maxFileBytes = 1).write(record("y"))
        assertEquals("rw-------", mode(logs.resolve("cli.1.log")))
    }

    @Test
    fun processesWritingAtOnceLoseAndCutNoLineWhileTheyRotate() {
        val output = runWriters(WRITERS, LINES)
        val lines =
            LogFiles(logs.toOkioPath())
                .recent("shared", Int.MAX_VALUE)
                .lines()
                .filter { it.isNotEmpty() }
        val line = Regex("""\S+ (\d+) INFO writer: line (\d+) [x]{100}""")
        assertTrue(lines.all(line::matches), lines.firstOrNull { !line.matches(it) })
        val byProcess = lines.groupBy { checkNotNull(line.matchEntire(it)).groupValues[1] }
        assertEquals(WRITERS, byProcess.size, output)
        byProcess.values.forEach { own ->
            // Each process's lines, all of them, in the order it wrote them.
            assertEquals(
                (0 until LINES).map(Int::toString),
                own.map { line.matchEntire(it)!!.groupValues[2] },
                output,
            )
        }
        assertTrue(Files.list(logs).count() > 2, "the log never rotated")
    }

    @Test
    fun processesThatCreateTheDirectoryAtOnceLoseNoFirstLine() {
        // Each round, every process waits until all are ready, then writes its one line into a
        // directory that none has made yet, so they all try to make it at once. A directory that
        // another process made first used to fail the write, and Logging dropped the line. Not
        // every round races, but a failure here points at making the directory.
        repeat(RACE_ROUNDS) { round ->
            val output = runWriters(RACE_WRITERS, 1, start = root.resolve("start-$round"))
            val lines =
                LogFiles(logs.toOkioPath())
                    .recent("shared")
                    .lines()
                    .filter { it.isNotEmpty() }
            assertEquals(RACE_WRITERS, lines.size, "round $round: $lines$output")
            logs.deleteRecursively()
        }
    }

    /**
     * Runs [count] processes of [LogWriterMain], each writing [lines] lines, and waits for them,
     * all of them within [TIMEOUT_SECONDS]. Given a [start] directory, they begin together once
     * every one is ready. Their output goes to files, not to this test's own, which Gradle reads.
     * Whatever is still running when this returns or throws is killed.
     *
     * @return What the processes printed, such as a line that one lost, for a failure's message.
     */
    private fun runWriters(
        count: Int,
        lines: Int,
        start: java.nio.file.Path? = null,
    ): String {
        val java = Path(System.getProperty("java.home"), "bin", "java").toString()
        val prefix = start?.fileName?.let { "$it-" }.orEmpty()
        val outputs = (1..count).map { root.resolve("writer-$prefix$it.out").toFile() }
        val printed = { outputs.joinToString("") { "\n${it.name}: ${it.readText()}" } }
        start?.createDirectories()
        val processes = mutableListOf<Process>()
        try {
            outputs.forEach { output ->
                val command =
                    listOfNotNull(
                        java,
                        "-cp",
                        System.getProperty("java.class.path"),
                        "io.github.flypatang.jotter.core.logging.LogWriterMainKt",
                        logs.toString(),
                        lines.toString(),
                        start?.toString(),
                    )
                processes +=
                    ProcessBuilder(command)
                        .redirectErrorStream(true)
                        .redirectOutput(output)
                        .start()
            }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS)
            val left = { (deadline - System.nanoTime()).coerceAtLeast(0) }
            if (start != null) {
                while (Files.list(start).use { it.count() } < count) {
                    assertTrue(left() > 0, "the writers never got ready${printed()}")
                    assertTrue(processes.all(Process::isAlive), "a writer ended early${printed()}")
                    Thread.sleep(READY_POLL_MILLIS)
                }
                start.resolve("go").createFile()
            }
            processes.forEach { process ->
                val ended = process.waitFor(left(), TimeUnit.NANOSECONDS)
                assertTrue(ended, "a writer hung${printed()}")
                assertEquals(0, process.exitValue(), printed())
            }
            return printed()
        } finally {
            processes.forEach { it.destroyForcibly() }
            processes.forEach { it.waitFor(KILL_SECONDS, TimeUnit.SECONDS) }
        }
    }

    private companion object {
        const val TIMEOUT_SECONDS = 120L
        const val KILL_SECONDS = 10L
        const val READY_POLL_MILLIS = 10L
        const val RACE_WRITERS = 8
        const val RACE_ROUNDS = 5
    }
}
