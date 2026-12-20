# Null-safety reference

The rules of null safety are in [the language](language.md#null-safety). This page lists the JDK and library methods
that those rules treat specially. The lists are kept in the compiler as tables (`PlatformValues` and `NullChecker`),
because Java's documentation, not its types, says which methods give or reject null; [Decisions](decisions.md)
explains why.

## Nullable elements in `flatMap`

For `rows: List<List<String?>>`, the result of `rows |> flatMap { it }`
is a `List<String?>`. To count characters in the strings that are present,
write `rows |> flatMap { it } |> filter { it != null } |> map { it.length() } |> sum`.
To keep a position for each element, use `map { it?.length() ?: 0 }`
after flattening.

The input to the mapper can itself be nullable. With
`rows: List<List<String>?>`, filter out null rows **before** `flatMap`
or supply an empty list for each missing row.

## Returning a collection from a stream mapper

With `rows: List<List<String?>>`, both `rows |> map { it }` and
`rows |> map { row -> return row }` keep the nullable elements of each
row. After `get(0).get(0)` the value is still a `String?`. The same
rule applies when a Java `Stream.map` or `Stream.flatMap` callback
returns a local variable.

If one branch returns an existing `List<String>` and another returns
an existing `List<String?>`, treating both as `List<String?>` would
let the caller write null into the first list. Keep the same element
type on both paths or copy the elements into a new list. A null
assertion on the list itself does not change what it may contain.

## Nullable components in patterns

An `Ok` can hold null. For example, a warehouse lookup can succeed
without finding a location. With `Result<String?, String>`, the
successful value still has type `String?` in the `Ok` branch.

```axl
fn location(r: Result<String?, String>) -> String = when (r) {
    is Ok -> r.value?.trim() ?: "missing"
    is Err -> r.error
}
```

The same rule applies to a nullable error in `Err` and to the fields
of a data class or a Java record. For `Result<List<String?>?, String>`,
check the list before reading it and handle a missing element too.
For example, after `val values = r.value` in the `Ok` branch,
`if (values == null || values.isEmpty()) "empty" else values.get(0)?.trim() ?: "empty"`
handles all three cases. If the list is always nonempty when present,
`r.value?.get(0)?.trim() ?: "empty"` is enough. The two safe calls
handle the missing list and the missing element separately. An empty
list would still throw at `get(0)`.

## Successful values in `mapResult`

For a mapper returning `Result<T, E>`, the output list must accept the values of `T`.
For example, `Result<String?, String>` requires a list that can hold null names.
The check follows bounds such as `R : Result<String?, String>` and also runs when
NullAway is disabled. If a Java method returns `Result<?, String>` or
`Result<? super String, String>`, its successful value can be null.
Use `List<Object?>` to keep those values. A method returning
`Result<? extends String, String>` in a `@NullMarked` scope can fill a
`List<Object>`.

In strict mode, a Java library method with no nullness annotations can return
a non-null `Result` containing a null name. Applying `!!` to that result
checks only the wrapper. Give the Java method a nullness contract or validate
the value inside the mapper.

Nested collections can be shared. Storing a `List<String?>` as a `List<String>`
can make reads unsafe. Storing a `List<String>` as a `List<String?>` would let
a caller write null into a list whose original owner expects non-null strings.
Keep the inner element type unchanged or copy and convert the inner list.

The compiler compares the successful value as the type the output list will hold.
For example, if a Java library declares `Aliases extends ArrayList<@Nullable String>`,
its aliases can go into a `List<List<String?>>`. A `List<List<String>>` would lose
the element's `@Nullable`. This check follows type parameters of an enclosing
class too. In strict mode an unmarked library class that extends `ArrayList<String>`
without any nullness contract can also contain nulls. Mark the class
`@NullMarked` or the element `@NonNull` if the library guarantees non-null names.

## Shared collections in `List.of`, `Set.of` and `Map.of`

Let `strict` be a `List<String>` and `loose` a `List<String?>`.
`List.of(strict, loose)` cannot safely expose both lists as
`List<String?>`. Even though the outer list is immutable, a caller
could still get the first list and add null to it.

Use `List.of(ArrayList(strict), loose)` to make an independent copy
of the first list. The copy can accept null without changing
`strict`. A choice inside a single argument, such as
`List.of(if (flag) strict else loose)`, requires the same care.
For `Map.of` the checks apply separately to keys and values.

## Several callbacks with a common result type

Suppose `choose` takes two `Function<String, R>` arguments and returns
the result of one of them. If the functions return existing lists,
one a `List<String>` and the other a `List<String?>`, neither order is
safe. Reading the result as `List<String>` would assume every element
is present. A `List<String?>` result would allow a caller to put null
in a list that belongs to someone else. Use a common element type or
make independent copies. This check applies when the same type variable
is the direct result of each functional interface.

## Stored callbacks in generic calls

A stored function keeps the nullability of its inputs and results when passed to
an Axolotl generic function or constructor. If an ordinary argument fixes the
callback input, that callback must accept the argument's nullability. In strict
mode this includes a possibly null result from an unannotated Java library.
Check that value, use `?:` or `!!`, or supply a callback with a nullable input.

A shared input/result type variable also preserves nested invariant qualifiers:
a callback returning an existing `List<String>` cannot expose it as
`List<String?>` through generic inference. Non-null values can still be used as
nullable results at the root. Inherited functional interfaces and reordered
supertypes use their projected parameter order.

A conditional callback passed to an unambiguous Axolotl call of the current
file or class keeps a known written Java SAM contract from named parameters or explicitly typed locals when that interface
has no parent interfaces and matches the formal parameter's SAM owner. A non-null
value can therefore be passed to the selected nullable-input callback without a
spurious NullAway mismatch. Both stored branches must have the same full type;
a fresh lambda is checked against the known branch's contract. Unknown or
inferred bindings, inherited SAMs, wildcard targets, ambiguous call contexts and
Axolotl source interfaces keep the existing inference path.

For a stable inferred callback loaded from a Java library, binary type-use
annotations survive `!!`, `Objects.requireNonNull` and local aliases. The
callback contract is saved at initialization: changing the variable whose value
was passed into its factory does not change the callback's captured value or
result contract. An explicit `@NonNull T` input remains non-null even when T is
inferred from a nullable argument. Reassigned callbacks keep their existing
checking path; an unknown Java input is not proof that a callback accepts null.

Concrete functional parameters of Axolotl and null-marked Java calls also check
stored callback inputs: a callback whose Java input has unknown nullness cannot
be passed to a consumer that may call it with null. Nullable input roots are
checked separately from invariant nested type arguments. The nullable-accepting
JDK factories `Comparator.nullsFirst`, `Comparator.nullsLast` and
`Predicate.isEqual` have explicit input models. `Function.identity` and
`UnaryOperator.identity` additionally keep input and result qualifiers coupled.
These facts follow non-null assertions and stable local aliases. Natural/reverse
order comparators explicitly reject null, including their reversal wrappers.

Fixed binary Java callback parameters retain their declared type-use qualifiers
when passed through ordinary, inherited, constructor and varargs calls. The
compiler restores annotations omitted by Java 21 parameter mirrors before
checking the contract. Method-level `@NullMarked` is honored for closed SAM
parameters even on an unmarked owner. Concrete lower-bound inputs such as
`Function<? super @Nullable String,String>` are checked separately when the SAM
result is fixed and non-wildcard. A callback accepting Object still needs to
admit null; an ArrayList input is projected to a callback accepting Iterable
without discarding nested qualifiers. Checked expanded varargs use the same
contract. Generic bounds, other wildcard inputs/results, actual callback arrays
and outer callback containers retain their previous path. Opaque generic input
inference is not promoted to proof that a callback accepts null.

A stored callback passed to a fixed consumer also keeps the input contract of
callable values it returns. A factory returning `Function<String,String>` cannot
serve a consumer that invokes that returned function with null. This includes
callable values inside concrete containers and callable supertypes such as
`String` viewed as `Comparable<String>`. Nullable returned-callable inputs and
matching non-null consumers retain their existing checks. Nested object type
arguments may still impose invariant restrictions before invocation checking.
Generic result/consumer bounds and fresh lambda/method-reference results retain their
previous checking path. Recursive SAM results are unfolded once per owner along
each result path; input checks still run at the repeated view. Declaration-derived supertypes
are also expanded once per owner on a path; finite explicit container nesting is
checked separately. This finite check
does not establish arbitrary expanding or rotating recursive contracts.

Binary annotation restoration replaces only the annotation metadata at the
current type location. Root qualifiers, unrelated type-use annotations, nested
arguments, owner/member qualifiers, array levels and wildcard bounds are kept
separately. Repeated restoration leaves the original javac symbol types intact.

For Java wildcard declarations, `? extends @Nullable List<T>` permits an inferred
callback type F with a non-null List result; the upper bound does not fix F's
result to its own nullability. An exact `@Nullable List<T>` callback result keeps its written
nullable contract at a known non-null consumer boundary. JSpecify recognizes
annotations on wildcard bounds, while an annotation on the `?` itself, such as
`@Nullable ? extends @NonNull List<T>`, has no defined JSpecify meaning. Place
the annotation on the type whose nullness you intend to describe; see
[recognized annotation locations](https://jspecify.dev/docs/spec/#recognized-locations-for-type-use-annotations).

These comparisons do not establish that an unchecked Java factory honors every
type argument inferred for its return type. A factory that casts a callback
returning null to a non-null-result F can still fail when invoked. The retained
[wildcard audit](audits.md#round-126-wildcard-annotation-locations-and-external-factory-contracts) records
safe narrowing controls and these external contract violations separately.
It does not establish complete JSpecify conformance.

## Java field contracts

An explicit `@NonNull` field rejects simple assignments of null or a nullable
value, including a field of type `@NonNull T` when the receiver's actual T is
nullable. `@Nullable` takes priority if both qualifiers appear. An unannotated
field keeps its existing assignment rules.

Reading restored binary field metadata currently has a narrower proof: scalar
nongeneric, nonfunctional types without an enclosing instance owner and whose
hierarchy has no generic owner except `Comparable<Self>`, and one-dimensional
primitive arrays. A non-null array,
List or callback root does not prove its elements or results non-null. Compound
binary fields can therefore retain an unknown-Java-root refusal with
`--no-null-checks`, even when a root-only operation is safe. Explicit assertions
do not repair all existing nested-metadata limitations.

Simple assignments to an array field also preserve explicit `@NonNull`
component roots: a nullable element or inner row cannot be stored where that
array level explicitly requires non-null. The check follows the target's array
levels and stops at its leaf, so storing String[] objects in Object[] does not
impose a contract on the Strings inside those objects. Nullable has priority
if both qualifiers appear. Other bare/open target components and unknown child
provenance keep their existing checking paths. This does not enforce full
mutable-array invariance or prevent every unsafe alias mutation; see the
[array-store audit](audits.md#round-132-explicit-non-null-array-field-stores).
The [standalone store replay](audits.md#round-133-reproducible-array-field-store-audit)
checks source and actual-JAR declarations in both modes without running Gradle.

Concrete class and array component roots also take their default from a
JSpecify null-marked declaration scope, unless that level is explicitly
Nullable. The nearest qualified NullMarked/NullUnmarked marker decides; in the
absence of a nearer decision, top-level kotlin.Metadata stops a package default.
An explicit inner or top-level NullMarked still wins. A scope alone does not
make bare T non-null. These checks use the field declaration's scope and retain
their existing unknown-child and alias-mutation limits; see the
[scoped-default audit](audits.md#round-135-scoped-defaults-for-concrete-array-components).

In strict mode, writing an external Java FIELD array with unspecified concrete
component nullability into a known non-null component target is an AXL104 error.
A non-null array root or root `!!` does not certify elements. The writer follows
stable inferred aliases and root assertions, without changing read or callback
permissions. Owned source/class directories, configured trust, existing library
models, Kotlin declarations and relaxed mode keep their prior policies.
Explicit non-null/default component contracts and primitive leaves are distinct
from UNKNOWN. Other arbitrary calls and witnesses, reassigned aliases and unresolved
T bindings remain outside this selected provenance trace; see the
[UNKNOWN array-write audit](audits.md#round-136-writer-local-unknown-java-array-components).

The writer also retains UNKNOWN through the exact runtime identity operations
`Nulls.box`, `Nulls.typed(...).value()` and `Nulls.inferred(...).value()`: they
preserve the reference without checking elements. Qualification does not alter
that behavior. This negative evidence supplies no read/callback permission and
no positive constructor-binding proof. Only the matched declarations and
factory/accessor pairs are recognized. The writer also follows stable inferred
local aliases of Typed/Inferred wrappers back to that exact factory, retaining
the same negative evidence through chains of wrapper and array aliases.
Known root assertions (`!!`, `Nulls.sure` and `Objects.requireNonNull`) on
wrapper receivers or initializers preserve that UNKNOWN evidence: they check
the wrapper reference, not its array elements. Reassigned wrappers,
constructors and arbitrary wrapper-producing calls retain their prior paths;
this trace does not infer
contracts from names or casts. See the
[identity-provenance audit](audits.md#round-137-explicit-runtime-identity-provenance-for-array-writes).
The [wrapper-alias audit](audits.md#round-139-stable-runtime-wrapper-alias-provenance)
records the selected extension and its remaining boundaries.
The [asserted-wrapper audit](audits.md#round-141-root-assertions-preserve-wrapper-array-provenance)
records the root-assertion extension and exact declaration controls.

A bare class-owned `T[]` field can also require non-null elements when its
receiver comes from a constructor with an explicitly written non-null type
argument, such as `Probe<String>(...)`. Stable inferred local aliases retain
that promise; each alias/assertion must still have the same closed non-null
receiver argument. A raw intermediate cannot lend its erased argument to a
later typed view. Nullable T uses and nullable constructor type arguments remain
nullable. Factories, typed locals, reassigned or conditional receivers,
subclasses, diamond/open arguments and type witnesses keep their prior paths.
See the [constructor-bound store audit](audits.md#round-134-constructor-bound-bare-t-array-stores)
for the intentionally narrow authority boundary and remaining limitations.

Binary array fields also retain explicit `@Nullable` qualifiers along array
levels and at the element root. This negative evidence follows ordinary generic
conversions and inferred aliases; asserting the array root with `!!` does not
assert its elements. Recovery adds no non-null permissions and stops before a
leaf's generic or callback arguments. Bare element types, child assertions and
other nested-metadata limitations keep their existing behavior. The
[array-field verification](audits.md#round-131-nullable-array-field-children)
records the selected corrected cases and remaining limits.

The [field audit](audits.md#round-130-reproducible-field-contract-audit) compares
source and actual-JAR declarations in both modes, executes safe controls and
requires nullable child/result negatives to reject. It permits a future safe
improvement to the conservative cases without treating a runtime NPE as a pass.

## JDK methods that may return null

These methods are nullable in both null modes, so their results need `?.`, `?:`, a null check or `!!`. A top-level
`val` inferred from one of them is nullable.

Methods that return null when there is no value:

- `Map.get`, and `put`, `remove`, `putIfAbsent` and `replace` of a `Map` (the previous value) and its
  `computeIfPresent` (for a missing key);
- `poll` and `peek` of a `Queue`, `pollFirst`, `peekFirst` and the like of a `Deque`;
- the navigation methods of `NavigableMap` and `NavigableSet` (`ceiling`, `firstEntry`, ...);
- `AtomicReference.get`, `getAndSet`, `getAndUpdate`, `getAcquire`, `getPlain`, `compareAndExchange` and the like;
- `ThreadLocal.get`;
- `ReferenceQueue.poll` and `CompletionService.poll`.

`getFirst`, `element` and `pop`, which throw instead, are not nullable.

Methods documented to return null in normal use:

- settings: `System.getenv` and `getProperty`, `Integer.getInteger`, `Long.getLong`, `Properties.getProperty`,
  `System.console`;
- input that ends: `BufferedReader.readLine` and `Console.readLine` (at the end of the input), `Console.readPassword`,
  `Scanner.findInLine`, `ZipInputStream.getNextEntry`;
- resources and reflection: `getResource` and `getResourceAsStream` of `Class` and `ClassLoader`, `getAnnotation`,
  `getSuperclass`, `getComponentType`, `getEnumConstants`, `getRecordComponents`, `getDeclaringClass`,
  `getEnclosingClass`, `Package.getImplementationVersion`;
- files and paths: `File.list`, `listFiles`, `getParent` and `getParentFile`, `Path.getFileName`, `getParent` and
  `getRoot`, `Files.probeContentType`, `ZipFile.getEntry`, `JarFile.getManifest`, `Attributes.getValue`;
- URLs: the parts of `URI` and `URL`, `URLConnection.getHeaderField`, `Headers.getFirst`;
- currencies, including `Currency.getInstance(locale)` for a country without a currency and `getCurrency()` on
  `DecimalFormatSymbols`, `NumberFormat` and `DecimalFormat` for an unknown currency code.
  `Currency.getInstance("EUR")` looks up a code directly and throws for an invalid code;
- dates and times, including `TemporalQuery.queryFrom` when the requested part is missing,
  `DateTimeFormatter.parseUnresolved` when parsing fails, `DateTimeFormatter.getChronology` without an override,
  `ZoneOffsetTransitionRule.getDayOfWeek` for a fixed date, and `Chronology.resolveDate` and `TemporalField.resolve`
  when the fields do not determine a result;
- SQL NULL: `ResultSet.getString` and the other object getters of `ResultSet` (`getObject`, `getBigDecimal`,
  `getDate`, `getTime`, `getTimestamp`, `getBytes`);
- exceptions made without a message or cause: `Throwable.getMessage`, `getLocalizedMessage` and `getCause`
  (`e.getMessage() ?: e.toString()`).

`Matcher.group(n)` is not in the list when strict null mode is off: it is null only for an optional group, which the program's
own pattern decides. Neither is `Class.getClassLoader`, which is null only for bootstrap classes.

## JDK methods that throw on null

These methods do not take a value that may be null, although their types do not say so:

- the `String` methods that take a string, such as `"abc".contains(x)`, `concat`, `startsWith` and `compareTo`;
- `String.format(x)` (but not its locale);
- the `StringBuilder` and `StringBuffer` constructors, `StringBuilder(x)`, and their `indexOf` and `lastIndexOf`;
- `compareTo` of strings and boxed numbers;
- `TreeSet`, `ArrayDeque`, `PriorityQueue` (`PriorityQueue.add(x)`), the concurrent queues and deques,
  `ConcurrentHashMap`, `ConcurrentSkipListMap` and `ConcurrentSkipListSet`, `Hashtable` and `Properties`
  (`Hashtable.put(k, x)`), and the keys of `TreeMap` (`TreeMap.get(x)`);
- `Pattern.compile(x)`, `Path.of(x)` and `Paths.get`;
- `Optional.of(x)`, `List.of`, `Set.of`, `Map.of` and `Map.entry`;
- `contains`, `indexOf` and `get` of `List.of` and the like when called on the factory directly,
  `List.of("a").contains(x)`, or on a `val` that holds such a collection.

Method references to these methods are checked the same way, and `collect(Collectors.toCollection(TreeSet::new))`
does not take nullable elements for a collection whose `add` is in the list. A collection whose static type is an
interface is not checked, since `contains(null)` throws only for some implementations.

For example, a missing key in a preferences map gives `null`. Passing that
value through a stream to `Optional::of` would throw. Use
`Optional::ofNullable` to keep an empty slot, or `Stream.ofNullable(value)`
to omit it. A reference to `List::copyOf`, `Set::copyOf` or `Map::copyOf`
also rejects a possibly null collection or map. This check on a reference
does not inspect the elements inside the collection.
The rule belongs to the JDK declarations. A subtype of `List` may
declare its own static `of` that accepts null elements.

## What strict mode trusts

[Strict null mode](language.md#java-code-without-nullness-annotations), the default, treats a value from Java code without nullness
annotations as `T?`, except what it trusts:

- static final fields of the JDK such as `System.out`, constants, and the Axolotl runtime;
- code in a `@NullMarked` scope, where the innermost `@NullMarked` or `@NullUnmarked` of the method, its classes and
  its package decides (Spring 7, Spring Boot 4, Spring Data 4, Micrometer and JUnit 6 mark all their packages), and
  members annotated `@NonNull`, `@NotNull` or `@Nonnull`;
- the build's own Java: sources compiled together with the `.axl` files (generated ones too, such as an ANTLR parser)
  and classes in a directory on the classpath, where Gradle puts the main classes for the tests and the classes of the
  build's other projects. The team owns this code, and NullAway can check it in the same compile; strict mode is about
  libraries. A port that keeps Java files without nullness annotations should mark them `@NullMarked` with `@Nullable`
  where they return null, or turn on `checkJava` (see [Gradle](gradle.md)), since an unannotated method that returns
  null is taken as never null there. In a `@NullMarked` scope its `@Nullable` counts as a library's. Libraries come in jars: Maven hands a
  reactor module over as `target/classes` before `package` and as a jar after it, so mark such a module `@NullMarked`
  or name it in `trustedPackages`;
- the methods of a package annotated with Spring's `@NonNullApi` and the fields of one with `@NonNullFields` (Spring 6
  annotates its own packages so), except where `@Nullable` says otherwise;
- fluent methods: instance methods that return their own class or their builder's self type, such as the steps of
  `JsonMapper.builder()` or an AssertJ chain, but not getters (`get*`), finders (`find*`) or `@Nullable` methods; also
  a step declared in a generic base whose self type is bounded by a class the builder extends, such as grpc's
  `ForwardingChannelBuilder2<T extends ManagedChannelBuilder<T>>`, and the first step after a factory that gives
  `ManagedChannelBuilder<?>`;
- a class literal such as `Status.class`;
- grpc-java: `Status` and its constants, `fromThrowable`, `fromCode`, `withDescription`, `withCause`,
  `augmentDescription`, `asRuntimeException` and `asException`, `StatusRuntimeException.getStatus`, `Context.current`,
  `key`, `keyWithDefault`, `withValue`, `withCancellation`, `withDeadline`, `Contexts.interceptCall`, `Metadata.Key.of`,
  `Channel.newCall`, `ServerInterceptors` and `ClientInterceptors.intercept`, `MetadataUtils`' interceptors,
  `Grpc.newChannelBuilder`, and the channel and server builders (in-process, Netty, OkHttp); `Context.getDeadline`,
  `cancellationCause`, `Contexts.statusFromCancelled` and `Context.Key.get` stay untrusted; protobuf-java-util's
  `Timestamps`, `Durations` and `JsonFormat`'s printer and parser. Code generated by protoc is the build's own;
- JAXP's `javax.xml.parsers` and the `org.w3c.dom` getters that never return null (`getElementsByTagName`,
  `getAttribute`, which gives `""`, `getTagName`); `NodeList.item`, `getTextContent`, `getNodeValue`, the parent,
  child and sibling getters, `getDocumentElement` and the other getters that give null for some nodes or indexes stay
  untrusted; `Thread.Builder`'s `start`, `unstarted` and `factory`; `getInstance` of the JCA classes (`MessageDigest`,
  `Cipher`, `Mac`, `Signature`, `KeyFactory`, `KeyPairGenerator`, `KeyGenerator`, `SecretKeyFactory`, `KeyAgreement`,
  `KeyStore`, `SecureRandom`, `CertificateFactory`, `AlgorithmParameters`);
- SLF4J's `LoggerFactory`, AssertJ's assertions (not `catch*` or `actual()`), Mockito's and BDDMockito's mocks, stubs
  and verifications, its argument matchers (`any()`, `eq(x)`, `anyString()`, which return null by design but only
  register a matcher for the call the mock records), and JUnit's `assertThrows`, `assertThrowsExactly` and
  `assertInstanceOf`; JUnit 4's `Assert.assertThrows` and `ExpectedException.none()` and Mockito's `ArgumentCaptor.forClass`, whose `capture()` counts as a matcher (`getValue()` stays untrusted); Hamcrest's and JUnit 4's `assertThat(actual, matcher)` take a nullable actual value;
- Jackson 3 (`tools.jackson`) and 2 (`com.fasterxml.jackson`): `JsonNode.path`, `at`, `findPath`, `required`,
  `asString()` and `asText()`, `values`, `properties`, `deepCopy` and the other views and copies of a node,
  `ObjectMapper.getTypeFactory`, `constructType`, `createObjectNode`, `valueToTree`, `writeValueAsString`, `reader`
  and `writer`, `JsonMapper.builder().build()` and the `construct` methods of `TypeFactory`; `JsonNode.get`,
  `findValue`, `stringValue`, `readValue` and `convertValue` (null for the JSON `null`) and `readTree` (null for empty
  input) stay untrusted;
- the Servlet API (`jakarta.servlet`): `getRequestURI`, `getRequestURL`, `getMethod`, `getContextPath`,
  `getServletPath`, `getSession()`, `getParameterMap`, `getParameterNames`, `getInputStream`, `getReader` and
  `getLocale` of a request, `getWriter`, `getOutputStream` and `getCharacterEncoding` of a response, `getId` of a
  session; `getHeader`, `getParameter`, `getQueryString`, `getPathInfo`, `getCookies`, `getAttribute` and
  `getSession(false)` stay untrusted;
- a method declared to return `Optional`, `OptionalInt`, `OptionalLong` or `OptionalDouble`, unless it is `@Nullable`;
- the two-argument `System.getProperty`, `Properties.getProperty`, `Integer.getInteger`, `Long.getLong`,
  `Objects.toString` and `Charset.forName`, Javalin's `Validator.getOrDefault`, protoc's `get<Map>OrDefault(key,
  default)`, and Jackson's `JsonNode.asText(default)`
  and `asString(default)`, when the default is not null;
- the JDK's HTTP server: `HttpServer.create` and `createContext`, `HttpExchange.getRequestHeaders`,
  `getResponseHeaders`, `getRequestURI`, `getRequestMethod`, `getHttpContext`, `getRequestBody`, `getResponseBody`,
  `getRemoteAddress`, `getLocalAddress` and `getProtocol`, and `HttpContext.getPath`, `getServer`, `getAttributes` and
  `getFilters`; `Headers.getFirst`, `getAttribute`, `getPrincipal`, `getExecutor`, `getHandler` and
  `HttpServer.getAddress` (null before the server is bound) stay untrusted;
- picocli's `CommandLine.getOut`, `getErr` and `getColorScheme` (not `CommandSpec.commandLine()`, which is null for a
  spec that no `CommandLine` wraps, or the option getters);
- Jackson's `ObjectReader.readValues`, `MappingIterator.readAll`, `CsvMapper.builder` and `schemaFor` (the elements
  they give stay as nullable as their type says);
- Micronaut's `HttpResponse.ok`, `created`, `status` and the other factories, `HttpClient.toBlocking`,
  `BlockingHttpClient.exchange`, `HttpClientResponseException.getResponse`, `MethodReference.getMethodName` and
  `BeanIntrospection.getIntrospection`; `retrieve` stays untrusted;
- Spring Boot's `TestRestTemplate.getForEntity`, `postForEntity` and `exchange`;
- Javalin's `Javalin.create` and what it passes to its configuration, `sse`, `ws` and `events`,
  `Context.bodyAsClass`, `Validator.check` and `BodyValidator.check`, and javalin-testtools' `JavalinTest.test`;
  Kotlin's `@NotNull` covers the rest of Javalin;
- JDBI's `Jdbi.create`, `onDemand`, `withHandle`, `useHandle`, `inTransaction` and `withExtension` (their result is
  what the callback returns), the statements of a `Handle`, `map`, `executeAndReturnGeneratedKeys` and
  `ResultIterable.list`, `set` and `stream`; `one()` and `mapTo` stay untrusted, since a SQL NULL gives a null row;
- ANTLR's `ParserRuleContext.start` and `getStart`, `TerminalNode.getSymbol`, `RuleContext.getText`, and the
  accessors without parameters that a generated context class gives for a rule or token that may occur more than
  once; `stop` and the single-child accessors stay untrusted;
- Panache's `find`, `findAll`, `list`, `listAll`, `stream` and `streamAll` of entities and repositories,
  `getEntityManager` and `getSession`, the steps of a query that give the query again (`page(index, size)`, `nextPage`,
  `range`, `withLock`, `filter`, `project`) and its `list` and `stream`, and `Sort`, `Page` and `Parameters`;
  `findById`, `firstResult`, `singleResult`, `page()`, `findByIds` (whose list holds null for a missing id) and
  `PanacheEntity.id` stay untrusted;
- JAX-RS's `Response.status`, `ok` and the other factories, `ResponseBuilder`, `UriBuilder`, and the getters of
  `UriInfo` that always have a value (`getPath`, `getPathSegments`, `getRequestUri`, `getAbsolutePath`, `getBaseUri`
  and their builders, `getPathParameters`, `getQueryParameters`, `getMatchedURIs`, `getMatchedResources`, `resolve`,
  `relativize`); Quarkus REST's `RestResponse` factories and builder; JBoss Logging's `Logger.getLogger`;
- RestAssured's `given()`, `when()` and the other statics, the request specification, the request methods, `then()` and
  the steps after it, and Hamcrest's `Matchers` and `CoreMatchers`; `extract().path(...)` stays untrusted;
- what the build trusts with `--trust` or `trustedPackages`: a package and its subpackages, a class and its nested
  classes, or `Class.member`; `@Nullable` still wins;
- the stream operations that pipes expand to, and what a JDK class gives out of a type argument written in Axolotl
  without `?`, such as `get` on an `ArrayList<String>`, also for a top-level `val` inferred from it, such as
  `Map.entry("k", 1).getKey()`;
- and the JDK methods whose specification never returns null although nothing in the code says so:
    - `ProcessBuilder.start()` returns a new process or throws; `ProcessBuilder.directory()` can still be null;
    - JDBC's `DriverManager.getConnection(url)`, `Connection.createStatement()`,
      `Connection.prepareStatement(sql)` and `PreparedStatement.executeQuery()` return an object or throw.
      These exact argument counts are trusted; `ResultSet.getString` and other nullable column getters,
      `Statement.getResultSet()` and `Connection.getWarnings()` still need null handling;
    - `toString()`, and the methods of `String`, `StringBuilder` (with `substring` and `subSequence`, which it
      inherits), `CharSequence`, `Math`, `Object`
      (`getClass`), `Enum` (`name`, `getDeclaringClass`) and the `valueOf` and `values` of every enum, `Record`, `Runtime`, `Thread.currentThread`,
      `Throwable.getStackTrace` and the number classes (except `Integer.getInteger` and `Long.getLong`,
      which read system properties);
    - the collection factories `List.of`, `Set.of`, `Map.of`, `Map.copyOf`, `Map.entry`, the views and
      copies `entrySet`, `keySet`, `values`, `subList`, `iterator`, `toArray`, `headMap`, `descendingSet`
      and the like, `Arrays`, `Collections`, `Optional`, `Objects.requireNonNull`, the combinators of
      `Comparator`, `Map.Entry` and `java.util.function`, and the results of `Collectors`;
    - `UUID`, `Locale`, `Random`, `Scanner`, `StringJoiner`, `Base64`, `Executors`, `CompletableFuture`,
      `Pattern` and `Matcher` (except `group(n)` and `group(name)`, which are null for a group that did not match;
      `group()` is trusted), `Logger.getLogger`, `ThreadLocalRandom.current`, `Annotation.annotationType`, the `EnumSet` factories, `Properties.propertyNames` and
      `stringPropertyNames` (and their elements) (and their elements), `CharsetEncoder.encode`, `CharsetDecoder.decode` and `ResultSet.getMetaData`, except
      the members that document null, such as `InputStreamReader.getEncoding`, `Scanner.ioException`,
      `Locale.getExtension` and `StackTraceElement.getFileName`;
    - the `wrap` and `allocate` factories of the `java.nio` buffers and their `array()`, `Date.toInstant`,
      `Signature.sign`, `Mac.doFinal`, `KeyPairGenerator.generateKeyPair`, `KeyFactory.generatePublic` and
      `generatePrivate` and `ECKey.getParams` (`Cipher.update`, `Key.getEncoded` and `KeyPair.getPublic` stay untrusted);
    - `Files` (except `probeContentType` and `getAttribute`), `Path` (except `getFileName`, `getParent`
      and `getRoot`), `File` (except `getParent`, `getParentFile`, `list` and `listFiles`), `Paths`,
      `Charset`, `StandardCharsets`, the readers, writers and streams of `java.io` (except
      `BufferedReader.readLine`), `java.net.http`, the factories of `URI` and `URL`, `URI.toURL` and `URL.openStream`;
    - most of `java.time`, including `DateTimeFormatter.parse(text)` and `parse(text, position)` with a
      `java.text.ParsePosition`. The [methods that may return null](#jdk-methods-that-may-return-null), optional
      settings such as `getZone()` and missing zone transitions need null handling. So do `TemporalAccessor.query`,
      `DateTimeFormatter.parse(text, query)` and `parseBest` in strict mode. On JDK 21 a query that finds no zone
      can return null even from `parseBest`, which tries the next query only if the first one throws.
      For example, `fmt.parse(text, TemporalQueries.zoneId())?.getId() ?: "UTC"` supplies a default;
    - `java.text` (except a `parse` at a `ParsePosition`, `getCurrency()` and `AttributedCharacterIterator.getAttribute`)
      and `java.math`;
    - the getters of `Class` and `java.lang.reflect` that always have a value, such as `getName`,
      `getSimpleName`, `getTypeName`, `getMethods` and `getDeclaredConstructors`; `getRecordComponents`,
      `getAnnotation`, `getSuperclass` and `getEnumConstants` are null for a class without them and
      stay untrusted.

The lambdas given to `forEach`, `removeIf`, `replaceAll`, `sort`, `computeIfAbsent`, `computeIfPresent` and `merge` of a JDK
collection or map get the receiver's type arguments as their parameter types, and the functions given to `Optional`'s
`ifPresent`, `ifPresentOrElse`, `map`, `flatMap`, `filter` and `or` get its value, which is never null.

When the function passed to `Optional.map` returns null, Java gives an
empty optional. So `names.map({ nickname(it) }).orElse("anonymous")` gives
a non-null string even when `nickname` returns `String?`. A fallback such as
`orElse(null)` can still be null. If the function returns `List<String?>?`,
an optional that contains a list can still contain nulls in that list.

`Optional.ofNullable(x)` and `Stream.ofNullable(x)` both give an empty
result for a null argument. A user-defined factory called `ofNullable`
can keep that argument. Its name gives no guarantee about the stored value.

The value of `attempt` is checked as `X` itself: `attempt mapper.readValue(json, Post.class) else e -> throw ...` may be
null, and in the `Result` form `!!` turns a null into an `Err`. When values of one untrusted package give three or more
errors in the build, the first of them says how to trust the package, once per package.

Everything else from Java code without annotations may be null in strict mode, in particular the methods that give
null for a missing value: `Map.get`, `Map.put`, `Queue.poll` and `peek`, `System.getProperty` and `getenv`,
`Class.getAnnotation`, `BufferedReader.readLine`, `Matcher.group(1)`, `Path.getParent`, Panache's `findById` and
`firstResult`. A type argument written as a bare `?` in Java code without nullness annotations, as in `Matcher<?>`,
takes any value. Jackson is trusted only for
the members above, and picocli only for its writers and color scheme, since unset option getters return null. Name a package with
`trustedPackages` to trust all of it (see [Frameworks](frameworks.md#strict-null-mode-and-libraries)).

The parameters of lambdas and method references are not null when the functional interface's method annotates them
so (`handle(@NotNull Context ctx)` of Javalin's `Handler`) or is in a `@NullMarked` scope. Otherwise they follow the type arguments when the method that receives the
function is trusted: a `@NullMarked` signature such as Spring's `headers(Consumer<HttpHeaders>)`, which gives an
`HttpHeaders` (a `Consumer<@Nullable X>` gives an `X?`), `trustedPackages`, or the JDK methods above
(`CompletableFuture.thenApply` on a `CompletableFuture<String>` gives a `String`, `Comparator.comparing`), or the functional interface is one
of JDBI's mappers and callbacks (`RowMapper`, `ColumnMapper`, `RowViewMapper`, `HandleCallback`, `HandleConsumer`,
`ExtensionCallback`, `ExtensionConsumer`) or the JDK HTTP server's `HttpHandler`, which their libraries call only with
values. `CompletableFuture`'s `handle` and
`whenComplete`, which give null for the result or the exception, and `Map.compute`, which gives null for a missing
value, keep nullable parameters. A type written in Axolotl states its nullness: a lambda or method reference whose
type is a `val`, `var` or property type, a function's result type, or a parameter of an Axolotl function or
constructor gets that type's arguments, as does one kept in a value of an interface of a trusted package. Only one
stored into a field of a Java class may be called with null by any Java code. A parameter written with a type without
`?`, `{ s: String -> ... }`, is not null: the lambda checks it when Java calls it. A method reference passed to untrusted
code must accept null: `Main::print` with a parameter without `?`, `String::length` or `ys::add` on an
`ArrayList<String>` are errors there.

In both modes, JSpecify's `@NonNull` on the use of a type variable takes null out of it: `@NonNull T single()` of
Spring's `MappedQuerySpec<@Nullable T>` gives a value that is not null, as does `Optional<@NonNull T> optional()`,
while `list()` gives elements that may be null.
