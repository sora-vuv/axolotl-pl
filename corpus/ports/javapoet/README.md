# JavaPoet, ported to Axolotl

A port of [JavaPoet](https://github.com/square/javapoet), the Java source generator, made from commit
`b9017a9503b76e11b4ad4c1a9f050e2d29112cb0` (master, 1.14.0-SNAPSHOT, 2024-10-10). Apache License 2.0: see
`LICENSE.txt`, copied from that commit (JavaPoet has no NOTICE file). Every file here is a modified version of the
upstream file of the same name or new, as listed below.

All 17 classes of `src/main/java` of upstream are ported, including what reads `javax.lang.model`
(`TypeName.get(TypeMirror)`, `ClassName.get(TypeElement)`, `MethodSpec.overriding`, `AnnotationSpec.get(AnnotationMirror)`,
`JavaFile.writeTo(Filer)`). Nothing is left out.

## Sources

- `src/main/axl` (18 files): `TypeName` and its subtypes `ClassName`, `ParameterizedTypeName`, `ArrayTypeName`,
  `WildcardTypeName`, `TypeVariableName` and the new `KeywordTypeName`; `CodeBlock`, `CodeWriter`, `LineWrapper`,
  `FieldSpec`, `ParameterSpec`, `MethodSpec`, `TypeSpec`, `AnnotationSpec`, `JavaFile`, `NameAllocator`, `Util`.

## How `TypeName` is modelled

`TypeName` is a `sealed interface` and each kind is a `class` (not a data class) in a file of its own, so the public
`val` fields of upstream (`rawType`, `typeArguments`, `componentType`, `upperBounds`, `bounds`, `name`) stay fields for
Java. What upstream keeps in the base class moved to default methods of the interface (`isAnnotated`, `isPrimitive`,
`isBoxedPrimitive`, `box`, `unbox`, `emitAnnotations`, `concatAnnotations`); `equals`, `hashCode` and `toString` (with
the cached string) are written in each of the six classes, since an interface cannot define them. Upstream's plain
`TypeName` instances (`int`, `void`, ...) are `KeywordTypeName`s. The constants and the `get` factories are the
static members of the file `TypeName.axl`. What Java callers see differently:

- `TypeName.annotations` is a method, `annotations()` (the subtypes keep the field as well).
- The static methods of an interface are not inherited: `TypeVariableName.get(Type)` and the like are repeated in the
  subtype files.
- `addSuperinterfaces(Iterable<? extends TypeName>)` and `withBounds(List<? extends TypeName>)` take
  `<T extends TypeName> ... (Iterable<T>)`: a parameter of a function of the port cannot have a wildcard.
- A `switch` over a `TypeName` with the six classes needs no `default`.

## Other differences in the API

- No package-private visibility: `CodeWriter`, `LineWrapper`, `Util` and the members that the classes of the package
  share (`emit`, `lookupName`, `formatParts`, `statementLine`, ...) are public. The constructors of the builders
  are public (a private one cannot be called from the type of the file), and `TypeSpec.Builder.addBlocks` exists for
  `toBuilder`. `ClassName` has no package-private fields, only the methods.
- `Character` is `java.lang.Character`: `LineWrapper.lastChar()` returns it and `Util.characterLiteralWithoutSingleQuotes`
  takes it.
- `JavaFile.writeTo`, `writeToPath` and `writeToFile` are `@Throws(IOException.class)`, as upstream declares them. The
  classes below them (`CodeWriter`, `LineWrapper`) cannot declare it for the many calls that reach the appendable, so
  `LineWrapper` throws an `UncheckedIOException` and `writeTo(Appendable)` unwraps it. If writing to a `Filer` fails
  with a `RuntimeException`, the half-written file is not deleted (upstream deletes it for any `Exception`).
- A null array that a Java caller passes to a `vararg` (`addModifiers((Modifier[]) null)`) is no values, where upstream
  throws a `NullPointerException`.
- A parameter that upstream accepts as null and checks itself (`addAnnotations(null)` throws
  `IllegalArgumentException("annotationSpecs == null")`) is declared `T?`; the others are checked by the compiler's
  generated code, which throws `NullPointerException("parameter x of ... must not be null")`.
- `AnnotationSpec.Builder.members`, `TypeSpec.Builder.annotations` ... are declared with the interface types
  (`Map`, `List`), as upstream, not the types of their values.
- The build trusts `javax.lang.model` (`trustedPackages`): its methods never return null, but for the few that
  may (`getEnclosingElement`), which the code reads with `!!`.

## Tests

`src/test/java` is the upstream test tree, all included except `CodeBlockTest` and `TypeNameTest`, which are ported to
`src/test/axl` (`assertThrows` replaces `try`/`fail`/`catch`; the reflection fixtures that Axolotl cannot write
(inner classes of generic classes, arrays of type variables) are in `TypeNameFixtures.java`). `ExampleTest` is new: the
examples of the README of JavaPoet, written in Axolotl. Two upstream files are adapted, `upstream-tests.diff`
shows how: `FileReadingTest` compiles with `-proc:none` (JDK 21 prints a note about annotation processors on the class
path) and `MethodSpecTest` reads `ClassName.packageName()` instead of the package-private field.

Excluded in `build.gradle.kts`, with the reason next to each:

- `ParameterSpecTest.parameterVariableElement` and `ClassNameTest.classNameFromTypeElementDoesntUseGetKind` fail the same
  way on JDK 21 with the unmodified upstream sources (javac 21 gives class-file parameters their names; Mockito 4.11
  cannot mock `ClassSymbol`).
- `AnnotationSpecTest.disallowsNullMemberName` and `TypeSpecTest.nullModifiersAddition`: they pass null for a parameter
  that upstream accepts and checks later; the compiler's check comes first with another message or exception.
- `MethodSpecTest.addModifiersVarargsShouldNotBeNull` and `AnnotatedTypeNameTest.nullAnnotationArray`: they pass a null
  array to a vararg and expect a `NullPointerException`; a null array from Java is no values.

The plugin passes `-parameters` to every compile task; `compileTestJava` removes it, because two upstream tests read the
parameter names of test classes through `javax.lang.model` and expect `arg0`.

Result: 388 tests, 387 pass, 1 skipped (`@Ignore` upstream).
