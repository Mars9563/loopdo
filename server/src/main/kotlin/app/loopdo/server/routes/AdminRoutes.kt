package app.loopdo.server.routes

import app.loopdo.server.ApiError
import app.loopdo.server.Deps
import app.loopdo.server.UserPrincipal
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.serialization.Serializable
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException
import java.time.OffsetDateTime

@Serializable data class Account(val email: String, val joined: String, val lastSync: String?, val admin: Boolean)
@Serializable data class Invite(val email: String, val since: String)
@Serializable data class InviteChange(val email: String, val remove: Boolean = false)
@Serializable data class Health(val serverTime: String, val lastBackup: String?)

private val EMAIL = Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")

/** The admin's part of Settings (0014). The database functions themselves refuse anyone who isn't an admin. */
fun Route.adminRoutes(deps: Deps) {
    get("/admin/accounts") {
        call.asAdmin(deps) { c -> c.rows("select email, joined_at, last_seen_at, is_admin from public.admin_accounts()") { Account(it.getString(1), it.time(2)!!, it.time(3), it.getBoolean(4)) } }
            ?.let { call.respond(it) }
    }
    get("/admin/invites") { call.asAdmin(deps, ::invites)?.let { call.respond(it) } }
    post("/admin/invites") {
        val req = runCatching { call.receive<InviteChange>() }.getOrNull()?.takeIf { it.email.trim().length <= 320 && EMAIL.matches(it.email.trim()) }
            ?: return@post call.respond(HttpStatusCode.UnprocessableEntity, ApiError("BAD_EMAIL"))
        call.asAdmin(deps) { c ->
            c.prepareStatement("select public.${if (req.remove) "admin_uninvite" else "admin_invite"}(?)").use { it.setString(1, req.email); it.execute() }
            invites(c)
        }?.let { call.respond(it) }
    }
    get("/admin/health") {
        call.asAdmin(deps) { c -> c.rows("select public.admin_last_backup()") { it.time(1) }.first().let { Health(deps.clock().toString(), it) } }?.let { call.respond(it) }
    }
}

private fun invites(c: Connection) = c.rows("select email, created_at from public.admin_invites()") { Invite(it.getString(1), it.time(2)!!) }

/** Runs [block] as the caller; answers 403 (and gives null) when the database says they aren't an admin. */
private suspend fun <T : Any> ApplicationCall.asAdmin(deps: Deps, block: (Connection) -> T): T? = try {
    deps.db.asUser(principal<UserPrincipal>()!!.id, block)
} catch (e: SQLException) {
    if ("NOT_ADMIN" !in (e.message ?: "")) throw e
    respond(HttpStatusCode.Forbidden, ApiError("NOT_ADMIN"))
    null
}

private fun <T> Connection.rows(sql: String, read: (ResultSet) -> T): List<T> =
    prepareStatement(sql).use { st -> st.executeQuery().use { rs -> buildList { while (rs.next()) add(read(rs)) } } }

private fun ResultSet.time(i: Int): String? = getObject(i, OffsetDateTime::class.java)?.toInstant()?.toString()
