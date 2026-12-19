# Fixing code for a newer language

`axl fix` rewrites `.axl` files where the language has moved on. Run it on the source directories of a module, with the
classpath of the build (`-cp`, the compile classpath of the source set):

    axl fix src/main/axl src/test/axl -cp "$(cat classpath.txt)"
    axl fix --check src            # lists the files that would change, exits with 1 if there are any

A Gradle task prints the classpath of a source set:

```kotlin
tasks.register("printClasspath") {
    doLast { println(sourceSets["test"].compileClasspath.asPath) }
}
```

Without `-cp` the module is translated against the JDK only: rewrites that need the types of library classes, such as
a comparison of values a library returns, are left out, and the others are made.

What it rewrites:

| Before | After | Where |
|---|---|---|
| `a.equals(b)`, `!a.equals(b)` | `a == b`, `a != b` | where `==` keeps the same comparison |
| `Objects.equals(a, b)` | `a == b` | as above |
| `p.x()` | `p.x` | a data class field, an interface `val` or a component of a Java record of the module's sources or of a class its files import, that the compiler reads as a field there, and `value` and `error` of `Ok` and `Err` in every module |
| `for (i in a downTo b step s)` | the counting loop the warning shows | for simple decimal `Int` literals with a positive step, a distance and count that fit in `Int`, and a fresh counter name |
| `this == other` in `fn equals` | `this === other` | always: `==` there is an error |
| `Box<>(x)` | `Box(x)` | where the Java stays the same; not for an anonymous `Foo<>() {}` |

Like the [formatter](fmt.md), `axl fix` checks every file. It translates the module with the rewrites and compares the
Java with what the code generated before. A comparison must keep the same call. The compiler can qualify an imported
`Objects.equals` with `java.util.`. Where javac identifies a string or boxed primitive, the check also allows a switch
between `a.equals(b)` and `Objects.equals(a, b)` if the operands stay the same. For this check javac reads both the
translated and handwritten Java sources of the module. If a superclass is missing or javac reports an error, changes
that need this check are left out. For a counting loop the lines of the loop can change. If the rewrites of a file
do not hold together, or the code has errors, the file is left unchanged and `axl` says why. Comments and layout
stay. A call that is split over lines or has a comment inside is left alone. The same goes for the header of a counting loop.

When a bound or step can change, `axl fix` leaves the loop in place. The warning describes how to migrate it.
For example, if `for (i in items.size() downTo 1)` removes entries from a mutable list, take the size once before the loop.
The size is non-negative, so this count fits in an `Int`.

```axl
fn removeFromEnd(items: java.util.List<String>) {
    val size = items.size()
    for (j in 0 until size) {
        val i = size - j
        items.remove(i - 1)
    }
}
```

Read both bounds and the step in their original order. Preserve the check that a step is positive. For other bounds,
check the subtraction and the count for overflow, even when each bound fits. A counting `for` advances the counter
on `continue`.

A file whose `equals` compares `this` with `==` does not compile, so that rewrite is made without the check of the
Java; a file that still has errors afterwards is left unchanged.
This also covers `this` in parentheses on either side, such as `(this) == other` or `other != ((this))`;
the parentheses and any comments inside them stay in place.

What stays is listed with its reason in the terms of the code (`--explain` also lists calls of a method named like a field):

- `Objects.equals(a, b)` where `a == b` would call `a.equals(b)` on a user-defined type. The latter can select a
  different overload and calls `equals` even when both operands refer to the same object.
- a comparison where the compiler knows the type of neither side (such as the result of `Collections.unmodifiableList(xs)`),
  with an enum constant, with `null`, or of floating point numbers, where `==` would not be `equals`;
- `p.x()` where `x` is a method, or where the compiler does not read `p.x` as the field;
- `p.x()` of a record from a jar that no file imports.

Rewrites can make others possible, so `axl fix` repeats until nothing changes. It prints a line per changed file with
the count of each rewrite, and exits with 1 when a file is left unchanged because of errors or a failed check (or,
with `--check`, when files would change). The options of `axl check` that change the translation (`--no-strict-null`,
`--trust`, `--all-open`, ...) work here too.
