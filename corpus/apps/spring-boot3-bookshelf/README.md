# Bookshelf on Spring Boot 3

A REST service for books and authors on Spring Boot 3.5 (Spring MVC, JDBC with H2, Bean Validation), written in
Axolotl to try the language with Spring: `@Transactional` services behind CGLIB proxies, `@Repository`,
`@Configuration` classes, a `OncePerRequestFilter`, a `RowMapper`, `@Value` and `@Qualifier` on constructor
parameters, configuration properties and a custom constraint validator.

- `src/main/axl` (23 files) and `src/test/axl` (10 files). The one Java file, `ValidIsbn.java`, is an annotation type,
  which Axolotl cannot declare.
- Null mode: strict for the main sources; the tests keep the lenient mode, since AssertJ, Mockito and Jackson have
  no nullness annotations.
- Tests: 47 (MockMvc, JDBC, a rollback through the transaction proxy, injection of qualified beans and values), all
  pass.

Run it alone with `./gradlew :corpus:app-spring-boot3-bookshelf`, or `bootRun` in this directory (see
corpus/README.md for the arguments).
