pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google(); mavenCentral()
        maven { url = uri("https://artifacts.videolan.org/vlc-android/maven") }
    }
}
rootProject.name = "ANES-TV-Native"
include(":app")
