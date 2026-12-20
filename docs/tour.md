# A tour of Axolotl

This page shows the language in ten short steps, for a Java developer. Each step has one example and a link to
the chapter of [the language](language.md) that gives the details. Every example compiles; together they make one
program.

## Files and functions

```axl
package app

import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.util.List

fn twice(n: Int) -> Int = n * 2

fn main() {
    println(twice(21))
}
```

A file `app/Main.axl` becomes the Java class `app.Main`, and its functions become static methods. Every file starts
with its `package`; Java types are imported as in Java. A function has an
expression body after `=` or a block body in braces; without `-> Type` it returns nothing. `fn main()` is the entry
point. `println`, `print` and `readLine` need no import. See [Files](language.md#files-and-packages) and
[Functions](language.md#functions).

## Values and types

```axl
fn totals() {
    val limit = 10                      // a final local
    var total: Long = 0L                // a mutable one, with a written type
    total += limit
    val names: List<String> = List.of("ann", "bo")
    println(names.get(0) + " " + total)
}
```

`val` cannot be assigned again, `var` can. A type is optional where the value tells it. `Int`, `Long`, `Boolean`,
`Float` and `Double` are Java's primitives; every other type is a Java type, written as in Java. See
[Values and types](language.md#values-and-types).

## Null safety in five lines

```axl
fn greet(name: String?) -> String {
    val shown = name?.trim() ?: "stranger"
    if (name != null) { println(name.length()) }
    return "Hello, " + shown
}
```

`String` never holds null; `String?` may. `a?.m()` calls `m` only when `a` is not null, `a ?: b` gives `b` when `a`
is null, and `a!!` throws when it is. After `if (name != null)` the value is known to be there. The compiler checks
this at compile time, also for values that come from Java: a method without nullness annotations may give null until
checked, unless the compiler trusts it. See [Null safety](language.md#null-safety), and [Recipes](recipes.md) for
everyday tasks such as reading arguments, files and JSON.

## Data classes

```axl
data class Point(val x: Int, val y: Int)

fn moved(p: Point) -> Point = p.withX(p.x + 1)
```

A `data class` is a Java record: immutable, with `equals`, `hashCode` and `toString`; `==` compares values, as
`equals` does, and `===` tests for the same object. `Point(1, 2)` creates one,
`p.x` reads a field, and a wither per field returns a changed copy. Arguments of an Axolotl declaration may carry labels,
`Point(x = 1, y = 2)`, checked against the parameters in their order. See [Data classes](language.md#data-classes).

## Sealed interfaces and `when`

```axl
sealed interface Shape

data class Circle(val radius: Double) : Shape
data class Square(val side: Double) : Shape

fn area(shape: Shape) -> Double = when (shape) {
    is Circle -> 3.14 * shape.radius * shape.radius
    is Square -> shape.side * shape.side
}
```

`sealed` lists every implementation, so a `when` over them needs no `else`, and each branch reads the value as its
own type. `when` also chooses by constant, and `if (c) a else if (d) b else c`
gives a value too. See
[Sealed interfaces and `when`](language.md#type-tests-and-when).

## Classes and interfaces

```axl
interface Greeter {
    fn greet(name: String) -> String
    fn twice(name: String) -> String = greet(name) + " " + greet(name)
}

class Counter(val label: String) : Greeter {
    var count: Int = 0

    fn greet(name: String) -> String {
        count += 1
        return label + ", " + name
    }
}
```

A `class` has fields (its parameters and properties) and methods. An interface lists methods, and a method with a
body is a default. Classes cannot extend each other; they share behavior through interfaces. See
[Classes](language.md#classes) and [Interfaces](language.md#interfaces).

## `Result`, `attempt` and `try`

```axl
fn parsePort(text: String) -> Result<Int, String> =
    attempt Integer.parseInt(text.trim()) else "not a number: " + text

fn nextPort(text: String) -> Result<Int, String> {
    val port = try parsePort(text)      // on Err, return it
    return Ok(port + 1)
}
```

Errors are values: `Ok(value)` or `Err(error)`. `attempt` turns an exception into an `Err`, and `try` unwraps an
`Ok` or returns the `Err` from the function. A Java method that declares a checked exception is called inside
`attempt`. See [Errors as values](language.md#errors-as-values).

## Resources with `use`

```axl
fn firstLine(path: Path) -> Result<String, String> {
    use (val reader = Files.newBufferedReader(path)) {
        return Ok(reader.readLine() ?: "")
    } else e -> return Err("cannot read " + path + ": " + e)
}
```

`use` is Java's try-with-resources: the reader is closed after the block, also when it fails, and the `else`
handles what opening, reading or closing throws. See [Resources with `use`](language.md#resources-with-use).

## Lambdas and pipes

```axl
fn shout(names: List<String>) -> List<String> =
    names |> filter { !it.isBlank() } |> map { it.toUpperCase() } |> sorted
```

A lambda is written in braces, `{ x -> x + 1 }`, or with `it` for its one parameter. `|>` runs a collection
through stream operations and gives a `List` that cannot be changed; `flatMap`, `toSet`, `join`, `groupBy` and `sum`
cover the usual collecting steps. See [Lambdas](language.md#lambdas) and
[Pipes](language.md#pipes).

## Calling Java

```axl
fn weekday(year: Int, month: Int, day: Int) -> String {
    val builder = StringBuilder("it is a ")
    builder.append(LocalDate.of(year, month, day).getDayOfWeek())
    return builder.toString()
}
```

Java classes are imported and used as they are: a call of a capitalized name creates an object, without `new`.
Java code calls Axolotl the same way, as static methods and records. To use Spring, Micronaut, JPA or JUnit, read
[Frameworks](frameworks.md). See [Working with Java](language.md#working-with-java).

## Next

[The language](language.md) has one chapter per construct, [the expansion table](expansion.md) shows the Java each
one becomes, and [Getting started](getting-started.md) sets up a Gradle project.
