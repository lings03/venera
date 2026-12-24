package com.lings.venera.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DataSyncRevisionTest {
    @Test
    fun revisionedNamesStayInvisibleToTheFlutterApp() {
        // The Flutter app sorts names descending and parses `split('-')[1]` as its data version.
        // epochMs = day * 86_400_000, so at the same instant the epoch's leading digits are 0.864x the day's.
        listOf(1_000_080_000_000L, 1_763_164_800_000L, 4_102_444_800_000L).forEach { epoch ->
            val name = SyncFileNames.format(revision = 99_999, epochMillis = epoch, deviceTag = "abcd")
            val flutterName = "${epoch / 86_400_000}-3.venera"
            assertTrue(name < flutterName, "$name must sort below the Flutter name $flutterName")
        }
        val name = SyncFileNames.format(revision = 7, epochMillis = 1_763_164_800_000, deviceTag = "abcd")
        assertNull(name.split('-')[1].substringBefore('.').toLongOrNull())
        assertFalse(Regex("(?:\\d+|\\d+-\\d+)\\.venera").containsMatchIn(name))
    }

    @Test
    fun formatsAndParsesRevisionedNames() {
        val name = SyncFileNames.format(revision = 12, epochMillis = 1_731_650_000_000, deviceTag = "kdhapmbc")
        assertEquals("1731650000000-r12-kdhapmbc.json", name)
        val file = assertNotNull(SyncFileNames.parse(name, etag = "\"abc\""))
        assertTrue(file.isManifest)
        assertEquals(12L, file.revision)
        assertEquals(1_731_650_000_000L, file.timestamp)
        assertEquals("kdhapmbc", file.deviceTag)
        assertEquals("\"abc\"", file.etag)
        assertNull(file.legacyVersion)
    }

    @Test
    fun parsesLegacyAndTimestampNames() {
        val timestamp = assertNotNull(SyncFileNames.parse("1731650000000.venera"))
        assertEquals(1_731_650_000_000L, timestamp.timestamp)
        assertNull(timestamp.revision)
        assertNull(timestamp.legacyVersion)

        val legacy = assertNotNull(SyncFileNames.parse("20000-7.venera"))
        assertEquals(20_000L * MILLIS_PER_DAY, legacy.timestamp)
        assertEquals(7L, legacy.legacyVersion)
        assertNull(legacy.revision)

        assertNull(SyncFileNames.parse("1731650000000-r0-abc.venera"))
        assertNull(SyncFileNames.parse("1-2-3.venera"))
        assertNull(SyncFileNames.parse("notes.txt"))
        assertNull(SyncFileNames.parse("venera"))
    }

    @Test
    fun olderBuildsCannotMatchRevisionedNames() {
        val oldPattern = Regex("(?:\\d+|\\d+-\\d+)\\.venera", RegexOption.IGNORE_CASE)
        repeat(50) { index ->
            val tag = SyncFileNames.deviceTag("${index}0f9e8d7-c6b5-a4f3-e2d1-${index}c0b9a8f7e6d")
            val name = SyncFileNames.format(index + 1L, 1_731_650_000_000L + index, tag)
            val xml = "<d:response><d:href>/dav/venera/$name</d:href></d:response>"
            assertNull(oldPattern.find(xml), name)
        }
    }

    @Test
    fun deviceTagUsesOnlyLetters() {
        val tag = SyncFileNames.deviceTag("0123abcd-ef45-6789-0000-000000000000")
        assertEquals("abcdklmn", tag)
        assertTrue(tag.all { it in 'a'..'z' })
        assertEquals("x", SyncFileNames.deviceTag(""))
    }

    @Test
    fun ordersByRevisionThenTimeAndRanksOldFormatsLowest() {
        val files =
            listOf(
                "1000-r2-aaaa.venera",
                // A fast clock must not win against a higher revision.
                "9999999999999-r1-bbbb.venera",
                "500-r3-cccc.venera",
                "600-r3-aaaa.venera",
                "9999999999999.venera",
                "99999-9.venera",
            ).map { name -> assertNotNull(SyncFileNames.parse(name)) }

        assertEquals(
            listOf(
                "99999-9.venera",
                "9999999999999.venera",
                "9999999999999-r1-bbbb.venera",
                "1000-r2-aaaa.venera",
                "500-r3-cccc.venera",
                "600-r3-aaaa.venera",
            ),
            files.sortedWith(REMOTE_FILE_COMPARATOR).map(RemoteSyncFile::name),
        )
    }

    @Test
    fun keepsLegacyOrderingBetweenOldFormats() {
        val files =
            listOf("20000-3.venera", "20000-5.venera", "${20_000L * MILLIS_PER_DAY}.venera", "19999-9.venera")
                .map { name -> assertNotNull(SyncFileNames.parse(name)) }
        assertEquals(
            listOf("19999-9.venera", "20000-3.venera", "20000-5.venera", "${20_000L * MILLIS_PER_DAY}.venera"),
            files.sortedWith(REMOTE_FILE_COMPARATOR).map(RemoteSyncFile::name),
        )
    }

    @Test
    fun nextRevisionExceedsLocalAndRemote() {
        val remote = listOf("1-r4-aaaa.venera", "1731650000000.venera").map { assertNotNull(SyncFileNames.parse(it)) }
        assertEquals(5L, nextSyncRevision(knownRevision = 2, remoteFiles = remote))
        assertEquals(8L, nextSyncRevision(knownRevision = 7, remoteFiles = remote))
        assertEquals(1L, nextSyncRevision(knownRevision = 0, remoteFiles = emptyList()))
        assertEquals(1L, nextSyncRevision(knownRevision = 0, remoteFiles = remote.drop(1)))
    }

    @Test
    fun inSyncDecisionUsesRevisionAndFileIdentity() {
        val remote = assertNotNull(SyncFileNames.parse("100-r5-aaaa.venera", etag = "\"e1\""))
        val fresh = SyncRevisionState(server = "s")

        assertTrue(shouldDownloadRemote(remote, fresh, legacyDataVersion = 0, lastSyncTime = Long.MAX_VALUE))
        // The file this device uploaded or applied is current, whatever any clock says.
        val applied = fresh.recording(remote)
        assertEquals(5L, applied.revision)
        assertFalse(shouldDownloadRemote(remote, applied, 0, 0))
        // Same name with an unknown ETag on either side still counts as the same file.
        assertFalse(shouldDownloadRemote(remote.copy(etag = null), applied, 0, 0))
        assertFalse(shouldDownloadRemote(remote.copy(etag = "W/\"e1\""), applied, 0, 0))
        // Same name rewritten in place: a different ETag means new content.
        assertTrue(shouldDownloadRemote(remote.copy(etag = "\"e2\""), applied, 0, 0))
        // A concurrent upload with the same revision that wins the tie-break is downloaded.
        val rival = assertNotNull(SyncFileNames.parse("101-r5-bbbb.venera"))
        assertTrue(shouldDownloadRemote(rival, applied, 0, 0))
        // This device is ahead of the remote.
        val ahead = applied.copy(revision = 6, fileName = "50-r6-aaaa.venera", etag = null)
        assertFalse(shouldDownloadRemote(remote, ahead, 0, 0))
        assertTrue(shouldDownloadRemote(assertNotNull(SyncFileNames.parse("1-r7-cccc.venera")), ahead, 0, 0))
    }

    @Test
    fun oldFormatsUseLegacyRulesOnlyBeforeTheFirstRevision() {
        val legacy = assertNotNull(SyncFileNames.parse("20000-7.venera"))
        val timestamp = assertNotNull(SyncFileNames.parse("1000.venera"))
        val fresh = SyncRevisionState(server = "s")

        assertFalse(shouldDownloadRemote(legacy, fresh, legacyDataVersion = 7, lastSyncTime = 0))
        assertTrue(shouldDownloadRemote(legacy, fresh, legacyDataVersion = 6, lastSyncTime = 0))
        assertFalse(shouldDownloadRemote(timestamp, fresh, legacyDataVersion = 0, lastSyncTime = 1000))
        assertTrue(shouldDownloadRemote(timestamp, fresh, legacyDataVersion = 0, lastSyncTime = 999))
        assertFalse(shouldDownloadRemote(timestamp, fresh.recording(timestamp), 0, 0))

        val revisioned = fresh.copy(revision = 3, fileName = "1-r3-aaaa.venera")
        assertFalse(shouldDownloadRemote(legacy, revisioned, legacyDataVersion = 0, lastSyncTime = 0))
        assertFalse(shouldDownloadRemote(timestamp, revisioned, legacyDataVersion = 0, lastSyncTime = 0))
    }

    @Test
    fun laggingDeviceMustDownloadBeforeAutoUpload() {
        val mine = assertNotNull(SyncFileNames.parse("100-r3-aaaa.venera"))
        val state = SyncRevisionState(server = "s").recording(mine)

        assertFalse(mustDownloadBeforeAutoUpload(null, state))
        assertFalse(mustDownloadBeforeAutoUpload(mine, state))
        assertTrue(mustDownloadBeforeAutoUpload(assertNotNull(SyncFileNames.parse("1-r4-bbbb.venera")), state))
        assertTrue(mustDownloadBeforeAutoUpload(assertNotNull(SyncFileNames.parse("1-r3-bbbb.venera")), state))
        assertFalse(mustDownloadBeforeAutoUpload(assertNotNull(SyncFileNames.parse("1-r2-bbbb.venera")), state))
        // Files of older builds never block uploads; revisioned uploads outrank them anyway.
        assertFalse(mustDownloadBeforeAutoUpload(assertNotNull(SyncFileNames.parse("99999-9.venera")), state))
        assertFalse(
            mustDownloadBeforeAutoUpload(
                assertNotNull(SyncFileNames.parse("9999999999999.venera")),
                SyncRevisionState(server = "s"),
            ),
        )
    }

    @Test
    fun parsesPropfindResponsesWithEtags() {
        val xml =
            """
            <?xml version="1.0" encoding="utf-8"?>
            <D:multistatus xmlns:D="DAV:" xmlns:lp1="DAV:">
              <D:response>
                <D:href>/remote.php/dav/files/me/venera/</D:href>
                <D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype>
                <lp1:getetag>"dir"</lp1:getetag></D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat>
              </D:response>
              <D:response>
                <D:href>https://dav.example.com/remote.php/dav/files/me/venera/1731650000000-r12-kdhapmbc.venera</D:href>
                <D:propstat><D:prop>
                  <D:getlastmodified>Fri, 15 Nov 2024 06:33:20 GMT</D:getlastmodified>
                  <lp1:getetag>&quot;5f2-61a&quot;</lp1:getetag>
                </D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat>
              </D:response>
              <D:response>
                <D:href>/remote.php/dav/files/me/venera/1731000000000.venera</D:href>
                <D:propstat><D:prop><D:getetag/></D:prop><D:status>HTTP/1.1 404 Not Found</D:status></D:propstat>
              </D:response>
              <D:response><D:href>/remote.php/dav/files/me/venera/20000-7.venera</D:href>
                <D:propstat><D:prop><D:getetag>W/"weak"</D:getetag></D:prop></D:propstat></D:response>
              <D:response><D:href>/remote.php/dav/files/me/venera/notes%20(1).txt</D:href></D:response>
              <D:responsedescription>done</D:responsedescription>
            </D:multistatus>
            """.trimIndent()

        val files = parsePropfindSyncFiles(xml).associateBy(RemoteSyncFile::name)

        assertEquals(setOf("1731650000000-r12-kdhapmbc.venera", "1731000000000.venera", "20000-7.venera"), files.keys)
        assertEquals("\"5f2-61a\"", files.getValue("1731650000000-r12-kdhapmbc.venera").etag)
        assertEquals(12L, files.getValue("1731650000000-r12-kdhapmbc.venera").revision)
        assertNull(files.getValue("1731000000000.venera").etag)
        assertEquals("W/\"weak\"", files.getValue("20000-7.venera").etag)
    }

    @Test
    fun parsesDefaultNamespaceAndEncodedHrefs() {
        val xml =
            "<multistatus xmlns=\"DAV:\"><response><href>/dav/venera/10-r3-abcd.venera?x=1</href>" +
                "<propstat><prop><getetag>\"e\"</getetag></prop></propstat></response>" +
                "<response><href>/dav/venera/11%2Dr4%2Dabcd.venera</href></response></multistatus>"

        val files = parsePropfindSyncFiles(xml)

        assertEquals(listOf("10-r3-abcd.venera", "11-r4-abcd.venera"), files.map(RemoteSyncFile::name))
        assertEquals("\"e\"", files.first().etag)
    }

    @Test
    fun fallsBackToNameScanWithoutResponseElements() {
        val files = parsePropfindSyncFiles("garbage 1-r5-abcd.venera and 1000.venera and 20000-1.venera")
        assertEquals(
            setOf("1-r5-abcd.venera", "1000.venera", "20000-1.venera"),
            files.map(RemoteSyncFile::name).toSet(),
        )
    }

    @Test
    fun wholeSnapshotRevisionsStillParseNextToManifests() {
        val whole = assertNotNull(SyncFileNames.parse("1731650000000-r11-kdhapmbc.venera"))
        assertFalse(whole.isManifest)
        assertEquals(11L, whole.revision)
        val files = parsePropfindSyncFiles("garbage 1-r5-abcd.json and 1-r4-abcd.venera")
        assertEquals(setOf("1-r5-abcd.json", "1-r4-abcd.venera"), files.map(RemoteSyncFile::name).toSet())
    }

    @Test
    fun parsesChunkListingWithModificationTimes() {
        val hash = "0123456789abcdef".repeat(4)
        val other = "f".repeat(64)
        val oneDigitDay = "e".repeat(64)
        val xml =
            """
            <D:multistatus xmlns:D="DAV:">
              <D:response><D:href>/dav/venera/chunks/</D:href></D:response>
              <D:response><D:href>/dav/venera/chunks/$hash.json.gz</D:href>
                <D:propstat><D:prop><D:getlastmodified>Fri, 15 Nov 2024 06:33:20 GMT</D:getlastmodified>
                </D:prop></D:propstat></D:response>
              <D:response><D:href>/dav/venera/chunks/$other.json.gz</D:href></D:response>
              <D:response><D:href>/dav/venera/chunks/$oneDigitDay.json.gz</D:href>
                <D:propstat><D:prop><D:getlastmodified>Tue, 5 Nov 2024 06:33:20 GMT</D:getlastmodified>
                </D:prop></D:propstat></D:response>
              <D:response><D:href>/dav/venera/chunks/notes.txt</D:href></D:response>
            </D:multistatus>
            """.trimIndent()

        val chunks = parsePropfindSyncChunks(xml).associateBy(RemoteSyncChunk::hash)

        assertEquals(setOf(hash, other, oneDigitDay), chunks.keys)
        assertEquals(1_731_652_400_000L, chunks.getValue(hash).lastModified)
        assertNull(chunks.getValue(other).lastModified)
        assertEquals(1_731_652_400_000L - 10 * MILLIS_PER_DAY, chunks.getValue(oneDigitDay).lastModified)
    }

    @Test
    fun vacuumIntoNeedsSqlite327() {
        assertTrue(isVacuumIntoSupported("3.27.0"))
        assertTrue(isVacuumIntoSupported("3.51.3"))
        assertTrue(isVacuumIntoSupported("4.0.0"))
        assertFalse(isVacuumIntoSupported("3.22.0"))
        assertFalse(isVacuumIntoSupported("3.26.9"))
        assertFalse(isVacuumIntoSupported("garbage"))
    }
}
