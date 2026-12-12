package app.loopdo.connector

import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.system.exitProcess

private const val USAGE = "usage: connector login password|google   (needs LOOPDO_CONNECTOR_DATA)\n       connector serve"

fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        "login" -> login(args.getOrNull(1))
        "serve" -> serve(Config.from(System.getenv()))
        else -> fail(USAGE)
    }
}

private fun fail(message: String): Nothing {
    System.err.println(message)
    exitProcess(1)
}

private fun login(how: String?): Unit = runBlocking {
    val dir = System.getenv("LOOPDO_CONNECTOR_DATA")?.takeIf { it.isNotBlank() } ?: fail("LOOPDO_CONNECTOR_DATA is not set\n$USAGE")
    val live = Live(File(dir), user = null)
    if (live.restore()) fail("already signed in here. delete $dir/session.json to sign in again.")
    val result = when (how) {
        "google" -> live.auth.signInWithGoogleBrowser()
        "password" -> {
            val console = System.console() ?: fail("run this in a terminal.")
            val email = console.readLine("email: ")
            live.auth.signIn(email, String(console.readPassword("password: ")))
        }
        else -> fail(USAGE)
    }
    result.onFailure { fail(it.message ?: "sign-in failed.") }
    val id = live.awaitUser() ?: fail("sign-in did not finish.")
    println("signed in. LOOPDO_CONNECTOR_USER=$id")
    exitProcess(0)
}

private fun serve(config: Config) {
    val live = Live(config.dataDir, config.user)
    runBlocking { live.start() }
    Runtime.getRuntime().addShutdownHook(Thread { runBlocking { runCatching { live.close() } } })
    embeddedServer(CIO, host = config.host, port = config.port) {
        connector(tools(live.engine, config.write), config.key, config.hosts)
    }.start(wait = true)
}
