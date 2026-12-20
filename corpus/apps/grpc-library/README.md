# Library on gRPC

A gRPC service for books on grpc-java 1.85 and protobuf-java 4.36, built with the protobuf Gradle plugin: unary,
server-streaming, client-streaming and bidirectional methods; messages with nested messages, enums, `oneof`s, maps,
optional fields and timestamps; a server interceptor, client interceptors, blocking, async and future stubs, retries
and deadlines.

- `src/main/proto` (the service), `src/main/axl` (10 files) and `src/test/axl` (1 file), no hand-written Java.
- Null mode: strict, trusting the grpc-java members this code uses that never return null (listed in
  `build.gradle.kts`).
- Tests: 12, on an in-process server, all pass.

Run it alone with `./gradlew :corpus:app-grpc-library`.
