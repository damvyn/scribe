buildscript {
    dependencies {
        constraints {
            // Libraries bundled with the Android Gradle Plugin (build time only, not in the APK),
            // raised to versions with Dependabot's security fixes. Remove a line once a newer
            // Android Gradle Plugin brings that version (or a later one) by itself.
            val reason = "security fix (Dependabot alert); build-time only"
            classpath("org.bouncycastle:bcprov-jdk18on:1.85") { because(reason) }
            classpath("org.bouncycastle:bcpkix-jdk18on:1.85") { because(reason) }
            classpath("org.bouncycastle:bcutil-jdk18on:1.85") { because("must match bcprov/bcpkix") }
            classpath("org.bitbucket.b_c:jose4j:0.9.6") { because(reason) }
            classpath("org.jdom:jdom2:2.0.6.1") { because(reason) }
            classpath("com.google.guava:guava:33.8.0-jre") { because(reason) }
            classpath("org.apache.commons:commons-lang3:3.18.0") { because(reason) }
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
