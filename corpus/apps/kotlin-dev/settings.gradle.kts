// Builds against the plugin and libraries of this checkout, which `./gradlew corpus` publishes to build/test-repo
// before it runs this build; it also passes their version as axlVersion (see corpus/README.md).
pluginManagement {
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri(settingsDir.resolve("../../../build/test-repo")) } }
            filter { includeGroup("org.axl"); includeGroup("org.axl.lang") }
        }
        gradlePluginPortal()
    }
    plugins {
        id("org.axl.lang") version providers.gradleProperty("axlVersion").get()
    }
}

dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri(settingsDir.resolve("../../../build/test-repo")) } }
            filter { includeGroup("org.axl") }
        }
        mavenCentral()
    }
}

rootProject.name = "kotlin-dev"

include("adventure", "money", "order-service")
