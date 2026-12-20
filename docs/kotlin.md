# Coming from Kotlin

Axolotl looks like Kotlin and compiles to readable Java. It keeps what makes Java code shorter and safer and leaves out
what makes a language larger: there are no extension functions, scope functions, default arguments, operator
overloading, `object` declarations, coroutines or `try`/`catch`. The compiler recognizes the Kotlin habits and shows the
Axolotl form; this page lists them in one place.

| Kotlin | Axolotl |
|--------|---------|
| `fun f(x: Int): Int` | `fn f(x: Int) -> Int` |
| `"Hello, $name"`, `"${a + b}"` | `"Hello, " + name`, `"" + (a + b)` (a template is an error or a warning) |
| `p.copy(turns = p.turns + 1)` | `p.withTurns(p.turns + 1)`: every data class field has a wither |
| `Order(id = "1", total = 5L)` | the same for Axolotl declarations, checked in the order of the parameters; on a Java call a label is an error |
| `fun f(x: Int = 0)` | an overload, or a `constructor` that passes the default with `this(...)` (also in a data class) |
| `a == b`, `a === b` | the same: `==` compares values, `===` tests identity |
| `@Throws(IOException::class)` | `@Throws(IOException.class)` |
| `when { a > b -> ... }` | `if (a > b) ... else ...`: a `when` needs a subject |
| `when (x) { in 1..5 -> ... }` | `if (x >= 1 && x <= 5) ... else ...` |
| `object Config` | top-level `val` and `fn` in the file `Config.axl` |
| `data object Look : Command` | `data class Look() : Command`, or an `enum` |
| `companion object` | top-level functions and values of the file |
| `x?.let { f(it) }` | `if (x != null) { f(x) }`, or `x?.f()` for a method |
| `x.apply { ... }`, `with(x) { ... }` | a `val` and statements on it |
| `listOf(1, 2)`, `mapOf("a" to 1)` | `List.of(1, 2)`, `Map.of("a", 1)` |
| `xs.size`, `s.length` | `xs.size()`, `s.length()` |
| `xs.map { }.filter { }` | `xs \|> map { } \|> filter { }` |
| `xs.forEach { }` | `xs \|> forEach { }` or `xs.forEach({ ... })` |
| `xs.joinToString(", ")`, `xs.groupBy { }`, `xs.sumOf { }` | `xs \|> join(", ")`, `xs \|> groupBy { }`, `xs \|> map { } \|> sum` |
| `try { ... } catch (e: IOException) { ... }` | `attempt X else e -> ...`, a `Result`, and `try r` to pass on its `Err` |
| `try { ... } finally { ... }` | `use (Cleanup(...)) { ... }` with a class whose `close()` does the cleanup ([Recipes](recipes.md#run-work-concurrently)) |
| `synchronized(lock) { ... }`, `@Synchronized` | a `ReentrantLock` and `use (hold(lock)) { ... }`, or a class of `java.util.concurrent` |
| `"""text"""` | `"line one\n" + "line two"`: there are no raw strings |
| `a shl 1`, `a and b` | no bit operators: a multiplication, a `Set` or `java.util.BitSet`, or a small Java class |
| `require(x > 0)` in `init` | `init { if (x <= 0) { throw IllegalArgumentException("...") } }` in a data class |
| `lateinit var spec: Spec` | `late var spec: Spec` |
| `val x: Int by lazy { ... }` | a function, or a value computed in the constructor |
| `a as B` | `if (a is B) { ... }`: there are no casts |

```axl
sealed interface State
data class Playing(val room: String, val turns: Int) : State
data class Won(val turns: Int) : State

data class Money(val cents: Long, val currency: String) {
    init {
        if (currency.length() != 3) {
            throw IllegalArgumentException("currency code: " + currency)
        }
    }
}

fn next(s: State, room: String) -> State = when (s) {
    is Playing -> if (room == "exit") Won(s.turns + 1) else s.withRoom(room).withTurns(s.turns + 1)
    is Won -> s
}

fn size(n: Int) -> String = if (n < 10) "small" else if (n < 100) "medium" else "large"

fn main() {
    val m = Money(cents = 1250L, currency = "EUR")
    println(next(next(Playing(room = "hall", turns = 0), "cellar"), "exit"))
    println(size(42) + " " + m)
}
```

Null safety works as in Kotlin, with `T?`, `?.`, `?:`, `!!` and narrowing after a check. Values from Java code without
nullness annotations are nullable until checked ([strict null mode](null-safety.md), the default), unlike Kotlin's
platform types; the compiler trusts the JDK methods and libraries it knows never return null, and code marked
`@NullMarked`.
