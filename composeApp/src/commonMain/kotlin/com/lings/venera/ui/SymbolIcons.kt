package com.lings.venera.ui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector
import java.util.concurrent.ConcurrentHashMap

private val symbolVectors = ConcurrentHashMap<String, ImageVector>()

/** Static vector of a built-in symbol; cached because [toImageVector] rebuilds the path on every call. */
val VariableSymbol.vector: ImageVector
    get() = symbolVectors.getOrPut(name) { toImageVector(defaultSize = 28.dp) }
