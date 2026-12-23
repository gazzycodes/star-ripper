pluginManagement {
    repositories { mavenCentral(); google { content { includeGroupByRegex("(com\\.android|androidx|com\\.google).*") } }; gradlePluginPortal() }
    plugins {
        kotlin("jvm") version "2.2.21"
        kotlin("android") version "2.2.21"
        id("com.android.application") version "8.13.0"
    }
}
dependencyResolutionManagement {
    repositories { mavenCentral(); google { content { includeGroupByRegex("(com\\.android|androidx|com\\.google).*") } } }
}
rootProject.name = "star-ripper"
include(":core", ":desktop")
// The Android module needs the Android SDK, so machines without one can still build and test the game itself.
if (System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null || file("local.properties").exists()) {
    include(":android")
}
