plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "cc.ccwu.johan.daxiaozhu"
    compileSdk = 34

    defaultConfig {
        applicationId = "cc.ccwu.johan.daxiaozhu"
        minSdk = 23
        targetSdk = 34
        versionCode = 293
        versionName = "2.2.26"
    }

    // 主包只有本校版：外校版是独立项目，不在本工程出包。
    // 对应 Edition.kt 的 EXT_EDITION = false。

    signingConfigs {
        create("release") {
            val ksFile = file("../../keystore/daxiaozhu.keystore")
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = System.getenv("DZX_KS_PASS") ?: "CHANGE_ME_dzx_dev_only"
                keyAlias = "daxiaozhu"
                keyPassword = System.getenv("DZX_KS_PASS") ?: "CHANGE_ME_dzx_dev_only"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.11"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jsoup:jsoup:1.17.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
