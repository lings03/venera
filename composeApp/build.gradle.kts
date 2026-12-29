@file:Suppress("UnstableApiUsage")

import com.mikepenz.aboutlibraries.plugin.AboutLibrariesTask

plugins {
    alias(libs.plugins.aboutLibraries)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.spotless)
    alias(libs.plugins.sqldelight)
}

// Different quickjs-kt releases can report the same engine version but emit incompatible bytecode.
val generateQuickJsVersion =
    tasks.register("generateQuickJsVersion") {
        val quickJsVersion = libs.versions.quickjs.get()
        val outputDir = layout.buildDirectory.dir("generated/quickjs/commonMain/kotlin")
        inputs.property("quickJsVersion", quickJsVersion)
        outputs.dir(outputDir)
        doLast {
            val file = outputDir.get().file("com/lings/venera/source/QuickJsVersion.kt").asFile
            file.parentFile.mkdirs()
            file.writeText(
                "package com.lings.venera.source\n\ninternal const val QUICKJS_KT_VERSION = \"$quickJsVersion\"\n",
            )
        }
    }

kotlin {
    jvmToolchain(25)

    android {
        namespace = "com.lings.venera.shared"
        compileSdk {
            version =
                release(37) {
                    minorApiLevel = 2
                }
        }
        minSdk = 29
        androidResources.enable = true
        withHostTest {}
    }

    jvm("desktop")

    sourceSets {
        commonMain.get().kotlin.srcDir(generateQuickJsVersion)
        commonMain.dependencies {
            implementation(libs.aboutlibraries.core)
            implementation(libs.androidx.lifecycle.runtime)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.navigationevent.compose)

            implementation(libs.compose.foundation)
            implementation(libs.compose.resources)
            implementation(libs.compose.runtime)
            implementation(libs.compose.ui)
            implementation(libs.compose.ui.tooling.preview)

            implementation(libs.miuix.icons.symbol)
            implementation(libs.miuix.blur)
            implementation(libs.miuix.glass)
            implementation(libs.miuix.preference)
            implementation(libs.miuix.ui)

            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.okio)

            implementation(libs.ktor.client.content.encoding)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.logging)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.ktor.serialization.json)

            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor)
            implementation(libs.commons.compress)
            implementation(libs.xz)
            implementation(libs.compose.webview)
            implementation(libs.jsoup)
            implementation(libs.quickjs)

            implementation(libs.sqldelight.coroutines)
            implementation(libs.sqldelight.runtime)
        }

        getByName("androidMain") {
            dependencies {
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.biometric)
                implementation(libs.androidx.core.ktx)
                implementation(libs.sqldelight.android.driver)
            }
        }

        getByName("desktopMain") {
            dependencies {
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.kcef)
                implementation(libs.oshi)
                implementation(libs.slf4j.nop)
                implementation(libs.sqldelight.sqlite.driver)
            }
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

tasks.named<Test>("desktopTest") {
    // Skiko and SQLite JDBC load native libraries from the test classpath.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

val androidLibrariesFile = file("src/androidMain/composeResources/files/aboutlibraries.json")
val desktopLibrariesFile = file("src/desktopMain/composeResources/files/aboutlibraries.json")

aboutLibraries {
    exports {
        create("android") {
            outputFile = androidLibrariesFile
            prettyPrint = false
        }
        create("desktop") {
            outputFile = desktopLibrariesFile
            prettyPrint = false
        }
    }
}

// OpenSourceLicensesPage reads the checked-in Compose resource. The plugin also tries to
// generate an unused res/raw copy for androidMain, which has no resolvable classpath.
tasks.withType<AboutLibrariesTask>().configureEach {
    if (name == "prepareLibraryDefinitionsAndroidMain") enabled = false
}

// The KMP Android target is named androidMain, while its resolvable dependency variant is android.
tasks.register<AboutLibrariesTask>("exportLibraryDefinitionsAndroid") {
    variant = "android"
    configureOutputFile()
    configure()
}

compose.resources {
    packageOfResClass = "com.lings.venera.generated.resources"
    publicResClass = true
}

sqldelight {
    databases {
        create("VeneraDatabase") {
            packageName.set("com.lings.venera.data.db")
            schemaOutputDirectory.set(file("src/commonMain/sqldelight/databases"))
            verifyMigrations.set(true)
        }
    }
}

spotless {
    kotlin {
        target("src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
            .editorConfigOverride(
                mapOf(
                    "ktlint_code_style" to "ktlint_official",
                    "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
                    "ktlint_standard_function-signature" to "disabled",
                ),
            )
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktlint(libs.versions.ktlint.get())
    }
}
