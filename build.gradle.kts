import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.intellij.platform")
    id("org.jlleitschuh.gradle.ktlint")
    id("dev.detekt")
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

dependencies {
    // Gson is declared explicitly: the platform no longer guarantees which libraries
    // are visible to plugins (see 2026.3 incompatible changes), so we bundle our own.
    implementation("com.google.code.gson:gson:2.11.0")

    // Markdown rendering for step descriptions (GFM tables and strikethrough on top of CommonMark).
    // Bundled for the same reason as Gson: the platform's own markdown library is not a stable plugin API.
    implementation("org.commonmark:commonmark:0.24.0")
    implementation("org.commonmark:commonmark-ext-gfm-tables:0.24.0")
    implementation("org.commonmark:commonmark-ext-gfm-strikethrough:0.24.0")

    testImplementation("junit:junit:4.13.2")

    intellijPlatform {
        intellijIdea(providers.gradleProperty("platformVersion").get())
        testFramework(TestFrameworkType.Platform)
    }
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild = providers.gradleProperty("pluginSinceBuild")
            // No upper bound: verified with `verifyPlugin` instead.
            untilBuild = provider { null }
        }
    }
}

detekt {
    config.setFrom(files("config/detekt.yml"))
    buildUponDefaultConfig = true
    parallel = true
}

kotlin {
    compilerOptions {
        // Without this Kotlin re-declares every default method of platform interfaces (e.g. ToolWindowFactory.manage)
        // in our classes, which the plugin verifier reports as "experimental API overridden".
        freeCompilerArgs.add("-jvm-default=no-compatibility")
    }
}
