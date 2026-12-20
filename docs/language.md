# The Axolotl language

Axolotl translates to readable Java 21. Every `.axl` file becomes one Java class; functions become
static methods. This page describes the language one construct at a time. It states the rules; the compiler's messages
explain the errors (see [Error codes](errors.md)).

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
too. `p.name` reads a data class field or an interface `val` wherever the compiler knows the type of `p`, also when only
Java tells it, as for a lambda parameter of a Java method, and through a sub-interface that inherits the `val`; a record of a library that the file does not import, read through such a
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
val retries: Int = 10             // with a written type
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
Such a type can also be written with its file's class, `fn area(c: Shapes.Circle)`: it is the same type as
`Circle`, in the package and through imports.

A `private` declaration stays in its file and is not part of the Java API. In the file of an interface, the public
types and functions are members of the interface and the private types are kept beside it, since an interface's members
are all public; each side uses the private members of its own types, and using those of the other side is an error
that says to write the member without `private`. The type of a top-level `val` may be left out. Literals, constructor
calls and functions of the same file are typed directly; anything else (a Java method, a function of another `.axl`
file) is typed by javac from a draft translation of the module. When no type can be found, AXL009 asks for one.

A name is looked up in the file's own declarations first, then its imports, then the other files of the package; a type
of the package hides one of `java.lang` of the same name. A type or value that two files of the package declare needs an
import that says which one is meant; functions of one name in several files are overloads. A method or function named
`println`, `print` or `readLine` in scope (of the class, inherited from a Java class, of the file, of another file of
the package or imported with `import fn`) takes precedence over the built-in one. For a top-level Java name, put the
type in a file of its own name; the other types of a file are nested in its class (see
[the expansion table](expansion.md)).

## Functions

`fn name(parameters) -> Result = expression` has an expression body; `fn name(parameters) -> Result { ... }` a block
body that returns with `return`. Without `-> Result` a function returns nothing (Java's `void`). Parameters are
written `name: Type`, cannot be assigned (copy one into a `var` to change it) and have no default values (write an
overload). Calls of generic functions need no type arguments: `largest(numbers)`.

Qualified calls can supply method type arguments: `Collections.emptyList<String>()`,
`reader.convert<Result<Item, String>>()` or `FileName.identity<String?>(value)`.
They become Java's `Collections.<String>emptyList()` and corresponding receiver
calls. Explicit arguments take precedence over inference, including in chains
and safe calls such as `reader?.convert<Item>(source)`. `Int` is boxed in a type
argument, and nested types and nullable arguments keep their qualifiers.

Keep `<` on the method name's line and `(` on the closing `>`'s line; the type list
itself may span lines. Supply a nonempty list; a top-level `*` is not a method
argument, though nested `Class<*>` is allowed. Use a qualified call for explicit
arguments; `identity<String>(value)` is not supported. Names starting with an
uppercase letter retain constructor syntax. Method references and pipe stages
still infer their method arguments. Java checks the selected method's arguments
and bounds. Closed method arguments also constrain nullness without allowing
borrowed mutable containers to change nested qualifiers. Known root nullability
is checked even when a witness contains a wildcard; independently concrete
arguments of a mixed list are still checked. Deeper contracts involving an open
type variable, wildcard or raw type retain the existing checking path and do not
replace observed nullability with a fixed non-null result. When a property needs
nested nullable qualifiers that Java's inferred
type omits, write the property type, for example
`val items: List<String?> = factory.make<String?>()`.

Values and functions may share a name: `add(x)` always calls the function or method `add`, also where a local
`add` is in scope, because Axolotl never calls a value with `(...)`.

An argument may carry the name of its parameter, `Order(id = "1", customer = c)`. Labels keep the order of the
parameters, with no reordering, skipping or defaults, and may be left out on any argument. They are checked
against the functions, constructors, withers and methods declared in `.axl` files of the build; a label on a call
of a Java method or constructor is an error. Enum constants, `this(...)`, superclass arguments and pipe stages take none.

Labels do not select an overload. Java chooses by the argument types. If two
Axolotl declarations take the same number of arguments and name their
parameters differently, use the names of the declaration that will run.
For example, given `charge(tax: Int, net: Int, currency: String)` and
`charge(net: Int, tax: Int, currency: Currency)`, a string currency calls
the first function. Write `charge(tax = 20, net = 100, currency = "EUR")`.
Swapping just the labels would send 20 to `tax` all the same and is an error.

The last parameter may take any number of values, `vararg` (see [Varargs and spread](#varargs-and-spread)).

## Values and types

- `val x = e` declares a final local; `var x = e` a mutable one. A type is optional, except when the
  value is `null` or a lambda: `val x: String? = null`. A `var` without a type has the type of its
  first value, so `var s = "x"` cannot take null later; write `var s: String? = "x"` for that.
- `x = e`, `x += e`, `-=`, `*=`, `/=`, `%=` assign to a `var` (or to a Java field).
  A field assignment evaluates its receiver once, before the right side.
  In `balance += try deposit() + balance` the left operand keeps the original balance.
  The second read sees any change made by `deposit`. If `try` returns an error
  or the calculation throws, the assignment leaves those changes in place.
- Local names cannot shadow other local names.

`Int`, `Long`, `Boolean`, `Float`, `Double` are Java's primitives; inside generics and when nullable they are
the wrapper classes. Text in double quotes is a `String`. Every other name is a Java type: `String`, `List<Int>`,
`java.util.Map<String, Int>`. `T?` allows `null`; `T` does not (see [Null safety](#null-safety)). `Class<*>` and
`List<*>` take any type argument, null included; a value read through `*` is `Object?`, unless the type parameter has
a non-null bound (`T : Object`).

### Numbers and characters

An `Int` fits a `Long` and a `Double` as it is (`val l: Long = n`), but not inside a generic type, where it is a boxed
`Integer`: `map.merge(k, Long.valueOf(n), Long::sum)` on a `HashMap<String, Long>`.

When overloads take different numeric types, Java chooses the overload for `7` as an `Int`. For example,
given `value(x: Int)` and `value(x: Float)`, `value(16_777_217)` calls the `Int` overload in either declaration
order. To pass a different type, write `7L`, `7f` or `7.0`.

For a call by simple name to a function of the same file, an integer literal can take the type of its parameter
when the overloads that can take a number there agree. For example, `f(7)` works for `fn f(x: Long?)` even
alongside `fn f(x: String)`. With both `Long?` and `Double?`, write `f(7L)` or `f(7.0)`. Neither box accepts
an `Int` in Java.

For this conversion the compiler checks each argument separately against overloads that take that many
arguments. It does not rule out an overload based on the other arguments. Given `save(id: Long?, text: String)`
and `save(id: Int, active: Boolean)`, write `save(7L, "ok")` to select the first.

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

fn largest<T : Comparable<T>>(xs: List<T>) -> T? {
    var best: T? = null
    for (x in xs) {
        if (best == null || x.compareTo(best) > 0) {
            best = x
        }
    }
    return best
}
```

The arguments of `Pair("age", 41)` tell the compiler the two types. A variable or
return type can also supply them. For example, `val params: List<Object> = ArrayList()`
creates a list that can hold a name and a number. Use `List<Object?>` if a parameter
can be null. The declaration `val xs = ArrayList()` leaves the element type open.
Write `val xs: List<String> = ArrayList()` or `val xs = ArrayList<String>()`.

`Pair<>(...)` still works but is deprecated and goes in 0.5. `axl fix` rewrites it.
`T : Object` takes every type without null, and `T : Comparable<T>` takes types with
an order. A type argument outside the bound, such as `Sorted<Object>`, is an error.

`T` on its own stands for any type, nullable ones included, so `Pair<String, Int?>` is allowed and a `T` value may
be null inside the declaration: it is used like a `String?`, with `?.`, `?:` or a null check. `x.toString()` on it
is an error, also as a lambda parameter of type `T` (`{ a, b -> a.equals(b) }` for a `BiPredicate<T, T>`) or the
receiver of a method reference (`Object::equals`); `a == b` takes null. Write `T : Object` on the
declaration when the values are never null. Passing a value of an unbounded `T` to a Java parameter also needs
`T : Object` or a null check. A value of `T` can always be passed on where `T` itself is expected, such as returned
from a `Supplier<T>` lambda or wrapped in `Ok(x)` for a `Result<T, E>`; only uses that need a value that is not null,
such as a call on it or a parameter of type `Object`, need a check or `T : Object`.

When one type parameter bounds another, each has its own nullability.
In `fn code<Id, Key : Id>(key: Key) -> Int = key.hashCode()`, `Id` can be
`String?` and `Key` can be `String`. The key cannot be null. Writing
`<Key : Id, Id>` has the same effect. Use `Key : Id?` if `Key` itself can
be nullable, or `key: Key?` if only this parameter accepts null.

The functions of a file whose type has parameters are static and cannot use them; they take their own. Axolotl has no
bounded wildcards (`? extends T`, `? super T`). A parameter that takes a list of numbers is `List<Number>`, or generic,
`fn sum<T : Number>(xs: List<T>)`; a type argument that is not known is `*`.

## Statements and loops

- `if (c) { ... } else if (d) { ... } else { ... }`, `while (c) { ... }`, `return e`. A `while` or `for` body always
  has braces, like an `if` statement.
- `for (x in xs) { ... }` goes over a `List`, a `Set`, any `Iterable` or an array. `x` is a `val`.
- `for (i in 0 until n) { ... }` counts from 0 to n - 1, `for (i in 1..n)` from 1 to n and `for (i in n downTo 0)`
  down to 0, each with an optional `step k`, such as `for (k in -d..d step 2)`. `downTo` and `step` are deprecated:
  the warning shows a counting loop for simple literal bounds and steps. For other headers it explains
  [how to migrate the loop](fix.md) while reading the bounds and step just once. Both words will be removed in a later version.
- `break` leaves the loop around it and `continue` goes on with its next round, also from inside a `when` in the
  loop; they have no labels.
- Statements end at the end of a line or at `;`. Two statements on one line need a `;` between them.
- A line starting with `(`, `+` or `-` starts a new statement; break long lines after an operator or before `.`,
  `?.`, `?:` and `|>`.

In a counting loop, bounds and step are `Int` or `Long`, also where only javac knows their type, such as a
chain of Java calls, and the variable is a `val` of their type, a `Long` if one of them is. They are read once, before
the loop. A step that is not positive throws `IllegalArgumentException`, and an end at the limit of the type stops
there. These forms exist only in the header of a `for`: Axolotl has no range values, and `until`, `downTo` and `step`
are names elsewhere.

Hexadecimal bounds and steps have the signed value the literal has in Java. For example, `0xFFFFFFFF`
is the `Int` value −1, even in a loop with a `Long` counter, while `0xFFFFFFFFL` is the `Long` value 4294967295.

## Expressions

Calls, member access, `+ - * / %`, comparisons, `== !=`, `&& || !`, string concatenation with `+` (there are no
string templates, text blocks or bit operators; a `$` in a string is text, and only `$name` of a value in scope
gets a warning), lambdas, method references `String::length` and class literals `String.class`
work as in Java (`Int.class` is `Integer.class`, the class a Java API such as Jackson wants). A call of a capitalized name creates an object, unless the class or a supertype has a method of that name and no
type has it (`this.Name(...)` always calls the method): `StringBuilder("x")`,
`ArrayList<String>()`, also when it is qualified by a package: `java.sql.Timestamp(1L)`. Names use the letters A to Z
and a to z, digits and `_`.

`==` and `!=` compare values, as in Kotlin: `name == "exit"`, `a == b` on data classes and lists, `m.get("a") == 1`.
They call `equals`, null-safe, except on numbers, booleans and characters that cannot be null, enum constants and
`null`, which Java's `==` compares already. When both operands are known to be `Double` or both `Float`, with or
without `?`, `NaN` differs from itself and `0.0` equals `-0.0`. The compiler reads the types of public Java fields
declared directly on a known class, such as `Double.NaN`. For an inherited field or a field declared with a
type parameter, assign the value to a typed local first to make the comparison numeric.
The type of a single expression in `map` can also tell a later stage how to compare values.
For a `Double?` field, `sales |> map { it.discount } |> filter { it == 0.0 }` keeps both signs of zero.
If the input type is unknown, for example after `flatMap`, write it in the mapper
as `map { sale: Sale -> sale.discount }` or in the filter as `filter { d: Double? -> d == 0.0 }`.
Two nulls are equal. A value typed as `Object` still uses `equals`. A plain number next to a `Long?`, `Float?`
or `Double?` takes its type (`l == 3`). `===` and `!==` test
whether two references are the same object, which sentinels need; in `fn equals` write `this === other`, since
`this == other` would call `equals` again.

Values that can never be equal, such as a `String` and a number, or two arrays, are an error. So is `==` where the
compiler knows the type of neither side, such as a lambda parameter whose receiver's type the code does not tell; write
the type there, `{ u: String -> ... }`.

A generic class takes its type arguments from its arguments or the type it is stored as, `ArrayList(xs)`, or needs them
written, `ArrayList<String>()`. `+` joins text, so a list on its left is an error, and `?:` binds looser than `+` (see
[Null safety](#null-safety)).

## Lambdas

Lambdas are written in braces: `{ x -> x + 1 }`, `{ a, b -> a.compareTo(b) }`. Without an arrow,
`it` is the parameter if the body uses it: `{ it > 0 }`; `{ -> run() }` takes no parameters. A lambda of one
expression gives that expression's value; a lambda with several statements gives its value with `return`:
`{ s -> val t = s.trim(); return t.length() }`. A lambda parameter takes its type from the call; for a method of a Java class it is the parameter type of the
functional interface there, with the type arguments of the receiver when the code tells its type:
`users.stream().anyMatch({ u -> u.name == "x" })`, `map.forEach({ k, v -> ... })`. A static method that infers the type,
`Comparator.comparing({ p -> p.city() })`, still needs `{ p: Person -> ... }` or a method reference. A lambda can be the
value of an Axolotl interface with one abstract method too: `val digit: Parser<Int> = { input, pos -> ... }` for
`interface Parser<T> { fn parse(input: String, pos: Int) -> T? }`. A lambda passed to a function, method or constructor
written in Axolotl, or stored where a type says it, takes its parameter types from there as well: `fn satisfy(test:
Predicate<Character>)` types `x` in `satisfy({ x -> x == c })` as a `Character`, and so do `Function<T, U>` with the type
arguments of the receiver or of the other arguments and an interface with one method without a body. A type parameter
that nothing tells leaves the parameter untyped. `_` names a parameter that the body does not read,
`groups.forEach({ _, v -> println(v) })`; a lambda may have several, and reading `_` is an error.

`try` in a lambda returns the `Err` from the lambda. It is allowed where the lambda's own result is a `Result`, as the
type it is passed to in Axolotl code or stored as tells: `val f: Function<Int, Result<Int, String>> = { n -> val h = try
half(n); return half(h) }`. Explicit method arguments can also establish this context:

```axl
fn half(n: Int) -> Result<Int, String> = if (n % 2 == 0) Ok(n / 2) else Err("odd")

val parsed = CompletableFuture.completedFuture<Int>(8)
    .thenApply<Result<Int, String>>({ n ->
        val h = try half(n)
        return half(h)
    })
```

For a Java method the callback must return a method type variable directly, fixed
by a written non-null `Result` argument. Public non-vararg methods and inherited
functional interfaces are recognized; matching overloads must all agree. A
nullable callback result, an unknown result or a callback returning a wrapper
such as `CompletionStage<Result<...>>` keeps the previous restriction. In
particular, `thenCompose<Result<...>>` does not make its lambda return `Result`.
Annotations on inherited functional-interface supertypes are preserved from Java
sources and JARs. Any nullable result projection keeps the context restricted;
conflicting Nullable/NonNull projections do not authorize `try`.
The `Err` leaves the callback only; it does not complete the future exceptionally.
For contexts the compiler cannot establish, store the callback with a written
functional type, use a function returning `Result`, or use `|> mapResult`.

A lambda cannot use a `var` that changes, also not inside a `?:`, `?.` or `attempt` in it; copy the `var` to a `val`
first. Where Java cannot tell a parameter's type, as in `Comparator.comparing({ p -> p.city() }).thenComparing(...)`,
write the type, `{ p: Person -> p.city() }`, or use a method reference, `Person::city`. A lambda can throw a checked
exception only where its Java interface declares it (see [Checked exceptions](#checked-exceptions)).

Inside a lambda that has `it`, a nested lambda without an arrow takes no parameter of its own and reads the outer
`it`, which suits a `Supplier` or `Runnable`: `xs |> map { cached.orElseGet({ it * 10 }) }`. A nested lambda that
needs a parameter names it; for a nested pipe stage that is required: `rows |> map { row -> row |> filter { it > 4 } |> count }`.
A nested lambda with an arrow may read the outer `it`: `rows |> map { it |> filter { x -> x > it.size() } |> count }`.

A `when` or an `if` alone in a lambda gives its value. When each branch of such a `when` or `if` ends
with a call, it is the lambda's statement, as `forEach` needs, except in a pipe stage that gives a value such as `map`;
write `return when ...` to return the value of the calls. An `attempt` alone in a lambda,
`{ -> attempt Thread.sleep(1L) else e -> println(e) }`, is the lambda's statement too, with the same exception. A lambda written as a branch of an `if` value needs parentheses: `if (c) ({ -> 1 }) else other`.

## Null safety

`T?` allows `null`; `T` does not. Nullness is checked at compile time by NullAway in JSpecify mode and by Axolotl's
own checks.

```axl
fn greet(name: String?) -> String = "Hello, " + (name?.trim() ?: "stranger")
```

- `a?.m()` calls `m` only when `a` is not null; otherwise the whole rest of the chain is skipped and
  the value is `null`. As a statement, `listener?.onEvent(e)` works with void methods, and so does a lambda that is only
  such a call, `{ e -> listener?.onEvent(e) }` for a `Consumer`.
- `a ?: b` is `a` unless it is null, then `b`; `b` is evaluated only when needed. `?:` binds looser than `+`, so inside
  text it is written in parentheses, as above. `?: throw NotFound(id)` throws instead;
  `return`, `break` and `continue` cannot be the fallback of `?:`, so keep the value in a `val` and check it.
  An integer literal fallback can widen to the type of the value on the left. For example, if a Java
  method `Box.read(key, parse)` returns the result of `parse` or null when a key is missing,
  `Box.read(key, { s -> Long.parseLong(s) }) ?: -1` gives a `Long`. A parsing exception still propagates.
- `a!!` is `a` when it is not null and throws `NullPointerException` otherwise, at the `!!`.
- After `if (x != null)`, an early `return`, inside `&&`/`||`, or after `x!!` (also later in the same expression:
  `r!!.statusCode() + " " + r.body()`), a local, a parameter (also of a lambda) or a `val`
  property (also `a.b` when each step is a `val` or a data class field and the local `a` is not assigned again) is
  known to be non-null.
- After `while (x == null) { x = read() }`, a local `x` is known to be non-null. If a `break` can leave the
  loop with `x` still null, check it again afterwards. An assignment before `continue` reaches the next test
  and possibly the next iteration. A `for` over a collection or a range with unknown bounds can run zero times.
- A local written with a type without `?` cannot hold a value that may be null, and a lambda passed
  to Java cannot return null where the interface's result type has no `?`: `Supplier<String>` must
  not return null, `Supplier<String?>` may.
- Java generic supertypes retain their declared nullability when a value is passed or stored as
  a supertype. For example, a Java `Maybe<T> extends Supplier<@Nullable T>` cannot supply
  `Supplier<String>`, even when its own argument is `String`. Nullable branches in a diamond
  are checked in either declaration order. A non-null projection changes only its replacement
  root; nullable elements of a nested container still require nullable element types.
- Java method results retain nested type-use annotations from JARs as well as source.
  A `List<List<@Nullable String>>` result requires nullable inner elements at an explicit
  target, including when reached through a generic or inherited method. Results containing
  functional interfaces use the separate callback contract analysis. `@NonNull T`
  projects a non-null replacement root while preserving qualifiers inside T.
- Reassigning an inferred `var` keeps the input-nullability contract of any concrete
  callbacks in its first value, including callbacks inside containers or returned by callbacks.
  This applies in either direction: a later assignment cannot change which inputs may be null.
  Frozen input contracts also retain a Java method variable's single explicit bound when
  known invocation layouts close its variables, through stable aliases and root assertions. Conditional writes check each possible value
  before joining input permissions; identity assignments retain their contract. Same-input
  callbacks may be reassigned. Ordinary value nullability and callback result
  nullability still follow the values assigned; the default Java checker also enforces its
  existing generic assignment rules.
- Conditional values compare concrete nested callback input contracts across branches before
  combining nullability. This includes callbacks inside containers or arrays and callbacks
  returned by callbacks. Direct values and stable inferred aliases participate; mutable alias
  recovery and unresolved generic bounds keep their existing checks. For conditional comparison,
  an otherwise unbound Java method variable can contribute its single explicit bound once
  known argument, receiver and result layouts close its variables. Qualifiers come from the
  original annotated bound; an upper wildcard's permission is not a required nullable input.
  Unresolved, cyclic, multiple and unsupported bounds remain conservative. This does not broaden ordinary binary result or mutable-alias recovery.
  Lambda and method-reference parameter inference keeps its contextual rules.
- Conditional branch qualifiers follow their actual generic supertype positions before they
  combine, recursively through nested arguments and array components. An unused nullable
  parameter of a subtype cannot change the selected container's element contract. Each bound of
  an intersection keeps its own generic argument shapes, so unrelated interfaces cannot borrow
  one another's nullable payloads or callback permissions. Inferred assignments and generic
  bindings align values to these views before merging. Unsupported projections involving such
  shapes are rejected. Other unresolved layouts retain the existing analysis path; the
  supplemental checker with `--no-null-checks` remains incomplete.
- A null check on a chain of `val` properties applies to that path from the same object.
  After checking `a.label.text != null`, you can use `a.label.text` as a string if `a` stays
  the same. The check says nothing about `b.label.text`. After two branches join, both
  must have established that the same path is non-null for the check to carry over.
- A value that may be null cannot be joined into a string with `+` or `+=`, which would write `null`; a value of a type
  parameter `T` is shown as it is. A `var` property or the result of a call such as `m.get(k)` is not narrowed by a
  check, since it may change in between: copy it to a local `val` first.
- `Map.get` and the JDK methods that return null when there is no value or in normal use, such as `Queue.poll`,
  `System.getenv` and `BufferedReader.readLine`, are nullable in both modes, and a top-level `val` inferred from one of
  them is nullable. The JDK methods that throw on null, such as `"abc".contains(x)`, do not take a value that may be
  null. [The null-safety reference](null-safety.md#jdk-methods-that-may-return-null) lists
  [both](null-safety.md#jdk-methods-that-throw-on-null).

### Type arguments and method references

`?` in a type argument counts too: `get` on a `List<String?>` returns `String?`, the `it` of a pipe
over it may be null, `sorted` needs elements that are not null, and `|> first` gives `null` for a
null element as for an empty pipe. `add` on an `ArrayList<String>` does not accept null, and
`addAll`, `Collections.addAll` and `ArrayList<String>(xs)` do not take elements that may be null. This
follows nested type arguments (`Map<String, List<String?>>`), copies such as `ArrayList(xs)` and
`collect(Collectors.toList())`, and fields of Java generic classes. `xs |> filter { it != null }`
drops the `?`: its value fits a `List<String>`. `val xs = rows |> map { it.get("a") }` is a
`List<String?>` when `get` may give null.

A method reference is checked like the lambda it stands for: `xs.forEach(Main::print)` on a
`List<String?>` needs a `print` that accepts null, and so do `P::new` and `ys::add` on an
`ArrayList<String>`.

### Java code without nullness annotations

A value returned by Java code without JSpecify (or `@NonNull`/`@Nullable`) annotations is treated as `T?` (strict
null mode, the default), unless strict mode trusts it (see below):

<!-- axl: error AXL104 -->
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
parameter, a result type) gets the type's arguments. A lambda parameter is not null when the interface's method says so
or the method that receives the lambda is `@NullMarked` or trusted, and then takes its type argument (the cases are in
[the null-safety reference](null-safety.md#what-strict-mode-trusts)). A method
reference passed to untrusted code must accept null: not `Main::print` with a parameter without
`?`, `String::length` or `ys::add` on an `ArrayList<String>`.

Strict mode trusts constants, the Axolotl runtime, the build's own Java, code in a `@NullMarked` scope (not a class or
method marked `@NullUnmarked` inside it), the JDK methods whose specification never returns null, fluent methods, a few
libraries, and what the build trusts with `--trust <package>` or `trustedPackages` (a package and its subpackages, a
class and its nested classes, or `Class.member`; `@Nullable` still wins). What a JDK class gives out of a type argument
written in Axolotl without `?`, such as `get` on an `ArrayList<String>`, and the stream operations that pipes expand to
are trusted too. [The null-safety reference](null-safety.md#what-strict-mode-trusts) has the whole list.

Strict mode can be turned off for a build, a source set or a command: `axl { strictNull = false }` in Gradle,
`-Daxl.strictNull=false` in Maven, `axl build --no-strict-null`, `"strictNull": false` in `axl.json`. Values from Java
code without annotations are then trusted to be non-null, as NullAway does, except the JDK methods documented to return
null, which are nullable in both modes. It suits code that leans on unannotated Java of other teams, on Kotlin
libraries (whose nullness lives in metadata Axolotl does not read), or a project that moves over in steps.

The elements of a `List<String>` returned by unannotated Java code may be null, also after `!!`, and so may what
`get` of an unannotated generic Java class returns. Such a list cannot be stored where Axolotl writes
`List<String>` (a local, a parameter, a property, a top-level value, a result type, what a lambda kept in such a value
returns, `addAll` or `ArrayList<String>(...)`), also through `?:`, sorted or copied with `List.copyOf` until its
nulls are dropped with `|> filter { it != null }`. It can be stored as `List<String?>`, in either mode.

Such code says nothing about the nullness of its type arguments either. A class that implements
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

The constructor of a public data class also checks elements of `java.util.List`, `Set`, `SortedSet`, `NavigableSet`
and `Collection` fields and the keys and values of `java.util.Map` fields. It follows these types inside one another.
For a `Map<String, List<String>>` a null in the second position of the list for `south` gives
`parameter zones[south][1] of the Manifest constructor must not be null`. A collection used as a map key is
identified by its position in iteration order, as in `labels.keys[0][1]`.

Each `?` applies at its own level. A `List<List<String?>?>` can contain a null row and a null string in a row.
For a `List<List<String>?>`, the constructor checks every string in each row that is present. A star or an
unbounded type parameter permits null. The checks follow the declared types, so a collection stored as
`Object` gets no element check. Construction reads the checked contents once per occurrence. It leaves the
collections themselves alone, and later mutations can still introduce null. See
[Frameworks](frameworks.md#json-jackson-and-micronaut-serialization) for deserialization.

A body that begins by passing a parameter to a validator checks it itself, with the library's own
exception and message, and gets no generated check for it. A validator is a function whose parameter there takes null
and whose result is that type without `?`: `Objects.requireNonNull(p, "p is null")`, a function of the build such as
`fn nonNull<T : Object>(value: T?, name: String) -> T`, or a static Java method that returns the type of its first
parameter and does not declare that parameter non-null, such as Guava's `checkNotNull` or Commons' `Validate.notNull`.
The call counts in the first statements, also as the first call of an expression body,
`= nonNull(version, "version").length()`, or of a `val` or `return`; `println(p)`, a function that gives another type
and one that gives a default for null, such as `requireNonNullElse` or `nullToEmpty`, do not count. For a class, the
first properties check its parameters the same way for the constructor:
`class Str(private val text: String) { private val string: String = Objects.requireNonNull(text, "string is null") }`.

For an unqualified call the compiler cannot rely on an imported validator when two classes supply the same
name. Both `import fn` and `import val` become Java static imports and can bring in overloads. A local declaration
can also hide `requireNonNull`. The compiler keeps its parameter check when the imported name has several owners
or the enclosing type declares supertypes, since inherited methods can hide the import too. Qualify the call,
for example `java.util.Objects.requireNonNull(text, "missing text")`, to keep the validator's own message.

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

A list in parentheses written over several lines, such as the fields, parameters or arguments, may end with a comma;
on one line a comma before `)` is an error. Each field `x` has a wither, `withX(value)`, which returns a copy with that field changed:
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

A body reads the interface's values by name, which cannot be assigned, and calls its other methods; a `private fn` with a body is a helper that
only the interface sees. A class, data class or enum that implements the interface inherits such a method or writes
its own, and `super.suffix()` in its method calls the body of the interface, when only one of its interfaces has
one. `sealed` limits the implementations to the package, so that a `when` can cover them all (see
[Type tests and `when`](#type-tests-and-when)).

Each implementation writes the methods that have no body in the interface (`fn add(text: String) -> Int { ... }`),
with the same parameter types and a result type that fits: `String` where `String?` is required, never the other way, or a subtype of the required
result, `ClassName` where `TypeName` is required, as in Java.
A data class writes them in its body: `data class Money(val cents: Long) : Comparable<Money> { fn compareTo(o: Money) -> Int =
Long.compare(cents, o.cents) }`. A method without parameters may be given by a data class field of the same name and a
fitting type, as a record's accessor: `data class Insert(val lines: List<String>) : Delta` gives
`fn lines() -> List<String>`; a class's property is a field and gives no method, though a class `val` of the same name
and a fitting type gives an interface `val`.

A class may also have other methods of the same name with other parameter types, overloads, as in Java: only the
method whose parameter types match the interface's implements it. An interface may itself overload a method with as
many parameters when Java tells the types apart, `fn interpret(n: Int)` and `fn interpret(text: String) = ...`; two
methods whose types are the same once `?` and type arguments are left out are an error, as for constructors.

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

Every parameter of a class is a property and is written with `val` or `var`, also one forwarded to a superclass. A
class written in Axolotl cannot be extended, and a class cannot extend one (frameworks may subclass some classes; see
[Frameworks](frameworks.md#classes-that-frameworks-subclass)).

### Private parameters

`private` before a parameter keeps it inside the class and the other types of its file: `class Opt(val name: String?,
private val description: String?)` makes `description` a private field that the class's properties and methods read,
as the other types of the file may, and other code cannot see;
`private var` likewise. The fields of a data class stay public.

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
this(true, null) }`, `class Builder @Deprecated constructor()`. Only the code of the class and of the other types of its file, such as a builder declared next to it, can call a
private constructor.
Without a modifier or annotation the keyword is left out. Data classes and enums cannot do this: their constructors are a
record's and an enum's.

### Extending a Java class

A class may extend a Java class by calling its constructor after the colon: `class NotFound(val id:
String) : RuntimeException("not found: " + id)`, `class Worker : Thread("worker") { fn run() { ... } }`.
Its methods override the Java class's by name and parameter types, and interfaces follow after a comma. Java's `char`
is written `Character` there (`fn append(c: Character) -> Appendable` implements `Appendable.append(char)`), a Java
parameter `List<? extends X>` is written `List<X>` or `List<*>` and the generated Java keeps the wildcard, and the result
may be a subtype of the Java method's. A method that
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
`equals`), each checked the same way. Other code reads it through a method of the class (AXL100); in a
class that frameworks may proxy, `other.spec` is an error too, since the other object may be a proxy. It must be a `var`
with a written, non-nullable class type and no value: `Int`, `Long`, `Boolean`, `Double` and `Float` would read as 0 or
false before they are set, and a `T?` property needs no `late`. Top-level values, class parameters and data class
fields cannot be late, since they get their values when they are made. `late` is Axolotl's `lateinit` and a word only
before `var` in a class body.

## Enumerations

`enum Color { RED, GREEN, BLUE }` is a Java enum, nested like a data class: `Color.RED`,
`Color.values()`. Its constants may carry fields, declared after the name and given by each constant:
`enum Planet(val mass: Double, val radius: Double) { MERCURY(3.303e23, 2.4397e6), EARTH(5.976e24, 6.37814e6) }`,
read as `Planet.EARTH.mass`. Methods follow the constants, after an optional `;`, and read the fields by name; `this`
is the constant. After a colon an enum implements interfaces: `enum Predefined(val format: String) : Supplier<String>
{ DEFAULT(","), TDF("\t"); fn get() -> String = format }`.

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
names a subject that is not already a name). `this` is narrowed too: in `when (this) { is Circle -> radius }` or
`if (this is Circle) { return radius * radius }` the members of `Circle` are read by name. A branch is an expression or, after `->`, a block whose last
expression is the value. In a `when` statement a branch may also be a single statement without braces: `break`,
`continue`, `return` or `return value`, or an assignment (`2 -> continue`, `else -> n += x`). Branches with `is` must
cover a sealed interface or end with `else`; a
`when` over constants that gives a value needs an `else`, unless it names every constant of an enum.
Constants are literals, negative numbers or names of constants such as `Color.RED`. A `when` stands as a statement,
after `return`, as the body of a function, or gives a value wherever an expression stands: in a `val`, an argument, a
lambda, a branch of an `if`, a class property or a top-level value.

In `when (val item = read())`, the name `item` refers to the value of this
one call throughout the branches, including inside a nested `when (item)`.
A top-level value of the same name is visible again after the outer `when`.
If several interfaces have the same implementations, the branches must
cover the type of the subject. For example, if every `Shape` is a `Circle`
or a `Square`, those two branches cover `Shape` even if both classes also
implement an open interface. Switching on the open interface needs `else`.

A type test checks the class only: `is List<*>` is the same as `is List`, and other type arguments are an error. The
narrowed value is a `Class<*>` after `is Class` (a `List<*>` after `is List`), since the type arguments are not
checked at run time; it fits `Class<*>` but not `Class<String>`, so store it as `List<*>` and test its elements with
`is`.

A `Long`, `Double` or `Boolean` subject is compared branch by branch. A subject that may be null goes to `else`, or
to a `null ->` branch, which may also stand next to `is` branches. A branch may end with an `if` whose branches end with
the values: `else -> if (n < 0) { "negative" } else { "positive" }`. The sealed types and enums may be declared in the
build or come from the classpath. Exhaustiveness holds for the versions the build compiles against: a subtype or an
enum constant that a library adds later reaches the `when` only at run time, where Java throws `MatchException`.

A `when` compares its subject with constants or tests its type; other conditions are an `if` and `else if` chain,
which gives a value too: `if (n < 10) "small" else if (n < 100) "medium" else "large"`.

## `if` as a value and `throw`

`if (c) a else b` gives `a` or `b`; a branch may also hold the value alone in braces, `if (c) { a } else { b }`.
After `if`, a value whose type was tested is narrowed as in a statement.

```axl
fn sign(n: Int) -> String = if (n < 0) "negative" else if (n == 0) "zero" else "positive"
```

When both branches have the same written collection type, a second choice
between that value and an empty collection keeps the element type.

```axl
fn visible(show: Boolean, open: Boolean, pending: List<String>, done: List<String>) -> List<String> {
    val tasks = if (open) pending else done
    val chosen = if (show) tasks else List.of()
    return chosen
}
```

The first choice can also appear directly in the second one. The compiler
looks for matching types on parameters, explicitly typed locals or calls
to unambiguous, non-generic functions in the same file. The empty branch
can use `List.of()`, `Set.of()`, `Map.of()`, `Stream.of()`, `Stream.empty()`
or the corresponding `Collections.emptyList()`, `emptySet()` or `emptyMap()`.
For different element types or more complex expressions, write the type
of `chosen` explicitly.

`throw e` stands as a statement, as a branch of an `if` value (`if (n < 0) throw IllegalArgumentException() else n`)
or of a `when` value (`else -> throw IllegalStateException("x")`), or as the fallback of `?:`: `val user = users.get(id) ?: throw NotFound(id)` gives a `User` that is not null.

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
  `Result` with the same error type or a subtype of it, such as a class that implements the sealed interface the
  function returns; convert any other error first with `mapErr`: `try parse(s).mapErr({ code -> "error " + code })`.
- After `if (r is Err) { ...; return }` the `r` is an `Ok` and `r.value` (or `r.value()`) reads its value; after
  `if (r is Ok) { return }` it is an `Err` and `r.error` reads the error, as in the `else` branch of such an `if`.
  (`r` must be a `val` or a parameter.)
  The opposite case also follows short-circuit conditions: `r is Err || r.value < 0` reads the value only on `Ok`,
  and after `if (a is Err || b is Err) { return ... }` both values are readable. Negated tests such as `r !is Err`
  carry the same fact into the branch where they hold. A nullable `Result?` still needs a null check.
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

An `if` or `when` with an `Ok(...)` or `Err(...)` branch, also in an `else if` or a nested `if`, takes its type from
where it goes, a result type or a `val` with a type: `val r: Result<Int, String> = if (c) Ok(1) else Err("x")`. A `map`
stage whose lambda builds them takes the element type from `val rs: List<Result<Int, String>> = xs |> map { ... }`.
A helper that always throws, such as `Assertions.fail`, is not an exit: after it the compiler still wants a value
or a `return`. Write `throw AssertionError("...")` instead.

### Typed handlers and exits

`attempt X else e: IOException -> Y` catches only an `IOException`, as Java's `catch (IOException e)` does. `e` is
an `IOException` in the handler, and any other exception is thrown on as it would be without `attempt`, so a checked
one that the class does not take is an error: `val text = attempt Files.readString(p) else e: IOException -> throw
UncheckedIOException(e)`. The same holds for the handler and the exits of an `attempt` statement and for the `else` of
`use`. Without a class, the handler takes any `java.lang.Exception`. A typed handler catches its class also where the code does
not declare it, on a line of its own as in a value (see [Checked exceptions](#checked-exceptions)).

When `attempt` or `use` catches a `java.lang.InterruptedException` or a subclass, it restores the current
thread's interrupt flag before running the handler. This applies even if the handler throws another exception.
An interruption only in the cause or suppressed exceptions of the caught object does not set the flag.

The handler of an `attempt` statement may also leave the loop or the function: `attempt send(i) else e -> continue`,
`else e -> break`, `else e -> return -1`, `else return`. It is a `catch` in the generated `try`, so `break` and
`continue` need a loop around them and `return` needs a value when the function has a result; `e` is available in
the `return` value. These exits stand only on a line of its own, not in `val r = attempt ...`, and `break` and
`continue` not inside a lambda or a `when` that gives a value.

`try` binds like a unary operator and works anywhere in an expression:
`Ok(try a() + try b())`, `if (try ready()) { ... }`, `while (try more()) { ... }`.
Operands to its left are evaluated first, in order. `&&`, `||` and `?:` evaluate a `try` on their
right side only when they need it.

Narrowing after `is Err` and `is Ok` holds as well for a sealed interface of the build with two implementations:
after `if (o is None) { return }` an `Option<T>` is a `Some`, and `if (o is None) "none" else o.value()` reads the
value in its `else`.

### Checked exceptions

A call that can throw a checked exception goes inside an `attempt`, or in a `use`
whose `else` handles it; elsewhere it is an error. This holds for functions, methods and lambdas alike.

Five places may let a checked exception through, because a Java signature declares it:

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
  (also of an `import fn`), or of a local created by a constructor or static factory.
  For a call such as `first("abc", Main::letter)`, all static imports of `first` count, including an
  `import val` that also imports methods. Java methods with package access and `protected` methods
  participate when the caller is in the declaring package. A reference can also be one of the method's varargs.
  The string rules out an overload taking a number. When a name or
  call takes its place, the compiler allows only exceptions common to the remaining callback interfaces.
  Qualify the call as `Rows.first(text, Main::letter)` to select a single owner. A chain such as
  `jdbc.sql(...).query(Main::mapAuthor)` is not covered; use a lambda or an `attempt` there.

  When checking for calls, `input.read()` cannot call a two-argument `read(input, row)`. A
  `vararg` can take zero or more values, including a list after `*`. A built-in pipe stage
  such as `map` does not call a function of the same name. The check is conservative about
  receivers. A call of the same name that fits the parameter count can still rule out
  inferred exceptions. So can overloads with different numbers of parameters or two
  overloads on the same type that take the same number of arguments. Use an explicit
  `@Throws` on the intended overload in that case.
- A function, method or constructor annotated `@Throws(IOException.class)` (or `@Throws({ A.class, B.class })`,
  `axl.lang.Throws`, named as Kotlin's) declares those exceptions in its Java signature, so Java callers can catch them,
  and its body may call code that throws them without `attempt`. Axolotl callers use `attempt`, as for a Java method
  that declares them. A library marks the functions that throw on purpose this way.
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

Opening includes evaluating the arguments. In `use (val input = open(try path()))`, an exception
from `path()` reaches the same `else` as one from `open`. If `path()` returns an `Err`, `try` returns
it from the function without calling `open` or running the handler.

In a function returning a `Result`, the handler can also use `try` in an argument.
In `else e -> println(try report(e))`, an `Err` from `report` leaves the function before
`println` runs. On success the handler prints the value and execution continues after `use`.
If the resource opened, it has already been closed or its `close()` has thrown.

`use (hold(lock)) { ... }` holds a resource that the block does not read, such as a lock or a scope, in place of
Java's `finally`: `hold` is your own function that gives an `AutoCloseable`, such as `fn hold(lock: Lock) -> Locked {
lock.lock(); return Locked(lock) }` with `class Locked(private val lock: Lock) : AutoCloseable { fn close() {
lock.unlock() } }`; a constructor call works too. The resource is closed the same way, and the `else` works as with a
name.

A `use` takes one resource; a second one is a `use` inside the first, each with its own `else`:

```axl
fn copy(from: String, to: String) {
    use (val input = FileInputStream(from)) {
        use (val output = FileOutputStream(to)) {
            input.transferTo(output)
        } else e -> println("cannot write " + to + ": " + e)
    } else e -> println("cannot read " + from + ": " + e)
}
```

## Pipes

`|>` feeds a collection through Java stream operations:

<!-- axl: with numbers: List<Int>, names: List<String> -->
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

`sum` adds `Double` values from left to right in encounter order. For example,
`List.of(1.0e16, -1.0e16, 1.0).parallelStream() |> sum` gives `1.0`. Earlier
stages of a parallel stream can still run in parallel, so their side effects
can occur in any order. An unordered source supplies no fixed order.

`mapResult` takes one element at a time from its input. For example, when reading a file through
`lines |> filter { !it.isBlank() } |> mapResult { parse(it) }`, a parse error returns the first `Err`
without asking the iterator for another line. Enclose a file stream in [`use`](#resources-with-use)
to close it on both success and failure. Earlier operations can still buffer input. For example,
`sorted` needs all the elements before it can supply the first one. On JDK 21, one iterator request
can also cause `flatMap` to process a whole inner collection, including downstream operations such as
`map`. Each `mapResult` finishes before the next stage begins.

A mapper returning `Result<Int, String>` can fill a `List<Number>`. For example,
`val ids: List<Number> = rows |> mapResult { parseId(it) }` keeps the parsed integers
and passes on the first error. A non-null string can likewise go into a `List<String?>`.
The [nullability of nested type arguments](null-safety.md#successful-values-in-mapresult)
still matters, since the mapper can return a list shared with another caller.

Without an ending stage the result is an unmodifiable `List`. This includes a pipe whose last stage is `mapResult`.
The list keeps every successful value in order, including null when the element type allows it. Calling `add` or
`set` on the result throws `UnsupportedOperationException`. To change the list, make a copy with
`val xs: ArrayList<Int> = ArrayList(numbers |> map { it * 2 })`.
Other stream operations, such as `max` or `reduce`, are called on `xs.stream()` as in Java.

`filter { it is Circle }` keeps the circles and the elements after it are `Circle`s: `shapes |> filter { it is
Circle } |> map { it.radius }` is a `List<Double>`, and `filter { it is Circle }` alone is a `List<Circle>`.
`Ok`, `Err` and a generic data class keep the type arguments of the elements: `results |> filter { it is Ok }
|> map { it.value() }` on a `List<Result<Int, String>>` is a `List<Int>`.

A `map` that gives null builds a list whose elements may be null. Stored in a `val` without a written type
or in a list written with `?`, or followed by stages such as `count`, `first`, `filter` or another `map`, the
nulls are kept and checked where the elements are used (`sorted` without a comparator needs elements that are
not null). Where the list must hold non-null elements, such as `val xs: List<String> = ...` or a field, the
`map` is an error; `filter { it != null }` right after the `map` drops the nulls and gives a list without them.

A pipe stored in a typed `val` or returned from a function may give a supertype of what `map` gives:
`val shapes: List<Shape> = xs |> map { Dot(it) }`, when only `distinct`, `limit` or `skip` follow the `map`.
Passed straight as an argument it does not; store it in a typed `val` first. A pipe whose `map` may give null,
passed straight as an argument, even to a `List<String?>` parameter, is an error; store it in a `val` first.

`|>` also takes a `Stream` whose type the code tells (`Stream.of`, `xs.stream()`, `Files.lines(p)`,
`val s: Stream<String> = ...`) as it is. A stream of numbers, such as `IntStream.range(0, 4)` or
`Random().ints(...)`, goes through `|>` after `.boxed()`. The source of a pipe is a collection or a stream,
whatever its type is written as.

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

Use `{@code List<String>}` or `{@code a && b}` for inline code so `<` and `&` are escaped in the generated HTML.
The [language server](lsp.md#source-documentation-in-hovers) also shows source doc comments in hovers, including
parameter descriptions and declarations imported from other Axolotl files.
Unicode escape spellings such as `\u0041` and backslash runs in doc comments remain literal text. The Java generator
protects them from Java's Unicode preprocessing while preserving their appearance in Javadoc, including inside `{@code ...}`.

### Varargs and spread

The last parameter of a function, method or constructor may take any number of values: `fn join(separator: String,
vararg parts: String) -> String = String.join(separator, parts)`. Callers write `join("-", "a", "b")` or `join("-")`,
and Java callers write the same or pass a `String[]`. Java sees the parameter under its own name, `String... parts`,
so `@param parts` documents it. In the body `parts` is a `List<String>`, a copy that cannot be changed. To pass the elements of a list, write `join("-", *parts)`. The same `*` passes a list to the varargs of a
Java method: `String.format("%s-%s", *values)`.

Only the last parameter can be `vararg`; class parameters, data class fields and lambda parameters cannot. A class
takes values one by one with `constructor(vararg names: String) = this(names)`. `vararg xs: Int` is Java's `int...`,
and `vararg xs: String?` takes null values. For `*`, the method must be known: the receiver's type is written, it
is created by a constructor, or it is the result of a function with a written result type or of a Java method whose
overloads agree on it, and a method the class inherits from a Java type may be called bare or as `this.f(*xs)`.
Overloads may differ in the element type of the `vararg` (`String`, `Int`, `Long`), as Java's `String...`,
`int...` and `long...` do; `Int?` and `Long?` use `Integer...` and `Long...`. A Java caller that passes a null array,
`f((String[]) null)`, passes no values; a null
element of a `vararg` that is not `T?` fails on entry.

For example, if an Axolotl interface declares both `claim(name: String, vararg items: String?)` and
`claim(name: String, vararg items: Int?)`, then `claims.claim("ids", *ids)` uses the second method for a
`List<Int?>`. This works even for an empty list. The list's declared element type determines the choice
between these two overloads.

When Java methods have the same fixed parameters and differ only in the type of their varargs, the element
type of the list can select the overload. With `write(Object...)` and `write(String...)`, `write(*names)` uses
`String...` for a `List<String>`, even when the list is empty. A `List<Int>` selects `int...` in preference to
`Integer...`. A `List<Int?>` needs the boxed type. With `Object...` and `CharSequence...`, a list of strings
becomes a `CharSequence[]`, so the Java method can store a `StringBuilder` in the array.

The fixed parameters can also differ by numeric widening. Given `price(amount: Float, vararg tags: Object)`
and `price(amount: Int, vararg tags: String)`, `price(16_777_217, *names)` keeps the exact integer when
`names` is a `List<String>`. Both parameters favor the second overload. With `16_777_217L` only the
first overload accepts the amount, so the method gets an `Object[]` and the conversion to `Float` can
lose precision. The same rule applies to Java methods.

This choice requires a numeric literal or a name with a written primitive type at the differing positions,
a non-null list element type and varargs of reference types. A literal used as the only fixed argument
can widen to a primitive before Java considers boxing it.

The overloads can come from separate Axolotl files. For example, with `import fn app.Bulk.price` and
`import fn app.Exact.price` the example above keeps the integer in either import order. The compiler compares
fixed parameter types using each file's own imports, including inside type arguments. Two files may mean the
same type by `String` and `java.lang.String`, but different types by `Date`.

Java static imports also participate. For example, `import fn app.Words.select` can bring in a Java
`select(String...)` alongside an Axolotl `select(vararg words: Object)`. With `words: List<String>`,
`select(*words)` passes a `String[]` and calls the Java method. A static import of a field with
`import val` can bring in methods too. Local and inherited methods can hide these imports.
When an Axolotl overload with the same fixed parameters explicitly accepts null elements, the
compiler can keep that overload for a nullable list element type. A Java signature alone does
not tell the compiler which array elements admit null.

Give the list an explicit type if the compiler cannot infer it. The compiler may lack the element type for an
inherited method or a generic factory. The choice of array can still depend on the order of the methods when
fixed parameters differ in other ways, a type is unknown or erased, or several matches are equally specific.
For overloads with fixed parameters in separate files, a static import from an unknown owner can prevent
the comparison. A Java method that takes a plain array can also make a narrower array ambiguous.
Qualify the call or use a helper with a single signature to make the choice explicit.

### Arrays and buffers

Axolotl has lists, not arrays. Where a Java method takes an array of objects, pass a list (where overloads take
arrays of different classes, the one of the list's element type is chosen):
`CompletableFuture.allOf(futures)`, `Map.ofEntries(entries)` and `Path.of("a", parts)` get an array of the list, which
keeps its type arguments; a `List.of(...)` written in the call works too, and `List.of(Dot(1), Box(2))` of classes of
the build that share one interface is a list of that interface.

The class of an array of objects is `String.class.arrayType()`; there is no `String[].class`.

For input and output buffers, `ByteArray(n)` and `CharArray(n)` create Java's `byte[]` and `char[]`, which are also
the type names: `fn copy(input: InputStream, buffer: ByteArray)`. Pass them to Java (`read`, `write`,
`String(buf, 0, n, UTF_8)`, `ByteBuffer.wrap(buf)`), read `.length`, or go over them with `for (b in buf)`. Their
elements are read and written by Java code: `CharBuffer.wrap(row).put(2, '#')` writes an element through to the
array, `CharBuffer.wrap(row).get(2)` reads one (`ByteBuffer` for a `ByteArray`).

An algorithm that needs a fixed-size table of numbers, Java's `int[]` or `long[]`, uses `java.nio.IntBuffer` or
`LongBuffer`: `val v = IntBuffer.allocate(2 * max + 1)`, then `v.get(k)` and `v.put(k, x)`. A table of objects is a
list of the size it needs: `ArrayList<PathNode?>(Collections.nCopies(size, null))`, read with `get(i)` and written with
`set(i, node)`.

`List.of(Dot(1), Box(2))` kept in a `val` without a type has a type only Java knows; write it:
`val shapes: List<Shape> = ...`. A method that also takes a collection there (`ProcessBuilder(list)`,
`String.join(",", list)`), or a varargs parameter of `Object` that the list is one value of
(`String.format("%s", list)`), gets the list; to pass its elements, write `*values`:
`MessageFormat.format("{0}-{1}", *values)`. The list becomes an array when every overload of the method with that many
arguments that can take a list there takes an array of a class, and the code tells that the value is a collection (a
written or inferred type, or a `val` set from `List.of`, a new collection or a pipe).

### Type tokens

Jackson's `TypeReference` and Spring's `ParameterizedTypeReference` read the type from an anonymous subclass: write
`ObjectMapper().readValue(json, TypeReference<List<Book>>() {})` or
`retrieve().body(ParameterizedTypeReference<List<Book>>() {})`. The braces stay empty; for members, declare a class.

### What Java callers see

A library written in Axolotl gives Java the shape of Axolotl: final classes, lists instead of arrays, `Result`
instead of checked exceptions, `Character` for a character, and public or private members only. [Publishing a library](library.md) shows
the shapes and lists which changes of a later version keep compiled callers working. A `throws` clause comes
from `@Throws` (see [Checked exceptions](#checked-exceptions)). Where Java callers need more, such as `String[]`
results, add a Java interface to the module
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
