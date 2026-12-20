# Upgrading to 0.4

This page is for a project that builds with 0.3.0. It lists what you have to do, not everything that is new (that is in
the [changelog](https://github.com/succubus-uwu/axolotl/blob/main/CHANGELOG.md)). Most projects need three steps and
about five minutes of reading:

1. Set the version of the Gradle or Maven plugin (and of `axl`, the IntelliJ plugin and the VS Code extension) to 0.4.0.
2. Run [`axl fix`](fix.md) on the sources. It makes the mechanical changes of the first table.
3. Build, and fix what is left with the tables below. Most of it is [strict null mode](#null-safety), the new default.

## What `axl fix` does

    axl fix src/main/axl src/test/axl -cp "$(cat classpath.txt)"

| Before | After | Needed? |
|---|---|---|
| `this == other` in `fn equals` | `this === other` | yes, `==` there is an error now |
| `a.equals(b)`, `!a.equals(b)`, `Objects.equals(a, b)` | `a == b`, `a != b` | no, both still compile |
| `p.x()` for a data class field, an interface `val` or a Java record component | `p.x` | no, both still compile |
| `Box<>(x)`, `ArrayList<>()` | `Box(x)`, `ArrayList()` | no, a warning until 0.5 |
| `for (i in a downTo b step s)` | [count up and compute the original value](fix.md) | no, a warning until it is removed |

Everything below is by hand.

## Language

### Null safety

Strict null mode is the default. A value from Java code without nullness annotations is `T?` until it is checked,
except for what strict mode trusts: the build's own Java, `@NullMarked` code, Spring's `@NonNullApi` packages and the
JDK and libraries listed in the [null-safety reference](null-safety.md). Expect errors (AXL102, AXL104) where such a
value is used without a check.

A nullable stream element passed to [a JDK factory](null-safety.md#jdk-methods-that-throw-on-null)
such as `Optional::of` or `List::of` can now give AXL102 in either mode.
Use `Optional::ofNullable` to represent a missing value, or filter out
nulls before making an immutable collection.

For a custom factory such as `Box.ofNullable(x)`, the compiler now
keeps the nullability of the argument when the box stores it. Check
the value returned by `get()` before using it, for example with
`box.get()?.length() ?: 0`.

An older compiler could infer a nullable `Key` in `<Id, Key : Id>` even
though code in the function could call `key.hashCode()`. Such calls can
now give AXL102. Check the key first, or write `Key : Id?` and handle
null in the function. Java callers get the same entry checks in either
declaration order. The generated Java now has `Key extends @NonNull Id`
with the JSpecify annotation. Rebuild the library before its callers so
that their compiler sees this bound. Existing binaries still link.

| You see | What to do |
|---|---|
| A value from unannotated Java is dereferenced, unboxed, passed, returned or stored where the type has no `?` | `?.`, `?:`, a null check or `!!` where Java may return null; for a library that documents its values as non-null, `--trust <package>` or `trustedPackages` |
| A top-level `val` or a class property without a written type, whose value comes from such a call | write the type: `val log: Logger = Legacy.logger()!!` or `Logger?` |
| `System.getenv`, `Throwable.getMessage`, `BufferedReader.readLine` and the other JDK methods documented to return null are nullable in both modes now | `?:` or a null check, below |
| A missing time component, for example `TemporalQueries.zoneId().queryFrom(start)`, or a [date query](null-safety.md#what-strict-mode-trusts) in strict mode | Keep the result as `ZoneId?` or supply a default such as `fmt.parse(text, TemporalQueries.zoneId())?.getId() ?: "UTC"` if that is how your application handles local times |
| `Currency.getInstance(locale)` or `getCurrency()` on a number format or its symbols | Keep the result as `Currency?` or handle the missing code, for example `format.getCurrency()?.getCurrencyCode() ?: "unknown"`. Looking up a string code such as `Currency.getInstance("EUR")` needs no change. |
| A lambda passed to untrusted Java gets parameters that may be null; a method reference passed there must accept null | write the parameter type, `{ s: String -> ... }`, which checks it on entry, or use `?.` and `?:` |
| A nullable value in a string `+` | parentheses, below |
| A value read through `*`, such as an element of `List<*>`, is now `Object?` | Check for null before using it, or keep `?` when copying the collection: `List<Object?>` |

<!-- axl: error AXL102 -->
```axl
fn home() -> String = System.getenv("HOME")      // may be null
```

```axl
fn homeOrRoot() -> String = System.getenv("HOME") ?: "/"
fn message(e: Exception) -> String = e.getMessage() ?: e.toString()
```

`?:` binds looser than `+`, so `"Hello, " + name ?: "stranger"` printed `Hello, null`. It is an error now, and so is `+=`
with a value that may be null. Put the `?:` in parentheses:

```axl
fn greet(name: String?) -> String = "Hello, " + (name ?: "stranger")
```

To keep the old behavior for a project that moves over in steps, turn strict mode off: `axl build --no-strict-null`,
`axl { strictNull = false }` in Gradle, `-Daxl.strictNull=false` in Maven or `"strictNull": false` in `axl.json`. Generated
Java does not change either way.

### Constructor arguments

If overloads use different names for the same argument position, the
compiler now checks the labels against the overload selected by Java.
For example, if the string overload takes `tax` before `net`, change
`Charge(net = amount, tax = vat, currency = "EUR")` to
`Charge(tax = vat, net = amount, currency = "EUR")`. Check the values
before changing their labels. The old call stored the amount as the tax.

When a constructor takes a parameter of type `T`, a call such as `Box<Object>(text)`
requires a non-null value. This check also runs without NullAway. If `text` may
be null, use `Box<Object?>` or supply a fallback. A constructor that declares
the parameter as `T?` still accepts null.

A constructor can keep a reference to a mutable list. For example, given
`data class Bag<T>(val items: List<T>)`, pass a `List<Object?>` to
`Bag<Object?>` and a `List<Object>` to `Bag<Object>`. Otherwise a caller could
read a null through a non-null type or write null into a list that promises
non-null elements.

### Wildcard element types

`*` includes nullable type arguments, even when it is written in Axolotl. A `List<*>` can hold a `List<String?>`,
so copying it into `List<Object>` would promise too much. Keep the nullable element type:

```axl
fn copyUnknown(values: List<*>) -> List<Object?> = ArrayList(values)
```

The same rule applies to Java `List<?>` and `List<? super String>`. If the
input is `List<T>`, use `T : Object` when you need to rule null out.
Check or replace null before using an element where a non-null value is needed. For a generic type with a
non-null bound, such as `class Box<T : Object>`, `Box<*>` keeps the non-null bound. This wildcard rule also
applies with strict null mode disabled.

### Equality

`==` and `!=` compare values, as in Kotlin: strings, data classes, lists and `Int?` work, and `a.equals(b)` is not needed.
Comparisons that can never be true are errors (a `String` with an `Int`, two different data classes, arrays: use
`java.util.Arrays.equals`). To test for the same object, use `===` and `!==`.

```axl
class Money(val cents: Long) {
    fn equals(other: Object?) -> Boolean {
        if (this === other) {
            return true
        }
        return other is Money && other.cents == cents
    }

    fn hashCode() -> Int = Long.hashCode(cents)
}
```

### Pipes with `mapResult`

If `keys |> mapResult { Lookup.name(it)!! }` now reports AXL104, the Java library can still return
`Ok(null)`. The assertion checks only the `Result` object. Check the successful value before
putting it in the list, or supply an accurate JSpecify contract in the library or a Java adapter.
For a nullable name, a `@NullMarked` method returning `Result<@Nullable String, String>` matches
`List<String?>`. Keep the same nullability on nested type arguments, including when you build
with NullAway disabled.

A pipe ending in `mapResult` now gives an unmodifiable list, like one ending in `map`. If you append
or replace items, make a copy with `ArrayList(ids)`.

When a mapper returns an `Err`, `mapResult` stops asking the input stream for elements. For example,
`rows |> map { clean(it) } |> mapResult { parse(it) }` can return an error before `clean` runs on
the remaining rows. If every row must be cleaned first, split the pipe at that point. Store
`val cleaned = rows |> map { clean(it) }`, then apply `mapResult` to `cleaned`.

Generated Java uses `Attempts.mappedValue` to read a successful value as the list's element type
and `Nulls.once` to read a stream. If you manage the runtime separately, update `axl-runtime`
together with the compiler.

When a Java inner class uses a type parameter of its enclosing class in a supertype,
the null checker now follows that parameter. For example, if `Outer<T>.Names` extends
`ArrayList<T>` and a library uses `Outer<@Nullable String>`, read those names as
`List<String?>`. To get a `List<String>`, check the entries and copy them first.

### Other errors and renames

| You see | What to do |
|---|---|
| AXL100 on the read or write of a property of a class a framework proxies, from outside the class or on another object of the class (`other.balance` in `equals`): classes with `@Component` and its kin, `@Transactional`, `@Async`, `@Cacheable`, and beans with a CDI normal scope | read and set the state through methods |
| AXL010 on a data class method named like the wither of a field, such as `fn withRoom(room: String)` | rename it; every field has a generated `withX` now |
| `"${x}"` is an error; a list, set or map on the left of a `+` that joins text is an error | join with `"" + x`; write `xs.toString() + "b"` or start with the text |
| A warning on `downTo` and `step` | `axl fix`, or [migrate the loop by hand](fix.md) |
| A new warning (AXL001) on a public method that overrides nothing, though a Java supertype has a method of a close name | fix the name, or `@SuppressWarnings("AXL001")`; it matters in builds with `-Werror` |
| A type or value that two files of the package declare is ambiguous | import the one you mean |

A data class method is renamed like this:

```axl
data class Player(val room: String, val hp: Int) {
    fn moved(newRoom: String) -> Player = Player(newRoom, hp)      // was withRoom
}
```

The state of a proxied class is read through a method:

<!-- axl: skip (Spring is not on the test classpath) -->
```axl
@Service
class Visits {
    var count: Int = 0
    fn count() -> Int = count        // visits.count(), not visits.count
}
```

## Generated Java and runtime

Recompile modules that use `|> sum` to add doubles in encounter order on parallel
streams. Code that sums doubles or uses a boxed reduction needs the matching
`axl-runtime` for `Nulls.sum(DoubleStream)` and `Nulls.Ordered`. Existing binaries
still link with the new runtime and keep their original arithmetic.

| Change | What to do |
|---|---|
| The generated code calls `Attempts` (the helpers that were on `Result`), `Nulls.identical` and `Nulls.param`, which need the `axl-runtime` of the same version | Build every module with 0.4 and put `axl-runtime` 0.4.0 on the classpath. A library built with 0.3.0 still links with the new runtime; its old `Result` helpers are deprecated and may go in 0.5.0 |
| A class that Spring or Micronaut subclasses is `class`, not `final class` | Nothing. `proxyBeanMethods = false` and `allOpen` entries for these frameworks are no longer needed |
| A method that overrides a Java method has `@Override`; a method used only as a method reference where Java declares checked exceptions has a `throws` clause | Nothing, unless Java code or a `-Werror` build depends on it |
| A `vararg` parameter is `tasks` in Java, not `tasks$` | Change `@param tasks$` in its doc comment to `@param tasks` |
| A call with a spread list can select a more specific overload from another Axolotl file | Recompile callers and check calls such as `price(amount, *tags)`. When only one implementation should run, name its owner explicitly, for example `Exact.price(amount, *tags)`. The method declarations are unchanged. |
| A second [`if` expression](language.md#if-as-a-value-and-throw) with an empty collection can now infer `List<String>` where Java inferred `List<?>` | If a mutable local must later accept lists with different element types, write `var chosen: List<*>` explicitly. |
| A static import of a Java method can now select a more specific array for a spread list | Recheck calls such as `select(*words)` after recompilation. Qualify the method if you rely on a particular overload. A method taking `CharSequence...` still receives a writable `CharSequence[]` even for a list of strings. |
| Comparing floating-point numbers after a `map` can change results for `NaN` and signed zero | Recompile pipelines. A known pair of doubles or floats uses numeric equality even if the values can be null. To request object equality, use `java.util.Objects.equals(a, b)`. |
| A [method reference](language.md#checked-exceptions) passed to a statically imported Java method can change which checked exceptions its target declares | Recompile callers. If multiple owners could supply the method, qualify it as in `Rows.first(text, Main::letter)`. Handle a checked exception with `attempt` when the callback interface does not declare it. |
| A method reference can now infer exceptions even with an unrelated call of the same name and a different argument count | Recompile callers. Direct calls in a data class initializer count too. If a callback is also called directly, handle the exception in its body or declare it with `@Throws` and handle it at the call. For overloads of the same arity on the same type, use `@Throws` on the intended overload. |
| A safe call used as a statement inside `attempt` or a `use` handler can now report AXL100 for an unused result | Use the result or remove the call. For example, `s?.trim()` leaves the original string unchanged. |
| A [parameter check](language.md#java-code-calling-axolotl) can now reject a Java null before an imported validator runs, including in a constructor | If callers depend on the validator's exception or message, qualify the call, for example `java.util.Objects.requireNonNull(text, "missing text")`. This avoids conflicts with other imports and inherited methods. |
| The private types of an interface's file are in the package-private `File$Private`, not in the public `File.Private$` | Nothing, unless Java code named them |
| The constructor of a public data class checks non-null elements, keys and values, including those of [nested collections](language.md#java-code-calling-axolotl) | Use the matching runtime. Jackson now rejects `"rows": [["a", null]]` for a `List<List<String>>` while it builds the record. Write `List<List<String?>>` to allow null cells. Checks read nested collections during construction, which can trigger loading of lazy data |
| A class with parameters that carries `@Entity`, `@Embeddable` or `@MappedSuperclass` gets a protected constructor without parameters for JPA | Nothing |
| Classes built by an earlier version that use a data class with a nullable type argument, such as `data class Box(val items: List<String?>)`, can give a false AXL102 | Compile them again |

## Build and tools

| Change | What to do |
|---|---|
| Gradle and Maven compile with `-parameters`, so classes keep their parameter names and JUnit reports show `[1] s=1` | Nothing; set `maven.compiler.parameters` yourself to keep the old setting |
| An `axl.json` written by 0.3.0 says `"strictNull": false`, so the language server and IntelliJ stay lenient | Run `gradle axlLspConfig` or `mvn axl:lsp-config` again |
| `axl run` runs the program with the JDK, the Axolotl runtime and `-cp` only; the compiler's own Guava and protobuf no longer stand in | Put the libraries the program needs on `-cp` |
| javac's errors are no longer cut off at 100 | Nothing |

If you build with generated Java inside a source tree (for example,
`axl build . -d out`), the first build after upgrading can report AXL015
even if you have never edited the generated Java. Older `.axlmap` files
have no checksum to confirm that the Java is unchanged. Check the files
named in the errors for edits and move the old generated files out of the
source tree once. Keep handwritten Java in a source directory. For future
builds, use separate paths such as `axl build src -d out`.

The [stability page](stability.md) says what else may still change before 1.0.
