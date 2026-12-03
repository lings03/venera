package com.lings.venera.i18n

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Invalidates the entire resource-consuming subtree after the platform locale changes.
 *
 * Compose Resources 1.12 reads the non-observable platform locale. A dynamic local or a
 * state read at the app root alone leaves otherwise skippable titles and navigation labels
 * unchanged. This local must remain static: changing its value recomposes the provider's
 * content even where the local is not read, preserving remembered navigation and scroll
 * state. A `key(locale)` around the content would discard that state instead.
 *
 * AppContainer applies the platform language before publishing ContentLocalization.state.
 */
internal val LocalResourceLocale = staticCompositionLocalOf { "" }
