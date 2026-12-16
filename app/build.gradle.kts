plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.legado.app.contrast"
    compileSdk = 36

    defaultConfig {
        // GL-006：正式包 applicationId=com.legado.app；对照版加 .contrast 后缀，可与正式包并存安装。
        applicationId = "com.legado.app.contrast"
        minSdk = 26
        targetSdk = 36
        // GL-009：versionCode 地板 38000，不低于正式包下限。
        versionCode = 38000
        versionName = "3.contrast.2"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.18.0")
    implementation(project(":core-engine"))
    testImplementation("junit:junit:4.13.2")
}
