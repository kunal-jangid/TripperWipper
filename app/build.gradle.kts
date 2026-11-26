import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

val resolvedVersionName: String =
    (project.findProperty("appVersionName") as? String)?.removePrefix("v")?.takeIf { it.isNotBlank() }
        ?: "1.0.0"

val resolvedVersionCode: Int =
    (project.findProperty("appVersionCode") as? String)?.toIntOrNull()
        ?: 1

android {
    namespace = "com.tripperwipper.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tripperwipper.app"
        minSdk = 29
        targetSdk = 35
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName
        manifestPlaceholders["appLabel"] = "TripperWipper"
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("standalone") {
            dimension = "distribution"
            applicationIdSuffix = ".standalone"
            manifestPlaceholders["appLabel"] = "TripperWipper (Standalone)"
            buildConfigField("Boolean", "IS_STANDALONE", "true")
            buildConfigField("String", "FLAVOR_NAME", "\"standalone\"")
        }
        create("full") {
            dimension = "distribution"
            manifestPlaceholders["appLabel"] = "TripperWipper (TripperPod)"
            buildConfigField("Boolean", "IS_STANDALONE", "false")
            buildConfigField("String", "FLAVOR_NAME", "\"full\"")
        }
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("KEYSTORE_PATH") ?: keystoreProps.getProperty("storeFile")
            val ksPass = System.getenv("KEYSTORE_PASSWORD") ?: keystoreProps.getProperty("storePassword")
            val kAlias = System.getenv("KEY_ALIAS") ?: keystoreProps.getProperty("keyAlias")
            val kPass = System.getenv("KEY_PASSWORD") ?: keystoreProps.getProperty("keyPassword")

            if (!ksPath.isNullOrBlank() && !ksPass.isNullOrBlank() && !kAlias.isNullOrBlank() && !kPass.isNullOrBlank()) {
                storeFile = rootProject.file(ksPath)
                storePassword = ksPass
                keyAlias = kAlias
                keyPassword = kPass
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val releaseSigning = signingConfigs.getByName("release")
            signingConfig = if (releaseSigning.storeFile?.exists() == true) {
                releaseSigning
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.maplibre.sdk)
    implementation(libs.play.services.location)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("org.json:json:20240303")
}
