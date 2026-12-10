pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Tesseract4Android (text recognition) is only published on JitPack. Limited to its own
        // group, so no other library can ever be resolved from there.
        maven("https://jitpack.io") {
            content { includeGroup("cz.adaptech.tesseract4android") }
        }
    }
}

// Libraries bundled with the Android Gradle Plugin and with Android lint (build time only, not
// in the APK), raised to versions with Dependabot's security fixes. These are constraints, so
// they never lower a version. Remove a line once a newer plugin brings that version by itself.
val buildToolSecurityFixes = listOf(
    "org.bouncycastle:bcprov-jdk18on:1.85",
    "org.bouncycastle:bcpkix-jdk18on:1.85",
    "org.bouncycastle:bcutil-jdk18on:1.85", // must match bcprov / bcpkix
    "org.bitbucket.b_c:jose4j:0.9.6",
    "org.jdom:jdom2:2.0.6.1",
    "com.google.guava:guava:33.8.0-jre",
    "org.apache.commons:commons-lang3:3.18.0",
    "org.apache.httpcomponents:httpclient:4.5.14",
)
gradle.allprojects {
    val project = this
    // The Gradle plugins themselves (Android Gradle Plugin, Kotlin).
    buildToolSecurityFixes.forEach { project.buildscript.dependencies.constraints.add("classpath", it) }
    // Android lint runs from its own set of libraries.
    project.configurations.matching { it.name == "androidLintTool" }.configureEach {
        buildToolSecurityFixes.forEach { dependencyConstraints.add(project.dependencies.constraints.create(it)) }
    }
}

rootProject.name = "Scribe"
include(":app")
