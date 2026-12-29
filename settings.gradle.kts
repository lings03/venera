@file:Suppress("UnstableApiUsage")

rootProject.name = "venera"

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        maven("https://jogamp.org/deployment/maven")
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

// The build normally uses JDK 25. Older IDE Gradle JVMs lack the Class-File API.
if (JavaVersion.current().isCompatibleWith(JavaVersion.VERSION_24)) {
    apply(from = "gradle/sqldelight-compat.gradle.kts")
}

include(":androidApp")
include(":composeApp")
include(":desktopApp")
