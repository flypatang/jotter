package io.github.flypatang.jotter.core.logging

internal actual fun stackFrames(failure: Throwable): List<String> =
    failure.stackTrace.map { it.toString() }
