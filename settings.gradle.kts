import org.jetbrains.intellij.platform.gradle.extensions.intellijPlatform

rootProject.name = "code-tour-studio"

pluginManagement {
    plugins {
        id("org.jetbrains.kotlin.jvm") version "2.4.21"
        id("org.jlleitschuh.gradle.ktlint") version "15.0.1"
        // detekt 1.x is built on Kotlin 2.0 and cannot analyse a Kotlin 2.4 project: the 2.0 line is
        // still alpha, but it is the only one targeting current Kotlin. Revisit when 2.0 is stable.
        id("dev.detekt") version "2.0.0-alpha.8"
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("org.jetbrains.intellij.platform.settings") version "2.20.1"
}

@Suppress("UnstableApiUsage")
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        intellijPlatform {
            defaultRepositories()
        }
    }
}
