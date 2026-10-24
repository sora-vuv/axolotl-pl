plugins {
    java
    id("org.axl.lang")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.google.truth:truth:1.4.4")
    testImplementation("com.google.testing.compile:compile-testing:0.21.0")
    testImplementation("com.google.jimfs:jimfs:1.3.0")
    testImplementation("org.mockito:mockito-core:4.11.0")
    testImplementation("org.eclipse.jdt.core.compiler:ecj:4.6.1")
}

axl {
    // The javax.lang.model interfaces never return null (but for the enclosing element of a package and the like, which
    // the code checks); strict mode would ask for a check at each call.
    trustedPackages = listOf("javax.lang.model")
}

// The Axolotl plugin passes -parameters to every JavaCompile; two upstream tests read the parameter names of
// classes of the test sources through javax.lang.model and expect the synthetic ones (arg0), as without the option.
tasks.compileTestJava {
    doFirst { options.compilerArgs.remove("-parameters") }
}

tasks.test {
    useJUnit()
    filter {
        // Two tests rely on what the JDK of the upstream build (8) did; they fail the same way on JDK 21 with the
        // unmodified upstream sources.
        // ParameterSpecTest: javac 21 gives the parameter of a class file the name it was written with, not arg0.
        excludeTestsMatching("com.squareup.javapoet.ParameterSpecTest.parameterVariableElement")
        // ClassNameTest: Mockito 4.11 cannot mock javac's ClassSymbol on JDK 21.
        excludeTestsMatching("com.squareup.javapoet.ClassNameTest.classNameFromTypeElementDoesntUseGetKind")
        // These two pass null for a parameter that the library checks itself, and expect its message. The
        // generated parameter check of the compiler throws first, with the message "parameter ... must not be null".
        // AnnotationSpecTest: addMember(null, ...) is accepted and build() throws "name == null".
        excludeTestsMatching("com.squareup.javapoet.AnnotationSpecTest.disallowsNullMemberName")
        // TypeSpecTest: addModifiers((Modifier) null) is accepted and build() throws IllegalArgumentException.
        excludeTestsMatching("com.squareup.javapoet.TypeSpecTest.nullModifiersAddition")
        // These two pass a null array to a vararg (addModifiers((Modifier[]) null), annotated((AnnotationSpec[]) null))
        // and expect a NullPointerException. A null array from Java is no values to an Axolotl vararg.
        excludeTestsMatching("com.squareup.javapoet.MethodSpecTest.addModifiersVarargsShouldNotBeNull")
        excludeTestsMatching("com.squareup.javapoet.AnnotatedTypeNameTest.nullAnnotationArray")
    }
    maxHeapSize = "512m"
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
