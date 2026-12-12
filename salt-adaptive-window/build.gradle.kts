/*
 * SaltUI
 * Copyright (C) 2026 Moriafly
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinAndroidTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.vanniktech.maven.publish)
    `maven-publish`
}

val configureAppleTargets = rootProject.extra["configureAppleTargets"] as Boolean

mavenPublishing {
    // Define coordinates for the published artifact
    coordinates(
        groupId = project.group.toString(),
        artifactId = "salt-adaptive-window",
        version = project.version.toString()
    )

    // Configure POM metadata for the published artifact
    pom {
        name.set("Salt Adaptive Window")
        description.set(
            "Adaptive Window Components for Compose Multiplatform (Android/Desktop/iOS)"
        )
        inceptionYear.set("2025")
        url.set("https://github.com/Moriafly/SaltUI")

        licenses {
            license {
                name.set("Apache-2.0 license")
                url.set("https://github.com/Moriafly/SaltUI/blob/main/LICENSE")
            }
        }

        // Specify developer information
        developers {
            developer {
                id.set("Moriafly")
                name.set("Moriafly")
                email.set("moriafly@163.com")
            }
        }

        // Specify SCM information
        scm {
            url.set("https://github.com/Moriafly/SaltUI")
        }
    }

    // Configure publishing to Maven Central
    publishToMavenCentral()

    // GitHub/CI snapshots are authenticated by their repository and remain unsigned.
    if (rootProject.extra["signPublications"] as Boolean) {
        signAllPublications()
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    withSourcesJar(false)

    android {
        namespace = "com.moriafly.salt.adaptive.window"
        compileSdk {
            version = release(37) { minorApiLevel = 1 }
        }
        minSdk = 24

        androidResources {
            enable = true
        }

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }

        packaging {
            resources {
                excludes += "/META-INF/{AL2.0,LGPL2.1}"
            }
        }
    }

    jvm("desktop")

    if (configureAppleTargets) {
        listOf(
            iosArm64(),
            iosSimulatorArm64()
        ).forEach { iosTarget ->
            iosTarget.binaries.framework {
                baseName = "SaltAdaptiveWindow"
                isStatic = true
            }
        }
    }

    sourceSets {
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }

        val commonMain by getting
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.ui)
            implementation(libs.bundles.compose.support)
        }

        androidMain.dependencies {
            implementation(project(":core"))
            implementation(libs.compose.ui)
            implementation(libs.window)
        }

        val desktopMain by getting
        desktopMain.dependencies {
        }

        if (configureAppleTargets) {
            val iosArm64Main by getting
            val iosSimulatorArm64Main by getting

            @Suppress("unused")
            val iosMain by creating {
                dependsOn(commonMain)
                iosArm64Main.dependsOn(this)
                iosSimulatorArm64Main.dependsOn(this)
            }
        }
    }

    targets.withType<KotlinAndroidTarget>().configureEach {
        publishLibraryVariants("release")
    }
}
