plugins {
    java
    id("org.axl.lang")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    implementation("commons-io:commons-io:2.22.0")
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core:5.20.0")
    testImplementation("org.apache.commons:commons-lang3:3.21.0")
    testImplementation("com.h2database:h2:2.2.224")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // Not run by the upstream build either; its 34 MB input is not kept in the corpus.
    exclude("**/perf/PerformanceTest*")
    filter {
        // Its 9 MB input is not kept in the corpus.
        excludeTestsMatching("org.apache.commons.csv.issues.JiraCsv198Test")
        // Reads a CSVRecord serialized by Commons CSV 1.6, whose values are a String[]; the port's are a List.
        excludeTestsMatching("org.apache.commons.csv.issues.JiraCsv248Test")
    }
}
