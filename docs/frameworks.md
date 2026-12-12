# Frameworks

Axolotl classes are plain Java classes and records, so frameworks see them as they see Java code. A few rules exist
because frameworks subclass classes, set fields by reflection or build records from JSON. This page collects them;
[the language](language.md) describes the rest.

## Annotations on class parameters

An annotation of a class parameter, `class Svc(@Qualifier("fast") private val store: Store)`, goes where its
`@Target` allows: on the constructor parameter, and also on the field when it may stand there, as Java does for a
record component. So Spring's `@Qualifier`, Jackson's `@JsonProperty` and Bean Validation's constraints are seen by
constructor injection, deserialization and validation.

- Spring's `@Autowired` and `@Value`, and Micronaut's `@Value` and `@Property`, go on the parameter only, since the
  framework would inject the field again.
- JPA's `@Id` and `@Column`, which take no parameter, go on the field.
- `${...}` in annotation arguments, such as `@Value("${app.zone:UTC}")`, is left to the framework without a string
  template warning.

## Fields that frameworks set

picocli's `@Option` and `@Parameters`, Spring's `@Autowired` and `@Value`, `@Inject`, Mockito's `@Mock` and Spring's
`@MockitoBean` set a field by reflection once the object is built, also a final one; Micronaut's `@Value`, `@Property`
and `@Inject` and Quarkus's handling of MicroProfile's `@ConfigProperty`, JAX-RS's `@Context` and `@InjectMock` set only
a field that is not final and leave a `val` at its first value without a word. On a `val`
property all of them get a warning (AXL008): declare such a property with `var` or `late var`, or take the value as a
class parameter where the framework supports constructor injection.

A [late property](language.md#late-properties), `late var spec: CommandSpec`, is the usual form for values a framework
sets after it makes the object: picocli's `@Spec`, `@Parameters` and `@ParentCommand`, Mockito's `@Mock`, JUnit's
`@TempDir` and `@Autowired` fields. It needs no `?` or `!!`.

## Classes that frameworks subclass

An Axolotl class is final in Java, except where a framework needs a subclass.

Spring gives some annotations their behaviour through a subclass of the class: a CGLIB proxy for `@Transactional`,
`@Cacheable`, `@Async`, `@Validated`, `@Retryable`, `@PreAuthorize`, `@Secured` and `@Repository`'s exception
translation, and an enhanced class for `@Configuration`. A class that carries one of these, or `@Component` (and through
it `@Service`, `@Repository`, `@Controller`, `@RestController` and `@Configuration`), `jakarta.transaction.Transactional`
or `@SpringBootTest`, on itself or on one of its methods, is therefore not final in the generated Java; annotations that
carry one of them count too.

Micronaut gives its advice through a subclass it generates at compile time, whose constructor calls the class's own. A
class that carries `@Around`, `@Introduction` or an interceptor binding, on itself or on a method and also through other
annotations (Micronaut's `@Retryable`, `@CircuitBreaker`, `@Cacheable`, `@CachePut`, `@CacheInvalidate`,
`@Transactional`, `@Validated`, `@Async`, `@Refreshable` and `@MockBean`, and an interceptor's own annotation such as
`@Timed`), is not final in the generated Java either. Neither is a Micronaut bean, such as a `@Controller` or a
`@Singleton`, whose methods take or return values with `@Valid` or a constraint such as `@NotBlank`, since Micronaut
Validation checks them through such a subclass.

`--all-open com.example.Proxied` (repeatable, or separated by commas), `allOpen` in the Gradle and Maven plugins and
`"allOpen"` in `axl.json` add your own annotations, and classes of the build by name. Axolotl code still cannot extend
such a class (AXL001); Java code and frameworks can.

### Proxied fields

Spring's proxy is a subclass object with fields of its own, left at 0 or null, that passes method calls on to the
bean. Reading or setting a property of such a class from outside it (`svc.calls`, `svc.calls = 0`) is therefore an
error (AXL100): read and set the state through methods, such as `fn calls() -> Int = calls` next to `var calls`, or
the `calls()` that an interface's `val calls: Int` gives. Inside the class only `this` is sure to be the object itself:
another object of the class, such as the `other` of `equals` or `compareTo`, may be a proxy too, so `other.balance` is
an error there as well; call a method of it, `other.balance()`. The check runs in the javac plugin, so it also covers
beans whose type only javac knows, such as the result of `getBean`.

CDI's normal scopes work the same way: a bean annotated `@ApplicationScoped`, `@RequestScoped`, `@SessionScoped` or
`@ConversationScoped`, or with a scope that carries `@NormalScope`, is reached through a client proxy that Quarkus's
ArC makes at build time, so its properties are read and set through methods too. The class stays final in the Java,
since ArC removes `final` itself. `@Singleton` and `@Dependent` beans have no client proxy.

The message says what opened a class that Spring did not, or names the CDI scope: an annotation that carries Micronaut's `@Around`, such as
`@Timed`, an annotation that `allOpen` lists or one that carries it, a class that `allOpen` names, or Micronaut's
validation.

### Mocked beans in Micronaut tests

A class that tests replace with `@MockBean` is proxied when the tests compile, after the main classes are made: name it
in `allOpen`, `allOpen = listOf("app.Main.Prices")`, or replace it with a test `@Factory` method that carries
`@Singleton @Replaces(Prices.class)` and returns `Mockito.mock(Prices.class)`, which needs no subclass.

## JPA entities

A class JPA creates, with `@Entity`, `@Embeddable` or `@MappedSuperclass`, gets a protected constructor without
parameters that JPA calls before it sets the fields. Axolotl code cannot call it, and the class stays final, so lazy
associations are loaded eagerly. Do not add `@Entity` to `allOpen`: Hibernate's lazy proxies would answer field reads
with null.

## JSON: Jackson and Micronaut Serialization

The constructor of a public data class checks its non-null parameters, and the elements of its `List`, `Set` and
`Collection` fields and the keys and values of its `Map` fields whose types do not take null (see
[Java code calling Axolotl](language.md#java-code-calling-axolotl)). A deserializer such as Jackson builds the record
through this constructor, so `["a", null]` for a `List<String>` and a missing `String` field fail there, with
`parameter tags[1] of the Request constructor must not be null`; Spring answers 400. Java would build the record with
a null list without a word.

The checks also reach nested collections. For a field `val zones: Map<String, List<String>>`,
the JSON `{"zones":{"south":["Cork",null]}}` fails in the constructor at `zones[south][1]`.
Use `Map<String, List<String?>>` if null is a meaningful entry. This check runs when a library
constructs a public Axolotl record. Reading a bare list with Jackson's `TypeReference` bypasses
that constructor, so check for null elements yourself if the input can contain them.

The frameworks answer such a failure with a generic 400 that does not name the field (Quarkus REST with an empty body),
and Bean Validation never runs, so `@NotNull` on a field without `?` can never report. For request bodies whose errors
the client should see by field, declare the required fields with `?` and a constraint, `@NotNull val title: String?`,
or `@NotBlank val title: String?`: Bean Validation then names each missing field, in Spring and in Quarkus, and the
code reads the field after the validation with `!!` or a check. The compiler warns (AXL018) about `@NotNull`, from
`jakarta.validation` or `javax.validation`, on a field of a public data class or a parameter of a public class's
constructor whose type has no `?`. Parameters of methods are not warned about, since a validating proxy checks them
before the body runs.

- A missing `Int`, `Long`, `Boolean` or `Double` field is not null but 0 or false, which Jackson decides:
  `spring.jackson.deserialization.fail-on-null-for-primitives=true` rejects both `null` and a missing value.
- Micronaut Serialization leaves empty collections out of the JSON it writes (its default inclusion is `NON_EMPTY`),
  so `Page(List.of(), 0)` becomes `{"count":0}`, and reading it back fails in the constructor; set
  `micronaut.serde.serialization.inclusion: always` in `application.yml`.
- Jackson's `TypeReference` and Spring's `ParameterizedTypeReference` are written as anonymous subclasses with empty
  braces: `TypeReference<List<Book>>() {}` (see [Type tokens](language.md#type-tokens)).

## Bean Validation

Bean Validation's `@NotNull` is a check at run time and is accepted, while the nullness annotations of other libraries
are rejected in favor of `T?` (see [Nullness annotations](language.md#nullness-annotations)). On a nullable field its
`@Target` puts it on the type next to `@Nullable`, which Error Prone's MultipleNullnessAnnotations would report; the
plugins and `axl` turn that check off for generated code.

## Transactions and `Result`

`@Transactional` rolls back when the method throws; a method that returns `Err` returns normally, so the transaction
commits whatever it wrote before. Return `Err` before the first write, as checks of the input do, or, after a write,
mark the transaction for rollback before returning:
`TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()` (from
`org.springframework.transaction.interceptor`). With Micronaut, inject `TransactionOperations<Connection>` and mark
the transaction before returning `Err`: `transactions.findTransactionStatus().ifPresent({ status ->
status.setRollbackOnly() })`. A failure that should always undo the writes can also be thrown, and caught outside
the transactional method.

## Callbacks that throw checked exceptions

A method that implements a framework's Java method may throw the checked exceptions that method declares:
`doFilterInternal` of Spring's `OncePerRequestFilter` calls `chain.doFilter(request, response)`, and `mapRow` of a
`RowMapper` calls `rs.getLong("id")`. A private function used only as a method reference, `jdbc.query(sql,
Main::mapAuthor)`, may do the same. See [Checked exceptions](language.md#checked-exceptions).

## Strict null mode and libraries

[Strict null mode](language.md#java-code-without-nullness-annotations), the default, trusts packages annotated with Spring's
`@NonNullApi` and `@NonNullFields`, as it trusts `@NullMarked` code: Spring 6 annotates its own packages with the first,
Spring 7, Spring Boot 4 and Spring Data 4 with JSpecify's `@NullMarked`, so a Spring Boot 4 service needs no setting
for Spring itself. Lambdas get non-null parameters from Spring 7's signatures (`headers(Consumer<HttpHeaders>)`,
`onStatus(Predicate<HttpStatusCode>, ...)`) and from parameters annotated `@NotNull`, as in Javalin's `Handler`.
`@NullUnmarked` parts of Spring (`WebTestClient.BodySpec`) are not trusted. It also
trusts SLF4J's `LoggerFactory`, AssertJ's assertions, Mockito's and BDDMockito's mocks, stubs and verifications and its argument matchers (`any()`, `eq(x)`, which return
null by design, so `!!` would throw them), and
JUnit's `assertThrows`, `assertThrowsExactly` and `assertInstanceOf`, and what Jackson (3 and 2) and the Servlet API
document as never null, such as `JsonNode.path`, `writeValueAsString` and `getRequestURI`; `JsonNode.get`,
`readValue` of the JSON `null` and `getHeader` stay nullable. picocli (its writers), Micronaut's HTTP factories and blocking
client, Javalin, JDBI, the ANTLR runtime, Panache, JAX-RS, Quarkus REST, JBoss Logging, RestAssured and Hamcrest are
trusted for what they guarantee (the list is in
[the null-safety reference](null-safety.md#what-strict-mode-trusts)). A project that wants a library trusted as a
whole names it; trusting `org.jdbi` as a whole would also trust `one()` and `mapTo`, which give null for a SQL NULL:

```kotlin
axl {
    trustedPackages = listOf("picocli")
}
```

`--trust <package>`, Maven's `axl.trustedPackages` and `"trustedPackages"` in `axl.json` do the same. A source set
that leans on a Kotlin library or on unannotated Java of another team can turn strict mode off on its own:
`tasks.named<org.axl.gradle.GenerateAxlTask>("generateTestAxl") { strictNull = false }`. The details are in
[the null-safety reference](null-safety.md#what-strict-mode-trusts).

## JUnit and Mockito

A class whose methods carry `@Test` is a JUnit test class, and the assertions are imported as functions:
`import fn org.junit.jupiter.api.Assertions.assertEquals`.

- A nested JUnit class (`@Nested`) cannot be written, because Axolotl has no nested classes; use separate test files,
  or a Java test class.
- In strict null mode Mockito's argument matchers need no `!!`: `verify(items, never()).save(any())`.
- Axolotl classes are final, so mocking one needs Mockito 5 (its default mock maker handles final classes) or
  `mockito-inline` with Mockito 4.
- `Assertions.fail` is not an exit: after it the compiler still wants a value or a `return`. Write
  `throw AssertionError("...")` instead.
- Test and lifecycle methods may call Java methods that declare checked exceptions directly, as with `throws
  Exception` in Java: `val response = client.send(request, handler)`; an exception fails the test. Helper functions of
  the test class still need `attempt`.
- Mockito's `when` is a keyword in Axolotl and is written in backticks: ``Mockito.`when`(supplier.get()).thenReturn("x")``
  or `` import fn org.mockito.Mockito.`when` ``.
- Fields set by `@Mock`, `@TempDir` or `@MockitoBean` are `late var` properties.

## gRPC and protobuf

The protobuf Gradle plugin and Axolotl's work together without configuration: `generateAxl` runs after
`generateProto`, and the generated Java counts as the build's own, so strict null mode trusts it.

- A service extends the generated base, `class LibraryService(...) : LibraryGrpc.LibraryImplBase()`. Its methods get
  `@Override`, and a misspelled one gets a warning that names the method it probably meant.
- A streaming method returns a class that implements `StreamObserver<T>`; an interceptor is a generic method,
  `fn interceptCall<ReqT, RespT>(...)`; `ServerCall.Listener<ReqT>() {}` refuses a call, and a forwarding call is a
  generic class, `class Audited<A, B>(call: ServerCall<A, B>) : SimpleForwardingServerCall<A, B>(call)`, created with
  `Audited(call)`.
- Errors of a call are handled with `attempt ... else e: StatusRuntimeException -> ...`.
- Strict null mode knows grpc-java and protobuf-java-util (see
  [the null-safety reference](null-safety.md#what-strict-mode-trusts)); no `trustedPackages` are needed.
- `axl run -cp ...` runs the program with its own protobuf version, not the compiler's.

## Quarkus

Quarkus reads the classes after javac, so it sees Axolotl's classes as any Java classes; a Quarkus 3.40 service with
REST, CDI, Panache and `@QuarkusTest` builds and runs with the Gradle plugin and Quarkus's own.

- Final classes need nothing: ArC opens normal-scoped and intercepted beans itself and adds the constructor without
  parameters that CDI needs.
- Bean state is read through methods, since other beans hold ArC's client proxy (see [Proxied fields](#proxied-fields)).
- Configuration: `@ConfigProperty` on a class parameter (constructor injection) or a `late var`, not on a `val` (AXL008);
  a `@ConfigMapping` interface with `fn name() -> String` methods.
- Producers, observers and `@Scheduled` methods may be private; they get no "never used" warning.
- Panache's entity pattern works with class parameters; `Item.find(...)` calls the static methods. The top-level
  functions of an entity's file are static methods of the entity, so they must not reuse Panache's names such as `count`.
- `jakarta.transaction.Transactional` commits when a method returns an `Err` after a write; call
  `QuarkusTransaction.setRollbackOnly()` before returning it.
- When a `RestResponse` builder leaves `Object` as its type argument, put the call in a `val` with its type written.
  Container element constraints are written on type arguments: `List<@Valid Item>`, `List<@NotBlank String>`.
- Strict null mode trusts what Panache, JAX-RS, Quarkus REST, JBoss Logging and RestAssured guarantee; `findById`,
  `firstResult` and `PanacheEntity.id` stay nullable.
- Tests: `@QuarkusTest` classes with `@Inject late var` and `@InjectMock late var`, and RestAssured with `` `when`() ``.
- Dev mode: add the extension, `implementation("org.axl:axl-quarkus:<version>")` with Gradle or the
  `org.axl:axl-quarkus` dependency with Maven. Dev mode (`quarkusDev`, `mvn quarkus:dev`) then compiles a changed `.axl`
  file in `src/main/axl` on the next request, as it does with Java (about 2.5 s for a small service, against about
  1.8 s for a Java edit). Only the changed files are translated and compiled, with the others read for their
  declarations; files that depend on them are compiled again by the next build. Dev mode runs Axolotl's own checks and
  javac but not Error Prone and NullAway, which the build runs. Classes compiled in dev mode report `.axl` lines, and
  errors show on the error page at the `.axl` file and line. With Gradle the plugin passes the `axl` block's options to
  dev mode; with Maven, repeat the options that differ from the defaults in quarkus-maven-plugin's configuration,
  `<compilerOptions><compiler><name>axl</name><args><arg>strictNull=false</arg><arg>trustedPackages=com.example</arg></args></compiler></compilerOptions>`
  (`strictNull`, `trustedPackages`, `allOpen`, `inlineElvis`, `paramChecks`; lists separated by commas). Only
  `src/main/axl` is watched: test sources in continuous testing are not compiled by the extension.

## Building a Micronaut application with `axl`

`axl build`, `check` and `run` take `--processor-path <path>` and run its annotation processors, such as Micronaut's;
without them the application has no beans. Processors on `-cp` get a warning. The classes keep their parameter names
(`-parameters`). See [the command line](install.md#command-line).
