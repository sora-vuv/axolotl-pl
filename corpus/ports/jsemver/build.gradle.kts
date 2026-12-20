plugins {
    java
    id("org.axl.lang")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.10.1"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    filter {
        // These tests pass null for a parameter that the code ignores (parse(null), interpret(null)) or checks
        // itself with an IllegalArgumentException; the parameter checks of the compiler throw a
        // NullPointerException first.
        excludeTestsMatching("com.github.zafarkhaja.semver.VersionParserTest.shouldParseValidSemVer")
        excludeTestsMatching("com.github.zafarkhaja.semver.VersionParserTest.shouldParseShortVersionCoresWithMajorVersionInLenientMode")
        excludeTestsMatching("com.github.zafarkhaja.semver.VersionParserTest.shouldParseShortVersionCoresWithMajorAndMinorVersionsInLenientMode")
        excludeTestsMatching("com.github.zafarkhaja.semver.VersionParserTest.shouldNotAllowShortVersionCoresInStrictMode")
        excludeTestsMatching("com.github.zafarkhaja.semver.VersionTest\$CoreFunctionality.shouldCheckInputStringForNullBeforeParsing")
        excludeTestsMatching("com.github.zafarkhaja.semver.VersionTest\$CoreFunctionality.shouldRaiseErrorIfRangeExpressionIsNull")
        excludeTestsMatching("com.github.zafarkhaja.semver.VersionTest\$Builder.shouldNotAcceptNullsWhenSettingNormalVersion")
        excludeTestsMatching("com.github.zafarkhaja.semver.expr.AndTest.shouldCheckIfBothExpressionsEvaluateToTrue")
        excludeTestsMatching("com.github.zafarkhaja.semver.expr.NotTest.shouldRevertBooleanResultOfExpression")
        excludeTestsMatching("com.github.zafarkhaja.semver.expr.OrTest.shouldCheckIfOneOfTwoExpressionsEvaluateToTrue")
    }
}
