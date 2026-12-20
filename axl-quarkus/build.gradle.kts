// The runtime artifact of the Quarkus extension: it only names the deployment artifact, which Quarkus loads at build
// time and in dev mode.
plugins {
    `java-library`
    `maven-publish`
}

tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("META-INF/quarkus-extension.properties") {
        expand("version" to version)
    }
}

tasks.jar {
    manifest.attributes("Automatic-Module-Name" to "org.axl.quarkus")
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
}
