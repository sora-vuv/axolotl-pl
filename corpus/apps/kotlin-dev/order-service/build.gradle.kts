plugins {
    application
    id("org.axl.lang")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

// Written for `axl run shop/Demo.axl`; Gradle compiles the same directory.
sourceSets.main {
    extensions.getByName<SourceDirectorySet>("axl").setSrcDirs(listOf("shop"))
}

application {
    mainClass = "shop.Demo"
}

apply(from = "../../program-runs.gradle.kts")
