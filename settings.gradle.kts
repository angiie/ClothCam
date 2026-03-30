pluginManagement {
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

rootProject.name = "ClothCam"

include(":app")
include(":core:device-profile")
include(":feature:camera")
include(":feature:display")
include(":feature:remote-control")
include(":data:media")
