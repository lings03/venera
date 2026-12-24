package com.lings.venera.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DataSyncConfigTest {
    @Test
    fun syncDirectoryIsAppendedOnlyWhenMissing() {
        val addresses =
            mapOf(
                "https://dav.example" to "https://dav.example/venera",
                "https://dav.example/" to "https://dav.example/venera",
                " https://dav.example/dav/// " to "https://dav.example/dav/venera",
                "https://dav.example/dav/venera" to "https://dav.example/dav/venera",
                "https://dav.example/dav/venera///" to "https://dav.example/dav/venera",
                "https://dav.example/dav/Venera/" to "https://dav.example/dav/Venera",
                "https://dav.example/VENERA" to "https://dav.example/VENERA",
                "https://venera" to "https://venera/venera",
                "https://dav.example/venera_backup" to "https://dav.example/venera_backup/venera",
                "https://dav.example/my%20files/?key=1#section" to
                    "https://dav.example/my%20files/venera?key=1#section",
            )
        for ((input, expected) in addresses) {
            val normalized = DataSyncConfig(input, "user", "secret").normalized()
            assertEquals(DataSyncConfig(expected, "user", "secret"), normalized, input)
            assertEquals(normalized, normalized.normalized(), input)
        }
    }

    @Test
    fun invalidAddressesAreRejected() {
        for (input in listOf("", "dav.example/dav", "ftp://dav.example/dav")) {
            assertFailsWith<IllegalArgumentException>(input) { DataSyncConfig(input).normalized() }
        }
    }
}
