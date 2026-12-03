package com.lings.venera.settings

import com.lings.venera.core.AppJson
import com.lings.venera.ui.pages.readerTapDiagramEditRegion
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals

class ReaderTapZonesTest {
    private fun tap(
        zones: ReaderTapZones,
        x: Float,
        y: Float,
    ): ReaderTapResult = readerTapResult(x * 100F, y * 200F, 100F, 200F, zones)

    @Test
    fun autoKeepsTheOriginalHorizontalSplit() {
        val zones = AppSettings().readerTapLayout(vertical = false, rightToLeft = false)
        assertEquals(ReaderTapResult.Previous, tap(zones, 0.1F, 0.05F))
        assertEquals(ReaderTapResult.Previous, tap(zones, 0.31F, 0.95F))
        assertEquals(ReaderTapResult.Menu, tap(zones, 0.32F, 0.5F))
        assertEquals(ReaderTapResult.Menu, tap(zones, 0.5F, 0.05F))
        assertEquals(ReaderTapResult.Menu, tap(zones, 0.68F, 0.95F))
        assertEquals(ReaderTapResult.Next, tap(zones, 0.69F, 0.5F))
    }

    @Test
    fun autoKeepsTheOriginalVerticalSplit() {
        val zones = AppSettings().readerTapLayout(vertical = true, rightToLeft = false)
        assertEquals(ReaderTapResult.Previous, tap(zones, 0.05F, 0.1F))
        assertEquals(ReaderTapResult.Previous, tap(zones, 0.95F, 0.1F))
        assertEquals(ReaderTapResult.Menu, tap(zones, 0.05F, 0.5F))
        assertEquals(ReaderTapResult.Menu, tap(zones, 0.95F, 0.5F))
        assertEquals(ReaderTapResult.Next, tap(zones, 0.5F, 0.9F))
        assertEquals(ReaderTapResult.Next, tap(zones, 0.01F, 0.99F))
    }

    @Test
    fun rightToLeftMirrorsSides() {
        val zones = AppSettings().readerTapLayout(vertical = false, rightToLeft = true)
        assertEquals(ReaderTapResult.Next, tap(zones, 0.1F, 0.5F))
        assertEquals(ReaderTapResult.Previous, tap(zones, 0.9F, 0.5F))
        // Top and bottom are never mirrored.
        val lShape =
            AppSettings(readerTapZonePreset = ReaderTapPreset.LShape.storageValue)
                .readerTapLayout(vertical = false, rightToLeft = true)
        assertEquals(ReaderTapResult.Previous, tap(lShape, 0.5F, 0.1F))
        assertEquals(ReaderTapResult.Next, tap(lShape, 0.5F, 0.9F))
    }

    @Test
    fun sidesWinCornersUnlessTheyAreUnused() {
        val lShape = ReaderTapPreset.LShape.zones(ReaderTapZones(), vertical = false)
        assertEquals(ReaderTapResult.Next, tap(lShape, 0.9F, 0.1F))
        assertEquals(ReaderTapResult.Previous, tap(lShape, 0.1F, 0.9F))
        assertEquals(ReaderTapResult.Previous, tap(lShape, 0.5F, 0.1F))
        assertEquals(ReaderTapResult.Menu, tap(lShape, 0.5F, 0.5F))

        val edges = ReaderTapPreset.Edges.zones(ReaderTapZones(), vertical = true)
        assertEquals(ReaderTapResult.Next, tap(edges, 0.1F, 0.95F))
        assertEquals(ReaderTapResult.Previous, tap(edges, 0.5F, 0.95F))
        assertEquals(ReaderTapResult.Menu, tap(edges, 0.5F, 0.1F))

        val topOnly =
            ReaderTapZones(ReaderTapAction.None, ReaderTapAction.Next, ReaderTapAction.Previous, ReaderTapAction.None)
        assertEquals(ReaderTapResult.Previous, tap(topOnly, 0.1F, 0.1F))
        assertEquals(ReaderTapResult.Next, tap(topOnly, 0.9F, 0.1F))
        assertEquals(ReaderTapResult.Menu, tap(topOnly, 0.1F, 0.9F))
    }

    @Test
    fun presetsIgnoreCustomZonesAndCustomUsesThem() {
        val custom =
            ReaderTapZones(ReaderTapAction.Next, ReaderTapAction.None, ReaderTapAction.None, ReaderTapAction.Previous)
        val settings = AppSettings(readerTapZonePreset = "custom", readerTapZones = custom)
        assertEquals(custom, settings.readerTapLayout(vertical = true, rightToLeft = false))
        assertEquals(
            ReaderTapPreset.LeftRight.zones(custom, vertical = true),
            settings.copy(readerTapZonePreset = "leftRight").readerTapLayout(vertical = true, rightToLeft = false),
        )
    }

    @Test
    fun displayLayoutRoundTripsToStoredZones() {
        val stored =
            ReaderTapZones(ReaderTapAction.Next, ReaderTapAction.None, ReaderTapAction.Previous, ReaderTapAction.None)
        val settings =
            AppSettings(readerTapZonePreset = "custom", readerTapZones = stored, reverseTapToTurnPages = true)
        val display = settings.readerTapDisplayLayout(vertical = false, rightToLeft = true)
        assertEquals(ReaderTapAction.Previous, display.action(ReaderTapRegion.Right))
        assertEquals(ReaderTapAction.Next, display.action(ReaderTapRegion.Top))
        assertEquals(stored, storedReaderTapZones(display, rightToLeft = true, reversed = true))
    }

    @Test
    fun diagramCellsEditTheirOwningRegion() {
        val leftRight = ReaderTapPreset.LeftRight.zones(ReaderTapZones(), vertical = false)
        assertEquals(ReaderTapRegion.Left, readerTapDiagramEditRegion(-1, -1, leftRight))
        assertEquals(ReaderTapRegion.Top, readerTapDiagramEditRegion(0, -1, leftRight))
        assertEquals(null, readerTapDiagramEditRegion(0, 0, leftRight))
        val topBottom = ReaderTapPreset.TopBottom.zones(ReaderTapZones(), vertical = false)
        assertEquals(ReaderTapRegion.Bottom, readerTapDiagramEditRegion(1, 1, topBottom))
        assertEquals(ReaderTapRegion.Right, readerTapDiagramEditRegion(1, 0, topBottom))
        assertEquals(ReaderTapAction.Previous, ReaderTapAction.None.cycled())
    }

    @Test
    fun unknownStoredValuesFallBack() {
        val json =
            buildJsonObject {
                put("readerTapZonePreset", "spiral")
                put(
                    "readerTapZones",
                    buildJsonObject {
                        put("left", JsonPrimitive("sideways"))
                        put("right", JsonPrimitive("NEXT"))
                    },
                )
            }
        val settings = AppJson.decodeFromJsonElement(AppSettings.serializer(), json).normalized()
        assertEquals("auto", settings.readerTapZonePreset)
        assertEquals(
            ReaderTapZones(ReaderTapAction.None, ReaderTapAction.Next, ReaderTapAction.None, ReaderTapAction.None),
            settings.readerTapZones,
        )
    }

    @Test
    fun comicOverridesCarryTapZones() {
        val custom =
            ReaderTapZones(ReaderTapAction.Next, ReaderTapAction.Next, ReaderTapAction.None, ReaderTapAction.None)
        val settings =
            AppSettings()
                .withComicReaderSettingsEnabled("comic", "source", true)
                .withReaderSetting(
                    "readerTapZones",
                    AppJson.encodeToJsonElement(ReaderTapZones.serializer(), custom),
                    "comic",
                    "source",
                ).withReaderSetting("readerTapZonePreset", JsonPrimitive("custom"), "comic", "source")
        assertEquals(custom, settings.effectiveReaderSettings("comic", "source").readerTapZones)
        assertEquals("auto", settings.effectiveReaderSettings("other", "source").readerTapZonePreset)
    }
}
