plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    id("com.github.toober77.appupdater.android-app")
}

// flavor（github / play）、release 簽章、releaseGithub / releasePlay、play manifest 檢查由 AppUpdater build-logic 外掛提供。
// 簽章：建置時把 repo 以外的 smartreminder.properties 內容匯出成 SMARTREMINDER_STORE_FILE 等環境變數（不寫進 repo）。
// 環境變數沒設定時 release 維持未簽章，建置不會失敗。
appUpdaterApp {
    signingEnvPrefix.set("SMARTREMINDER")
}

android {
    namespace = "com.github.toober77.smartreminder"

    defaultConfig {
        applicationId = "com.github.toober77.smartreminder"
        minSdk = 26
        versionCode = 11
        versionName = "1.0.10"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    // Compose 更新入口：主畫面 UpdateIconButton、設定頁 AboutUpdateSection
    implementation(project(":updater-compose"))
    debugImplementation(libs.compose.ui.tooling)
}
