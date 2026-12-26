import org.jetbrains.compose.desktop.application.dsl.AotMode
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.spotless)
}

val veneraVersionName = providers.gradleProperty("venera.versionName").get()

tasks.withType<JavaExec>().configureEach {
    if (name.startsWith("hotRun") || name.startsWith("hotDev")) {
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        jvmArgs("-Dvenera.versionName=$veneraVersionName")
    }
}

kotlin {
    jvmToolchain(25)
    jvm("desktop")

    sourceSets {
        getByName("desktopMain") {
            dependencies {
                implementation(project(":composeApp"))
                implementation(libs.compose.foundation)
                implementation(libs.compose.resources)
                implementation(libs.miuix.blur)
                implementation(libs.miuix.ui)
                implementation(libs.jna.platform)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.okio)
                runtimeOnly(files(rootProject.project(":composeApp").tasks.named("desktopJar")))
            }
        }
        getByName("desktopTest").dependencies {
            implementation(kotlin("test"))
        }
    }
}

// ProGuard does not read META-INF/services, so keep every provider it lists (and its no-arg
// constructor) by name. Generated from the runtime classpath so new dependencies are covered.
val proguardServiceRules =
    tasks.register("generateProguardServiceRules") {
        val runtimeJars = files(configurations.named("desktopRuntimeClasspath"))
        val output = layout.buildDirectory.file("proguard/service-providers.pro")
        inputs.files(runtimeJars)
        outputs.file(output)
        doLast {
            val names = sortedSetOf<String>()
            runtimeJars.files
                .filter { it.isFile && it.extension == "jar" }
                .forEach { jar ->
                    ZipFile(jar).use { zip ->
                        zip
                            .entries()
                            .asSequence()
                            .filter { !it.isDirectory && it.name.startsWith("META-INF/services/") }
                            .forEach { entry ->
                                names += entry.name.removePrefix("META-INF/services/")
                                zip.getInputStream(entry).bufferedReader().useLines { lines ->
                                    lines
                                        .map { it.substringBefore('#').trim() }
                                        .filter { it.isNotEmpty() }
                                        .forEach(names::add)
                                }
                            }
                    }
                }
            output.get().asFile.apply {
                parentFile.mkdirs()
                writeText(names.joinToString(separator = "\n", postfix = "\n") { "-keep class $it { <init>(); }" })
            }
        }
    }

// Ship the exact DLLs from the runtime dependencies. Otherwise each process extracts a new copy
// into the user's temp directory before it can use the window, database and comic sources.
val windowsNativeResources =
    tasks.register("prepareWindowsNativeResources") {
        val runtimeJars = files(configurations.named("desktopRuntimeClasspath"))
        val output = layout.buildDirectory.dir("windowsNativeResources")
        inputs.files(runtimeJars)
        outputs.dir(output)
        doLast {
            val libraries =
                mutableSetOf(
                    "org/sqlite/native/Windows/x86_64/sqlitejdbc.dll",
                    "com/sun/jna/win32-x86-64/jnidispatch.dll",
                    "jni/windows_x64/quickjs.dll",
                )
            val target =
                output
                    .get()
                    .dir("windows")
                    .asFile
                    .apply { mkdirs() }
            for (jar in runtimeJars.files) {
                if (libraries.isEmpty()) break
                if (!jar.isFile || jar.extension != "jar") continue
                ZipFile(jar).use { zip ->
                    libraries.removeAll { path ->
                        val entry = zip.getEntry(path) ?: return@removeAll false
                        val file = target.resolve(path.substringAfterLast('/'))
                        zip.getInputStream(entry).use { input -> file.outputStream().use { input.copyTo(it) } }
                        true
                    }
                }
            }
            check(libraries.isEmpty()) { "Missing Windows native libraries: $libraries" }
        }
    }

compose.desktop {
    application {
        mainClass = "com.lings.venera.desktop.MainKt"

        jvmArgs("--add-opens", "java.desktop/sun.awt=ALL-UNNAMED")
        jvmArgs("--add-opens", "java.desktop/java.awt.peer=ALL-UNNAMED")
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        jvmArgs("-Dvenera.versionName=$veneraVersionName")
        // JDK 25 reports AOT adapters it regenerates as warnings on stdout, which the headless CLI shares.
        jvmArgs("-Xlog:aot*=error")
        if (System.getProperty("os.name").contains("Mac", ignoreCase = true)) {
            jvmArgs("--add-opens", "java.desktop/sun.lwawt=ALL-UNNAMED")
            jvmArgs("--add-opens", "java.desktop/sun.lwawt.macosx=ALL-UNNAMED")
        }

        buildTypes.release.proguard {
            version.set(libs.versions.proguard.get())
            optimize.set(true)
            obfuscate.set(true)
            joinOutputJars.set(true)
            configurationFiles.from("compose-desktop.pro")
            configurationFiles.from(proguardServiceRules.map { it.outputs.files })
        }

        // A cold JVM loads, verifies and interprets every page's code the first time it opens. The release
        // build runs the packaged app once with -Dcompose.aot.training-run=true (see AotTrainingRun.kt) and
        // ships the JDK AOT cache it produces, so startup and first page opens reuse those classes and profiles.
        buildTypes.release.aot {
            mode = AotMode.AotPrebuild
        }

        nativeDistributions {
            if (System.getProperty("os.name").startsWith("Windows") &&
                System.getProperty("os.arch") in setOf("amd64", "x86_64")
            ) {
                appResourcesRootDir.set(layout.dir(windowsNativeResources.map { it.outputs.files.singleFile }))
            }
            targetFormats(TargetFormat.Dmg)
            packageName = "Venera"
            packageVersion = veneraVersionName
            description = "A comic reader built with Compose Multiplatform"
            vendor = "Venera"

            modules(
                "java.naming",
                "java.management",
                "java.net.http",
                "java.sql",
                "jdk.crypto.ec",
                "jdk.unsupported",
            )

            macOS {
                bundleID = "com.lings.venera"
                iconFile.set(project.file("resources/macos/app_icon.icns"))
            }
            windows {
                iconFile.set(project.file("resources/windows/app_icon.ico"))
            }
        }
    }
}

// ProGuard optimizations can emit bytecode the JVM rejects only when the class is first used, which
// surfaces as a VerifyError deep inside the running app. Link every class of the release jar first.
val verifyReleaseBytecode =
    tasks.register<Exec>("verifyReleaseBytecode") {
        group = "verification"
        description = "Links every class in the ProGuard output so unverifiable bytecode fails the build."
        dependsOn("proguardReleaseJars")
        val releaseJar = layout.buildDirectory.file("compose/tmp/main-release/proguard/desktopApp-desktop.jar")
        val verifier = layout.projectDirectory.file("packaging/verify/VerifyJar.java")
        val java =
            javaToolchains
                .launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) }
                .map { it.executablePath.asFile.absolutePath }
        val marker = layout.buildDirectory.file("compose/tmp/main-release/bytecode-verified")
        inputs.file(releaseJar)
        inputs.file(verifier)
        outputs.file(marker)
        executable(java.get())
        args("-Xss8m", verifier.asFile.absolutePath, releaseJar.get().asFile.absolutePath)
        doLast { marker.get().asFile.writeText("ok\n") }
    }
tasks
    .matching { it.name == "createReleaseDistributable" || it.name == "createReleaseAotArchive" }
    .configureEach { dependsOn(verifyReleaseBytecode) }

if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
    val appImage = layout.buildDirectory.dir("compose/binaries/main-release/app/Venera")
    val installerOutput = layout.buildDirectory.dir("compose/binaries/main-release/inno")
    val installerScript = layout.projectDirectory.file("packaging/windows/build-installer.ps1")
    val compilerCache = rootProject.layout.buildDirectory.dir("toolchains/inno-setup")
    val windowsInstaller =
        tasks.register<Exec>("packageWindowsInstaller") {
            group = "distribution"
            description = "Builds the Windows EXE installer with Inno Setup (without Windows Installer)."
            dependsOn("createReleaseDistributable")
            inputs.dir(appImage)
            inputs.files(installerScript, "packaging/windows/venera.iss", "resources/windows/app_icon.ico")
            inputs.property("versionName", veneraVersionName)
            inputs.property("innoCompiler", providers.environmentVariable("INNO_SETUP_COMPILER").orElse(""))
            outputs.file(installerOutput.map { it.file("Venera-$veneraVersionName-windows-x64-setup.exe") })
            commandLine(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy",
                "Bypass",
                "-File",
                installerScript.asFile.absolutePath,
                "-AppImageDirectory",
                appImage.get().asFile.absolutePath,
                "-VersionName",
                veneraVersionName,
                "-OutputDirectory",
                installerOutput.get().asFile.absolutePath,
                "-CompilerCacheDirectory",
                compilerCache.get().asFile.absolutePath,
            )
        }
    tasks
        .matching {
            it.name == "packageDistributionForCurrentOS" || it.name == "packageReleaseDistributionForCurrentOS"
        }.configureEach {
            dependsOn(windowsInstaller)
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
                ),
            )
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktlint(libs.versions.ktlint.get())
    }
}
