// Top-level build file; per-module plugins are declared with `apply false` here
// and applied in app/build.gradle.kts. Kotlin compilation itself comes from AGP's
// built-in Kotlin support (AGP 9+) - see https://developer.android.com/build/migrate-to-built-in-kotlin.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
