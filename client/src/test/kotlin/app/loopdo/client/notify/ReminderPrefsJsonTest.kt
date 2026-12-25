package app.loopdo.client.notify


import app.loopdo.shared.life.Tracker
import app.loopdo.shared.remind.ReminderPrefs
import java.time.Duration
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** profiles.settings JSON → the owner's reminder settings (M9); anything missing or odd = the M7 defaults. */
class ReminderPrefsJsonTest {
    @Test fun missingOrBrokenIsDefaults() {
        assertEquals(ReminderPrefs(), reminderPrefsFromSettings(null))
        assertEquals(ReminderPrefs(), reminderPrefsFromSettings("{}"))
        assertEquals(ReminderPrefs(), reminderPrefsFromSettings("not json"))
        assertEquals(ReminderPrefs(), reminderPrefsFromSettings("""{"reminders":"x"}"""))
    }

    /** A tracker rings only when it is tracked and its reminder is on, also when no other reminder was ever changed. */
    @Test fun trackersThatAreOnRing() {
        val p = reminderPrefsFromSettings("""{"trackers":{"on":{"food":false},"pings":{"water":{"on":true,"at":"15:30"},"food":{"on":true,"at":"21:00"},"sleep":{"on":false,"at":"09:00"}}}}""")
        assertEquals(ReminderPrefs(trackers = mapOf(Tracker.WATER to LocalTime.of(15, 30))), p)
    }

    @Test fun readsEveryKey() {
        val p = reminderPrefsFromSettings("""{"theme":"x","reminders":{"habits":false,"tasks":true,"journal":{"on":true,"at":"22:30"},"dayEnd":{"on":false,"leadMinutes":120},"weekReview":{"on":true,"at":"19:00"}}}""")
        assertEquals(ReminderPrefs(habits = false, journalAt = LocalTime.of(22, 30), dayEnd = false, dayEndLead = Duration.ofMinutes(120), weekReviewAt = LocalTime.of(19, 0)), p)
    }
}
