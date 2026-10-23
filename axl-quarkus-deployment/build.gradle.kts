// The deployment artifact of the Quarkus extension: compiles changed .axl files in dev mode.
plugins {
    `java-library`
    `maven-publish`
}

dependencies {
    api(project(":axl-quarkus"))
    implementation(project(":axl-compiler-javac"))
    implementation(project(":axl-smap"))
    // The application's Quarkus provides it.
    compileOnly(libs.quarkus.core.deployment)
    testImplementation(libs.quarkus.core.deployment)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    @Suppress("UNCHECKED_CAST")
    jvmArgs(rootProject.extra["errorProneJvmArgs"] as List<String>)
}

tasks.jar {
    manifest.attributes("Automatic-Module-Name" to "org.axl.quarkus.deployment")
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
}
