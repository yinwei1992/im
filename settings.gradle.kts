pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}

rootProject.name = "LiveLab"
include(
    ":app",
    ":live-api",
    ":live-capture",
    ":live-codec",
    ":live-muxer",
    ":live-protocol-rtmp",
    ":live-network",
    ":live-render",
    ":live-core"
)
