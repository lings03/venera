package com.lings.venera.ui

import androidx.compose.runtime.compositionLocalOf
import com.lings.venera.AppContainer

val LocalAppContainer = compositionLocalOf<AppContainer> { error("App container is not available") }
