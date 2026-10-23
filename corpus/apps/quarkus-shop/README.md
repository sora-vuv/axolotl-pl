# Shop on Quarkus

A REST service for products and stock movements on Quarkus 3.40 (Quarkus REST with Jackson, Hibernate Validator,
Hibernate ORM with Panache, H2, the scheduler): resources with validated parameters, exception mappers, CDI beans with
constructor injection, a producer, `@ConfigProperty` and a `@ConfigMapping`, a CDI event and its observer, a
`@Scheduled` job, a Panache entity and a repository, `@Transactional`. The build packages it with the Quarkus build
steps, which read the classes compiled from Axolotl.

- `src/main/axl` (15 files) and `src/test/axl` (3 files), no Java.
- Null mode: strict (the plugin's default) for the main sources; the tests keep the lenient mode.
  `-PstrictNull=false`, `-Ptrust=a,b` and `-PstrictTests=true` change this.
- Changed for the corpus: in the test profile the scheduler starts halted
  (`%test.quarkus.scheduler.start-mode=halted` in `application.properties`). The job's first run, 2 seconds after
  start, sometimes fell inside `BeansTest.runsTheJob`, which then counted two runs instead of one.
- Tests: 10 (`@QuarkusTest` with RestAssured, `@InjectMock`), all pass.

Run it alone with `./gradlew :corpus:app-quarkus-shop`.
