plugins {
    // The Android Gradle plugin is applied in :app only, so that :core can be
    // built and tested (-PcoreOnly) on machines without Google's Maven repo/SDK.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
}
