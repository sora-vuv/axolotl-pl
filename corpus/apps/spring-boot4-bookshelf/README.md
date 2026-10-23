# Bookshelf on Spring Boot 4

The bookshelf of `spring-boot3-bookshelf`, moved to Spring Boot 4.1 and Spring Framework 7 (Spring MVC, Spring Data
JDBC with H2, Bean Validation), with a reviews module on Spring Data JDBC repositories. It was written to see how
Axolotl's null checks read the JSpecify annotations of Spring 7.

- `src/main/axl` (27 files) and `src/test/axl` (12 files). The one Java file, `ValidIsbn.java`, is an annotation type,
  which Axolotl cannot declare.
- Null mode: lenient by default; `-PstrictMain=true`, `-PstrictTests=true` and `-Ptrust=a,b` select strict mode and
  trusted packages.
- Tests: 55 (MockMvc, the REST test client, Spring Data JDBC), all pass.

Run it alone with `./gradlew :corpus:app-spring-boot4-bookshelf`.
