package com.lings.venera.core

actual fun platformLog(level: LogLevel, tag: String, message: String) {
    val line = "[${level.name.uppercase()}][$tag] $message"
    if (level == LogLevel.Error) {
        System.err.println(line)
    } else {
        println(line)
    }
}
