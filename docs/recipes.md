# Recipes

Short answers to "how do I ..." for Java developers. Every snippet compiles with the default settings, strict null
mode included, once the file has its `package` line and the imports of the Java types it names (only `java.lang` is
imported by itself). The [tour](tour.md) explains the language; [the reference](language.md) has the rules.

## Read the command-line arguments

`fn main()` takes no parameters: `args` is already there, a Java `String[]`. Read it as a list, or ask its `length`:

```axl
fn main() {
    val argv = List.of(args)
    if (argv.isEmpty()) {
        println("usage: report <file> [n]")
        return
    }
    val n = if (args.length > 1) Integer.parseInt(argv.get(1)) else 3
}
```

## Read a file, and say so when it is missing

`attempt` turns the exception into an `Err`; test it and leave early:

<!-- axl: with argv: List<String> -->
```axl
val read = attempt Files.readAllLines(Path.of(argv.get(0))) else e -> "cannot read " + argv.get(0)
if (read is Err) {
    println(read.error())
    return
}
val lines = read.value()
```

## Parse lines and skip the bad ones

A function that returns a `Result` keeps the reason; `map` changes the value of an `Ok`:

<!-- axl: with lines: List<String> -->
```axl
data class Sale(val product: String, val amount: Int)

fn parse(line: String) -> Result<Sale, String> {
    val parts = List.of(line.split(","))
    if (parts.size() != 2) {
        return Err("expected product,amount: " + line)
    }
    val amount = attempt Integer.parseInt(parts.get(1).trim()) else e -> "not a number: " + parts.get(1)
    return amount.map({ Sale(parts.get(0).trim(), it) })
}

val sales = ArrayList<Sale>()
for (line in lines) {
    val r = parse(line)
    if (r is Ok) {
        sales.add(r.value())
    } else {
        println("skipped: " + r.error())
    }
}
```

## Group, count and sum

<!-- axl: with sales: List<Sale> -->
```axl
val counts = HashMap<String, Int>()
for (s in sales) {
    counts.merge(s.product, 1, Integer::sum)
}
val byProduct = sales |> groupBy { it.product }
val sum = sales |> map { it.amount } |> sum
```

A lambda argument of a method goes inside the parentheses, `xs.removeIf({ ... })`; only pipe stages take it bare
(`sales |> filter { it.amount > 0 }`).

## Put an `Int` into a `Long` map

An `Int` fits a `Long` variable as it is, but inside a generic type the value is boxed, and Java does not turn an
`Integer` into a `Long`. Convert it:

<!-- axl: with sales: List<Sale> -->
```axl
val totals = HashMap<String, Long>()
for (s in sales) {
    totals.merge(s.product, Long.valueOf(s.amount), Long::sum)
}
```

## Go over a map, join strings

<!-- axl: with totals: HashMap<String, Long>, counts: HashMap<String, Int> -->
```axl
for (entry in totals.entrySet()) {
    println(entry.getKey() + ": " + entry.getValue())
}
println(counts.keySet() |> join(", "))
```

## Read JSON with Jackson

`readValue` gives null for the JSON `null`, so strict null mode asks for a decision. `!!` inside the `attempt` turns
that null into an `Err` with the other failures; `TypeReference<...>() {}` keeps the element type:

<!-- axl: skip (needs Jackson) -->
```axl
data class Post(val id: Int, val title: String)

fn posts(mapper: ObjectMapper, text: String) -> Result<List<Post>, String> {
    return attempt mapper.readValue(text, TypeReference<List<Post>>() {})!! else e -> "bad JSON: " + e
}
```

In the tree model, `path` never gives null (a missing field is a missing node, and its `asText()` is `""`), while
`get` does:

<!-- axl: skip (needs Jackson) -->
```axl
val root = attempt mapper.readTree(text)!! else e -> throw IllegalArgumentException(e)
println(root.path("user").path("name").asText())
val city = root.get("city")
println(if (city == null) "no city" else city.asText())
```

More in [Frameworks](frameworks.md#json-jackson-and-micronaut-serialization).

## Use a library that strict mode does not know

Strict null mode treats values from Java code without nullness annotations as nullable, except what it
[trusts](null-safety.md#what-strict-mode-trusts). For a library that documents its values as non-null, trust it in the
build instead of writing `!!` everywhere:

```kotlin
axl {
    trustedPackages = listOf("com.example.client")
}
```

`--trust com.example.client` does the same for `axl`. A lambda parameter written with its type, `{ ex: HttpExchange
-> ... }`, is not null and is checked when Java calls the lambda.

## Run work concurrently

Java's concurrency classes are used as they are. A lambda cannot change a `var`, so counters that threads share are
`AtomicInteger` or `LongAdder`. Axolotl has no `finally` and no `synchronized`: what must happen at the end of a block,
such as giving back a permit or unlocking a lock, is the `close()` of a small class in `use`:

```axl
class Permit(private val gate: Semaphore) : AutoCloseable {
    fn close() {
        gate.release()
    }
}

class Locked(private val lock: Lock) : AutoCloseable {
    fn close() {
        lock.unlock()
    }
}

fn hold(lock: Lock) -> Locked {
    lock.lock()
    return Locked(lock)
}

fn limited(gate: Semaphore, url: String) -> Int {
    attempt gate.acquire() else e -> return -1
    use (Permit(gate)) {
        return fetch(url)
    }
}

fn main() {
    val done = AtomicInteger()
    val lock = ReentrantLock()
    val lines = ArrayList<String>()
    val gate = Semaphore(2)
    use (val executor = Executors.newVirtualThreadPerTaskExecutor()) {
        val futures = List.of("a", "bb", "ccc") |> map { url ->
            CompletableFuture.supplyAsync({ -> limited(gate, url) }, executor)
                .thenAccept({ n ->
                    done.incrementAndGet()
                    use (hold(lock)) {
                        lines.add(url + " " + n)
                    }
                })
        }
        CompletableFuture.allOf(futures).join()
    }
}
```

`attempt` restores the thread's interrupt flag when it catches an `InterruptedException`, as Java code should and
often forgets. A `Callable` lambda, `executor.submit({ -> fetch(url) })`, may throw checked exceptions; a `Runnable`
one handles them with `attempt`. `Future.get()` throws two checked exceptions, so its handler takes both and tells
them apart:

<!-- axl: with future: Future<Int> -->
```axl
fn describe(e: Exception) -> String {
    if (e is ExecutionException) {
        return "failed: " + (e.getCause()?.getMessage() ?: "unknown")
    }
    return "interrupted"
}

val answer = attempt future.get() else e -> describe(e)
val text: String = answer.fold({ n -> "got " + n }, { error -> error })
```

## Test with JUnit 5 and AssertJ

```kotlin
dependencies {
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core:3.27.6")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
```

The functions under test, `total` and `parse`, are in another file of the package `shop`:

<!-- axl: skip (needs AssertJ) -->
```axl
package shop

import java.util.List
import org.junit.jupiter.api.Test
import fn org.assertj.core.api.Assertions.assertThat

class OrdersTest {
    @Test
    fn computesTotals() {
        assertThat(total(List.of(100L, 200L))).isEqualTo(300L)
        assertThat(parse("x")).isEqualTo(Err("not a number: x"))
    }
}
```

`assertInstanceOf(Rejected.class, check)` takes a sealed result apart in a test: it fails when the value is another
kind and gives it as that kind. A failing assertion reports the `.axl` file and line. More in [Frameworks](frameworks.md#junit-and-mockito).
