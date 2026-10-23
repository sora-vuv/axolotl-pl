plugins {
    application
    id("org.axl.lang")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

// Written for `axl run game/Main.axl`; Gradle compiles the same directory.
sourceSets.main {
    extensions.getByName<SourceDirectorySet>("axl").setSrcDirs(listOf("game"))
}

application {
    mainClass = "game.Main"
}

apply(from = "../../program-runs.gradle.kts")
