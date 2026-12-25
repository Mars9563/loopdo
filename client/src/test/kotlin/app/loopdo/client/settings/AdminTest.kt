package app.loopdo.client.settings

import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AdminTest {
    private val now = Instant.parse("2026-12-25T12:00:00Z")

    @Test fun readsWhatTheServerSays() {
        assertEquals(listOf(Invited("a@b.c", now)), parseInvites("""[{"email":"a@b.c","since":"2026-12-25T12:00:00Z"}]"""))
        val (me, other) = parseAccounts("""[{"email":"a@b.c","joined":"2026-12-25T12:00:00Z","lastSync":"2026-12-25T12:00:00Z","admin":true},{"email":"d@e.f","joined":"2026-12-25T12:00:00Z","lastSync":null,"admin":false}]""")
        assertEquals(true, me.admin); assertEquals(now, me.lastSync); assertEquals(false, other.admin); assertNull(other.lastSync)
        assertEquals(ServerHealth(now, null), parseHealth("""{"serverTime":"2026-12-25T12:00:00Z","lastBackup":null}"""))
    }

    @Test fun warnsWhenNoBackupCame() {
        fun line(hours: Long) = backupLine(ServerHealth(now, now.minus(Duration.ofHours(hours))))
        assertEquals("Backed up 9 hours ago" to false, line(9)); assertEquals("Backed up 2 days ago" to true, line(48))
        assertEquals("No backup reported yet" to true, backupLine(ServerHealth(now, null))); assertEquals("1 hour ago", ago(Duration.ofMinutes(61)))
    }
}
