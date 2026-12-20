import com.google.protobuf.gradle.id

plugins {
    java
    application
    id("com.google.protobuf") version "0.10.0"
    id("org.axl.lang")
}

val grpcVersion = "1.85.1"
val protobufVersion = "4.36.2"

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

dependencies {
    implementation("io.grpc:grpc-protobuf:$grpcVersion")
    implementation("io.grpc:grpc-stub:$grpcVersion")
    implementation("com.google.protobuf:protobuf-java:$protobufVersion")
    implementation("com.google.protobuf:protobuf-java-util:$protobufVersion")
    compileOnly("org.apache.tomcat:annotations-api:6.0.53")
    runtimeOnly("io.grpc:grpc-netty-shaded:$grpcVersion")

    testImplementation("io.grpc:grpc-testing:$grpcVersion")
    testImplementation("io.grpc:grpc-inprocess:$grpcVersion")
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

protobuf {
    protoc { artifact = "com.google.protobuf:protoc:$protobufVersion" }
    plugins {
        id("grpc") { artifact = "io.grpc:protoc-gen-grpc-java:$grpcVersion" }
    }
    generateProtoTasks {
        all().forEach { it.plugins { id("grpc") } }
    }
}

application {
    mainClass = "library.LibraryServer"
    applicationDefaultJvmArgs = listOf("-Xmx512m")
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "512m"
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}


// Strict null mode stays on. grpc-java annotates what may be null (JSR-305 @Nullable) but not what never is, and
// protobuf-java annotates nothing; trust the members this code uses that are documented never to return null.
// Not all of io.grpc: Context.getDeadline, Context.Key.get and Context.cancellationCause return null unannotated.
axl {
    trustedPackages = listOf(
        "io.grpc.Status",
        "io.grpc.StatusRuntimeException",
        "io.grpc.Context.current",
        "io.grpc.Context.key",
        "io.grpc.Context.withValue",
        "io.grpc.Contexts.interceptCall",
        "io.grpc.Metadata.Key.of",
        "io.grpc.Channel.newCall",
        "io.grpc.ManagedChannelBuilder",
        "io.grpc.ServerBuilder",
        // The fluent rule misses steps inherited from these generic builder bases (see probes/fluent-after-wildcard).
        "io.grpc.ForwardingChannelBuilder2",
        "io.grpc.ForwardingServerBuilder",
        "io.grpc.inprocess",
        "com.google.protobuf.util.Timestamps",
    )
}
