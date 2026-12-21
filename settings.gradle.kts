pluginManagement {
    plugins {
        kotlin("jvm") version "2.1.20"
        kotlin("plugin.serialization") version "2.1.20"
    }
}
rootProject.name = "loci"
include(":core")
// The Android app (src/app) is a separate Gradle build that includes :core by path.
