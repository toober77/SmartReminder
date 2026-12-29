import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
}

// 簽章設定：從 repo 以外的 properties 檔讀取（絕不 commit 進 git）。
// 路徑可用環境變數 SMARTREMINDER_SIGNING_PROPS 覆寫。
// 檔案內容：storeFile / storePassword / keyAlias / keyPassword
val signProps = Properties().apply {
    val f = file(System.getenv("SMARTREMINDER_SIGNING_PROPS") ?: "/home/box/keystores/smartreminder.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.github.toober77.smartreminder"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.github.toober77.smartreminder"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.0.9"
    }

    signingConfigs {
        create("release") {
            val sf = signProps.getProperty("storeFile")
            if (sf != null) {
                storeFile = file(sf)
                storePassword = signProps.getProperty("storePassword")
                keyAlias = signProps.getProperty("keyAlias")
                keyPassword = signProps.getProperty("keyPassword")
            }
        }
    }

    // 發行管道：github（含 GitHub Releases 自我更新）與 play（Google Play，不含自我更新）。
    // 兩者套件名相同，都是 com.github.toober77.smartreminder（不加 applicationIdSuffix）。
    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
        }
        create("play") {
            dimension = "distribution"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val rc = signingConfigs.getByName("release")
            if (rc.storeFile != null) signingConfig = rc
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    // 共用更新 lib AppUpdater：github 版查 GitHub Releases 並下載安裝；play 版用 Play 應用程式內更新
    "githubImplementation"(project(":updater-github"))
    "playImplementation"(project(":updater-play"))
    debugImplementation(libs.compose.ui.tooling)
}

// 便利指令：APK 給 GitHub Release、AAB 給 Google Play
tasks.register("releaseGithub") {
    group = "build"
    description = "建置 GitHub 版 APK"
    dependsOn("assembleGithubRelease")
}
tasks.register("releasePlay") {
    group = "build"
    description = "建置 Play 版 AAB"
    dependsOn("bundlePlayRelease")
}
