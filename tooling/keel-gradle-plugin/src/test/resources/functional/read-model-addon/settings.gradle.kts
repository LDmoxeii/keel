pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories {
        maven { url = uri("__CAP4K_FUNCTIONAL_REPO__") }
        mavenCentral()
    }
}
rootProject.name = "read-model-consumer"
include("domain", "application", "adapter", "addon")
