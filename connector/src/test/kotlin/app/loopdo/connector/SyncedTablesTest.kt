package app.loopdo.connector

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class SyncedTablesTest {
    /** The names under `streams:` in the sync rules the app's PowerSync instance runs. */
    private val allStreams = File("../powersync/sync-config.yaml").readLines()
        .dropWhile { it != "streams:" }.drop(1)
        .mapNotNull { Regex("^  ([a-z_]+):\\s*$").find(it)?.groupValues?.get(1) }
        .toSet()

    @Test
    fun `the connector asks for everything except the journal and the device list, and for nothing that isn't there`() {
        assertEquals(setOf("journal_entries", "journal_lines", "journal_photos", "device_presence"), allStreams - CONNECTOR_STREAMS.toSet())
        assertEquals(emptySet(), CONNECTOR_STREAMS.toSet() - allStreams)
    }
}
