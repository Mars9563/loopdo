rootProject.name = "loopdo"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

include(":shared")
include(":client")
include(":server")
include(":android")
include(":desktop")
include(":connector")
