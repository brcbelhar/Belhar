plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.nikhil.belhar"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nikhil.belhar"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "2.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.gson)
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

tasks.register("publishUpdate") {
    group = "publishing"
    description = "Automatically updates update/version.json, copies app-release.apk, and pushes to GitHub."

    dependsOn("assembleRelease")

    doLast {
        val vCode = android.defaultConfig.versionCode ?: 1
        val vName = android.defaultConfig.versionName ?: "1.0"
        val rootDir = project.rootDir
        val updateDir = File(rootDir, "update")
        if (!updateDir.exists()) {
            updateDir.mkdirs()
        }

        val apkOutputDir = layout.buildDirectory.dir("outputs/apk/release").get().asFile
        val releaseApk = apkOutputDir.listFiles()?.firstOrNull { it.name.endsWith(".apk") }

        if (releaseApk != null && releaseApk.exists()) {
            val targetApk = File(updateDir, "app-release.apk")
            releaseApk.copyTo(targetApk, overwrite = true)
            println("✅ Copied ${releaseApk.name} to ${targetApk.absolutePath}")
        } else {
            println("⚠️ Release APK not found in ${apkOutputDir.absolutePath}")
        }

        val versionJson = File(updateDir, "version.json")
        val jsonContent = """
        {
          "latest_version_code": $vCode,
          "latest_version_name": "$vName",
          "min_version_code": $vCode,
          "force_update": true,
          "apk_url": "https://raw.githubusercontent.com/brcbelhar/Belhar/master/update/app-release.apk",
          "update_title": "Mandatory App Update Required",
          "update_message": "A required update (v$vName) for Belhar App is available. Please update to continue using the application.",
          "release_notes": "• Performance and stability improvements\n• Bug fixes"
        }
        """.trimIndent()

        versionJson.writeText(jsonContent)
        println("✅ Updated version.json (versionCode = $vCode, versionName = $vName)")

        try {
            providers.exec {
                commandLine("git", "add", ".")
                workingDir(rootDir)
            }.result.get()

            providers.exec {
                commandLine("git", "commit", "-m", "Auto update v$vName (build $vCode)")
                workingDir(rootDir)
            }.result.get()

            providers.exec {
                commandLine("git", "push")
                workingDir(rootDir)
            }.result.get()

            println("🚀 Successfully pushed update v$vName to GitHub!")
        } catch (e: Exception) {
            println("⚠️ Git auto-push result: ${e.message}")
        }
    }
}
