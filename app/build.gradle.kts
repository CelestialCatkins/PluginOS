plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// WAMR 原生沙箱开关：-Ppluginos.wamr=true 时启用 NDK/CMake 构建
val enableWamr = (project.findProperty("pluginos.wamr") as String?)?.toBoolean() ?: false

android {
    namespace = "com.pluginos.host"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.pluginos.host"
        minSdk = 26          // Android 8+
        targetSdk = 34       // 主力 Android 13/14+
        versionCode = 1
        versionName = "1.0.0"
        if (enableWamr) {
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
            externalNativeBuild {
                cmake { arguments += "-DANDROID_STL=c++_shared" }
            }
        }
    }

    if (enableWamr) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.22.1"
            }
        }
    }

    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.10" }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":shared"))
    implementation(platform("androidx.compose:compose-bom:2024.02.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
