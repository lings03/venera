package com.lings.venera.ui.pages

import com.lings.venera.model.SourceSettingDefinition
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SourceSettingsLogicTest {
    @Test
    fun detectsEveryEditableDraftAndIgnoresCallbacks() {
        val definitions =
            listOf(
                SourceSettingDefinition("enabled", "Enabled", "switch", JsonPrimitive(false)),
                SourceSettingDefinition("quality", "Quality", "select", JsonPrimitive("low")),
                SourceSettingDefinition("token", "Token", "text", JsonPrimitive("")),
                SourceSettingDefinition("refresh", "Refresh", "callback"),
            )
        val drafts =
            JsonObject(
                mapOf(
                    "enabled" to JsonPrimitive(true),
                    "quality" to JsonPrimitive("high"),
                    "token" to JsonPrimitive("secret"),
                    "refresh" to JsonPrimitive("ignored"),
                ),
            )

        assertEquals(
            listOf("enabled", "quality", "token"),
            changedSourceSettings(definitions, JsonObject(emptyMap()), drafts).map { definition -> definition.key },
        )
    }

    @Test
    fun treatsImplicitAndExplicitEmptyValuesAsTheSameDraft() {
        val definitions =
            listOf(
                SourceSettingDefinition("enabled", "Enabled", "switch"),
                SourceSettingDefinition("token", "Token", "text"),
            )
        val drafts =
            JsonObject(
                mapOf(
                    "enabled" to JsonPrimitive(false),
                    "token" to JsonPrimitive(""),
                ),
            )

        assertTrue(changedSourceSettings(definitions, JsonObject(emptyMap()), drafts).isEmpty())
    }

    @Test
    fun validatesTextDraftsWithoutBlockingNonTextSettings() {
        val textDefinition = SourceSettingDefinition("port", "Port", "text", validator = "\\d+")
        val switchDefinition = SourceSettingDefinition("enabled", "Enabled", "switch", validator = "never")

        assertTrue(sourceSettingDraftIsValid(textDefinition, valuesOf("port", "8080")))
        assertFalse(sourceSettingDraftIsValid(textDefinition, valuesOf("port", "invalid")))
        assertTrue(sourceSettingDraftIsValid(switchDefinition, valuesOf("enabled", "invalid")))
    }

    private fun valuesOf(
        key: String,
        value: String,
    ): JsonObject = JsonObject(mapOf(key to JsonPrimitive(value)))
}
