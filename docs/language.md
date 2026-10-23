# The Axolotl language

Axolotl translates to readable Java 21. Every `.axl` file becomes one Java class; functions become
static methods. This page describes the language one construct at a time. Each chapter starts with the basics,
then the common errors, then the edge cases.

- New to Axolotl? Start with [the tour](tour.md), which shows each construct in one example.
- [The expansion table](expansion.md) lists the exact Java for each construct.
- [Frameworks](frameworks.md) covers Spring, Micronaut, JPA, Jackson, Bean Validation, picocli, Mockito and JUnit.
- [The null-safety reference](null-safety.md) lists the JDK and library methods that the null rules treat specially.

## Syntax at a glance

| Construct | Example |
|-----------|---------|
| Package and imports | `package app`, `import java.util.List`, `import fn text.Strings.shout`, `import val config.Config.limit` |
| Function | `fn twice(n: Int) -> Int = n * 2`, `fn log(text: String) { println(text) }` |
| Value and variable | `val x = 1`, `var n: Int = 0`, `val name: String? = null` |
| Data class (record) | `data class Point(val x: Int, val y: Int)` |
| Interface | `interface Greeter { fn greet(name: String) -> String }` |
| Sealed interface | `sealed interface Shape` |
| Class | `class Counter(var count: Int) { fn next() -> Int { count += 1; return count } }` |
| Enumeration | `enum Color { RED, GREEN, BLUE }` |
| Late property | `late var spec: CommandSpec` |
| Nullable type and null operators | `String?`, `a?.b()`, `a ?: b`, `a!!` |
| Type test | `x is Circle`, `x !is Circle` |
| `when` | `when (x) { is Circle -> ...; else -> ... }` |
| `if` value | `if (c) a else b` |
| Loops | `for (x in xs) { }`, `for (i in 0 until n) { }`, `while (c) { }`, `break`, `continue` |
| Errors as values | `Ok(v)`, `Err(e)`, `attempt X else e -> Y`, `try r` |
| Resource | `use (val r = open()) { ... } else e -> ...` |
| Lambda | `{ x -> x + 1 }`, `{ it > 0 }`, `{ -> run() }` |
| Method reference, class literal | `String::length`, `String.class` |
| Pipe | `xs \|> filter { it > 0 } \|> map { it * 2 }` |
| Varargs and spread | `fn join(vararg parts: String)`, `join(*list)` |
| Annotation, doc comment | `@Test`, `/** ... */` |
| Java name that is a keyword | ``Mockito.`when`(x)`` |

The reserved words are `package`, `import`, `fn`, `val`, `var`, `private`, `return`, `break`, `continue`, `if`,
`else`, `while`, `for`, `is`, `when`, `class`, `enum`, `interface`, `sealed`, `try`, `throw`, `attempt`, `true`,
`false` and `null`. `data`, `use`, `late`, `vararg`, `constructor`, `in`, `until`, `downTo` and `step` are words only
where the syntax above uses them, and names elsewhere.

## Reading and calling members

| What | How | Example |
|------|-----|---------|
| A field: a data class field, a class parameter or property, an interface `val`, an enum field | `p.name` | `circle.radius`, `counter.count`, `Planet.EARTH.mass` |
| A method of an Axolotl or Java type | `p.f(x)` | `counter.next()`, `name.trim()`, `list.get(0)` |
| A field or method of the same object, inside a class, interface or enum | `name`, `f(x)` (or `this.name`) | `count += step` |
| A function or value of a file | `f(x)` in its package, `Type.f(x)` from another, or `import fn` | `Parse.number("42")`, `Counter.start("c")` |
| An enum constant | `Enum.CONSTANT` | `Color.RED` |
| A Java static member | `Type.member` | `Integer.parseInt(s)`, `System.out` |
| A Java getter | as Java names it | `file.getName()` |

A data class field and an interface `val` are methods in Java (`circle.radius()`), which Axolotl code may call
too. `p.name` reads a data class field wherever the compiler knows the type of `p`, also when only Java tells it, as
for a lambda parameter of a Java method; a record of a library that the file does not import, read through such a
value, needs `p.name()` or an import of the record. A class property is a field and has no method. Two properties
are read through a method instead: the [late property](#late-properties) of another object outside its class, and the property of an object that a framework may proxy (see
[Frameworks](frameworks.md#proxied-fields)).

## Files and packages

```axl
package util                      // required in every file
import java.util.List             // a type
import fn text.Strings.shout      // a function of another package (static method)
import val config.Config.limit    // a value of another package (static field)

fn twice(n: Int) -> Int = n * 2   // expression body
private fn log(text: String) {    // no result type: void
    println(text)
}

val greeting = "hi"               // top-level value
val limit: Int = 10               // with a written type
```

`Parse.axl` becomes `@NullMarked public final class Parse`. Top-level declarations are public
unless marked `private`. `fn main()` becomes `public static void main(String[] args)`, so its body
reads the command line arguments from `args`: `List.of(args)` reads them as a list, and `args.length` counts them
(see [Recipes](recipes.md#read-the-command-line-arguments)). A `main` with parameters is an ordinary function, not
an entry point.

Three functions need no import: `println(x)` and `print(x)` write to the standard output, with and
without a line end, and `readLine()` reads the next line of the standard input, or `null` at its end.
`Ok(v)`, `Err(e)` and the type `Result` need none either.

The types, functions and values of the other files of the package need no import. Those of another package are
imported: a type as `import app.Shapes.Circle`, a function with `import fn` and a value with `import val`; or the
function is called through its file, `Parse.number("42")`. A file whose name is a type it declares, such as
`Counter.axl` declaring `class Counter`, is that type, and its other declarations are its static members:
`Counter.start("c")`. Every other type is nested in the class of its file (`Shapes.axl` makes `Shapes.Circle`).

A `private` declaration stays in its file and is not part of the Java API: the private types of a class's or
record's file are `private` nested classes, and those of an interface's file, whose members Java makes public, are in
a package-private class `File$Private` beside the interface, with the file's private functions. The type of a top-level `val` may be left out. Literals, constructor
calls and functions of the same file are typed directly; anything else (a Java method, a function of another `.axl`
file) is typed by javac from a draft translation of the module. When no type can be found, AXL009 asks for one.

Edge cases:

- The file's own declarations come first, then its imports, then the other files of the package; a type of the
  package hides one of `java.lang` of the same name.
- A type or value that two files of the package declare needs an import that says which one is meant; functions of
  one name in several files are overloads.
- A method or function named `println`, `print` or `readLine` in scope (of the class, inherited from a Java class, of
  the file, of another file of the package or imported with `import fn`) takes precedence over the built-in one.
- A library written in Axolotl gives Java one class per file, with its other types nested: a Java consumer of
  `Rules.axl` sees `lib.Rules.Validator`. For a top-level Java name, put the type in a file of its own name.

## Functions

`fn name(parameters) -> Result = expression` has an expression body; `fn name(parameters) -> Result { ... }` a block
body that returns with `return`. Without `-> Result` a function returns nothing (Java's `void`). Parameters are
written `name: Type` and cannot be assigned; copy one into a `var` to change it. Calls of generic functions need no
type arguments: `largest(numbers)`.

Values and functions may share a name: `add(x)` always calls the function or method `add`, also where a local
`add` is in scope, because Axolotl never calls a value with `(...)`.

Common errors:

- Axolotl has no default values of parameters: a parameter with a default value gets a message that shows the
  overload or `constructor` to write.
- An argument may carry the name of its parameter, `Order(id = "1", customer = c)`. Labels keep the order of the
  parameters, with no reordering, skipping or defaults, and may be left out on any argument. They are checked
  against Axolotl declarations and against Java methods whose parameter names are known (Java sources, the JDK,
  classes compiled with `-parameters`); a label is an error where the call's target or its names are not known.
  Enum constants, `this(...)`, superclass arguments and pipe stages take none.
- Calls have no type arguments: `x.m<T>(args)` is an error; give the type to the value instead.
- `main` starts the program and cannot be called.

The last parameter may take any number of values, `vararg` (see [Varargs and spread](#varargs-and-spread)).

## Values and types

- `val x = e` declares a final local; `var x = e` a mutable one. A type is optional, except when the
  value is `null` or a lambda: `val x: String? = null`. A `var` without a type has the type of its
  first value, so `var s = "x"` cannot take null later; write `var s: String? = "x"` for that.
- `x = e`, `x += e`, `-=`, `*=`, `/=`, `%=` assign to a `var` (or to a Java field).
- Local names cannot shadow other local names.

`Int`, `Long`, `Boolean`, `Float`, `Double` are Java's primitives; inside generics and when nullable they are
the wrapper classes. Text in double quotes is a `String`. Every other name is a Java type: `String`, `List<Int>`,
`java.util.Map<String, Int>`. `T?` allows `null`; `T` does not (see [Null safety](#null-safety)). `Class<*>` and
`List<*>` are Java's `Class<?>` and `List<?>`: a type argument that is not known.

### Numbers and characters

An `Int` fits a `Long` and a `Double` as it is (`val l: Long = n`), but not inside a generic type, where it is a boxed
`Integer`: `map.merge(k, Long.valueOf(n), Long::sum)` on a `HashMap<String, Long>`.

A number written `1.5f` is a `Float`; an `Int` or `Long` fits a `Float` and a `Float` fits a
`Double` as they are, the other way needs `Double.valueOf(d).floatValue()`, `Float.valueOf(f).intValue()` or
`Math.round(f)`. Java's class `java.lang.Float` is written `Float?`.

A character in single quotes, `'a'`, is a Java `Character` where a type is written; where the type is inferred it is
Java's `char`, so `val CR = '\r'` at the top level is a `char` constant for Java callers. `Character(code)` is the
character with that code, an `Int`, as Java's `(char) code`; it throws `IllegalArgumentException` for a number that is not
a character code, such as the `-1` of `Reader.read()` at the end. A `Character` is its code where an `Int` is expected:
`val code: Int = c`.

### Generic types

A data class, class, interface or function may take type parameters, written after its name:

```axl
data class Pair<A, B>(val first: A, val second: B)

interface Repository<K, V> {
    fn find(key: K) -> V?
}

fn largest<T : Comparable<T>>(xs: List<T>) -> T? { ... }
```

An object of a generic class is created with its arguments, `Pair<String, Int>("age", 41)`, or with `Pair<>(...)`
where the type it is stored as tells them. `T : Object` takes every type without null, and `T : Comparable<T>` the
types with an order; a type argument outside the bound, `Sorted<Object>`, is an error that names the bound and the
types that fit it.

Common errors:

- `T` on its own stands for any type, nullable ones included, so `Pair<String, Int?>` is allowed and a `T` value may
  be null inside the declaration: it is used like a `String?`, with `?.`, `?:` or a null check. `x.toString()` on it
  is an error, also as a lambda parameter of type `T` (`{ a, b -> a.equals(b) }` for a `BiPredicate<T, T>`) or the
  receiver of a method reference (`Object::equals`); `a == b` takes null. Write `T : Object` on the
  declaration when the values are never null. Passing a value of an unbounded `T` to a Java parameter also needs
  `T : Object` or a null check.
- A value of `T` can always be passed on where `T` itself is expected, such as returned from a `Supplier<T>` lambda or
  wrapped in `Ok(x)` for a `Result<T, E>`; only uses that need a value that is not null, such as a call on it or a
  parameter of type `Object`, need a check or `T : Object`.

Edge cases:

- The functions of a file whose type has parameters are static and cannot use them; they take their own.
- Axolotl has no bounded wildcards (`? extends T`, `? super T`). A parameter that takes a list of numbers is
  `List<Number>`, or generic, `fn sum<T : Number>(xs: List<T>)`; a type argument that is not known is `*`, Java's `?`.

## Statements and loops

- `if (c) { ... } else if (d) { ... } else { ... }`, `while (c) { ... }`, `return e`. A `while` or `for` body always
  has braces, like an `if` statement.
- `for (x in xs) { ... }` goes over a `List`, a `Set`, any `Iterable` or an array. `x` is a `val`.
- `for (i in 0 until n) { ... }` counts from 0 to n - 1, `for (i in 1..n)` from 1 to n and `for (i in n downTo 0)`
  down to 0, each with an optional `step k`, such as `for (k in -d..d step 2)`.
- `break` leaves the loop around it and `continue` goes on with its next round, also from inside a `when` in the
  loop; they have no labels.
- Statements end at the end of a line or at `;`. Two statements on one line need a `;` between them.

Common errors:

- A line starting with `(`, `+` or `-` starts a new statement; break long lines after an operator or before `.`,
  `?.`, `?:` and `|>`.
- An expression that does nothing, such as `x + 1`, cannot stand as a statement.

Edge cases of counting loops: bounds and step are `Int` or `Long`, also where only javac knows their type, such as a
chain of Java calls, and the variable is a `val` of their type, a `Long` if one of them is. They are read once, before
the loop. A step that is not positive throws `IllegalArgumentException`, and an end at the limit of the type stops
there. These forms exist only in the header of a `for`: Axolotl has no range values, and `until`, `downTo` and `step`
are names elsewhere.

## Expressions

Calls, member access, `+ - * / %`, comparisons, `== !=`, `&& || !`, string concatenation, lambdas, method
references `String::length` and class literals `String.class` work as in Java (`Int.class` is `Integer.class`, the
class a Java API such as Jackson wants). A call of a capitalized name creates an object: `StringBuilder("x")`,
`ArrayList<String>()`, also when it is qualified by a package: `java.sql.Timestamp(1L)`. Names use the letters A to Z
and a to z, digits and `_`.

`==` and `!=` compare values, as in Kotlin: `name == "exit"`, `a == b` on data classes and lists, `m.get("a") == 1`.
Numbers, booleans and characters that cannot be null, enum constants and `null` are compared as Java's `==` does; any
other value with `equals`, so a class's own `equals` is used and either side may be null. A plain number next to a
`Long?`, `Float?` or `Double?` takes its type (`l == 3`). Floating point numbers compare as numbers whether or not they
may be null: `NaN` is not equal to itself and `0.0` equals `-0.0` (inside collections and data classes `equals` decides,
as in Kotlin). There is no identity comparison of objects, except that `this == other` in `fn equals` tests identity,
since calling `equals` from `equals` would never end.

Common errors:

- Values that can never be equal are an error: a `String` and a number, two different number types such as `Long?`
  and `Int`, two different data classes. Arrays are an error too, since Java compares them as objects; use
  `java.util.Arrays.equals(a, b)`.
- Where the compiler knows the type of neither side, such as the parameter of a lambda passed to a Java stream
  method, `==` stays Java's and is an error for strings, data classes and boxed numbers: write the type,
  `{ u: String -> ... }`.
- A generic class needs its type arguments, `ArrayList<String>()`, or `ArrayList<>(xs)` where the type it is stored as
  gives them; a bare `ArrayList()` is an error, since any value could go in, and so is `val xs = ArrayList<>()`, where
  no type gives them.
- `?:` binds looser than `+`: write `"Hello, " + (name ?: "x")` (see [Null safety](#null-safety)).
- `+` joins text: a list, set or map on its left is an error, since `List.of("a") + "b"` would give `[a]b`. To add an
  element copy the list (`ArrayList<String>(xs)`, then `add`); for text, start with the text or write
  `xs.toString()`.
- Axolotl has no string templates: `"${x}"` is an error and `"$x"` a warning; join with `+`. `\${` keeps `${` as text.

Edge case: Axolotl has no bit operators (`&`, `|`, `^`, `~`, `<<`, `>>`); use a `Set` or `java.util.BitSet`, or write
the arithmetic in a small Java class of the project (`src/main/java`) and call it.

## Lambdas

Lambdas are written in braces: `{ x -> x + 1 }`, `{ a, b -> a.compareTo(b) }`. Without an arrow,
`it` is the parameter if the body uses it: `{ it > 0 }`; `{ -> run() }` takes no parameters. A lambda of one
expression gives that expression's value; a lambda with several statements gives its value with `return`:
`{ s -> val t = s.trim(); return t.length() }`. A lambda parameter takes its type from the call.

Common errors:

- A lambda cannot use a `var` that changes, also not inside a `?:`, `?.` or `attempt` in it; copy the `var` to a
  `val` first.
- Where Java cannot tell a parameter's type, as in `Comparator.comparing({ p -> p.city() }).thenComparing(...)`,
  write the type: `{ p: Person -> p.city() }`, or use a method reference, `Person::city`.
- Inside a lambda that has `it`, a nested lambda without an arrow takes no parameter of its own and reads the outer
  `it`, which suits a `Supplier` or `Runnable`: `xs |> map { cached.orElseGet({ it * 10 }) }`. A nested lambda that
  needs a parameter names it. For a nested pipe stage the compiler says so (AXL004, "this lambda's `it` would shadow
  the `it` declared at line ..."): write `rows |> map { row -> row |> filter { it > 4 } |> count }`. A nested lambda
  with an arrow may read the outer `it`: `rows |> map { it |> filter { x -> x > it.size() } |> count }`.
- `try` cannot stand in a lambda (it would return from the lambda).
- A lambda can throw a checked exception only where its Java interface declares it (see
  [Checked exceptions](#checked-exceptions)).

Edge cases:

- A `when` or an `if` alone in a lambda gives its value. When each branch of such a `when` or `if` ends with a call,
  it is the lambda's statement, as `forEach` needs, except in a pipe stage that gives a value such as `map`; write
  `return when ...` to return the value of the calls.
- A lambda written as a branch of an `if` value needs parentheses: `if (c) ({ -> 1 }) else other`.
- A method reference is checked like the lambda it stands for, also for null (see [Null safety](#null-safety)).

## Null safety

`T?` allows `null`; `T` does not. Nullness is checked at compile time by NullAway in JSpecify mode and by Axolotl's
own checks.

```axl
fn greet(name: String?) -> String = "Hello, " + (name?.trim() ?: "stranger")
```

- `a?.m()` calls `m` only when `a` is not null; otherwise the whole rest of the chain is skipped and
  the value is `null`. As a statement, `listener?.onEvent(e)` works with void methods, and so does a lambda that is only
  such a call, `{ e -> listener?.onEvent(e) }` for a `Consumer`.
- `a ?: b` is `a` unless it is null, then `b`; `b` is evaluated only when needed. `?: throw NotFound(id)` throws instead;
  `return` cannot be the fallback of `?:`, so keep the value in a `val` and check it.
- `a!!` is `a` when it is not null and throws `NullPointerException` otherwise, at the `!!`.
- After `if (x != null)`, an early `return`, inside `&&`/`||`, or after `x!!` (also later in the same expression:
  `r!!.statusCode() + " " + r.body()`), a local, a parameter (also of a lambda) or a `val`
  property (also `a.b` when each step is a `val` or a data class field and the local `a` is not assigned again) is
  known to be non-null.
- A local written with a type without `?` cannot hold a value that may be null, and a lambda passed
  to Java cannot return null where the interface's result type has no `?`: `Supplier<String>` must
  not return null, `Supplier<String?>` may.

### Common errors

- `?:` binds looser than `+`: `"Hello, " + name ?: "x"` applies `?:` to the whole text, which is never null (AXL018
  warns, as it does when the left side of `?:` is the result of an operator or a literal); write
  `"Hello, " + (name ?: "x")`.
- A value that may be null cannot be joined into a string with `+` or `+=`, which would write `null`: give a default
  in parentheses, `"id " + (item.id() ?: "")` or `s += (x ?: "")`, which writes nothing for null, or write
  `String.valueOf(x)`, which keeps the text `null` (the Java behavior, for ports). For `e.getMessage()`, `e.toString()`
  gives the class and the message. A value of a type parameter `T` is shown as it is.
- A `var` property or the result of a call such as `m.get(k)` may change between the check and the use, so it is not
  narrowed: copy it to a local `val` first.
- `Map.get` may return null, and so may the JDK methods that return null when there is no value or in normal use,
  such as `Queue.poll`, `System.getenv`, `System.getProperty`, `BufferedReader.readLine` and `Throwable.getMessage`
  (`e.getMessage() ?: e.toString()`). A top-level `val` inferred from one of them is nullable.
  [The null-safety reference](null-safety.md#jdk-methods-that-may-return-null) lists them.
- JDK methods that throw on null do not take a value that may be null: `"abc".contains(x)`, `StringBuilder(x)`,
  `TreeMap.get(x)`, `Pattern.compile(x)`, `Path.of(x)`, `String.format(x)` and
  [others](null-safety.md#jdk-methods-that-throw-on-null).

### Type arguments and method references

`?` in a type argument counts too: `get` on a `List<String?>` returns `String?`, the `it` of a pipe
over it may be null, `sorted` needs elements that are not null, and `|> first` gives `null` for a
null element as for an empty pipe. `add` on an `ArrayList<String>` does not accept null, and
`addAll`, `Collections.addAll` and `ArrayList<String>(xs)` do not take elements that may be null. This
follows nested type arguments (`Map<String, List<String?>>`), copies such as `ArrayList<>(xs)` and
`collect(Collectors.toList())`, and fields of Java generic classes. `xs |> filter { it != null }`
drops the `?`: its value fits a `List<String>`. `val xs = rows |> map { it.get("a") }` is a
`List<String?>` when `get` may give null.

A method reference is checked like the lambda it stands for: `xs.forEach(Main::print)` on a
`List<String?>` needs a `print` that accepts null, and so do `P::new` and `ys::add` on an
`ArrayList<String>`.

### Java code without nullness annotations

A value returned by Java code without JSpecify (or `@NonNull`/`@Nullable`) annotations is treated as `T?` (strict
null mode, the default), unless strict mode trusts it (see below):

```axl
val name = Legacy.userName()                // unannotated Java
println(name.length())              // AXL104: `name` may be null
println(name?.length() ?: 0)        // fine
println(Legacy.userName()!!.length())   // fine: the check is explicit
```

Such a value may not be dereferenced, unboxed, passed to an Axolotl parameter, returned from an
Axolotl function or stored where the type is written without `?` until it is checked. A top-level
`val` without a written type whose value comes straight from such a call or field is an error at its declaration; write
`val log: Logger = ...!!`, `Logger?`, or trust the package; an array, which has no type to write, takes `...!!`. A
lambda passed to unannotated, untrusted Java code gets nullable parameters, unless they are written with a type without
`?`, which the lambda checks on entry: `{ s: String -> ... }`. A lambda whose type is written in Axolotl (a `val`, a
parameter, a result type) gets the type's arguments. A lambda parameter is not null when the interface's method says so (`handle(@NotNull
Context ctx)` of Javalin's `Handler`, or an interface in a `@NullMarked` scope), and takes the type argument when the
method that receives the lambda is `@NullMarked` or trusted: `headers(Consumer<HttpHeaders>)` of Spring gives an
`HttpHeaders`, a `Consumer<@Nullable X>` an `X?`, `thenApply` on a `CompletableFuture<String>` a `String`. A method
reference passed to untrusted code must accept null: not `Main::print` with a parameter without
`?`, `String::length` or `ys::add` on an `ArrayList<String>`.

Strict mode trusts constants, the Axolotl runtime, the build's own Java, code in a `@NullMarked` scope (not a class or method marked
`@NullUnmarked` inside it), the JDK methods whose
specification never returns null, fluent methods, a few test and logging libraries, and what the build trusts with
`--trust <package>` or `trustedPackages` (a package and its subpackages, a class and its nested classes, or
`Class.member`; `@Nullable` still wins). What a JDK class gives out of a type argument written in Axolotl without `?`,
such as `get` on an `ArrayList<String>`, and the stream operations that pipes expand to are trusted too.
[The null-safety reference](null-safety.md#what-strict-mode-trusts) has the whole list.

Strict mode can be turned off for a build, a source set or a command: `axl { strictNull = false }` in Gradle,
`-Daxl.strictNull=false` in Maven, `axl build --no-strict-null`, `"strictNull": false` in `axl.json`. Values from Java
code without annotations are then trusted to be non-null, as NullAway does, except the JDK methods documented to return
null, which are nullable in both modes. It suits code that leans on unannotated Java of other teams, on Kotlin
libraries (whose nullness lives in metadata Axolotl does not read), or a project that moves over in steps.

Edge cases:

- The elements of a `List<String>` returned by unannotated Java code may be null, also after `!!`, and so may what
  `get` of an unannotated generic Java class returns. Such a list cannot be stored where Axolotl writes
  `List<String>` (a local, a parameter, a property, a top-level value, a result type, what a lambda kept in such a value
  returns, `addAll` or `ArrayList<String>(...)`), also through `?:`, sorted or copied with `List.copyOf` until its
  nulls are dropped with `|> filter { it != null }`. It can be stored as `List<String?>`, in either mode.
- Such code says nothing about the nullness of its type arguments either. A class that implements
  `Result<Void, String> select(String)` of it may write `fn select(name: String) -> Result<Void?, String>` and return
  `Ok(null)`. Against `@NullMarked` Java code, write the type arguments as it does, or annotate the Java type argument
  `@Nullable` (`Result<@Nullable Void, String>`).

### Java code calling Axolotl

Java code can pass `null` where Axolotl declares a parameter without `?`. So the code Java can call checks those
parameters on entry, as Kotlin does: public top-level functions, public methods and constructors of public classes, the
constructors of public data classes, and secondary constructors. A null from Java fails there and names the parameter:

```
java.lang.NullPointerException: parameter lines of the Chunk constructor must not be null
	at app.Chunk.<init>(Chunk.axl:5)
	at app.Caller.main(Caller.java:7)
```

Parameters that may be null are not checked: `T?`, a type variable without a bound or with a nullable bound, and
`Int`, `Long`, `Boolean`, `Float` and `Double`, which are Java primitives. Private functions, constructors and classes, and enum
constructors are not checked, since only Axolotl code calls them and the compiler checks those calls. A lambda checks the
parameters written with a type without `?` (not `Int` and the other primitives, nor an untyped parameter), since Java
may call it: `parameter s of a lambda in Main.main must not be null`. In a lambda that is one expression, each read of
the parameter is checked.
`--no-param-checks`, or `paramChecks = false` in the Gradle and Maven plugins, leaves the checks out.

The constructor of a public data class also checks the elements of its `List`, `Set` and `Collection` fields and the
keys and values of its `Map` fields whose types do not take null, also for a nullable collection field when it is
there: `parameter tags[1] of the Request constructor must not be null`. Nested collections are not scanned. This is
what makes a deserializer that builds the record fail early; see
[Frameworks](frameworks.md#json-jackson-and-micronaut-serialization).

Edge cases: a body that begins by passing a parameter to a validator checks it itself, with the library's own
exception and message, and gets no generated check for it. A validator is a function whose parameter there takes null
and whose result is that type without `?`: `Objects.requireNonNull(p, "p is null")`, a function of the build such as
`fn nonNull<T : Object>(value: T?, name: String) -> T`, or a static Java method that returns the type of its first
parameter and does not declare that parameter non-null, such as Guava's `checkNotNull` or Commons' `Validate.notNull`.
The call counts in the first statements, also as the first call of an expression body,
`= nonNull(version, "version").length()`, or of a `val` or `return`; `println(p)`, a function that gives another type
and one that gives a default for null, such as `requireNonNullElse` or `nullToEmpty`, do not count. For a class, the
first properties check its parameters the same way for the constructor:
`class Str(private val text: String) { private val string: String = Objects.requireNonNull(text, "string is null") }`.

### Nullness annotations

Nullness is not an annotation but part of the type, so the nullness annotations of JSpecify, JetBrains, JSR-305
(`javax.annotation`), Jakarta, the Checker Framework, Android, Spring (`org.springframework.lang`), Lombok, SpotBugs,
Eclipse and Reactor are rejected in favor of `T?`. Bean Validation's `@NotNull` is a check at run time and is accepted
(see [Frameworks](frameworks.md#bean-validation)).

## Data classes

```axl
sealed interface Shape {
    val name: String
}

data class Circle(val name: String, val radius: Double) : Shape
data class Square(val name: String, val side: Double, val label: String?) : Shape
```

A `data class` is an immutable Java record: its fields are read like any property, `circle.radius` (Java code calls
the accessor `circle.radius()`, which Axolotl code may call too), and it has `equals`, `hashCode` and `toString`.
`Circle("c", 2.0)` creates one. Type names start with a capital letter.

The fields may end with a comma. Each field `x` has a wither, `withX(value)`, which returns a copy with that field changed:
`p.withRoom(next).withHp(p.hp - 1)`. It is a Java method of the record, so Java code calls it too. A body method named
like a wither that takes one value is an error. An `init { ... }` block in the body checks the values before the fields
are set: it is Java's compact constructor and may throw or call functions, but not assign fields, `return`, use `this`
or call the data class's methods. A data class has at most one.

A data class may have methods in a body after its fields, the ones its interfaces require and others of its own;
they read the fields by name, and a `private fn` is a helper:

```axl
data class Point(val x: Int, val y: Int) {
    fn norm() -> Int = x * x + y * y
}
```

The body holds methods, constructors (see [Constructors](#constructors)) and an `init` block. Functions over a record may also be plain functions that take it,
`fn area(c: Circle) -> Double = ...`, and behavior that differs between the implementations of a sealed interface
stays in a function with `when` over it.

Common errors:

- The fields of a data class are public and cannot change: they cannot be `private`, `var` or `late` (make it a
  `class` for that). They have no default values; a function that passes the default on stands in for one:
  `fn point(x: Int) -> Point = Point(x, 0)`.

Edge cases:

- A data class nests in the class of its file (`Shapes.axl` makes `Shapes.Circle`). A type declared in a file of its
  own name, such as `data class InsertDelta(...) : Delta` in `InsertDelta.axl`, keeps the Java name
  `app.InsertDelta`, and the sealed interface names it with Java's `permits`.
- A field of type `Int`, `Long`, `Boolean`, `Float` or `Double` that gives a method whose result is a type variable,
  `data class Entry(val key: Int) : Keyed<Int>` for `fn key() -> K`, is an `Integer` (or `Long`, ...) in the Java
  record, since Java cannot give the record a second `key()`; Axolotl code reads it as an `Int`.

## Interfaces

An `interface` lists the values and methods its implementations provide. Methods are signatures without a body, or
with a body, which is what a class gets when it does not write the method (a Java `default` method):

```axl
interface Named {
    val name: String
    fn greeting() -> String = "hello, " + name + suffix()
    fn suffix() -> String = ""
}

data class Person(val name: String) : Named
```

A body reads the interface's values by name and calls its other methods; a `private fn` with a body is a helper that
only the interface sees. A class, data class or enum that implements the interface inherits such a method or writes
its own, and `super.suffix()` in its method calls the body of the interface, when only one of its interfaces has
one. `sealed` limits the implementations to the package, so that a `when` can cover them all (see
[Type tests and `when`](#type-tests-and-when)).

Each implementation writes the methods that have no body in the interface (`fn add(text: String) -> Int { ... }`),
with the same parameter types and a result type that fits: `String` where `String?` is required, never the other way.
A data class writes them in its body: `data class Money(val cents: Long) : Comparable<Money> { fn compareTo(o: Money) -> Int =
Long.compare(cents, o.cents) }`.

Common errors:

- A method without parameters may be given by a data class field of the same name and a fitting type, as a record's
  accessor: `data class Insert(val lines: List<String>) : Delta` gives `fn lines() -> List<String>`. A class's
  property is a field and gives no method; declare it in the interface as `val lines: List<String>` instead.
- Methods of `Object` such as `toString` cannot have a body in an interface, since every class already has them, and
  values of an interface cannot be assigned.

Edge cases:

- A class may also have other methods of the same name with other parameter types, overloads, as in Java: only the
  method whose parameter types match the interface's implements it. An interface may itself overload a method with as
  many parameters when Java tells the types apart, `fn interpret(n: Int)` and `fn interpret(text: String) = ...`; two
  methods whose types are the same once `?` and type arguments are left out are an error, as for constructors.
- Java code sees default methods and may implement the interface with an anonymous class, as it does with JDK
  interfaces.

## Classes

A `class` has state and methods:

```axl
class Counter(val name: String, var step: Int) {
    var count: Int = 0
    val history: ArrayList<Int> = ArrayList<Int>()

    fn next() -> Int {
        count += step
        history.add(count)
        return count
    }
}
```

The parameters of the class and the properties in its body are fields: `val` ones cannot be assigned,
`var` ones can, from inside the class (`count += step`) and outside (`counter.step = 5`). A property
has a value, and a type when the value does not tell it: `val items = ArrayList<String>()` and `var
count = 0` need none, `val cache: Map<String, Int>? = null` does. A property without a written type gets the type of
its value, also when it comes from a Java call: `private val pattern = Pattern.compile(regex)`. Properties are set
after the parameters, in order. Methods are the `fn`s in the body and read the fields by name. `private` hides a
property or a method. A class is created like a data class: `Counter("c", 1)`.

A class may implement interfaces of its package and Java interfaces. For a generic Java interface write `Int`,
`Long`, `Double` or `Boolean` as the type argument and in the methods, as for your own interfaces: `class Doubler :
Function<Int, Int> { fn apply(x: Int) -> Int = x * 2 }`. This holds for the JDK, a library on the classpath and your
own Java files, since the compiler reads their signatures.

Common errors:

- Every parameter of a class is a property and is written with `val` or `var`: `class Dice(seed: Long) { val random =
  Random(seed) }` is rejected, write `class Dice(val seed: Long)`. The same holds for a parameter forwarded to a
  superclass: `class E(val code: Int, msg: String) : RuntimeException(msg)` is rejected, write `val msg: String`.
- A class cannot extend another Axolotl class, and a class written in Axolotl cannot be extended: keep one in a
  property and give both an interface. (Frameworks may subclass some classes; see
  [Frameworks](frameworks.md#classes-that-frameworks-subclass).)
- Axolotl has no `lateinit`; a property that a framework sets is a [late property](#late-properties).

### Private parameters

`private` before a parameter keeps it inside the class: `class Opt(val name: String?, private val description:
String?)` makes `description` a private field that the class's properties and methods read and other code cannot see;
`private var` likewise. The fields of a data class stay public. A private `val` parameter that only the values of
properties and the superclass's arguments read is a parameter of the constructor and not a field; a method, a lambda
written in a property or another class reading it makes it a field again.

### Constructors

A class may have more constructors, each passing values on to the class's parameters:

```axl
class Opt(val opt: String?, val longOpt: String?, val hasArg: Boolean, private val description: String?) {
    constructor(opt: String?, description: String?) = this(opt, null, false, description)
    @Deprecated
    constructor(opt: String?) = this(opt, null, false, null)
}
```

`Opt("v", "verbose")` and Java's `new Opt("v", "verbose")` call the first. A constructor has no body: `this(...)` passes
values to the class's parameters, or to another constructor of the class; as in Java, the number and types of the values
pick the constructor. It sees only the constructor's own parameters, since it runs before the object has fields, and
constructors that lead back to themselves are an error. It may carry annotations and `private`. Java tells
constructors apart by their parameter types without `?` and type arguments, so two constructors that differ only there
are an error.

A data class may have such constructors too, in the body after its fields; they pass values to the canonical
constructor, the one the fields make:

```axl
data class Policy(val attempts: Int, val delayMillis: Long, val timeoutMillis: Long) {
    constructor(attempts: Int, delayMillis: Long) = this(attempts, delayMillis, 0L)
}
```

A library that adds a field in a new version keeps the old constructor this way, so code compiled against the old
version still runs (see [Publishing a library](library.md)). Enums and interfaces have only their own constructor.

The constructor the class's parameters make may itself be private or carry annotations, written between the class name
and the parameters: `class Parser private constructor(val partial: Boolean, private val quotes: Boolean?) { constructor() =
this(true, null) }`, `class Builder @Deprecated constructor()`. Only the class's own code can call a private constructor.
Without a modifier or annotation the keyword is left out. Data classes and enums cannot do this: their constructors are a
record's and an enum's.

### Extending a Java class

A class may extend a Java class by calling its constructor after the colon: `class NotFound(val id:
String) : RuntimeException("not found: " + id)`, `class Worker : Thread("worker") { fn run() { ... } }`.
Its methods override the Java class's by name and parameter types, and interfaces follow after a comma. A method that
overrides a Java method gets `@Override`, which javac checks; one that overrides nothing although a supertype has a
method of its name with other parameter types, or of a close name with the same parameters, gets a warning. The
warning is left out when the method's result could not override the other method's (a `String?` for a `String[]`, a
value for `void`) and for a getter next to its plural, as `getValue` and `getValues`. Any annotation on the method, such
as `@SuppressWarnings("AXL001")`, turns it off. They call the methods of that class
with `super`: `fn read() -> Int = ... super.read() ...` runs the method it overrides. `super` stands only before such a
call. In a class that extends a Java class and implements an interface, `super.m()` calls the Java class's `m`, or the
interface's body of `m` when the Java class has none, as in any implementation of an interface.

### Late properties

`late var spec: CommandSpec` in a class is a property without a value, for values a framework sets after it makes the
object (see [Frameworks](frameworks.md#fields-that-frameworks-set)). Java sees a non-final field without an
initializer. Reading it before it is set throws
`IllegalStateException: late property spec of Ledger has not been set`; once set, it is not null, in both null modes.

The class's own code reads it as `spec`, `this.spec`, or on another object of the class as `other.spec` (as in
`equals`), each checked the same way. Common errors: other code reads it through a method of the class (AXL100); in a
class that frameworks may proxy, `other.spec` is an error too, since the other object may be a proxy. It must be a `var` with a written, non-nullable class type
and no value: a `val` is final and only the constructor sets it; `Int`, `Long`, `Boolean`, `Double` and `Float` would
read as 0 or false before they are set; a `T?` property needs no `late`. Top-level values, class parameters and data
class fields cannot be late, since they get their values when they are made. `late` is a word only before `var` in a
class body.

## Enumerations

`enum Color { RED, GREEN, BLUE }` is a Java enum, nested like a data class: `Color.RED`,
`Color.values()`. Its constants may carry fields, declared after the name and given by each constant:
`enum Planet(val mass: Double, val radius: Double) { MERCURY(3.303e23, 2.4397e6), EARTH(5.976e24, 6.37814e6) }`,
read as `Planet.EARTH.mass`. Methods follow the constants, after an optional `;`, and read the fields by name; `this`
is the constant. After a colon an enum implements interfaces: `enum Predefined(val format: String) : Supplier<String>
{ DEFAULT(","), TDF("\t"); fn get() -> String = format }`.

Common errors: constants have no bodies and every method has one: what differs between the constants is a field.
The methods every Java enum has, such as `name()` and `ordinal()`, cannot be redefined.

## Type tests and `when`

`x is Circle` and `x !is Circle` test the type of a value. A `val` or parameter that has been tested
reads as the new type where the test holds: in the `if` branch, to the right of `&&` (or of `||` for
`!is`), and after an `if` that leaves:

```axl
fn describe(shape: Shape) -> String {
    if (shape !is Circle) {
        return "not round"
    }
    return "radius " + shape.radius
}
```

`when` chooses a branch by type or by constant:

```axl
fn area(shape: Shape) -> Double = when (shape) {
    is Circle -> 3.14 * shape.radius * shape.radius
    is Square -> shape.side * shape.side
}

fn size(n: Int) -> String = when (n) {
    0 -> "none"
    1, 2 -> "few"
    else -> "many"
}
```

It becomes a Java `switch`. The subject of `is` branches is narrowed in each branch (`when (val e = f())`
names a subject that is not already a name). A branch is an expression or, after `->`, a block whose last
expression is the value. In a `when` statement a branch may also be a single statement without braces: `break`,
`continue`, `return` or `return value`, or an assignment (`2 -> continue`, `else -> n += x`). Branches with `is` must
cover a sealed interface or end with `else`; a
`when` over constants that gives a value needs an `else`, unless it names every constant of an enum.
Constants are literals, negative numbers or names of constants such as `Color.RED`. A `when` stands as a statement,
after `return`, as the body of a function, or gives a value wherever an expression stands: in a `val`, an argument, a
lambda, a branch of an `if`, a class property or a top-level value.

Common errors:

- A `var` can be tested but is not narrowed, since it may change. Neither is the result of a call, such as
  `first.value() is Punct`: copy it to a `val` first (`val value = first.value()`) and test that, or name the
  subject of a `when`: `when (val value = first.value())`.
- A `when` that gives a value cannot be left with `break`, `continue` or `return`, and cannot contain `try`.
- A type test checks the class only: `is List<*>` is the same as `is List`; other type arguments are an error.

Edge cases:

- The narrowed value is a `Class<*>` after `is Class` (a `List<*>` after `is List`), since the type arguments are not
  checked at run time; it fits `Class<*>` but not `Class<String>`, so store it as `List<*>` and test its elements with
  `is`.
- A `Long`, `Double` or `Boolean` subject is compared branch by branch. A subject that may be null goes to `else`, or
  to a `null ->` branch, which may also stand next to `is` branches.
- A branch may end with an `if` whose branches end with the values: `else -> if (n < 0) { "negative" } else
  { "positive" }`.
- The sealed types and enums may be declared in the build or come from the classpath. Exhaustiveness holds for the
  versions the build compiles against: a subtype or an enum constant that a library adds later reaches the `when` only
  at run time, where Java throws `MatchException`.

Without a subject, `when { cond -> ...; else -> ... }` tests each condition in turn, as `if`/`else if` does, and
narrows the same way: `when { shape is Circle && shape.radius > 0 -> ...; n in range -> ...; else -> ... }`. As a value
it needs `else`, each branch holds its value alone, and it becomes a conditional expression. Several conditions in one
branch are joined with `||`.

## `if` as a value and `throw`

`if (c) a else b` gives `a` or `b`; a branch may also hold the value alone in braces, `if (c) { a } else { b }`.
After `if`, a value whose type was tested is narrowed as in a statement.

```axl
fn sign(n: Int) -> String = if (n < 0) "negative" else if (n == 0) "zero" else "positive"
```

`throw e` stands as a statement, as a branch of an `if` value (`if (n < 0) throw IllegalArgumentException() else n`)
or of a `when` value (`else -> throw IllegalStateException("x")`), or as the fallback of `?:`: `val user = users.get(id) ?: throw NotFound(id)` gives a `User` that is not null.

Common errors: statements before the value go before the `if`, or in a branch of a `when`. `try` cannot be in the
branches; a `when` that gives a value can. An `if` with `Ok(...)` and `Err(...)` branches needs a written type (see
[Errors as values](#errors-as-values)).

## Errors as values

`Result<T, E>` is either `Ok(value)` or `Err(error)`.

```axl
fn parse(s: String) -> Result<Int, String> =
    attempt Integer.parseInt(s) else e -> "not a number: " + s

fn doubled(s: String) -> Result<Int, String> {
    val n = try parse(s)          // on Err, return it from doubled
    return Ok(n * 2)
}
```

- `attempt X else e -> Y` runs `X`; an `Exception` becomes `Err(Y)`. Without a name the exception
  is not available: `attempt X else Y`.
- `try r` unwraps an `Ok`, or returns the `Err` from the enclosing function, which must return
  `Result`.
- After `if (r is Err) { ...; return }` the `r` is an `Ok` and `r.value()` reads its value; after
  `if (r is Ok) { return }` it is an `Err` and `r.error()` reads the error, as in the `else` branch of such an `if`.
  (`r` must be a `val` or a parameter.)
- A `Result` also has `isOk()`, `isErr()`, `map({ v -> ... })`, which changes the value of an `Ok`,
  `mapErr({ e -> ... })`, which changes the error, and `getOrElse(fallback)`:
  `(attempt X else e -> e).getOrElse(fallback)` gives the value of `X` or `fallback` when it fails.
  `flatMap({ v -> next(v) })` chains a step that returns a `Result`, and `opt.map({ Ok(it) }).orElse(Err(e))` turns
  an `Optional` into a `Result` where the value goes to a written `Result` type. For a plain value, `getOrNull()`
  gives null for an `Err`, `orElseThrow()` gives the value or throws the error (an unchecked exception as it is,
  anything else inside an `ErrException`), and `fold({ v -> ... }, { e -> ... })` turns either case into one value.
  Java and Kotlin callers of an Axolotl library use the same methods. Put a `fold` result in a `val` with its type
  before passing it to an overloaded method such as `println`.
- `attempt X else e -> throw Y` gives the value of `X` itself, not a `Result`: a failure of `X` is
  a bug here, so `Y`, a `RuntimeException`, is thrown instead. This is how a Java method that
  declares a checked exception is called where no `Result` is wanted, such as in a test:
  `val response = attempt client.send(request, handler) else e -> throw IllegalStateException(e)`.
- On a line of its own, `attempt` runs a call and handles its failure: `attempt conn.commit() else
  e -> throw IllegalStateException(e)` or `attempt stream.close() else e -> println(e.getMessage())`.
  There is no value, so the call may return nothing, which is how `commit()`, `close()` and
  `Thread.sleep(1L)` are called when they declare a checked exception. The handler is a call or a `throw`,
  or one of the exits below.

### Common errors

- The error type of `try` must be the function's error type or a subtype of it, such as a class that implements
  the sealed interface the function returns; convert any other error first with `mapErr`:
  `try parse(s).mapErr({ code -> "error " + code })`.
- `try` is not allowed inside a lambda or `attempt` (it would return from the lambda), after `?.`
  and in `return try e` (write `return e`).
- An `if` or `when` with an `Ok(...)` or `Err(...)` branch, also in an `else if` or a nested `if`,
  takes its type from where it goes, a result or a `val` with a type:
  `val r: Result<Int, String> = if (c) Ok(1) else Err("x")`. Java cannot find the type of
  `val r = if (c) Ok(1) else Err("x")`, which is therefore an error, also when another branch is a
  `Result` such as `attempt ...`. A `map` stage whose lambda builds them takes the element type from
  `val rs: List<Result<Int, String>> = xs |> map { ... }`.
- The handler of a value `attempt` is one expression; to run statements when it fails, keep the `Result`
  (`val r = attempt ... else e -> e`), then `if (r is Err) { ...; return }`.
- `Y` is the error of the `Result` and cannot be `null` unless the error type is written with `?`:
  `val r: Result<String?, Exception?> = attempt ... else e -> null`.
- A helper that always throws, such as `Assertions.fail`, is not an exit: after it the compiler still wants a value
  or a `return`. Write `throw AssertionError("...")` instead.

### Typed handlers and exits

`attempt X else e: IOException -> Y` catches only an `IOException`, as Java's `catch (IOException e)` does. `e` is
an `IOException` in the handler, and any other exception is thrown on as it would be without `attempt`, so a checked
one that the class does not take is an error: `val text = attempt Files.readString(p) else e: IOException -> throw
UncheckedIOException(e)`. The same holds for the handler and the exits of an `attempt` statement and for the `else` of
`use`. Without a class, the handler takes any `Exception`. A typed handler catches its class also where the code does
not declare it, on a line of its own as in a value (see [Checked exceptions](#checked-exceptions)).

The handler of an `attempt` statement may also leave the loop or the function: `attempt send(i) else e -> continue`,
`else e -> break`, `else e -> return -1`, `else return`. It is a `catch` in the generated `try`, so `break` and
`continue` need a loop around them and `return` needs a value when the function has a result; `e` is available in
the `return` value. These exits stand only on a line of its own, not in `val r = attempt ...`, and `break` and
`continue` not inside a lambda or a `when` that gives a value.

Edge cases:

- Alone in a lambda, `{ -> attempt Thread.sleep(1L) else e -> println(e) }`, an `attempt` is the lambda's statement
  too, except in a pipe stage that gives a value, such as `map`, where it is the value.
- `try` binds like a unary operator and works anywhere in an expression:
  `Ok(try a() + try b())`, `if (try ready()) { ... }`, `while (try more()) { ... }`.
  Operands to its left are evaluated first, in order. `&&`, `||` and `?:` evaluate a `try` on their
  right side only when they need it.
- Narrowing after `is Err` and `is Ok` holds as well for a sealed interface of the build with two implementations:
  after `if (o is None) { return }` an `Option<T>` is a `Some`, and `if (o is None) "none" else o.value()` reads the
  value in its `else`.

### Checked exceptions

Axolotl has no `throws` clause. A call that can throw a checked exception goes inside an `attempt`, or in a `use`
whose `else` handles it; elsewhere it is an error: "this call can throw `IOException`, which Axolotl functions
cannot pass on". This holds for functions, methods and lambdas alike.

Four places may let a checked exception through, because a Java signature declares it:

- A method that overrides or implements a Java method may throw what that method declares, as Java's could:
  `fn doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain)` of a
  `OncePerRequestFilter` calls `chain.doFilter(request, response)`, which throws `IOException` and `ServletException`,
  and `fn mapRow(rs: ResultSet, rowNum: Int)` of a `RowMapper` calls `rs.getLong("id")`.
- A lambda may throw what the method of its Java interface declares: a lambda for an `HttpHandler`,
  `{ ex -> ex.sendResponseHeaders(200, -1L) }`, may throw `IOException`, and one for a `Callable` any `Exception`.
  A `Runnable`, `Function` or `Consumer` declares nothing, so a lambda for one that reads a file needs `attempt`
  inside.
- A function or method that the code only refers to, where Java interfaces whose method declares checked exceptions
  are expected, may throw what those interfaces declare: a private one when nothing in its file calls it, as in
  `jdbc.query(sql, Main::mapAuthor)` or `val mapper: RowMapper<Author> = Main::mapAuthor`, and a public one when
  nothing in its package calls it, as Javalin's controllers are: `app.get("/slow", controller::slow)`. A private one
  declares what the interfaces declare. A public one declares in Java the exceptions its body throws, so a call from
  another package needs `attempt`, as for a Java method that declares them. The compiler must see the interface: a
  written type, the result type of a function, the parameter of a Java method or constructor of a class it knows
  (also of an `import fn`), or of a local created by a constructor or static factory. A chain such as
  `jdbc.sql(...).query(Main::mapAuthor)` is not covered; use a lambda or an `attempt` there.
- A JUnit test or lifecycle method (`@Test`, `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate`,
  `@BeforeEach`, `@AfterEach`, `@BeforeAll`, `@AfterAll`, and JUnit 4's `@Test`, `@Before`, `@After`) may throw any
  checked exception, as a Java test method with `throws Exception` may: `Files.readString(path)` and
  `Thread.sleep(10L)` need no `attempt` there, nor does a `use` need an `else`. Only the test engine calls these
  methods; their Java declares `throws Exception`, so a call from Axolotl code needs `attempt`. A lambda inside keeps
  the rule of its interface.

In these places the exceptions pass on unchanged and undeclared: the method itself declares nothing in Java, so
calling it on the class, or `use` on an `AutoCloseable` class, needs no `else`, and frameworks see the exception as
they would from Java. That is why a typed handler, `attempt reader.call() else e: IOException -> ...`, may name a
class that the called code does not declare. Another checked exception still needs `attempt`.

## Resources with `use`

```axl
fn firstLine(path: Path) -> Result<String, String> {
    use (val reader = Files.newBufferedReader(path)) {
        return Ok(reader.readLine() ?: "")
    } else e -> return Err("cannot read " + path + ": " + e)
}
```

`use (val reader = ...) { ... }` opens a resource for the block and closes it after, also when the block throws:
Java's try-with-resources. The `else` handles what opening, the block or `close()` throws: a call, a `throw`, or
`return`, `break` or `continue`, as the `else` of an `attempt` on a line of its own.

Common errors: the `else` is needed when `close()` declares a checked exception. Without it, the error names the
resource whose `close()` throws: `close()` of `BufferedReader` can throw `IOException`. A typed `else e: IOException ->`
catches only that class.

`use (hold(lock)) { ... }` holds a resource that the block does not read, such as a lock or a scope, in place of
Java's `finally`: `hold` is your own function that gives an `AutoCloseable`, such as `fn hold(lock: Lock) -> Locked {
lock.lock(); return Locked(lock) }` with `class Locked(private val lock: Lock) : AutoCloseable { fn close() {
lock.unlock() } }`; a constructor call works too. The resource is closed the same way, and the `else` works as with a
name.

## Pipes

`|>` feeds a collection through Java stream operations:

```axl
val evens = numbers |> filter { it % 2 == 0 } |> map { it * 10 }
val firstThree = names |> sorted |> distinct |> limit(3)
val count = numbers |> filter { it > 0 } |> count
numbers |> forEach { println(it) }
```

| Stage | Meaning |
|-------|---------|
| `filter { }`, `map { }`, `peek { }` | Stream operations with one element `it`. |
| `sorted`, `sorted(byAge)`, `sorted { a, b -> ... }` | Natural order, a `Comparator`, or a comparison. |
| `distinct`, `limit(n)`, `skip(n)` | As in `Stream`. |
| `forEach { }`, `anyMatch { }`, `allMatch { }`, `noneMatch { }`, `count`, `first` | End the pipe; `first` is the first element or `null`, so `xs \|> first ?: fallback` gives the fallback for an empty pipe. |
| `mapResult { }` | Maps every element to a `Result`; the first `Err` is returned from the function. |
| `flatMap { }` | Puts each element's collection in its place. |
| `toSet` | Ends the pipe with a `Set` in element order (a `LinkedHashSet`). |
| `join`, `join(", ")` | Ends the pipe with the `toString` of each element, joined with the separator (none without one); a null element fails. |
| `groupBy { }` | Ends the pipe with a `Map<K, List<T>>` in element order. |
| `sum` | Ends the pipe with the sum of `Int`, `Long` or `Double` elements, 0 for none: `orders \|> map { it.total } \|> sum`. |

Without an ending stage the result is a `List` that cannot be changed, Java's `Stream.toList()`: `add` on it throws
`UnsupportedOperationException`. Copy it to change it: `val xs: ArrayList<Int> = ArrayList<>(numbers |> map { it * 2 })`.
Other stream operations, such as `max` or `reduce`, are called on `xs.stream()` as in Java.

`filter { it is Circle }` keeps the circles and the elements after it are `Circle`s: `shapes |> filter { it is
Circle } |> map { it.radius }` is a `List<Double>`, and `filter { it is Circle }` alone is a `List<Circle>`.
`Ok`, `Err` and a generic data class keep the type arguments of the elements: `results |> filter { it is Ok }
|> map { it.value() }` on a `List<Result<Int, String>>` is a `List<Int>`.

Common errors:

- A `map` that gives null builds a list whose elements may be null. Stored in a `val` without a written type
  or in a list written with `?`, or followed by stages such as `count`, `first`, `filter` or another `map`, the
  nulls are kept and checked where the elements are used (`sorted` without a comparator needs elements that are
  not null). Where the list must hold non-null elements, such as `val xs: List<String> = ...` or a field, the
  `map` gets the error "`map` may produce null here, but the list it builds cannot hold nulls";
  `filter { it != null }` right after the `map` drops the nulls and gives a list without them.
- A pipe stored in a typed `val` or returned from a function may give a supertype of what `map` gives:
  `val shapes: List<Shape> = xs |> map { Dot(it) }`, when only `distinct`, `limit` or `skip` follow the `map`.
  Passed straight as an argument it does not; store it in a typed `val` first. A pipe whose `map` may give null,
  passed straight as an argument, even to a `List<String?>` parameter, gets the error above; store it in a `val`
  first.

Edge cases:

- `|>` also takes a `Stream` whose type the code tells (`Stream.of`, `xs.stream()`, `Files.lines(p)`,
  `val s: Stream<String> = ...`) as it is. A stream of numbers, such as `IntStream.range(0, 4)` or
  `Random().ints(...)`, goes through `|>` after `.boxed()`. The source of a pipe is a collection or a stream,
  whatever its type is written as.
- `mapResult` needs a function that returns `Result` and the element type of the list it builds: either the lambda
  calls a function of the same file that returns `Result<T, E>`, or the result initializes `val name: List<T> = ...`.

## Working with Java

Java classes are imported and used as they are, and Java code in the same module sees `.axl` files as classes:
`util.Parse.doubled("21")`, and works with `Result` through `switch` with record patterns:

```java
String msg = switch (util.Parse.doubled("x")) {
    case Ok<Integer, String>(var v) -> "ok " + v;
    case Err<Integer, String>(var e) -> "fail " + e;
};
```

### Annotations

`@Name` or `@Name(args)` before a function, a value, a class, a data class, an interface, an enum, a
property, a parameter or a field goes into the generated Java as it is, so JUnit, Jackson, JPA and
Spring see what they expect. The arguments are constants, as in Java: literals, names such as
`Color.RED`, `String.class` (`Int.class` is `Integer.class`), `name = value`, and `{ a, b }` for an
array. An annotation may also stand before a type argument, `List<@NotBlank String>`, `Map<String, @Positive Int>` or
`List<@Valid Item>`, where Java needs its `@Target` to include `TYPE_USE`; Bean Validation reads such container element
constraints. Nullness is still written with `?`, so `List<@Nullable String>` is an error: write `List<String?>`.

```axl
import org.junit.jupiter.api.Test
import fn org.junit.jupiter.api.Assertions.assertEquals

class ParseTest {
    @Test
    fn parsesANumber() {
        assertEquals(Ok(42), Parse.number("42"))
    }
}
```

`@Override` is allowed and otherwise added where a method overrides one of `Object`; a method one letter
or the case away from `equals`, `hashCode` or `toString` with their parameters, such as `fn equal(obj: Object?)`,
overrides nothing and gets a warning. Where an annotation of a class parameter goes is described in
[Frameworks](frameworks.md#annotations-on-class-parameters), and which annotations get a warning on a `val` in
[Fields that frameworks set](frameworks.md#fields-that-frameworks-set).

### Names that are keywords

A Java method or field whose name is an Axolotl keyword is written in backticks: ``Mockito.`when`(supplier.get())
.thenReturn("x")``, ``Matchers.`is`("x")``, `` import fn org.mockito.Mockito.`when` ``. Backticks work wherever a name
stands, so a class can also implement a Java method named `when` with `` fn `when`() ``. They quote only `fn`, `val`,
`var`, `is`, `when`, `sealed` and `attempt`; any other name is written as it is, and a word that Java reserves too,
such as `if`, cannot be a name. The same backticks name a parameter, `val`, `var` or `fn` of your own:
``fn delay(`attempt`: Int)``, which Java and Kotlin callers see as `attempt`.

### Doc comments

A doc comment, `/** ... */`, before a declaration becomes the Javadoc of its Java, which Java callers, IDE hovers and
tools such as Spring's configuration metadata processor read. A data class documents its fields with `@param` in the
record's Javadoc, so a comment before a field is enough. Text is carried as written; Javadoc tags such as `@param` and
`{@link}` keep their meaning. The compiler documents what it adds: each wither, each compact constructor and, in a
generic data class with a doc comment, each type parameter the comment leaves out, so `javadoc -Xdoclint:all` finds
nothing missing in the generated members.

### Varargs and spread

The last parameter of a function, method or constructor may take any number of values: `fn join(separator: String,
vararg parts: String) -> String = String.join(separator, parts)`. Callers write `join("-", "a", "b")` or `join("-")`,
and Java callers write the same or pass a `String[]`. Java sees the parameter under its own name, `String... parts`,
so `@param parts` documents it. In the body `parts` is a `List<String>`, a copy that cannot be changed. To pass the elements of a list, write `join("-", *parts)`. The same `*` passes a list to the varargs of a
Java method: `String.format("%s-%s", *values)`.

Common errors:

- A list given without `*` is an error where the values cannot be lists.
- A lone `null` is an error, since Java would take it as the whole array; `vararg xs: String?` takes null values.
- Only one parameter, the last, can be `vararg`; class parameters, data class fields and lambda parameters cannot. A
  class takes values one by one with `constructor(vararg names: String) = this(names)`.

Edge cases: `vararg xs: Int` is Java's `int...`. For `*`, the method must be known: the receiver's type is written, it
is created by a constructor, or it is the result of a function with a written result type or of a Java method whose
overloads agree on it. A `vararg` of a type variable gets `@SafeVarargs`, so Java callers get no unchecked warning,
except in an interface, where Java does not allow it on methods a class can override.

### Arrays and buffers

Axolotl has lists, not arrays. Where a Java method takes an array of objects, pass a list:
`CompletableFuture.allOf(futures)`, `Map.ofEntries(entries)` and `Path.of("a", parts)` get an array of the list, which
keeps its type arguments; a `List.of(...)` written in the call works too, and `List.of(Dot(1), Box(2))` of classes of
the build that share one interface is a list of that interface.

For input and output buffers, `ByteArray(n)` and `CharArray(n)` create Java's `byte[]` and `char[]`, which are also
the type names: `fn copy(input: InputStream, buffer: ByteArray)`. Pass them to Java (`read`, `write`,
`String(buf, 0, n, UTF_8)`, `ByteBuffer.wrap(buf)`), read `.length`, or go over them with `for (b in buf)`. Their
elements are read and written by Java code: `CharBuffer.wrap(row).put(2, '#')` writes an element through to the
array, `CharBuffer.wrap(row).get(2)` reads one (`ByteBuffer` for a `ByteArray`).

An algorithm that needs a fixed-size table of numbers, Java's `int[]` or `long[]`, uses `java.nio.IntBuffer` or
`LongBuffer`: `val v = IntBuffer.allocate(2 * max + 1)`, then `v.get(k)` and `v.put(k, x)`. A table of objects is a
list of the size it needs: `ArrayList<PathNode?>(Collections.nCopies(size, null))`, read with `get(i)` and written with
`set(i, node)`.

Common errors: `List.of(Dot(1), Box(2))` kept in a `val` without a type has a type only Java knows; write it:
`val shapes: List<Shape> = ...`. A method that also takes a collection there (`ProcessBuilder(list)`,
`String.join(",", list)`), or a varargs parameter of `Object` that the list is one value of
(`String.format("%s", list)`), gets the list; to pass its elements, write `*values`:
`MessageFormat.format("{0}-{1}", *values)`. The compiler warns about a list given alone to such a parameter.

Edge case: the list becomes an array when every overload of the method with that many arguments that can take a list
there takes an array of a class, and the code tells that the value is a collection (a written or inferred type, or a
`val` set from `List.of`, a new collection or a pipe).

### Type tokens

Jackson's `TypeReference` and Spring's `ParameterizedTypeReference` read the type from an anonymous subclass: write
`ObjectMapper().readValue(json, TypeReference<List<Book>>() {})` or
`retrieve().body(ParameterizedTypeReference<List<Book>>() {})`. The braces stay empty; for members, declare a class.

### What Java callers see

A library written in Axolotl gives Java the shape of Axolotl: final classes, lists instead of arrays, `Result`
instead of checked exceptions, `Character` for a character, and public or private members only. [Publishing a library](library.md) shows
the shapes and lists which changes of a later version keep compiled callers working. Where Java
callers need more, such as `String[]` results or a `throws` clause, add a Java interface to the module
whose default methods adapt the Axolotl class, and let the class implement it:

```java
public interface CommandLineApi {
    List<String> argList();

    default String[] getArgs() {
        return argList().toArray(String[]::new);
    }
}
```

## Frameworks

Spring, Micronaut, JPA, Jackson, Bean Validation, picocli, Mockito and JUnit need a few rules of their own: which
classes stay open for proxies, where annotations of class parameters go, fields that frameworks set, transactions with
`Result` and the libraries strict null mode trusts. They are described in [Frameworks](frameworks.md).
