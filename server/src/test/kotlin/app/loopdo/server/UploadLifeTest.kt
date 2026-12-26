package app.loopdo.server

import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The life features (0014): what the phone and laptop may write, and what only the admin may see. Each test has its own account. */
class UploadLifeTest {
    private val secret = "test-anchor-secret-32-bytes-long!!".toByteArray()
    private var now = Instant.parse("2026-12-25T06:30:00Z") // Fri 25 dec 12:00 IST
    private val u = UUID.randomUUID()
    private val email = "$u@test.local"

    private fun app(admin: Boolean = false, block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        TestDb.admin(
            """insert into auth.users (id, email, aud, role) values ('$u', '$email', 'authenticated', 'authenticated');
               insert into public.day_settings_versions (user_id, effective_at, time_zone, day_end) values ('$u', 'epoch', 'Asia/Kolkata', '04:00');
               update public.profiles set is_admin = $admin where id = '$u';""",
        )
        application { loopdoModule(Deps(Db(TestDb.apiDataSource()), TestAuth.jwkProvider, TestAuth.ISSUER, secret) { now }) }
        block()
    }

    private fun op(op: String, table: String, id: UUID, data: String) = """{"op":"$op","table":"$table","id":"$id","data":{$data}}"""
    private fun id() = UUID.randomUUID()
    private suspend fun ApplicationTestBuilder.send(vararg ops: String) = client.post("/api/sync/upload") {
        bearerAuth(TestAuth.token(u)); contentType(ContentType.Application.Json); setBody("""{"ops":[${ops.joinToString()}]}""")
    }.let { it.status to it.bodyAsText() }
    private suspend fun ApplicationTestBuilder.ok(vararg ops: String) = send(*ops).let { assertEquals(HttpStatusCode.OK, it.first, it.second) }
    private suspend fun ApplicationTestBuilder.refused(code: String, vararg ops: String) =
        send(*ops).let { assertEquals(HttpStatusCode.UnprocessableEntity, it.first, it.second); assertTrue("\"$code\"" in it.second, it.second) }

    private fun water(day: String, ml: Int = 250) = op("PUT", "water_logs", id(), """"loopdo_date":"$day","logged_at":"2026-12-25T06:00:00Z","ml":$ml""")
    private fun goal(id: UUID, data: String) = op("PUT", "goals", id, data)

    @Test
    fun everyTableTakesARowAndAnAccountWipeTakesThemAll() = app {
        val book = id(); val read = id(); val cat = id(); val n5 = id(); val n4 = id(); val weight = id(); val habit = id()
        ok(
            op("PUT", "habits", habit, """"title":"Vocab","kind":"count","target":35,"color":"yellow""""),
            op("PUT", "tracker_targets", id(), """"tracker":"money","valid_from":"2026-12-25","value":2000000"""),
            water("2026-12-25"),
            op("PUT", "sleep_logs", id(), """"loopdo_date":"2026-12-25","slept_min":1410,"woke_min":390"""),
            op("PUT", "food_logs", id(), """"loopdo_date":"2026-12-25","part":1,"logged_at":"2026-12-25T06:00:00Z","kcal":640,"what":"Dal, rice, curd""""),
            op("PUT", "books", book, """"title":"Kokoro","author":null,"pages":248,"cloth":"navy","sort_order":0"""),
            op("PUT", "book_reads", read, """"book_id":"$book","started_on":"2026-12-20","front_at":"2026-12-20T06:00:00Z""""),
            op("PUT", "reading_logs", id(), """"read_id":"$read","loopdo_date":"2026-12-25","logged_at":"2026-12-25T06:00:00Z","pages":24"""),
            op("PUT", "money_categories", cat, """"name":"Food","sort_order":0"""),
            op("PUT", "spends", id(), """"loopdo_date":"2026-12-25","logged_at":"2026-12-25T06:00:00Z","category_id":"$cat","what":"Milk","amount":4000"""),
            goal(n5, """"title":"JLPT N5","kind":"goal","jlpt":5,"end_date":"2027-07-04","layout_phone":{"g":[0.5,0.2]}"""),
            goal(n4, """"title":"JLPT N4","kind":"goal","jlpt":4,"end_date":"2027-12-05","after_goal_id":"$n5""""),
            goal(weight, """"title":"Weight","kind":"weight","year":2027,"direction":"down""""),
            op("PUT", "goal_links", id(), """"goal_id":"$n5","kind":"habit","item_id":"$habit""""),
            op("PUT", "goal_links", id(), """"goal_id":"$n5","kind":"tracker","tracker":"sleep""""),
            op("PUT", "weigh_ins", id(), """"goal_id":"$weight","slot":"start","weighed_on":"2026-12-25","grams":70000"""),
        )
        assertEquals("[0.5, 0.2]", TestDb.scalar("select layout_phone->'g' from public.goals where id = '$n5'"))
        TestDb.admin("delete from auth.users where id = '$u'")
        assertEquals("0", TestDb.scalar("select (select count(*) from public.goals where user_id = '$u') + (select count(*) from public.spends where user_id = '$u') + (select count(*) from public.reading_logs where user_id = '$u')"))
    }

    /** 0015: a friend paid the bill, so the bill points at the friend; both go in one account wipe, in whatever order. */
    @Test
    fun aSharedBillAndWhatWasHandedOver() = app {
        val cat = id(); val aman = id(); val riya = id(); val bill = id(); val share = id(); val day = """"loopdo_date":"2026-12-25","logged_at":"2026-12-25T06:00:00Z""""
        ok(
            op("PUT", "money_categories", cat, """"name":"Food","sort_order":0"""),
            op("PUT", "friends", aman, """"name":"Aman","sort_order":0"""), op("PUT", "friends", riya, """"name":"Riya","sort_order":1"""),
            op("PUT", "spends", bill, """$day,"category_id":"$cat","what":"Dinner","amount":30000,"bill":90000,"paid_by":"$aman""""),
            op("PUT", "spend_shares", share, """"spend_id":"$bill","friend_id":"$aman","amount":30000"""),
            op("PUT", "spend_shares", id(), """"spend_id":"$bill","friend_id":"$riya","amount":30000"""),
            op("PUT", "friend_payments", id(), """"friend_id":"$aman",$day,"amount":-30000,"what":null"""),
        )
        ok(op("PATCH", "spends", bill, """"bill":null,"paid_by":null,"amount":90000"""), op("PATCH", "spend_shares", share, """"deleted_at":"2026-12-25T06:10:00Z""""))
        ok(op("PATCH", "spends", bill, """"bill":90000,"paid_by":"$aman","amount":30000"""))
        refused("BAD_OP", op("PUT", "friend_payments", id(), """"friend_id":"$aman",$day,"amount":0"""))
        refused("FUTURE", op("PUT", "friend_payments", id(), """"friend_id":"$aman","loopdo_date":"2026-12-27","logged_at":"2026-12-25T06:00:00Z","amount":100"""))
        refused("BAD_OP", """{"op":"DELETE","table":"friends","id":"$aman"}""")
        TestDb.admin("delete from auth.users where id = '$u'")
        assertEquals("0", TestDb.scalar("select (select count(*) from public.friends where user_id = '$u') + (select count(*) from public.spends where user_id = '$u') + (select count(*) from public.spend_shares where user_id = '$u') + (select count(*) from public.friend_payments where user_id = '$u')"))
    }

    @Test
    fun anyEarlierDayButNoLaterOne() = app {
        ok(water("2025-03-01")); ok(water("2026-12-26")) // a clock just past the boundary
        refused("FUTURE", water("2026-12-27"))
        refused("BAD_OP", water("2026-12-25", ml = 0))
    }

    @Test
    fun nothingIsEverDeletedOnlyMarked() = app {
        val w = id()
        ok(op("PUT", "water_logs", w, """"loopdo_date":"2026-12-25","logged_at":"2026-12-25T06:00:00Z","ml":250"""))
        refused("BAD_OP", """{"op":"DELETE","table":"water_logs","id":"$w"}""")
        ok(op("PATCH", "water_logs", w, """"deleted_at":"2026-12-25T06:10:00Z""""))
        assertEquals("250", TestDb.scalar("select ml from public.water_logs where id = '$w' and deleted_at is not null"))
    }

    @Test
    fun aGoalIsPassedOnItsDateNeverBefore() = app {
        val g = id()
        ok(goal(g, """"title":"N5","kind":"goal","end_date":"2027-07-04""""))
        refused("TOO_EARLY", op("PATCH", "goals", g, """"passed_on":"2026-12-25""""))
        refused("FUTURE", op("PATCH", "goals", g, """"passed_on":"2027-07-04""""))
        now = Instant.parse("2027-07-04T06:30:00Z")
        ok(op("PATCH", "goals", g, """"passed_on":"2027-07-04""""))
        ok(op("PATCH", "goals", g, """"passed_on":null""")) // undo
        val free = id()
        ok(goal(free, """"title":"No date","kind":"goal","passed_on":"2027-07-04""""))
    }

    @Test
    fun theSecondWeighingStaysSealedUntilJanuary() = app {
        val g = id(); val end = id()
        ok(goal(g, """"title":"Weight","kind":"weight","year":2026,"direction":"stay""""))
        refused("TOO_EARLY", op("PUT", "weigh_ins", end, """"goal_id":"$g","slot":"end","weighed_on":"2026-12-25","grams":70000"""))
        now = Instant.parse("2027-01-01T06:30:00Z")
        ok(op("PUT", "weigh_ins", end, """"goal_id":"$g","slot":"end","weighed_on":"2027-01-01","grams":70000"""))
        refused("TOO_EARLY", op("PATCH", "weigh_ins", end, """"weighed_on":"2026-12-31""""))
    }

    @Test
    fun onlyTheAdminSeesAccountsInvitesAndHealth() = app {
        for (p in listOf("accounts", "invites", "health")) assertEquals(HttpStatusCode.Forbidden, client.get("/api/admin/$p") { bearerAuth(TestAuth.token(u)) }.status, p)
        assertEquals(HttpStatusCode.Forbidden, invite("friend@test.local").first)
    }

    private suspend fun ApplicationTestBuilder.invite(email: String, remove: Boolean = false) = client.post("/api/admin/invites") {
        bearerAuth(TestAuth.token(u)); contentType(ContentType.Application.Json); setBody("""{"email":"$email","remove":$remove}""")
    }.let { it.status to it.bodyAsText() }

    @Test
    fun theAdminInvitesAndLooksAround() = app(admin = true) {
        val friend = "Friend-$u@Test.local"
        assertTrue(friend.lowercase() in invite(" $friend ").second)
        assertFalse(friend.lowercase() in invite(friend, remove = true).second)
        assertEquals(HttpStatusCode.UnprocessableEntity, invite("not an email").first)
        client.get("/api/time") { bearerAuth(TestAuth.token(u)) }
        val accounts = client.get("/api/admin/accounts") { bearerAuth(TestAuth.token(u)) }.bodyAsText()
        assertTrue(Regex("\"email\":\"$email\",\"joined\":\"[^\"]+\",\"lastSync\":\"").containsMatchIn(accounts), accounts)
        assertTrue("lastBackup" in client.get("/api/admin/health") { bearerAuth(TestAuth.token(u)) }.bodyAsText())
    }

    /** Review of 2026-12: settings are one JSON; the laptop's offline change of the currency put the phone's cups back. */
    @Test
    fun settingsChangedOnTwoDevicesBothStay() = app {
        val was = """{"reminders":{"habits":true,"tasks":true},"trackers":{"on":{"water":true,"food":true},"currency":"INR","cups":[{"ml":250}]}}"""
        ok(op("PATCH", "profiles", u, """"settings":$was"""))
        fun change(new: String) = """{"op":"PATCH","table":"profiles","id":"$u","data":{"settings":$new},"old":{"settings":$was}}"""
        val phone = change(was.replace("[{\"ml\":250}]", "[{\"ml\":300},{\"ml\":500}]").replace("\"habits\":true", "\"habits\":false"))
        val laptop = change(was.replace("INR", "EUR").replace("\"food\":true", "\"food\":false"))
        ok(phone); ok(laptop); ok(laptop) // and once more, as after a lost answer
        assertEquals(
            "false true true false EUR 300", TestDb.scalar(
                """select concat_ws(' ', settings->'reminders'->>'habits', settings->'reminders'->>'tasks', settings->'trackers'->'on'->>'water', settings->'trackers'->'on'->>'food',
                          settings->'trackers'->>'currency', settings->'trackers'->'cups'->0->>'ml') from public.profiles where id = '$u'""",
            ),
        )
        // An older app sends no old value: as it is, like before.
        ok(op("PATCH", "profiles", u, """"settings":{"trackers":{"currency":"USD"}}"""))
        assertEquals("""{"trackers": {"currency": "USD"}}""", TestDb.scalar("select settings from public.profiles where id = '$u'"))
    }
}
