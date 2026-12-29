plugins {
    alias(libs.plugins.aboutLibraries) apply false
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidKotlinMultiplatformLibrary) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeHotReload) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.spotless) apply false
    alias(libs.plugins.sqldelight) apply false
}

// rc07 introduces extra offscreen backdrop passes. Android HWUI can lose its
// Vulkan device on scroll. Keep the Android renderer and its companion modules
// together, without changing the desktop renderer.
val androidMiuix = libs.versions.miuixAndroid.get()
subprojects {
    val androidApp = name == "androidApp"
    configurations.configureEach {
        if (androidApp || name.startsWith("android", ignoreCase = true)) {
            resolutionStrategy.eachDependency {
                if (requested.group == "top.yukonga.miuix.kmp") {
                    useVersion(androidMiuix)
                    because("Avoid the rc07 Android HWUI backdrop regression")
                }
            }
        }
    }
}
