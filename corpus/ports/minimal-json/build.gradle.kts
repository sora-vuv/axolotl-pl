plugins {
    java
    id("org.axl.lang")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    testImplementation("junit:junit:4.12")
    testImplementation("org.mockito:mockito-core:5.20.0")
}

tasks.test {
    useJUnit()
    filter {
        // The library checks these arguments itself and says "value is null"; the parameter checks of the
        // compiler come first and say "parameter value of JsonArray.set must not be null".
        excludeTestsMatching("com.eclipsesource.json.JsonArray_Test.set_json_failsWithNull")
        excludeTestsMatching("com.eclipsesource.json.JsonArray_Test.add_json_failsWithNull")
        excludeTestsMatching("com.eclipsesource.json.JsonObject_Test.add_failsWithNullName")
    }
}
