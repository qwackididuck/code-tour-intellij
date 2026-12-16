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
    implementation("com.google.code.gson:gson:2.11.0") {
        // Annotations only: useless at runtime and would be shipped in the plugin zip for nothing.
        exclude(group = "com.google.errorprone")
    }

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

// GitHub passes a missing secret as an empty string, which would look "configured": treat blank as absent.
fun secret(name: String) = providers.environmentVariable(name).filter { it.isNotBlank() }

intellijPlatform {
    // Signing and publishing read their secrets from the environment: nothing sensitive lives in the repository.
    // Without them signPlugin is skipped, so local and CI builds keep working. See docs/publishing.md.
    signing {
        certificateChain = secret("CERTIFICATE_CHAIN")
        privateKey = secret("PRIVATE_KEY")
        password = secret("PRIVATE_KEY_PASSWORD")
    }
    publishing {
        token = secret("PUBLISH_TOKEN")
    }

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
