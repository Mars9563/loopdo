package app.loopdo.client.settings

import app.loopdo.client.config.AppConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.Instant

/** M9: the API's account routes (server AccountRoutes.kt). Each needs the network; failures are plain words. */
interface AccountApi {
    suspend fun delete()
    /** Throws [IllegalStateException] once the wipe has started (keep is refused). */
    suspend fun keep()
    suspend fun signups(): Boolean
    suspend fun setSignups(open: Boolean)
    suspend fun invites(): List<Invited>
    /** Gives back the list as it is afterwards. */
    suspend fun invite(email: String, remove: Boolean = false): List<Invited>
    suspend fun accounts(): List<AccountLine>
    suspend fun health(): ServerHealth
}

/** Someone who may sign up while sign-ups are closed. */
data class Invited(val email: String, val since: Instant)
/** Who uses this server and when their data last synced. Never what they wrote. */
data class AccountLine(val email: String, val joined: Instant, val lastSync: Instant?, val admin: Boolean)
data class ServerHealth(val serverTime: Instant, val lastBackup: Instant?)

private fun JsonElement.text(key: String) = (jsonObject[key] as? JsonPrimitive)?.contentOrNull
private fun JsonElement.at(key: String) = text(key)?.let(Instant::parse)
internal fun parseInvites(body: String) = Json.parseToJsonElement(body).jsonArray.map { Invited(it.text("email")!!, it.at("since")!!) }
internal fun parseAccounts(body: String) = Json.parseToJsonElement(body).jsonArray.map { AccountLine(it.text("email")!!, it.at("joined")!!, it.at("lastSync"), it.text("admin") == "true") }
internal fun parseHealth(body: String) = Json.parseToJsonElement(body).let { ServerHealth(it.at("serverTime")!!, it.at("lastBackup")) }

class KtorAccountApi(private val http: HttpClient, private val token: suspend () -> String?) : AccountApi {
    private suspend fun call(path: String, body: String? = null, get: Boolean = false): HttpResponse {
        val t = token() ?: throw IOException("not signed in")
        return try {
            if (get) http.get("${AppConfig.apiUrl}$path") { bearerAuth(t) }
            else http.post("${AppConfig.apiUrl}$path") { bearerAuth(t); if (body != null) { contentType(ContentType.Application.Json); setBody(body) } }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { throw IOException("no connection. try again when you're online.", e) }
    }

    private suspend fun ok(r: HttpResponse) {
        when (r.status.value) {
            200 -> Unit
            409 -> throw IllegalStateException("this account is already being deleted.")
            422 -> throw IllegalStateException("that doesn't look like an email address.")
            403 -> throw IllegalStateException("only the admin can change that.")
            else -> throw IOException("the server answered ${r.status.value}. try again later.")
        }
    }

    override suspend fun delete() = ok(call("/api/account/delete"))
    override suspend fun keep() = ok(call("/api/account/keep"))
    override suspend fun signups(): Boolean = call("/api/admin/signups", get = true).also { ok(it) }.bodyAsText().contains("\"enabled\":true")
    private suspend fun read(path: String) = call(path, get = true).also { ok(it) }.bodyAsText()
    override suspend fun invites() = parseInvites(read("/api/admin/invites"))
    override suspend fun invite(email: String, remove: Boolean) =
        parseInvites(call("/api/admin/invites", buildJsonObject { put("email", email.trim()); put("remove", remove) }.toString()).also { ok(it) }.bodyAsText())
    override suspend fun accounts() = parseAccounts(read("/api/admin/accounts"))
    override suspend fun health() = parseHealth(read("/api/admin/health"))
    override suspend fun setSignups(open: Boolean) = ok(call("/api/admin/signups", """{"enabled":$open}"""))
}
