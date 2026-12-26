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

    /** The journal and what the owner tracks (water, sleep, food, books, money, goals) stay on their own devices. */
    private val private = setOf(
        "journal_entries", "journal_lines", "journal_photos", "device_presence",
        "tracker_targets", "water_logs", "sleep_logs", "food_logs", "books", "book_reads", "reading_logs", "money_categories", "spends", "friends", "spend_shares", "friend_payments", "goals", "goal_links", "weigh_ins",
    )

    @Test
    fun `the connector asks for everything except what is private, and for nothing that isn't there`() {
        assertEquals(private, allStreams - CONNECTOR_STREAMS.toSet())
        assertEquals(emptySet(), CONNECTOR_STREAMS.toSet() - allStreams)
    }
}
