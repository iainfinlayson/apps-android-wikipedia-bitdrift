plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp.plugin) apply false
    alias(libs.plugins.gms.plugin) apply false
    alias(libs.plugins.compose.compiler) apply  false
    alias(libs.plugins.bitdrift.capture.plugin) apply false
}
