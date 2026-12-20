plugins {
    application
    id("org.axl.lang")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

// Written for `axl run src/report/Main.axl sales.csv`; Gradle compiles the same directory.
sourceSets.main {
    extensions.getByName<SourceDirectorySet>("axl").setSrcDirs(listOf("src"))
}

application {
    mainClass = "report.Main"
}

apply(from = "../../program-runs.gradle.kts")
