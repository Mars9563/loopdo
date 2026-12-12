import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

// The Claude connector (M12 #2): loopdo_ without a screen, on client/ (the apps' own actions) and shared/ (rules).
application {
    mainClass.set("app.loopdo.connector.MainKt")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
}

dependencies {
    implementation(project(":client"))
    implementation(libs.mcp.server)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.logback)

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mcp.client)
}

tasks.test {
    // Live tests (real server, the throwaway test user) run only with -Ploopdo.live=1.
    systemProperty("loopdo.live", providers.gradleProperty("loopdo.live").orNull ?: "")
    outputs.upToDateWhen { providers.gradleProperty("loopdo.live").orNull == null }
}
