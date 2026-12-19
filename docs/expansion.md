# Expansion rules

How every construct is translated to Java. The generated code is deterministic: the same input
always gives byte-for-byte the same output.

| Axolotl | Java |
|---------|------|
| Any file | `package p;`, then `import axl.lang.*;` and `import org.jspecify.annotations.*;`, then the file's imports. |
| `Parse.axl` | `@NullMarked public final class Parse { private Parse() {} ... }` |
| `fn` / `val` at top level | `public static` (`private static` with `private`); `val limit: Int = 10` is `public static final int limit = 10;` |
| `val names = List.of("a")` at top level | the inferred type is written out: `public static final List<String> names = List.of("a");` |
| `import a.b.C` | `import a.b.C;` |
| `import fn a.B.f`, `import val a.B.v` | `import static a.B.f;`, `import static a.B.v;` |
| `fn main()` | `public static void main(String[] args)` |
| A `private` type of a class or record file | a `private` nested class |
| A `private` type of an interface file, and the private functions of that file | a package-private class `File$Private` beside the interface, since Java makes the members of an interface public |
| A type of `Shapes.axl` | nested in the class of the file: `Shapes.Circle`; a library of Axolotl files gives Java one class per file, so a Java consumer of `Rules.axl` sees `lib.Rules.Validator` |
| A type declared in a file of its own name, `data class InsertDelta(...) : Delta` in `InsertDelta.axl` | `app.InsertDelta`, not nested; the sealed interface names it with `permits` |
| A `data class` field of type `Int`, `Long`, `Boolean`, `Float` or `Double` that gives a method whose result is a type variable (`data class Entry(val key: Int) : Keyed<Int>` for `fn key() -> K`) | an `Integer` (`Long`, ...) component of the record, since Java cannot give the record a second `key()`; Axolotl code reads it as an `Int` |
| A private `val` parameter of a class that only the values of properties and the superclass's arguments read | a parameter of the constructor and not a field; a method, a lambda written in a property or another class reading it makes it a field |
| `vararg parts: String` | `String... parts`; for a type variable also `@SafeVarargs`, except in an interface, where Java does not allow it on methods a class can override |
| `Int`, `Long`, `Boolean`, `Float`, `Double` | `int`, `long`, `boolean`, `float`, `double`; `Integer`, ... inside generics |
| `Int?` | `@Nullable Integer` |
| `T?` | `@Nullable T` (for a qualified name: `java.util.@Nullable List`) |
| `val x = e` / `var x = e` | `final var x = e;` / `var x = e;` |
| `a == b` on numbers, booleans and characters that cannot be null, enum constants, `null` | `a == b` |
| `a == b` on other values, `a` not null | `a.equals(b)` |
| `a == b`, `a` an `Int?`, `Long?`, `Boolean?` or `Character?` and `b` of its type | `Nulls.equal(a, b)`, without boxing `b` |
| `a == b` on other values | `java.util.Objects.equals(a, b)`; `Nulls.same(a, b)` for floating point numbers that may be null |
| `xs \|> sum` over `Int`, `Long` or `Double` elements | `.mapToInt(Integer::intValue).sum()`, `.mapToLong(Long::longValue).sum()`, `Nulls.sum(stream.mapToDouble(Double::doubleValue))` (left to right). When only javac knows the element type, `Nulls.sum(new Nulls.Ordered<>(stream).reduce(Nulls::plus), 0)` |
| `xs \|> map { it * 2 } \|> sum`, when the lambda's expression has a known non-null `Int`, `Long` or `Double` type | `xs.stream().mapToInt(it -> it * 2).sum()` or its `mapToLong` equivalent. For doubles the mapper goes into `Nulls.sum(xs.stream().mapToDouble(it -> it * 2))`. No intermediate number is boxed |
| `a != b` | `!` before any of the above, or `a != b` where it is Java's |
| `val x: String? = null` | `final @Nullable String x = null;` |
| `a ?: b` | `Nulls.or(a, () -> b)` |
| `val xs: List<T> = maybeArrayList ?: List.of()` | `final List<T> xs = Nulls.<List<T>>or(maybeArrayList, () -> List.of());` (the written common type also applies to field initializers and returns) |
| `maybeArrayList ?: List.of()` without a written result type | `Nulls.<java.util.List<T>>or(maybeArrayList, () -> List.of())` when the factory's result is a known supertype; inherited type arguments, including nullable elements, are preserved. This also works in assignments and arguments. |
| `a ?: 0` (a number) | `Nulls.or(a, 0)`; after `?.`: `final var $t1 = Nulls.map(...); Nulls.or($t1, 0)` |
| `a!!` | `java.util.Objects.requireNonNull(a)` |
| `String.class`, `Int.class` | `String.class`, `Integer.class` |
| `@Test fn f()`, `@Marker(x = 1, tags = { "a" }) class C` | the same annotation before the Java declaration |
| `Class<*>` | `Class<? extends @Nullable Object>` (`Class<?>` where the type parameter has a non-null bound) |
| `a?.m(x)` | `Nulls.map(a, $n1 -> $n1.m(x))`; the lambda covers the rest of the chain |
| `f(a?.m())` | `final var $t1 = Nulls.map(a, $n1 -> $n1.m()); f($t1)`; where no statement can go, `f(Nulls.typed(Nulls.map(...)).value())` |
| `a?.m()` as a statement | `final var $n1 = a; if ($n1 != null) { $n1.m(); }` |
| `attempt X else e -> Y` | `Attempts.attempt(() -> X, e -> Y)`; without a name the parameter is `$ex1` |
| `attempt X else e -> throw Y` | `Attempts.orThrow(() -> X, e -> Y)`: the value of `X`, or `Y` thrown; in a `return`, `try { return X; } catch (java.lang.Exception e) { throw Y; }`, and for `val v`, `final T v; try { v = X; } catch ...` when the type of `X` is known |
| `val x = try r` | `final var $t1 = r; if ($t1.isErr()) return Attempts.propagate($t1); final var x = Attempts.unwrap($t1);` |
| `try r` as a statement | the same without the last declaration |
| `f(a(), try r, b())` | `final var $t1 = a(); final var $t2 = r; if ($t2.isErr()) return Attempts.propagate($t2); f($t1, Attempts.unwrap($t2), b())` |
| `c && try r` | `boolean $t1 = false; if (c) { ...; $t1 = Attempts.unwrap($t2); }` (`true` and `if (!(c))` for `\|\|`); `if (c && try r) { ... }` without `else` becomes `if (c) { ...; if (Attempts.unwrap($t2)) { ... } }` |
| `a.f += try r` | `final var $t1 = a.f; ...; a.f = $t1; a.f += Attempts.unwrap($t2);` |
| `val x: T = a ?: try r` | `@Nullable T $t1 = a; if (java.util.Objects.isNull($t1)) { ...; $t1 = Attempts.unwrap($t2); } final T x = $t1;` (`var $t1` without a written type) |
| `while (try r) { ... }` | `while (true) { ...; if (!(Attempts.unwrap($t1))) break; ... }` |
| `Ok(x)` / `Err(x)` | `new Ok<>(x)` / `new Err<>(x)` |
| `Factory.make<T>(x)`, `value?.convert<R>(x)` | `Factory.<T>make(x)`, `Nulls.map(value, $n1 -> $n1.<R>convert(x))`; explicit method arguments survive chain and `try` lowering. |
| `Foo(x)`, `Foo<T>(x)` | `new Foo(x)`, `new Foo<T>(x)` |
| `println(x)` | `System.out.println(x)` |
| A conditional callback argument of a confirmed local Axolotl callee whose formal SAM matches the written named branches (or one named branch and a lambda), without parent interfaces | `Nulls.<Function<@Nullable String, String>>box((flag ? callback : (x -> ...)))` for that known type; the identity preserves conditional targeting without an allocation. Unknown, inherited, wildcard and Axolotl source SAM targets retain the usual conditional. |
| `{ x -> e }`, `{ it > 0 }` | `x -> e`, `it -> it > 0` |
| `xs \|> filter { it > 0 } \|> map { it * 2 }` | `xs.stream().filter(it -> it > 0).map(Nulls.nonNull(it -> it * 2)).toList()`; `Nulls.nonNull` makes NullAway reject a `map` that may produce null |
| `xs \|> filter { it != null }` | `Nulls.nonNulls(xs.stream().filter(it -> it != null)).toList()`; `Nulls.nonNulls` tells NullAway that the elements are not null, so the result fits a `List<String>` |
| `xs \|> first` | `Nulls.first(xs.stream().iterator())`, which gives `null` for an empty pipe and for a null first element |
| `xs \|> mapResult { f(it) }` | `final java.util.List<T> $p1 = new java.util.ArrayList<>(); for (final var it : xs) { final var $t1 = f(it); if ($t1.isErr()) return Attempts.propagate($t1); $p1.add(Attempts.<T>mappedValue($t1)); }` |
| `stream \|> mapResult { f(it) }` | `for (final var it : Nulls.once(stream)) { ... }` with the same loop body. Stages before `mapResult` feed this loop through the same single-use `Iterable`. |
| The list returned by a final `mapResult` | `final java.util.List<T> $p2 = java.util.Collections.unmodifiableList($p1);` when the list is used as a value. Further stages read `$p1` directly. |
| `ByteArray(n)`, `CharArray(n)` | `new byte[n]`, `new char[n]` |
| A list passed to a Java array parameter | `xs.toArray(new T[0])` |
| A `Stream` as the source of `\|>` | the stream as it is, without `.stream()` |
| The `catch` of `attempt` and `use ... else` | checks the caught object with `instanceof java.lang.InterruptedException` and restores the thread's interrupt flag on a match. A typed catch widens `e` to `java.lang.Object` for this test. |
| `attempt X else e -> break` (also `continue`, `return`, `return v`) on a line of its own | `try { X; } catch (java.lang.Exception e) { break; }`; labeled with the loop name where a `when` or a split `if` needs it |
| A `var` captured by `?:`, `?.` or `attempt` | copied first: `final var $c1 = count;` |
| `when (x) { 3 -> { break } ... }` in a loop | `loop$1: for (...) { switch (...) { case 3 -> { break loop$1; } ... } }`; a loop that no `break` leaves from inside a `when` has no label |
| `2 -> continue`, `else -> n += x` in a `when` statement | `case 2 -> { continue; }`, `default -> { n += x; }` |

Generated names start with `$`, which Axolotl names cannot contain: `$t` for temporaries, `$n` for
`?.` parameters, `$ex` for `attempt` exceptions, `$c` for copies, `$p` for `mapResult` lists.
Counters restart in every function.
