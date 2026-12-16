pluginManagement {
    repositories {
        google()
        val mirror = providers.environmentVariable("PIANOKIT_MAVEN_MIRROR").orNull
        if (mirror == null) mavenCentral() else maven(mirror)
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        val mirror = providers.environmentVariable("PIANOKIT_MAVEN_MIRROR").orNull
        if (mirror == null) mavenCentral() else maven(mirror)
    }
}
rootProject.name = "ChadsPianoKit"
include(":app")
