# Tasks on Javalin and JDBI

A REST service for tasks written mostly with lambdas, on Javalin 6.7 and JDBI 3 with H2 and Jackson: routes,
validators, before and after handlers, exception handlers, server-sent events and a WebSocket; JDBI's fluent API and
its SqlObject interfaces; virtual threads, a `CompletableFuture` chain and a `java.net.http` client.

- `src/main/axl` (11 files) and `src/test/axl` (5 files), no Java.
- Null mode: lenient; `-PstrictNull=true`, `-Ptrust=a,b` and `-PstrictTests=true` select strict mode.
- Tests: 26 (javalin-testtools, AssertJ), all pass.

Run it alone with `./gradlew :corpus:app-javalin-tasks`.
