pluginManagement {
    includeBuild("AppUpdater/build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "SmartReminder"
include(":app")

// 共用更新 lib AppUpdater（git submodule）
include(":updater-core", ":updater-github", ":updater-play")
project(":updater-core").projectDir = file("AppUpdater/updater-core")
project(":updater-github").projectDir = file("AppUpdater/updater-github")
project(":updater-play").projectDir = file("AppUpdater/updater-play")

// Compose 更新入口元件（UpdateIconButton、AboutUpdateSection）
include(":updater-compose")
project(":updater-compose").projectDir = file("AppUpdater/updater-compose")
