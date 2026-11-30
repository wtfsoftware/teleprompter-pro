plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 has built-in Kotlin; declaring the Compose plugin aligns KGP to this version.
    alias(libs.plugins.kotlin.compose) apply false
}
