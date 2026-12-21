buildscript {
    // The Android Gradle plugin lives on the root classpath so that the Kotlin
    // plugins can see it. It is skipped with -PcoreOnly, which lets :core be
    // built and tested on machines without access to Google's Maven repo.
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google\\.android.*")
                includeGroupByRegex("com\\.google\\.testing.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
    dependencies {
        if (!project.hasProperty("coreOnly")) {
            classpath(libs.android.gradle.plugin)
        }
    }
}

plugins {
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
}
