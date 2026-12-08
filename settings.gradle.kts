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
        maven { url = uri("https://jitpack.io") } // Tesseract OCR for Sobran Ultra
    }
}
rootProject.name = "IdentityBuild"
include(":app")
include(":papka")
include(":sobran")
