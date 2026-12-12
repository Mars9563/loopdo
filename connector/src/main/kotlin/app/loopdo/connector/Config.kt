package app.loopdo.connector

import java.io.File
import java.util.UUID

/** Settings from the environment. [user] is the only account this connector may serve. */
class Config(
    val dataDir: File, val key: String, val user: UUID, val write: Boolean, val host: String, val port: Int,
    /** `Host` headers accepted on /mcp (the SDK's DNS-rebinding guard); the public name goes here on the server. */
    val hosts: List<String>,
) {
    companion object {
        fun from(env: Map<String, String>): Config {
            fun need(name: String) = env[name]?.takeIf { it.isNotBlank() } ?: error("$name is not set")
            val key = need("LOOPDO_CONNECTOR_KEY")
            check(key.length >= 32) { "LOOPDO_CONNECTOR_KEY must be at least 32 characters" }
            val user = runCatching { UUID.fromString(need("LOOPDO_CONNECTOR_USER")) }.getOrNull() ?: error("LOOPDO_CONNECTOR_USER must be the account's id")
            return Config(
                File(need("LOOPDO_CONNECTOR_DATA")), key, user, env["LOOPDO_CONNECTOR_WRITE"] == "true",
                env["HOST"] ?: "127.0.0.1", env["PORT"]?.toIntOrNull() ?: 8765,
                env["LOOPDO_CONNECTOR_HOSTS"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: listOf("localhost", "127.0.0.1", "[::1]"),
            )
        }
    }
}
