package com.lings.venera.core

import android.util.Log

actual fun platformLog(level: LogLevel, tag: String, message: String) {
    when (level) {
        LogLevel.Error -> Log.e(tag, message)
        LogLevel.Warning -> Log.w(tag, message)
        LogLevel.Info -> Log.i(tag, message)
    }
}
