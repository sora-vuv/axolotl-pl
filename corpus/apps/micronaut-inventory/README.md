# Inventory on Micronaut

A REST service for stock items on Micronaut 4.10 (Netty, Serialization, Validation, Data JDBC with H2, Retry, Cache):
controllers with validated bodies and `HttpResponse`s, `@Serdeable` and `@Introspected` data classes, a `@Factory`,
`@ConfigurationProperties`, `@Requires`, application events, a `@Scheduled` job, a `@JdbcRepository` with derived
queries, `@Transactional`, an `@Around` interceptor, `@Retryable` and `@Cacheable`. Every Micronaut annotation
processor runs on the generated Java.

- `src/main/axl` (18 files) and `src/test/axl` (4 files). The one Java file, `Timed.java`, is the annotation type of
  the interceptor, which Axolotl cannot declare.
- Null mode: strict for the main sources, trusting `io.micronaut`; the tests keep the lenient mode (Mockito's argument
  matchers return null). `-PstrictNull=false`, `-Ptrust=a,b` and `-PstrictTests=true` change this.
- Changed for the current compiler: `ItemController.axl` writes `(created.value().id() ?: "")` where it added the
  nullable id of a new item to a string.
- Tests: 20 (`@MicronautTest` with the HTTP client, a mocked bean), all pass.

Run it alone with `./gradlew :corpus:app-micronaut-inventory`.
