package com.lings.venera.source

import com.lings.venera.model.isCollectionSource

/** Shared by parsing, catalog admission and cached startup, before any source mutation commits. */
internal fun requireScriptSourceKey(key: String) {
    require(!isCollectionSource(key)) { "This source key is reserved for built-in collections" }
}
