/*
 * Ultra Game Mode+ Ultimate — Gradle Build Configuration
 * Author: Rakibul Islam Rifat / Black Rose
 */
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ultragamemode.plus"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.ultragamemode.plus"
        minSdk = 31
        targetSdk = 35
        versionCode = 1006
        versionName = "10.3-Cyber"

        buildConfigField("String", "AUTHOR_NAME", "\"Rakibul Islam Rifat / Black Rose\"")
        buildConfigField(
            "String",
            "APP_SIGNATURE_HASH",
            "\"e0616868a0ddb553d950ff31df2a220f01b99d3d507644ff97bb1eb6f8ddd070\""
        )
    }

    signingConfigs {
        create("release") {
            storeFile = file("../ultragamemode-release.jks")
            storePassword = "ultragame80"
            keyAlias = "ultragame"
            keyPassword = "ultragame80"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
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
        disable += "NullSafeMutableLiveData"
    }

    sourceSets {
        getByName("main") {
            kotlin.srcDirs("src/main/kotlin", "src/main/java")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += listOf(
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module",
                "META-INF/AL2.0",
                "META-INF/LGPL2.1"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        languageVersion.set(KotlinVersion.KOTLIN_2_0)
        apiVersion.set(KotlinVersion.KOTLIN_2_0)
    }
}

dependencies {
    compileOnly(files("libs/libxposed-api-102.jar"))
    compileOnly(files("libs/android-stubs.jar"))
    implementation(files("libs/libxposed-interface-102.jar"))
    implementation(files("libs/libxposed-service-102.jar"))

    implementation("com.github.topjohnwu.libsu:core:6.0.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.runtime:runtime:1.9.4")
    implementation("androidx.compose.ui:ui:1.9.4")
    implementation("androidx.compose.foundation:foundation:1.9.4")
    implementation("androidx.compose.animation:animation:1.9.4")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("top.yukonga.miuix.kmp:miuix-android:0.7.2")
    implementation("io.github.kyant0:backdrop:1.0.0")
}
