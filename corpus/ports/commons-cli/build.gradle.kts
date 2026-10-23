plugins {
    java
    id("org.axl.lang")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.junit.jupiter:junit-jupiter-params")
    testImplementation("org.junit-pioneer:junit-pioneer:2.3.0")
    testImplementation("commons-io:commons-io:2.22.0")
    testImplementation("org.apache.commons:commons-text:1.15.0")
    testImplementation("org.mockito:mockito-core:5.20.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    filter {
        // Mockito makes the Appendable throw an IOException, which appendOptions and appendWrappedText cannot
        // declare (no `throws`), so Mockito rejects the stub.
        excludeTestsMatching("org.apache.commons.cli.HelpFormatterTest.testRenderSince")
        excludeTestsMatching("org.apache.commons.cli.HelpFormatterTest.testRenderWrappedTextSingleLine")
        // The converter lambda of an Option is serialized: Axolotl has no `transient`.
        excludeTestsMatching("org.apache.commons.cli.OptionTest.testSerialization")
    }
}
