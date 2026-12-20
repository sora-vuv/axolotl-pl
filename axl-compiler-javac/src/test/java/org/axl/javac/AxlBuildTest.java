package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.time.Duration;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.ToolProvider;
import org.axl.compiler.AxlDiagnostic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AxlBuildTest {

    @Test
    void nullChecksFollowLoopExitsAndRepeatedTests(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Loops.axl"), """
                package app
                import java.util.List

                fn stop(k: Int) -> String {
                    var x: String? = "ok"
                    while (k >= 0) {
                        if (k == 0) { x = null; break }
                        return "other"
                    }
                    return "a".concat(x)
                }
                fn early(x: String?) -> String {
                    while (x == null) { break }
                    return "b".concat(x)
                }
                fn testAgain() -> String {
                    var x: String? = "ok"
                    while ("c".concat(x).length() > 0) { x = null }
                    return ""
                }
                fn count(n: Int) -> String {
                    var x: String? = null
                    for (i in 0 until n) { x = "ok" }
                    return "d".concat(x)
                }
                fn next(n: Int) -> String {
                    var x: String? = "ok"
                    for (i in 0..n) {
                        if (i == 0) { x = null; continue }
                        return "e".concat(x)
                    }
                    return ""
                }
                fn choose(nums: List<Int>) -> String {
                    var x: String? = "ok"
                    for (i in nums) {
                        when (i) {
                            1 -> { x = null; break }
                            else -> { return "other" }
                        }
                    }
                    return "f".concat(x)
                }
                fn positive(n: Int) -> Result<Boolean,String> = Ok(n > 0)
                fn split(nums: List<Int>) -> Result<String,String> {
                    var x: String? = "ok"
                    for (i in nums) {
                        if (i != 0 && try positive(i)) {
                            x = null
                            continue
                        } else {
                            return Ok("g".concat(x))
                        }
                    }
                    return Ok("")
                }
                fn once(n: Int) -> Result<String,String> {
                    var x: String? = "ok"
                    if (n != 0 && try positive(n)) { x = null } else { x = "ok" }
                    return Ok("h".concat(x))
                }

                fn fill(s: String?) -> String {
                    var x: String? = s
                    while (x == null) { x = "ok" }
                    return "i".concat(x)
                }
                fn allExits(n: Int) -> String {
                    var x: String? = null
                    while (true) {
                        when (n) {
                            1 -> { x = "ok"; break }
                            else -> { x = "fine"; break }
                        }
                    }
                    return "j".concat(x)
                }
                fn nested(nums: List<Int>) -> String {
                    var x: String? = "ok"
                    for (i in nums) {
                        val previous = "k".concat(x)
                        for (j in nums) {
                            if (j == 0) { x = null; continue }
                            if (j == 1) { x = null; break }
                        }
                        x = "ok"
                        if (i == 1) { x = null; return previous }
                    }
                    return "l".concat(x)
                }
                """);
        assertNullabilityErrors(tmp, List.of(), 10, 14, 18, 24, 30, 42, 52, 60);
    }

    @Test
    void nullChecksFollowTheFirstTestOfACountingLoop(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Range.axl"), """
                package app
                fn empty() -> String {
                    var x: String? = null
                    for (i in 1 until 1) { x = "ok" }
                    return "a".concat(x)
                }
                fn once() -> String {
                    var x: String? = null
                    for (i in 1..1) { x = "ok" }
                    return "b".concat(x)
                }
                fn skip(n: Int) -> String {
                    var x: String? = null
                    for (i in 0 until 2) {
                        if (i >= n) { continue }
                        x = "ok"
                    }
                    return "c".concat(x)
                }
                fn early(n: Int) -> String {
                    var x: String? = null
                    for (i in 0L until 2L) {
                        if (n < 0) { break }
                        x = "ok"
                    }
                    return "d".concat(x)
                }
                fn present() -> String {
                    var x: String? = null
                    for (i in 0L until 2L) { x = "ok" }
                    return "e".concat(x)
                }
                """);
        assertNullabilityErrors(tmp, List.of(), 5, 18, 26);
    }

    @Test
    void nullChecksFollowTheWholePropertyPath(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Labels.axl"), """
                package app

                class Label(val text: String?) {
                    fn other(b: Label) -> String = if (text != null) "x".concat(b.text) else ""
                    fn own() -> String = if (text != null) "x".concat(this.text) else ""
                    fn bare() -> String = if (this.text != null) "x".concat(text) else ""
                }
                class Item(val label: Label)
                class Pair(val left: Item, val right: Item)
                data class Name(val text: String?) {
                    fn own() -> String = if (text != null) "x".concat(this.text) else ""
                    fn bare() -> String = if (this.text != null) "x".concat(text) else ""
                }
                data class Person(val name: Name)
                data class Box<T>(val value: T)

                fn nested(a: Item, b: Item) -> String = if (a.label.text != null) "x".concat(b.label.text) else ""
                fn same(a: Item) -> String = if (a.label.text != null) "x".concat((a.label).text) else ""
                fn records(a: Person, b: Person) -> String = if (a.name.text != null) "x".concat(b.name.text) else ""
                fn checked(a: Person) -> String = if (a.name.text != null) "x".concat(a.name.text) else ""

                fn early(a: Label, b: Label) -> String {
                    if (a.text == null) { return "" }
                    if (b.text != null) { return "" }
                    val prefix = "x".concat(a.text)
                    return prefix.concat(b.text)
                }
                fn both(a: Label, b: Label) -> String {
                    if (a.text == null || b.text == null) { return "" }
                    return "x".concat(a.text).concat(b.text)
                }
                fn split(a: Label, b: Label, first: Boolean) -> String {
                    if (first) {
                        if (a.text == null) { return "" }
                    } else {
                        if (b.text == null) { return "" }
                    }
                    return "x".concat(b.text)
                }
                fn maybe(box: Box<String?>, check: Boolean) -> String {
                    if (check) { if (box.value == null) { return "" } }
                    return "x".concat(box.value)
                }
                fn always(box: Box<String?>, first: Boolean) -> String {
                    if (first) {
                        if (box.value == null) { return "first" }
                    } else {
                        if (box.value == null) { return "second" }
                    }
                    return "x".concat(box.value)
                }

                fn siblings(x: Pair) -> String {
                    if (x.left.label.text == null) { return "" }
                    return "x".concat(x.right.label.text)
                }
                fn distinct() -> String = if (Label("x").text != null) "x".concat(Label(null).text) else ""
                fn distinctRecords() -> String = if (Name("x").text != null) "x".concat(Name(null).text) else ""
                """);
        assertNullabilityErrors(tmp, List.of(), 4, 17, 19, 26, 38, 42, 55, 57, 58);
    }

    @Test
    void dependentBoundsKeepNullOutOfInferredArguments(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Path api = Files.writeString(src.resolve("Catalog.axl"), """
                package app
                import java.util.List

                data class Entry<Id, Key : Id>(val key: Key)
                data class Item<Key : Id, Id>(val key: Key)
                data class Matrix<Id, Key : Id>(val keys: List<List<Key>>)
                class Cache<Id>(val fallback: Id) {
                    fn code<Key : Id>(key: Key) -> Int = key.hashCode()
                }
                interface Index<Id> {
                    fn find<Key : Id>(key: Key) -> Int
                    fn code<Key : Id>(key: Key) -> Int = key.hashCode()
                }
                fn code<Id, Key : Id>(key: Key) -> Int = key.hashCode()
                fn forward<Key : Id, Id>(key: Key) -> Int = key.hashCode()
                fn chain<Id, Sub : Id, Key : Sub>(key: Key) -> Int = key.hashCode()
                fn first<Id, Key : Id>(keys: List<Key>) -> Int = keys.getFirst().hashCode()
                fn optional<Id, Key : Id?>(key: Key) -> Int = key?.hashCode() ?: 0
                fn maybe<Id, Key : Id>(key: Key?) -> Int = key?.hashCode() ?: 0
                """);
        Path classes = tmp.resolve("api-classes");
        AxlBuild.Result library = new AxlBuild(tmp.resolve("src"), tmp.resolve("api-java"), classes).run();
        assertTrue(library.success(), () -> library.diagnostics().toString());
        Files.writeString(src.resolve("Use.axl"), """
                package app
                import java.util.List

                fn key(s: String?) -> Int = Catalog.code(s)
                fn forward(s: String?) -> Int = Catalog.forward(s)
                fn chain(s: String?) -> Int = Catalog.chain(s)
                fn entry(s: String?) -> Int = Catalog.Entry(s).hashCode()
                fn item(s: String?) -> Int = Catalog.Item(s).hashCode()
                fn cache(c: Catalog.Cache<String?>, s: String?) -> Int = c.code(s)
                fn index(i: Catalog.Index<String?>, s: String?) -> Int = i.find(s)
                fn defaultMethod(i: Catalog.Index<String?>, s: String?) -> Int = i.code(s)
                fn first(xs: List<String?>) -> Int = Catalog.first(xs)
                fn matrix(xs: List<List<String?>>) -> Int = Catalog.Matrix(xs).keys().size()
                fn absent() -> Int = Catalog.code(null)
                fn checked(s: String?) -> Int = if (s == null) 0 else Catalog.code(s)
                fn optional(s: String?) -> Int = Catalog.optional(s)
                fn maybe(s: String?) -> Int = Catalog.maybe(s)
                fn safe(s: String) -> Int = Catalog.code<String?, String>(s)
                """);
        Integer[] lines = {4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14};
        assertNullabilityErrors(tmp, List.of(), lines);
        Files.move(api, tmp.resolve("Catalog.axl"));
        assertNullabilityErrors(tmp, List.of(classes), lines);
    }

    @Test
    void objectTargetsKeepNullableElementsWhenCopying(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Copies.axl"), """
                package app
                import java.util.ArrayList
                import java.util.List

                fn unknown(rows: List<*>) -> List<Object> = ArrayList(rows)
                fn explicit(rows: List<*>) -> List<Object> = ArrayList<Object>(rows)
                fn nullable(rows: List<String?>) -> List<Object> = ArrayList(rows)
                fn first(rows: List<*>) -> Int {
                    val xs: List<Object> = ArrayList(rows)
                    return xs.get(0).hashCode()
                }
                fn good(rows: List<*>) -> List<Object?> = ArrayList(rows)
                fn keep(rows: List<String?>) -> ArrayList<Object?> = ArrayList(rows)
                fn known(rows: List<String>) -> List<Object> = ArrayList(rows)
                fn open<T>(rows: List<T>) -> List<Object> = ArrayList(rows)
                fn exact<T>(rows: List<T>) -> ArrayList<Object> = ArrayList(rows)
                fn safe<T>(rows: List<T>) -> List<Object?> = ArrayList(rows)
                fn closed<T : Object>(rows: List<T>) -> List<Object> = ArrayList(rows)
                fn nested(rows: List<List<String?>>) -> List<Object> = ArrayList(rows)
                fn generic<T, X : List<T>>(rows: X) -> List<Object> = ArrayList(rows)
                fn star<X : List<*>>(rows: X) -> List<Object> = ArrayList(rows)
                fn closedBound<T : Object, X : List<T>>(rows: X) -> List<Object> = ArrayList(rows)
                """);
        assertNullabilityErrors(tmp, List.of(), 5, 6, 7, 9, 15, 16, 20, 21);
    }

    @Test
    void objectTargetsKeepConstructorNullChecks(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Boxes.axl"), """
                package app
                import java.util.List

                data class Box<T>(val item: T)
                data class Maybe<T>(val item: T?)
                data class Bag<T>(val items: List<T>)
                interface Payload<T> { fn value() -> T }
                class Holder<T>(val item: T) : Payload<T> {
                    fn value() -> T = item
                }

                fn bad(text: String?) -> Box<Object> = Box(text)
                fn explicit(text: String?) -> Box<Object> = Box<Object>(text)
                fn good(text: String?) -> Box<Object?> = Box(text)
                fn optional(text: String?) -> Maybe<Object> = Maybe(text)
                fn open<T>(text: T) -> Box<T> = Box<T>(text)
                fn read(items: List<Object?>) -> Bag<Object> = Bag(items)
                fn write(items: List<Object>) -> Bag<Object?> = Bag(items)
                fn allowed(items: List<Object?>) -> Bag<Object?> = Bag(items)
                fn viaSuper<T>(value: T) -> Payload<Object> = Holder(value)
                fn nullable<T>(value: T) -> Payload<Object?> = Holder(value)
                fn closed<T : Object>(value: T) -> Payload<Object> = Holder(value)
                """);
        assertNullabilityErrors(tmp, List.of(), 12, 13, 17, 18, 20);
    }

    @Test
    void objectTargetsCheckEachListBeforeSharingIt(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Choice.axl"), """
                package app
                import java.util.List
                import java.util.ArrayList

                data class Bag<T>(val items: List<T>)
                fn choose(flag: Boolean, left: List<Object>, right: List<Object?>) {
                    val direct: Bag<Object?> = Bag(if (flag) left else right)
                    val selected = if (flag) right else left
                    val local: Bag<Object?> = Bag(selected)
                    val copy: List<Object?> = ArrayList(if (flag) left else right)
                    println(direct)
                    println(local)
                    println(copy)
                }
                fn pick(n: Int, left: List<Object>, right: List<Object?>) -> List<Object> = ArrayList(when (n) {
                    0 -> left
                    else -> right
                })
                """);
        assertNullabilityErrors(tmp, List.of(), 7, 9, 15);
    }

    @Test
    void objectTargetsCheckStoredAndInlineSuppliers(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Callback.axl"), """
                package app
                import java.util.function.Supplier

                data class Store<T>(val read: Supplier<T>)
                fn load() -> Object? = null
                fn unsafe(source: Supplier<Object?>) -> Store<Object> = Store(source)
                fn direct() -> Store<Object> = Store({ -> null })
                fn reference() -> Store<Object> = Store(Callback::load)
                fn safe(source: Supplier<Object?>) -> Store<Object?> = Store(source)
                fn directGood() -> Store<Object?> = Store({ -> null })
                fn optionalReference() -> Store<Object?> = Store(Callback::load)
                fn known(source: Supplier<Object>) -> Store<Object> = Store(source)
                """);
        assertNullabilityErrors(tmp, List.of(), 6, 7, 8);
    }

    @Test
    void mapResultChecksWildcardPayloadsAtObjectTargets(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Queries.java");
        Files.writeString(api, """
                package legacy;
                import axl.lang.Ok;
                import axl.lang.Result;
                import org.jspecify.annotations.NullMarked;
                import org.jspecify.annotations.Nullable;

                @NullMarked public class Queries {
                    public static Result<?, String> unknown() {
                        return new Ok<@Nullable String, String>(null);
                    }
                    public static Result<? super String, String> lower() {
                        return new Ok<@Nullable Object, String>(null);
                    }
                    public static Result<? extends @Nullable String, String> nullable() {
                        return new Ok<@Nullable String, String>(null);
                    }
                    public static Result<? extends String, String> known() {
                        return new Ok<String, String>("known");
                    }
                    public static java.util.List<?> objects() {
                        return java.util.Collections.singletonList(null);
                    }
                    public static java.util.List<? super String> strings() {
                        return java.util.Collections.singletonList(null);
                    }
                    public static java.util.List<? extends String> names() {
                        return java.util.List.of("known");
                    }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("queries.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library))) {
            jar.putNextEntry(new JarEntry("legacy/Queries.class"));
            Files.copy(classes.resolve("legacy/Queries.class"), jar);
            jar.closeEntry();
        }
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Names.axl"), """
                package app
                import java.util.List
                import legacy.Queries

                fn values(rows: List<String>) -> Result<List<Object>, String> {
                    val unknown: List<Object> = rows |> mapResult { Queries.unknown() }
                    val lower: List<Object> = rows |> mapResult { Queries.lower() }
                    val nullable: List<Object> = rows |> mapResult { Queries.nullable() }
                    val allowed: List<Object?> = rows |> mapResult { Queries.unknown() }
                    val known: List<Object> = rows |> mapResult { Queries.known() }
                    return Ok(known)
                }
                fn copy() -> List<Object> = java.util.ArrayList(Queries.objects())
                fn copyLower() -> List<Object> = java.util.ArrayList(Queries.strings())
                fn copyViaLocal() -> List<Object> {
                    val rows = Queries.objects()
                    return java.util.ArrayList(rows)
                }
                fn keep() -> List<Object?> = java.util.ArrayList(Queries.objects())
                fn names() -> List<Object> = java.util.ArrayList(Queries.names())
                fn slice() -> List<Object> = java.util.ArrayList(Queries.objects().subList(0, 1))
                fn choose(flag: Boolean) -> List<Object> =
                    java.util.ArrayList(if (flag) Queries.objects() else Queries.strings())
                fn safeSlice() -> List<Object> = java.util.ArrayList(Queries.names().subList(0, 1))
                """);
        assertNullabilityErrors(tmp, List.of(library), 6, 7, 8, 13, 14, 17, 21, 23);
    }

    @Test
    void safeCallsAndNullableMappersAcceptNullableResults(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Path api = Files.writeString(src.resolve("Row.java"), """
                package app;
                import java.util.function.Function;
                import org.jspecify.annotations.NullMarked;
                import org.jspecify.annotations.Nullable;

                @NullMarked public final class Row {
                    public @Nullable Double amount;
                    public @Nullable String text;
                    public String known = "ok";
                    public @Nullable String read() { return text; }
                    public static <T, R> @Nullable R map(@Nullable T value, Function<? super T, ? extends @Nullable R> f) {
                        return value == null ? null : f.apply(value);
                    }
                    public static <T, R> @Nullable R map(@Nullable T value, Function<? super T, ? extends @Nullable R> f, String... tags) {
                        return map(value, f);
                    }
                    @SafeVarargs public static <T, R> @Nullable R many(@Nullable T value, Function<? super T, ? extends @Nullable R>... fs) {
                        return value == null ? null : fs[0].apply(value);
                    }
                    @SafeVarargs public static <T> String each(@Nullable T value, Function<? super @Nullable T, String>... fs) {
                        return fs[0].apply(null);
                    }
                    public static <T, R> @Nullable R maybe(T value, Function<? super @Nullable T, ? extends @Nullable R> f) {
                        return f.apply(null);
                    }
                    public static String strict(Function<Row, ? extends String> f) { return f.apply(new Row()); }
                }
                """);
        Files.writeString(src.resolve("Main.axl"), """
                package app
                import java.util.function.Function

                fn left(row: Row?, n: Double?) -> Boolean = row?.amount == n
                fn right(row: Row?, n: Double?) -> Boolean = n == row?.amount
                fn field(row: Row?, text: String?) -> Boolean = row?.text == text
                fn method(row: Row?, text: String?) -> Boolean = text == row?.read()
                fn safe(row: Row?) -> String? = row?.read()
                fn mapped(row: Row?) -> String? = Row.map(row, { item -> item.text })
                fn tagged(row: Row?) -> String? = Row.map(row, { item -> item.text }, "x")
                fn guarded(row: Row) -> String? = Row.maybe(row, { item -> item?.text })
                fn one(row: Row?) -> String? = Row.many(row, { item -> item.text })
                fn two(row: Row?) -> String? = Row.many(row, { item -> item.text }, ({ next -> next.read() }))
                fn rejected(row: Row?) -> String = Row.each(row, { item -> "ok" }, { next -> next?.text })
                fn varargs(row: Row?) -> String = Row.each(row, { item -> item.known }, { other -> "ok" })
                fn unchecked(row: Row) -> String? = Row.maybe(row, { item -> item.text })
                fn strict() -> String = Row.strict({ item -> item.text })
                fn callback() -> Function<Row, String> = { item -> item.read() }
                fn nested() -> Function<Row?, String> = { item -> item?.read() }
                fn use(row: Row?) -> String = "ok".concat(row?.text)
                """);
        Integer[] lines = {14, 15, 16, 17, 18, 19, 20};
        assertNullabilityErrors(tmp, List.of(), lines);

        Path classes = tmp.resolve("api-classes");
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("rows.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library))) {
            jar.putNextEntry(new JarEntry("app/Row.class"));
            Files.copy(classes.resolve("app/Row.class"), jar);
            jar.closeEntry();
        }
        Files.delete(api);
        assertNullabilityErrors(tmp, List.of(library), lines);
    }

    private static void assertNullabilityErrors(Path tmp, List<Path> classpath, Integer... lines) throws java.io.IOException {
        for (boolean nullAway : List.of(false, true)) {
            Path out = tmp.resolve("out-" + nullAway);
            AxlBuild.Result result = new AxlBuild(tmp.resolve("src"), out.resolve("generated"), out.resolve("classes"))
                    .classpath(classpath).nullChecks(nullAway).run();
            assertFalse(result.success());
            var errors = result.diagnostics().stream().filter(AxlDiagnostic::isError).toList();
            assertEquals(List.of(lines), errors.stream().map(AxlDiagnostic::line).toList(), errors::toString);
            assertTrue(errors.stream().allMatch(d -> d.code().id().equals("AXL102")), errors::toString);
        }
    }

    @Test
    void nestedCallbacksKeepTheContractsOfOtherSourceFiles(@TempDir Path tmp) throws Exception {
        // Compile the owner of the callback fields both before and after the assignments.
        for (String file : List.of("Readers.axl", "Writers.axl")) {
            Path work = tmp.resolve(file);
            Path src = Files.createDirectories(work.resolve("src/app"));
            Files.writeString(src.resolve(file), """
                    package app

                    class Reader() {
                        fn update(registry: Values.Registry) {
                            registry.action = { s -> s.trim() }
                            registry.action = Values::clean
                            registry.accepting = { s -> s?.trim() ?: "" }
                            registry.accepting = { s -> s.trim() }
                        }
                        fn bad() -> String = Values.use({ s -> Values.maybe(s) })
                    }
                    """);
            Files.writeString(src.resolve("Values.axl"), """
                    package app

                    import java.util.function.Function

                    class Registry() {
                        var action: Function<String, String> = { s -> s }
                        var accepting: Function<String?, String> = { s -> s ?: "" }
                    }
                    fn use(callback: Function<String, String>) -> String = callback.apply("text")!!
                    fn clean(value: String) -> String = value.trim()
                    fn maybe(value: String) -> String? = if (value.isEmpty()) null else value
                    """);
            assertNullabilityErrors(work, List.of(), 8, 10);
        }
    }

    @Test
    void assignmentsToJavaCallbackFieldsStillCheckTheirInputs(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Local.java"), """
                package app;
                @org.jspecify.annotations.NullMarked public class Local {
                    public java.util.function.Function<String, String> action = s -> s;
                }
                """);
        Path foreign = Files.writeString(tmp.resolve("Foreign.java"), """
                package lib;
                public class Foreign {
                    public java.util.function.Function<String, String> action;
                }
                """);
        Path classes = Files.createDirectories(tmp.resolve("library"));
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-d", classes.toString(), foreign.toString()));
        Path library = tmp.resolve("foreign.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library))) {
            jar.putNextEntry(new JarEntry("lib/Foreign.class"));
            Files.copy(classes.resolve("lib/Foreign.class"), jar);
        }
        Files.writeString(src.resolve("Main.axl"), """
                package app
                fn clean(value: String) -> String = value.trim()
                fn update(local: Local, foreign: lib.Foreign) {
                    local.action = { s -> s.trim() }
                    local.action = Main::clean
                    foreign.action = { s -> s.trim() }
                    foreign.action = Main::clean
                }
                """);
        for (boolean nullAway : List.of(false, true)) {
            Path out = tmp.resolve("out-" + nullAway);
            AxlBuild.Result result = new AxlBuild(tmp.resolve("src"), out.resolve("generated"), out.resolve("classes"))
                    .classpath(List.of(library)).nullChecks(nullAway).run();
            var errors = result.diagnostics().stream().filter(AxlDiagnostic::isError).toList();
            assertEquals(List.of(4, 5, 6, 7), errors.stream().map(AxlDiagnostic::line).toList(), errors::toString);
            assertTrue(errors.stream().allMatch(d -> d.code().id().equals("AXL104")), errors::toString);
        }
    }

    @Test
    void flatMapChecksItsInputAndFlattenedElements(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app

                import java.util.List
                import java.util.stream.Stream

                fn flattened(rows: List<List<String?>>) -> Int =
                    rows |> flatMap { it } |> map { it.length() } |> sum
                fn inside(rows: List<String?>) -> Int =
                    rows |> flatMap { List.of(it.length()) } |> sum
                fn local(rows: List<List<String?>>) -> Int {
                    val words = rows |> flatMap { it }
                    return words.get(0).length()
                }
                fn stored(rows: List<List<String?>>) -> List<String> = rows |> flatMap { it }
                fn keep(rows: List<List<String?>>) -> List<String?> = rows |> flatMap { it }
                fn drop(rows: List<List<String?>>) -> Int =
                    rows |> flatMap { it } |> filter { it != null } |> map { it.length() } |> sum
                fn stream(rows: Stream<List<String?>>) -> Int =
                    rows |> flatMap { it } |> map { it.length() } |> sum
                fn safe(items: List<String?>) -> Int =
                    items |> flatMap { List.of(it?.length() ?: 0) } |> sum
                fn direct(rows: List<List<String?>>) -> Int =
                    (rows |> flatMap { it }).get(0).length()
                fn javaFlatMap(rows: List<List<String?>>) -> Int =
                    rows.stream().flatMap({ it.stream() }).toList().get(0).length()
                fn javaMap(rows: List<List<String?>>) -> Int =
                    rows.stream().map({ row -> row }).toList().get(0).get(0).length()
                fn nullableCollection(rows: List<List<String>?>) -> List<String> =
                    rows |> flatMap { it }
                fn names(rows: List<List<String>>) -> Int =
                    (rows |> flatMap { it }).get(0).length()
                """);
        assertNullabilityErrors(tmp, List.of(), 7, 9, 12, 14, 19, 23, 25, 27, 29);
    }

    @Test
    void blockLambdasPreserveReturnedTypeArguments(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app

                import java.util.List

                fn jdk(rows: List<List<String?>>) -> Int {
                    val again = rows.stream().map({ row -> return row })
                    return again |> map { it.get(0).length() } |> sum
                }
                fn pipe(rows: List<List<String?>>) -> Int {
                    val again = rows |> map { row -> return row }
                    return again |> map { it.get(0).length() } |> sum
                }
                fn chain(rows: List<List<String?>>) -> Int =
                    rows |> map { row -> return row } |> map { it.get(0).length() } |> sum
                fn returning(rows: List<List<String?>>) -> Int =
                    rows |> flatMap { row -> return row } |> map { it.length() } |> sum
                fn branch(rows: List<List<String?>>, first: Boolean) -> Int {
                    val again = rows.stream().map({ row ->
                        if (first) { return row }
                        return List.of("known")
                    })
                    return again |> map { it.get(0).length() } |> sum
                }
                fn guard(rows: List<String?>) -> Int =
                    rows |> map { row -> if (row == null) { return "" }; return row } |> map { it.length() } |> sum
                fn localCopy(rows: List<List<String?>>) -> Int {
                    val again = rows.stream().map({ row -> val copy = row; return copy })
                    return again |> map { it.get(0).length() } |> sum
                }
                fn nested(rows: List<List<String?>>) -> Int {
                    val again = rows.stream().map({ row ->
                        val ignored = rows.stream().map({ xs -> return xs })
                        return List.of(String.valueOf(ignored.count()))
                    })
                    return again |> map { it.get(0).length() } |> sum
                }
                fn keepResult(rows: List<List<String?>>) -> Int =
                    rows |> map { row -> return row } |> map { it.get(0)?.length() ?: 0 } |> sum
                """);
        assertNullabilityErrors(tmp, List.of(), 7, 11, 14, 16, 22, 28);
    }

    @Test
    void directReadsCheckTheMappedReceiverFirst(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app

                import java.util.List

                fn mapBlock(rows: List<List<String?>>) -> Int =
                    rows.stream().map({ row -> return row }).toList().get(0).get(0).length()
                fn javaFlatMap(rows: List<List<String?>>) -> Int =
                    rows.stream().flatMap({ row -> return row.stream() }).toList().get(0).length()
                fn pipeBlock(rows: List<List<String?>>) -> Int =
                    (rows |> flatMap { row -> return row }).get(0).length()
                fn guarded(xs: List<String?>) -> Int =
                    xs.stream().map({ row -> if (row == null) { return "" }; return row }).toList().get(0).length()
                """);
        assertNullabilityErrors(tmp, List.of(), 6, 8, 10);
    }

    @Test
    void lambdaReturnsKeepTheContractsOfSharedListsAndMaps(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app
                import java.util.List
                import java.util.Map
                import java.util.HashMap

                fn add(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val rows = List.of(loose).stream().map({ row ->
                        if (flag) { return row }
                        return target
                    }).toList()
                    rows.get(0).add(null)
                }
                fn reversed(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val rows = List.of(loose).stream().map({ row ->
                        if (flag) { return target }
                        return row
                    }).toList()
                    rows.get(0).add(null)
                }
                fn flatSafe(target: List<String>, loose: List<String?>, flag: Boolean) -> List<String?> =
                    List.of(loose) |> flatMap { row -> if (flag) { return row }; return target }
                fn safe(target: List<String?>, loose: List<String?>, flag: Boolean) {
                    val rows = List.of(loose).stream().map({ row ->
                        if (flag) { return row }
                        return target
                    }).toList()
                    rows.get(0).add(null)
                }
                fn single(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val rows = List.of(loose).stream().map({ row -> return if (flag) row else target }).toList()
                    rows.get(0).add(null)
                }
                class Flipped<A, B>() : HashMap<B, A>()
                fn nominal(values: Flipped<String?, Int>, other: Map<Int, String?>, flag: Boolean) -> Int {
                    val maps = List.of(values).stream().map({ row ->
                        if (flag) { return row }
                        return other
                    }).toList()
                    val key = maps.get(0).keySet().iterator().next() + 1
                    return maps.get(0).values().iterator().next().length() + key
                }
                fn nominalBad(values: Flipped<String?, Int>, other: Map<Int, String>, flag: Boolean) {
                    val maps = List.of(values).stream().map({ row ->
                        if (flag) { return row }
                        return other
                    }).toList()
                    maps.get(0).put(1, null)
                }
                """);
        assertNullabilityErrors(tmp, List.of(), 9, 15, 30, 40, 45);
    }

    @Test
    void blockMappersUseOnlyTheirOwnReturns(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app

                import java.util.List
                import java.util.function.Function

                fn read(rows: List<List<String?>>, flag: Boolean) -> Int =
                    rows.stream().map(if (flag) ({ r -> return r }) else ({ r -> val copy = r; return copy })).toList().get(0).get(0).length()
                fn mutate(rows: List<List<String?>>, target: List<String>, flag: Boolean) {
                    val out = rows.stream().map(if (flag) ({ r -> return r }) else ({ r -> return target })).toList()
                    println(out.size())
                }
                fn fresh(rows: List<List<String?>>, flag: Boolean) -> Int =
                    rows.stream().map(if (flag) ({ r -> return r }) else ({ r -> return List.of("ok") })).toList().get(0).get(0)?.length() ?: 0

                fn choose<R>(left: Function<String,R>, right: Function<String,R>, flag: Boolean) -> R =
                    if (flag) left.apply("")!! else right.apply("")!!
                fn shared(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val result = choose({ x -> return target }, { x -> return loose }, flag)
                    result.add(null)
                }
                fn repeat(n: Int) -> Int {
                    var word: String? = "ok"
                    var total = 0
                    for (i in 0 until n) {
                        val snapshot = word
                        val out = List.of(1).stream().map({ id -> return java.util.Collections.singletonList(snapshot) })
                        total += out.toList().get(0).get(0).length()
                        word = null
                    }
                    return total
                }
                """);
        assertNullabilityErrors(tmp, List.of(), 7, 9, 18, 27);
    }

    @Test
    void callbacksSharingAResultVariableKeepCompatibleTypeArguments(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app

                import java.util.List
                import java.util.function.Function
                import java.util.function.Supplier

                fn choose<R>(a: Function<String, R>, b: Function<String, R>, first: Boolean) -> R =
                    if (first) a.apply("")!! else b.apply("")!!
                fn three<R>(a: Function<String, R>, b: Supplier<R>, c: Function<String, R>) -> R = a.apply("")!!
                fn separate<R, S>(a: Function<String, R>, b: Function<String, S>) -> R = a.apply("")!!
                class Both<R>(val a: Function<String, R>, val b: Function<String, R>)
                interface Reader<T> : Function<String, T>

                fn write(strict: List<String>, loose: List<String?>, flag: Boolean, reader: Reader<List<String>>) {
                    val names = choose({ x -> return loose }, { x -> return strict }, flag)
                    names.add(null)
                    val other = choose({ x -> return strict }, { x -> return loose }, flag)
                    other.add(null)
                    val mixed = choose({ x -> strict }, { x -> return loose }, flag)
                    val stored = choose({ x -> return loose }, reader, flag)
                    val triple = three({ x -> return List.of("ok") }, { -> return strict }, { x -> return loose })
                    val pair = Both({ x -> return loose }, { x -> return strict })
                    val either = choose({ x -> if (flag) strict else loose }, { x -> return loose }, flag)
                    val same = choose({ x -> return loose }, { x -> return loose }, flag)
                    same.add(null)
                    val fixed = choose({ x -> return strict }, { x -> return strict }, flag)
                    fixed.add(null)
                    val independent = separate({ x -> return strict }, { x -> return loose })
                    println(independent.get(0).length())
                }
                fn fresh(loose: List<String?>, flag: Boolean) -> Int {
                    val xs = choose({ x -> return List.of("ok") }, { x -> return loose }, flag)
                    val ys = choose({ x -> return loose }, { x -> return List.of("ok") }, flag)
                    return xs.get(0).length() + (ys.get(0)?.length() ?: 0)
                }
                """);
        assertNullabilityErrors(tmp, List.of(), 15, 17, 19, 20, 21, 22, 23, 27, 34);
    }

    @Test
    void sharedCallbackResultsIncludeInheritedAndBranchingReturns(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app

                import java.util.Collections
                import java.util.List
                import java.util.function.Function

                interface Child<A, B> : Function<A, B>
                fn child<R>(a: Child<String, R>, b: Child<String, R>, first: Boolean) -> R =
                    if (first) a.apply("")!! else b.apply("")!!
                fn choose<R>(a: Function<String, R>, b: Function<String, R>, first: Boolean) -> R =
                    if (first) a.apply("")!! else b.apply("")!!

                fn read(word: String?, flag: Boolean) {
                    val row = Collections.singletonList(word)
                    val inherited = child({ x -> return row }, { x -> return row }, flag)
                    val ordinary = choose({ x -> return row }, { x -> return row }, flag)
                    println(inherited.get(0).length())
                    println(ordinary.get(0).length())
                    val strict = child({ x -> return List.of("a") }, { x -> return List.of("b") }, flag)
                    println(strict.get(0).length())
                    println(inherited.get(0)?.length() ?: 0)
                }
                fn write(a: List<String>, b: List<String?>, other: List<String?>, flag: Boolean, n: Int) {
                    val xs = choose({ x -> return b }, if (flag) ({ x -> return a }) else ({ x -> throw IllegalStateException() }), false)
                    xs.add(null)
                    val ys = choose(if (flag) ({ x -> throw IllegalStateException() }) else ({ x -> return a }), { x -> return b }, true)
                    ys.add(null)
                    val zs = choose({ x -> when (n) {
                        1 -> b
                        else -> a
                    } }, { x -> return b }, true)
                    zs.add(null)
                    val compatible = choose({ x -> return b }, if (flag) ({ x -> return b }) else ({ x -> throw IllegalStateException() }), false)
                    compatible.add(null)
                    val same = child({ x -> when (n) {
                        1 -> b
                        else -> other
                    } }, { x -> return b }, true)
                    same.add(null)
                }
                """);
        assertNullabilityErrors(tmp, List.of(), 17, 18, 24, 26, 30);
    }

    @Test
    void conditionalFlatMapJoinsElementNullabilityWithoutChangingNestedLists(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app
                import java.util.List

                fn safe(xs: List<Int>, a: List<String?>, b: List<String>, flag: Boolean) -> List<String?> =
                    xs.stream().flatMap(if (flag) ({ n -> return a.stream() }) else ({ n -> return b.stream() })).toList()
                fn reverse(xs: List<Int>, a: List<String?>, b: List<String>, flag: Boolean) -> List<String?> =
                    xs.stream().flatMap(if (flag) ({ n -> return b.stream() }) else ({ n -> return a.stream() })).toList()
                fn read(xs: List<Int>, a: List<String?>, b: List<String>, flag: Boolean) -> Int =
                    xs.stream().flatMap(if (flag) ({ n -> return b.stream() }) else ({ n -> return a.stream() })).toList().get(0).length()
                fn mixed(xs: List<Int>, a: List<String?>, b: List<String>, flag: Boolean) -> List<String?> =
                    xs.stream().flatMap(if (flag) ({ n -> a.stream() }) else ({ n -> return b.stream() })).toList()
                fn map(xs: List<Int>, a: List<String?>, b: List<String>, flag: Boolean) {
                    val result = xs.stream().map(if (flag) ({ n -> return a }) else ({ n -> return b })).toList()
                    println(result.size())
                }
                fn deep(xs: List<Int>, a: List<List<String?>>, b: List<List<String>>, flag: Boolean) {
                    val result = xs.stream().flatMap(if (flag) ({ n -> return a.stream() }) else ({ n -> return b.stream() })).toList()
                    println(result.size())
                }
                fn safeNull(xs: List<Int>, a: List<String?>, flag: Boolean) -> Int =
                    xs.stream().map(if (flag) ({ n -> return a }) else ({ n -> return null })).toList().size()
                fn expression(xs: List<Int>, a: List<String?>, b: List<String>, flag: Boolean) -> List<String?> =
                    xs.stream().flatMap(if (flag) ({ n -> a.stream() }) else ({ n -> b.stream() })).toList()
                fn deepOk(xs: List<Int>, a: List<List<String?>>, b: List<List<String?>>, flag: Boolean) -> Int =
                    xs.stream().flatMap(if (flag) ({ n -> return a.stream() }) else ({ n -> return b.stream() })).toList().get(0).get(0)?.length() ?: 0
                fn deepRead(xs: List<Int>, a: List<List<String?>>, b: List<List<String?>>, flag: Boolean) -> Int =
                    xs.stream().flatMap(if (flag) ({ n -> return a.stream() }) else ({ n -> return b.stream() })).toList().get(0).get(0).length()
                """);
        assertNullabilityErrors(tmp, List.of(), 9, 13, 17, 21, 27);
    }

    @Test
    void mappedLocalsKeepEachStoredCollectionsContract(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app
                import java.util.List
                import java.util.ArrayList
                fn selected(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        val picked = if (flag) row else target
                        val selected = picked
                        return selected
                    }).toList()
                    lists.get(0).add(null)
                }
                fn assigned(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        var selected = row
                        if (flag) { selected = target }
                        return selected
                    }).toList()
                    lists.get(0).add(null)
                }
                fn storedWhen(target: List<String>, loose: List<String?>, flag: Int) {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = when (flag) {
                            1 -> row
                            else -> target
                        }
                        return selected
                    }).toList()
                    lists.get(0).add(null)
                }
                fn names(target: List<String?>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = if (flag) row else target
                        return selected
                    }).toList()
                    lists.get(0).add(null)
                }
                fn guarded(target: List<String>, loose: List<String?>, flag: Boolean) -> Int {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = if (flag) row else null
                        if (selected == null) { return List.of("known") }
                        return selected
                    }).toList()
                    return lists.get(0).get(0)?.length() ?: 0
                }
                fn captured(rows: List<List<String?>>, flag: Boolean) {
                    val fixed = ArrayList(List.of("known"))
                    val result = rows.stream().map({ row ->
                        if (flag) { return row }
                        return fixed
                    }).toList()
                    result.get(0).add(null)
                }
                fn picked(rows: List<List<String?>>, flag: Boolean, other: Boolean) -> Int {
                    val fixed = if (flag) ArrayList(List.of("a")) else ArrayList(List.of("b"))
                    val out = rows.stream().map({ row -> if (other) { return row }; return fixed }).toList()
                    out.get(0).add(null)
                    return fixed.get(1).length()
                }
                fn reassigned(rows: List<List<String?>>, flag: Boolean, other: Boolean) -> Int {
                    var fixed = ArrayList(List.of("a"))
                    if (flag) { fixed = ArrayList(List.of("b")) }
                    val captured = fixed
                    val out = rows.stream().map({ row -> if (other) { return row }; return captured }).toList()
                    out.get(0).add(null)
                    return fixed.get(1).length()
                }
                fn fresh(rows: List<List<String?>>, flag: Boolean) -> Int {
                    val out = rows.stream().map({ row ->
                        if (flag) { return row }
                        return ArrayList(List.of("known"))
                    }).toList()
                    out.get(0).add(null)
                    return out.size()
                }
                fn nested(rows: List<List<String?>>, flag: Boolean) -> Int {
                    val out = rows.stream().map({ row ->
                        val local = if (flag) row else ArrayList(List.of("known"))
                        return local
                    }).toList()
                    out.get(0).add(null)
                    return out.size()
                }
                """);
        assertNullabilityErrors(tmp, List.of(), 6, 15, 24, 46, 54, 54, 60, 61);
    }

    @Test
    void forwardedMapperResultsKeepTheRootAndEachStoredArgument(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app
                import java.util.List
                fn keep<T>(value: T) -> T = value
                fn direct(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = if (flag) row else target
                        return java.util.Objects.requireNonNull(selected)
                    }).toList()
                    lists.get(0).add(null)
                }
                fn stored(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = java.util.Objects.requireNonNull(if (flag) row else target)
                        return selected
                    }).toList()
                    lists.get(0).add(null)
                }
                fn sure(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = if (flag) row else target
                        return selected!!
                    }).toList()
                    lists.get(0).add(null)
                }
                fn safe(target: List<String?>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = if (flag) row else target
                        return java.util.Objects.requireNonNull(selected)
                    }).toList()
                    lists.get(0).add(null)
                }
                fn safeRoot(target: List<String?>?, loose: List<String?>, flag: Boolean) -> Int {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = if (flag) row else target
                        return selected!!
                    }).toList()
                    return lists.get(0).get(0)?.length() ?: 0
                }
                fn relayed(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = if (flag) row else target
                        return keep(selected)
                    }).toList()
                    lists.get(0).add(null)
                }
                fn nested(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = if (flag) row else target
                        return List.of(selected).get(0)
                    }).toList()
                    lists.get(0).add(null)
                }
                fn view(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = if (flag) row else target
                        return selected.subList(0, 1)
                    }).toList()
                    lists.get(0).add(null)
                }
                fn fallback(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        return (if (flag) row else null) ?: target
                    }).toList()
                    lists.get(0).add(null)
                }
                fn copied(target: List<String>, loose: List<String?>, flag: Boolean) {
                    val lists = List.of(loose).stream().map({ row ->
                        val selected = if (flag) row else target
                        return java.util.ArrayList(selected)
                    }).toList()
                    lists.get(0).add(null)
                }
                fn fresh(names: List<String>) -> List<String?> = java.util.ArrayList<String?>(names.size())
                fn separate(rows: List<List<String>>) {
                    val lists = rows.stream().map({ row -> return fresh(row) }).toList()
                    lists.get(0).add(null)
                }
                fn flatten(target: List<String>, loose: List<String?>, flag: Boolean) -> List<String?> =
                    List.of(loose).stream().flatMap({ row ->
                        val selected = if (flag) row else target
                        return selected.stream()
                    }).toList()
                """);
        assertNullabilityErrors(tmp, List.of(), 6, 13, 20, 41, 48, 55, 62);
    }

    @Test
    void mappedFactoryArgumentsShareTheirInferredSlots(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app
                import java.util.List
                import java.util.ArrayList
                fn first(target: List<String>, rows: List<List<String?>>) {
                    val out = rows.stream().map({ row -> return List.of(target, row).get(0) }).toList()
                    out.get(0).add(null)
                }
                fn last(target: List<String>, rows: List<List<String?>>) {
                    val out = rows.stream().map({ row -> return List.of(row, target).get(1) }).toList()
                    out.get(0).add(null)
                }
                fn nested(target: List<String>, rows: List<List<String?>>) {
                    val out = rows.stream().map({ row -> return List.of(row, target) }).toList()
                    out.get(0).get(1).add(null)
                }
                fn flat(target: List<String>, rows: List<List<String?>>) {
                    val out = rows.stream().flatMap({ row -> return List.of(row, target).stream() }).toList()
                    out.get(1).add(null)
                }
                fn fresh(rows: List<List<String?>>) {
                    val out = rows.stream().map({ row -> return List.of(row, ArrayList(List.of("a"))).get(1) }).toList()
                    out.get(0).add(null)
                }
                fn safe(target: List<String?>, rows: List<List<String?>>) {
                    val out = rows.stream().map({ row -> return List.of(row, target).get(1) }).toList()
                    out.get(0).add(null)
                }
                fn copiedFirst(target: List<String>, rows: List<List<String?>>, flag: Boolean) {
                    val out = rows.stream().map({ row ->
                        val selected = java.util.Objects.requireNonNull(if (flag) row else target)
                        return List.of(ArrayList(selected), selected)
                    }).toList()
                    out.get(0).get(1).add(null)
                }
                fn copiedLast(target: List<String>, rows: List<List<String?>>, flag: Boolean) {
                    val out = rows.stream().map({ row ->
                        val selected = java.util.Objects.requireNonNull(if (flag) row else target)
                        return List.of(selected, ArrayList(selected))
                    }).toList()
                    out.get(0).get(0).add(null)
                }
                fn copiedOnly(target: List<String>, rows: List<List<String?>>, flag: Boolean) {
                    val out = rows.stream().map({ row ->
                        val selected = java.util.Objects.requireNonNull(if (flag) row else target)
                        return List.of(ArrayList(selected), ArrayList(selected))
                    }).toList()
                    out.get(0).get(0).add(null)
                }
                """);
        assertNullabilityErrors(tmp, List.of(), 5, 9, 13, 17, 30, 37);
    }

    @Test
    void collectionFactoriesKeepTheElementContractsOfSharedArguments(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app

                import java.util.ArrayList
                import java.util.List
                import java.util.Map
                import java.util.Set

                fn direct(loose: List<String?>) -> Int {
                    val strict = ArrayList(List.of("a"))
                    val same = List.of(strict, loose).get(0)
                    same.add(null)
                    return strict.get(1).length()
                }
                fn mapped(rows: List<List<String?>>) -> Int {
                    val strict = ArrayList(List.of("a"))
                    val out = rows.stream().map({ row -> List.of(row, strict).get(1) }).toList()
                    out.get(0).add(null)
                    return strict.get(1).length()
                }
                fn mixed(strict: List<String>, loose: List<String?>, flag: Boolean) {
                    println(List.of(loose, strict))
                    println(List.of(loose, loose, loose, loose, loose, loose, loose, loose, loose, loose, strict))
                    println(Set.of(strict, loose))
                    println(Map.of("first", strict, "second", loose))
                    println(Map.of(loose, 1, strict, 2))
                    println(List.of(if (flag) strict else loose, loose))
                    println(List.of(loose, ArrayList<String>()))
                }
                fn copies(strict: List<String>, loose: List<String?>) {
                    List.of(ArrayList(strict), loose).get(0).add(null)
                    println(Set.of(loose, ArrayList(strict)))
                    println(Map.of("first", ArrayList(strict), "second", loose))
                    println(Map.of(strict, loose, List.of("b"), ArrayList(strict)))
                    val any: List<Object> = List.of(strict, loose)
                    println(any)
                    println(List.of(strict, strict))
                    List.of(loose, loose).get(0).add(null)
                }
                fn selected(strict: List<String>, loose: List<String?>, flag: Boolean) {
                    val one = List.of(if (flag) strict else loose).get(0)
                    one.add(null)
                    val value = Map.of("key", if (flag) strict else loose).get("key")!!
                    value.add(null)
                    val chosen = if (flag) strict else loose
                    val first = Set.of(chosen).iterator().next()
                    first.add(null)
                    List.of(ArrayList(chosen)).get(0).add(null)
                    List.of(if (flag) ArrayList(strict) else loose).get(0).add(null)
                }
                fn piped(strict: List<String>, loose: List<String?>) {
                    val rows = List.of(strict)
                    val unsafe = rows |> map { row -> List.of(loose, row).get(1) }
                    unsafe.get(0).add(null)
                    val copied = rows |> map { row -> List.of(loose, ArrayList(row)).get(1) }
                    copied.get(0).add(null)
                }
                """);
        assertNullabilityErrors(tmp, List.of(), 10, 16, 21, 22, 23, 24, 25, 26, 27, 40, 42, 44, 52);
    }

    @Test
    void mapResultChecksStoredPayloadsEvenWithoutNullAway(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(src.resolve("Rows.axl"), """
                package app

                import java.util.List
                import java.util.stream.Stream

                fn label(n: Int) -> Result<String?, String> = Ok(null)

                fn bad(ids: List<Int>) -> Result<List<String>, String> {
                    val labels: List<String> = ids |> mapResult { label(it) }
                    return Ok(labels)
                }

                fn copy(input: Stream<Int?>) -> Result<List<Int>, String> {
                    val xs: List<Int> = input |> mapResult { Ok(it) }
                    return Ok(xs)
                }

                fn nested(rows: List<List<String?>>) -> Result<List<List<String>>, String> {
                    val xs: List<List<String>> = rows |> mapResult { Ok(it) }
                    return Ok(xs)
                }

                fn wider(rows: List<List<String>>) -> Result<List<List<String?>>, String> {
                    val xs: List<List<String?>> = rows |> mapResult { Ok(it) }
                    return Ok(xs)
                }

                fn safe(ids: List<Int>) -> Result<List<String?>, String> {
                    val labels: List<String?> = ids |> mapResult { label(it) }
                    return Ok(labels)
                }

                fn filtered(input: Stream<Int?>) -> Result<List<Int>, String> {
                    val xs: List<Int> = input |> filter { it != null } |> mapResult { Ok(it) }
                    return Ok(xs)
                }

                fn bounded<R : Result<String?, String>>(rows: List<R>) -> Result<List<String>, String> {
                    val xs: List<String> = rows |> mapResult { it }
                    return Ok(xs)
                }

                fn matching<R : Result<List<String?>, String>>(rows: List<R>) -> Result<List<List<String?>>, String> {
                    val xs: List<List<String?>> = rows |> mapResult { it }
                    return Ok(xs)
                }

                fn mismatched<R : Result<List<String?>, String>>(rows: List<R>) -> Result<List<List<String>>, String> {
                    val xs: List<List<String>> = rows |> mapResult { it }
                    return Ok(xs)
                }
                """);
        for (boolean nullAway : List.of(false, true)) {
            Path out = tmp.resolve("out-" + nullAway);
            AxlBuild.Result result = new AxlBuild(tmp.resolve("src"), out.resolve("generated"), out.resolve("classes"))
                    .nullChecks(nullAway).run();
            assertFalse(result.success());
            var errors = result.diagnostics().stream().filter(AxlDiagnostic::isError).toList();
            // NullAway also reports the propagation of the bounded R on line 39.
            assertEquals(List.of(9, 14, 19, 24, 39, 49),
                    errors.stream().map(AxlDiagnostic::line).distinct().toList(), errors::toString);
            assertTrue(errors.stream().allMatch(d -> d.code().id().equals("AXL102")), errors::toString);
        }
    }

    @Test
    void methodReturnRootsKeepBinaryAnnotations(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.function.Function;
                import org.jspecify.annotations.*;
                @NullUnmarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@NonNull String>> F explicit(T seed) { return (F)(Function<T,@NonNull String>)x->"safe"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> F bare(T seed) { return (F)(Function<T,String>)x->"safe"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String>> F nullable(T seed) { return (F)(Function<T,@Nullable String>)x->null; }
                 public static <T extends @Nullable Object,F extends Function<T,@NonNull String>> F unknownInput(T seed) { return (F)(Function<T,@NonNull String>)x->"safe"; }
                 @NullMarked public static String take(Function<@Nullable String,String> f) { return f.apply(null); }
                 @NullMarked public static String takeNullable(Function<@Nullable String,@Nullable String> f) { return f.apply(null)==null ? "safe":"bad"; }

                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@NonNull String>> @NonNull F rooted(T seed) { return (F)(Function<T,@NonNull String>)x->"safe"; }
                 public static <F extends Function<@Nullable String,@NonNull String>> F fixed() { return (F)(Function<String,@NonNull String>)x->"safe"; }
                 public static <T extends @Nullable Object,F extends Function<@NonNull T,@NonNull String>> F strict(T seed) { return (F)(Function<T,@NonNull String>)x->x.toString(); }
                 public static <F extends Function<@Nullable String,@NonNull String>> F preserve(F f) { return f; }
                 public static Function<@NonNull String,@NonNull String> narrow() { return x->x.trim(); }
                 public static <F extends Function<@Nullable String,@NonNull String>> F written() { return (F)(Function<String,@NonNull String>)x->"safe"; }
                 @NullMarked public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> F marked(T seed) { return (F)(Function<T,String>)x->"safe"; }
                 public interface NNOverride<T extends @Nullable Object> extends Function<@Nullable T,@Nullable String> { @Override @NonNull String apply(@Nullable T x); }
                 public static <T extends @Nullable Object,F extends NNOverride<T>> F override(T seed) { return (F)(NNOverride<T>)x->"safe"; }
                 public interface NullableOverride<T extends @Nullable Object> extends Function<@Nullable T,@NonNull String> { @Override @Nullable String apply(@Nullable T x); }
                 public static <T extends @Nullable Object,F extends NullableOverride<T>> F nullableOverride(T seed) { return (F)(NullableOverride<T>)x->null; }
                 @NullUnmarked public static class Use { public Use(Function<@Nullable String,@NonNull String> f) { f.apply(null).length(); } }

                 public static <T extends @Nullable Object> @NonNull T identityNN(@Nullable T seed) { return java.util.Objects.requireNonNull(seed); }
                 public static <F extends @NonNull Function<@Nullable String,@NonNull String>> F boundRoot() { return (F)(Function<String,String>)x->"safe"; }
                 public static <F extends Function<@Nullable String,@NonNull String>> @Nullable F nullableRoot() { return null; }
                 public static @NonNull Function<@Nullable String,@NonNull String> declaredRoot() { return x->"safe"; }
                 public static @NonNull Function<@Nullable String,@Nullable String> declaredNullableResult() { return x->null; }
                 public static @NonNull Function<@NonNull String,@NonNull String> declaredStrictInput() { return x->x.trim(); }
                 public static @Nullable String @NonNull [] arrayRoot() { return new String[] { null }; }
                 public static @NonNull String @Nullable [] nullableArrayRoot() { return null; }
                 public static @NonNull String plainRoot() { return "safe"; }
                 public static int primitive() { return 1; }
                 public static @Nullable int nullablePrimitive() { return 1; }
                 public static @NonNull int nonnullPrimitive() { return 1; }
                 public static class Declaration {
                 @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
                 @java.lang.annotation.Target(java.lang.annotation.ElementType.METHOD)
                 public @interface Nullable {}
                 }
                 @Declaration.Nullable public static @NonNull String conflicting() { return null; }
                 @Declaration.Nullable public static String nullableDeclaration() { return null; }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"root_direct", "ok", "return Probe.take(Probe.rooted(\"seed\"))!!"},
                new String[] {"root_typed", "ok", "val f: Function<String?,String> = Probe.rooted(\"seed\"); return Probe.take(f)!!"},
                new String[] {"root_typed_alias", "ok", "val f: Function<String?,String> = Probe.rooted(\"seed\"); val g = f; return Probe.take(g)!!"},
                new String[] {"root_asserted", "ok", "return Probe.take(Probe.rooted(\"seed\")!!)!!"},
                new String[] {"declared_root", "jar_supplemental_error", "return Probe.take(Probe.declaredRoot())!!"},
                new String[] {"plain_root", "ok", "return Probe.plainRoot().trim()"},
                new String[] {"generic_written", "ok", "val seed: String? = \"safe\"; return Probe.identityNN<String?>(seed).trim()"},
                new String[] {"generic_inferred", "ok", "val seed: String? = \"safe\"; return Probe.identityNN(seed).trim()"},
                new String[] {"generic_open", "ok", "return Main.open<String?>(\"safe\")", "fn open<T>(v: T) -> String { return Probe.identityNN<T>(v).toString() }"},
                new String[] {"array_root", "ok", "return if (Probe.arrayRoot().length == 1) \"safe\" else \"bad\""},
                new String[] {"primitive", "ok", "return if (Probe.primitive() == 1) \"safe\" else \"bad\""},
                new String[] {"nullable_primitive_misuse", "ok", "return if (Probe.nullablePrimitive() == 1) \"safe\" else \"bad\""},
                new String[] {"nonnull_primitive_misuse", "ok", "return if (Probe.nonnullPrimitive() == 1) \"safe\" else \"bad\""},
                new String[] {"conflicting", "error", "return Probe.conflicting().trim()"},
                new String[] {"nullable_declaration", "error", "return Probe.nullableDeclaration().trim()"},
                new String[] {"nullable_callback_root", "error", "return Probe.take(Probe.nullableRoot())!!"},
                new String[] {"nullable_checked", "ok", "val f: Function<String?,String>? = Probe.nullableRoot(); if (f == null) { return \"safe\" }; return Probe.take(f)!!"},
                new String[] {"nullable_array_root", "error", "return if (Probe.nullableArrayRoot().length == 1) \"safe\" else \"bad\""},
                new String[] {"nullable_array_element", "error", "return Arrays.asList(Probe.arrayRoot()).get(0).trim()"},
                new String[] {"declared_nullable_result", "error", "return Probe.take(Probe.declaredNullableResult())!!"},
                new String[] {"declared_strict_input", "error", "return Probe.take(Probe.declaredStrictInput())!!"},
                new String[] {"declared_nullable_matching", "ok", "return Probe.takeNullable(Probe.declaredNullableResult())!!"},
                new String[] {"bare_root", "jar_error", "return Probe.take(Probe.explicit(\"seed\"))!!"},
                new String[] {"bound_only_root", "jar_error", "return Probe.take(Probe.boundRoot())!!"},
                new String[] {"nullable_bound", "error", "return Probe.take(Probe.nullable(\"seed\")!!)!!"},
                new String[] {"strict_bound", "error", "return Probe.take(Probe.strict(\"seed\")!!)!!"},
                new String[] {"conditional_scalar", "ok", "return if (flag) Probe.plainRoot().trim() else Probe.plainRoot().trim()"},
                new String[] {"constructor", "ok", "val use = Probe.Use(Probe.rooted(\"seed\")); return \"safe\""});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.Arrays\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_error") && !binary
                            || test[1].equals("jar_supplemental_error") && (!binary || nullAway);
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (test[1].equals("jar_supplemental_error") && binary && !nullAway && !result.success()
                            && result.diagnostics().stream().noneMatch(d -> d.isError() && d.code().id().equals("AXL104")
                            && d.message().contains("a type argument of the value comes from Java code without nullness annotations"))) {
                        failures.add(label + ": expected retained child-provenance refusal, got " + result.diagnostics());
                    }
                    if (optional && !result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.message().contains("the stored callback cannot accept the consumer's input nullability"))) {
                        failures.add(label + ": expected existing input-proof refusal, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void constructorArrayArgumentsKeepNonNullStores(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import org.jspecify.annotations.*;
                @NullUnmarked public class Probe<T extends @Nullable Object> {
                 public static @NonNull String @NonNull [] source = new String[]{"safe"};
                 public static @Nullable String @NonNull [] nullable = new String[]{null};
                 public T @NonNull [] bare;
                 public @Nullable T @NonNull [] maybe;
                 public @NonNull T @NonNull [] strict;
                 public Probe(@NonNull T[] safe, @Nullable T[] nullable) { bare = safe; strict = safe; maybe = nullable; }
                 public static @NonNull Probe<@NonNull String> factoryNN() { return new Probe<>(new String[]{"safe"}, new String[]{null}); }
                 public static @NonNull Probe<@Nullable String> factoryNullable() { return new Probe<>(new String[]{"safe"}, new String[]{null}); }
                 public static class Sub<T extends @Nullable Object> extends Probe<T> {
                  public Sub(@NonNull T[] safe, @Nullable T[] nullable) { super(safe, nullable); }
                 }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"constructor_bad", "array_error", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); p.bare = p.maybe!!; return Arrays.asList(p.bare!!).get(0).trim()"},
                new String[] {"direct_bad", "array_error", "Probe<String>(Probe.source!!, Probe.nullable!!).bare = Probe.nullable!!; return \"safe\""},
                new String[] {"alias_bad", "array_error", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); val q = p; q.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"chain_bad", "array_error", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); val q = p; val r = q; r.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"asserted_alias_bad", "array_error", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); val q = p!!; q.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"require_nonnull_bad", "array_error", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); val q = java.util.Objects.requireNonNull(p); q.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"stable_var_bad", "array_error", "var p = Probe<String>(Probe.source!!, Probe.nullable!!); p.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"field_mutation_bad", "array_error", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); p.strict = Probe.source!!; p.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"nullable_binding", "ok", "val p = Probe<String?>(Probe.source!!, Probe.nullable!!); p.bare = p.maybe!!; return Arrays.asList(p.bare!!).get(0)?.trim() ?: \"safe\""},
                new String[] {"safe_store", "ok", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); p.bare = Probe.source!!; return Arrays.asList(p.bare!!).get(0).trim()"},
                new String[] {"safe_alias", "ok", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); val q = p; q.bare = Probe.source!!; return Arrays.asList(q.bare!!).get(0).trim()"},
                new String[] {"explicit_nullable", "ok", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); p.maybe = Probe.nullable!!; return Arrays.asList(p.maybe!!).get(0)?.trim() ?: \"safe\""},
                new String[] {"explicit_nonnull", "array_error", "val p = Probe<String?>(Probe.source!!, Probe.nullable!!); p.strict = Probe.nullable!!; return \"safe\""},
                new String[] {"raw_roundtrip_retained", "retained", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); val raw = java.util.Objects.requireNonNull<Probe>(p); val q = java.util.Objects.requireNonNull<Probe<String>>(raw); q.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"unqualified_witness_retained", "retained", "Nulls.inferred<Probe>(Probe<String>(Probe.source!!, Probe.nullable!!)).value().bare = Probe.nullable!!; return \"safe\"", "import axl.lang.Nulls"},
                new String[] {"raw_wrapper_retained", "retained", "val p = Probe<String>(Probe.source!!, Probe.nullable!!); val q = java.util.Objects.requireNonNull<Probe>(p); q.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"factory_nn_retained", "retained", "val p = Probe.factoryNN(); p.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"factory_nullable", "ok", "val p = Probe.factoryNullable(); p.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"typed_local_retained", "retained", "val p: Probe<String> = Probe<String>(Probe.source!!, Probe.nullable!!); p.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"reassigned_retained", "retained", "var p = Probe<String>(Probe.source!!, Probe.nullable!!); p = Probe<String>(Probe.source!!, Probe.nullable!!); p.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"conditional_receiver_retained", "retained", "val p = if (flag) Probe<String>(Probe.source!!, Probe.nullable!!) else Probe<String>(Probe.source!!, Probe.nullable!!); p.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"diamond_retained", "retained", "val p = Probe(Probe.source!!, Probe.nullable!!); p.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"subclass_retained", "retained", "val p = Probe.Sub<String>(Probe.source!!, Probe.nullable!!); p.bare = Probe.nullable!!; return \"safe\""});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.Arrays\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = test[1].equals("ok") || test[1].equals("retained");
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (test[1].equals("array_error") && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL102") && d.message().contains("requires a non-null element at this array level"))) {
                        failures.add(label + ": expected the array-field write diagnostic, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void supplementalArrayDefaultsRespectMetadataScopes(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        // This annotation fixture is a qualified-name/placement oracle, not Kotlin ABI emulation.
        java.util.Map<String, String> javaSources = java.util.Map.ofEntries(
                java.util.Map.entry("kotlin/Metadata.java", """
                        package kotlin;
                        import java.lang.annotation.*;
                        @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) public @interface Metadata {}
                        """),
                java.util.Map.entry("foreign/Probe.java", """
                        package foreign;
                        import org.jspecify.annotations.*;
                        @NullUnmarked public class Probe { public static @Nullable String @NonNull [] nullable = new String[]{null}; }
                        """),
                java.util.Map.entry("foreign/scopes/package-info.java", """
                        @org.jspecify.annotations.NullMarked package foreign.scopes;
                        """),
                java.util.Map.entry("foreign/scopes/Plain.java", """
                        package foreign.scopes;
                        public class Plain { public static String[] target = new String[]{"safe"};
                         @kotlin.Metadata public static class NestedMetadata { public static String[] target = new String[]{"safe"}; }
                        }
                        """),
                java.util.Map.entry("foreign/scopes/KotlinLike.java", """
                        package foreign.scopes;
                        @kotlin.Metadata public class KotlinLike { public static String[] target = new String[]{"safe"};
                         public static @org.jspecify.annotations.NonNull String[] explicit = new String[]{"safe"};
                         public static class Nested { public static String[] target = new String[]{"safe"}; }
                         @org.jspecify.annotations.NullMarked public static class Marked { public static String[] target = new String[]{"safe"}; }
                        }
                        """),
                java.util.Map.entry("foreign/scopes/MarkedKotlin.java", """
                        package foreign.scopes;
                        @kotlin.Metadata @org.jspecify.annotations.NullMarked public class MarkedKotlin {
                         public static String[] target = new String[]{"safe"};
                         public static class Nested { public static String[] target = new String[]{"safe"}; }
                        }
                        """),
                java.util.Map.entry("foreign/custom/Metadata.java", """
                        package foreign.custom;
                        import java.lang.annotation.*;
                        @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) public @interface Metadata {}
                        """),
                java.util.Map.entry("foreign/scopes/Lookalike.java", """
                        package foreign.scopes;
                        @foreign.custom.Metadata public class Lookalike { public static String[] target = new String[]{"safe"}; }
                        """),
                java.util.Map.entry("foreign/custom/NullMarked.java", """
                        package foreign.custom;
                        import java.lang.annotation.*;
                        @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) public @interface NullMarked {}
                        """),
                java.util.Map.entry("foreign/custom/MarkedLookalike.java", """
                        package foreign.custom;
                        @NullMarked public class MarkedLookalike { public static String[] target = new String[]{"safe"}; }
                        """),
                java.util.Map.entry("foreign/scopes/Dual.java", """
                        package foreign.scopes;
                        @org.jspecify.annotations.NullMarked @org.jspecify.annotations.NullUnmarked
                        public class Dual { public static String[] target = new String[]{"safe"}; }
                        """),
                java.util.Map.entry("foreign/custom/KotlinUnmarked.java", """
                        package foreign.custom;
                        @kotlin.Metadata public class KotlinUnmarked {
                         public static String[] source = new String[]{"safe"};
                        }
                        """),
                java.util.Map.entry("foreign/custom/Dual.java", """
                        package foreign.custom;
                        @org.jspecify.annotations.NullMarked @org.jspecify.annotations.NullUnmarked
                        public class Dual { public static String[] target = new String[]{"safe"}; }
                        """),
                java.util.Map.entry("foreign/scopes/Unmarked.java", """
                        package foreign.scopes;
                        @org.jspecify.annotations.NullUnmarked public class Unmarked { public static String[] target = new String[]{"safe"}; }
                        """),
                java.util.Map.entry("foreign/scopes/child/UnmarkedByParent.java", """
                        package foreign.scopes.child;
                        public class UnmarkedByParent { public static String[] target = new String[]{"safe"}; }
                        """));
        Path librarySource = Files.createDirectories(tmp.resolve("library-src"));
        java.util.ArrayList<String> compile = new java.util.ArrayList<>(List.of("--release", "21", "-proc:none",
                "-cp", String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList()),
                "-d", classes.toString()));
        for (var entry : javaSources.entrySet()) {
            Path file = librarySource.resolve(entry.getKey());
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue());
            compile.add(file.toString());
        }
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, compile.toArray(String[]::new)));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"package_marked", "marked_error", "foreign.scopes.Plain.target = Probe.nullable!!; return \"safe\""},
                new String[] {"metadata_top", "ok", "foreign.scopes.KotlinLike.target = Probe.nullable!!; return \"safe\""},
                new String[] {"metadata_nested", "ok", "foreign.scopes.KotlinLike.Nested.target = Probe.nullable!!; return \"safe\""},
                new String[] {"inner_marked_overrides_metadata", "marked_error", "foreign.scopes.KotlinLike.Marked.target = Probe.nullable!!; return \"safe\""},
                new String[] {"top_marked_overrides_metadata", "marked_error", "foreign.scopes.MarkedKotlin.target = Probe.nullable!!; return \"safe\""},
                new String[] {"top_marked_nested", "marked_error", "foreign.scopes.MarkedKotlin.Nested.target = Probe.nullable!!; return \"safe\""},
                new String[] {"metadata_only_on_member", "marked_error", "foreign.scopes.Plain.NestedMetadata.target = Probe.nullable!!; return \"safe\""},
                new String[] {"metadata_lookalike", "marked_error", "foreign.scopes.Lookalike.target = Probe.nullable!!; return \"safe\""},
                new String[] {"scope_marker_lookalike", "ok", "foreign.custom.MarkedLookalike.target = Probe.nullable!!; return \"safe\""},
                new String[] {"dual_under_marked_package", "marked_error", "foreign.scopes.Dual.target = Probe.nullable!!; return \"safe\""},
                new String[] {"dual_under_unmarked_package", "ok", "foreign.custom.Dual.target = Probe.nullable!!; return \"safe\""},
                new String[] {"unmarked_overrides_package", "ok", "foreign.scopes.Unmarked.target = Probe.nullable!!; return \"safe\""},
                new String[] {"parent_package_not_inherited", "ok", "foreign.scopes.child.UnmarkedByParent.target = Probe.nullable!!; return \"safe\""},
                new String[] {"kotlin_source_trust_retained", "ok", "foreign.scopes.Plain.target = foreign.custom.KotlinUnmarked.source!!; return \"safe\""},
                new String[] {"explicit_component_in_metadata", "marked_error", "foreign.scopes.KotlinLike.explicit = Probe.nullable!!; return \"safe\""});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.Arrays\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        for (var entry : javaSources.entrySet()) {
                            Path file = work.resolve("src").resolve(entry.getKey());
                            Files.createDirectories(file.getParent());
                            Files.writeString(file, entry.getValue());
                        }
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = test[1].equals("ok") || test[1].equals("default_error") && !nullAway;
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if ((test[1].equals("array_error") || test[1].equals("marked_error") && !nullAway) && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL102") && d.message().contains("requires a non-null element at this array level"))) {
                        failures.add(label + ": expected the array-field write diagnostic, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void markedArrayStoresRespectConcreteDefaults(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import org.jspecify.annotations.*;
                @NullUnmarked public class Probe {
                 public static @NonNull String @NonNull [] source = new String[]{"safe"};
                 public static @Nullable String @NonNull [] nullable = new String[]{null};
                 @NullMarked public static class Marked {
                  public static String[] target = new String[]{"safe"};
                  public static @Nullable String[] maybe = new String[]{null};
                  public static String @Nullable [] nullableRoot = new String[]{"safe"};
                  public static String[][] matrix = new String[][]{{"safe"}};
                  public static String[] @Nullable [] rows = new String[][]{null};
                  public static String[] @Nullable [] rowSource = new String[][]{null};
                  public static @Nullable String[][] leaves = new String[][]{{null}};
                  public static @Nullable String[][] leafSource = new String[][]{{null}};
                  public static int[][] ints = new int[][]{{1}};
                  public static int[] @Nullable [] intRows = new int[][]{null};
                  public static int[] @Nullable [] intRowSource = new int[][]{null};
                  public static int[][] intSource = new int[][]{{1}};
                  @NullUnmarked public static class Escape {
                   public static String[] target = new String[]{"safe"};
                   @NullMarked public static class Remarked { public static String[] target = new String[]{"safe"}; }
                  }
                 }
                 @NullMarked public static class MarkedParent { public static String[] inherited = new String[]{"safe"}; }
                 @NullUnmarked public static class UnmarkedChild extends MarkedParent {}
                 @NullUnmarked public static class UnmarkedParent { public static String[] inherited = new String[]{"safe"}; }
                 @NullMarked public static class MarkedChild extends UnmarkedParent {}
                 @NullUnmarked public static class HidingChild extends MarkedParent { public static String[] inherited = new String[]{"safe"}; }
                 @NullMarked public static class Generic<T extends @Nullable Object> {
                  public T[] bare;
                  public @Nullable T[] maybe;
                  public Generic(T[] data) { bare = data; maybe = data; }
                 }
                 public static @NonNull Generic<@Nullable String> generic() { return new Generic<>(new String[]{null}); }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"marked_bad", "marked_error", "Probe.Marked.target = Probe.nullable!!; return Arrays.asList(Probe.Marked.target!!).get(0).trim()"},
                new String[] {"marked_safe", "ok", "Probe.Marked.target = Probe.source!!; return Arrays.asList(Probe.Marked.target!!).get(0).trim()"},
                new String[] {"nullable_elements", "ok", "Probe.Marked.maybe = Probe.nullable!!; return Arrays.asList(Probe.Marked.maybe!!).get(0)?.trim() ?: \"safe\""},
                new String[] {"nullable_elements_nonnull_rhs", "ok", "Probe.Marked.maybe = Probe.source!!; return Arrays.asList(Probe.Marked.maybe!!).get(0)?.trim() ?: \"safe\""},
                new String[] {"nullable_root_null", "ok", "Probe.Marked.nullableRoot = null; return \"safe\""},
                new String[] {"nullable_root_child_bad", "marked_error", "Probe.Marked.nullableRoot = Probe.nullable!!; return \"safe\""},
                new String[] {"nullable_row_bad", "marked_error", "Probe.Marked.matrix = Probe.Marked.rows!!; return \"safe\""},
                new String[] {"nullable_leaf_bad", "marked_error", "Probe.Marked.matrix = Probe.Marked.leaves!!; return \"safe\""},
                new String[] {"nullable_row_target", "ok", "Probe.Marked.rows = Probe.Marked.rowSource!!; return if (Probe.Marked.rows!!.length == 1) \"safe\" else \"bad\""},
                new String[] {"nullable_row_still_nonnull_leaf", "marked_error", "Probe.Marked.rows = Probe.Marked.leaves!!; return \"safe\""},
                new String[] {"nullable_leaf_target", "ok", "Probe.Marked.leaves = Probe.Marked.leafSource!!; return if (Probe.Marked.leaves!!.length == 1) \"safe\" else \"bad\""},
                new String[] {"primitive_row_bad", "marked_error", "Probe.Marked.ints = Probe.Marked.intRows!!; return \"safe\""},
                new String[] {"primitive_row_safe", "ok", "Probe.Marked.ints = Probe.Marked.intSource!!; return if (Probe.Marked.ints!!.length == 1) \"safe\" else \"bad\""},
                new String[] {"nullable_primitive_row_target", "ok", "Probe.Marked.intRows = Probe.Marked.intRowSource!!; return if (Probe.Marked.intRows!!.length == 1) \"safe\" else \"bad\""},
                new String[] {"scope_escape", "ok", "Probe.Marked.Escape.target = Probe.nullable!!; return \"safe\""},
                new String[] {"scope_remarked", "marked_error", "Probe.Marked.Escape.Remarked.target = Probe.nullable!!; return \"safe\""},
                new String[] {"declared_marked_receiver_unmarked", "marked_error", "Probe.UnmarkedChild.inherited = Probe.nullable!!; return \"safe\""},
                new String[] {"declared_unmarked_receiver_marked", "ok", "Probe.MarkedChild.inherited = Probe.nullable!!; return \"safe\""},
                new String[] {"hidden_unmarked_field", "ok", "Probe.HidingChild.inherited = Probe.nullable!!; return \"safe\""},
                new String[] {"generic_nullable_binding", "default_error", "val p = Probe.generic(); p.bare = Probe.nullable!!; return Arrays.asList(p.bare!!).get(0)?.trim() ?: \"safe\""},
                new String[] {"generic_nullable_use", "ok", "val p = Probe.generic(); p.maybe = Probe.nullable!!; return Arrays.asList(p.maybe!!).get(0)?.trim() ?: \"safe\""});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.Arrays\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = test[1].equals("ok") || test[1].equals("default_error") && !nullAway;
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if ((test[1].equals("array_error") || test[1].equals("marked_error") && !nullAway) && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL102") && d.message().contains("requires a non-null element at this array level"))) {
                        failures.add(label + ": expected the array-field write diagnostic, got " + result.diagnostics());
                    }
                    if (test[1].equals("default_error") && nullAway && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL102")
                            && d.message().equals("type mismatch: expected `T []`, found `String? []`"))) {
                        failures.add(label + ": expected the retained generic-array mismatch, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void runtimeArrayIdentitiesKeepWriterUnknownEvidence(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import org.jspecify.annotations.*;
                import axl.lang.Nulls.Typed;
                @NullUnmarked public class Probe {
                 public static @NonNull String @NonNull [] nn = new String[]{"safe"};
                 public static @NonNull String @NonNull [] source = new String[]{"safe"};
                 public static String @NonNull [] unknown = new String[]{null};
                 public static String @NonNull [] unknownSafe = new String[]{"safe"};
                 public static @Nullable String @NonNull [] nullable = new String[]{null};
                 public static @NonNull Object @NonNull [] objects = new Object[]{"safe"};
                 public static @Nullable String @NonNull [] @NonNull [] rows = new String[][]{{null}};
                 @NullMarked public static class Marked { public static String[] source = new String[]{"safe"}; }
                 @NullMarked public static class Validated { public String[] value() { return new String[]{"safe"}; } }
                 public static @NonNull Validated typed(String[] ignored) { return new Validated(); }
                 public static class RuntimeLookalike {
                  public static @NonNull Typed<@NonNull String @NonNull []> typed(String[] ignored) {
                   return axl.lang.Nulls.typed(new String[]{"safe"});
                  }
                 }
                }
                """);
        Path impostor = tmp.resolve("Impostor.java");
        Files.writeString(impostor, """
                package axl.lang;
                import org.jspecify.annotations.*;
                @NullMarked public class Impostor {
                 public static String[] box(String[] ignored) { return new String[]{"safe"}; }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString(), impostor.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"typed_unqualified_unknown", "jar_unknown", "Probe.nn = Nulls.typed(Probe.unknown!!).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_unqualified_safe_unknown", "jar_unknown", "Probe.nn = Nulls.typed(Probe.unknownSafe!!).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_unqualified_nonnull", "ok", "Probe.nn = Nulls.typed(Probe.source!!).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_unqualified_nullable", "nullable_error", "Probe.nn = Nulls.typed(Probe.nullable!!).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_qualified_unknown", "jar_unknown", "Probe.nn = axl.lang.Nulls.typed(Probe.unknown!!).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_qualified_safe_unknown", "jar_unknown", "Probe.nn = axl.lang.Nulls.typed(Probe.unknownSafe!!).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_qualified_nonnull", "ok", "Probe.nn = axl.lang.Nulls.typed(Probe.source!!).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_qualified_nullable", "nullable_error", "Probe.nn = axl.lang.Nulls.typed(Probe.nullable!!).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_trusted", "ok", "Probe.nn = Nulls.typed(Probe.unknown!!).value()!!; return \"safe\"", "trust"},
                new String[] {"typed_relaxed", "ok", "Probe.nn = Nulls.typed(Probe.unknown!!).value()!!; return \"safe\"", "relaxed"},
                new String[] {"typed_classdir", "ok", "Probe.nn = Nulls.typed(Probe.unknown!!).value()!!; return \"safe\"", "classdir"},
                new String[] {"typed_default_source", "ok", "Probe.nn = Nulls.typed(Probe.Marked.source!!).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_unqualified_unknown", "jar_unknown", "Probe.nn = Nulls.inferred(Probe.unknown!!).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_unqualified_safe_unknown", "jar_unknown", "Probe.nn = Nulls.inferred(Probe.unknownSafe!!).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_unqualified_nonnull", "ok", "Probe.nn = Nulls.inferred(Probe.source!!).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_unqualified_nullable", "nullable_error", "Probe.nn = Nulls.inferred(Probe.nullable!!).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_qualified_unknown", "jar_unknown", "Probe.nn = axl.lang.Nulls.inferred(Probe.unknown!!).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_qualified_safe_unknown", "jar_unknown", "Probe.nn = axl.lang.Nulls.inferred(Probe.unknownSafe!!).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_qualified_nonnull", "ok", "Probe.nn = axl.lang.Nulls.inferred(Probe.source!!).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_qualified_nullable", "nullable_error", "Probe.nn = axl.lang.Nulls.inferred(Probe.nullable!!).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_trusted", "ok", "Probe.nn = Nulls.inferred(Probe.unknown!!).value()!!; return \"safe\"", "trust"},
                new String[] {"inferred_relaxed", "ok", "Probe.nn = Nulls.inferred(Probe.unknown!!).value()!!; return \"safe\"", "relaxed"},
                new String[] {"inferred_classdir", "ok", "Probe.nn = Nulls.inferred(Probe.unknown!!).value()!!; return \"safe\"", "classdir"},
                new String[] {"inferred_default_source", "ok", "Probe.nn = Nulls.inferred(Probe.Marked.source!!).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"box_unqualified_unknown", "jar_unknown", "Probe.nn = Nulls.box(Probe.unknown!!)!!; return \"safe\"", "normal"},
                new String[] {"box_unqualified_safe_unknown", "jar_unknown", "Probe.nn = Nulls.box(Probe.unknownSafe!!)!!; return \"safe\"", "normal"},
                new String[] {"box_unqualified_nonnull", "ok", "Probe.nn = Nulls.box(Probe.source!!)!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"box_unqualified_nullable", "nullable_error", "Probe.nn = Nulls.box(Probe.nullable!!)!!; return \"safe\"", "normal"},
                new String[] {"box_qualified_unknown", "jar_unknown", "Probe.nn = axl.lang.Nulls.box(Probe.unknown!!)!!; return \"safe\"", "normal"},
                new String[] {"box_qualified_safe_unknown", "jar_unknown", "Probe.nn = axl.lang.Nulls.box(Probe.unknownSafe!!)!!; return \"safe\"", "normal"},
                new String[] {"box_qualified_nonnull", "ok", "Probe.nn = axl.lang.Nulls.box(Probe.source!!)!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"box_qualified_nullable", "nullable_error", "Probe.nn = axl.lang.Nulls.box(Probe.nullable!!)!!; return \"safe\"", "normal"},
                new String[] {"box_trusted", "ok", "Probe.nn = Nulls.box(Probe.unknown!!)!!; return \"safe\"", "trust"},
                new String[] {"box_relaxed", "ok", "Probe.nn = Nulls.box(Probe.unknown!!)!!; return \"safe\"", "relaxed"},
                new String[] {"box_classdir", "ok", "Probe.nn = Nulls.box(Probe.unknown!!)!!; return \"safe\"", "classdir"},
                new String[] {"box_default_source", "ok", "Probe.nn = Nulls.box(Probe.Marked.source!!)!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"array_result_alias", "jar_unknown", "val xs = Nulls.typed(Probe.unknown!!).value()!!; Probe.nn = xs; return \"safe\"", "normal"},
                new String[] {"parenthesized_factory", "jar_unknown", "Probe.nn = (Nulls.typed(Probe.unknown!!)).value()!!; return \"safe\"", "normal"},
                new String[] {"nested_identities", "jar_unknown", "Probe.nn = Nulls.box(Nulls.inferred(Nulls.typed(Probe.unknown!!).value()!!).value()!!)!!; return \"safe\"", "normal"},
                new String[] {"covariant_depth_stop", "ok", "Probe.objects = Nulls.box(Probe.rows!!)!!; return \"safe\"", "normal"},
                new String[] {"wrapper_alias_strict_jar", "jar_unknown", "val wrapper = Nulls.typed(Probe.unknown!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"present_deferred", "ok", "Probe.nn = Nulls.present(Probe.unknown!!).value()!!; return \"safe\"", "normal"},
                new String[] {"foreign_factory_sanitizer", "ok", "Probe.nn = Probe.typed(Probe.unknown!!).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"runtime_accessor_wrong_factory", "ok", "Probe.nn = Probe.RuntimeLookalike.typed(Probe.unknown!!).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"runtime_package_impostor", "ok", "Probe.nn = axl.lang.Impostor.box(Probe.unknown!!)!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.Arrays\nimport java.util.function.Supplier\n" + "import axl.lang.Nulls\n" + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                        Path runtimePackage = Files.createDirectories(work.resolve("src/axl/lang"));
                        Files.copy(impostor, runtimePackage.resolve("Impostor.java"));
                    }
                    String mode = test[3];
                    boolean strictMode = !mode.equals("relaxed");
                    boolean unknownRejected = test[1].equals("jar_unknown") && binary && strictMode;
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(mode.equals("classdir") ? classes : library) : List.of())
                            .strictNull(strictMode).trust(mode.equals("trust") ? List.of("foreign") : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = !unknownRejected && !test[1].equals("nullable_error");
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (unknownRejected && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL104")
                            && d.message().startsWith("an array element comes from Java code without nullness annotations, but Java field `")
                            && d.message().endsWith("requires a non-null element at this array level"))) {
                        failures.add(label + ": expected writer-local UNKNOWN diagnostic, got " + result.diagnostics());
                    }
                    if (test[1].equals("nullable_error") && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL102") && d.message().contains("an array element may be null"))) {
                        failures.add(label + ": expected retained Nullable diagnostic, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), (mode.equals("classdir") ? classes : library).toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void stableRuntimeWrapperAliasesKeepWriterUnknownEvidence(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import org.jspecify.annotations.*;
                import axl.lang.Nulls.Typed;
                @NullUnmarked public class Probe {
                 public static @NonNull String @NonNull [] nn = new String[]{"safe"};
                 public static @NonNull String @NonNull [] source = new String[]{"safe"};
                 public static String @NonNull [] unknown = new String[]{null};
                 public static String @NonNull [] unknownSafe = new String[]{"safe"};
                 public static @Nullable String @NonNull [] nullable = new String[]{null};
                 public static @NonNull Object @NonNull [] objects = new Object[]{"safe"};
                 public static @Nullable String @NonNull [] @NonNull [] rows = new String[][]{{null}};
                 @NullMarked public static class Marked { public static String[] source = new String[]{"safe"}; }
                 @NullMarked public static class Validated { public String[] value() { return new String[]{"safe"}; } }
                 public static @NonNull Validated typed(String[] ignored) { return new Validated(); }
                 public static class RuntimeLookalike {
                  public static @NonNull Typed<@NonNull String @NonNull []> typed(String[] ignored) {
                   return axl.lang.Nulls.typed(new String[]{"safe"});
                  }
                 }
                }
                """);
        Path impostor = tmp.resolve("Impostor.java");
        Files.writeString(impostor, """
                package axl.lang;
                import org.jspecify.annotations.*;
                @NullMarked public class Impostor {
                 public static String[] box(String[] ignored) { return new String[]{"safe"}; }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString(), impostor.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"typed_Nulls_unknown", "jar_unknown", "val wrapper = Nulls.typed(Probe.unknown!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_Nulls_unknownSafe", "jar_unknown", "val wrapper = Nulls.typed(Probe.unknownSafe!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_Nulls_source", "ok", "val wrapper = Nulls.typed(Probe.source!!); Probe.nn = wrapper.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_Nulls_nullable", "nullable_error", "val wrapper = Nulls.typed(Probe.nullable!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_Nulls_Marked_source", "ok", "val wrapper = Nulls.typed(Probe.Marked.source!!); Probe.nn = wrapper.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_axl_lang_Nulls_unknown", "jar_unknown", "val wrapper = axl.lang.Nulls.typed(Probe.unknown!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_axl_lang_Nulls_unknownSafe", "jar_unknown", "val wrapper = axl.lang.Nulls.typed(Probe.unknownSafe!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_axl_lang_Nulls_source", "ok", "val wrapper = axl.lang.Nulls.typed(Probe.source!!); Probe.nn = wrapper.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_axl_lang_Nulls_nullable", "nullable_error", "val wrapper = axl.lang.Nulls.typed(Probe.nullable!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_axl_lang_Nulls_Marked_source", "ok", "val wrapper = axl.lang.Nulls.typed(Probe.Marked.source!!); Probe.nn = wrapper.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_Nulls_unknown", "jar_unknown", "val wrapper = Nulls.inferred(Probe.unknown!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_Nulls_unknownSafe", "jar_unknown", "val wrapper = Nulls.inferred(Probe.unknownSafe!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_Nulls_source", "ok", "val wrapper = Nulls.inferred(Probe.source!!); Probe.nn = wrapper.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_Nulls_nullable", "nullable_error", "val wrapper = Nulls.inferred(Probe.nullable!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_Nulls_Marked_source", "ok", "val wrapper = Nulls.inferred(Probe.Marked.source!!); Probe.nn = wrapper.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_axl_lang_Nulls_unknown", "jar_unknown", "val wrapper = axl.lang.Nulls.inferred(Probe.unknown!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_axl_lang_Nulls_unknownSafe", "jar_unknown", "val wrapper = axl.lang.Nulls.inferred(Probe.unknownSafe!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_axl_lang_Nulls_source", "ok", "val wrapper = axl.lang.Nulls.inferred(Probe.source!!); Probe.nn = wrapper.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_axl_lang_Nulls_nullable", "nullable_error", "val wrapper = axl.lang.Nulls.inferred(Probe.nullable!!); Probe.nn = wrapper.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_axl_lang_Nulls_Marked_source", "ok", "val wrapper = axl.lang.Nulls.inferred(Probe.Marked.source!!); Probe.nn = wrapper.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_alias_chain", "jar_unknown", "val a = Nulls.typed(Probe.unknown!!); val b = a; val c = b; Probe.nn = c.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_reassigned", "ok", "var w = Nulls.typed(Probe.unknown!!); w = Nulls.typed(Probe.source!!); Probe.nn = w.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_asserted_receiver_strict_jar", "jar_unknown", "val w = Nulls.typed(Probe.unknownSafe!!); Probe.nn = w!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_trust", "ok", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = w.value()!!; return \"safe\"", "trust"},
                new String[] {"typed_classdir", "ok", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = w.value()!!; return \"safe\"", "classdir"},
                new String[] {"typed_relaxed", "ok", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = w.value()!!; return \"safe\"", "relaxed"},
                new String[] {"inferred_alias_chain", "jar_unknown", "val a = Nulls.inferred(Probe.unknown!!); val b = a; val c = b; Probe.nn = c.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_reassigned", "ok", "var w = Nulls.inferred(Probe.unknown!!); w = Nulls.inferred(Probe.source!!); Probe.nn = w.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_asserted_receiver_strict_jar", "jar_unknown", "val w = Nulls.inferred(Probe.unknownSafe!!); Probe.nn = w!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_trust", "ok", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = w.value()!!; return \"safe\"", "trust"},
                new String[] {"inferred_classdir", "ok", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = w.value()!!; return \"safe\"", "classdir"},
                new String[] {"inferred_relaxed", "ok", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = w.value()!!; return \"safe\"", "relaxed"},
                new String[] {"wrapper_array_alias", "jar_unknown", "val w = Nulls.typed(Probe.unknown!!); val xs = w.value()!!; Probe.nn = xs; return \"safe\"", "normal"},
                new String[] {"mutable_unassigned", "jar_unknown", "var w = Nulls.typed(Probe.unknown!!); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"parenthesized_initializer", "jar_unknown", "val w = (Nulls.typed(Probe.unknown!!)); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"parenthesized_receiver", "jar_unknown", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = (w).value()!!; return \"safe\"", "normal"},
                new String[] {"array_input_alias", "jar_unknown", "val xs = Probe.unknown!!; val w = Nulls.typed(xs); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"nested_array_identity", "jar_unknown", "val w = Nulls.typed(Nulls.box(Probe.unknown!!)!!); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"wrapper_chain", "jar_unknown", "val w = Nulls.typed(Probe.unknown!!); val v = Nulls.inferred(w.value()!!); Probe.nn = v.value()!!; return \"safe\"", "normal"},
                new String[] {"nested_value_box", "jar_unknown", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = Nulls.box(w.value()!!)!!; return \"safe\"", "normal"},
                new String[] {"covariant_depth_stop", "ok", "val w = Nulls.typed(Probe.rows!!); Probe.objects = w.value()!!; return \"safe\"", "normal"},
                new String[] {"foreign_accessor", "ok", "val w = Probe.typed(Probe.unknown!!); Probe.nn = w.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"foreign_factory", "ok", "val w = Probe.RuntimeLookalike.typed(Probe.unknown!!); Probe.nn = w.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"conditional_wrapper", "ok", "val w = if (flag) Nulls.typed(Probe.unknownSafe!!) else Nulls.typed(Probe.source!!); Probe.nn = w.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"present_wrapper", "ok", "val w = Nulls.present(Probe.unknownSafe!!); Probe.nn = w.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_constructor", "ok", "val w = Nulls.Typed(Probe.unknownSafe!!); Probe.nn = w.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_constructor", "ok", "val w = Nulls.Inferred(Probe.unknownSafe!!); Probe.nn = w.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.Arrays\nimport java.util.function.Supplier\n" + "import axl.lang.Nulls\n" + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                        Path runtimePackage = Files.createDirectories(work.resolve("src/axl/lang"));
                        Files.copy(impostor, runtimePackage.resolve("Impostor.java"));
                    }
                    String mode = test[3];
                    boolean strictMode = !mode.equals("relaxed");
                    boolean unknownRejected = test[1].equals("jar_unknown") && binary && strictMode;
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(mode.equals("classdir") ? classes : library) : List.of())
                            .strictNull(strictMode).trust(mode.equals("trust") ? List.of("foreign") : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = !unknownRejected && !test[1].equals("nullable_error");
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (unknownRejected && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL104")
                            && d.message().startsWith("an array element comes from Java code without nullness annotations, but Java field `")
                            && d.message().endsWith("requires a non-null element at this array level"))) {
                        failures.add(label + ": expected writer-local UNKNOWN diagnostic, got " + result.diagnostics());
                    }
                    if (test[1].equals("nullable_error") && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL102") && d.message().contains("an array element may be null"))) {
                        failures.add(label + ": expected retained Nullable diagnostic, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), (mode.equals("classdir") ? classes : library).toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void assertedRuntimeWrappersKeepWriterUnknownEvidence(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import org.jspecify.annotations.*;
                import axl.lang.Nulls.Typed;
                import axl.lang.Nulls.Inferred;
                @NullUnmarked public class Probe {
                 public static @NonNull String @NonNull [] nn = new String[]{"safe"};
                 public static @NonNull String @NonNull [] source = new String[]{"safe"};
                 public static String @NonNull [] unknown = new String[]{null};
                 public static String @NonNull [] unknownSafe = new String[]{"safe"};
                 public static @Nullable String @NonNull [] nullable = new String[]{null};
                 public static @NonNull Object @NonNull [] objects = new Object[]{"safe"};
                 public static @Nullable String @NonNull [] @NonNull [] rows = new String[][]{{null}};
                 @NullMarked public static class Marked { public static String[] source = new String[]{"safe"}; }
                 public static class RootLookalike {
                  public static @NonNull Typed<@NonNull String @NonNull []> requireNonNull(Typed<?> ignored) {
                   return axl.lang.Nulls.typed(new String[]{"safe"});
                  }
                  public static @NonNull Inferred<@NonNull String @NonNull []> sure(Inferred<?> ignored) {
                   return axl.lang.Nulls.inferred(new String[]{"safe"});
                  }
                 }
                 @NullMarked public static class Validated { public String[] value() { return new String[]{"safe"}; } }
                 public static @NonNull Validated typed(String[] ignored) { return new Validated(); }
                 public static class RuntimeLookalike {
                  public static @NonNull Typed<@NonNull String @NonNull []> typed(String[] ignored) {
                   return axl.lang.Nulls.typed(new String[]{"safe"});
                  }
                 }
                }
                """);
        Path impostor = tmp.resolve("Impostor.java");
        Files.writeString(impostor, """
                package axl.lang;
                import org.jspecify.annotations.*;
                @NullMarked public class Impostor {
                 public static String[] box(String[] ignored) { return new String[]{"safe"}; }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString(), impostor.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"typed_bang_receiver_unknown", "jar_unknown", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = (w)!!.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_bang_receiver_unknownSafe", "jar_unknown", "val w = Nulls.typed(Probe.unknownSafe!!); Probe.nn = (w)!!.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_bang_receiver_source", "ok", "val w = Nulls.typed(Probe.source!!); Probe.nn = (w)!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_bang_receiver_nullable", "nullable_error", "val w = Nulls.typed(Probe.nullable!!); Probe.nn = (w)!!.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_bang_initializer_unknown", "jar_unknown", "val w = (Nulls.typed(Probe.unknown!!))!!; Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_bang_initializer_unknownSafe", "jar_unknown", "val w = (Nulls.typed(Probe.unknownSafe!!))!!; Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_sure_receiver_unknown", "jar_unknown", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = Nulls.sure(w).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_sure_receiver_unknownSafe", "jar_unknown", "val w = Nulls.typed(Probe.unknownSafe!!); Probe.nn = Nulls.sure(w).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_sure_receiver_source", "ok", "val w = Nulls.typed(Probe.source!!); Probe.nn = Nulls.sure(w).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_sure_receiver_nullable", "nullable_error", "val w = Nulls.typed(Probe.nullable!!); Probe.nn = Nulls.sure(w).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_sure_initializer_unknown", "jar_unknown", "val w = Nulls.sure(Nulls.typed(Probe.unknown!!)); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_sure_initializer_unknownSafe", "jar_unknown", "val w = Nulls.sure(Nulls.typed(Probe.unknownSafe!!)); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_objects_receiver_unknown", "jar_unknown", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = java.util.Objects.requireNonNull(w).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_objects_receiver_unknownSafe", "jar_unknown", "val w = Nulls.typed(Probe.unknownSafe!!); Probe.nn = java.util.Objects.requireNonNull(w).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_objects_receiver_source", "ok", "val w = Nulls.typed(Probe.source!!); Probe.nn = java.util.Objects.requireNonNull(w).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_objects_receiver_nullable", "nullable_error", "val w = Nulls.typed(Probe.nullable!!); Probe.nn = java.util.Objects.requireNonNull(w).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_objects_initializer_unknown", "jar_unknown", "val w = java.util.Objects.requireNonNull(Nulls.typed(Probe.unknown!!)); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_objects_initializer_unknownSafe", "jar_unknown", "val w = java.util.Objects.requireNonNull(Nulls.typed(Probe.unknownSafe!!)); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_objects_message_receiver", "jar_unknown", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = java.util.Objects.requireNonNull(w, \"wrapper\").value()!!; return \"safe\"", "normal"},
                new String[] {"typed_objects_message_initializer", "jar_unknown", "val w = java.util.Objects.requireNonNull(Nulls.typed(Probe.unknown!!), \"wrapper\"); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_stacked_alias", "jar_unknown", "val a = Nulls.typed(Probe.unknown!!); val b = Nulls.sure(a); val c = java.util.Objects.requireNonNull(b); Probe.nn = (c!!)!!.value()!!; return \"safe\"", "normal"},
                new String[] {"typed_array_alias", "jar_unknown", "val w = Nulls.typed(Probe.unknown!!); val xs = w!!.value()!!; Probe.nn = xs; return \"safe\"", "normal"},
                new String[] {"typed_qualified", "jar_unknown", "val w = axl.lang.Nulls.typed(Probe.unknown!!); Probe.nn = axl.lang.Nulls.sure(w).value()!!; return \"safe\"", "normal"},
                new String[] {"typed_reassigned", "ok", "var w = Nulls.typed(Probe.unknown!!); w = Nulls.typed(Probe.source!!); Probe.nn = w!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_trust", "ok", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = w!!.value()!!; return \"safe\"", "trust"},
                new String[] {"typed_classdir", "ok", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = w!!.value()!!; return \"safe\"", "classdir"},
                new String[] {"typed_relaxed", "ok", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = w!!.value()!!; return \"safe\"", "relaxed"},
                new String[] {"inferred_bang_receiver_unknown", "jar_unknown", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = (w)!!.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_bang_receiver_unknownSafe", "jar_unknown", "val w = Nulls.inferred(Probe.unknownSafe!!); Probe.nn = (w)!!.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_bang_receiver_source", "ok", "val w = Nulls.inferred(Probe.source!!); Probe.nn = (w)!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_bang_receiver_nullable", "nullable_error", "val w = Nulls.inferred(Probe.nullable!!); Probe.nn = (w)!!.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_bang_initializer_unknown", "jar_unknown", "val w = (Nulls.inferred(Probe.unknown!!))!!; Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_bang_initializer_unknownSafe", "jar_unknown", "val w = (Nulls.inferred(Probe.unknownSafe!!))!!; Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_sure_receiver_unknown", "jar_unknown", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = Nulls.sure(w).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_sure_receiver_unknownSafe", "jar_unknown", "val w = Nulls.inferred(Probe.unknownSafe!!); Probe.nn = Nulls.sure(w).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_sure_receiver_source", "ok", "val w = Nulls.inferred(Probe.source!!); Probe.nn = Nulls.sure(w).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_sure_receiver_nullable", "nullable_error", "val w = Nulls.inferred(Probe.nullable!!); Probe.nn = Nulls.sure(w).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_sure_initializer_unknown", "jar_unknown", "val w = Nulls.sure(Nulls.inferred(Probe.unknown!!)); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_sure_initializer_unknownSafe", "jar_unknown", "val w = Nulls.sure(Nulls.inferred(Probe.unknownSafe!!)); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_objects_receiver_unknown", "jar_unknown", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = java.util.Objects.requireNonNull(w).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_objects_receiver_unknownSafe", "jar_unknown", "val w = Nulls.inferred(Probe.unknownSafe!!); Probe.nn = java.util.Objects.requireNonNull(w).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_objects_receiver_source", "ok", "val w = Nulls.inferred(Probe.source!!); Probe.nn = java.util.Objects.requireNonNull(w).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_objects_receiver_nullable", "nullable_error", "val w = Nulls.inferred(Probe.nullable!!); Probe.nn = java.util.Objects.requireNonNull(w).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_objects_initializer_unknown", "jar_unknown", "val w = java.util.Objects.requireNonNull(Nulls.inferred(Probe.unknown!!)); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_objects_initializer_unknownSafe", "jar_unknown", "val w = java.util.Objects.requireNonNull(Nulls.inferred(Probe.unknownSafe!!)); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_objects_message_receiver", "jar_unknown", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = java.util.Objects.requireNonNull(w, \"wrapper\").value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_objects_message_initializer", "jar_unknown", "val w = java.util.Objects.requireNonNull(Nulls.inferred(Probe.unknown!!), \"wrapper\"); Probe.nn = w.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_stacked_alias", "jar_unknown", "val a = Nulls.inferred(Probe.unknown!!); val b = Nulls.sure(a); val c = java.util.Objects.requireNonNull(b); Probe.nn = (c!!)!!.value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_array_alias", "jar_unknown", "val w = Nulls.inferred(Probe.unknown!!); val xs = w!!.value()!!; Probe.nn = xs; return \"safe\"", "normal"},
                new String[] {"inferred_qualified", "jar_unknown", "val w = axl.lang.Nulls.inferred(Probe.unknown!!); Probe.nn = axl.lang.Nulls.sure(w).value()!!; return \"safe\"", "normal"},
                new String[] {"inferred_reassigned", "ok", "var w = Nulls.inferred(Probe.unknown!!); w = Nulls.inferred(Probe.source!!); Probe.nn = w!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"inferred_trust", "ok", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = w!!.value()!!; return \"safe\"", "trust"},
                new String[] {"inferred_classdir", "ok", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = w!!.value()!!; return \"safe\"", "classdir"},
                new String[] {"inferred_relaxed", "ok", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = w!!.value()!!; return \"safe\"", "relaxed"},
                new String[] {"covariant_depth_stop", "ok", "val w = Nulls.typed(Probe.rows!!); Probe.objects = w!!.value()!!; return \"safe\"", "normal"},
                new String[] {"marked_source", "ok", "val w = Nulls.inferred(Probe.Marked.source!!); Probe.nn = Nulls.sure(w).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"foreign_require_sanitizer", "ok", "val w = Nulls.typed(Probe.unknown!!); Probe.nn = Probe.RootLookalike.requireNonNull(w).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"foreign_sure_sanitizer", "ok", "val w = Nulls.inferred(Probe.unknown!!); Probe.nn = Probe.RootLookalike.sure(w).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"present_retained", "ok", "val w = Nulls.present(Probe.unknownSafe!!); Probe.nn = w!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"constructor_retained", "ok", "val w = Nulls.Typed(Probe.unknownSafe!!); Probe.nn = w!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"conditional_retained", "ok", "val w = if (flag) Nulls.typed(Probe.unknownSafe!!) else Nulls.typed(Probe.source!!); Probe.nn = w!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"foreign_accessor", "ok", "val w = Probe.typed(Probe.unknown!!); Probe.nn = w!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"foreign_factory", "ok", "val w = Probe.RuntimeLookalike.typed(Probe.unknown!!); Probe.nn = w!!.value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.Arrays\nimport java.util.function.Supplier\n" + "import axl.lang.Nulls\n" + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                        Path runtimePackage = Files.createDirectories(work.resolve("src/axl/lang"));
                        Files.copy(impostor, runtimePackage.resolve("Impostor.java"));
                    }
                    String mode = test[3];
                    boolean strictMode = !mode.equals("relaxed");
                    boolean unknownRejected = test[1].equals("jar_unknown") && binary && strictMode;
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(mode.equals("classdir") ? classes : library) : List.of())
                            .strictNull(strictMode).trust(mode.equals("trust") ? List.of("foreign") : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = !unknownRejected && !test[1].equals("nullable_error");
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (unknownRejected && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL104")
                            && d.message().startsWith("an array element comes from Java code without nullness annotations, but Java field `")
                            && d.message().endsWith("requires a non-null element at this array level"))) {
                        failures.add(label + ": expected writer-local UNKNOWN diagnostic, got " + result.diagnostics());
                    }
                    if (test[1].equals("nullable_error") && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL102") && d.message().contains("an array element may be null"))) {
                        failures.add(label + ": expected retained Nullable diagnostic, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), (mode.equals("classdir") ? classes : library).toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void externalArrayFieldUnknownsStayLocalToWrites(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.Function;
                import org.jspecify.annotations.*;
                @NullUnmarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe<T extends @Nullable Object> {
                 public static @NonNull String @NonNull [] nn = new String[]{"safe"};
                 public static @NonNull String @NonNull [] source = new String[]{"safe"};
                 public static String @NonNull [] unknown = new String[]{null};
                 public static String[] bareRoot = new String[]{null};
                 public static String @NonNull [] unknownSafe = new String[]{"safe"};
                 public static @Nullable String @NonNull [] nullable = new String[]{null};
                 public static @Nullable String @NonNull [] maybe = new String[]{null};
                 public String @NonNull [] instanceUnknown = new String[]{null};
                 public @NonNull String[] instanceNN = new String[]{"safe"};
                 public static @NonNull String @NonNull [] @NonNull [] matrix = new String[][]{{"safe"}};
                 public static String @NonNull [] @NonNull [] unknownLeaf = new String[][]{{null}};
                 public static @NonNull String @NonNull [] [] unknownRows = new String[][]{null};
                 public static @Nullable String @NonNull [] @NonNull [] nonnullRows = new String[][]{{null}};
                 public static @NonNull Object @NonNull [] objects = new Object[]{"safe"};
                 public static int @NonNull [] ints = new int[]{1};
                 public static int @NonNull [] intSource = new int[]{1};
                 public static @NonNull List<@Nullable String> @NonNull [] lists = new List[]{Arrays.asList((String)null)};
                 public static List<@Nullable String> @NonNull [] unknownLists = new List[]{Arrays.asList((String)null)};
                 public static @NonNull Function<@NonNull String,@NonNull String> @NonNull [] functions = new Function[]{(Function<String,String>)x->x.trim()};
                 public @NonNull T @NonNull [] genericNN = (T[])new String[]{"safe"};
                 @NullMarked public static class Marked { public static String[] source = new String[]{"safe"}; }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"root_nn_unknown", "jar_unknown", "Probe.nn = Probe.unknown!!; return \"safe\"", "normal"},
                new String[] {"bare_root_unknown", "jar_unknown", "Probe.nn = Probe.bareRoot!!; return \"safe\"", "normal"},
                new String[] {"instance_unknown", "jar_unknown", "val p = Probe<String>(); Probe.nn = p.instanceUnknown!!; return \"safe\"", "normal"},
                new String[] {"stable_alias_unknown", "jar_unknown", "val xs = Probe.unknown!!; Probe.nn = xs; return \"safe\"", "normal"},
                new String[] {"alias_chain_unknown", "jar_unknown", "val xs = Probe.unknown!!; val ys = xs; Probe.nn = ys; return \"safe\"", "normal"},
                new String[] {"require_nonnull_unknown", "jar_unknown", "Probe.nn = java.util.Objects.requireNonNull(Probe.unknown); return \"safe\"", "normal"},
                new String[] {"explicit_nn_static", "ok", "Probe.nn = Probe.source!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"explicit_nn_instance", "ok", "val p = Probe<String>(); Probe.nn = p.instanceNN!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"marked_default_source", "ok", "Probe.nn = Probe.Marked.source!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"known_nullable", "nullable_error", "Probe.nn = Probe.nullable!!; return \"safe\"", "normal"},
                new String[] {"nullable_target", "ok", "Probe.maybe = Probe.unknown!!; return Arrays.asList(Probe.maybe!!).get(0)?.trim() ?: \"safe\"", "normal"},
                new String[] {"unknown_leaf", "jar_unknown", "Probe.matrix = Probe.unknownLeaf!!; return \"safe\"", "normal"},
                new String[] {"unknown_row", "jar_unknown", "Probe.matrix = Probe.unknownRows!!; return \"safe\"", "normal"},
                new String[] {"primitive_leaf", "ok", "Probe.ints = Probe.intSource!!; return if (Probe.ints.length == 1) \"safe\" else \"bad\"", "normal"},
                new String[] {"covariance_depth_stop", "ok", "Probe.objects = Probe.nonnullRows!!; return \"safe\"", "normal"},
                new String[] {"nonnull_generic_leaf_root", "ok", "Probe.objects = Probe.lists!!; return \"safe\"", "normal"},
                new String[] {"unknown_generic_leaf_root", "jar_unknown", "Probe.objects = Probe.unknownLists!!; return \"safe\"", "normal"},
                new String[] {"nonnull_callback_leaf_root", "ok", "Probe.objects = Probe.functions!!; return \"safe\"", "normal"},
                new String[] {"reassigned_alias_safe", "ok", "var xs = Probe.unknown!!; xs = Probe.source!!; Probe.nn = xs; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"typed_identity_strict_jar", "jar_unknown", "Probe.nn = Nulls.typed(Probe.unknownSafe).value()!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"generic_binding_retained", "ok", "val p = Probe<String>(); Probe.nn = p.genericNN!!; return Arrays.asList(Probe.nn!!).get(0).trim()", "normal"},
                new String[] {"relaxed_unknown", "ok", "Probe.nn = Probe.unknown!!; return \"safe\"", "relaxed"},
                new String[] {"trusted_unknown", "ok", "Probe.nn = Probe.unknown!!; return \"safe\"", "trust"},
                new String[] {"class_directory_owned", "ok", "Probe.nn = Probe.unknown!!; return \"safe\"", "classdir"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.Arrays\nimport java.util.function.Supplier\n" + "import axl.lang.Nulls\n" + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    String mode = test[3];
                    boolean strictMode = !mode.equals("relaxed");
                    boolean unknownRejected = test[1].equals("jar_unknown") && binary && strictMode;
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(mode.equals("classdir") ? classes : library) : List.of())
                            .strictNull(strictMode).trust(mode.equals("trust") ? List.of("foreign") : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = !unknownRejected && !test[1].equals("nullable_error");
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (unknownRejected && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL104")
                            && d.message().startsWith("an array element comes from Java code without nullness annotations, but Java field `")
                            && d.message().endsWith("requires a non-null element at this array level"))) {
                        failures.add(label + ": expected writer-local UNKNOWN diagnostic, got " + result.diagnostics());
                    }
                    if (test[1].equals("nullable_error") && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL102") && d.message().contains("an array element may be null"))) {
                        failures.add(label + ": expected retained Nullable diagnostic, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), (mode.equals("classdir") ? classes : library).toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void arrayFieldStoresKeepExplicitNonNullComponents(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import org.jspecify.annotations.*;
                @NullUnmarked public class Probe<T extends @Nullable Object> {
                 public static @NonNull String @NonNull [] strict = new String[]{"safe"};
                 public static @NonNull String @NonNull [] source = new String[]{"safe"};
                 public static @Nullable String @NonNull [] nullable = new String[]{null};
                 public static @Nullable String @NonNull [] nullableSource = new String[]{null};
                 public static @NonNull String @Nullable [] nullableRoot = new String[]{"safe"};
                 public static String @NonNull [] bare = new String[]{"safe"};
                 public static String @NonNull [] unknown = new String[]{null};
                 public static @Nullable @NonNull String @NonNull [] conflict = new String[]{null};
                 public static @Nullable @NonNull String @NonNull [] conflictSource = new String[]{null};
                 public static @NonNull Object @NonNull [] objects = new Object[]{"safe"};
                 public static @NonNull Object @NonNull [] @NonNull [] strictDeep = new Object[][]{{"safe"}};
                 public static @Nullable String @NonNull [] @NonNull [] nullableDeep = new String[][]{{null}};
                 public static @Nullable String @NonNull [] @NonNull [] deepSource = new String[][]{{null}};
                 public static @NonNull String @NonNull [] @Nullable [] nullableRows = new String[][]{null};
                 public static @NonNull String @NonNull [] @Nullable [] rowSource = new String[][]{null};
                 public static int @NonNull [] primitive = new int[]{1};
                 public static int @NonNull [] primitiveSource = new int[]{1};
                 public static @Nullable @NonNull int @NonNull [] primitiveMisuse = new int[]{1};
                 public @NonNull T @NonNull [] item;
                 public @Nullable T @NonNull [] maybe;
                 public T @NonNull [] bareItem;
                 public Probe(@NonNull T[] safe, @Nullable T[] nullable) { item = safe; maybe = nullable; bareItem = safe; }
                 public static @NonNull Probe<@Nullable String> box() { return new Probe<>(new String[]{"safe"}, new String[]{null}); }
                 @NullMarked public static class Marked {
                  public @NonNull String[] item = new String[]{"safe"};
                  public @Nullable String[] maybe = new String[]{null};
                 }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"static_bad", "array_error", "Probe.strict = Probe.nullable!!; return Arrays.asList(Probe.strict!!).get(0).trim()"},
                new String[] {"alias_bad", "array_error", "val xs = Probe.nullable!!; Probe.strict = xs; return \"safe\""},
                new String[] {"chain_bad", "array_error", "val xs = Probe.nullable!!; val ys = xs; Probe.strict = ys; return \"safe\""},
                new String[] {"conditional_bad", "array_error", "val xs = if (flag) Probe.nullable!! else Probe.source!!; Probe.strict = xs; return \"safe\""},
                new String[] {"static_safe", "ok", "Probe.strict = Probe.source!!; return Arrays.asList(Probe.strict!!).get(0).trim()"},
                new String[] {"nullable_target_safe", "ok", "Probe.nullable = Probe.source!!; return Arrays.asList(Probe.nullable!!).get(0)?.trim() ?: \"safe\""},
                new String[] {"nullable_elements_safe", "ok", "Probe.nullable = Probe.nullableSource!!; return Arrays.asList(Probe.nullable!!).get(0)?.trim() ?: \"safe\""},
                new String[] {"root_null_bad", "root_error", "Probe.strict = null; return \"safe\""},
                new String[] {"root_null_allowed", "ok", "Probe.nullableRoot = null; return \"safe\""},
                new String[] {"nullable_root_child_bad", "array_error", "Probe.nullableRoot = Probe.nullable!!; return \"safe\""},
                new String[] {"bare_target_retained", "ok", "Probe.bare = Probe.nullable!!; return \"safe\""},
                new String[] {"conflicting_target", "ok", "Probe.conflict = Probe.nullable!!; return \"safe\""},
                new String[] {"covariant_bad", "array_error", "Probe.objects = Probe.nullable!!; return \"safe\""},
                new String[] {"depth_stop_safe", "ok", "Probe.objects = Probe.deepSource!!; return if (Arrays.asList(Probe.objects!!).get(0)!!.getClass().isArray()) \"safe\" else \"bad\""},
                new String[] {"nested_leaf_bad", "array_error", "Probe.strictDeep = Probe.deepSource!!; return \"safe\""},
                new String[] {"nested_row_bad", "array_error", "Probe.strictDeep = Probe.rowSource!!; return \"safe\""},
                new String[] {"nested_nullable_row", "ok", "Probe.nullableRows = Probe.rowSource!!; return if (Probe.nullableRows!!.length == 1) \"safe\" else \"bad\""},
                new String[] {"nested_nullable_leaf", "ok", "Probe.nullableDeep = Probe.deepSource!!; return if (Probe.nullableDeep!!.length == 1) \"safe\" else \"bad\""},
                new String[] {"primitive", "ok", "Probe.primitive = Probe.primitiveSource!!; return if (Probe.primitive.length == 1) \"safe\" else \"bad\""},
                new String[] {"primitive_annotation_misuse", "ok", "Probe.primitiveMisuse = Probe.primitiveSource!!; return if (Probe.primitiveMisuse.length == 1) \"safe\" else \"bad\""},
                new String[] {"generic_bad", "array_error", "val p = Probe.box(); p.item = p.maybe!!; return \"safe\""},
                new String[] {"generic_safe", "ok", "val p = Probe.box(); p.item = Probe.source!!; return if (p.item!!.length == 1) \"safe\" else \"bad\""},
                new String[] {"generic_bare_retained", "ok", "val p = Probe.box(); p.bareItem = p.maybe!!; return \"safe\""},
                new String[] {"marked_bad", "marked_error", "val p = Probe.Marked(); p.item = Probe.nullable!!; return \"safe\""},
                new String[] {"marked_safe", "ok", "val p = Probe.Marked(); p.item = Probe.source!!; return if (p.item!!.length == 1) \"safe\" else \"bad\""},
                new String[] {"marked_nullable", "ok", "val p = Probe.Marked(); p.maybe = Probe.nullable!!; return if (p.maybe!!.length == 1) \"safe\" else \"bad\""},
                new String[] {"conflicting_source_bad", "array_error", "Probe.strict = Probe.conflictSource!!; return \"safe\""},
                new String[] {"unknown_rhs_strict_jar", "jar_unknown", "Probe.strict = Probe.unknown!!; return \"safe\""});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.Arrays\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = test[1].equals("ok") || test[1].equals("jar_unknown") && !binary;
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if ((test[1].equals("array_error") || test[1].equals("marked_error") && !nullAway) && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL102") && d.message().contains("requires a non-null element at this array level"))) {
                        failures.add(label + ": expected the array-field write diagnostic, got " + result.diagnostics());
                    }
                    if (test[1].equals("jar_unknown") && binary && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.code().id().equals("AXL104") && d.message().contains("an array element comes from Java code"))) {
                        failures.add(label + ": expected strict JAR element provenance, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void arrayFieldChildrenRetainNullableEvidence(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.Function;
                import org.jspecify.annotations.*;
                @NullUnmarked public class Probe<T extends @Nullable Object> {
                 public static @Nullable String @NonNull [] nullable = new String[]{null};
                 public static @NonNull String @NonNull [] safe = new String[]{"safe"};
                 public static @NonNull String @Nullable [] nullRoot = null;
                 public static @NonNull String @NonNull [] @Nullable [] nullInner = new String[][]{null};
                 public static @Nullable String @NonNull [] @NonNull [] deep = new String[][]{{null}};
                 public static @Nullable int @NonNull [] annotatedPrimitive = new int[]{1};
                 public static int @NonNull [] primitive = new int[]{1};
                 public @Nullable T @NonNull [] item;
                 public Probe(T[] values) { item = values; }
                 public static @NonNull Probe<@Nullable String> box() { return new Probe<>(new String[]{null}); }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"direct", "error", "return Arrays.asList(Probe.nullable).get(0).trim()"},
                new String[] {"asserted", "error", "return Arrays.asList(Probe.nullable!!).get(0).trim()"},
                new String[] {"alias", "error", "val a = Probe.nullable!!; val b = a; return Arrays.asList(b).get(0).trim()"},
                new String[] {"handled", "ok", "return Arrays.asList(Probe.nullable!!).get(0)?.trim() ?: \"safe\""},
                new String[] {"typed_bad", "error", "val a: List<String> = Arrays.asList(Probe.nullable!!); return a.get(0).trim()"},
                new String[] {"typed_safe", "ok", "val a: List<String?> = Arrays.asList(Probe.nullable!!); return a.get(0)?.trim() ?: \"safe\""},
                new String[] {"safe", "ok", "return Arrays.asList(Probe.safe!!).get(0).trim()"},
                new String[] {"null_root", "error", "return if (Probe.nullRoot.length == 1) \"safe\" else \"bad\""},
                new String[] {"null_inner", "error", "return if (Arrays.asList(Probe.nullInner!!).get(0).length == 1) \"safe\" else \"bad\""},
                new String[] {"inner_handled", "ok", "val inner = Arrays.asList(Probe.nullInner!!).get(0); if (inner == null) { return \"safe\" }; return if (inner.length == 0) \"safe\" else \"bad\""},
                new String[] {"deep", "error", "return Arrays.asList(Arrays.asList(Probe.deep!!).get(0)!!).get(0).trim()"},
                new String[] {"deep_handled", "ok", "return Arrays.asList(Arrays.asList(Probe.deep!!).get(0)!!).get(0)?.trim() ?: \"safe\""},
                new String[] {"generic", "error", "val p = Probe.box(); return Arrays.asList(p.item!!).get(0).trim()"},
                new String[] {"generic_handled", "ok", "val p = Probe.box(); return Arrays.asList(p.item!!).get(0)?.trim() ?: \"safe\""},
                new String[] {"primitive", "ok", "return if (Probe.primitive.length == 1) \"safe\" else \"bad\""},
                new String[] {"assigned", "error", "var a = Probe.safe!!; a = Probe.nullable!!; return Arrays.asList(a).get(0).trim()"},
                new String[] {"conditional", "error", "val a = if (flag) Probe.nullable!! else Probe.safe!!; return Arrays.asList(a).get(0).trim()"},
                new String[] {"primitive_annotation", "ok", "return if (Probe.annotatedPrimitive.length == 1) \"safe\" else \"bad\""},
                new String[] {"compound_root", "jar_supplemental_error", "return if (Probe.nullable.length == 1) \"safe\" else \"bad\""},
                new String[] {"imported", "error", "return Arrays.asList(nullable!!).get(0).trim()", "import val foreign.Probe.nullable"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.Arrays\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = test[1].equals("ok")
                            || test[1].equals("jar_supplemental_error") && (!binary || nullAway);
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (test[1].equals("jar_supplemental_error") && binary && !nullAway && !result.success()
                            && result.diagnostics().stream().noneMatch(d -> d.isError() && d.code().id().equals("AXL104")
                            && d.message().contains("comes from Java code without nullness annotations"))) {
                        failures.add(label + ": expected retained root-provenance refusal, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void fieldRootsKeepReadAndWriteContracts(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.function.Function;
                import java.util.List;
                import org.jspecify.annotations.*;
                @NullUnmarked public class Probe<T extends @Nullable Object> {
                 public static @NonNull String plainNN = "safe";
                 public static @Nullable String plainNull = null;
                 public static String unknown = "safe";
                 public @NonNull T item;
                 public @Nullable T maybe;
                 public T bare;
                 public Probe(T value) { item = java.util.Objects.requireNonNull(value); maybe = null; bare = value; }
                 public static @Nullable String @NonNull [] arrayNN = new String[]{null};
                 public static @NonNull String @Nullable [] arrayNull = null;
                 public static @NonNull Function<@Nullable String,@NonNull String> callback = new Function<>() {
                  public @NonNull String apply(@Nullable String x) { return "safe"; }
                  public @NonNull String toString() { return "safe"; }
                 };
                 public static @NonNull Function<@NonNull String,@NonNull String> strictCallback = x -> x.trim();
                 public static @NonNull Function<@Nullable String,@Nullable String> nullableResult = x -> null;
                 public static @Nullable Function<@Nullable String,@NonNull String> nullCallback = null;
                 public static class Bound<F extends @NonNull Function<@Nullable String,@NonNull String>> { public F item; }

                 @NullMarked public static class Marked<T extends @Nullable Object> { public @NonNull T item; public Marked(T x) { item = java.util.Objects.requireNonNull(x); } }
                 public static @Nullable @NonNull String conflict = null;
                 public static java.util.@NonNull List<@Nullable String> nullableList = java.util.Arrays.asList((String)null);
                 public static java.util.@NonNull List<@NonNull String> safeList = java.util.List.of("safe");
                 public static java.util.@NonNull List<String> bareList = java.util.Arrays.asList((String)null);
                 public static class PlainList extends java.util.ArrayList<String> { public PlainList() { add(null); } }
                 public static class MaybeList extends java.util.ArrayList<@Nullable String> { public MaybeList() { add(null); } }
                 public static @NonNull PlainList plainSubclass = new PlainList();
                 public static @NonNull MaybeList maybeSubclass = new MaybeList();

                 public static @NonNull Integer boxed = 1;
                 public static @NonNull Object object = "safe";
                 public static int @NonNull [] primitiveArray = new int[]{1};
                 public static int @NonNull [] [] multiArray = new int[][]{{1}};
                 public static @Nullable int nullablePrimitive = 1;
                 public static @NonNull int nonnullPrimitive = 1;
                 public static @NonNull List rawList = java.util.List.of("safe");
                 public static class Parent { public @NonNull String text() { return "safe"; } }
                 public static class Child extends Parent {}
                 public static @NonNull Child child = new Child();
                 public static class Value implements Comparable<Value> {
                  public @NonNull String text() { return "safe"; }
                  public int compareTo(Value other) { return 0; }
                 }
                 public static @NonNull Value scalar = new Value();
                 @SuppressWarnings("rawtypes") public static class RawComparable implements Comparable {
                  public @NonNull String text() { return "safe"; }
                  public int compareTo(Object other) { return 0; }
                 }
                 public static @NonNull RawComparable rawComparable = new RawComparable();
                 public static class OtherComparable implements Comparable<String> {
                  public @NonNull String text() { return "safe"; }
                  public int compareTo(String other) { return 0; }
                 }
                 public static @NonNull OtherComparable otherComparable = new OtherComparable();
                 public static @NonNull Runnable action = () -> {};
                 @NullMarked public static String take(java.util.function.Function<@Nullable String,String> f) { return f.apply(null); }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"plain_nn", "ok", "return Probe.plainNN.trim()"},
                new String[] {"plain_typed", "ok", "val text: String = Probe.plainNN; return text.trim()"},
                new String[] {"plain_alias", "ok", "val text = Probe.plainNN; return text.trim()"},
                new String[] {"generic_nn", "ok", "val p: Probe<String?> = Probe<String?>(\"safe\"); return p.item.trim()"},
                new String[] {"generic_alias", "ok", "val p: Probe<String?> = Probe<String?>(\"safe\"); val text = p.item; return text.trim()"},
                new String[] {"generic_typed", "ok", "val p: Probe<String?> = Probe<String?>(\"safe\"); val text: String = p.item; return text.trim()"},
                new String[] {"generic_marked", "ok", "val p = Probe.Marked<String?>(\"safe\"); return p.item.trim()"},
                new String[] {"boxed", "ok", "return if (Probe.boxed.intValue() == 1) \"safe\" else \"bad\""},
                new String[] {"object", "ok", "return Probe.object.toString().trim()"},
                new String[] {"simple_parent", "ok", "return Probe.child.text().trim()"},
                new String[] {"comparable_self", "ok", "return Probe.scalar.text().trim()"},
                new String[] {"primitive_array", "ok", "return if (Probe.primitiveArray.length == 1) \"safe\" else \"bad\""},
                new String[] {"nullable_plain", "error", "return Probe.plainNull.trim()"},
                new String[] {"generic_nullable", "error", "val p: Probe<String?> = Probe<String?>(\"safe\"); return p.maybe.trim()"},
                new String[] {"generic_bare", "error", "val p: Probe<String?> = Probe<String?>(\"safe\"); return p.bare.trim()"},
                new String[] {"unknown_root", "jar_error", "return Probe.unknown.trim()"},
                new String[] {"nullable_array", "error", "return if (Probe.arrayNull.length == 1) \"safe\" else \"bad\""},
                new String[] {"reference_array", "jar_supplemental_error", "return if (Probe.arrayNN.length == 1) \"safe\" else \"bad\""},
                new String[] {"multi_array", "jar_supplemental_error", "return if (Probe.multiArray.length == 1) \"safe\" else \"bad\""},
                new String[] {"list_compound", "jar_supplemental_error", "return if (Probe.nullableList.size() == 1) \"safe\" else \"bad\""},
                new String[] {"raw_list", "jar_supplemental_error", "return if (Probe.rawList.size() == 1) \"safe\" else \"bad\""},
                new String[] {"callback_compound", "jar_supplemental_error", "return Probe.callback.toString().trim()"},
                new String[] {"functional_interface", "jar_supplemental_error", "Probe.action.run(); return \"safe\""},
                new String[] {"generic_parent", "jar_supplemental_error", "return if (Probe.plainSubclass.size() == 1) \"safe\" else \"bad\""},
                new String[] {"raw_comparable", "jar_supplemental_error", "return Probe.rawComparable.text().trim()"},
                new String[] {"other_comparable", "jar_supplemental_error", "return Probe.otherComparable.text().trim()"},
                new String[] {"nullable_callback", "error", "return if (Probe.nullCallback.equals(Probe.callback)) \"safe\" else \"bad\""},
                new String[] {"write_static_null", "error", "Probe.plainNN = null; return \"safe\""},
                new String[] {"write_generic_null", "error", "val p: Probe<String?> = Probe<String?>(\"safe\"); p.item = null; return \"safe\""},
                new String[] {"write_marked_null", "error", "val p = Probe.Marked<String?>(\"safe\"); p.item = null; return \"safe\""},
                new String[] {"write_nullable_rhs", "error", "Probe.plainNN = Probe.plainNull; return \"safe\""},
                new String[] {"write_unknown_rhs", "jar_error", "Probe.plainNN = Probe.unknown; return Probe.plainNN.trim()"},
                new String[] {"write_static_safe", "ok", "Probe.plainNN = \"safe\"; return Probe.plainNN.trim()"},
                new String[] {"write_generic_safe", "ok", "val p: Probe<String?> = Probe<String?>(\"safe\"); p.item = \"safe\"; return p.item.trim()"},
                new String[] {"write_marked_safe", "ok", "val p = Probe.Marked<String?>(\"safe\"); p.item = \"safe\"; return p.item.trim()"},
                new String[] {"write_asserted_unknown", "ok", "Probe.plainNN = Probe.unknown!!; return Probe.plainNN.trim()"},
                new String[] {"write_nullable_control", "ok", "Probe.plainNull = null; return \"safe\""},
                new String[] {"write_unknown_control", "ok", "Probe.unknown = null; return \"safe\""},
                new String[] {"write_conflict_control", "ok", "Probe.conflict = null; return \"safe\""},
                new String[] {"read_conflict", "error", "return Probe.conflict.trim()"},
                new String[] {"write_array_null", "error", "Probe.arrayNN = null; return \"safe\""},
                new String[] {"write_list_null", "error", "Probe.nullableList = null; return \"safe\""},
                new String[] {"write_callback_null", "error", "Probe.callback = null; return \"safe\""},
                new String[] {"nullable_primitive_misuse", "ok", "return if (Probe.nullablePrimitive == 1) \"safe\" else \"bad\""},
                new String[] {"nonnull_primitive_misuse", "ok", "return if (Probe.nonnullPrimitive == 1) \"safe\" else \"bad\""},
                new String[] {"generic_branch", "ok", "val p: Probe<String?> = Probe<String?>(\"safe\"); if (flag) { val text = p.item.trim(); if (text != \"safe\") { return \"bad\" }; }; return p.item.trim()"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_error") && !binary
                            || test[1].equals("jar_supplemental_error") && (!binary || nullAway);
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (test[1].equals("jar_supplemental_error") && binary && !nullAway && !result.success()
                            && result.diagnostics().stream().noneMatch(d -> d.isError() && d.code().id().equals("AXL104")
                            && d.message().contains("comes from Java code without nullness annotations"))) {
                        failures.add(label + ": expected retained root-provenance refusal, got " + result.diagnostics());
                    }
                    if (optional && !result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.message().contains("the stored callback cannot accept the consumer's input nullability"))) {
                        failures.add(label + ": expected existing input-proof refusal, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void unmarkedCallbackFactoriesKeepExplicitScalarResults(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.function.Function;
                import java.util.List;
                import org.jspecify.annotations.*;
                @NullUnmarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@NonNull String>> F explicit(T seed) { return (F)(Function<T,@NonNull String>)x->"safe"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> F bare(T seed) { return (F)(Function<T,String>)x->"safe"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String>> F nullable(T seed) { return (F)(Function<T,@Nullable String>)x->null; }
                 public static <T extends @Nullable Object,F extends Function<T,@NonNull String>> F unknownInput(T seed) { return (F)(Function<T,@NonNull String>)x->"safe"; }
                 @NullMarked public static String take(Function<@Nullable String,String> f) { return f.apply(null); }
                 @NullMarked public static String takeNullable(Function<@Nullable String,@Nullable String> f) { return f.apply(null)==null ? "safe":"bad"; }

                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@NonNull String>> @NonNull F rooted(T seed) { return (F)(Function<T,@NonNull String>)x->"safe"; }
                 public static <F extends Function<@Nullable String,@NonNull String>> F fixed() { return (F)(Function<String,@NonNull String>)x->"safe"; }
                 public static <T extends @Nullable Object,F extends Function<@NonNull T,@NonNull String>> F strict(T seed) { return (F)(Function<T,@NonNull String>)x->x.toString(); }
                 public static <F extends Function<@Nullable String,@NonNull String>> F preserve(F f) { return f; }
                 public static Function<@NonNull String,@NonNull String> narrow() { return x->x.trim(); }
                 public static <F extends Function<@Nullable String,@NonNull String>> F written() { return (F)(Function<String,@NonNull String>)x->"safe"; }
                 @NullMarked public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> F marked(T seed) { return (F)(Function<T,String>)x->"safe"; }
                 public interface NNOverride<T extends @Nullable Object> extends Function<@Nullable T,@Nullable String> { @Override @NonNull String apply(@Nullable T x); }
                 public static <T extends @Nullable Object,F extends NNOverride<T>> F override(T seed) { return (F)(NNOverride<T>)x->"safe"; }
                 public interface NullableOverride<T extends @Nullable Object> extends Function<@Nullable T,@NonNull String> { @Override @Nullable String apply(@Nullable T x); }
                 public static <T extends @Nullable Object,F extends NullableOverride<T>> F nullableOverride(T seed) { return (F)(NullableOverride<T>)x->null; }
                 public static <F extends Function<@Nullable String,@NonNull List>> F rawRows() { return (F)(Function<String,List>)x->List.of(); }
                 @NullMarked public static String takeRows(Function<@Nullable String,List> f) { f.apply(null).size(); return "safe"; }
                 public static <F extends Function<@Nullable List<@Nullable String>,@NonNull String>> F nested() { return (F)(Function<List<@Nullable String>,@NonNull String>)x->"safe"; }
                 @NullMarked public static String takeNested(Function<@Nullable List<@Nullable String>,String> f) { return f.apply(null); }
                 @NullUnmarked public static class Use { public Use(Function<@Nullable String,@NonNull String> f) { f.apply(null).length(); } }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"asserted", "ok", "return Probe.take(Probe.explicit(\"seed\")!!)!!"},
                new String[] {"rooted", "ok", "return Probe.take(Probe.rooted(\"seed\")!!)!!"},
                new String[] {"fixed", "ok", "return Probe.take(Probe.fixed()!!)!!"},
                new String[] {"typed", "ok", "val f: Function<String?,String> = Probe.explicit(\"seed\")!!; return Probe.take(f)!!"},
                new String[] {"typed_assignment", "ok", "var f: Function<String?,String> = Probe.explicit(\"seed\")!!; f = Probe.explicit(\"other\")!!; return Probe.take(f)!!"},
                new String[] {"marked", "ok", "return Probe.take(Probe.marked(\"seed\"))!!"},
                new String[] {"constructor", "ok", "val use = Probe.Use(Probe.explicit(\"seed\")!!); return \"safe\""},
                new String[] {"written_nullable", "ok", "return Probe.take(Probe.written<Function<String?,String>>()!!)!!"},
                new String[] {"raw_result", "supported_ok", "return Probe.takeRows(Probe.rawRows()!!)!!"},
                new String[] {"nested_input", "supported_ok", "return Probe.takeNested(Probe.nested()!!)!!"},
                new String[] {"bare", "supported_ok", "return Probe.take(Probe.bare(\"seed\")!!)!!"},
                new String[] {"nullable", "supported_ok", "return Probe.takeNullable(Probe.nullable(\"seed\")!!)!!"},
                new String[] {"unknown_input", "supported_ok", "return Probe.take(Probe.unknownInput(\"seed\")!!)!!"},
                new String[] {"strict", "error", "return Probe.take(Probe.strict(\"seed\")!!)!!"},
                new String[] {"argument_f", "error", "return Probe.take(Probe.preserve(Probe.narrow())!!)!!"},
                new String[] {"written_nonnull", "error", "return Probe.take(Probe.written<Function<String,String>>()!!)!!"},
                new String[] {"unknown_callback_root", "jar_error", "return Probe.take(Probe.explicit(\"seed\"))!!"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_error") && !binary;
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (optional && !result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.message().contains("the stored callback cannot accept the consumer's input nullability"))) {
                        failures.add(label + ": expected existing input-proof refusal, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void openCallbackContainersKeepExplicitNullableRoots(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,G @Nullable []>> F array(T seed) { return (F)(Function<T,G[]>)x->null; }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,@Nullable List<G>>> F list(T seed) { return (F)(Function<T,List<G>>)x->null; }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,G[]>> F arrayGood(T seed) { return (F)(Function<T,G[]>)x->(G[])new Supplier[]{()->"safe"}; }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,List<G>>> F listGood(T seed) { return (F)(Function<T,List<G>>)x->List.of((G)(Supplier<String>)()->"safe"); }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,@Nullable G[]>> F arrayChild(T seed) { return (F)(Function<T,G[]>)x->(G[])new Supplier[]{null}; }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,List<@Nullable G>>> F listChild(T seed) { return (F)(Function<T,List<G>>)x->Arrays.asList((G)null); }
                 public static String arrayTake(Function<@Nullable String,Supplier<String>[]> f) { f.apply(null).getClass(); return "safe"; }
                 public static String listTake(Function<@Nullable String,List<Supplier<String>>> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public static String arrayExplicit(Function<@Nullable String,Supplier<String> @NonNull []> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public static String listExplicit(Function<@Nullable String,@NonNull List<Supplier<String>>> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public static <R> String arrayGeneric(Function<@Nullable String,@NonNull R> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public static <R extends List<Supplier<String>>> String listGeneric(Function<@Nullable String,@NonNull R> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public static <R> String arrayWild(Function<@Nullable String,? extends @NonNull R> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public static <R extends List<Supplier<String>>> String listWild(Function<@Nullable String,? extends @NonNull R> f) { f.apply(null).getClass(); return "safe"; }
                 public static String arrayNullable(Function<@Nullable String,Supplier<String> @Nullable []> f) { return f.apply(null)==null ? "safe":"bad"; }
                 public static String listNullable(Function<@Nullable String,@Nullable List<Supplier<String>>> f) { return f.apply(null)==null ? "safe":"bad"; }
                 @NullUnmarked public static String arrayUnknown(Function<@Nullable String,Supplier<String>[]> f) { return f.apply(null)==null ? "safe":"bad"; }
                 @NullUnmarked public static String listUnknown(Function<@Nullable String,List<Supplier<String>>> f) { return f.apply(null)==null ? "safe":"bad"; }
                 public static String arrayElements(Function<@Nullable String,@Nullable Supplier<String>[]> f) { return f.apply(null)[0]==null ? "safe":"bad"; }
                 public static String listElements(Function<@Nullable String,List<@Nullable Supplier<String>>> f) { return f.apply(null).get(0)==null ? "safe":"bad"; }
                 public static <G extends Supplier<String>,F extends Function<@Nullable String,@Nullable List<G>>> F preserveList(F f) { return f; }
                 public static Function<@Nullable String,List<Supplier<String>>> narrowList() { return x->List.of(()->"safe"); }
                 public static <G extends Supplier<String>,F extends Function<@Nullable String,@Nullable List<G>>> F writtenList() { return (F)(Object)(Function<String,List<Supplier<String>>>)x->List.of(()->"safe"); }
                 public interface NNList<G extends Supplier<String>> extends Function<@Nullable String,@Nullable List<G>> { @Override @NonNull List<G> apply(@Nullable String s); }
                 public static <G extends Supplier<String>,F extends NNList<G>> F listOverride(G witness) { return (F)(NNList<G>)x->List.of(witness); }
                 public static <G extends Supplier<String>> String listOverrideTake(NNList<G> f) { f.apply(null).getClass(); return "safe"; }
                 public interface NNArray extends Function<@Nullable String,Supplier<String> @Nullable []> { @Override Supplier<String>[] apply(@Nullable String s); }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,G @Nullable []>> F arrayTargetOverride(T seed) { return (F)(Object)(NNArray)x->new Supplier[]{()->"safe"}; }
                 public static String arrayOverrideTake(NNArray f) { f.apply(null).getClass(); return "safe"; }
                 public static Supplier<String> supplied() { return ()->"safe"; }
                 @NullUnmarked public static class ArrayUse { public ArrayUse(Function<@Nullable String,Supplier<String> @NonNull []> f) { f.apply(null).getClass(); } }
                 @NullUnmarked public static class ListUse { public ListUse(Function<@Nullable String,@NonNull List<Supplier<String>>> f) { f.apply(null).getClass(); } }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"array", "error", "return Probe.arrayTake(Probe.array(\"safe\"))!!"},
                new String[] {"list", "error", "return Probe.listTake(Probe.list(\"safe\"))!!"},
                new String[] {"array_explicit", "error", "return Probe.arrayExplicit(Probe.array(\"safe\"))!!"},
                new String[] {"list_explicit", "error", "return Probe.listExplicit(Probe.list(\"safe\"))!!"},
                new String[] {"array_generic", "error", "return Probe.arrayGeneric(Probe.array(\"safe\"))!!"},
                new String[] {"list_generic", "error", "return Probe.listGeneric(Probe.list(\"safe\"))!!"},
                new String[] {"array_wild", "error", "return Probe.arrayWild(Probe.array(\"safe\"))!!"},
                new String[] {"list_wild", "error", "return Probe.listWild(Probe.list(\"safe\"))!!"},
                new String[] {"alias", "error", "val a = Probe.list(\"safe\"); val b = a; return Probe.listExplicit(b)!!"},
                new String[] {"assertion", "error", "return Probe.arrayExplicit(Probe.array(\"safe\")!!)!!"},
                new String[] {"conditional", "error", "return Probe.listExplicit(if (flag) Probe.list(\"safe\") else Probe.listGood(\"safe\"))!!"},
                new String[] {"asserted_conditional", "error", "return Probe.arrayExplicit((if (flag) Probe.array(\"safe\") else Probe.arrayGood(\"safe\"))!!)!!"},
                new String[] {"array_ctor", "error", "val used = Probe.ArrayUse(Probe.array(\"safe\")); return \"safe\""},
                new String[] {"list_ctor", "error", "val used = Probe.ListUse(Probe.list(\"safe\")); return \"safe\""},
                new String[] {"array_child", "supported_ok", "return Probe.arrayElements(Probe.arrayChild(\"safe\"))!!"},
                new String[] {"list_child", "supported_ok", "return Probe.listElements(Probe.listChild(\"safe\"))!!"},
                new String[] {"array_nullable", "supported_ok", "return Probe.arrayNullable(Probe.array(\"safe\"))!!"},
                new String[] {"list_nullable", "supported_ok", "return Probe.listNullable(Probe.list(\"safe\"))!!"},
                new String[] {"array_unknown", "ok", "return Probe.arrayUnknown(Probe.array(\"safe\"))!!"},
                new String[] {"list_unknown", "ok", "return Probe.listUnknown(Probe.list(\"safe\"))!!"},
                new String[] {"known_F", "ok", "return Probe.listExplicit(Probe.preserveList(Probe.narrowList()))!!"},
                new String[] {"written_F", "ok", "return Probe.listExplicit(Probe.writtenList<Supplier<String>,Function<String?,List<Supplier<String>>>>())!!"},
                new String[] {"nonnull_override", "ok", "return Probe.listOverrideTake(Probe.listOverride(Probe.supplied()))!!"},
                new String[] {"nonnull_target_override", "ok", "return Probe.arrayOverrideTake(Probe.arrayTargetOverride(\"safe\"))!!"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_supplemental_ok");
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (optional && !result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && d.message().contains("the stored callback cannot accept the consumer's input nullability"))) {
                        failures.add(label + ": expected existing input-proof refusal, got " + result.diagnostics());
                    }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void openCallbackVariablesKeepExplicitNullableResults(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable Supplier<String>>> F higher(T seed) { return (F)(Function<T,Supplier<String>>)x->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,Supplier<@Nullable String>>> F payload(T seed) { return (F)(Function<T,Supplier<String>>)x->()->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,Supplier<String>>> F good(T seed) { return (F)(Function<T,Supplier<String>>)x->()->"safe"; }
                 public static <T extends @Nullable Object,F extends Supplier<@Nullable Supplier<String>>> F supplier(T seed) { return (F)(Supplier<Supplier<String>>)()->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable Function<String,String>>> F fn(T seed) { return (F)(Function<T,Function<String,String>>)x->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,Supplier<String> @Nullable []>> F array(T seed) { return (F)(Function<T,Supplier<String>[]>)x->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable Supplier<String>[]>> F elements(T seed) { return (F)(Function<T,Supplier<String>[]>)x->new Supplier[]{null}; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable List<Supplier<String>>>> F list(T seed) { return (F)(Function<T,List<Supplier<String>>>)x->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,List<@Nullable Supplier<String>>>> F listElements(T seed) { return (F)(Function<T,List<Supplier<String>>>)x->Arrays.asList((Supplier<String>)null); }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,@Nullable G>> F variable(T seed) { return (F)(Function<T,G>)x->null; }
                 public static <F extends Function<@Nullable String,@Nullable Supplier<String>>> F preserve(F f) { return f; }
                 public static Function<@Nullable String,Supplier<String>> narrow() { return x->()->"safe"; }
                 public static <F extends Function<@Nullable String,@Nullable Supplier<String>>> F written() { return (F)narrow(); }
                 public static String direct(Function<@Nullable String,Supplier<String>> f) { return f.apply(null).get(); }
                 @NullUnmarked public static String explicit(Function<@Nullable String,@NonNull Supplier<String>> f) { return f.apply(null).get(); }
                 @NullUnmarked public static <R extends Supplier<String>> String generic(Function<@Nullable String,@NonNull R> f) { return f.apply(null).get(); }
                 @NullUnmarked public static <R extends Supplier<String>> String wild(Function<@Nullable String,? extends @NonNull R> f) { return f.apply(null).get(); }
                 @NullUnmarked public static <R extends Supplier<String>> String safeButNN(Function<@Nullable String,@NonNull R> f) { return f.apply(null)==null ? "safe":"good"; }
                 @NullUnmarked public static <R extends Supplier<String>> String nullable(Function<@Nullable String,@Nullable R> f) { return f.apply(null)==null ? "safe":"good"; }
                 @NullUnmarked public static <R extends Supplier<String>> String bare(Function<@Nullable String,R> f) { return f.apply(null)==null ? "safe":"good"; }
                 @NullUnmarked public static <R extends Supplier<String>> String nullableWild(Function<@Nullable String,@Nullable ? extends @NonNull R> f) { return f.apply(null)==null ? "safe":"good"; }
                 public static String payloadTake(Function<@Nullable String,Supplier<@Nullable String>> f) { return f.apply(null).get()==null ? "safe":"good"; }
                 public static String supplierTake(Supplier<Supplier<String>> f) { return f.get().get(); }
                 public static String fnTake(Function<@Nullable String,Function<String,String>> f) { return f.apply(null).apply("safe"); }
                 public static String arrayTake(Function<@Nullable String,Supplier<String>[]> f) { return "size="+f.apply(null).length; }
                 public static String elementsTake(Function<@Nullable String,@Nullable Supplier<String>[]> f) { return f.apply(null)[0]==null ? "safe":"good"; }
                 public static String listTake(Function<@Nullable String,List<Supplier<String>>> f) { return "size="+f.apply(null).size(); }
                 public static String listElementsTake(Function<@Nullable String,List<@Nullable Supplier<String>>> f) { return f.apply(null).get(0)==null ? "safe":"good"; }
                 @NullUnmarked public interface NullableOverride<R> extends Function<@Nullable String,@NonNull R> { @Override @Nullable R apply(@Nullable String s); }
                 public static <F extends NullableOverride<Supplier<String>>> F override() { return (F)(NullableOverride<Supplier<String>>)x->null; }
                 @NullUnmarked public static <R> String overrideTake(NullableOverride<@NonNull R> f) { return f.apply(null)==null ? "safe":"good"; }
                 @NullUnmarked public static String inputUnmarked(Function<List<String>,@NonNull Supplier<String>> f) { return f.apply(List.of("safe")).get(); }
                 public static <F extends Function<List<String>,Supplier<String>>> F safeInput() { return (F)(Function<List<String>,Supplier<String>>)x->()->x.get(0); }
                 public interface Inherited<T extends @Nullable Object> extends Function<@Nullable T,@Nullable Supplier<String>> {}
                 public static <T extends @Nullable Object,F extends Inherited<T>> F inherited(T seed) { return (F)(Inherited<T>)x->null; }

                 public static Supplier<String> supplied() { return ()->"safe"; }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,G>> F plain(T seed,G supplied) { return (F)(Function<T,G>)x->supplied; }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,@Nullable G>> F explicitGiven(T seed,G supplied) { return (F)(Function<T,G>)x->null; }
                 public static <G extends Supplier<String>,F extends Function<@Nullable String,@Nullable G>> F preserveVariable(G g,F f) { return f; }
                 public static <G extends Supplier<String>,F extends Function<@Nullable String,@Nullable G>> F writtenVariable() { return (F)narrow(); }
                 public interface InheritedVariable<T extends @Nullable Object,G extends Supplier<String>> extends Function<@Nullable T,@Nullable G> {}
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends InheritedVariable<T,G>> F inheritedVariable(T seed) { return (F)(InheritedVariable<T,G>)x->null; }
                 public interface NonNullOverride<G extends Supplier<String>> extends Function<@Nullable String,@Nullable G> { @Override @NonNull G apply(@Nullable String s); }
                 public static <G extends Supplier<String>,F extends NonNullOverride<G>> F nnOverride(G g) { return (F)(NonNullOverride<G>)x->g; }
                 public static <G extends Supplier<String>> String nnOverrideTake(NonNullOverride<G> f) { return f.apply(null).get(); }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,@Nullable G>> F targetOverride(T seed) { return (F)(NonNullOverride<Supplier<String>>)x->()->"safe"; }
                 @NullUnmarked public interface UnmarkedTarget<G> extends Function<@Nullable String,G> { @Override G apply(@Nullable String s); }
                 @NullUnmarked public static <R> String unmarkedTake(UnmarkedTarget<@NonNull R> f) { return f.apply(null)==null ? "safe" : "good"; }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,@Nullable G>> F unmarkedVariable(T seed) { return (F)(UnmarkedTarget<G>)x->null; }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,G[]>> F arrayChild(T seed) { return (F)(Function<T,G[]>)x->(G[])new Supplier[]{()->"safe"}; }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,G @Nullable []>> F arrayRoot(T seed) { return (F)(Function<T,G[]>)x->null; }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,List<@Nullable G>>> F listChild(T seed) { return (F)(Function<T,List<G>>)x->Arrays.asList((G)null); }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,@Nullable List<G>>> F listRoot(T seed) { return (F)(Function<T,List<G>>)x->null; }
                 public interface Self<G extends Self<G>> extends Supplier<String> {}
                 public static <T extends @Nullable Object,G extends Self<G>,F extends Function<@Nullable T,@Nullable G>> F recursive(T seed) { return (F)(Function<T,G>)x->null; }
                 @NullUnmarked public static <G extends Self<G>> String recursiveTake(Function<@Nullable String,@NonNull G> f) { return f.apply(null).get(); }
                 public static <T extends @Nullable Object,H extends Supplier<String>,G extends H,F extends Function<@Nullable T,@Nullable G>> F dependent(T seed) { return (F)(Function<T,G>)x->null; }

                 public interface SelfValue extends Self<SelfValue> {}
                 public static SelfValue selfValue() { return ()->"safe"; }
                 public static <T extends @Nullable Object,G extends Self<G>,F extends Function<@Nullable T,@Nullable G>> F recursiveGiven(T seed,G value) { return (F)(Function<T,G>)x->null; }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"actual_variable", "error", "return Probe.generic(Probe.variable(\"safe\"))!!"},
                new String[] {"actual_wild", "error", "return Probe.wild(Probe.variable(\"safe\"))!!"},
                new String[] {"actual_direct", "error", "return Probe.direct(Probe.variable(\"safe\"))!!"},
                new String[] {"actual_alias", "error", "val a = Probe.variable(\"safe\")\n    val b = a\n    return Probe.generic(b)!!"},
                new String[] {"actual_asserted", "error", "return Probe.generic(Probe.variable(\"safe\")!!)!!"},
                new String[] {"plain_given", "ok", "return Probe.generic(Probe.plain(\"safe\", Probe.supplied()))!!"},
                new String[] {"nullable_given", "error", "return Probe.generic(Probe.explicitGiven(\"safe\", Probe.supplied()))!!"},
                new String[] {"known_f", "ok", "return Probe.generic(Probe.preserveVariable(Probe.supplied(), Probe.narrow()))!!"},
                new String[] {"written_f", "ok", "return Probe.generic(Probe.writtenVariable<Supplier<String>,Function<String?,Supplier<String>>>())!!"},
                new String[] {"inherited_variable", "error", "return Probe.generic(Probe.inheritedVariable(\"safe\"))!!"},
                new String[] {"nn_override", "ok", "return Probe.nnOverrideTake(Probe.nnOverride(Probe.supplied()))!!"},
                new String[] {"nn_target_override", "ok", "return Probe.nnOverrideTake(Probe.targetOverride(\"safe\"))!!"},
                new String[] {"nullable_consumer", "ok", "return Probe.nullable(Probe.variable(\"safe\"))!!"},
                new String[] {"bare_consumer", "ok", "return Probe.bare(Probe.variable(\"safe\"))!!"},
                new String[] {"nullable_wild_consumer", "ok", "return Probe.nullableWild(Probe.variable(\"safe\"))!!"},
                new String[] {"unknown_target", "ok", "return Probe.unmarkedTake(Probe.unmarkedVariable(\"safe\"))!!"},
                new String[] {"array_child", "supported_ok", "return Probe.arrayTake(Probe.arrayChild(\"safe\"))!!"},
                new String[] {"list_child", "supported_ok", "return Probe.listElementsTake(Probe.listChild(\"safe\"))!!"},
                new String[] {"dependent", "error", "return Probe.generic(Probe.dependent(\"safe\"))!!"},
                new String[] {"recursive_given", "error", "return Probe.recursiveTake(Probe.recursiveGiven(\"safe\", Probe.selfValue()))!!"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_supplemental_ok");
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals(test[0].equals("array_child") ? "size=1" : "safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void callbackResultsKeepNonNullReferenceRoots(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable Supplier<String>>> F higher(T seed) { return (F)(Function<T,Supplier<String>>)x->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,Supplier<@Nullable String>>> F payload(T seed) { return (F)(Function<T,Supplier<String>>)x->()->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,Supplier<String>>> F good(T seed) { return (F)(Function<T,Supplier<String>>)x->()->"safe"; }
                 public static <T extends @Nullable Object,F extends Supplier<@Nullable Supplier<String>>> F supplier(T seed) { return (F)(Supplier<Supplier<String>>)()->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable Function<String,String>>> F functionValue(T seed) { return (F)(Function<T,Function<String,String>>)x->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,Supplier<String> @Nullable []>> F array(T seed) { return (F)(Function<T,Supplier<String>[]>)x->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable Supplier<String>[]>> F elements(T seed) { return (F)(Function<T,Supplier<String>[]>)x->new Supplier[]{null}; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable List<Supplier<String>>>> F list(T seed) { return (F)(Function<T,List<Supplier<String>>>)x->null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,List<@Nullable Supplier<String>>>> F listElements(T seed) { return (F)(Function<T,List<Supplier<String>>>)x->Arrays.asList((Supplier<String>)null); }
                 public static <T extends @Nullable Object,G extends Supplier<String>,F extends Function<@Nullable T,@Nullable G>> F variable(T seed) { return (F)(Function<T,G>)x->null; }
                 public static <F extends Function<@Nullable String,@Nullable Supplier<String>>> F preserve(F f) { return f; }
                 public static Function<@Nullable String,Supplier<String>> narrow() { return x->()->"safe"; }
                 public static <F extends Function<@Nullable String,@Nullable Supplier<String>>> F written() { return (F)narrow(); }
                 public static String direct(Function<@Nullable String,Supplier<String>> f) { return f.apply(null).get(); }
                 @NullUnmarked public static String explicit(Function<@Nullable String,@NonNull Supplier<String>> f) { return f.apply(null).get(); }
                 @NullUnmarked public static <R extends Supplier<String>> String generic(Function<@Nullable String,@NonNull R> f) { return f.apply(null).get(); }
                 @NullUnmarked public static <R extends Supplier<String>> String wild(Function<@Nullable String,? extends @NonNull R> f) { return f.apply(null).get(); }
                 @NullUnmarked public static <R extends Supplier<String>> String safeButNN(Function<@Nullable String,@NonNull R> f) { return f.apply(null)==null ? "safe":"good"; }
                 @NullUnmarked public static <R extends Supplier<String>> String nullable(Function<@Nullable String,@Nullable R> f) { return f.apply(null)==null ? "safe":"good"; }
                 @NullUnmarked public static <R extends Supplier<String>> String bare(Function<@Nullable String,R> f) { return f.apply(null)==null ? "safe":"good"; }
                 @NullUnmarked public static <R extends Supplier<String>> String nullableWild(Function<@Nullable String,@Nullable ? extends @NonNull R> f) { return f.apply(null)==null ? "safe":"good"; }
                 public static String payloadTake(Function<@Nullable String,Supplier<@Nullable String>> f) { return f.apply(null).get()==null ? "safe":"good"; }
                 public static String supplierTake(Supplier<Supplier<String>> f) { return f.get().get(); }
                 public static String fnTake(Function<@Nullable String,Function<String,String>> f) { return f.apply(null).apply("safe"); }
                 public static String arrayTake(Function<@Nullable String,Supplier<String>[]> f) { return "size="+f.apply(null).length; }
                 public static String elementsTake(Function<@Nullable String,@Nullable Supplier<String>[]> f) { return f.apply(null)[0]==null ? "safe":"good"; }
                 public static String listTake(Function<@Nullable String,List<Supplier<String>>> f) { return "size="+f.apply(null).size(); }
                 public static String listElementsTake(Function<@Nullable String,List<@Nullable Supplier<String>>> f) { return f.apply(null).get(0)==null ? "safe":"good"; }
                 @NullUnmarked public interface NullableOverride<R> extends Function<@Nullable String,@NonNull R> { @Override @Nullable R apply(@Nullable String s); }
                 public static <F extends NullableOverride<Supplier<String>>> F override() { return (F)(NullableOverride<Supplier<String>>)x->null; }
                 @NullUnmarked public static <R> String overrideTake(NullableOverride<@NonNull R> f) { return f.apply(null)==null ? "safe":"good"; }
                 @NullUnmarked public static String inputUnmarked(Function<List<String>,@NonNull Supplier<String>> f) { return f.apply(List.of("safe")).get(); }
                 public static <F extends Function<List<String>,Supplier<String>>> F safeInput() { return (F)(Function<List<String>,Supplier<String>>)x->()->x.get(0); }
                 public interface Inherited<T extends @Nullable Object> extends Function<@Nullable T,@Nullable Supplier<String>> {}
                 public static <T extends @Nullable Object,F extends Inherited<T>> F inherited(T seed) { return (F)(Inherited<T>)x->null; }
                 @NullUnmarked public static String explicitSupplierTake(Supplier<@NonNull Supplier<String>> f) { return f.get().get(); }
                 @NullUnmarked public static <R> String genericSupplierTake(Supplier<@NonNull R> f) { return f.get().toString(); }
                 @NullUnmarked public static <R> String wildSupplierTake(Supplier<? extends @NonNull R> f) { return f.get().toString(); }
                 @NullUnmarked public static <T extends @Nullable Object,F extends Supplier<Supplier<String>>> F goodSupplier(T seed) { return (F)(Supplier<Supplier<String>>) () -> () -> "safe"; }
                 @NullUnmarked public static class Use { public Use(Function<@Nullable String,@NonNull Supplier<String>> f) { f.apply(null).get(); } }
                 @NullUnmarked public static class NullableUse { public NullableUse(Function<@Nullable String,@Nullable Supplier<String>> f) { if(f.apply(null)!=null) throw new AssertionError(); } }
                 public static <F extends Function<List<@Nullable String>,Supplier<String>>> F safeNullableInput() { return (F)(Function<List<@Nullable String>,Supplier<String>>) x -> () -> "safe"; }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"marked", "error", "return Probe.direct(Probe.higher(\"safe\"))!!"},
                new String[] {"explicit", "error", "return Probe.explicit(Probe.higher(\"safe\"))!!"},
                new String[] {"generic", "error", "return Probe.generic(Probe.higher(\"safe\"))!!"},
                new String[] {"wild", "error", "return Probe.wild(Probe.higher(\"safe\"))!!"},
                new String[] {"alias", "error", "val a = Probe.higher(\"safe\"); val b = a; return Probe.explicit(b)!!"},
                new String[] {"assertion", "error", "return Probe.explicit(Probe.higher(\"safe\")!!)!!"},
                new String[] {"conditional", "error", "return Probe.explicit(if (flag) Probe.higher(\"safe\") else Probe.good(\"safe\"))!!"},
                new String[] {"asserted_conditional", "error", "return Probe.explicit((if (flag) Probe.higher(\"safe\") else Probe.good(\"safe\"))!!)!!"},
                new String[] {"function", "error", "return Probe.fnTake(Probe.functionValue(\"safe\"))!!"},
                new String[] {"supplier_marked", "error", "return Probe.supplierTake(Probe.supplier(\"safe\"))!!"},
                new String[] {"supplier_explicit", "error", "return Probe.explicitSupplierTake(Probe.supplier(\"safe\"))!!"},
                new String[] {"supplier_generic", "error", "return Probe.genericSupplierTake(Probe.supplier(\"safe\"))!!"},
                new String[] {"supplier_wild", "error", "return Probe.wildSupplierTake(Probe.supplier(\"safe\"))!!"},
                new String[] {"array", "error", "return Probe.arrayTake(Probe.array(\"safe\"))!!"},
                new String[] {"list", "error", "return Probe.listTake(Probe.list(\"safe\"))!!"},
                new String[] {"inherited", "error", "return Probe.explicit(Probe.inherited(\"safe\"))!!"},
                new String[] {"contract_only", "error", "return Probe.safeButNN(Probe.higher(\"safe\"))!!"},
                new String[] {"constructor", "error", "val used = Probe.Use(Probe.higher(\"safe\")); return \"safe\""},
                new String[] {"asserted_constructor", "error", "val used = Probe.Use(Probe.higher(\"safe\")!!); return \"safe\""},
                new String[] {"nonnull", "supported_ok", "return Probe.direct(Probe.good(\"safe\"))!!"},
                new String[] {"payload_nullable", "supported_ok", "return Probe.payloadTake(Probe.payload(\"safe\"))!!"},
                new String[] {"array_elements_nullable", "supported_ok", "return Probe.elementsTake(Probe.elements(\"safe\"))!!"},
                new String[] {"list_elements_nullable", "supported_ok", "return Probe.listElementsTake(Probe.listElements(\"safe\"))!!"},
                new String[] {"nullable_target", "ok", "return Probe.nullable(Probe.higher(\"safe\"))!!"},
                new String[] {"bare_target", "ok", "return Probe.bare(Probe.higher(\"safe\"))!!"},
                new String[] {"nullable_wild", "ok", "return Probe.nullableWild(Probe.higher(\"safe\"))!!"},
                new String[] {"known_F", "ok", "return Probe.explicit(Probe.preserve(Probe.narrow()))!!"},
                new String[] {"written_F", "ok", "return Probe.explicit(Probe.written<Function<String?,Supplier<String>>>())!!"},
                new String[] {"nullable_override", "ok", "return Probe.overrideTake(Probe.override())!!"},
                new String[] {"unmarked_input", "ok", "return Probe.inputUnmarked(Probe.safeInput())!!"},
                new String[] {"nonnull_constructor", "ok", "val used = Probe.Use(Probe.good(\"safe\")); return \"safe\""},
                new String[] {"nullable_constructor", "ok", "val used = Probe.NullableUse(Probe.higher(\"safe\")); return \"safe\""},
                new String[] {"unmarked_nullable_input", "ok", "return Probe.inputUnmarked(Probe.safeNullableInput())!!"},
                new String[] {"nonnull_supplier", "ok", "return Probe.explicitSupplierTake(Probe.goodSupplier(\"safe\"))!!"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_supplemental_ok");
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void wildcardCallbacksKeepExplicitUpperResultRoots(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable List<String>>> F rows(T value) { return (F)(Function<T,@Nullable List<String>>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,List<String>>> F goodRows(T value) { return (F)(Function<T,List<String>>) x -> List.of("safe"); }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,List<@Nullable String>>> F nullableElements(T value) { return (F)(Function<T,List<@Nullable String>>) x -> Arrays.asList((String)null); }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String @Nullable []>> F array(T value) { return (F)(Function<T,String[]>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String[]>> F goodArray(T value) { return (F)(Function<T,String[]>) x -> new String[]{"safe"}; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String[]>> F nullableArrayElements(T value) { return (F)(Function<T,String[]>) x -> new String[]{null}; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,int @Nullable []>> F primitiveArray(T value) { return (F)(Function<T,int[]>) x -> null; }
                 public static <T extends @Nullable Object,E extends @Nullable Object,F extends Function<@Nullable T,@Nullable List<E>>> F genericRows(T value,E element) { return (F)(Function<T,List<E>>) x -> null; }
                 public interface RowsFn<T extends @Nullable Object> extends Function<@Nullable T,@Nullable List<String>> {}
                 public static <T extends @Nullable Object,F extends RowsFn<T>> F inheritedRows(T value) { return (F)(RowsFn<T>) x -> null; }
                 public interface NarrowFn extends Function<@Nullable String,@Nullable List<String>> { @Override List<String> apply(@Nullable String input); }
                 public static NarrowFn narrow() { return x -> List.of("safe"); }
                 public static <F extends Function<@Nullable String,@Nullable List<String>>> F preserve(F callback) { return callback; }
                 public static <F extends Function<@Nullable String,@Nullable List<String>>> F narrowedFactory() { return (F)narrow(); }
                 public static String takeRows(Function<@Nullable String,List<String>> callback) { return "size="+callback.apply(null).size(); }
                 public static String takeNullableRows(Function<@Nullable String,@Nullable List<String>> callback) { return callback.apply(null)==null ? "safe":"rows"; }
                 public static String takeNullableElements(Function<@Nullable String,List<@Nullable String>> callback) { return "size="+callback.apply(null).size(); }
                 public static String takeArray(Function<@Nullable String,String[]> callback) { return "size="+callback.apply(null).length; }
                 public static String takeNullableArray(Function<@Nullable String,String @Nullable []> callback) { return callback.apply(null)==null ? "safe":"array"; }
                 public static String takeNullableArrayElements(Function<@Nullable String,@Nullable String[]> callback) { return "size="+callback.apply(null).length; }
                 public static String takePrimitiveArray(Function<@Nullable String,int[]> callback) { return "size="+callback.apply(null).length; }
                 @NullUnmarked public static String unknownRows(Function<@Nullable String,List<String>> callback) { return callback.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String explicitRows(Function<@Nullable String,@NonNull List<String>> callback) { return "size="+callback.apply(null).size(); }

                 @NullUnmarked public static String explicitSupplier(Supplier<@NonNull List<String>> f) { return "size="+f.get().size(); }
                 public static <T extends @Nullable Object,F extends Supplier<@Nullable List<String>>> F supplier(T seed) { return (F)(Supplier<List<String>>)()->null; }
                 @NullUnmarked public static String elementOnly(Function<@Nullable String,List<@NonNull String>> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String explicitArray(Function<@Nullable String,String @NonNull []> f) { return f.apply(null).length==1 ? "safe":"bad"; }
                 @NullUnmarked public static String arrayElementOnly(Function<@Nullable String,@NonNull String[]> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String explicitNullable(Function<@Nullable String,@Nullable List<@NonNull String>> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String unmarkedInputs(Function<List<String>,@NonNull List<String>> f) { return "size="+f.apply(List.of("safe")).size(); }
                 public static <F extends Function<List<String>,List<String>>> F safeInputs() { return (F)(Function<List<String>,List<String>>)x -> x; }
                 @NullUnmarked public interface NNRows extends Function<@Nullable String,@Nullable List<String>> { @Override @NonNull List<String> apply(@Nullable String s); }
                 @NullUnmarked public interface UnkRows extends Function<@Nullable String,List<String>> {}
                 @NullUnmarked public interface NulRows extends Function<@Nullable String,@NonNull List<String>> { @Override @Nullable List<String> apply(@Nullable String s); }
                 @NullUnmarked public static String overrideNN(NNRows f) { return "size="+f.apply(null).size(); }
                 @NullUnmarked public static String overrideNullable(NulRows f) { return f.apply(null)==null ? "safe":"rows"; }
                 public static <F extends NNRows> F goodOverride() { return (F)(NNRows)x->List.of("safe"); }
                 public static <F extends NulRows> F nullOverride() { return (F)(NulRows)x->null; }
                 @NullUnmarked public static <R> String variable(Function<@Nullable String,@NonNull R> f) { return "size="+f.apply(null).toString(); }

                 @NullUnmarked public static <R> String bare(Function<@Nullable String,R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R> String nullableR(Function<@Nullable String,@Nullable R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R extends List<String>> String bounded(Function<@Nullable String,@NonNull R> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public static <R extends List<String>> String bareBounded(Function<@Nullable String,R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R> String inputUnmarked(Function<List<String>,@NonNull R> f) { f.apply(List.of("safe")).getClass(); return "safe"; }
                 @NullUnmarked public interface GenericNN<R> { @NonNull R apply(@Nullable String input); }
                 public static <F extends GenericNN<List<String>>> F goodGenericNN() { return (F)(GenericNN<List<String>>)x -> List.of("safe"); }
                 @NullUnmarked public static <R> String genericNN(GenericNN<R> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public interface GenericNullable<R> extends Function<@Nullable String,@NonNull R> { @Override @Nullable R apply(@Nullable String input); }
                 public static <F extends GenericNullable<List<String>>> F nullGenericOverride() { return (F)(GenericNullable<List<String>>)x -> null; }
                 @NullUnmarked public static <R> String genericNullable(GenericNullable<R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R> String wild(Function<@Nullable String,? extends @NonNull R> f) { f.apply(null).getClass(); return "safe"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable Supplier<String>>> F higher(T seed) { return (F)(Function<T,Supplier<String>>)x -> null; }
                 @NullUnmarked public static <R extends Supplier<String>> String higherTake(Function<@Nullable String,@NonNull R> f) { return f.apply(null)==null ? "safe":"callable"; }

                 @NullUnmarked public static <R> String wildBare(Function<@Nullable String,? extends R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R> String wildNullable(Function<@Nullable String,? extends @Nullable R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R> String wildSuper(Function<@Nullable String,? super @NonNull R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String wildUnbounded(Function<@Nullable String,?> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String wildData(Function<@Nullable String,? extends @NonNull List<String>> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public static String wildDescendant(Function<@Nullable String,? extends List<@NonNull String>> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String wildNullableDescendant(Function<@Nullable String,? extends @Nullable List<@NonNull String>> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String wildArray(Function<@Nullable String,? extends String @NonNull []> f) { return f.apply(null).length==1 ? "safe":"bad"; }
                 @NullUnmarked public static String wildArrayDescendant(Function<@Nullable String,? extends @NonNull String[]> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R> String wildSupplier(Supplier<? extends @NonNull R> f) { f.get().getClass(); return "safe"; }
                 @NullUnmarked public static <R> String wildInputUnmarked(Function<List<String>,? extends @NonNull R> f) { f.apply(List.of("safe")).getClass(); return "safe"; }
                 @NullUnmarked public static <R> String wildGenericNN(GenericNN<? extends R> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public static <R> String wildGenericNullable(GenericNullable<? extends @NonNull R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R extends Supplier<String>> String wildHigher(Function<@Nullable String,? extends @NonNull R> f) { return f.apply(null)==null ? "safe":"callable"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String>> F scalar(T seed) { return (F)(Function<T,String>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,int[]>> F goodPrimitive(T seed) { return (F)(Function<T,int[]>) x -> new int[]{1}; }
                 @NullUnmarked public static <R> String nullableWildcard(Function<@Nullable String,@Nullable ? extends @NonNull R> f) { return f.apply(null)==null ? "safe":"bad"; }
                 @NullUnmarked public static class WildUse<R> { public WildUse(Function<@Nullable String,? extends @NonNull R> f) { f.apply(null).getClass(); } }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"direct", "error", "return Probe.wild(Probe.rows(\"safe\"))!!"},
                new String[] {"asserted", "error", "return Probe.wild(Probe.rows(\"safe\")!!)!!"},
                new String[] {"alias", "error", "val a = Probe.rows(\"safe\"); val b = a; return Probe.wild(b)!!"},
                new String[] {"conditional", "error", "return Probe.wild(if (flag) Probe.rows(\"safe\") else Probe.goodRows(\"safe\"))!!"},
                new String[] {"asserted_conditional", "error", "return Probe.wild((if (flag) Probe.rows(\"safe\") else Probe.goodRows(\"safe\"))!!)!!"},
                new String[] {"array", "error", "return Probe.wild(Probe.array(\"safe\"))!!"},
                new String[] {"primitive", "error", "return Probe.wild(Probe.primitiveArray(\"safe\"))!!"},
                new String[] {"inherited", "error", "return Probe.wild(Probe.inheritedRows(\"safe\"))!!"},
                new String[] {"generic_data", "error", "return Probe.wild(Probe.genericRows(\"safe\",\"element\"))!!"},
                new String[] {"concrete_data", "error", "return Probe.wildData(Probe.rows(\"safe\"))!!"},
                new String[] {"concrete_array", "error", "return Probe.wildArray(Probe.array(\"safe\"))!!"},
                new String[] {"supplier", "error", "return Probe.wildSupplier(Probe.supplier(\"safe\"))!!"},
                new String[] {"scalar", "error", "return Probe.wild(Probe.scalar(\"safe\"))!!"},
                new String[] {"written_nn_R", "error", "return Probe.wild<List<String>>(Probe.rows(\"safe\"))!!"},
                new String[] {"written_nullable_R", "error", "return Probe.wild<List<String>?>(Probe.rows(\"safe\"))!!"},
                new String[] {"constructor", "error", "val used = Probe.WildUse<List<String>>(Probe.rows(\"safe\")); return \"safe\""},
                new String[] {"nullable_R_constructor", "error", "val used = Probe.WildUse<List<String>?>(Probe.rows(\"safe\")); return \"safe\""},
                new String[] {"nonnull_rows", "ok", "return Probe.wild(Probe.goodRows(\"safe\"))!!"},
                new String[] {"nullable_elements", "ok", "return Probe.wild(Probe.nullableElements(\"safe\"))!!"},
                new String[] {"nonnull_array", "ok", "return Probe.wild(Probe.goodArray(\"safe\"))!!"},
                new String[] {"nonnull_primitive", "ok", "return Probe.wild(Probe.goodPrimitive(\"safe\"))!!"},
                new String[] {"bare_upper", "ok", "return Probe.wildBare(Probe.rows(\"safe\"))!!"},
                new String[] {"nullable_upper", "ok", "return Probe.wildNullable(Probe.rows(\"safe\"))!!"},
                new String[] {"unbounded", "ok", "return Probe.wildUnbounded(Probe.rows(\"safe\"))!!"},
                new String[] {"descendant_nn", "ok", "return Probe.wildDescendant(Probe.rows(\"safe\"))!!"},
                new String[] {"nullable_descendant", "ok", "return Probe.wildNullableDescendant(Probe.rows(\"safe\"))!!"},
                new String[] {"array_element_nn", "ok", "return Probe.wildArrayDescendant(Probe.array(\"safe\"))!!"},
                new String[] {"known_F", "ok", "return Probe.wild(Probe.preserve(Probe.narrow()))!!"},
                new String[] {"written_F", "ok", "return Probe.wild(Probe.narrowedFactory<Function<String?,List<String>>>())!!"},
                new String[] {"unmarked_input", "ok", "return Probe.wildInputUnmarked(Probe.safeInputs())!!"},
                new String[] {"nullable_SAM", "ok", "return Probe.wildGenericNullable(Probe.nullGenericOverride())!!"},
                new String[] {"nullable_wildcard", "ok", "return Probe.nullableWildcard(Probe.rows(\"safe\"))!!"},
                new String[] {"nonnull_generic_SAM", "ok", "return Probe.wildGenericNN(Probe.goodGenericNN())!!"},
                new String[] {"nonnull_constructor", "ok", "val used = Probe.WildUse<List<String>>(Probe.goodRows(\"safe\")); return \"safe\""});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_supplemental_ok");
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void genericCallbacksKeepExplicitResultVariables(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable List<String>>> F rows(T value) { return (F)(Function<T,@Nullable List<String>>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,List<String>>> F goodRows(T value) { return (F)(Function<T,List<String>>) x -> List.of("safe"); }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,List<@Nullable String>>> F nullableElements(T value) { return (F)(Function<T,List<@Nullable String>>) x -> Arrays.asList((String)null); }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String @Nullable []>> F array(T value) { return (F)(Function<T,String[]>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String[]>> F goodArray(T value) { return (F)(Function<T,String[]>) x -> new String[]{"safe"}; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String[]>> F nullableArrayElements(T value) { return (F)(Function<T,String[]>) x -> new String[]{null}; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,int @Nullable []>> F primitiveArray(T value) { return (F)(Function<T,int[]>) x -> null; }
                 public static <T extends @Nullable Object,E extends @Nullable Object,F extends Function<@Nullable T,@Nullable List<E>>> F genericRows(T value,E element) { return (F)(Function<T,List<E>>) x -> null; }
                 public interface RowsFn<T extends @Nullable Object> extends Function<@Nullable T,@Nullable List<String>> {}
                 public static <T extends @Nullable Object,F extends RowsFn<T>> F inheritedRows(T value) { return (F)(RowsFn<T>) x -> null; }
                 public interface NarrowFn extends Function<@Nullable String,@Nullable List<String>> { @Override List<String> apply(@Nullable String input); }
                 public static NarrowFn narrow() { return x -> List.of("safe"); }
                 public static <F extends Function<@Nullable String,@Nullable List<String>>> F preserve(F callback) { return callback; }
                 public static <F extends Function<@Nullable String,@Nullable List<String>>> F narrowedFactory() { return (F)narrow(); }
                 public static String takeRows(Function<@Nullable String,List<String>> callback) { return "size="+callback.apply(null).size(); }
                 public static String takeNullableRows(Function<@Nullable String,@Nullable List<String>> callback) { return callback.apply(null)==null ? "safe":"rows"; }
                 public static String takeNullableElements(Function<@Nullable String,List<@Nullable String>> callback) { return "size="+callback.apply(null).size(); }
                 public static String takeArray(Function<@Nullable String,String[]> callback) { return "size="+callback.apply(null).length; }
                 public static String takeNullableArray(Function<@Nullable String,String @Nullable []> callback) { return callback.apply(null)==null ? "safe":"array"; }
                 public static String takeNullableArrayElements(Function<@Nullable String,@Nullable String[]> callback) { return "size="+callback.apply(null).length; }
                 public static String takePrimitiveArray(Function<@Nullable String,int[]> callback) { return "size="+callback.apply(null).length; }
                 @NullUnmarked public static String unknownRows(Function<@Nullable String,List<String>> callback) { return callback.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String explicitRows(Function<@Nullable String,@NonNull List<String>> callback) { return "size="+callback.apply(null).size(); }

                 @NullUnmarked public static String explicitSupplier(Supplier<@NonNull List<String>> f) { return "size="+f.get().size(); }
                 public static <T extends @Nullable Object,F extends Supplier<@Nullable List<String>>> F supplier(T seed) { return (F)(Supplier<List<String>>)()->null; }
                 @NullUnmarked public static String elementOnly(Function<@Nullable String,List<@NonNull String>> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String explicitArray(Function<@Nullable String,String @NonNull []> f) { return "size="+f.apply(null).length; }
                 @NullUnmarked public static String arrayElementOnly(Function<@Nullable String,@NonNull String[]> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String explicitNullable(Function<@Nullable String,@Nullable List<@NonNull String>> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String unmarkedInputs(Function<List<String>,@NonNull List<String>> f) { return "size="+f.apply(List.of("safe")).size(); }
                 public static <F extends Function<List<String>,List<String>>> F safeInputs() { return (F)(Function<List<String>,List<String>>)x -> x; }
                 @NullUnmarked public interface NNRows extends Function<@Nullable String,@Nullable List<String>> { @Override @NonNull List<String> apply(@Nullable String s); }
                 @NullUnmarked public interface UnkRows extends Function<@Nullable String,List<String>> {}
                 @NullUnmarked public interface NulRows extends Function<@Nullable String,@NonNull List<String>> { @Override @Nullable List<String> apply(@Nullable String s); }
                 @NullUnmarked public static String overrideNN(NNRows f) { return "size="+f.apply(null).size(); }
                 @NullUnmarked public static String overrideNullable(NulRows f) { return f.apply(null)==null ? "safe":"rows"; }
                 public static <F extends NNRows> F goodOverride() { return (F)(NNRows)x->List.of("safe"); }
                 public static <F extends NulRows> F nullOverride() { return (F)(NulRows)x->null; }
                 @NullUnmarked public static <R> String variable(Function<@Nullable String,@NonNull R> f) { f.apply(null).getClass(); return "safe"; }

                 @NullUnmarked public static <R> String bare(Function<@Nullable String,R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R> String nullableR(Function<@Nullable String,@Nullable R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R extends List<String>> String bounded(Function<@Nullable String,@NonNull R> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public static <R extends List<String>> String bareBounded(Function<@Nullable String,R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R> String inputUnmarked(Function<List<String>,@NonNull R> f) { f.apply(List.of("safe")).getClass(); return "safe"; }
                 @NullUnmarked public interface GenericNN<R> { @NonNull R apply(@Nullable String input); }
                 public static <F extends GenericNN<List<String>>> F goodGenericNN() { return (F)(GenericNN<List<String>>)x -> List.of("safe"); }
                 @NullUnmarked public static <R> String genericNN(GenericNN<R> f) { f.apply(null).getClass(); return "safe"; }
                 @NullUnmarked public interface GenericNullable<R> extends Function<@Nullable String,@NonNull R> { @Override @Nullable R apply(@Nullable String input); }
                 public static <F extends GenericNullable<List<String>>> F nullGenericOverride() { return (F)(GenericNullable<List<String>>)x -> null; }
                 @NullUnmarked public static <R> String genericNullable(GenericNullable<R> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static <R> String wild(Function<@Nullable String,? extends @NonNull R> f) { f.apply(null).getClass(); return "safe"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable Supplier<String>>> F higher(T seed) { return (F)(Function<T,Supplier<String>>)x -> null; }
                 @NullUnmarked public static <R extends Supplier<String>> String higherTake(Function<@Nullable String,@NonNull R> f) { return f.apply(null)==null ? "safe":"callable"; }
                 @NullUnmarked public static <R> String explicitNullableOverride(GenericNullable<@NonNull R> f) { return f.apply(null)==null ? "safe":"bad"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String>> F scalar(T seed) { return (F)(Function<T,String>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> F goodScalar(T seed) { return (F)(Function<T,String>) x -> "safe"; }
                 public static <T extends @Nullable Object,F extends Supplier<List<String>>> F goodSupplier(T seed) { return (F)(Supplier<List<String>>) () -> List.of("safe"); }
                 @NullUnmarked public static <R> String variableSupplier(Supplier<@NonNull R> f) { f.get().getClass(); return "safe"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,int[]>> F goodPrimitive(T seed) { return (F)(Function<T,int[]>) x -> new int[]{1}; }
                 @NullUnmarked public static class GenericUse<R> { public GenericUse(Function<@Nullable String,@NonNull R> f) { f.apply(null).getClass(); } }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"direct", "error", "return Probe.variable(Probe.rows(\"safe\"))!!"},
                new String[] {"asserted", "error", "return Probe.variable(Probe.rows(\"safe\")!!)!!"},
                new String[] {"alias", "error", "val a = Probe.rows(\"safe\"); val b = a; return Probe.variable(b)!!"},
                new String[] {"conditional", "error", "return Probe.variable(if (flag) Probe.rows(\"safe\") else Probe.goodRows(\"safe\"))!!"},
                new String[] {"asserted_conditional", "error", "return Probe.variable((if (flag) Probe.rows(\"safe\") else Probe.goodRows(\"safe\"))!!)!!"},
                new String[] {"array", "error", "return Probe.variable(Probe.array(\"safe\"))!!"},
                new String[] {"primitive", "error", "return Probe.variable(Probe.primitiveArray(\"safe\"))!!"},
                new String[] {"inherited", "error", "return Probe.variable(Probe.inheritedRows(\"safe\"))!!"},
                new String[] {"generic_elements", "error", "return Probe.variable(Probe.genericRows(\"safe\",\"element\"))!!"},
                new String[] {"bounded_explicit", "error", "return Probe.bounded(Probe.rows(\"safe\"))!!"},
                new String[] {"scalar", "error", "return Probe.variable(Probe.scalar(\"safe\"))!!"},
                new String[] {"supplier", "error", "return Probe.variableSupplier(Probe.supplier(\"safe\"))!!"},
                new String[] {"written_nn_R", "error", "return Probe.variable<List<String>>(Probe.rows(\"safe\"))!!"},
                new String[] {"written_nullable_R", "error", "return Probe.variable<List<String>?>(Probe.rows(\"safe\"))!!"},
                new String[] {"nonnull_rows", "ok", "return Probe.variable(Probe.goodRows(\"safe\"))!!"},
                new String[] {"nullable_elements", "ok", "return Probe.variable(Probe.nullableElements(\"safe\"))!!"},
                new String[] {"nonnull_array", "ok", "return Probe.variable(Probe.goodArray(\"safe\"))!!"},
                new String[] {"nonnull_scalar", "ok", "return Probe.variable(Probe.goodScalar(\"safe\"))!!"},
                new String[] {"nonnull_supplier", "ok", "return Probe.variableSupplier(Probe.goodSupplier(\"safe\"))!!"},
                new String[] {"bare_R", "ok", "return Probe.bare(Probe.rows(\"safe\"))!!"},
                new String[] {"bare_bounded_R", "ok", "return Probe.bareBounded(Probe.rows(\"safe\"))!!"},
                new String[] {"nullable_R", "ok", "return Probe.nullableR(Probe.rows(\"safe\"))!!"},
                new String[] {"known_F", "ok", "return Probe.variable(Probe.preserve(Probe.narrow()))!!"},
                new String[] {"written_F", "ok", "return Probe.variable(Probe.narrowedFactory<Function<String?,List<String>>>())!!"},
                new String[] {"unmarked_input", "ok", "return Probe.inputUnmarked(Probe.safeInputs())!!"},
                new String[] {"nonnull_SAM", "ok", "return Probe.genericNN(Probe.goodGenericNN())!!"},
                new String[] {"nullable_SAM", "ok", "return Probe.genericNullable(Probe.nullGenericOverride())!!"},
                new String[] {"explicit_nullable_SAM", "ok", "return Probe.explicitNullableOverride(Probe.nullGenericOverride())!!"},
                new String[] {"nonnull_primitive", "ok", "return Probe.variable(Probe.goodPrimitive(\"safe\"))!!"},
                new String[] {"generic_ctor", "error", "val used = Probe.GenericUse<List<String>>(Probe.rows(\"safe\")); return \"safe\""},
                new String[] {"generic_ctor_good", "ok", "val used = Probe.GenericUse<List<String>>(Probe.goodRows(\"safe\")); return \"safe\""},
                new String[] {"generic_ctor_nullable_R", "error", "val used = Probe.GenericUse<List<String>?>(Probe.rows(\"safe\")); return \"safe\""});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_supplemental_ok");
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void unmarkedCallbacksKeepExplicitResultRoots(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable List<String>>> F rows(T value) { return (F)(Function<T,@Nullable List<String>>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,List<String>>> F goodRows(T value) { return (F)(Function<T,List<String>>) x -> List.of("safe"); }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,List<@Nullable String>>> F nullableElements(T value) { return (F)(Function<T,List<@Nullable String>>) x -> Arrays.asList((String)null); }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String @Nullable []>> F array(T value) { return (F)(Function<T,String[]>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String[]>> F goodArray(T value) { return (F)(Function<T,String[]>) x -> new String[]{"safe"}; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String[]>> F nullableArrayElements(T value) { return (F)(Function<T,String[]>) x -> new String[]{null}; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,int @Nullable []>> F primitiveArray(T value) { return (F)(Function<T,int[]>) x -> null; }
                 public static <T extends @Nullable Object,E extends @Nullable Object,F extends Function<@Nullable T,@Nullable List<E>>> F genericRows(T value,E element) { return (F)(Function<T,List<E>>) x -> null; }
                 public interface RowsFn<T extends @Nullable Object> extends Function<@Nullable T,@Nullable List<String>> {}
                 public static <T extends @Nullable Object,F extends RowsFn<T>> F inheritedRows(T value) { return (F)(RowsFn<T>) x -> null; }
                 public interface NarrowFn extends Function<@Nullable String,@Nullable List<String>> { @Override List<String> apply(@Nullable String input); }
                 public static NarrowFn narrow() { return x -> List.of("safe"); }
                 public static <F extends Function<@Nullable String,@Nullable List<String>>> F preserve(F callback) { return callback; }
                 public static <F extends Function<@Nullable String,@Nullable List<String>>> F narrowedFactory() { return (F)narrow(); }
                 public static String takeRows(Function<@Nullable String,List<String>> callback) { return callback.apply(null).size()==1 ? "safe":"bad"; }
                 public static String takeNullableRows(Function<@Nullable String,@Nullable List<String>> callback) { return callback.apply(null)==null ? "safe":"rows"; }
                 public static String takeNullableElements(Function<@Nullable String,List<@Nullable String>> callback) { return callback.apply(null).size()==1 ? "safe":"bad"; }
                 public static String takeArray(Function<@Nullable String,String[]> callback) { return callback.apply(null).length==1 ? "safe":"bad"; }
                 public static String takeNullableArray(Function<@Nullable String,String @Nullable []> callback) { return callback.apply(null)==null ? "safe":"array"; }
                 public static String takeNullableArrayElements(Function<@Nullable String,@Nullable String[]> callback) { return callback.apply(null).length==1 ? "safe":"bad"; }
                 public static String takePrimitiveArray(Function<@Nullable String,int[]> callback) { return callback.apply(null).length==1 ? "safe":"bad"; }
                 @NullUnmarked public static String unknownRows(Function<@Nullable String,List<String>> callback) { return callback.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String explicitRows(Function<@Nullable String,@NonNull List<String>> callback) { return callback.apply(null).size()==1 ? "safe":"bad"; }

                 @NullUnmarked public static String explicitSupplier(Supplier<@NonNull List<String>> f) { return f.get().size()==1 ? "safe":"bad"; }
                 public static <T extends @Nullable Object,F extends Supplier<@Nullable List<String>>> F supplier(T seed) { return (F)(Supplier<List<String>>)()->null; }
                 @NullUnmarked public static String elementOnly(Function<@Nullable String,List<@NonNull String>> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String explicitArray(Function<@Nullable String,String @NonNull []> f) { return f.apply(null).length==1 ? "safe":"bad"; }
                 @NullUnmarked public static String arrayElementOnly(Function<@Nullable String,@NonNull String[]> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String explicitNullable(Function<@Nullable String,@Nullable List<@NonNull String>> f) { return f.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String unmarkedInputs(Function<List<String>,@NonNull List<String>> f) { return f.apply(List.of("safe")).size()==1 ? "safe":"bad"; }
                 public static <F extends Function<List<String>,List<String>>> F safeInputs() { return (F)(Function<List<String>,List<String>>)x -> x; }
                 @NullUnmarked public interface NNRows extends Function<@Nullable String,@Nullable List<String>> { @Override @NonNull List<String> apply(@Nullable String s); }
                 @NullUnmarked public interface UnkRows extends Function<@Nullable String,List<String>> {}
                 @NullUnmarked public interface NulRows extends Function<@Nullable String,@NonNull List<String>> { @Override @Nullable List<String> apply(@Nullable String s); }
                 @NullUnmarked public static String overrideNN(NNRows f) { return f.apply(null).size()==1 ? "safe":"bad"; }
                 @NullUnmarked public static String overrideNullable(NulRows f) { return f.apply(null)==null ? "safe":"rows"; }
                 public static <F extends NNRows> F goodOverride() { return (F)(NNRows)x->List.of("safe"); }
                 public static <F extends NulRows> F nullOverride() { return (F)(NulRows)x->null; }
                 @NullUnmarked public static <R> String variable(Function<@Nullable String,@NonNull R> f) { return "size="+f.apply(null).toString(); }
                 public static <F extends Function<List<@Nullable String>,List<String>>> F safeNullableInputs() { return (F)(Function<List<@Nullable String>,List<String>>) x -> List.of("safe"); }
                 public static <T extends @Nullable Object,F extends Function<T,@Nullable List<String>>> F strictRows(T value) { return (F)(Function<T,List<String>>) x -> null; }
                 @NullUnmarked public static <T> String explicitGeneric(Function<T,@NonNull List<String>> f,T value) { return f.apply(value).size()==1 ? "safe":"bad"; }
                 public static <T extends @Nullable Object,F extends Supplier<List<String>>> F goodSupplier(T seed) { return (F)(Supplier<List<String>>) () -> List.of("safe"); }
                 @NullUnmarked public static String explicitPrimitive(Function<@Nullable String,int @NonNull []> f) { return f.apply(null).length==1 ? "safe":"bad"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String>> F scalar(T value) { return (F)(Function<T,String>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> F goodScalar(T value) { return (F)(Function<T,String>) x -> "safe"; }
                 @NullUnmarked public static String explicitScalar(Function<@Nullable String,@NonNull String> f) { return f.apply(null).trim(); }
                 @NullUnmarked public static class UseRows { public UseRows(Function<@Nullable String,@NonNull List<String>> f) { f.apply(null).size(); } }
                 @NullUnmarked public static class NullableRows { public NullableRows(Function<@Nullable String,@Nullable List<@NonNull String>> f) { if(f.apply(null)!=null) throw new AssertionError(); } }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"direct", "error", "return Probe.explicitRows(Probe.rows(\"safe\"))!!"},
                new String[] {"callback_assertion", "error", "return Probe.explicitRows(Probe.rows(\"safe\")!!)!!"},
                new String[] {"conditional", "error", "return Probe.explicitRows(if (flag) Probe.rows(\"safe\") else Probe.goodRows(\"safe\"))!!"},
                new String[] {"asserted_conditional", "error", "return Probe.explicitRows((if (flag) Probe.rows(\"safe\") else Probe.goodRows(\"safe\"))!!)!!"},
                new String[] {"inferred_alias", "error", "val seed = Probe.rows(\"safe\"); val cb = seed; return Probe.explicitRows(cb)!!"},
                new String[] {"array_root", "error", "return Probe.explicitArray(Probe.array(\"safe\"))!!"},
                new String[] {"primitive_root", "error", "return Probe.explicitPrimitive(Probe.primitiveArray(\"safe\"))!!"},
                new String[] {"supplier_root", "error", "return Probe.explicitSupplier(Probe.supplier(\"safe\"))!!"},
                new String[] {"generic_explicit", "error", "return Probe.explicitGeneric(Probe.strictRows(\"safe\"),\"safe\")!!"},
                new String[] {"written_result", "error", "return Probe.variable<List<String>>(Probe.rows(\"safe\"))!!"},
                new String[] {"constructor", "error", "val used = Probe.UseRows(Probe.rows(\"safe\")); return \"safe\""},
                new String[] {"nonnull_rows", "ok", "return Probe.explicitRows(Probe.goodRows(\"safe\"))!!"},
                new String[] {"nonnull_elements", "ok", "return Probe.explicitRows(Probe.nullableElements(\"safe\"))!!"},
                new String[] {"bare_unknown", "ok", "return Probe.unknownRows(Probe.rows(\"safe\"))!!"},
                new String[] {"nullable_target", "ok", "return Probe.explicitNullable(Probe.rows(\"safe\"))!!"},
                new String[] {"element_only", "ok", "return Probe.elementOnly(Probe.rows(\"safe\"))!!"},
                new String[] {"array_element_only", "ok", "return Probe.arrayElementOnly(Probe.array(\"safe\"))!!"},
                new String[] {"nonnull_array", "ok", "return Probe.explicitArray(Probe.goodArray(\"safe\"))!!"},
                new String[] {"nonnull_supplier", "ok", "return Probe.explicitSupplier(Probe.goodSupplier(\"safe\"))!!"},
                new String[] {"unknown_inputs", "ok", "return Probe.unmarkedInputs(Probe.safeInputs())!!"},
                new String[] {"unknown_nullable_inputs", "ok", "return Probe.unmarkedInputs(Probe.safeNullableInputs())!!"},
                new String[] {"argument_F", "ok", "return Probe.explicitRows(Probe.preserve(Probe.narrow()))!!"},
                new String[] {"written_F", "ok", "return Probe.explicitRows(Probe.narrowedFactory<Function<String?,List<String>>>())!!"},
                new String[] {"nonnull_override", "ok", "return Probe.overrideNN(Probe.goodOverride())!!"},
                new String[] {"nullable_override", "ok", "return Probe.overrideNullable(Probe.nullOverride())!!"},
                new String[] {"nonnull_constructor", "ok", "val used = Probe.UseRows(Probe.goodRows(\"safe\")); return \"safe\""},
                new String[] {"nullable_constructor", "ok", "val used = Probe.NullableRows(Probe.rows(\"safe\")); return \"safe\""},
                new String[] {"scalar_root", "error", "return Probe.explicitScalar(Probe.scalar(\"safe\"))!!"},
                new String[] {"nonnull_scalar", "ok", "return Probe.explicitScalar(Probe.goodScalar(\"safe\"))!!"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_supplemental_ok");
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void directCallbackFactoriesKeepDataResultRoots(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable List<String>>> F rows(T value) { return (F)(Function<T,@Nullable List<String>>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,List<String>>> F goodRows(T value) { return (F)(Function<T,List<String>>) x -> List.of("safe"); }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,List<@Nullable String>>> F nullableElements(T value) { return (F)(Function<T,List<@Nullable String>>) x -> Arrays.asList((String)null); }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String @Nullable []>> F array(T value) { return (F)(Function<T,String[]>) x -> null; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String[]>> F goodArray(T value) { return (F)(Function<T,String[]>) x -> new String[]{"safe"}; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String[]>> F nullableArrayElements(T value) { return (F)(Function<T,String[]>) x -> new String[]{null}; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,int @Nullable []>> F primitiveArray(T value) { return (F)(Function<T,int[]>) x -> null; }
                 public static <T extends @Nullable Object,E extends @Nullable Object,F extends Function<@Nullable T,@Nullable List<E>>> F genericRows(T value,E element) { return (F)(Function<T,List<E>>) x -> null; }
                 public interface RowsFn<T extends @Nullable Object> extends Function<@Nullable T,@Nullable List<String>> {}
                 public static <T extends @Nullable Object,F extends RowsFn<T>> F inheritedRows(T value) { return (F)(RowsFn<T>) x -> null; }
                 public interface NarrowFn extends Function<@Nullable String,@Nullable List<String>> { @Override List<String> apply(@Nullable String input); }
                 public static NarrowFn narrow() { return x -> List.of("safe"); }
                 public static <F extends Function<@Nullable String,@Nullable List<String>>> F preserve(F callback) { return callback; }
                 public static <F extends Function<@Nullable String,@Nullable List<String>>> F narrowedFactory() { return (F)narrow(); }
                 public static String takeRows(Function<@Nullable String,List<String>> callback) { return callback.apply(null).size()==1 ? "safe":"bad"; }
                 public static String takeNullableRows(Function<@Nullable String,@Nullable List<String>> callback) { return callback.apply(null)==null ? "safe":"rows"; }
                 public static String takeNullableElements(Function<@Nullable String,List<@Nullable String>> callback) { return callback.apply(null).size()==1 ? "safe":"bad"; }
                 public static String takeArray(Function<@Nullable String,String[]> callback) { return callback.apply(null).length==1 ? "safe":"bad"; }
                 public static String takeNullableArray(Function<@Nullable String,String @Nullable []> callback) { return callback.apply(null)==null ? "safe":"array"; }
                 public static String takeNullableArrayElements(Function<@Nullable String,@Nullable String[]> callback) { return callback.apply(null).length==1 ? "safe":"bad"; }
                 public static String takePrimitiveArray(Function<@Nullable String,int[]> callback) { return callback.apply(null).length==1 ? "safe":"bad"; }
                 @NullUnmarked public static String unknownRows(Function<@Nullable String,List<String>> callback) { return callback.apply(null)==null ? "safe":"rows"; }
                 @NullUnmarked public static String explicitRows(Function<@Nullable String,@NonNull List<String>> callback) { return callback.apply(null).size()==1 ? "safe":"bad"; }
                 public static <T extends @Nullable Object,F extends Function<T,@Nullable List<String>>> F strictRows(T value) { return (F)(Function<T,List<String>>) x -> null; }
                 @NullUnmarked public static <T> String unknownGenericRows(Function<T,List<String>> callback,T value) { return callback.apply(value)==null ? "safe":"bad"; }
                 @NullUnmarked public static <T> String explicitGenericRows(Function<T,@NonNull List<String>> callback,T value) { return callback.apply(value).isEmpty() ? "safe":"bad"; }
                 @NullUnmarked public static <T,R> String writtenRows(Function<T,R> callback,T value) { return callback.apply(value)==null ? "safe":"bad"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,int[]>> F goodPrimitiveArray(T value) { return (F)(Function<T,int[]>) x -> new int[]{1}; }
                 public static <F extends Supplier<@Nullable List<String>>> F nullableSupplier() { return (F)(Supplier<List<String>>) () -> null; }
                 public static <F extends Supplier<List<String>>> F safeSupplier() { return (F)(Supplier<List<String>>) () -> List.of("safe"); }
                 public static String takeSupplier(Supplier<List<String>> callback) { return callback.get().size()==1 ? "safe":"bad"; }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"rows_direct", "error", "return Probe.takeRows(Probe.rows(\"safe\"))"},
                new String[] {"rows_typed", "error", "val cb: Function<String?,List<String>> = Probe.rows(\"safe\"); return \"safe\""},
                new String[] {"rows_asserted", "error", "return Probe.takeRows(Probe.rows(\"safe\")!!)"},
                new String[] {"rows_alias", "error", "val seed = Probe.rows(\"safe\"); val cb = seed; return Probe.takeRows(cb)"},
                new String[] {"rows_inherited", "error", "return Probe.takeRows(Probe.inheritedRows(\"safe\"))"},
                new String[] {"rows_generic", "error", "return Probe.takeRows(Probe.genericRows(\"safe\", \"element\"))"},
                new String[] {"rows_write", "error", "var cb: Function<String?,List<String>> = Probe.goodRows(\"safe\"); cb = Probe.rows(\"safe\"); return \"safe\""},
                new String[] {"rows_conditional", "error", "return Probe.takeRows(if (flag) Probe.rows(\"safe\") else Probe.goodRows(\"safe\"))"},
                new String[] {"rows_asserted_conditional", "error", "return Probe.takeRows((if (flag) Probe.rows(\"safe\") else Probe.goodRows(\"safe\"))!!)"},
                new String[] {"rows_property", "error", "return \"safe\"", "val cb: Function<String?,List<String>> = Probe.rows(\"safe\")"},
                new String[] {"rows_property_write", "error", "val holder = Holder(); holder.cb = Probe.rows(\"safe\"); return \"safe\"", "class Holder {\n var cb: Function<String?,List<String>> = Probe.goodRows(\"safe\")\n}"},
                new String[] {"array_direct", "error", "return Probe.takeArray(Probe.array(\"safe\"))"},
                new String[] {"array_asserted", "error", "return Probe.takeArray(Probe.array(\"safe\")!!)"},
                new String[] {"array_primitive", "error", "return Probe.takePrimitiveArray(Probe.primitiveArray(\"safe\"))"},
                new String[] {"rows_nonnull_safe", "ok", "return Probe.takeRows(Probe.goodRows(\"safe\"))"},
                new String[] {"rows_elements_safe", "supported_ok", "return Probe.takeNullableElements(Probe.nullableElements(\"safe\"))"},
                new String[] {"array_nonnull_safe", "ok", "return Probe.takeArray(Probe.goodArray(\"safe\"))"},
                new String[] {"array_elements_safe", "supported_ok", "return Probe.takeNullableArrayElements(Probe.nullableArrayElements(\"safe\"))"},
                new String[] {"rows_nullable_target", "supported_ok", "return Probe.takeNullableRows(Probe.rows(\"safe\"))"},
                new String[] {"array_nullable_target", "supported_ok", "return Probe.takeNullableArray(Probe.array(\"safe\"))"},
                new String[] {"rows_narrow_override", "ok", "val cb: Probe.NarrowFn = Probe.narrowedFactory(); return if (cb.apply(null).size() == 1) \"safe\" else \"bad\""},
                new String[] {"rows_argument_bound", "ok", "val cb: Probe.NarrowFn = Probe.preserve(Probe.narrow()); return if (cb.apply(null).size() == 1) \"safe\" else \"bad\""},
                new String[] {"rows_written_bound", "ok", "return Probe.takeRows(Probe.narrowedFactory<Function<String?,List<String>>>())"},
                new String[] {"rows_unknown_consumer", "ok", "return Probe.unknownRows(Probe.rows(\"safe\"))!!"},
                new String[] {"rows_unknown_written", "ok", "return Probe.unknownGenericRows<String>(Probe.strictRows(\"safe\"),\"safe\")!!"},
                new String[] {"rows_explicit_written", "error", "return Probe.explicitGenericRows<String>(Probe.strictRows(\"safe\"),\"safe\")!!"},
                new String[] {"rows_nn_written", "error", "return Probe.writtenRows<String,List<String>>(Probe.strictRows(\"safe\"),\"safe\")!!"},
                new String[] {"rows_nullable_written", "ok", "return Probe.writtenRows<String,List<String>?>(Probe.strictRows(\"safe\"),\"safe\")!!"},
                new String[] {"primitive_array_safe", "ok", "return Probe.takePrimitiveArray(Probe.goodPrimitiveArray(\"safe\"))"},
                new String[] {"supplier_rows_direct", "error", "return Probe.takeSupplier(Probe.nullableSupplier())"},
                new String[] {"supplier_rows_typed", "error", "val cb: Supplier<List<String>> = Probe.nullableSupplier(); return \"safe\""},
                new String[] {"supplier_rows_safe", "ok", "return Probe.takeSupplier(Probe.safeSupplier())"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.List\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_supplemental_ok");
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void directCallbackFactoriesKeepScalarResultContracts(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> F directNullable(T value) { return (F)(Function<T,String>) x -> "safe"; }
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String>> F nullableResult(T value) { return (F)(Function<T,@Nullable String>) input -> null; }
                 public interface NullableResultFn<T extends @Nullable Object> extends Function<@Nullable T,@Nullable String> {}
                 public static <T extends @Nullable Object,F extends NullableResultFn<T>> F inheritedNullableResult(T value) { return (F)(NullableResultFn<T>) input -> null; }
                 public static <T extends @Nullable Object> Function<T,String> contextual() { return input -> "safe"; }
                 public static <T extends @Nullable Object> Function<T,T> identity() { return input -> input; }
                 public static String takeTrimmed(Function<@Nullable String,String> callback) { return callback.apply(null).trim(); }
                 public static <F extends Function<@Nullable String,@Nullable String>> F preserve(F callback) { return callback; }
                 public interface NarrowFn extends Function<@Nullable String,@Nullable String> { @Override String apply(@Nullable String input); }
                 public static NarrowFn narrow() { return x -> "safe"; }
                 public static <F extends Function<@Nullable String,@Nullable String>> F narrowedFactory() { return (F)narrow(); }
                 public static String takeNullableResult(Function<@Nullable String,@Nullable String> callback) { String result=callback.apply(null); return result == null ? "safe" : result; }
                 public static <R extends @Nullable Object> R genericResult(Function<@Nullable String,R> callback) { return callback.apply(null); }
                 public static Function<@Nullable String,String> nullable() { return x -> "safe"; }
                 public static <F extends Supplier<@Nullable String>> F nullableSupplier() { return (F)(Supplier<@Nullable String>) () -> null; }
                 public static <F extends Supplier<String>> F safeSupplier() { return (F)(Supplier<String>) () -> "safe"; }
                 public static String takeSupplier(Supplier<String> callback) { return callback.get().trim(); }
                 public static <T extends @Nullable Object,F extends Function<T,@Nullable String>> F nullableStrictResult(T value) { return (F)(Function<T,@Nullable String>) input -> null; }
                 @NullUnmarked public static <T> String unknownGenericStrictConsumer(Function<T,String> callback,T value) { String result = callback.apply(value); return result == null ? "safe" : result; }
                 @NullUnmarked public static <T> String explicitNonNullConsumer(Function<T,@NonNull String> callback,T value) { return callback.apply(value).trim(); }
                 @NullUnmarked public static <T,R> String writtenResultConsumer(Function<T,R> callback,T value) { R result = callback.apply(value); return result == null ? "safe" : result.toString(); }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"direct_nullable", "error", "return Probe.takeTrimmed(Probe.nullableResult(\"safe\"))"},
                new String[] {"asserted_nullable", "error", "return Probe.takeTrimmed(Probe.nullableResult(\"safe\")!!)"},
                new String[] {"typed_nullable", "error", "val cb: Function<String?,String> = Probe.nullableResult(\"safe\"); return Probe.takeTrimmed(cb)"},
                new String[] {"typed_asserted_nullable", "error", "val cb: Function<String?,String> = Probe.nullableResult(\"safe\")!!; return Probe.takeTrimmed(cb)"},
                new String[] {"unused_nullable", "error", "val cb: Function<String?,String> = Probe.nullableResult(\"safe\"); return \"safe\""},
                new String[] {"inferred_alias", "error", "val seed = Probe.nullableResult(\"safe\"); val cb = seed; return Probe.takeTrimmed(cb)"},
                new String[] {"inferred_asserted_alias", "error", "val seed = Probe.nullableResult(\"safe\"); val cb = seed!!; return Probe.takeTrimmed(cb)"},
                new String[] {"typed_write", "error", "var cb: Function<String?,String> = Probe.directNullable(\"safe\"); cb = Probe.nullableResult(\"safe\"); return \"safe\""},
                new String[] {"conditional_nullable", "error", "return Probe.takeTrimmed(if (flag) Probe.nullableResult(\"safe\") else Probe.directNullable(\"safe\"))"},
                new String[] {"conditional_asserted_nullable", "error", "return Probe.takeTrimmed((if (flag) Probe.nullableResult(\"safe\") else Probe.directNullable(\"safe\"))!!)"},
                new String[] {"property_nullable", "error", "return \"safe\"", "val cb: Function<String?,String> = Probe.nullableResult(\"safe\")"},
                new String[] {"property_write", "error", "val holder = Holder(); holder.cb = Probe.nullableResult(\"safe\"); return \"safe\"", "class Holder {\n var cb: Function<String?,String> = Probe.directNullable(\"safe\")\n}"},
                new String[] {"inherited_nullable", "error", "return Probe.takeTrimmed(Probe.inheritedNullableResult(\"safe\"))"},
                new String[] {"direct_nonnull", "ok", "return Probe.takeTrimmed(Probe.directNullable(\"safe\"))"},
                new String[] {"typed_nonnull", "ok", "val cb: Function<String?,String> = Probe.directNullable(\"safe\"); return Probe.takeTrimmed(cb)"},
                new String[] {"target_nullable", "supported_ok", "return Probe.takeNullableResult(Probe.nullableResult(\"safe\"))"},
                new String[] {"generic_result_target", "jar_supplemental_ok", "return Probe.genericResult(Probe.nullableResult(\"safe\")) ?: \"safe\""},
                new String[] {"bound_argument", "ok", "val cb: Probe.NarrowFn = Probe.preserve(Probe.narrow()); return cb.apply(null)"},
                new String[] {"narrow_override", "ok", "val cb: Probe.NarrowFn = Probe.narrowedFactory(); return cb.apply(null)"},
                new String[] {"narrow_written", "ok", "val cb: Probe.NarrowFn = Probe.narrowedFactory<Probe.NarrowFn>(); return cb.apply(null)"},
                new String[] {"identity_nullable", "ok", "val cb: Function<String?,String?> = Probe.identity(); return cb.apply(null) ?: \"safe\""},
                new String[] {"contextual_safe", "ok", "val cb: Function<String?,String> = Probe.contextual(); return cb.apply(null)!!"},
                new String[] {"supplier_direct_nullable", "error", "return Probe.takeSupplier(Probe.nullableSupplier())"},
                new String[] {"supplier_typed_nullable", "error", "val cb: Supplier<String> = Probe.nullableSupplier(); return \"safe\""},
                new String[] {"supplier_direct_safe", "ok", "return Probe.takeSupplier(Probe.safeSupplier())"},
                new String[] {"supplier_typed_safe", "ok", "val cb: Supplier<String> = Probe.safeSupplier(); return cb.get()!!"},
                new String[] {"written_witness_direct", "ok", "return Probe.takeTrimmed(Probe.narrowedFactory<Function<String?,String>>())"},
                new String[] {"written_witness_typed", "ok", "val cb: Function<String?,String> = Probe.narrowedFactory<Function<String?,String>>(); return Probe.takeTrimmed(cb)"},
                new String[] {"argument_bound_direct", "supported_ok", "return Probe.takeTrimmed(Probe.preserve(Probe.nullable()))"},
                new String[] {"argument_bound_typed", "supported_ok", "val cb: Function<String?,String> = Probe.preserve(Probe.nullable()); return Probe.takeTrimmed(cb)"},
                new String[] {"unknown_result_consumer", "ok", "return Probe.unknownGenericStrictConsumer<String>(Probe.nullableStrictResult(\"safe\"), \"safe\")!!"},
                new String[] {"explicit_nonnull_consumer", "error", "return Probe.explicitNonNullConsumer<String>(Probe.nullableStrictResult(\"safe\"), \"safe\")!!"},
                new String[] {"written_nonnull_result", "error", "return Probe.writtenResultConsumer<String,String>(Probe.nullableStrictResult(\"safe\"), \"safe\")!!"},
                new String[] {"written_nullable_result", "ok", "return Probe.writtenResultConsumer<String,String?>(Probe.nullableStrictResult(\"safe\"), \"safe\")!!"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\nimport java.util.function.Supplier\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean optional = test[1].equals("supported_ok") && binary && !nullAway
                            || test[1].equals("jar_supplemental_ok") && (!binary || nullAway);
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok")
                            || test[1].equals("jar_supplemental_ok");
                    if (!optional && result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!result.success() && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success()) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void directCallbackFactoriesKeepInputContracts(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign; import java.util.function.*; import org.jspecify.annotations.*;
                @NullMarked @SuppressWarnings({"unchecked","rawtypes"}) public class Probe {
                 public static Function<@Nullable String,String> nullable(){return x -> "safe";}
                 public static Function<String,String> strict(){return String::trim;}
                 public static <T extends @Nullable Object> Function<T,String> contextual(){return x -> "safe";}
                 public static <T extends @Nullable Object> Function<T,T> identity(){return x -> x;}
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> F directNullable(T value){return (F)(Function<T,String>)(x -> "safe");}
                 public static <T extends @Nullable Object,F extends Function<@NonNull T,String>> F directStrict(T value){return (F)(Function<T,String>)(x -> x.toString());}
                 public static <F extends Function<@Nullable String,String>> F closedNullable(){return (F)nullable();}
                 public static <F extends Function<String,String>> F closedStrict(){return (F)strict();}
                 public static String take(Function<@Nullable String,String> callback){return callback.apply(null);}
                 public static <T extends @Nullable Object,G,F extends Function<@Nullable T,G>> F higher(T value,G output){return (F)(Function<T,G>)(x -> output);}
                 public static String takeNested(Function<@Nullable String,Function<@Nullable String,String>> callback){return callback.apply(null).apply(null);}
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,@Nullable String>> F nullableResult(T value){return (F)(Function<T,String>)(x -> null);}
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"direct_safe", "ok", "return Probe.take(Probe.directNullable(\"safe\"))"},
                new String[] {"direct_strict", "error", "return Probe.take(Probe.directStrict(\"safe\"))"},
                new String[] {"direct_asserted_safe", "ok", "return Probe.take(Probe.directNullable(\"safe\")!!)"},
                new String[] {"direct_asserted_strict", "error", "return Probe.take(Probe.directStrict(\"safe\")!!)"},
                new String[] {"closed_safe", "ok", "return Probe.take(Probe.closedNullable())"},
                new String[] {"closed_strict", "error", "return Probe.take(Probe.closedStrict())"},
                new String[] {"typed_safe", "ok", "val cb: Function<String?,String> = Probe.directNullable(\"safe\"); return Probe.take(cb)"},
                new String[] {"typed_strict", "error", "val cb: Function<String?,String> = Probe.directStrict(\"safe\"); return Probe.take(cb)"},
                new String[] {"typed_asserted_safe", "ok", "val cb: Function<String?,String> = Probe.directNullable(\"safe\")!!; return Probe.take(cb)"},
                new String[] {"typed_asserted_strict", "error", "val cb: Function<String?,String> = Probe.directStrict(\"safe\")!!; return Probe.take(cb)"},
                new String[] {"typed_plain_safe", "ok", "val cb: Function<String?,String> = Probe.nullable(); return Probe.take(cb)"},
                new String[] {"typed_plain_strict", "error", "val cb: Function<String?,String> = Probe.strict(); return Probe.take(cb)"},
                new String[] {"write_safe", "ok", "var cb: Function<String?,String> = Probe.nullable(); cb = Probe.directNullable(\"safe\"); return Probe.take(cb)"},
                new String[] {"write_strict", "error", "var cb: Function<String?,String> = Probe.nullable(); cb = Probe.directStrict(\"safe\"); return Probe.take(cb)"},
                new String[] {"write_plain_strict", "error", "var cb: Function<String?,String> = Probe.nullable(); cb = Probe.strict(); return Probe.take(cb)"},
                new String[] {"conditional_safe", "supported_ok", "return Probe.take(if (flag) Probe.directNullable(\"safe\") else Probe.nullable())"},
                new String[] {"conditional_strict", "error", "return Probe.take(if (flag) Probe.directStrict(\"safe\") else Probe.nullable())"},
                new String[] {"typed_conditional_strict", "error", "val cb: Function<String?,String> = if (flag) Probe.directStrict(\"safe\") else Probe.nullable(); return Probe.take(cb)"},
                new String[] {"write_conditional_strict", "error", "var cb: Function<String?,String> = Probe.nullable(); cb = if (flag) Probe.directStrict(\"safe\") else cb; return Probe.take(cb)"},
                new String[] {"unused_write_strict", "error", "var cb: Function<String?,String> = Probe.nullable(); cb = Probe.directStrict(\"safe\"); return \"safe\""},
                new String[] {"unused_inferred_mutation", "error", "var cb = Probe.directNullable(\"safe\"); cb = Probe.directStrict(\"safe\"); return \"safe\""},
                new String[] {"strict_consumer", "ok", "val cb: Function<String,String> = Probe.directStrict(\"safe\"); return cb.apply(\"safe\")!!"},
                new String[] {"nullable_to_strict_consumer", "ok", "val cb: Function<String,String> = Probe.directNullable(\"safe\"); return cb.apply(\"safe\")!!"},
                new String[] {"property_safe", "ok", "return Probe.take(callback)", "val callback: Function<String?,String> = Probe.directNullable(\"safe\")"},
                new String[] {"property_strict", "error", "return \"safe\"", "val callback: Function<String?,String> = Probe.directStrict(\"safe\")"},
                new String[] {"property_plain_strict", "error", "return \"safe\"", "val callback: Function<String?,String> = Probe.strict()"},
                new String[] {"property_write_safe", "ok", "val holder = Holder(); holder.callback = Probe.directNullable(\"safe\"); return Probe.take(holder.callback)", "class Holder {\n var callback: Function<String?,String> = Probe.nullable()\n}"},
                new String[] {"property_write_strict", "error", "val holder = Holder(); holder.callback = Probe.directStrict(\"safe\"); return \"safe\"", "class Holder {\n var callback: Function<String?,String> = Probe.nullable()\n}"},
                new String[] {"property_write_plain_strict", "error", "val holder = Holder(); holder.callback = Probe.strict(); return \"safe\"", "class Holder {\n var callback: Function<String?,String> = Probe.nullable()\n}"},
                new String[] {"deferred_higher_safe", "error", "return Probe.takeNested(Probe.higher(\"safe\", Probe.nullable()))", ""},
                new String[] {"deferred_higher_strict", "error", "return Probe.takeNested(Probe.higher(\"safe\", Probe.strict()))", ""},
                new String[] {"deferred_nullable_result", "error", "return Probe.take(Probe.nullableResult(\"safe\"))", ""},
                new String[] {"nullable_value_safe", "ok", "val token: String? = if (flag) null else \"safe\"; return Probe.take(Probe.directNullable(token))"},
                new String[] {"nullable_value_strict", "error", "val token: String? = if (flag) null else \"safe\"; return Probe.take(Probe.directStrict(token))"},
                new String[] {"explicit_nullable", "ok", "return Probe.take(Probe.closedNullable<Function<String?,String>>())"},
                new String[] {"explicit_strict", "error", "return Probe.take(Probe.closedNullable<Function<String,String>>())"},
                new String[] {"contextual_safe", "ok", "val cb: Function<String?,String> = Probe.contextual(); return Probe.take(cb)"},
                new String[] {"contextual_identity", "ok", "val cb: Function<String?,String?> = Probe.identity(); return cb.apply(null) ?: \"safe\""},
                new String[] {"contextual_mixed_strict", "error", "val cb: Function<String?,String> = if (flag) Probe.contextual() else Probe.strict(); return Probe.take(cb)"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    // These boundaries retain a conservative binary supplemental rejection;
                    // other modes have preexisting result-checking gaps outside this input fix.
                    if (test[0].startsWith("deferred_") && (!binary || nullAway)) { continue; }
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.function.Function\n" + (test.length > 3 ? test[3] + "\n" : "") + "fn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = test[1].equals("ok") || test[1].equals("supported_ok") && (!binary || nullAway);
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!accepted && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success() && accepted) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void dependentCallbackBoundsKeepKnownLayouts(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign; import java.util.*; import java.util.function.*; import org.jspecify.annotations.*; @NullMarked public class Probe {
                 public static Function<@Nullable String,String> nullable(){return x -> "safe";}
                 public static Function<String,String> strict(){return x -> x.trim();}
                 public static List<Function<@Nullable String,String>> nullableList(){return List.of(nullable());}
                 public static <F extends Function<@Nullable String,String>> List<F> genericNullable(){return (List)nullableList();}
                 public static <F extends Function<String,String>> List<F> genericStrict(){return (List)List.of(strict());}
                 public static <F extends Function<@Nullable String,String>> List<List<F>> nestedNullable(){return List.of(genericNullable());}
                 public static <F extends Function<String,String>> List<List<F>> nestedStrict(){return List.of(genericStrict());}
                 public static List<List<Function<@Nullable String,String>>> nestedConcrete(){return List.of(nullableList());}
                 public static <F extends Supplier<String>> List<F> safeOutputs(){return (List)List.of((Supplier<String>) () -> "safe");}
                 public static <F extends Supplier<@Nullable String>> List<F> maybeOutputs(){return (List)List.of((Supplier<@Nullable String>) () -> null);}
                 public static List<Function<String,String>> strictList(){return List.of(strict());}
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> List<F> dependentNullable(T value){return (List)List.of((Function<T,String>)(x -> "safe"));}
                 public static <T extends @Nullable Object,F extends Function<@NonNull T,String>> List<F> dependentStrict(T value){return (List)List.of((Function<T,String>)(x -> x.toString()));}
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> List<List<F>> nestedDependentNullable(T value){return List.of(dependentNullable(value));}
                 public static <T extends @Nullable Object,F extends Function<@NonNull T,String>> List<List<F>> nestedDependentStrict(T value){return List.of(dependentStrict(value));}
                 public static <T extends @Nullable Object,F extends Function<T,String>> List<F> byValue(T value){return (List)List.of((Function<T,String>)(x -> "safe"));}
                 public static <T,F extends Function<T,String>> List<F> byValueNN(T value){return (List)List.of((Function<T,String>)(x -> x.toString()));}
                 public static class BoundBox<T extends @Nullable Object> {
                  public <F extends Function<@Nullable T,String>> List<F> nullable(){return (List)nullableList();}
                  public <F extends Function<@NonNull T,String>> List<F> strict(){return (List)strictList();}
                 }
                 public static BoundBox<String> box(){return new BoundBox<>();}
                 public static BoundBox<@Nullable String> nullableBox(){return new BoundBox<>();}
                 public static <T extends @Nullable Object,F extends Function<T @Nullable [],String>> List<F> arrayNullable(T value){return (List)List.of((Function<T[],String>)(x -> "safe"));}
                 public static <T extends @Nullable Object,F extends Function<T @NonNull [],String>> List<F> arrayStrict(T value){return (List)List.of((Function<T[],String>)(x -> x.length == 0 ? "safe" : "safe"));}
                 public static <F extends Function<? extends @Nullable String,String>> List<F> upperClosedStrict(){return (List)strictList();}
                 public static <T extends @Nullable Object,F extends Function<? extends @Nullable T,String>> List<F> upperDependentStrict(T value){return (List)List.of((Function<T,String>)(x -> x.toString()));}
                 public static <F extends Function<? super @Nullable String,String>> List<F> lowerClosedNullable(){return (List)nullableList();}
                 public static <T extends @Nullable Object,F extends Function<? super @Nullable T,String>> List<F> lowerDependentNullable(T value){return (List)List.of((Function<T,String>)(x -> "safe"));}
                 public static <F extends Function<String @Nullable [],String>> List<F> closedArrayNullable(){return (List)List.of((Function<String[],String>)(x -> "safe"));}
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> F[] resultArrayNullable(T value){return (F[])new Function[]{(Function<T,String>)(x -> "safe")};}
                 public static <T extends @Nullable Object,F extends Function<@NonNull T,String>> F[] resultArrayStrict(T value){return (F[])new Function[]{(Function<T,String>)(x -> x.toString())};}
                 public static <T extends @Nullable Object,F extends Function<@Nullable T,String>> Supplier<F> supplierNullable(T value){return () -> (F)(Function<T,String>)(x -> "safe");}
                 public static <T extends @Nullable Object,F extends Function<@NonNull T,String>> Supplier<F> supplierStrict(T value){return () -> (F)(Function<T,String>)(x -> x.toString());}
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"self_assignment", "supplemental_ok", "var cb = Probe.dependentNullable(\"safe\"); cb = cb; return \"safe\""},
                new String[] {"self_assertion", "supplemental_ok", "var cb = Probe.dependentNullable(\"safe\"); cb = cb!!; return \"safe\""},
                new String[] {"conditional_self", "ok", "var cb = Probe.dependentNullable(\"safe\"); cb = if (flag) cb else cb; return \"safe\""},
                new String[] {"conditional_self_matching", "ok", "var cb = Probe.dependentNullable(\"safe\"); cb = if (flag) cb else Probe.dependentNullable(\"safe\"); return \"safe\""},
                new String[] {"conditional_self_strict", "error", "var cb = Probe.dependentNullable(\"safe\"); cb = if (flag) cb else Probe.dependentStrict(\"safe\"); return \"safe\""},
                new String[] {"asserted_conditional_self", "ok", "var cb = Probe.dependentNullable(\"safe\"); cb = (if (flag) cb else cb)!!; return \"safe\""},
                new String[] {"asserted_conditional_matching", "ok", "var cb = Probe.dependentNullable(\"safe\"); cb = (if (flag) cb else Probe.dependentNullable(\"safe\"))!!; return \"safe\""},
                new String[] {"asserted_conditional_strict", "error", "var cb = Probe.dependentNullable(\"safe\"); cb = (if (flag) cb else Probe.dependentStrict(\"safe\"))!!; return \"safe\""},
                new String[] {"original_npe", "error", "var original = Probe.dependentNullable(\"safe\"); original = Probe.dependentStrict(\"safe\"); val cb = if (flag) original else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"unused_narrowing", "error", "var cb = Probe.dependentNullable(\"safe\"); cb = Probe.dependentStrict(\"safe\"); return \"safe\""},
                new String[] {"unused_widening", "error", "var cb = Probe.dependentStrict(\"safe\"); cb = Probe.dependentNullable(\"safe\"); return \"safe\""},
                new String[] {"same_contract", "ok", "var cb = Probe.dependentNullable(\"safe\"); cb = Probe.dependentNullable(\"safe\"); return \"safe\""},
                new String[] {"alias_False_False", "error", "val original = Probe.dependentNullable(\"safe\"); var cb = original; cb = Probe.dependentStrict(\"safe\"); return \"safe\""},
                new String[] {"alias_False_True", "ok", "val original = Probe.dependentNullable(\"safe\"); var cb = original; cb = Probe.dependentNullable(\"safe\"); return \"safe\""},
                new String[] {"alias_True_False", "error", "val original = Probe.dependentNullable(\"safe\"); var cb = original!!; cb = Probe.dependentStrict(\"safe\"); return \"safe\""},
                new String[] {"alias_True_True", "ok", "val original = Probe.dependentNullable(\"safe\"); var cb = original!!; cb = Probe.dependentNullable(\"safe\"); return \"safe\""},
                new String[] {"conditional_initial_bad", "error", "var cb = if (flag) Probe.dependentNullable(\"safe\") else Probe.nullableList(); cb = Probe.dependentStrict(\"safe\"); return \"safe\""},
                new String[] {"conditional_initial_safe", "ok", "var cb = if (flag) Probe.dependentNullable(\"safe\") else Probe.nullableList(); cb = Probe.dependentNullable(\"safe\"); return \"safe\""},
                new String[] {"conditional_rhs_bad", "error", "var cb = Probe.dependentNullable(\"safe\"); cb = if (flag) Probe.dependentNullable(\"safe\") else Probe.dependentStrict(\"safe\"); return \"safe\""},
                new String[] {"conditional_rhs_safe", "ok", "var cb = Probe.dependentNullable(\"safe\"); cb = if (flag) Probe.dependentNullable(\"safe\") else Probe.dependentNullable(\"safe\"); return \"safe\""},
                new String[] {"nested_bad", "error", "var cb = Probe.nestedDependentNullable(\"safe\"); cb = Probe.nestedDependentStrict(\"safe\"); return \"safe\""},
                new String[] {"nested_safe", "ok", "var cb = Probe.nestedDependentNullable(\"safe\"); cb = Probe.nestedDependentNullable(\"safe\"); return \"safe\""},
                new String[] {"loop_bad", "error", "var cb = Probe.dependentNullable(\"safe\"); var current = flag; while (current) { cb = Probe.dependentStrict(\"safe\"); current = false }; return \"safe\""},
                new String[] {"loop_safe", "ok", "var cb = Probe.dependentNullable(\"safe\"); var current = flag; while (current) { cb = Probe.dependentNullable(\"safe\"); current = false }; return \"safe\""},
                new String[] {"bound_safe", "supported_ok", "val cb = if (flag) Probe.dependentNullable(\"safe\") else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"bound_alias_safe", "supported_ok", "val original = Probe.dependentNullable(\"safe\"); val cb = if (flag) original else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"bound_bad", "error", "val cb = if (flag) Probe.dependentStrict(\"safe\") else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"value_nullable_bad", "error", "val token: String? = if (flag) null else \"safe\"; var cb = Probe.byValue(token); cb = Probe.dependentStrict(token); val chosen = if (flag) cb else Probe.nullableList(); return take(chosen.getFirst())"},
                new String[] {"value_nullable_alias_bad", "error", "val token: String? = if (flag) null else \"safe\"; val seed = Probe.byValue(token); var cb = seed; cb = Probe.dependentStrict(token); val chosen = if (flag) cb else Probe.nullableList(); return take(chosen.getFirst())"},
                new String[] {"value_nullable_same", "ok", "val token: String? = if (flag) null else \"safe\"; var cb = Probe.byValue(token); cb = Probe.byValue(token); return \"safe\""},
                new String[] {"value_nullable_bound_safe", "supported_ok", "val token: String? = if (flag) null else \"safe\"; val cb = if (flag) Probe.byValue(token) else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"nn_argument_control", "supplemental_ok", "val token: String? = if (flag) null else \"safe\"; val cb = Probe.byValueNN(token); return \"safe\""},
                new String[] {"nn_bound_control", "error", "val token: String? = if (flag) null else \"safe\"; val cb = if (flag) Probe.byValueNN(token) else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"receiver_bad", "error", "val box = Probe.box(); var cb = box.nullable(); cb = box.strict(); return \"safe\""},
                new String[] {"receiver_safe", "ok", "val box = Probe.box(); var cb = box.nullable(); cb = box.nullable(); return \"safe\""},
                new String[] {"receiver_nonnull_override", "error", "val box = Probe.nullableBox(); val cb = if (flag) box.strict() else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"array_reverse_bad", "error", "var cb = Probe.arrayStrict(\"safe\"); cb = Probe.arrayNullable(\"safe\"); return \"safe\""},
                new String[] {"array_compatible_safe", "ok", "val cb = if (flag) Probe.arrayNullable(\"safe\") else Probe.closedArrayNullable(); return \"safe\""},
                new String[] {"array_conditional_strict_bad", "error", "val cb = if (flag) Probe.arrayStrict(\"safe\") else Probe.closedArrayNullable(); return \"safe\""},
                new String[] {"returned_array_bad", "error", "var cb = Probe.resultArrayNullable(\"safe\"); cb = Probe.resultArrayStrict(\"safe\"); return \"safe\""},
                new String[] {"returned_array_safe", "ok", "var cb = Probe.resultArrayNullable(\"safe\"); cb = Probe.resultArrayNullable(\"safe\"); return \"safe\""},
                new String[] {"returned_supplier_bad", "error", "var cb = Probe.supplierNullable(\"safe\"); cb = Probe.supplierStrict(\"safe\"); return \"safe\""},
                new String[] {"returned_supplier_safe", "ok", "var cb = Probe.supplierNullable(\"safe\"); cb = Probe.supplierNullable(\"safe\"); return \"safe\""},
                new String[] {"array_bad", "error", "var cb = Probe.arrayNullable(\"safe\"); cb = Probe.arrayStrict(\"safe\"); return \"safe\""},
                new String[] {"array_safe", "ok", "var cb = Probe.arrayNullable(\"safe\"); cb = Probe.arrayNullable(\"safe\"); return \"safe\""},
                new String[] {"upper_closed_strict_safe", "ok", "val cb = if (flag) Probe.upperClosedStrict() else Probe.strictList(); return \"safe\""},
                new String[] {"upper_dependent_strict_safe", "ok", "val cb = if (flag) Probe.upperDependentStrict(\"safe\") else Probe.strictList(); return \"safe\""},
                new String[] {"lower_closed_safe", "supplemental_ok", "val cb = if (flag) Probe.lowerClosedNullable() else Probe.nullableList(); return cb.getFirst()!!.apply(null)!!"},
                new String[] {"lower_dependent_safe", "supplemental_ok", "val cb = if (flag) Probe.lowerDependentNullable(\"safe\") else Probe.nullableList(); return cb.getFirst()!!.apply(null)!!"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.List\nimport java.util.function.Function\nimport java.util.function.Supplier\nfn take(cb: Function<String?,String>) -> String = cb.apply(null)!!\nfn takeStrict(cb: Function<String,String>) -> String = cb.apply(\"safe\")!!\nfn takeStrings(values: List<String>) -> String = values.getFirst().trim()\nfn takeMaybeStrings(values: List<String?>) -> String = values.getFirst() ?: \"safe\"\nfn consumeMaybe(cb: Supplier<String?>) -> String = cb.get() ?: \"safe\"\nfn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = test[1].equals("ok") || test[1].equals("supplemental_ok") && !nullAway
                            || test[1].equals("supported_ok") && (!binary || nullAway);
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!accepted && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")
                                    || test[1].equals("supplemental_ok") && nullAway && d.code().id().equals("AXL100")
                                    && d.message().contains("assigned to itself")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success() && accepted) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void mutableGenericCallbacksKeepFrozenBounds(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign; import java.util.*; import java.util.function.*; import org.jspecify.annotations.*; @NullMarked public class Probe {
                 public static Function<@Nullable String,String> nullable(){return x -> "safe";}
                 public static Function<String,String> strict(){return x -> x.trim();}
                 public static List<Function<@Nullable String,String>> nullableList(){return List.of(nullable());}
                 public static <F extends Function<@Nullable String,String>> List<F> genericNullable(){return (List)nullableList();}
                 public static <F extends Function<String,String>> List<F> genericStrict(){return (List)List.of(strict());}
                 public static <F extends Function<@Nullable String,String>> List<List<F>> nestedNullable(){return List.of(genericNullable());}
                 public static <F extends Function<String,String>> List<List<F>> nestedStrict(){return List.of(genericStrict());}
                 public static List<List<Function<@Nullable String,String>>> nestedConcrete(){return List.of(nullableList());}
                 public static <F extends Supplier<String>> List<F> safeOutputs(){return (List)List.of((Supplier<String>) () -> "safe");}
                 public static <F extends Supplier<@Nullable String>> List<F> maybeOutputs(){return (List)List.of((Supplier<@Nullable String>) () -> null);}
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"self_assignment", "supplemental_ok", "var cb = Probe.genericNullable(); cb = cb; return \"safe\""},
                new String[] {"self_assertion", "supplemental_ok", "var cb = Probe.genericNullable(); cb = cb!!; return \"safe\""},
                new String[] {"conditional_self", "ok", "var cb = Probe.genericNullable(); cb = if (flag) cb else cb; return \"safe\""},
                new String[] {"conditional_self_matching", "ok", "var cb = Probe.genericNullable(); cb = if (flag) cb else Probe.genericNullable(); return \"safe\""},
                new String[] {"conditional_self_strict", "error", "var cb = Probe.genericNullable(); cb = if (flag) cb else Probe.genericStrict(); return \"safe\""},
                new String[] {"asserted_conditional_self", "ok", "var cb = Probe.genericNullable(); cb = (if (flag) cb else cb)!!; return \"safe\""},
                new String[] {"asserted_conditional_matching", "ok", "var cb = Probe.genericNullable(); cb = (if (flag) cb else Probe.genericNullable())!!; return \"safe\""},
                new String[] {"asserted_conditional_strict", "error", "var cb = Probe.genericNullable(); cb = (if (flag) cb else Probe.genericStrict())!!; return \"safe\""},
                new String[] {"original_npe", "error", "var original = Probe.genericNullable(); original = Probe.genericStrict(); val cb = if (flag) original else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"unused_narrowing", "error", "var cb = Probe.genericNullable(); cb = Probe.genericStrict(); return \"safe\""},
                new String[] {"unused_widening", "error", "var cb = Probe.genericStrict(); cb = Probe.genericNullable(); return \"safe\""},
                new String[] {"same_contract", "ok", "var cb = Probe.genericNullable(); cb = Probe.genericNullable(); return \"safe\""},
                new String[] {"alias_False_False", "error", "val original = Probe.genericNullable(); var cb = original; cb = Probe.genericStrict(); return \"safe\""},
                new String[] {"alias_False_True", "ok", "val original = Probe.genericNullable(); var cb = original; cb = Probe.genericNullable(); return \"safe\""},
                new String[] {"alias_True_False", "error", "val original = Probe.genericNullable(); var cb = original!!; cb = Probe.genericStrict(); return \"safe\""},
                new String[] {"alias_True_True", "ok", "val original = Probe.genericNullable(); var cb = original!!; cb = Probe.genericNullable(); return \"safe\""},
                new String[] {"conditional_initial_bad", "error", "var cb = if (flag) Probe.genericNullable() else Probe.nullableList(); cb = Probe.genericStrict(); return \"safe\""},
                new String[] {"conditional_initial_safe", "ok", "var cb = if (flag) Probe.genericNullable() else Probe.nullableList(); cb = Probe.genericNullable(); return \"safe\""},
                new String[] {"conditional_rhs_bad", "error", "var cb = Probe.genericNullable(); cb = if (flag) Probe.genericNullable() else Probe.genericStrict(); return \"safe\""},
                new String[] {"conditional_rhs_safe", "ok", "var cb = Probe.genericNullable(); cb = if (flag) Probe.genericNullable() else Probe.genericNullable(); return \"safe\""},
                new String[] {"nested_bad", "error", "var cb = Probe.nestedNullable(); cb = Probe.nestedStrict(); return \"safe\""},
                new String[] {"nested_safe", "ok", "var cb = Probe.nestedNullable(); cb = Probe.nestedNullable(); return \"safe\""},
                new String[] {"loop_bad", "error", "var cb = Probe.genericNullable(); var current = flag; while (current) { cb = Probe.genericStrict(); current = false }; return \"safe\""},
                new String[] {"loop_safe", "ok", "var cb = Probe.genericNullable(); var current = flag; while (current) { cb = Probe.genericNullable(); current = false }; return \"safe\""},
                new String[] {"output_widening", "ok", "var cb = Probe.safeOutputs(); cb = Probe.maybeOutputs(); return \"safe\""},
                new String[] {"output_narrowing", "ok", "var cb = Probe.maybeOutputs(); cb = Probe.safeOutputs(); return \"safe\""});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.List\nimport java.util.function.Function\nimport java.util.function.Supplier\nfn take(cb: Function<String?,String>) -> String = cb.apply(null)!!\nfn takeStrict(cb: Function<String,String>) -> String = cb.apply(\"safe\")!!\nfn takeStrings(values: List<String>) -> String = values.getFirst().trim()\nfn takeMaybeStrings(values: List<String?>) -> String = values.getFirst() ?: \"safe\"\nfn consumeMaybe(cb: Supplier<String?>) -> String = cb.get() ?: \"safe\"\nfn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = test[1].equals("ok") || test[1].equals("supplemental_ok") && !nullAway;
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!accepted && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")
                                    || test[1].equals("supplemental_ok") && nullAway && d.code().id().equals("AXL100")
                                    && d.message().contains("assigned to itself")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success() && accepted) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void conditionalCallbacksRespectClosedMethodBounds(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign; import java.util.*; import java.util.function.*; import org.jspecify.annotations.*; @NullMarked public class Probe {
                 public static Function<@Nullable String,String> nullable(){return x -> "safe";}
                 public static Function<String,String> strict(){return x -> x.trim();}
                 public static List<Function<@Nullable String,String>> nullableList(){return List.of(nullable());}
                 public static <F extends Function<@Nullable String,String>> List<F> genericNullable(){return (List)nullableList();}
                 public static <F extends Function<String,String>> List<F> genericStrict(){return (List)List.of(strict());}
                 public static <F extends Function<@Nullable String,String>> List<List<F>> nestedNullable(){return List.of(genericNullable());}
                 public static <F extends Function<String,String>> List<List<F>> nestedStrict(){return List.of(genericStrict());}
                 public static List<List<Function<@Nullable String,String>>> nestedConcrete(){return List.of(nullableList());}
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"explicit_nullable_authoritative", "all_ok", "val cb = if (flag) Probe.genericNullable<Function<String?,String>>() else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"explicit_strict_authoritative", "error", "val cb = if (flag) Probe.genericNullable<Function<String,String>>() else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"mixed_safe", "supported_ok", "val cb = if (flag) Probe.genericNullable() else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"reverse_safe", "supported_ok", "val cb = if (flag) Probe.nullableList() else Probe.genericNullable(); return take(cb.getFirst())"},
                new String[] {"mixed_bad", "error", "val cb = if (flag) Probe.genericStrict() else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"reverse_bad", "error", "val cb = if (flag) Probe.nullableList() else Probe.genericStrict(); return take(cb.getFirst())"},
                new String[] {"alias_safe", "supported_ok", "val original = Probe.genericNullable(); val cb = if (flag) original else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"chained_alias_safe", "supported_ok", "val original = Probe.genericNullable(); val alias = original; val cb = if (flag) alias else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"alias_bad", "error", "val original = Probe.genericStrict(); val cb = if (flag) original else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"nested_safe", "supported_ok", "val cb = if (flag) Probe.nestedNullable() else Probe.nestedConcrete(); return take(cb.getFirst()!!.getFirst()!!)"},
                new String[] {"nested_bad", "error", "val cb = if (flag) Probe.nestedStrict() else Probe.nestedConcrete(); return take(cb.getFirst()!!.getFirst()!!)"},
                new String[] {"same_generic_safe", "supported_ok", "val cb = if (flag) Probe.genericNullable() else Probe.genericNullable(); return take(cb.getFirst())"},
                new String[] {"direct_safe", "supported_ok", "return take(Probe.genericNullable().getFirst())"},
                new String[] {"direct_bad", "error", "return take(Probe.genericStrict().getFirst())"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.List\nimport java.util.function.Function\nimport java.util.function.Supplier\nfn take(cb: Function<String?,String>) -> String = cb.apply(null)!!\nfn takeStrict(cb: Function<String,String>) -> String = cb.apply(\"safe\")!!\nfn takeStrings(values: List<String>) -> String = values.getFirst().trim()\nfn takeMaybeStrings(values: List<String?>) -> String = values.getFirst() ?: \"safe\"\nfn consumeMaybe(cb: Supplier<String?>) -> String = cb.get() ?: \"safe\"\nfn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    boolean accepted = test[1].equals("all_ok") || test[1].equals("supported_ok") && (!binary || nullAway);
                    if (result.success() != accepted) { failures.add(label + ": " + result.diagnostics()); }
                    if (!accepted && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success() && accepted) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void intersectionShapesKeepEachGenericOwner(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign; import java.util.*; import java.util.function.*; import org.jspecify.annotations.*; @NullMarked public class Probe {
                 public static Function<@Nullable String,String> nullable() { return x -> "safe"; }
                 public static Function<String,String> strict() { return x -> x.trim(); }
                 public static <T extends @Nullable Object> T id(T value) { return value; }
                 public interface Carrier<T> { T value(); }
                 public static class DualLeft<A,B> implements Carrier<A>, Supplier<B> { A a; B b; public DualLeft(A a,B b) {this.a=a;this.b=b;} public A value(){return a;} public B get(){return b;} }
                 public static class DualRight<A,B> implements Carrier<A>, Supplier<B> { A a; B b; public DualRight(A a,B b) {this.a=a;this.b=b;} public A value(){return a;} public B get(){return b;} }
                 public static DualLeft<List<@Nullable String>,List<String>> leftMaybe() {return new DualLeft<>(Arrays.asList((String)null),List.of("safe"));}
                 public static DualRight<List<@Nullable String>,List<String>> rightMaybe() {return new DualRight<>(Arrays.asList((String)null),List.of("safe"));}
                 public static DualLeft<List<String>,List<String>> leftSafe() {return new DualLeft<>(List.of("safe"),List.of("safe"));}
                 public static DualRight<List<String>,List<String>> rightSafe() {return new DualRight<>(List.of("safe"),List.of("safe"));}
                 public static String takeCarrier(Carrier<List<String>> c){return c.value().getFirst().trim();}
                 @NullUnmarked public static class Cell<T> { public T value; public Cell(T x){value=x;} public void set(T x){value=x;} public static <T> void put(Cell<T> cell,T value){cell.value=value;} }
                 public static <T> Cell<T> cell(T x){return new Cell<>(x);}
                 public static <T> T pick(T first,T second){return second;}
                 public static <T> void replace(Cell<T> cell,Supplier<T> factory){cell.value=factory.get();}
                 public static String takeSupplier(Supplier<List<String>> value){return value.get().getFirst().trim();}
                 public static DualLeft<List<String>,List<@Nullable String>> leftOtherMaybe(){return new DualLeft<>(List.of("safe"),Arrays.asList((String)null));}
                 public static DualRight<List<String>,List<@Nullable String>> rightOtherMaybe(){return new DualRight<>(List.of("safe"),Arrays.asList((String)null));}
                 public static DualLeft<Function<@Nullable String,String>,List<String>> leftInputNullable(){return new DualLeft<>(nullable(),List.of("safe"));}
                 public static DualRight<Function<@Nullable String,String>,List<String>> rightInputNullable(){return new DualRight<>(nullable(),List.of("safe"));}
                 public static DualLeft<Function<String,String>,List<String>> leftInputStrict(){return new DualLeft<>(strict(),List.of("safe"));}
                 public static DualRight<Function<String,String>,List<String>> rightInputStrict(){return new DualRight<>(strict(),List.of("safe"));}
                 @NullUnmarked public static DualLeft<List<String>,List<String>> unknownLeft(){return leftSafe();}
                 @NullUnmarked public static DualRight<List<String>,List<String>> unknownRight(){return rightSafe();}
                 @NullUnmarked public static class ListCell<T> { public List<T> values; public ListCell(T value){values=List.of(value);} }
                 public static <T> ListCell<T> listCell(T value){return new ListCell<>(value);}
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"safe_Carrier", "ok", "val value = if (flag) Probe.leftSafe() else Probe.rightSafe(); return Probe.takeCarrier(value)"},
                new String[] {"safe_Supplier", "ok", "val value = if (flag) Probe.leftSafe() else Probe.rightSafe(); return Probe.takeSupplier(value)"},
                new String[] {"carrier_Carrier", "error", "val value = if (flag) Probe.leftMaybe() else Probe.rightMaybe(); return Probe.takeCarrier(value)"},
                new String[] {"carrier_Supplier", "ok", "val value = if (flag) Probe.leftMaybe() else Probe.rightMaybe(); return Probe.takeSupplier(value)"},
                new String[] {"supplier_Carrier", "ok", "val value = if (flag) Probe.leftOtherMaybe() else Probe.rightOtherMaybe(); return Probe.takeCarrier(value)"},
                new String[] {"supplier_Supplier", "error", "val value = if (flag) Probe.leftOtherMaybe() else Probe.rightOtherMaybe(); return Probe.takeSupplier(value)"},
                new String[] {"reverse_carrier", "error", "val value = if (flag) Probe.rightMaybe() else Probe.leftMaybe(); return Probe.takeCarrier(value)"},
                new String[] {"alias_bad", "error", "val value = if (flag) Probe.leftMaybe() else Probe.rightMaybe(); val alias = value; return Probe.takeCarrier(alias!!)"},
                new String[] {"identity_bad", "error", "val value = Probe.id(if (flag) Probe.leftMaybe() else Probe.rightMaybe()); return Probe.takeCarrier(value)"},
                new String[] {"identity_safe_owner", "ok", "val value = Probe.id(if (flag) Probe.leftMaybe() else Probe.rightMaybe()); return Probe.takeSupplier(value)"},
                new String[] {"list_bad", "error", "val values = java.util.List.of(if (flag) Probe.leftMaybe() else Probe.rightMaybe()); return Probe.takeCarrier(values.getFirst()!!)"},
                new String[] {"list_safe_owner", "ok", "val values = java.util.List.of(if (flag) Probe.leftMaybe() else Probe.rightMaybe()); return Probe.takeSupplier(values.getFirst()!!)"},
                new String[] {"reassign_bad", "error", "var value = if (flag) Probe.leftSafe() else Probe.rightSafe(); value = Probe.leftMaybe(); return Probe.takeCarrier(value)"},
                new String[] {"reassign_safe_owner", "supplemental_ok", "var value = if (flag) Probe.leftSafe() else Probe.rightSafe(); value = Probe.leftMaybe(); return Probe.takeSupplier(value)"},
                new String[] {"field_store_bad", "error", "val cell = Probe.cell(if (flag) Probe.leftSafe() else Probe.rightSafe()); cell.value = Probe.leftMaybe(); return Probe.takeCarrier(cell.value!!)"},
                new String[] {"method_store_bad", "error", "val cell = Probe.cell(if (flag) Probe.leftSafe() else Probe.rightSafe()); cell.set(Probe.leftMaybe()); return Probe.takeCarrier(cell.value!!)"},
                new String[] {"pick_store_bad", "error", "val value = Probe.pick(if (flag) Probe.leftSafe() else Probe.rightSafe(), Probe.leftMaybe()); return Probe.takeCarrier(value)"},
                new String[] {"callback_store_bad", "error", "val cell = Probe.cell(if (flag) Probe.leftSafe() else Probe.rightSafe()); Probe.replace(cell, { Probe.leftMaybe() }); return Probe.takeCarrier(cell.value!!)"},
                new String[] {"field_store_safe", "ok", "val cell = Probe.cell(if (flag) Probe.leftSafe() else Probe.rightSafe()); cell.value = Probe.leftSafe(); return Probe.takeCarrier(cell.value!!)"},
                new String[] {"method_store_safe", "ok", "val cell = Probe.cell(if (flag) Probe.leftSafe() else Probe.rightSafe()); cell.set(Probe.leftSafe()); return Probe.takeCarrier(cell.value!!)"},
                new String[] {"pick_store_safe", "ok", "val value = Probe.pick(if (flag) Probe.leftSafe() else Probe.rightSafe(), Probe.leftSafe()); return Probe.takeCarrier(value)"},
                new String[] {"callback_store_safe", "ok", "val cell = Probe.cell(if (flag) Probe.leftSafe() else Probe.rightSafe()); Probe.replace(cell, { Probe.leftSafe() }); return Probe.takeCarrier(cell.value!!)"},
                new String[] {"nested_field_bad", "error", "val cell = Probe.listCell(if (flag) Probe.leftSafe() else Probe.rightSafe()); cell.values = java.util.List.of(Probe.leftMaybe()); return Probe.takeCarrier(cell.values!!.getFirst()!!)"},
                new String[] {"nested_field_safe", "ok", "val cell = Probe.listCell(if (flag) Probe.leftSafe() else Probe.rightSafe()); cell.values = java.util.List.of(Probe.leftSafe()); return Probe.takeCarrier(cell.values!!.getFirst()!!)"},
                new String[] {"generic_put_bad", "error", "val cell = Probe.cell(if (flag) Probe.leftSafe() else Probe.rightSafe()); Probe.Cell.put(cell, Probe.leftMaybe()); return Probe.takeCarrier(cell.value!!)"},
                new String[] {"generic_put_safe", "ok", "val cell = Probe.cell(if (flag) Probe.leftSafe() else Probe.rightSafe()); Probe.Cell.put(cell, Probe.leftSafe()); return Probe.takeCarrier(cell.value!!)"},
                new String[] {"input_narrowing_bad", "error", "var value = if (flag) Probe.leftInputNullable() else Probe.rightInputNullable(); value = Probe.leftInputStrict(); return \"safe\""},
                new String[] {"input_widening_bad", "error", "var value = if (flag) Probe.leftInputStrict() else Probe.rightInputStrict(); value = Probe.leftInputNullable(); return \"safe\""},
                new String[] {"input_same_safe", "ok", "var value = if (flag) Probe.leftInputNullable() else Probe.rightInputNullable(); value = Probe.leftInputNullable(); return \"safe\""},
                new String[] {"frozen_alias_False_False", "error", "val original = if (flag) Probe.leftInputNullable() else Probe.rightInputNullable(); var copied = original; copied = Probe.leftInputStrict(); return \"safe\""},
                new String[] {"frozen_alias_False_True", "ok", "val original = if (flag) Probe.leftInputNullable() else Probe.rightInputNullable(); var copied = original; copied = Probe.leftInputNullable(); return \"safe\""},
                new String[] {"frozen_alias_True_False", "error", "val original = if (flag) Probe.leftInputNullable() else Probe.rightInputNullable(); var copied = original!!; copied = Probe.leftInputStrict(); return \"safe\""},
                new String[] {"frozen_alias_True_True", "ok", "val original = if (flag) Probe.leftInputNullable() else Probe.rightInputNullable(); var copied = original!!; copied = Probe.leftInputNullable(); return \"safe\""},
                new String[] {"frozen_concrete_alias_False", "error", "val left = Probe.leftInputNullable(); val right = Probe.rightInputNullable(); var value = if (flag) left else right; value = Probe.leftInputStrict(); return \"safe\""},
                new String[] {"frozen_concrete_alias_True", "ok", "val left = Probe.leftInputNullable(); val right = Probe.rightInputNullable(); var value = if (flag) left else right; value = Probe.leftInputNullable(); return \"safe\""},
                new String[] {"unknown_child_control", "source_ok", "val value = (if (flag) Probe.unknownLeft() else Probe.unknownRight())!!; return Probe.takeCarrier(value)"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.List\nimport java.util.function.Function\nimport java.util.function.Supplier\nfn take(cb: Function<String?,String>) -> String = cb.apply(null)!!\nfn takeStrict(cb: Function<String,String>) -> String = cb.apply(\"safe\")!!\nfn takeStrings(values: List<String>) -> String = values.getFirst().trim()\nfn takeMaybeStrings(values: List<String?>) -> String = values.getFirst() ?: \"safe\"\nfn consumeMaybe(cb: Supplier<String?>) -> String = cb.get() ?: \"safe\"\nfn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    if (result.success() != (test[1].equals("ok") || test[1].equals("supplemental_ok") && !nullAway || test[1].equals("source_ok") && !binary)) { failures.add(label + ": " + result.diagnostics()); }
                    if (!(test[1].equals("ok") || test[1].equals("supplemental_ok") && !nullAway || test[1].equals("source_ok") && !binary) && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")
                                    || test[0].equals("null_context_bad") && nullAway
                                    && d.code().name().equals("JAVAC") && d.message().contains("nullability")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success() && (test[1].equals("ok") || test[1].equals("supplemental_ok") || test[1].equals("source_ok"))) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void conditionalShapesProjectNestedGenericOwners(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign; import java.util.*; import java.util.function.*; import org.jspecify.annotations.*; @NullMarked public class Probe {
                 public static Function<@Nullable String,String> nullable() { return x -> "safe"; }
                 public static Function<String,String> strict() { return x -> x.trim(); }
                 public static List<Function<@Nullable String,String>> nullableList() { return List.of(nullable()); }
                 public static List<Function<String,String>> strictList() { return List.of(strict()); }
                 public static Supplier<@Nullable String> maybeSupplier() { return () -> null; }
                 public static Supplier<String> safeSupplier() { return () -> "safe"; }
                 public static List<Supplier<@Nullable String>> maybeOutputs() { return List.of(maybeSupplier()); }
                 public static <T extends @Nullable Object> Supplier<@NonNull T> certain(T x) { return () -> (T)"safe"; }
                 public static <T extends @Nullable Object> Supplier<@Nullable T> maybe(T x) { return () -> null; }
                 @NullUnmarked public static Supplier<String> unknown() { return () -> null; }
                 public static List<? extends Function<@Nullable String,String>> nullableUpper() { return nullableList(); }
                 public static List<? extends Function<String,String>> strictUpper() { return strictList(); }
                 public static Supplier<Function<@Nullable String,String>> nullableReturned() { return () -> nullable(); }
                 public static Supplier<Function<String,String>> strictReturned() { return () -> strict(); }
                 public static String takeArray(Function<@Nullable String,String>[] fs) { return fs[0].apply(null); }
                 public static Function<@Nullable String,String>[] nullableArray() { return new Function[]{nullable()}; }
                 public static Function<String,String>[] strictArray() { return new Function[]{strict()}; }
                 public static Supplier<? extends Function<@Nullable String,String>> nullableNested() { return () -> nullable(); }
                 public static Supplier<? extends Function<String,String>> strictNested() { return () -> strict(); }
                 public static <F extends Function<@Nullable String,String>> List<F> genericNullable() { return (List)nullableList(); }
                 public static <F extends Function<String,String>> List<F> genericStrict() { return (List)strictList(); }
                 public static <T extends @Nullable Object> Function<@Nullable T,String> genericInput(T value) { return x -> "safe"; }
                 public static <T extends @Nullable Object> Function<@NonNull T,String> genericStrictInput(T value) { return x -> x.toString(); }
                 public static <T extends @Nullable Object> List<Function<@Nullable T,String>> genericInputList(T value) { return List.of(genericInput(value)); }
                 public static <T extends @Nullable Object> List<Function<@NonNull T,String>> genericStrictInputList(T value) { return List.of(genericStrictInput(value)); }
                 public static <T extends @Nullable Object> T id(T value) { return value; }
                 public static class Box<T extends @Nullable Object> implements Function<T,String> { public String apply(T x) { return x.toString(); } }
                 public static Box<@Nullable String> nullableBox() { return new Box<>() { public String apply(@Nullable String x) { return "safe"; } }; }
                 public static Box<String> strictBox() { return new Box<>(); }
                 public static class Reverse<A,B> extends ArrayList<B> {}
                 public static Reverse<Function<@Nullable String,String>,Function<String,String>> unrelatedMetadata() { var values = new Reverse<Function<@Nullable String,String>,Function<String,String>>(); values.add(strict()); return values; }
                 public static class NullableConcrete implements Function<@Nullable String,String>, java.io.Serializable { public String apply(@Nullable String x) { return "safe"; } }
                 public static class StrictConcrete implements Function<String,String>, java.io.Serializable { public String apply(String x) { return x.trim(); } }
                 public static class AlsoNullableConcrete implements Function<@Nullable String,String>, java.io.Serializable { public String apply(@Nullable String x) { return "safe"; } }
                 public static Reverse<@Nullable String,String> plainReverse() { var values = new Reverse<@Nullable String,String>(); values.add("safe"); return values; }
                 public static Reverse<String,@Nullable String> maybeReverse() { var values = new Reverse<String,@Nullable String>(); values.add(null); return values; }
                 public static List<String> plain() { return List.of("safe"); }
                 public static List<List<String>> plainRows() { return List.of(plain()); }
                 public static List<List<@Nullable String>> maybeRows() { return List.of(maybeData()); }
                 public static List<Reverse<@Nullable String,String>> nestedPlainReverse() { return List.of(plainReverse()); }
                 public static List<Reverse<String,@Nullable String>> nestedMaybeReverse() { return List.of(maybeReverse()); }
                 public static List<Reverse<Function<@Nullable String,String>,Function<String,String>>> nestedUnused() { return List.of(unrelatedMetadata()); }
                 public static List<List<Function<String,String>>> nestedStrict() { return List.of(strictList()); }
                 public interface Carrier<T> { T value(); }
                 public interface FixedNullable extends Function<@Nullable String,String> {}
                 public static class CarrierLeft<T> implements Carrier<T>, FixedNullable {
                  private final T value; public CarrierLeft(T value) { this.value = value; }
                  public T value() { return value; } public String apply(@Nullable String input) { return "safe"; }
                 }
                 public static class CarrierRight<T> implements Carrier<T>, FixedNullable {
                  private final T value; public CarrierRight(T value) { this.value = value; }
                  public T value() { return value; } public String apply(@Nullable String input) { return "safe"; }
                 }
                 public static CarrierLeft<List<String>> leftCarrier() { return new CarrierLeft<>(plain()); }
                 public static CarrierRight<List<String>> rightCarrier() { return new CarrierRight<>(plain()); }
                 public static CarrierLeft<List<@Nullable String>> leftMaybeCarrier() { return new CarrierLeft<>(maybeData()); }
                 public static CarrierRight<List<@Nullable String>> rightMaybeCarrier() { return new CarrierRight<>(maybeData()); }
                 public static String takeCarrier(Carrier<List<String>> value) { return value.value().getFirst().trim(); }
                 @NullUnmarked public static Reverse<String,String> unknownData() { var values = new Reverse<String,String>(); values.add("safe"); return values; }
                 public static List<@Nullable String> maybeData() { return Arrays.asList((String)null); }
                 public static ArrayList<Function<@Nullable String,String>> nullableArrayList() { return new ArrayList<>(nullableList()); }
                 public static LinkedList<Function<String,String>> strictLinkedList() { return new LinkedList<>(strictList()); }
                 public static LinkedList<Function<@Nullable String,String>> nullableLinkedList() { return new LinkedList<>(nullableList()); }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"callback_safe", "ok", "val cb = if (flag) Probe.unrelatedMetadata() else Probe.strictList(); return takeStrict(cb.getFirst())"},
                new String[] {"callback_bad", "error", "val cb = if (flag) Probe.unrelatedMetadata() else Probe.strictList(); return take(cb.getFirst())"},
                new String[] {"nested_callback_safe", "ok", "val cb = if (flag) Probe.nestedUnused() else Probe.nestedStrict(); return takeStrict(cb.getFirst()!!.getFirst()!!)"},
                new String[] {"nested_callback_bad", "error", "val cb = if (flag) Probe.nestedUnused() else Probe.nestedStrict(); return take(cb.getFirst()!!.getFirst()!!)"},
                new String[] {"plain_safe", "ok", "val values = if (flag) Probe.plainReverse() else Probe.plain(); return takeStrings(values)"},
                new String[] {"nested_plain_safe", "ok", "val values = if (flag) Probe.nestedPlainReverse() else Probe.plainRows(); return takeStrings(values.getFirst()!!)"},
                new String[] {"actual_nullable_bad", "error", "val values = if (flag) Probe.maybeReverse() else Probe.plain(); return takeStrings(values)"},
                new String[] {"nested_nullable_bad", "error", "val values = if (flag) Probe.nestedMaybeReverse() else Probe.plainRows(); return takeStrings(values.getFirst()!!)"},
                new String[] {"nullable_safe", "ok", "val values = if (flag) Probe.maybeReverse() else Probe.maybeData(); return takeMaybeStrings(values)"},
                new String[] {"nested_nullable_safe", "ok", "val values = if (flag) Probe.nestedMaybeReverse() else Probe.maybeRows(); return takeMaybeStrings(values.getFirst()!!)"},
                new String[] {"null_context_safe", "ok", "val values: List<String>? = if (flag) Probe.plainReverse() else null; return if (values == null) \"safe\" else takeStrings(values)"},
                new String[] {"null_context_bad", "error", "val values: List<String>? = if (flag) Probe.maybeReverse() else null; return if (values == null) \"safe\" else takeStrings(values)"},
                new String[] {"intersection_fixed_safe", "ok", "val value = if (flag) Probe.leftCarrier() else Probe.rightCarrier(); return take(value)"},
                new String[] {"intersection_primary_safe", "ok", "val value = if (flag) Probe.leftCarrier() else Probe.rightCarrier(); return Probe.takeCarrier(value)"},
                new String[] {"intersection_primary_bad", "error", "val value = if (flag) Probe.leftMaybeCarrier() else Probe.rightMaybeCarrier(); return Probe.takeCarrier(value)"},
                new String[] {"unknown_control", "source_ok", "val values = (if (flag) Probe.unknownData() else Probe.plain())!!; return takeStrings(values)"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.List\nimport java.util.function.Function\nimport java.util.function.Supplier\nfn take(cb: Function<String?,String>) -> String = cb.apply(null)!!\nfn takeStrict(cb: Function<String,String>) -> String = cb.apply(\"safe\")!!\nfn takeStrings(values: List<String>) -> String = values.getFirst().trim()\nfn takeMaybeStrings(values: List<String?>) -> String = values.getFirst() ?: \"safe\"\nfn consumeMaybe(cb: Supplier<String?>) -> String = cb.get() ?: \"safe\"\nfn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    if (result.success() != (test[1].equals("ok") || test[1].equals("source_ok") && !binary)) { failures.add(label + ": " + result.diagnostics()); }
                    if (!(test[1].equals("ok") || test[1].equals("source_ok") && !binary) && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")
                                    || test[0].equals("null_context_bad") && nullAway
                                    && d.code().name().equals("JAVAC") && d.message().contains("nullability")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success() && (test[1].equals("ok") || test[1].equals("source_ok"))) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void conditionalContainersKeepCallableInputContracts(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Probe.java");
        Files.writeString(api, """
                package foreign; import java.util.*; import java.util.function.*; import org.jspecify.annotations.*; @NullMarked public class Probe {
                 public static Function<@Nullable String,String> nullable() { return x -> "safe"; }
                 public static Function<String,String> strict() { return x -> x.trim(); }
                 public static List<Function<@Nullable String,String>> nullableList() { return List.of(nullable()); }
                 public static List<Function<String,String>> strictList() { return List.of(strict()); }
                 public static Supplier<@Nullable String> maybeSupplier() { return () -> null; }
                 public static Supplier<String> safeSupplier() { return () -> "safe"; }
                 public static List<Supplier<@Nullable String>> maybeOutputs() { return List.of(maybeSupplier()); }
                 public static <T extends @Nullable Object> Supplier<@NonNull T> certain(T x) { return () -> (T)"safe"; }
                 public static <T extends @Nullable Object> Supplier<@Nullable T> maybe(T x) { return () -> null; }
                 @NullUnmarked public static Supplier<String> unknown() { return () -> null; }
                 public static List<? extends Function<@Nullable String,String>> nullableUpper() { return nullableList(); }
                 public static List<? extends Function<String,String>> strictUpper() { return strictList(); }
                 public static Supplier<Function<@Nullable String,String>> nullableReturned() { return () -> nullable(); }
                 public static Supplier<Function<String,String>> strictReturned() { return () -> strict(); }
                 public static String takeArray(Function<@Nullable String,String>[] fs) { return fs[0].apply(null); }
                 public static Function<@Nullable String,String>[] nullableArray() { return new Function[]{nullable()}; }
                 public static Function<String,String>[] strictArray() { return new Function[]{strict()}; }
                 public static Supplier<? extends Function<@Nullable String,String>> nullableNested() { return () -> nullable(); }
                 public static Supplier<? extends Function<String,String>> strictNested() { return () -> strict(); }
                 public static <F extends Function<@Nullable String,String>> List<F> genericNullable() { return (List)nullableList(); }
                 public static <F extends Function<String,String>> List<F> genericStrict() { return (List)strictList(); }
                 public static <T extends @Nullable Object> Function<@Nullable T,String> genericInput(T value) { return x -> "safe"; }
                 public static <T extends @Nullable Object> Function<@NonNull T,String> genericStrictInput(T value) { return x -> x.toString(); }
                 public static <T extends @Nullable Object> List<Function<@Nullable T,String>> genericInputList(T value) { return List.of(genericInput(value)); }
                 public static <T extends @Nullable Object> List<Function<@NonNull T,String>> genericStrictInputList(T value) { return List.of(genericStrictInput(value)); }
                 public static <T extends @Nullable Object> T id(T value) { return value; }
                 public static class Box<T extends @Nullable Object> implements Function<T,String> { public String apply(T x) { return x.toString(); } }
                 public static Box<@Nullable String> nullableBox() { return new Box<>() { public String apply(@Nullable String x) { return "safe"; } }; }
                 public static Box<String> strictBox() { return new Box<>(); }
                 public static class Reverse<A,B> extends ArrayList<B> {}
                 public static Reverse<Function<@Nullable String,String>,Function<String,String>> unrelatedMetadata() { var values = new Reverse<Function<@Nullable String,String>,Function<String,String>>(); values.add(strict()); return values; }
                 public static class NullableConcrete implements Function<@Nullable String,String>, java.io.Serializable { public String apply(@Nullable String x) { return "safe"; } }
                 public static class StrictConcrete implements Function<String,String>, java.io.Serializable { public String apply(String x) { return x.trim(); } }
                 public static class AlsoNullableConcrete implements Function<@Nullable String,String>, java.io.Serializable { public String apply(@Nullable String x) { return "safe"; } }
                 public static List<@Nullable String> maybeData() { return Arrays.asList((String)null); }
                 public static ArrayList<Function<@Nullable String,String>> nullableArrayList() { return new ArrayList<>(nullableList()); }
                 public static LinkedList<Function<String,String>> strictLinkedList() { return new LinkedList<>(strictList()); }
                 public static LinkedList<Function<@Nullable String,String>> nullableLinkedList() { return new LinkedList<>(nullableList()); }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"list_bad", "error", "val cb = if (flag) Probe.nullableList() else Probe.strictList(); return take(cb.getFirst())"},
                new String[] {"list_reversed_bad", "error", "val cb = if (flag) Probe.strictList() else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"list_alias_bad", "error", "val left = Probe.nullableList(); val alias = left; val right = Probe.strictList(); val cb = if (flag) alias else right; return take(cb.getFirst())"},
                new String[] {"returned_bad", "error", "val cb = if (flag) Probe.nullableReturned() else Probe.strictReturned(); return take(cb.get())"},
                new String[] {"box_bad", "error", "val cb = if (flag) Probe.nullableBox() else Probe.strictBox(); return take(cb)"},
                new String[] {"array_bad", "error", "val cb = if (flag) Probe.nullableArray() else Probe.strictArray(); return Probe.takeArray(cb)"},
                new String[] {"common_super_bad", "error", "val cb = if (flag) Probe.nullableArrayList() else Probe.strictLinkedList(); return take(cb.getFirst())"},
                new String[] {"list_safe", "legacy_binary", "val cb = if (flag) Probe.nullableList() else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"alias_safe", "legacy_binary", "val left = Probe.nullableList(); val alias = left; val cb = if (flag) alias else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"returned_safe", "legacy_binary", "val cb = if (flag) Probe.nullableReturned() else Probe.nullableReturned(); return take(cb.get())"},
                new String[] {"box_safe", "ok", "val cb = if (flag) Probe.nullableBox() else Probe.nullableBox(); return take(cb)"},
                new String[] {"array_safe", "ok", "val cb = if (flag) Probe.nullableArray() else Probe.nullableArray(); return Probe.takeArray(cb)"},
                new String[] {"common_super_safe", "legacy_binary", "val cb = if (flag) Probe.nullableArrayList() else Probe.nullableLinkedList(); return take(cb.getFirst())"},
                new String[] {"output_safe", "ok", "val cb = if (flag) Probe.safeSupplier() else Probe.maybeSupplier(); return consumeMaybe(cb)"},
                new String[] {"reordered_alias_safe", "ok", "val left: List<Function<String,String>> = Probe.unrelatedMetadata(); val cb = if (flag) left else Probe.strictList(); return cb.getFirst().apply(\"safe\")!!"},
                new String[] {"reordered_direct_safe", "ok", "val cb = if (flag) Probe.unrelatedMetadata() else Probe.strictList(); return cb.getFirst().apply(\"safe\")!!"},
                new String[] {"mutable_alias_safe", "legacy_binary", "var left = Probe.nullableList(); left = Probe.nullableList(); val cb = if (flag) left else Probe.nullableList(); return take(cb.getFirst())"},
                new String[] {"intersection_bad", "error", "val cb = if (flag) Probe.NullableConcrete() else Probe.StrictConcrete(); return take(cb)"},
                new String[] {"intersection_safe", "ok", "val cb = if (flag) Probe.NullableConcrete() else Probe.AlsoNullableConcrete(); return take(cb)"},
                new String[] {"null_arm_safe", "legacy_binary", "val cb = if (flag) Probe.nullableList() else null; return if (cb == null) \"safe\" else take(cb.getFirst())"},
                new String[] {"nested_tree_bad", "error", "val cb = if (flag) (if (flag) Probe.nullableList() else Probe.nullableList()) else Probe.strictList(); return take(cb.getFirst())"},
                new String[] {"data_safe", "ok", "val values = if (flag) Probe.maybeData() else Probe.maybeData(); return values.getFirst() ?: \"safe\""});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Probe\nimport java.util.List\nimport java.util.function.Function\nimport java.util.function.Supplier\nfn take(cb: Function<String?,String>) -> String = cb.apply(null)!!\nfn takeStrict(cb: Function<String,String>) -> String = cb.apply(\"safe\")!!\nfn consumeMaybe(cb: Supplier<String?>) -> String = cb.get() ?: \"safe\"\nfn value(flag: Boolean) -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("Probe.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    if (result.success() != (test[1].equals("ok") || test[1].equals("legacy_binary") && !(binary && !nullAway))) { failures.add(label + ": " + result.diagnostics()); }
                    if (!(test[1].equals("ok") || test[1].equals("legacy_binary") && !(binary && !nullAway)) && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success() && (test[1].equals("ok") || test[1].equals("legacy_binary"))) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void inferredMutableCallbacksKeepInputContracts(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("MutApi.java");
        Files.writeString(api, """
                package foreign; import java.util.*; import java.util.function.*; import org.jspecify.annotations.*; @NullMarked public class MutApi {
                 public static Function<@Nullable String,String> nullable() { return text -> "safe"; }
                 public static Function<String,String> strict() { return text -> text.trim(); }
                 public static Function<@Nullable String,@Nullable String> nullableOutput() { return text -> null; }
                 public static List<Function<@Nullable String,String>> nullableList() { return List.of(nullable()); }
                 public static List<Function<String,String>> strictList() { return List.of(strict()); }
                 public static List<Function<@Nullable String,@Nullable String>> nullableOutputList() { return List.of(nullableOutput()); }
                 public static Supplier<Function<@Nullable String,String>> nullableSupplier() { return () -> nullable(); }
                 public static Supplier<Function<String,String>> strictSupplier() { return () -> strict(); }
                 public static List<String> strings() { return List.of("safe"); }
                 public static List<@Nullable String> maybeStrings() { return Arrays.asList((String)null); }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("mutable.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"direct_bad", "error", "var cb = nullable; cb = strict; return take(cb)"},
                new String[] {"nested_bad", "error", "var cbs = nullableList; cbs = strictList; return take(cbs.getFirst())"},
                new String[] {"branch_bad", "error", "var cb = strict; if (flag) { cb = nullable }; return take(cb)"},
                new String[] {"loop_widen_bad", "error", "var cb = strict; while (flag) { cb = nullable; flag = false }; return take(cb)"},
                new String[] {"loop_narrow_bad", "error", "var cb = nullable; while (flag) { cb = strict; flag = false }; return take(cb)"},
                new String[] {"supplier_bad", "error", "var cb = nullableSupplier; cb = strictSupplier; return take(cb.get())"},
                new String[] {"input_change_unused", "error", "var cb = strict; cb = nullable; return \"safe\""},
                new String[] {"same_nullable", "ok", "var cb = nullable; cb = nullable; return take(cb)"},
                new String[] {"same_strict", "ok", "var cb = strict; cb = strict; return takeStrict(cb)"},
                new String[] {"nested_same", "ok", "var cb = nullableList; cb = nullableList; return take(cb.getFirst())"},
                new String[] {"loop_same", "ok", "var cb = nullable; while (flag) { cb = nullable; flag = false }; return take(cb)"},
                new String[] {"output_safe", "own_ok", "var cb = nullable; cb = maybeOutput; return takeMaybe(cb)"},
                new String[] {"output_bad", "error", "var cb = nullable; cb = maybeOutput; return take(cb)"},
                new String[] {"nested_output_safe", "own_ok", "var cb = nullableList; cb = maybeOutputList; return takeMaybe(cb.getFirst())"},
                new String[] {"nested_output_bad", "error", "var cb = nullableList; cb = maybeOutputList; return take(cb.getFirst())"},
                new String[] {"data_safe", "own_ok", "var values = MutApi.strings(); values = maybeData; return values.getFirst() ?: \"safe\""},
                new String[] {"data_bad", "error", "var values = MutApi.strings(); values = maybeData; return values.getFirst().trim()"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.MutApi\nimport java.util.List\nimport java.util.function.Function\nimport java.util.function.Supplier\nfn take(cb: Function<String?,String>) -> String = cb.apply(null)!!\nfn takeStrict(cb: Function<String,String>) -> String = cb.apply(\"safe\")!!\nfn takeMaybe(cb: Function<String?,String?>) -> String = cb.apply(null) ?: \"safe\"\nfn value(inputFlag: Boolean) -> String {\nvar flag = inputFlag\nval nullable: Function<String?,String> = MutApi.nullable()\nval strict: Function<String,String> = MutApi.strict()\nval maybeOutput: Function<String?,String?> = MutApi.nullableOutput()\nval nullableList: List<Function<String?,String>> = List.of(nullable)\nval strictList: List<Function<String,String>> = List.of(strict)\nval maybeOutputList: List<Function<String?,String?>> = List.of(maybeOutput)\nval nullableSupplier: Supplier<Function<String?,String>> = { -> nullable }\nval strictSupplier: Supplier<Function<String,String>> = { -> strict }\nval maybeData: List<String?> = MutApi.maybeStrings()\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("MutApi.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    if (result.success() != (test[1].equals("ok") || test[1].equals("own_ok") && !nullAway)) { failures.add(label + ": " + result.diagnostics()); }
                    if (!(test[1].equals("ok") || test[1].equals("own_ok") && !nullAway) && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success() && (test[1].equals("ok") || test[1].equals("own_ok"))) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            for (boolean flag : List.of(false, true)) {
                                Object actual = loader.loadClass("app.Main").getMethod("value", boolean.class).invoke(null, flag);
                                assertEquals("safe", actual, label + "-" + flag);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void binaryMethodResultsKeepNestedQualifiers(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("ReturnApi.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import org.jspecify.annotations.*;
                @NullMarked public class ReturnApi {
                 public static List<List<@Nullable String>> nested() { return List.of(Arrays.asList((String)null)); }
                 public static List<List<String>> safe() { return List.of(List.of("ok")); }
                 public static <T extends @Nullable Object> List<List<@Nullable T>> marked(T value) { return List.of(Arrays.asList(value)); }
                 public static <T extends @Nullable Object> List<@NonNull T> strict() { return List.of(); }
                 public static List<? extends List<@Nullable String>> wildcard() { return nested(); }
                 public static List<String @Nullable []> arrays() { return Collections.singletonList((String[])null); }
                 public static class Base<T extends @Nullable Object> {
                  public List<List<@Nullable T>> inherited(T value) { return List.of(Arrays.asList(value)); }
                 }
                 public static class Child extends Base<String> {}
                 public static Child child() { return new Child(); }
                 public static String consume(List<List<String>> value) { return value.getFirst().getFirst().trim(); }
                 public static String lower(List<? super List<String>> value) { return "ok"; }
                 public static String consumeArrays(List<String[]> value) { return String.valueOf(value.getFirst().length); }
                 public static String consumeStrict(List<String> value) { return "ok"; }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("returns.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"nested", "error", "return ReturnApi.consume(ReturnApi.nested())"},
                new String[] {"lower", "error", "return ReturnApi.lower(ReturnApi.nested())"},
                new String[] {"store", "error", "val value: List<List<String>> = ReturnApi.nested(); return ReturnApi.consume(value)"},
                new String[] {"alias", "error", "val value = ReturnApi.nested(); val alias = value; return ReturnApi.consume(alias)"},
                new String[] {"marked", "error", "return ReturnApi.consume(ReturnApi.marked(\"ok\"))"},
                new String[] {"inherited", "error", "return ReturnApi.consume(ReturnApi.child().inherited(\"ok\"))"},
                new String[] {"arrays", "error", "return ReturnApi.consumeArrays(ReturnApi.arrays())"},
                new String[] {"safe", "ok", "return ReturnApi.consume(ReturnApi.safe())"},
                new String[] {"nullable", "ok", "val value: List<List<String?>> = ReturnApi.nested(); return value.getFirst().getFirst()?.trim() ?: \"none\""},
                new String[] {"wildcard", "ok", "return ReturnApi.wildcard().getFirst().getFirst()?.trim() ?: \"none\""},
                new String[] {"strict", "ok", "return ReturnApi.consumeStrict(ReturnApi.strict<String?>())"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + binary + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.ReturnApi\nimport java.util.List\nfn value() -> String {\n" + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("ReturnApi.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    String label = test[0] + "-" + binary + "-" + nullAway;
                    if (result.success() != test[1].equals("ok")) { failures.add(label + ": " + result.diagnostics()); }
                    if (!test[1].equals("ok") && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(label + ": expected nullness error, got " + result.diagnostics());
                    }
                    if (result.success() && test[1].equals("ok")) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            Object actual = loader.loadClass("app.Main").getMethod("value").invoke(null);
                            assertEquals(List.of("safe", "strict").contains(test[0]) ? "ok" : "none", actual, label);
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void inheritedBinaryValuesKeepReachableNullableContracts(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("ValueApi.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked public class ValueApi {
                 public interface Maybe<T extends @Nullable Object> extends Supplier<@Nullable T> {}
                 public interface Deep<T extends @Nullable Object> extends Maybe<T> {}
                 @NullUnmarked public interface Opaque<T extends @Nullable Object> extends Supplier<T> {}
                 public interface Left<T extends @Nullable Object> extends Opaque<T>, Maybe<T> {}
                 public interface Right<T extends @Nullable Object> extends Maybe<T>, Opaque<T> {}
                 public interface Certain<T extends @Nullable Object> extends Supplier<@NonNull T> {}
                 public interface Nested<T extends @Nullable Object> extends Supplier<List<@Nullable T>> {}
                 public static Maybe<String> maybe() { return () -> null; }
                 public static Deep<String> deep() { return () -> null; }
                 public static Left<String> left() { return () -> null; }
                 public static Right<String> right() { return () -> null; }
                 public static Certain<@Nullable String> certain() { return () -> "ok"; }
                 public static Certain<@Nullable List<@Nullable String>> certainNested() { return () -> Arrays.asList((String)null); }
                 public static Nested<String> nested() { return () -> Arrays.asList((String)null); }
                 public static Supplier<@Nullable String> direct() { return () -> null; }
                 public static Supplier<String> safe() { return () -> "ok"; }
                 public static List<@Nullable String> lowerValues() { return Arrays.asList((String)null); }
                 public static List<List<@Nullable String>> lowerNestedValues() { return List.of(lowerValues()); }
                 public static String lower(List<? super String> values) { return "ok"; }
                 public static String lowerNested(List<? super List<String>> values) { return "ok"; }
                 public static String consume(Supplier<String> source) { return source.get().trim(); }
                 public static String consumeNullable(Supplier<@Nullable String> source) {
                  String value = source.get(); return value == null ? "none" : value.trim();
                 }
                 public static String consumeNested(Supplier<List<String>> source) { return source.get().getFirst().trim(); }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("values.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"one_consume", "error", "return ValueApi.consume(ValueApi.maybe())"},
                new String[] {"deep_consume", "error", "return ValueApi.consume(ValueApi.deep())"},
                new String[] {"one_upcast", "error", "val source: Supplier<String> = ValueApi.maybe(); return source.get().trim()"},
                new String[] {"deep_upcast", "error", "val source: Supplier<String> = ValueApi.deep(); return source.get().trim()"},
                new String[] {"left_consume", "error", "return ValueApi.consume(ValueApi.left())"},
                new String[] {"right_consume", "error", "return ValueApi.consume(ValueApi.right())"},
                new String[] {"left_upcast", "error", "val source: Supplier<String> = ValueApi.left(); return source.get().trim()"},
                new String[] {"right_upcast", "error", "val source: Supplier<String> = ValueApi.right(); return source.get().trim()"},
                new String[] {"nullable_consumer", "ok", "return ValueApi.consumeNullable(ValueApi.maybe())"},
                new String[] {"guard_one", "ok", "return ValueApi.maybe().get()?.trim() ?: \"none\""},
                new String[] {"guard_left", "ok", "return ValueApi.left().get()?.trim() ?: \"none\""},
                new String[] {"guard_right", "ok", "return ValueApi.right().get()?.trim() ?: \"none\""},
                new String[] {"certain_upcast", "ok", "val source: Supplier<String> = ValueApi.certain(); return source.get().trim()"},
                new String[] {"certain_consume", "ok", "return ValueApi.consume(ValueApi.certain())"},
                new String[] {"certain_nested", "error", "return ValueApi.consumeNested(ValueApi.certainNested())"},
                new String[] {"nullable_nested", "error", "return ValueApi.consumeNested(ValueApi.nested())"},
                new String[] {"direct_constraint", "error", "return ValueApi.consume(ValueApi.direct())"},
                new String[] {"ordinary_root_delegation", "own_only", "return ValueApi.direct().get().trim()"},
                new String[] {"safe", "ok", "return ValueApi.consume(ValueApi.safe())"},
                new String[] {"lower_safe", "ok", "return ValueApi.lower(ValueApi.lowerValues())"},
                new String[] {"lower_nested", "error", "val values: List<List<String?>> = ValueApi.lowerNestedValues(); return ValueApi.lowerNested(values)"},
                new String[] {"alias", "error", "val source = ValueApi.maybe(); val alias = source; return ValueApi.consume(alias)"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean binary : List.of(false, true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + nullAway + "-" + binary);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), """
                            package app
                            import foreign.ValueApi
                            import java.util.function.Supplier
                            import java.util.List
                            fn value() -> String {
                            """ + test[2] + "\n}\n");
                    if (!binary) {
                        Path foreign = Files.createDirectories(work.resolve("src/foreign"));
                        Files.copy(api, foreign.resolve("ValueApi.java"));
                    }
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(binary ? List.of(library) : List.of()).nullChecks(nullAway).run();
                    boolean accepts = test[1].equals("ok") || test[1].equals("own_only") && !nullAway && binary;
                    if (result.success() && test[1].equals("ok")) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            Object actual = loader.loadClass("app.Main").getMethod("value").invoke(null);
                            String expected = test[0].startsWith("certain") || List.of("safe", "lower_safe").contains(test[0]) ? "ok" : "none";
                            assertEquals(expected, actual, test[0] + "-" + nullAway + "-" + binary);
                        }
                    }
                    if (result.success() != accepts) { failures.add(test[0] + "-" + nullAway + "-" + binary + ": " + result.diagnostics()); }
                    if (!accepts && result.diagnostics().stream().noneMatch(d -> d.isError()
                            && (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")))) {
                        failures.add(test[0] + "-" + nullAway + ": expected nullness error, got " + result.diagnostics());
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void writtenResultArgumentsEnableTryOnlyInResultCallbacks(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("CallbackApi.java");
        Files.writeString(api, """
                package foreign;
                import java.util.function.*;
                import java.util.concurrent.*;
                import org.jspecify.annotations.*;
                @NullMarked public class CallbackApi {
                 public interface Child<T extends @Nullable Object> extends Supplier<T> {}
                 public interface NullableChild<T extends @Nullable Object> extends Supplier<@Nullable T> {}
                 public interface Hop<T extends @Nullable Object> extends Supplier<T> {}
                 public interface Deep<T extends @Nullable Object> extends Hop<@Nullable T> {}
                 public interface Flip<A extends @Nullable Object,B extends @Nullable Object> extends Supplier<B> {}
                 public interface Flipped<T extends @Nullable Object> extends Flip<String,@Nullable T> {}
                 public interface Strict<T extends @Nullable Object> extends Supplier<@NonNull T> {}
                 public interface Conflict<T extends @Nullable Object> extends NullableChild<@NonNull T> {}
                 public interface ConflictReverse<T extends @Nullable Object> extends Strict<@Nullable T> {}
                 public interface Marker {}
                 public interface Secondary<T extends @Nullable Object> extends Marker, Supplier<@Nullable T> {}
                 public interface Left<T extends @Nullable Object> extends Supplier<@Nullable T> {}
                 public interface Right<T extends @Nullable Object> extends Supplier<T> {}
                 public interface Diamond<T extends @Nullable Object> extends Left<T>,Right<T> {}
                 public interface PlainLeft<T extends @Nullable Object> extends Supplier<T> {}
                 public interface PlainRight<T extends @Nullable Object> extends Supplier<T> {}
                 public interface PlainDiamond<T extends @Nullable Object> extends PlainLeft<T>,PlainRight<T> {}
                 public static <R extends @Nullable Object> R plainDiamond(PlainDiamond<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> R raw(NullableChild f) { throw new UnsupportedOperationException(); }
                 public interface Reversed<T extends @Nullable Object> extends Right<T>,Left<T> {}
                 public static <R extends @Nullable Object> @Nullable R deep(Deep<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> @Nullable R flipped(Flipped<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> @NonNull R strict(Strict<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> @Nullable R conflict(Conflict<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> @NonNull R reverse(ConflictReverse<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> @Nullable R secondary(Secondary<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> @Nullable R diamond(Diamond<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> @Nullable R reversed(Reversed<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> @Nullable R inheritedNullable(NullableChild<R> f) { return f.get(); }
                 public interface Maybe<T extends @Nullable Object> { @Nullable T get(); }
                 public static <R extends @Nullable Object> R child(Child<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> @Nullable R maybe(Maybe<R> f) { return f.get(); }
                 public static <R extends @Nullable Object> @Nullable R nullable(Supplier<@Nullable R> f) { return f.get(); }
                 public static <T,R> R second(T value, Supplier<R> f) { return f.get(); }
                 public static <R> R overloaded(Supplier<R> f) { return f.get(); }
                 public static <R> R overloaded(Callable<String> f) { throw new UnsupportedOperationException(); }
                 public static <R> R chosen(Supplier<R> f) { return f.get(); }
                 public static <R> R chosen(String value) { throw new UnsupportedOperationException(); }
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", cp, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("callbacks.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"static_supplier", "ok", "return CompletableFuture.supplyAsync<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) }).join()"},
                new String[] {"supplier_without_arrow", "ok", "return CompletableFuture.supplyAsync<Result<Int,String>>({ val n = try parse(\"2\"); return Ok(n) }).join()"},
                new String[] {"supplier_captured_it", "ok", "return List.of(\"2\") |> map { CompletableFuture.supplyAsync<Result<Int,String>>({ val n = try parse(it); return Ok(n) }).join() }"},
                new String[] {"instance_function", "ok", "return CompletableFuture.completedFuture<String>(\"2\").thenApply<Result<Int,String>>({ text -> val n = try parse(text); return Ok(n) }).join()"},
                new String[] {"implicit_function", "ok", "return CompletableFuture.completedFuture<String>(\"2\").thenApply<Result<Int,String>>({ Ok(try parse(it)) }).join()"},
                new String[] {"handle", "ok", "return CompletableFuture.completedFuture<String>(\"2\").handle<Result<Int,String>>({ text, error -> val n = try parse(text ?: \"bad\"); return Ok(n) }).join()"},
                new String[] {"created_local", "ok", "val future = CompletableFuture<String>(); return future.thenApply<Result<Int,String>>({ text -> val n = try parse(text); return Ok(n) })"},
                new String[] {"factory_local", "ok", "val future = CompletableFuture.completedFuture<String>(\"2\"); return future.thenApply<Result<Int,String>>({ text -> val n = try parse(text); return Ok(n) }).join()"},
                new String[] {"factory_alias", "ok", "val future = CompletableFuture.completedFuture<String>(\"2\"); val alias = future; return (alias).thenApply<Result<Int,String>>({ text -> val n = try parse(text); return Ok(n) }).join()"},
                new String[] {"created_expression", "ok", "return CompletableFuture<String>().thenApply<Result<Int,String>>({ text -> val n = try parse(text); return Ok(n) })"},
                new String[] {"inherited_sam", "ok", "return CallbackApi.child<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"second_variable", "ok", "return CallbackApi.second<String,Result<Int,String>>(\"x\", { -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"nonfunctional_overload", "ok", "return CallbackApi.chosen<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"own_function", "ok", "return Main.invoke<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"deep_nullable_sam", "error", "return CallbackApi.deep<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"flipped_nullable_sam", "error", "return CallbackApi.flipped<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"strict_inherited_sam", "ok", "return CallbackApi.strict<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"conflicting_inherited_sam", "error", "return CallbackApi.conflict<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"reverse_conflicting_sam", "error", "return CallbackApi.reverse<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"secondary_nullable_sam", "error", "return CallbackApi.secondary<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"diamond_nullable_sam", "error", "return CallbackApi.diamond<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"reversed_nullable_sam", "error", "return CallbackApi.reversed<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"raw_inherited_sam", "error", "return CallbackApi.raw<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"plain_diamond_sam", "ok", "return CallbackApi.plainDiamond<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"inherited_nullable_sam", "error", "return CallbackApi.inheritedNullable<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"nullable_sam", "error", "return CallbackApi.maybe<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"nullable_projection", "error", "return CallbackApi.nullable<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"overloaded", "error", "return CallbackApi.overloaded<Result<Int,String>>({ -> val n = try parse(\"2\"); return Ok(n) })"},
                new String[] {"nullable_witness", "error", "return CompletableFuture.completedFuture<String>(\"2\").thenApply<Result<Int,String>?>({ text -> val n = try parse(text); return Ok(n) }).join()"},
                new String[] {"nested_future", "error", "return CompletableFuture.completedFuture<String>(\"2\").thenCompose<Result<Int,String>>({ text -> val n = try parse(text); return CompletableFuture.completedFuture<Result<Int,String>>(Ok(n)) }).join()"},
                new String[] {"ordinary_result", "error", "return CompletableFuture.completedFuture<String>(\"2\").thenApply<Int>({ text -> val n = try parse(text); return n }).join()"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import foreign.CallbackApi
                        import java.util.concurrent.CompletableFuture
                        import java.util.function.Supplier
                        import java.util.List
                        fn parse(text: String) -> Result<Int,String> = attempt Integer.parseInt(text) else "bad"
                        fn invoke<R>(f: Supplier<R>) -> R = f.get()
                        fn run() -> Object? {
                        """ + test[2] + "\n}\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(library)).nullChecks(nullAway).run();
                if (result.success() != test[1].equals("ok")) { failures.add(test[0] + "-" + nullAway + ": " + result.diagnostics()); }
                if (test[1].equals("error") && result.diagnostics().stream().noneMatch(d -> d.isError() && d.code().id().equals("AXL006"))) {
                    failures.add(test[0] + "-" + nullAway + ": expected AXL006, got " + result.diagnostics());
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void explicitMethodArgumentsReachJavaWithoutLosingContracts(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("GenericApi.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked public class GenericApi<A> {
                 public static <T extends @Nullable Object> T id(T value) { return value; }
                 public static <T extends Number> T number(T value) { return value; }
                 public static String fixed() { return "ok"; }
                 public static <T extends @Nullable Object> String permits(@Nullable T value) { return "ok"; }
                 public static <T extends @Nullable Object> String rejects(@NonNull T value) { return value.toString(); }
                 @SafeVarargs public static <T extends @Nullable Object> List<T> pack(T... values) { return Arrays.asList(values); }
                 public static GenericApi<Integer> instance() { return new GenericApi<>(); }
                 public <R> String transform(R value, Function<R,String> action) { return action.apply(value); }
                 public <A> String shadow(A value, Function<A,String> action) { return action.apply(value); }
                 public static <R extends @Nullable Object> R from(Supplier<R> source) { return source.get(); }
                 public static @Nullable String[] nullableArray() { return new String[]{null}; }
                 public static String[] strictArray() { return new String[]{"x"}; }
                 public static <T extends @Nullable Object> List<T> pass(List<T> values) { return values; }
                 public static <X extends @Nullable Object,Y> Y pair(X first, Y second) { return second; }
                 @NullUnmarked public static <T> String maybeList(List<T> values) { return "ok"; }
                 public static <T> String maybeArray(T @Nullable [] values) { return "ok"; }
                 public static <R extends @Nullable Object> R covariant(Supplier<? extends R> source) { return source.get(); }
                 public static class Holder<T extends @Nullable Object> {
                  private final T value;
                  public Holder(T value) { this.value = value; }
                  public T read() { return value; }
                 }
                 public static <U extends @Nullable Object> Supplier<@NonNull U> projected(U value) { return () -> Objects.requireNonNull(value); }
                 public static <R extends @Nullable Object> R intFrom(IntFunction<R> source) { return source.apply(1); }
                 public static <T extends @Nullable Object> String apply(T input, Function<? super T,String> f) { return f.apply(input); }
                 @NullUnmarked public static <T> List<T> opaque() { return null; }
                 public static <T> List<@Nullable String> fixedNulls() { return Arrays.asList((String)null); }
                }
                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", classpath, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("generics.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"empty", "ok", "return Collections.emptyList<String>()"},
                new String[] {"widen", "ok", "val values: List<Object> = List.of<Object>(\"text\"); return values"},
                new String[] {"nested", "ok", "return Collections.emptyList<List<String?>>()"},
                new String[] {"nested_field", "ok", "return nested", "val nested = Collections.emptyList<List<String?>>()"},
                new String[] {"wildcard_field", "ok", "return tokens", "val tokens = Collections.emptyList<Class<*>>()"},
                new String[] {"boxed", "ok", "return GenericApi.id<Int>(1)"},
                new String[] {"nullable", "ok", "return GenericApi.id<String?>(input)"},
                new String[] {"nullable_null", "ok", "return GenericApi.id<String?>(null)"},
                new String[] {"strict_nullable", "error", "return GenericApi.id<String>(input)"},
                new String[] {"strict_null", "error", "return GenericApi.id<String>(null)"},
                new String[] {"wrong_count", "error", "return GenericApi.id<String,Int>(\"text\")"},
                new String[] {"wrong_type", "error", "return GenericApi.id<Int>(\"text\")"},
                new String[] {"wrong_bound", "error", "return GenericApi.number<String>(\"text\")"},
                new String[] {"unknown_type", "error", "return GenericApi.id<Missing>(\"text\")"},
                new String[] {"nongeneric", "own_only", "return GenericApi.fixed<String>()"},
                new String[] {"method_lambda", "ok", "return GenericApi.instance().transform<String>(\"text\", { it.trim() })"},
                new String[] {"method_lambda_chain", "ok", "return GenericApi.instance().transform<String>(\"text\", { it.trim() }).toUpperCase()"},
                new String[] {"method_shadow", "ok", "return GenericApi.instance().shadow<String>(\"text\", { it.trim() })"},
                new String[] {"supplier", "ok", "return GenericApi.from<String>({ \"text\" })"},
                new String[] {"borrowed", "error", "val values = ArrayList<String>(); return GenericApi.id<List<String?>>(values)"},
                new String[] {"callback_safe", "ok", "val cb: Function<String?,String> = { ignored -> \"ok\" }; return GenericApi.apply<String?>(input, cb)"},
                new String[] {"callback_strict", "error", "val cb: Function<String,String> = { it.trim() }; return GenericApi.apply<String?>(input, cb)"},
                new String[] {"own_qualified", "ok", "return Main.identity<String>(\"text\")"},
                new String[] {"own_fully_qualified", "ok", "return app.Main.identity<String>(\"text\")"},
                new String[] {"fresh_collection", "ok", "return GenericApi.id<List<String?>>(List.of(\"text\"))"},
                new String[] {"permits_null", "ok", "return GenericApi.permits<String>(null)"},
                new String[] {"rejects_null", "error", "return GenericApi.rejects<String?>(input)"},
                new String[] {"callback_lambda_safe", "ok", "return GenericApi.apply<String?>(input, { ignored -> \"ok\" })"},
                new String[] {"callback_lambda_strict", "error", "return GenericApi.apply<String?>(input, { it.trim() })"},
                new String[] {"callback_lambda_written", "error", "return GenericApi.apply<String?>(input, { value: String -> \"ok\" })"},
                new String[] {"callback_reference", "error", "return GenericApi.apply<String?>(input, String::trim)"},
                new String[] {"callback_alias", "error", "val cb: Function<String,String> = { it.trim() }; val alias = cb; return GenericApi.apply<String?>(input, alias)"},
                new String[] {"callback_conditional", "error", "val cb: Function<String,String> = { it.trim() }; val safe: Function<String?,String> = { ignored -> \"ok\" }; return GenericApi.apply<String?>(input, if (input == null) cb else safe)"},
                new String[] {"forward", "ok", "return Main.forward<String?>(input)", "fn forward<T>(value: T) -> T = Main.identity<T>(value)"},
                new String[] {"forward_bound", "ok", "return Main.forward<String>(\"text\")", "fn forward<T : Object>(value: T) -> T = Main.identity<T>(value)"},
                new String[] {"forward_nested", "ok", "val values: List<String?> = ArrayList<String?>(); return Main.forward<String?>(values)", "fn forward<T>(value: List<T>) -> List<T> = Main.identity<List<T>>(value)"},
                new String[] {"varargs_nullable", "ok", "return GenericApi.pack<String?>(input, \"text\")"},
                new String[] {"varargs_strict", "error", "return GenericApi.pack<String>(input, \"text\")"},
                new String[] {"spread_nullable", "ok", "val values: List<String?> = ArrayList<String?>(); return GenericApi.pack<String?>(*values)"},
                new String[] {"spread_strict", "error", "val values: List<String?> = ArrayList<String?>(); return GenericApi.pack<String>(*values)"},
                new String[] {"varargs_null_array", "error", "return GenericApi.pack<String?>(null)"},
                new String[] {"array_nullable", "ok", "return GenericApi.pack<String?>(GenericApi.nullableArray())"},
                new String[] {"array_strict", "error", "return GenericApi.pack<String>(GenericApi.nullableArray())"},
                new String[] {"array_nullable_alias", "ok", "val values = GenericApi.nullableArray(); return GenericApi.pack<String?>(values)"},
                new String[] {"array_strict_alias", "error", "val values = GenericApi.nullableArray(); return GenericApi.pack<String>(values)"},
                new String[] {"array_strict_positive", "ok", "return GenericApi.pack<String>(GenericApi.strictArray())"},
                new String[] {"primitive_array_element", "ok", "return GenericApi.pack<Object>(ByteArray(2))"},
                new String[] {"spread_widen_root", "ok", "return GenericApi.pack<String?>(*List.of(\"text\"))"},
                new String[] {"fresh_outer_borrowed", "error", "val inner = ArrayList<String>(); return GenericApi.pass<List<String?>>(List.of(inner))"},
                new String[] {"fresh_outer_safe", "ok", "val inner = ArrayList<String?>(); return GenericApi.pass<List<String?>>(List.of(inner))"},
                new String[] {"fresh_nested", "ok", "return GenericApi.pass<List<String?>>(List.of(ArrayList()))"},
                new String[] {"supplier_strict_result", "error", "val source: Supplier<String?> = { null }; return GenericApi.from<String>(source)"},
                new String[] {"supplier_nullable_result", "ok", "val source: Supplier<String?> = { null }; return GenericApi.from<String?>(source)"},
                new String[] {"lambda_strict_result", "error", "return GenericApi.from<String>({ input })"},
                new String[] {"lambda_nullable_result", "ok", "return GenericApi.from<String?>({ input })"},
                new String[] {"primitive_lambda", "ok", "return GenericApi.intFrom<String>({ value: Int -> String.valueOf(value) })"},
                new String[] {"optional_nullable", "ok", "return Optional.ofNullable<String>(input)"},
                new String[] {"stream_nullable", "ok", "return Stream.ofNullable<String>(input)"},
                new String[] {"assert_nullable", "ok", "return Objects.requireNonNull<String>(input)"},
                new String[] {"assert_else_nullable", "ok", "return Objects.requireNonNullElse<String>(input, \"fallback\")"},
                new String[] {"mixed_open_closed", "ok", "return Main.mixed<String?>(input)", "fn mixed<T>(value: T) -> String = GenericApi.pair<T,String>(value, \"text\")"},
                new String[] {"unknown_parameter_root", "ok", "return GenericApi.maybeList<String>(null)"},
                new String[] {"nullable_array_root", "ok", "return GenericApi.maybeArray<String>(null)"},
                new String[] {"wildcard_null", "error", "return Collections.singletonList<Class<*>>(null)"},
                new String[] {"wildcard_nullable", "error", "val token: Class<*>? = null; return Collections.singletonList<Class<*>>(token)"},
                new String[] {"wildcard_safe", "ok", "return Collections.singletonList<Class<*>>(String.class)"},
                new String[] {"wildcard_nullable_root", "ok", "return Collections.singletonList<Class<*>?>(null)"},
                new String[] {"wildcard_nested_borrowed", "error", "val values = ArrayList<Class<*>?>(); values.add(null); val view: List<Class<*>> = GenericApi.id<List<Class<*>>>(values); return view.getFirst().getName()"},
                new String[] {"raw_nested_borrowed", "error", "val values = ArrayList<String?>(); values.add(null); val view: List<String> = GenericApi.id<List>(values); return view.getFirst().trim()"},
                new String[] {"mixed_closed_null", "error", "return GenericApi.pair<Class<*>,String>(String.class, null)"},
                new String[] {"mixed_closed_nullable", "error", "return Main.bad<Class<*>>(input)", "fn bad<U>(value: String?) -> String = GenericApi.pair<U,String>(null, value)"},
                new String[] {"lambda_paren_nullable", "ok", "return GenericApi.from<String?>(({ input }))"},
                new String[] {"lambda_conditional_nullable", "ok", "return GenericApi.from<String?>(if (input == null) ({ null }) else ({ input }))"},
                new String[] {"lambda_conditional_strict", "error", "return GenericApi.from<String>(if (input == null) ({ null }) else ({ input }))"},
                new String[] {"nullable_bound_scalar", "error", "return Main.bounded<CharSequence?>(input)", "fn bounded<U : CharSequence?>(value: U) -> Object? = Collections.singletonList<CharSequence>(value)"},
                new String[] {"nullable_bound_guarded", "ok", "return Main.bounded<CharSequence?>(input)", "fn bounded<U : CharSequence?>(value: U) -> Object? = Collections.singletonList<CharSequence>(value!!)"},
                new String[] {"nullable_bound_spread", "error", "val values: List<CharSequence?> = ArrayList<CharSequence?>(); return Main.bounded<CharSequence?>(values)", "fn bounded<U : CharSequence?>(values: List<U>) -> Object? = GenericApi.pack<CharSequence>(*values)"},
                new String[] {"nullable_bound_supplier", "error", "val source: Supplier<CharSequence?> = { null }; return Main.bounded<CharSequence?>(source)", "fn bounded<U : CharSequence?>(source: Supplier<U>) -> CharSequence = GenericApi.covariant<CharSequence>(source)"},
                new String[] {"nonnull_bound_supplier", "ok", "val source: Supplier<CharSequence> = { \"text\" }; return Main.bounded<CharSequence>(source)", "fn bounded<U : CharSequence>(source: Supplier<U>) -> CharSequence = GenericApi.covariant<CharSequence>(source)"},
                new String[] {"projected_supplier", "ok", "return Main.bounded<CharSequence?>(input)", "fn bounded<U : CharSequence?>(value: U) -> CharSequence = GenericApi.covariant<CharSequence>(GenericApi.projected<U>(value))"},
                new String[] {"nullable_bound_reference", "error", "return Main.bounded<CharSequence?>(input)", "fn bounded<U : CharSequence?>(value: U) -> CharSequence { val holder = GenericApi.Holder<U>(value); return GenericApi.covariant<CharSequence>(holder::read) }"},
                new String[] {"nonnull_bound_reference", "ok", "return Main.bounded<CharSequence>(\"text\")", "fn bounded<U : CharSequence>(value: U) -> CharSequence { val holder = GenericApi.Holder<U>(value); return GenericApi.covariant<CharSequence>(holder::read) }"},
                new String[] {"class_cast_nonnull", "ok", "return List.of(\"text\").stream().map<CharSequence>(CharSequence.class::cast).toList()"},
                new String[] {"class_cast_nullable", "error", "return Collections.singletonList<Object?>(null).stream().map<String>(String.class::cast).toList()"},
                new String[] {"class_cast_nullable_result", "ok", "return Collections.singletonList<Object?>(null).stream().map<String?>(String.class::cast).toList()"},
                new String[] {"class_cast_nullable_bound", "error", "return Main.bounded<CharSequence?>(input)", "fn bounded<U : CharSequence?>(value: U) -> Object? = Collections.singletonList<U>(value).stream().map<CharSequence>(CharSequence.class::cast).toList()"},
                new String[] {"constructor", "ok", "return ArrayList<String>()"},
                new String[] {"opaque_field", "error", "return opaque.size()", "val opaque = GenericApi.opaque<String>()"},
                new String[] {"fixed_nullable_field", "error", "return nulls.getFirst().trim()", "val nulls = GenericApi.fixedNulls<String>()"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import foreign.GenericApi
                        import java.util.ArrayList
                        import java.util.Collections
                        import java.util.List
                        import java.util.Objects
                        import java.util.Optional
                        import java.util.stream.Stream
                        import java.util.function.Function
                        import java.util.function.Supplier
                        """ + (test.length > 3 ? test[3] + "\n" : "") + """
                        fn identity<T>(value: T) -> T = value
                        fn value(input: String?) -> Object? {
                        """ + test[2] + "\n}\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(library)).nullChecks(nullAway).run();
                boolean accepts = test[1].equals("ok") || test[1].equals("default_only") && nullAway
                        || test[1].equals("own_only") && !nullAway;
                if (result.success() != accepts) { failures.add(test[0] + "-" + nullAway + ": " + result.diagnostics()); }
                if (!accepts && result.diagnostics().stream().noneMatch(d -> d.isError() &&
                        (d.code().id().equals("AXL102") || d.code().id().equals("AXL104") || d.code().name().equals("JAVAC")))) {
                    failures.add(test[0] + "-" + nullAway + ": expected Java/nullness diagnostics, got " + result.diagnostics());
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void returnedCallablesKeepTheirInputContracts(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("CallbackApi.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                @NullMarked public class CallbackApi {
                 public static Function<@Nullable String,Function<String,String>> strict() { return ignored -> String::trim; }
                 public static Function<@Nullable String,Function<@Nullable String,String>> safe() { return ignored -> s -> "ok"; }
                 public static Function<@Nullable String,String> text() { return ignored -> "seed"; }
                 public static String nested(Function<@Nullable String,? extends Function<? super @Nullable String,String>> f) { return f.apply(null).apply(null); }
                 public static String strictConsumer(Function<@Nullable String,? extends Function<? super String,String>> f) { return f.apply(null).apply("ok"); }
                 public static int compareNullable(Function<@Nullable String,? extends Comparable<? super @Nullable String>> f) { return f.apply(null).compareTo(null); }
                 public static int compareSafe(Function<@Nullable String,? extends Comparable<? super String>> f) { return f.apply(null).compareTo("seed"); }
                 public static class Callback<T> implements Function<T,String> {
                  public String apply(T value) { return value.toString(); }
                 }
                 public static Function<@Nullable String,Callback<String>> concrete() { return ignored -> new Callback<>(); }
                 public record Pair<A,B>(A first,B second) {}
                 public static Function<@Nullable String,Pair<Callback<String>,Callback<String>>> siblings() {
                  return ignored -> new Pair<>(new Callback<>(),new Callback<>());
                 }
                 public static String pairConsumer(Function<@Nullable String,? extends Pair<Callback<String>,? extends Callback<? super @Nullable String>>> f) {
                  return f.apply(null).second().apply(null);
                 }
                 public static Function<@Nullable String,List<Function<String,String>>> list() { return ignored -> List.of(String::trim); }
                 public static String listConsumer(Function<@Nullable String,? extends List<? extends Function<? super @Nullable String,String>>> f) {
                  return f.apply(null).get(0).apply(null);
                 }
                 public static String listSafeConsumer(Function<@Nullable String,? extends List<? extends Function<? super String,String>>> f) {
                  return f.apply(null).get(0).apply("ok");
                 }
                 public static <F extends Function<@Nullable String,String>> Supplier<F> boundedSafe() { throw new UnsupportedOperationException(); }
                 public static String suppliedConsumer(Supplier<? extends Function<? super @Nullable String,String>> f) { return f.get().apply(null); }
                 public interface Base<T extends @Nullable Object> { String run(T input); }
                 public interface Child<T extends @Nullable Object> extends Base<T> {}
                 public static Supplier<Child<@Nullable String>> inheritedSafe() { return () -> value -> "ok"; }
                 public static Supplier<Child<String>> inheritedBad() { return () -> String::trim; }
                 public static String inheritedConsumer(Supplier<? extends Child<? super @Nullable String>> f) { return f.get().run(null); }
                 public static Supplier<Function<@Nullable String,String>[]> arraySafe() { throw new UnsupportedOperationException(); }
                 public static Supplier<Function<String,String>[]> arrayBad() { throw new UnsupportedOperationException(); }
                 public static String arrayConsumer(Supplier<? extends Function<? super @Nullable String,String>[]> f) { return ((Function<? super @Nullable String,String>[])f.get())[0].apply(null); }
                 public static class Box<T extends @Nullable Object> {}
                 public static class Link<T extends @Nullable Object> extends Box<Link<List<T>>> {}
                 public static Supplier<Link<String>> links() { return Link::new; }
                 public static String linksConsumer(Supplier<? extends Link<? extends @Nullable String>> f) { return "ok"; }
                 public interface Loop<T extends @Nullable Object> { Loop<List<T>> next(); }
                 public static Supplier<Loop<String>> growing() { return () -> { throw new UnsupportedOperationException(); }; }
                 public static String growingConsumer(Supplier<? extends Loop<? extends @Nullable String>> f) { return "ok"; }
                 public static Function<@Nullable String,List<List<Function<String,String>>>> lists() { return ignored -> List.of(List.of(String::trim)); }
                 public static String listsConsumer(Function<@Nullable String,? extends List<? extends List<? extends Function<? super @Nullable String,String>>>> f) {
                  return f.apply(null).get(0).get(0).apply(null);
                 }
                 public static String listsSafeConsumer(Function<@Nullable String,? extends List<? extends List<? extends Function<? super String,String>>>> f) {
                  return f.apply(null).get(0).get(0).apply("ok");
                 }
                 public static <F extends Function<? super @Nullable String,String>> String genericConsumer(Supplier<F> f) { return f.get().apply(null); }
                 @NullUnmarked public static @NonNull Supplier<@NonNull Function<@NonNull String,@NonNull String>> opaqueSupplier() { return () -> String::trim; }
                }
                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", classpath, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("callbacks.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"nested_strict", "error", "return CallbackApi.nested(CallbackApi.strict())"},
                new String[] {"nested_safe", "ok", "return CallbackApi.nested(CallbackApi.safe())"},
                new String[] {"strict_consumer", "ok", "return CallbackApi.strictConsumer(CallbackApi.strict())"},
                new String[] {"nullable_to_strict_consumer", "ok", "return CallbackApi.strictConsumer(CallbackApi.safe())"},
                new String[] {"alias_strict", "error", "val cb = CallbackApi.strict(); val alias = cb; return CallbackApi.nested(alias)"},
                new String[] {"alias_safe", "ok", "val cb = CallbackApi.safe(); val alias = cb; return CallbackApi.nested(alias)"},
                new String[] {"asserted_strict", "error", "return CallbackApi.nested(CallbackApi.strict()!!)"},
                new String[] {"asserted_safe", "ok", "return CallbackApi.nested(CallbackApi.safe()!!)"},
                new String[] {"conditional_strict", "error", "return CallbackApi.nested(if (flag) CallbackApi.safe() else CallbackApi.strict())"},
                new String[] {"conditional_safe", "ok", "return CallbackApi.nested(if (flag) CallbackApi.safe() else CallbackApi.safe())"},
                new String[] {"comparable_strict", "error", "CallbackApi.compareNullable(CallbackApi.text()); return \"ok\""},
                new String[] {"comparable_safe", "ok", "CallbackApi.compareSafe(CallbackApi.text()); return \"ok\""},
                new String[] {"concrete_strict", "error", "return CallbackApi.nested(CallbackApi.concrete())"},
                new String[] {"concrete_safe", "ok", "return CallbackApi.strictConsumer(CallbackApi.concrete())"},
                new String[] {"siblings", "error", "return CallbackApi.pairConsumer(CallbackApi.siblings())"},
                new String[] {"list_strict", "error", "return CallbackApi.listConsumer(CallbackApi.list())"},
                new String[] {"list_safe", "ok", "return CallbackApi.listSafeConsumer(CallbackApi.list())"},
                new String[] {"bounded_alias", "ok", "val cb = CallbackApi.boundedSafe(); val alias = cb; return CallbackApi.suppliedConsumer(alias)"},
                new String[] {"bounded_asserted", "ok", "return CallbackApi.suppliedConsumer(CallbackApi.boundedSafe()!!)"},
                new String[] {"bounded_conditional_alias", "ok", "val cb = if (flag) CallbackApi.boundedSafe() else CallbackApi.boundedSafe(); return CallbackApi.suppliedConsumer(cb)"},
                new String[] {"bounded_conditional", "ok", "return CallbackApi.suppliedConsumer(if (flag) CallbackApi.boundedSafe() else CallbackApi.boundedSafe())"},
                new String[] {"bounded_safe", "ok", "return CallbackApi.suppliedConsumer(CallbackApi.boundedSafe())"},
                new String[] {"inherited_safe", "ok", "return CallbackApi.inheritedConsumer(CallbackApi.inheritedSafe())"},
                new String[] {"inherited_bad", "error", "return CallbackApi.inheritedConsumer(CallbackApi.inheritedBad())"},
                new String[] {"array_safe", "ok", "return CallbackApi.arrayConsumer(CallbackApi.arraySafe())"},
                new String[] {"array_bad", "error", "return CallbackApi.arrayConsumer(CallbackApi.arrayBad())"},
                new String[] {"growing_supertype", "ok", "return CallbackApi.linksConsumer(CallbackApi.links())"},
                new String[] {"growing_recursive", "ok", "return CallbackApi.growingConsumer(CallbackApi.growing())"},
                new String[] {"lists_strict", "error", "return CallbackApi.listsConsumer(CallbackApi.lists())"},
                new String[] {"lists_safe", "ok", "return CallbackApi.listsSafeConsumer(CallbackApi.lists())"},
                new String[] {"generic_bound_control", "default_only", "return CallbackApi.genericConsumer(CallbackApi.opaqueSupplier())"});
        java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import foreign.CallbackApi
                        fn value(flag: Boolean) -> String {
                        """ + test[2] + "\n}\n");
                AxlBuild.Result result = assertTimeoutPreemptively(Duration.ofSeconds(20), () ->
                        new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                                .classpath(List.of(library)).nullChecks(nullAway).run());
                if (test[1].equals("ok") || test[1].equals("default_only") && nullAway) {
                    if (!result.success()) { failures.add(test[0] + "-" + nullAway + ": " + result.diagnostics()); }
                } else {
                    if (result.success()) { failures.add(test[0] + "-" + nullAway + ": unexpectedly accepted"); }
                    if (!result.diagnostics().stream().anyMatch(d -> d.isError() &&
                            (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")
                                    || nullAway && d.code().name().equals("JAVAC")))) { failures.add(test[0] + "-" + nullAway + ": " + result.diagnostics()); }
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }

    @Test
    void binaryAnnotationMetadataReportsContractsWithoutCrashing(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("CallbackApi.java");
        Files.writeString(api, """
                package foreign;
                import java.lang.annotation.*;
                import java.util.function.Function;
                import org.jspecify.annotations.*;
                public class CallbackApi {
                    @Target(ElementType.TYPE_USE) @Retention(RetentionPolicy.RUNTIME) public @interface Tag {}
                    @NullMarked public static @Tag @NonNull Function<@Nullable String,@NonNull String> markedSafe() { return ignored -> "safe"; }
                    @NullMarked public static @Tag @NonNull Function<@NonNull String,@NonNull String> markedStrict() { return text -> text.trim(); }
                    @NullMarked public static @Tag @NonNull Function<@Nullable String,@Nullable String> markedNullResult() { return ignored -> null; }
                    @NullMarked public static @Tag @Nullable Function<@Nullable String,@Nullable String> maybe() { return ignored -> null; }
                    public static @Tag @NonNull Function<@Nullable String,@NonNull String> safe() { return ignored -> "safe"; }
                    public static @Tag @NonNull Function<@NonNull String,@NonNull String> strict() { return text -> text.trim(); }
                    public static @Tag @NonNull Function<@Nullable String,@Nullable String> nullResult() { return ignored -> null; }
                    public static <T> @Tag @NonNull Function<T,@NonNull String> generic(T ignored) { return value -> value.toString(); }
                    @NullMarked public static String take(Function<? super @Nullable String,String> callback) { return callback.apply(null); }
                    @NullMarked public static @Nullable String takeNullable(Function<? super @Nullable String,@Nullable String> callback) { return callback.apply(null); }
                }
                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", classpath, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("callbacks.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"marked_safe", "ok", "return CallbackApi.take(CallbackApi.markedSafe())"},
                new String[] {"marked_safe_alias", "ok", "val cb = CallbackApi.markedSafe(); val alias = cb; return CallbackApi.take(alias)"},
                new String[] {"marked_repeated", "ok", "val a = CallbackApi.take(CallbackApi.markedSafe()); val b = CallbackApi.take(CallbackApi.markedSafe()); return a + b"},
                new String[] {"marked_strict", "error", "return CallbackApi.take(CallbackApi.markedStrict())"},
                new String[] {"marked_result_bad", "error", "return CallbackApi.take(CallbackApi.markedNullResult())"},
                new String[] {"marked_result_good", "ok", "return CallbackApi.takeNullable(CallbackApi.markedNullResult())"},
                new String[] {"marked_root_nullable_asserted", "ok", "return CallbackApi.takeNullable(CallbackApi.maybe()!!)"},
                new String[] {"unmarked_safe_root", "default_only", "return CallbackApi.take(CallbackApi.safe())"},
                new String[] {"unmarked_nullable_result_root", "ok", "return CallbackApi.takeNullable(CallbackApi.nullResult())"},
                new String[] {"unmarked_nullable_result_asserted", "ok", "return CallbackApi.takeNullable(CallbackApi.nullResult()!!)"},
                new String[] {"unmarked_bad_result_asserted", "error", "return CallbackApi.take(CallbackApi.nullResult()!!)"},
                new String[] {"unmarked_bad_input_asserted", "error", "return CallbackApi.takeNullable(CallbackApi.strict()!!)"},
                new String[] {"unmarked_generic_input", "default_only", "return CallbackApi.take(CallbackApi.generic(input))"},
                new String[] {"typed_nullable_alias", "ok", "val cb: Function<String?,String?> = CallbackApi.markedNullResult(); return CallbackApi.takeNullable(cb)"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import foreign.CallbackApi
                        import java.util.function.Function
                        fn value(input: String?) -> String? {
                        """ + test[2] + "\n}\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(library)).nullChecks(nullAway).run();
                if (test[1].equals("ok") || test[1].equals("default_only") && nullAway) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                    if (test[0].equals("unmarked_nullable_result_root")) {
                        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {
                                work.resolve("classes").toUri().toURL(), library.toUri().toURL()}, getClass().getClassLoader())) {
                            var value = loader.loadClass("app.Main").getMethod("value", String.class);
                            for (String input : java.util.Arrays.asList("seed", null)) {
                                assertEquals(null, value.invoke(null, (Object) input), test[0] + "-" + nullAway);
                            }
                        }
                    }
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() &&
                            (d.code().id().equals("AXL102") || d.code().id().equals("AXL104")
                                    || nullAway && d.code().name().equals("JAVAC"))), test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void lowerBoundCallbacksKeepInvocationInputContracts(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("CallbackApi.java");
        Files.writeString(api, """
                package foreign;
                import java.util.*;
                import java.util.function.*;
                import org.jspecify.annotations.*;
                public class CallbackApi {
                 @NullMarked public CallbackApi(Function<? super @Nullable String,String> f) { f.apply(null); }
                 @NullMarked public static <T extends @Nullable Object> Function<List<T>,@Nullable String> provenNested(T ignored) { return values -> "ok"; }
                 @NullMarked public static @Nullable String nestedNullableResult(Function<? super List<@Nullable String>,@Nullable String> f) { return f.apply(Arrays.asList((String)null)); }
                 public static class Holder<T> { public final Function<T,String> callback = value -> value.toString(); }
                 public static <T> Function<T,String> unknownInput(T ignored) { return value -> value.toString(); }
                 @NullMarked public static <T extends @Nullable Object> Function<T,@Nullable String> provenInput(T ignored) { return value -> "safe"; }
                 public static <T> Function<@Nullable T,@Nullable String> annotatedInput(T ignored) { return value -> "safe"; }
                 @NullMarked public static String nullable(Function<? super @Nullable String,String> f) { return f.apply(null); }
                 @NullMarked public static @Nullable String nullableResult(Function<? super @Nullable String,@Nullable String> f) { return f.apply(null); }
                 @NullMarked public static String nested(Function<? super List<@Nullable String>,String> f) { return f.apply(Arrays.asList((String)null)); }
                 @NullMarked public static String subtype(Function<? super ArrayList<@Nullable String>,String> f) { return f.apply(new ArrayList<>(Arrays.asList((String)null))); }
                 @NullMarked public static String nullableSubtype(Function<? super @Nullable ArrayList<@Nullable String>,String> f) { return f.apply(null); }
                 @NullMarked public static List<String> identityNested(Function<? super List<@Nullable String>,List<String>> f) { return f.apply(Arrays.asList((String)null)); }
                 @NullMarked public static List<@Nullable String> identityNestedSafe(Function<? super List<@Nullable String>,List<@Nullable String>> f) { return f.apply(Arrays.asList((String)null)); }
                 @NullMarked public static String extendsResult(Function<? super @Nullable String,? extends String> f) { return f.apply(null); }
                 @NullMarked public static @Nullable String extendsNullableResult(Function<? super @Nullable String,? extends @Nullable String> f) { return f.apply(null); }
                 @NullMarked public static Object superResult(Function<? super @Nullable String,? super String> f) { return f.apply(null); }
                 @NullMarked public static @Nullable Object superNullableResult(Function<? super @Nullable String,? super @Nullable String> f) { return f.apply(null); }
                 @NullMarked public static String variable(Function<? super @Nullable String,String>... fs) { return fs[0].apply(null); }
                 @NullMarked public static String pred(Predicate<? super @Nullable String> p) { return Boolean.toString(p.test(null)); }
                 @NullMarked public static String comparator(Comparator<? super @Nullable String> p) { return Integer.toString(p.compare(null,null)); }
                 @NullMarked public static Function<@NonNull Object,String> objectNonnull() { return x -> x.toString(); }
                 @NullMarked public static Function<@Nullable Object,String> objectNullable() { return x -> x == null ? "ok" : x.toString(); }
                 @NullMarked public static Function<List<@NonNull String>,String> listNonnull() { return x -> x.get(0).trim(); }
                 @NullMarked public static Function<List<@Nullable String>,String> listNullable() { return x -> "ok"; }
                 @NullMarked public static Function<Iterable<@Nullable String>,String> iterableNullable() { return x -> "ok"; }
                 @NullMarked public static Function<Iterable<@NonNull String>,String> iterableNonnull() { return x -> x.iterator().next().trim(); }
                 @NullMarked public static <T extends @Nullable Object> Function<@Nullable String,T> nullableCallback(T value) { return ignored -> value; }
                 @NullMarked public static <T extends @Nullable Object> Function<@NonNull String,T> nonnullCallback(T value) { return text -> { text.trim(); return value; }; }
                 public static <T> Function<String,T> unknownCallback(T value) { return text -> { text.trim(); return value; }; }
                 @NullMarked public static List<@Nullable String> identityNestedReverse(Function<? super List<String>,List<@Nullable String>> f) { return f.apply(Arrays.asList("x")); }
                }

                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", classpath, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("callbacks.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"nonnull", "AXL102", "return CallbackApi.nullable(CallbackApi.nonnullCallback(\"x\")!!)"},
                new String[] {"unknown", "AXL102", "return CallbackApi.nullable(CallbackApi.unknownCallback(\"x\")!!)"},
                new String[] {"nullable", "ok", "return CallbackApi.nullable(CallbackApi.nullableCallback(\"x\")!!)"},
                new String[] {"object_nonnull", "AXL102", "return CallbackApi.nullable(CallbackApi.objectNonnull())"},
                new String[] {"object_nullable", "ok", "return CallbackApi.nullable(CallbackApi.objectNullable())"},
                new String[] {"named_nonnull", "AXL102", "return CallbackApi.nullable(strict)"},
                new String[] {"named_nullable", "ok", "return CallbackApi.nullable(named)"},
                new String[] {"named_object_nonnull", "AXL102", "return CallbackApi.nullable(strictObject)"},
                new String[] {"named_object_nullable", "ok", "return CallbackApi.nullable(nullableObject)"},
                new String[] {"identity", "AXL102", "return CallbackApi.nullable(Function.identity())"},
                new String[] {"identity_safe", "own_ok", "return CallbackApi.nullableResult(Function.identity())"},
                new String[] {"identity_nested", "AXL102", "return CallbackApi.identityNested(Function.identity())"},
                new String[] {"identity_nested_safe", "ok", "return CallbackApi.identityNestedSafe(Function.identity())"},
                new String[] {"identity_nested_reverse", "AXL102", "return CallbackApi.identityNestedReverse(Function.identity())"},
                new String[] {"identity_alias_bad", "AXL102", "val cb: Function<String,String> = Function.identity(); return CallbackApi.nullable(cb)"},
                new String[] {"identity_alias_safe", "ok", "val cb: Function<String?,String?> = Function.identity(); return CallbackApi.nullableResult(cb)"},
                new String[] {"nested_nonnull", "AXL102", "return CallbackApi.nested(CallbackApi.listNonnull())"},
                new String[] {"nested_nullable", "ok", "return CallbackApi.nested(CallbackApi.listNullable())"},
                new String[] {"subtype_nonnull", "AXL102", "return CallbackApi.subtype(CallbackApi.iterableNonnull())"},
                new String[] {"subtype_nullable", "ok", "return CallbackApi.subtype(CallbackApi.iterableNullable())"},
                new String[] {"nullable_subtype_nonnull_root", "AXL102", "return CallbackApi.nullableSubtype(iterable)"},
                new String[] {"nullable_subtype_nullable", "ok", "return CallbackApi.nullableSubtype(nullableIterable)"},
                new String[] {"varargs_nonnull", "AXL102", "return CallbackApi.variable(CallbackApi.nonnullCallback(\"x\")!!)"},
                new String[] {"varargs_unknown", "AXL102", "return CallbackApi.variable(CallbackApi.unknownCallback(\"x\")!!)"},
                new String[] {"varargs_nullable", "ok", "return CallbackApi.variable(CallbackApi.nullableCallback(\"x\")!!)"},
                new String[] {"varargs_second_nonnull", "AXL102", "return CallbackApi.variable(CallbackApi.nullableCallback(\"x\")!!, CallbackApi.nonnullCallback(\"x\")!!)"},
                new String[] {"equality", "ok", "return CallbackApi.pred(Predicate.isEqual(\"x\"))"},
                new String[] {"nulls_first", "ok", "return CallbackApi.comparator(Comparator.nullsFirst(Comparator.naturalOrder()))"},
                new String[] {"nulls_last", "ok", "return CallbackApi.comparator(Comparator.nullsLast(Comparator.naturalOrder()))"},
                new String[] {"natural_order", "AXL102", "return CallbackApi.comparator(Comparator.naturalOrder())"},
                new String[] {"lambda_safe", "ok", "return CallbackApi.nullable({ item -> \"safe\" })"},
                new String[] {"conditional_bad", "AXL102", "return CallbackApi.nullable(if (flag) CallbackApi.nullableCallback(\"x\")!! else CallbackApi.nonnullCallback(\"x\")!!)"},
                new String[] {"unknown_input_direct", "AXL102", "val seed: String? = null; return CallbackApi.nullableResult(CallbackApi.unknownInput(seed)!!)"},
                new String[] {"unknown_input_alias", "AXL102", "val seed: String? = null; val cb = CallbackApi.unknownInput(seed)!!; val alias = cb; return CallbackApi.nullableResult(alias)"},
                new String[] {"unknown_input_written_alias", "own_reject", "val seed: String? = null; val cb: Function<String?,String?> = CallbackApi.unknownInput(seed)!!; val alias = cb; return CallbackApi.nullableResult(alias)"},
                new String[] {"unknown_input_field", "AXL102", "return CallbackApi.nullableResult(holder.callback!!)"},
                new String[] {"proven_nested_parameter", "nullaway_ok", "return CallbackApi.nestedNullableResult(CallbackApi.provenNested(input)!!)"},
                new String[] {"proven_nested_seed", "nullaway_ok", "val seed: String? = null; return CallbackApi.nestedNullableResult(CallbackApi.provenNested(seed)!!)"},
                new String[] {"proven_input", "ok", "val seed: String? = null; return CallbackApi.nullableResult(CallbackApi.provenInput(seed)!!)"},
                new String[] {"annotated_input", "ok", "val seed: String? = null; return CallbackApi.nullableResult(CallbackApi.annotatedInput(seed)!!)"},
                new String[] {"reverse_order", "AXL102", "return CallbackApi.comparator(Comparator.reverseOrder())"},
                new String[] {"strict_reversed_alias", "AXL102", "val cb: Comparator<String> = Comparator.naturalOrder(); return CallbackApi.comparator(cb.reversed())"},
                new String[] {"constructor_positive", "ok", "return CallbackApi(named)"},
                new String[] {"constructor_negative", "AXL102", "return CallbackApi(strict)"},
                new String[] {"jdk_sort", "ok", "val values = ArrayList<String>(); values.add(\"b\"); values.sort(Comparator.naturalOrder()); return values.getFirst()!!"},
                new String[] {"jdk_map", "ok", "return List.of(\"x\").stream().map(Function.identity()).findFirst().orElse(\"safe\")!!"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import foreign.CallbackApi
                        import java.util.List
                        import java.util.ArrayList
                        import java.util.Comparator
                        import java.util.function.Function
                        import java.util.function.Predicate
                        fn value(strict: Function<String,String>, named: Function<String?,String>, strictObject: Function<Object,String>, nullableObject: Function<Object?,String>, iterable: Function<Iterable<String?>,String>, nullableIterable: Function<Iterable<String?>?,String>, holder: CallbackApi.Holder<String?>, input: String?, flag: Boolean) -> Object? {
                        """ + test[2] + "\n}\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(library)).nullChecks(nullAway).run();
                if (test[1].equals("own_ok") && nullAway) {
                    assertFalse(result.success(), test[0]);
                } else if (test[1].equals("ok") || test[1].equals("own_ok") || test[1].equals("own_reject") && nullAway || test[1].equals("nullaway_ok") && nullAway) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && (d.code().id().equals(test[1].equals("own_reject") || test[1].equals("nullaway_ok") ? "AXL102" : test[1])
                            || test[0].startsWith("unknown_input_") && d.code().id().equals("AXL104")
                            || nullAway && d.code().name().equals("JAVAC"))), test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void binaryParameterContractsKeepTypeUseQualifiers(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("CallbackApi.java");
        Files.writeString(api, """
                package foreign;
                import java.util.List;
                import java.util.function.Function;
                import org.jspecify.annotations.*;
                @NullMarked public class CallbackApi {
                    public CallbackApi(Function<@Nullable String,String> f) { f.apply(null); }
                    public static <T extends @Nullable Object> Function<@Nullable String,T> nullable(T value) { return ignored -> value; }
                    public static <T extends @Nullable Object> Function<@NonNull String,T> strict(T value) { return text -> { text.trim(); return value; }; }
                    public static String take(Function<@Nullable String,String> f) { return f.apply(null); }
                    public String member(Function<@Nullable String,String> f) { return f.apply(null); }
                    public static <T extends @Nullable Object> T generic(Function<@Nullable String,T> f) { return f.apply(null); }
                    public static String nested(List<@Nullable String> values) { return String.valueOf(values.size()); }
                    @SafeVarargs public static String spread(Function<@Nullable String,String>... values) { return values[0].apply(null); }
                    public static <T extends @Nullable Object> @NonNull T nn(@NonNull T value) { return value; }
                    public static <T extends @Nullable Object> @Nullable T maybe(@Nullable T value) { return value; }
                    @NullUnmarked public static <T> Function<String,T> unknownCallback(T value) { return text -> { text.trim(); return value; }; }
                    public static String nestedCallback(List<Function<@Nullable String,String>> values) { return values.get(0).apply(null); }
                    @NullUnmarked public static String unknown() { return null; }
                    @NullUnmarked public static String unmarked(Function<@Nullable String,String> f) { return f.apply(null); }
                    public static class Child extends CallbackApi { public Child() { super(ignored -> "child"); } }
                    @NullUnmarked public static class MethodApi {
                        @NullMarked public static String take(Function<@Nullable String,String> f) { return f.apply(null); }
                        @NullMarked public static String wildcard(Function<? super @Nullable String,String> f) { return f.apply(null); }
                        @NullMarked @SafeVarargs public static String wildcardSpread(Function<? super @Nullable String,String>... f) { return f[0].apply(null); }
                        @NullMarked public static String nestedCallback(List<Function<? super @Nullable String,String>> f) { return f.get(0).apply(null); }
                    }
                }
                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", classpath, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("callbacks.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"direct", "ok", "return CallbackApi.take(CallbackApi.nullable(\"x\")!!)"},
                new String[] {"member", "ok", "return api.member(CallbackApi.nullable(\"x\")!!)"},
                new String[] {"constructor", "ok", "val made = CallbackApi(CallbackApi.nullable(\"x\")!!); return \"made\""},
                new String[] {"inherited", "ok", "return child.member(CallbackApi.nullable(\"x\")!!)"},
                new String[] {"alias", "ok", "val cb = CallbackApi.nullable(\"x\")!!; val alias = cb; return CallbackApi.take(alias)"},
                new String[] {"named", "ok", "return CallbackApi.take(named)"},
                new String[] {"conditional", "ok", "val cb = CallbackApi.nullable(\"x\")!!; return CallbackApi.take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"strict", "AXL102", "return CallbackApi.take(CallbackApi.strict(\"x\")!!)"},
                new String[] {"strict_alias", "AXL102", "val cb = CallbackApi.strict(\"x\")!!; return CallbackApi.take(cb)"},
                new String[] {"strict_named", "AXL102", "return CallbackApi.take(strict)"},
                new String[] {"strict_constructor", "AXL102", "val made = CallbackApi(CallbackApi.strict(\"x\")!!); return \"made\""},
                new String[] {"strict_member", "AXL102", "return api.member(strict)"},
                new String[] {"spread", "ok", "return CallbackApi.spread(CallbackApi.nullable(\"x\")!!)"},
                new String[] {"spread_many", "ok", "return CallbackApi.spread(CallbackApi.nullable(\"a\")!!, CallbackApi.nullable(\"b\")!!)"},
                new String[] {"spread_strict", "AXL102", "return CallbackApi.spread(CallbackApi.strict(\"x\")!!)"},
                new String[] {"spread_second_strict", "AXL102", "return CallbackApi.spread(CallbackApi.nullable(\"x\")!!, CallbackApi.strict(\"x\")!!)"},
                new String[] {"spread_named", "ok", "return CallbackApi.spread(named)"},
                new String[] {"spread_named_strict", "AXL102", "return CallbackApi.spread(strict)"},
                new String[] {"generic_nullable", "nullaway_ok", "return CallbackApi.generic(CallbackApi.nullable(input)!!)"},
                new String[] {"generic_nonnull", "nullaway_ok", "return CallbackApi.generic(CallbackApi.nullable(\"x\")!!)"},
                new String[] {"nested", "ok", "return CallbackApi.nested(values)"},
                new String[] {"nonnull_T", "ok", "return CallbackApi.nn(\"x\")"},
                new String[] {"nonnull_T_nullable", "nullaway_only", "return CallbackApi.nn(input)"},
                new String[] {"nonnull_T_asserted", "ok", "return CallbackApi.nn(input!!)"},
                new String[] {"nullable_T", "ok", "return CallbackApi.maybe(input)"},
                new String[] {"method_marked", "ok", "return CallbackApi.MethodApi.take(named)"},
                new String[] {"method_marked_factory", "ok", "return CallbackApi.MethodApi.take(CallbackApi.nullable(\"x\")!!)"},
                new String[] {"method_marked_strict", "AXL102", "return CallbackApi.MethodApi.take(strict)"},
                new String[] {"unmarked_override", "ok", "return CallbackApi.unmarked(named)!!"},
                new String[] {"wildcard_nullable_control", "ok", "return CallbackApi.MethodApi.wildcard(named)"},
                new String[] {"nonnull_T_unknown", "AXL104", "return CallbackApi.nn(CallbackApi.unknown())"},
                new String[] {"generic_identity", "own_ok", "return CallbackApi.generic(Function.identity())"},
                new String[] {"wildcard_unknown", "AXL102", "return CallbackApi.MethodApi.wildcard(CallbackApi.unknownCallback(\"x\")!!)"},
                new String[] {"wildcard_spread_unknown", "AXL102", "return CallbackApi.MethodApi.wildcardSpread(CallbackApi.unknownCallback(\"x\")!!)"},
                new String[] {"nested_callback_unknown", "own_reject", "return CallbackApi.nestedCallback(List.of(CallbackApi.unknownCallback(\"x\")!!))"},
                new String[] {"nested_wildcard_callback_unknown", "own_reject", "return CallbackApi.MethodApi.nestedCallback(List.of(CallbackApi.unknownCallback(\"x\")!!))"},
                new String[] {"source", "ok", "return source(named)"},
                new String[] {"source_strict", "AXL102", "return source(strict)"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import foreign.CallbackApi
                        import java.util.List
                        import java.util.function.Function
                        fn source(callback: Function<String?,String>) -> String = callback.apply(null)!!
                        fn value(api: CallbackApi, child: CallbackApi.Child, named: Function<String?,String>, strict: Function<String,String>, input: String?, values: List<String?>, flag: Boolean) -> String? {
                        """ + test[2] + "\n}\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(library)).nullChecks(nullAway).run();
                if (test[1].equals("ok") || test[1].equals("nullaway_only") && !nullAway || test[1].equals("nullaway_ok") && nullAway
                        || test[1].equals("own_ok") && !nullAway || test[1].equals("own_reject") && nullAway) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && (d.code().id().equals(test[1].startsWith("nullaway_") || test[1].equals("own_ok") ? "AXL102" : test[1].equals("own_reject") ? "AXL104" : test[1])
                            || nullAway && d.code().name().equals("JAVAC"))), test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void concreteCallbackConsumersRequireAcceptedInputs(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("CallbackApi.java");
        Files.writeString(api, """
                package foreign;
                import java.util.List;
                import java.util.function.Function;
                import org.jspecify.annotations.NullMarked;
                import org.jspecify.annotations.NullUnmarked;
                import org.jspecify.annotations.NonNull;
                import org.jspecify.annotations.Nullable;
                @NullMarked public class CallbackApi {
                    public static <T extends @Nullable Object> Function<@Nullable String,T> nullable(T value) { return ignored -> value; }
                    public static <T extends @Nullable Object> Function<@NonNull String,T> nonnull(T value) { return text -> { text.trim(); return value; }; }
                    public static <T extends @Nullable Object> Function<@NonNull T,String> nnT(T ignored) { return value -> value.toString(); }
                    public static <T extends @Nullable Object> Function<List<@Nullable String>,T> nested(T value) { return ignored -> value; }
                    public static <T extends @Nullable Object> Function<@Nullable String,@Nullable T> result(T value) { return ignored -> null; }
                    @NullUnmarked public static <T> java.util.function.Predicate<String> predicate(T ignored) { return text -> text.trim().isEmpty(); }
                    @NullUnmarked public static <T> java.util.function.Consumer<String> consumer(T ignored) { return text -> text.trim(); }
                    @NullUnmarked public static <T> java.util.function.ToIntFunction<String> toInt(T ignored) { return text -> text.length(); }
                    @NullUnmarked public static <T> Function<String,T> unknown(T value) { return text -> { text.trim(); return value; }; }
                    @NullUnmarked public static <T> Function<@Nullable String,T> explicit(T value) { return ignored -> value; }
                }
                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", classpath, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("callbacks.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"unknown_direct", "AXL102", "return take(CallbackApi.unknown(\"x\")!!)"},
                new String[] {"unknown_alias", "AXL102", "val cb = CallbackApi.unknown(\"x\")!!; val alias = cb; return take(alias)"},
                new String[] {"nonnull_direct", "AXL102", "return take(CallbackApi.nonnull(\"x\")!!)"},
                new String[] {"unknown_conditional", "AXL102", "val cb = CallbackApi.unknown(\"x\")!!; return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"unknown_nonnull", "AXL104", "return takeNonNull(CallbackApi.unknown(\"x\")!!)"},
                new String[] {"nonnull_nonnull", "ok", "return takeNonNull(CallbackApi.nonnull(\"x\")!!)"},
                new String[] {"nullable_direct", "ok", "return take(CallbackApi.nullable(\"x\")!!)"},
                new String[] {"nullable_alias", "ok", "val cb = CallbackApi.nullable(\"x\")!!; val alias = cb; return take(alias)"},
                new String[] {"explicit_unmarked", "ok", "return take(CallbackApi.explicit(\"x\")!!)"},
                new String[] {"nested", "ok", "return takeNested(CallbackApi.nested(\"x\")!!)"},
                new String[] {"identity_nullable", "ok", "return identityNullable(Function.identity())"},
                new String[] {"identity_nonnull", "AXL102", "return take(Function.identity())"},
                new String[] {"identity_alias_nullable", "own_ok", "val cb = Function.identity(); val alias = cb; return objectNullable(alias)"},
                new String[] {"identity_alias_nonnull", "AXL102", "val cb = Function.identity(); val alias = cb; return objectStrict(alias)"},
                new String[] {"unary_nullable", "ok", "return unaryNullable(UnaryOperator.identity())"},
                new String[] {"unary_nonnull", "ok", "return unaryStrict(UnaryOperator.identity())"},
                new String[] {"first", "ok", "return compare(Comparator.nullsFirst(Comparator.naturalOrder()))"},
                new String[] {"last", "ok", "return compare(Comparator.nullsLast(Comparator.naturalOrder()))"},
                new String[] {"first_alias", "own_ok", "val order: Comparator<String> = Comparator.naturalOrder(); val cb = Comparator.nullsFirst(order); return compare(cb)"},
                new String[] {"natural", "AXL102", "return compare(Comparator.naturalOrder())"},
                new String[] {"reverse", "AXL102", "return compare(Comparator.reverseOrder())"},
                new String[] {"first_typed_alias", "own_ok", "val cb: Comparator<String> = Comparator.nullsFirst(Comparator.naturalOrder()); val alias = cb; return compare(alias)"},
                new String[] {"first_conditional_alias", "own_ok", "val order: Comparator<String> = Comparator.naturalOrder(); val cb = if (flag) Comparator.nullsFirst(order) else Comparator.nullsLast(order); return compare(cb)"},
                new String[] {"mixed_conditional_alias", "AXL102", "val order: Comparator<String> = Comparator.naturalOrder(); val cb = if (flag) Comparator.nullsFirst(order) else order; return compare(cb)"},
                new String[] {"equal", "ok", "return equal(Predicate.isEqual(\"x\"))"},
                new String[] {"equal_null", "ok", "return equal(Predicate.isEqual(null))"},
                new String[] {"equal_nested", "ok", "return equalNested(Predicate.isEqual(List.of(\"x\")))"},
                new String[] {"identity_nested", "ok", "return identityNested(Function.identity())"},
                new String[] {"identity_nested_loss", "AXL102", "return identityNestedLoss(Function.identity())"},
                new String[] {"identity_nested_reverse", "AXL102", "return identityNestedReverse(Function.identity())"},
                new String[] {"predicate_unknown", "AXL102", "return takePredicate(CallbackApi.predicate(\"x\")!!)"},
                new String[] {"consumer_unknown", "AXL102", "return takeConsumer(CallbackApi.consumer(\"x\")!!)"},
                new String[] {"to_int_unknown", "AXL102", "return takeToInt(CallbackApi.toInt(\"x\")!!)"},
                new String[] {"not_equal", "ok", "return equal(Predicate.not(Predicate.isEqual(\"x\")))"},
                new String[] {"negate_equal", "ok", "val cb: Predicate<String> = Predicate.isEqual(\"x\"); return equal(cb.negate())"},
                new String[] {"first_reversed", "ok", "val order: Comparator<String> = Comparator.naturalOrder(); val cb = Comparator.nullsFirst(order); return compare(cb.reversed())"},
                new String[] {"first_reverse_order", "ok", "val order: Comparator<String> = Comparator.naturalOrder(); val cb = Comparator.nullsFirst(order); return compare(Collections.reverseOrder(cb))"},
                new String[] {"fresh_lambda", "ok", "return take({ item -> \"safe\" })"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import foreign.CallbackApi
                        import java.util.List
                        import java.util.Collections
                        import java.util.Comparator
                        import java.util.function.Function
                        import java.util.function.Consumer
                        import java.util.function.ToIntFunction
                        import java.util.function.Predicate
                        import java.util.function.UnaryOperator
                        fn take(callback: Function<String?, String>) -> String = callback.apply(null)!!
                        fn takeNonNull(callback: Function<String, String>) -> String = callback.apply("x")!!
                        fn takeNested(callback: Function<List<String?>, String>) -> String = callback.apply(List.of())!!
                        fn identityNullable(callback: Function<String?, String?>) -> String = callback.apply(null) ?: "safe"
                        fn unaryNullable(callback: UnaryOperator<String?>) -> String = callback.apply(null) ?: "safe"
                        fn unaryStrict(callback: UnaryOperator<String>) -> String = callback.apply("x")!!
                        fn compare(callback: Comparator<String?>) -> String = String.valueOf(callback.compare(null, null))
                        fn objectNullable(callback: Function<Object?, Object?>) -> String = callback.apply(null)?.toString() ?: "safe"
                        fn objectStrict(callback: Function<Object?, Object>) -> String = callback.apply(null)!!.toString()
                        fn equal(callback: Predicate<String?>) -> String = String.valueOf(callback.test(null))
                        fn equalNested(callback: Predicate<List<String?>>) -> String = String.valueOf(callback.test(List.of()))
                        fn identityNested(callback: Function<List<String?>, List<String?>>) -> String = String.valueOf(callback.apply(List.of())!!.isEmpty())
                        fn identityNestedLoss(callback: Function<List<String?>, List<String>>) -> String = String.valueOf(callback.apply(List.of())!!.isEmpty())
                        fn identityNestedReverse(callback: Function<List<String>, List<String?>>) -> String = String.valueOf(callback.apply(List.of())!!.isEmpty())
                        fn takePredicate(callback: Predicate<String?>) -> String = String.valueOf(callback.test(null))
                        fn takeConsumer(callback: Consumer<String?>) -> String { callback.accept(null); return "used" }
                        fn takeToInt(callback: ToIntFunction<String?>) -> String = String.valueOf(callback.applyAsInt(null))
                        fn value(flag: Boolean) -> String {
                        """ + test[2] + "\n}\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(library)).nullChecks(nullAway).run();
                if (test[1].equals("own_ok") && nullAway) {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.message().contains("type mismatch")),
                            test[0] + ": " + result.diagnostics());
                } else if (test[1].equals("ok") || test[1].equals("own_ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && (d.code().id().equals(test[1])
                            || nullAway && d.code().name().equals("JAVAC"))), test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void inferredCallbackContractsKeepBinaryQualifiersAtCreation(@TempDir Path tmp) throws Exception {
        Path classes = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("CallbackApi.java");
        Files.writeString(api, """
                package foreign;
                import java.util.List;
                import java.util.function.Function;
                import org.jspecify.annotations.NullMarked;
                import org.jspecify.annotations.NullUnmarked;
                import org.jspecify.annotations.NonNull;
                import org.jspecify.annotations.Nullable;
                @NullMarked public class CallbackApi {
                    public static <T extends @Nullable Object> Function<@Nullable String,T> nullable(T value) { return ignored -> value; }
                    public static <T extends @Nullable Object> Function<@NonNull String,T> nonnull(T value) { return text -> { text.trim(); return value; }; }
                    public static List<Function<@Nullable String,String>> nullableList() { return List.of(ignored -> "safe"); }
                    public static List<Function<String,String>> nonnullList() { return List.of(text -> text.trim()); }
                    public static <T extends @Nullable Object> Function<@NonNull T,String> nnT(T ignored) { return value -> value.toString(); }
                    public static <T extends @Nullable Object> Function<List<@Nullable String>,T> nested(T value) { return ignored -> value; }
                    public static <T extends @Nullable Object> Function<@Nullable String,@Nullable T> result(T value) { return ignored -> null; }
                    @NullUnmarked public static <T> Function<String,T> unknown(T value) { return text -> { text.trim(); return value; }; }
                    @NullUnmarked public static <T> Function<@Nullable String,T> explicit(T value) { return ignored -> value; }
                }
                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", classpath, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("callbacks.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"asserted", "ok", "val cb = CallbackApi.nullable(\"x\")!!; return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"no_assert", "ok", "val cb = CallbackApi.nullable(\"x\"); return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"alias", "ok", "val cb = CallbackApi.nullable(\"x\")!!; val alias = cb; return take(if (flag) alias else ({ item -> \"safe\" }))"},
                new String[] {"reversed", "ok", "val cb = CallbackApi.nullable(\"x\")!!; return take(if (flag) ({ item -> \"safe\" }) else cb)"},
                new String[] {"both_stored", "ok", "val a = CallbackApi.nullable(\"a\")!!; val b = CallbackApi.nullable(\"b\")!!; return take(if (flag) a else b)"},
                new String[] {"objects", "ok", "val cb = Objects.requireNonNull(CallbackApi.nullable(\"x\")); return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"objects_message", "ok", "val cb = Objects.requireNonNull(CallbackApi.nullable(\"x\"), \"callback\"); return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"stable_var", "ok", "var cb = CallbackApi.nullable(\"x\")!!; return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"written", "ok", "val cb: Function<String?, String> = CallbackApi.nullable(\"x\"); return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"unmarked_explicit", "ok", "val cb = CallbackApi.explicit(\"x\")!!; return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"nested", "ok", "val cb = CallbackApi.nested(\"x\")!!; return takeNested(if (flag) cb else ({ values -> \"safe\" }))"},
                new String[] {"nonnull", "AXL102", "val cb = CallbackApi.nonnull(\"x\")!!; return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"nonnull_alias", "AXL102", "val cb = CallbackApi.nonnull(\"x\")!!; val alias = cb; return take(if (flag) alias else ({ item -> \"safe\" }))"},
                new String[] {"unknown", "AXL102", "val cb = CallbackApi.unknown(\"x\")!!; return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"unknown_alias", "AXL102", "val cb = CallbackApi.unknown(\"x\")!!; val alias = cb; return take(if (flag) alias else ({ item -> \"safe\" }))"},
                new String[] {"nullable_result", "AXL102", "val cb = CallbackApi.result(\"x\")!!; return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"nonnull_t_negative", "AXL102", "val cb = CallbackApi.nnT(input)!!; return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"nonnull_t_positive", "ok", "val cb = CallbackApi.nnT(input)!!; return takeNonNull(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"nonnull_t_alias", "ok", "val cb = CallbackApi.nnT(input)!!; val alias = cb; return takeNonNull(if (flag) alias else ({ item -> \"safe\" }))"},
                new String[] {"nonnull_t_narrowed", "AXL102", "if (input == null) { return \"empty\" }; val cb = CallbackApi.nnT(input)!!; return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"nested_reassigned", "AXL102", "var callbacks = CallbackApi.nullableList(); callbacks = CallbackApi.nonnullList(); return take(callbacks.getFirst())"},
                new String[] {"reassigned", "AXL102", "var cb = CallbackApi.nullable(\"x\")!!; cb = CallbackApi.nonnull(\"x\")!!; return take(if (flag) cb else ({ item -> \"safe\" }))"},
                new String[] {"capture_negative", "AXL102", "var item: String? = null; val cb = make(item); item = \"safe\"; return take(cb)"},
                new String[] {"capture_positive", "ok", "var item: String? = \"safe\"; val cb = make(item); item = null; return take(cb)"},
                new String[] {"pipe", "ok", "val values = List.of(\" x \") |> map { it.trim() }; return values.getFirst().trim()"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import foreign.CallbackApi
                        import java.util.List
                        import java.util.Objects
                        import java.util.function.Function
                        fn take(callback: Function<String?, String>) -> String = callback.apply(null)!!
                        fn takeNonNull(callback: Function<String, String>) -> String = callback.apply("x")!!
                        fn takeNested(callback: Function<List<String?>, String>) -> String = callback.apply(List.of())!!
                        fn make<T>(value: T) -> Function<String?, T> = { ignored -> value }
                        fn value(flag: Boolean, input: String?) -> String {
                        """ + test[2] + "\n}\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(library)).nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && (d.code().id().equals(test[1])
                            || nullAway && d.code().name().equals("JAVAC"))), test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void conditionalStoredNamesKeepWrittenSamContracts(@TempDir Path tmp) throws Exception {
        Path libraryClasses = Files.createDirectories(tmp.resolve("library"));
        Path api = tmp.resolve("Api.java");
        Files.writeString(api, """
                package foreign;
                import java.util.function.Function;
                import org.jspecify.annotations.NullMarked;
                import org.jspecify.annotations.Nullable;
                @NullMarked public class Api {
                    public interface Reader extends Function<@Nullable String,String> { default int extra() { return 1; } }
                    public interface GenericReader<T extends @Nullable Object> extends Function<T,String> { }
                    public static <T extends @Nullable Object> Function<@Nullable String,T> input(T value) { return ignored -> value; }
                    public static <T extends @Nullable Object> Function<T,@Nullable String> result(T value) { return ignored -> null; }
                    public static class Base {
                        public String use(Function<? super String,String> callback, String input) { return callback.apply(input); }
                    }
                    public static String contra(Function<? super String,String> callback) { return callback.apply("text"); }
                    public static int superResult(java.util.function.Supplier<java.util.List<? super String>> callback) {
                        return callback.get().size();
                    }
                }
                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", classpath, "-d", libraryClasses.toString(), api.toString()));
        Path library = tmp.resolve("api.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(libraryClasses)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(libraryClasses.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"mixed", "ok", "fn value(flag: Boolean, a: Function<String?, String>, input: String) -> String = apply(if (flag) a else ({ item -> \"safe\" }), input)"},
                new String[] {"mixed_reversed", "ok", "fn value(flag: Boolean, a: Function<String?, String>, input: String) -> String = apply(if (flag) ({ item -> \"safe\" }) else a, input)"},
                new String[] {"both_stored", "ok", "fn value(flag: Boolean, a: Function<String?, String>, b: Function<String?, String>, input: String) -> String = apply(if (flag) a else b, input)"},
                new String[] {"typed_local", "ok", "fn value(flag: Boolean, a: Function<String?, String>, input: String) -> String { val local: Function<String?, String> = a; return apply(if (flag) local else ({ item -> \"safe\" }), input) }"},
                new String[] {"nested", "ok", "fn value(flag: Boolean, a: Function<List<String?>, String>, input: List<String?>) -> String = apply(if (flag) a else ({ item -> item.getFirst() ?: \"safe\" }), input)"},
                new String[] {"inherited", "ok", "fn value(flag: Boolean, a: Reader, input: String) -> String = apply(if (flag) a else ({ item -> \"safe\" }), input)"},
                new String[] {"inherited_generic", "ok", "fn value(flag: Boolean, a: GenericReader<String?>, input: String) -> String = apply(if (flag) a else ({ item -> \"safe\" }), input)"},
                new String[] {"scope_field_shadow", "ok", "class Holder(val callback: Function<String?, String>) { fn value(flag: Boolean) -> String { if (flag) { val callback: Function<String, String> = { item -> item }; val used = callback.apply(\"x\") }; return take(if (flag) callback else ({ item -> \"safe\" })) } }"},
                new String[] {"source_interface", "ok", "fn value(flag: Boolean, a: Local) -> String = takeLocal(if (flag) a else ({ item -> \"safe\" }))"},
                new String[] {"shadowed_type_parameter", "ok", "fn value<Function : java.util.function.Function<String, String>>(flag: Boolean, a: Function, input: String) -> String = apply(if (flag) a else ({ item -> \"safe\" }), input)"},
                new String[] {"inferred_binary_input", "ok", "fn value(flag: Boolean) -> String { val a = Api.input(\"x\")!!; return take(if (flag) a else ({ item -> \"safe\" })) }"},
                new String[] {"inferred_binary_result", "ok", "fn value(flag: Boolean) -> String? { val a = Api.result(\"x\")!!; return takeResult(if (flag) a else ({ item -> \"safe\" })) }"},
                new String[] {"nullable_input_dereference", "AXL102", "fn value(flag: Boolean, a: Function<String?, String>, input: String) -> String = apply(if (flag) a else ({ item -> item.trim() }), input)"},
                new String[] {"nested_input_dereference", "AXL102", "fn value(flag: Boolean, a: Function<List<String?>, String>, input: List<String?>) -> String = apply(if (flag) a else ({ item -> item.getFirst().trim() }), input)"},
                new String[] {"incompatible_stored", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>, b: Function<List<String?>, String>, input: List<String?>) -> String = apply(if (flag) a else b, input)"},
                new String[] {"fixed_result", "AXL102", "fn value(flag: Boolean, a: Function<String, List<String>>, input: String, output: List<String?>) -> List<String> = apply(if (flag) a else ({ item -> output }), input)"},
                new String[] {"fixed_result_reversed", "AXL102", "fn value(flag: Boolean, a: Function<String, List<String>>, input: String, output: List<String?>) -> List<String> = apply(if (flag) ({ item -> output }) else a, input)"},
                new String[] {"fixed_result_block", "AXL102", "fn value(flag: Boolean, a: Function<String, List<String>>, input: String, output: List<String?>) -> List<String> = apply(if (flag) a else ({ item -> return output }), input)"},
                new String[] {"inherited_overload", "ok", "class Child() : Api.Base() { fn use(callback: Function<Object, String>, ignored: Int) -> String = \"own\"; fn value(flag: Boolean, callback: Function<Object, String>) -> String = use(if (flag) callback else ({ item -> item.trim() }), \"text\") }"},
                new String[] {"java_wildcard_input", "ok", "fn value(flag: Boolean, a: Function<Object, String>) -> String = Api.contra(if (flag) a else ({ item -> item.trim() }))"},
                new String[] {"wildcard_super_result", "ok", "fn value(output: List<String?>) -> Int = Api.superResult({ -> output })"},
                new String[] {"nullable_result", "ok", "fn value(flag: Boolean, a: Function<String, List<String?>>, input: String, output: List<String?>) -> List<String?> = apply(if (flag) a else ({ item -> output }), input)"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import java.util.List
                        import java.util.function.Function
                        import foreign.Api
                        import foreign.Api.Reader
                        import foreign.Api.GenericReader
                        interface Local : Function<String?, String>
                        fn apply<T, R>(callback: Function<T, R>, value: T) -> R = callback.apply(value)!!
                        fn take(callback: Function<String?, String>) -> String = callback.apply(null)!!
                        fn takeResult(callback: Function<String, String?>) -> String? = callback.apply("x")
                        fn takeLocal(callback: Local) -> String = callback.apply(null)!!
                        """ + test[2] + "\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(library)).nullChecks(nullAway).run();
                // Inherited SAMs retain the baseline's NullAway mismatch rather than changing lambda nominal types.
                if (nullAway && List.of("inherited", "inherited_generic").contains(test[0])) {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.message().contains("type mismatch:")),
                            test[0] + ": " + result.diagnostics());
                } else if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void storedCallbacksRespectJointCallConstraints(@TempDir Path tmp) throws Exception {
        Path api = tmp.resolve("Foreign.java");
        Files.writeString(api, "package foreign; public class Foreign { public static String text() { return null; } "
                + "public static java.util.function.Function<String,String> reader() { return text -> text.trim(); } }");
        Path libraryClasses = Files.createDirectories(tmp.resolve("library"));
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-d", libraryClasses.toString(), api.toString()));
        Path library = tmp.resolve("foreign.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library))) {
            jar.putNextEntry(new JarEntry("foreign/Foreign.class"));
            Files.copy(libraryClasses.resolve("foreign/Foreign.class"), jar);
            jar.closeEntry();
        }
        List<String[]> cases = List.of(
                new String[] {"platform", "AXL102", "fn value(flag: Boolean, cb: Function<String, String>) -> String = apply(if (flag) cb else ({ item -> \"safe\" }), Foreign.text())"},
                new String[] {"platform_reversed", "AXL102", "fn value(flag: Boolean, cb: Function<String, String>) -> String = apply(if (flag) ({ item -> \"safe\" }) else cb, Foreign.text())"},
                new String[] {"unknown_callback_input", "AXL102", "fn value(item: String?) -> String = apply(Foreign.reader()!!, item)"},
                new String[] {"fixed_callback_generic", "ok", "fn value() -> Int = sorted(\"x\", Comparator.nullsFirst(Comparator.naturalOrder()))"},
                new String[] {"stored_identity", "ok", "fn value(cb: Function<String?, String>) -> Function<String?, String> = identity(cb)"},
                new String[] {"platform_nullable", "ok", "fn value(cb: Function<String?, String>) -> String = apply(cb, Foreign.text())"},
                new String[] {"platform_direct", "AXL102", "fn value(cb: Function<String, String>) -> String = apply(cb, Foreign.text())"},
                new String[] {"asserted", "ok", "fn value(flag: Boolean, cb: Function<String, String>) -> String = apply(if (flag) cb else ({ item -> \"safe\" }), Foreign.text()!!)"},
                new String[] {"elvis", "ok", "fn value(flag: Boolean, cb: Function<String, String>) -> String = apply(if (flag) cb else ({ item -> \"safe\" }), Foreign.text() ?: \"fallback\")"},
                new String[] {"guarded", "ok", "fn value(cb: Function<String, String>) -> String { val item = Foreign.text(); if (item == null) { return \"empty\" }; return apply(cb, item) }"},
                new String[] {"shared", "AXL102", "fn value(flag: Boolean, a: Function<List<String?>, List<String>>, b: Function<List<String?>, List<String>>, input: List<String?>) -> Supplier<List<String?>> = { -> echo(if (flag) a else b, input) }"},
                new String[] {"shared_direct", "AXL102", "fn value(a: Function<List<String?>, List<String>>, input: List<String?>) -> Supplier<List<String?>> = { -> echo(a, input) }"},
                new String[] {"shared_inherited", "AXL102", "fn value(a: Callback<List<String?>, List<String>>, input: List<String?>) -> Supplier<List<String?>> = { -> echo(a, input) }"},
                new String[] {"shared_fixed_interface", "AXL102", "fn value(a: FixedCallback, input: List<String?>) -> Supplier<List<String?>> = { -> echo(a, input) }"},
                new String[] {"shared_constructor", "AXL102", "fn value(a: Function<List<String?>, List<String>>, input: List<String?>) -> Box<List<String?>> = Box(a, input)"},
                new String[] {"inherited_matching", "ok", "fn value(a: Callback<List<String?>, List<String?>>, input: List<String?>) -> List<String?> = echo(a, input)"},
                new String[] {"shared_matching", "ok", "fn value(flag: Boolean, a: Function<List<String?>, List<String?>>, input: List<String?>) -> Supplier<List<String?>> = { -> echo(if (flag) a else a, input) }"},
                new String[] {"shared_nonnull", "ok", "fn value(a: Function<List<String>, List<String>>, input: List<String>) -> List<String> = echo(a, input)"},
                new String[] {"root_covariance", "ok", "fn value(flag: Boolean, cb: Function<String, String>, item: String) -> String? = echo(if (flag) cb else cb, item)"},
                new String[] {"bounded_root_covariance", "ok", "fn value(flag: Boolean, cb: Function<String, String>, item: String) -> String? = bounded(if (flag) cb else cb, item)"},
                new String[] {"reordered", "ok", "fn value(flag: Boolean, cb: Function<Map<Int, String?>, String>, values: Flipped<String?, Int>) -> String = apply(if (flag) cb else cb, values)"},
                new String[] {"reordered_direct", "ok", "fn value(cb: Function<Map<Int, String?>, String>, values: Flipped<String?, Int>) -> String = apply(cb, values)"},
                new String[] {"reordered_wrong", "AXL102", "fn value(flag: Boolean, cb: Function<Map<Int, String?>, String>, values: Flipped<String, Int>) -> String = apply(if (flag) cb else cb, values)"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import foreign.Foreign
                        import java.util.List
                        import java.util.Map
                        import java.util.HashMap
                        import java.util.Comparator
                        import java.util.function.Function
                        import java.util.function.Supplier
                        class Flipped<A, B>() : HashMap<B, A>()
                        fn sorted<T>(item: T, order: Comparator<String?>) -> Int = 0
                        fn identity<T>(item: T) -> T = item
                        interface Callback<A, B> : Function<A, B>
                        interface FixedCallback : Function<List<String?>, List<String>>
                        class Box<T>(val callback: Function<T, T>, val input: T)
                        fn apply<T, R>(callback: Function<T, R>, value: T) -> R = callback.apply(value)!!
                        fn echo<T>(callback: Function<T, T>, value: T) -> T = callback.apply(value)!!
                        fn bounded<T : Object>(callback: Function<T, T>, value: T) -> T = callback.apply(value)
                        """ + test[2] + "\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(library)).nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void conditionalStoredCallbacksKeepFixedInputQualifiers(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"direct_reversed", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>, b: Function<List<String?>, String>) -> Function<List<String?>, String> = choose(if (flag) b else a)"},
                new String[] {"direct", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>, b: Function<List<String?>, String>) -> Function<List<String?>, String> = choose(if (flag) a else b)"},
                new String[] {"plain", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>, b: Function<List<String?>, String>) -> Function<List<String?>, String> = if (flag) b else a"},
                new String[] {"assignment", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>, b: Function<List<String?>, String>) -> Int { val callback: Function<List<String?>, String> = if (flag) b else a; return 1 }"},
                new String[] {"local", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>, b: Function<List<String?>, String>) -> Function<List<String?>, String> { val callback = if (flag) b else a; return callback }"},
                new String[] {"constructor", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>, b: Function<List<String?>, String>) -> Sink<List<String?>, String> = Sink(if (flag) b else a)"},
                new String[] {"constructor_mixed", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>) -> Sink<List<String?>, String> = Sink(if (flag) ({ item -> \"safe\" }) else a)"},
                new String[] {"bounded", "AXL102", "fn value<A : Function<List<String>, String>, B : Function<List<String?>, String>>(flag: Boolean, a: A, b: B) -> Function<List<String?>, String> = choose(if (flag) b else a)"},
                new String[] {"mixed_lambda", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>) -> Function<List<String?>, String> = choose(if (flag) ({ item -> \"safe\" }) else a)"},
                new String[] {"mixed_lambda_reversed", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>) -> Function<List<String?>, String> = choose(if (flag) a else ({ item -> \"safe\" }))"},
                new String[] {"nullable", "ok", "fn value(flag: Boolean, a: Function<List<String?>, String>, b: Function<List<String?>, String>) -> Function<List<String?>, String> = choose(if (flag) b else a)"},
                new String[] {"nonnull", "ok", "fn value(flag: Boolean, a: Function<List<String>, String>, b: Function<List<String>, String>) -> Function<List<String>, String> = choose(if (flag) b else a)"},
                new String[] {"nested", "AXL102", "fn value(flag: Boolean, a: Function<List<List<String>>, String>, b: Function<List<List<String?>>, String>) -> Function<List<List<String?>>, String> = choose(if (flag) b else a)"},
                new String[] {"scalar_mixed", "AXL102", "fn value(flag: Boolean, a: Function<String, String>, b: Function<String?, String>) -> Function<String?, String> = choose(if (flag) b else a)"},
                new String[] {"scalar_nullable", "ok", "fn value(flag: Boolean, a: Function<String?, String>, b: Function<String?, String>) -> Function<String?, String> = if (flag) b else a"},
                new String[] {"bifunction_second", "AXL102", "fn value(flag: Boolean, a: BiFunction<Int, List<String>, String>, b: BiFunction<Int, List<String?>, String>) -> BiFunction<Int, List<String?>, String> = if (flag) b else a"},
                new String[] {"consumer", "AXL102", "fn value(flag: Boolean, a: Consumer<List<String>>, b: Consumer<List<String?>>) -> Consumer<List<String?>> = if (flag) b else a"},
                new String[] {"consumer_nullable", "ok", "fn value(flag: Boolean, a: Consumer<List<String?>>, b: Consumer<List<String?>>) -> Consumer<List<String?>> = if (flag) b else a"},
                new String[] {"predicate", "AXL102", "fn value(flag: Boolean, a: Predicate<List<String>>, b: Predicate<List<String?>>) -> Predicate<List<String?>> = if (flag) b else a"},
                new String[] {"primitive", "ok", "fn value(flag: Boolean, a: IntFunction<String>, b: IntFunction<String>) -> IntFunction<String> = if (flag) b else a"},
                new String[] {"inherited_fixed", "AXL102", "fn value(flag: Boolean, a: StrictReader, b: NullableReader) -> Function<List<String?>, String> = choose(if (flag) b else a)"},
                new String[] {"inherited_generic", "AXL102", "fn value(flag: Boolean, a: Reader<String>, b: Reader<String?>) -> Function<List<String?>, String> = choose(if (flag) b else a)"},
                new String[] {"non_sam", "ok", "fn value(flag: Boolean, a: List<String>, b: List<String?>) -> Object = if (flag) b else a"},
                new String[] {"wildcard_generic", "ok", "fn value(flag: Boolean, a: Function<List<String>, String>, b: Function<List<String?>, String>) -> Function<*, String> = choose(if (flag) b else a)"},
                new String[] {"wildcard", "ok", "fn value(flag: Boolean, a: Function<List<String>, String>, b: Function<List<String?>, String>) -> Function<*, String> = if (flag) b else a"},
                new String[] {"projected_nullable", "ok", "fn value(flag: Boolean, a: Function<String?, String>, b: Function<String?, String>) -> List<Function<String?, String>> = wrap(if (flag) b else a)"},
                new String[] {"projected_lambda_mixed", "AXL102", "fn value(flag: Boolean, a: Function<String, String>) -> List<Function<String?, String>> = wrap(if (flag) ({ item -> \"safe\" }) else a)"},
                new String[] {"projected_nested_mixed", "AXL102", "fn value(flag: Boolean, a: Function<List<String>, String>) -> List<Function<List<String?>, String>> = wrap(if (flag) ({ item -> \"safe\" }) else a)"},
                new String[] {"passed_scalar_nullable", "ok", "fn value(flag: Boolean, a: Function<String?, String>, value: String) -> String = apply(if (flag) a else ({ item -> \"safe\" }), value)"},
                new String[] {"projected_mixed", "AXL102", "fn value(flag: Boolean, a: Function<String, String>, b: Function<String?, String>) -> List<Function<String?, String>> = wrap(if (flag) b else a)"},
                new String[] {"passed_nullable", "ok", "fn value(flag: Boolean, a: Function<List<String?>, String>, values: List<String?>) -> String = apply(if (flag) ({ item -> \"safe\" }) else a, values)"},
                new String[] {"passed_nullable_root", "AXL102", "fn value(flag: Boolean, a: Function<String, String>, value: String?) -> String = apply(if (flag) ({ item -> \"safe\" }) else a, value)"},
                new String[] {"passed_nonnull", "AXL102", "fn value(flag: Boolean, a: Function<List<String?>, String>, values: List<String>) -> String = apply(if (flag) a else ({ item -> \"safe\" }), values)"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import java.util.List
                        import java.util.ArrayList
                        import java.util.function.Function
                        import java.util.function.BiFunction
                        import java.util.function.Consumer
                        import java.util.function.Predicate
                        import java.util.function.IntFunction
                        interface StrictReader : Function<List<String>, String>
                        interface NullableReader : Function<List<String?>, String>
                        interface Reader<T> : Function<List<T>, String>
                        class Sink<T, R>(val callback: Function<T, R>)
                        fn choose<T, R>(callback: Function<T, R>) -> Function<T, R> = callback
                        fn apply<T, R>(callback: Function<T, R>, value: T) -> R = callback.apply(value)!!
                        fn wrap<T>(callback: Function<T, String>) -> ArrayList<Function<T, String>> {
                            val callbacks = ArrayList<Function<T, String>>()
                            callbacks.add(callback)
                            return callbacks
                        }
                        """ + test[2] + "\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && (d.code().id().equals(test[1]) || nullAway && d.code().name().equals("JAVAC"))),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void conditionalLambdasAndStoredCallbacksKeepResultQualifiers(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"borrowed_lambda", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> transform(if (flag) ({ item -> item.read() }) else ({ item -> item.read() }), holder) }"},
                new String[] {"mixed_lambda", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> transform(if (flag) ({ item -> item.read() }) else ({ item -> Main.copy(item) }), holder) }"},
                new String[] {"mixed_lambda_reversed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> transform(if (flag) ({ item -> Main.copy(item) }) else ({ item -> item.read() }), holder) }"},
                new String[] {"mixed_ref_lambda", "ok", "fn value(flag: Boolean, holder: Holder<String?>) -> Supplier<List<String?>> = { -> transform(if (flag) Holder::read else ({ item -> item.read() }), holder) }"},
                new String[] {"nullable_lambda", "ok", "fn value(flag: Boolean, holder: Holder<String?>) -> Supplier<List<String?>> = { -> transform(if (flag) ({ item -> item.read() }) else ({ item -> item.read() }), holder) }"},
                new String[] {"stored_mixed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>, a: Function<Holder<String>, List<String>>, b: Function<Holder<String>, List<String?>>) -> Supplier<List<String?>> = { -> transform(if (flag) b else a, holder) }"},
                new String[] {"stored_nullable", "ok", "fn value(flag: Boolean, holder: Holder<String?>, a: Function<Holder<String?>, List<String?>>, b: Function<Holder<String?>, List<String?>>) -> Supplier<List<String?>> = { -> transform(if (flag) a else b, holder) }"},
                new String[] {"nested_nullable", "ok", "fn value(flag: Boolean, holder: Holder<List<String?>>) -> Supplier<List<List<String?>>> = { -> transform(if (flag) ({ item -> item.read() }) else ({ item -> item.read() }), holder) }"},
                new String[] {"nested_borrowed", "AXL102", "fn value(flag: Boolean, holder: Holder<List<String>>) -> Supplier<List<List<String?>>> = { -> transform(if (flag) ({ item -> item.read() }) else ({ item -> item.read() }), holder) }"},
                new String[] {"fresh", "ok", "fn value(flag: Boolean) -> Supplier<List<String?>> = { -> supply(if (flag) ({ -> Collections.emptyList() }) else ({ -> Collections.emptyList() })) }"},
                new String[] {"fresh_fixed", "AXL102", "fn value(flag: Boolean, values: List<String>) -> Supplier<List<String?>> = { -> supply(if (flag) ({ -> values }) else ({ -> ArrayList() })) }"},
                new String[] {"stored_ref_nullable", "ok", "fn value(flag: Boolean, holder: Holder<String?>, callback: Function<Holder<String?>, List<String?>>) -> Supplier<List<String?>> = { -> transform(if (flag) callback else Holder::read, holder) }"},
                new String[] {"stored_lambda_nullable", "ok", "fn value(flag: Boolean, holder: Holder<String?>, callback: Function<Holder<String?>, List<String?>>) -> Supplier<List<String?>> = { -> transform(if (flag) callback else ({ item -> item.read() }), holder) }"},
                new String[] {"stored_nonnull", "ok", "fn value(flag: Boolean, holder: Holder<String>, a: Function<Holder<String>, List<String>>, b: Function<Holder<String>, List<String>>) -> Supplier<List<String>> = { -> transform(if (flag) a else b, holder) }"},
                new String[] {"stored_borrowed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>, a: Function<Holder<String>, List<String>>, b: Function<Holder<String>, List<String>>) -> Supplier<List<String?>> = { -> transform(if (flag) a else b, holder) }"},
                new String[] {"stored_mixed_reversed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>, a: Function<Holder<String>, List<String>>, b: Function<Holder<String>, List<String?>>) -> Supplier<List<String?>> = { -> transform(if (flag) a else b, holder) }"},
                new String[] {"nullable_receiver", "AXL102", "fn value(flag: Boolean, holder: Holder<String?>?) -> Supplier<List<String?>> = { -> transform(if (flag) ({ item -> item.read() }) else ({ item -> item.read() }), holder) }"},
                new String[] {"guarded_receiver_implicit", "ok", "fn value(flag: Boolean, holder: Holder<String?>?) -> Supplier<List<String?>> = { -> transform(if (flag) ({ item -> item?.read() ?: ArrayList<String?>() }) else ({ item -> item?.read() ?: ArrayList<String?>() }), holder) }"},
                new String[] {"nested_condition", "ok", "fn value(a: Boolean, b: Boolean, holder: Holder<String?>) -> Supplier<List<String?>> = { -> transform(if (a) Holder::read else if (b) ({ item -> item.read() }) else Holder::read, holder) }"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import java.util.List
                        import java.util.ArrayList
                        import java.util.Collections
                        import java.util.Map
                        import java.util.HashMap
                        import java.util.function.Function
                        import java.util.function.Supplier
                        class Holder<T>(val values: List<T>) { fn read() -> List<T> = values }
                        class Flipped<A, B>() : HashMap<B, A>()
                        fn transform<T, R>(callback: Function<T, R>, value: T) -> R = callback.apply(value)!!
                        fn supply<T>(callback: Supplier<T>) -> T = callback.get()
                        fn copy(holder: Holder<String>) -> List<String?> = ArrayList<String?>(holder.values)
                        """ + test[2] + "\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                // NullAway still loses the inferred nullable receiver root across conditional lambdas.
                if (nullAway && test[0].equals("guarded_receiver_implicit")) {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.message().contains("type mismatch:")),
                            test[0] + ": " + result.diagnostics());
                } else if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void conditionalReferencesKeepCompatibleResultQualifiers(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"nullable", "ok", "fn value(flag: Boolean, holder: Holder<String?>) -> Supplier<List<String?>> = { -> transform(if (flag) Holder::read else Holder::read, holder) }"},
                new String[] {"nonnull", "ok", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String>> = { -> transform(if (flag) Holder::read else Holder::read, holder) }"},
                new String[] {"borrowed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> transform(if (flag) Holder::read else Holder::read, holder) }"},
                new String[] {"mixed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> transform(if (flag) Holder::read else Main::copy, holder) }"},
                new String[] {"mixed_reversed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> transform(if (flag) Main::copy else Holder::read, holder) }"},
                new String[] {"nested_nullable", "ok", "fn value(flag: Boolean, holder: Holder<List<String?>>) -> Supplier<List<List<String?>>> = { -> transform(if (flag) Holder::read else Holder::read, holder) }"},
                new String[] {"nested_borrowed", "AXL102", "fn value(flag: Boolean, holder: Holder<List<String>>) -> Supplier<List<List<String?>>> = { -> transform(if (flag) Holder::read else Holder::read, holder) }"},
                new String[] {"nested_condition", "ok", "fn value(a: Boolean, b: Boolean, holder: Holder<String?>) -> Supplier<List<String?>> = { -> transform(if (a) Holder::read else if (b) Holder::read else Holder::read, holder) }"},
                new String[] {"parenthesized", "ok", "fn value(flag: Boolean, holder: Holder<String?>) -> Supplier<List<String?>> = { -> transform((if (flag) (Holder::read) else (Holder::read)), holder) }"},
                new String[] {"nullable_receiver", "AXL102", "fn value(flag: Boolean, holder: Holder<String?>?) -> Supplier<List<String?>> = { -> transform(if (flag) Holder::read else Holder::read, holder) }"},
                new String[] {"bound_nullable", "ok", "fn value(flag: Boolean, holder: Holder<String?>) -> Supplier<List<String?>> = { -> supply(if (flag) holder::read else holder::read) }"},
                new String[] {"bound_borrowed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> supply(if (flag) holder::read else holder::read) }"},
                new String[] {"fresh", "ok", "fn value(flag: Boolean) -> Supplier<List<String?>> = { -> supply(if (flag) Collections::emptyList else Collections::emptyList) }"},
                new String[] {"fresh_fixed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> supply(if (flag) holder::read else ArrayList::new) }"},
                new String[] {"inherited_nullable", "ok", "fn value(flag: Boolean, values: Flipped<String?, Int>) -> Supplier<Collection<String?>> = { -> transform(if (flag) Map::values else Map::values, values) }"},
                new String[] {"inherited_borrowed", "AXL102", "fn value(flag: Boolean, values: Flipped<String, Int>) -> Supplier<Collection<String?>> = { -> transform(if (flag) Map::values else Map::values, values) }"},
                new String[] {"platform_fixed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> supply(if (flag) Foreign::list else holder::read)!! }"},
                new String[] {"platform_fixed_reversed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> supply(if (flag) holder::read else Foreign::list)!! }"},
                new String[] {"platform_fixed_return", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> List<String?> = supply(if (flag) Foreign::list else holder::read)!!"},
                new String[] {"platform_nullable", "ok", "fn value(flag: Boolean) -> Supplier<String?> = { -> supply(if (flag) Foreign::text else Foreign::other) }"},
                new String[] {"platform_nonnull", "AXL104", "fn value(flag: Boolean) -> Supplier<String> = { -> supply(if (flag) Foreign::text else Foreign::other) }"},
                new String[] {"platform_checked", "ok", "fn value(flag: Boolean) -> Supplier<String> = { -> supply(if (flag) Foreign::text else Foreign::other)!! }"});
        Path library = Files.createDirectories(tmp.resolve("library"));
        Path libraryClasses = Files.createDirectories(tmp.resolve("library-classes"));
        Path api = Files.writeString(library.resolve("Foreign.java"), """
                package foreign;
                public class Foreign {
                    public static java.util.List<String> list() { return new java.util.ArrayList<>(); }
                    public static String text() { return null; }
                    public static String other() { return "text"; }
                }
                """);
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-d", libraryClasses.toString(), api.toString()));
        Path libraryJar = tmp.resolve("foreign.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(libraryJar)); var files = Files.walk(libraryClasses)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(libraryClasses.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import foreign.Foreign
                        import java.util.List
                        import java.util.ArrayList
                        import java.util.Collection
                        import java.util.Collections
                        import java.util.HashMap
                        import java.util.Map
                        import java.util.function.Function
                        import java.util.function.Supplier
                        class Holder<T>(val values: List<T>) { fn read() -> List<T> = values }
                        class Flipped<A, B>() : HashMap<B, A>()
                        fn transform<T, R>(callback: Function<T, R>, value: T) -> R = callback.apply(value)!!
                        fn supply<T>(callback: Supplier<T>) -> T = callback.get()
                        fn copy(holder: Holder<String>) -> List<String?> = ArrayList<String?>(holder.values)
                        """ + test[2] + "\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(libraryJar)).nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void unboundReferencesKeepActualReceiverNullability(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"nullable_receiver", "AXL102", "fn value(holder: Holder<String?>?) -> Supplier<List<String?>> = { -> transform(Holder::read, holder) }"},
                new String[] {"conditional_nullable_receiver", "AXL102", "fn value(flag: Boolean, holder: Holder<String?>?) -> Supplier<List<String?>> = { -> transform(if (flag) Holder::read else Holder::read, holder) }"},
                new String[] {"bounded_nullable", "ok", "fn bounded<T : Holder<String?>, R>(callback: Function<T, R>, value: T) -> R = callback.apply(value)!!\nfn value(holder: Holder<String?>) -> Supplier<List<String?>> = { -> bounded(Holder::read, holder) }"},
                new String[] {"bounded_borrowed", "AXL102", "fn bounded<T : Holder<String>, R>(callback: Function<T, R>, value: T) -> R = callback.apply(value)!!\nfn value(holder: Holder<String>) -> Supplier<List<String?>> = { -> bounded(Holder::read, holder) }"},
                new String[] {"unsafe_nullable_lambda", "AXL102", "fn value(holder: Holder<String?>?) -> Supplier<List<String?>> = { -> transform({ item -> item.read() }, holder) }"},
                new String[] {"guarded_nullable_lambda", "ok", "fn value(holder: Holder<String?>?) -> Supplier<List<String?>> = { -> transform({ item -> item?.read() ?: java.util.ArrayList<String?>() }, holder) }"},
                new String[] {"nullable", "ok", "fn value(holder: Holder<String?>) -> Supplier<List<String?>> = { -> transform(Holder::read, holder) }"},
                new String[] {"nonnull", "ok", "fn value(holder: Holder<String>) -> Supplier<List<String>> = { -> transform(Holder::read, holder) }"},
                new String[] {"borrowed", "AXL102", "fn value(holder: Holder<String>) -> Supplier<List<String?>> = { -> transform(Holder::read, holder) }"},
                new String[] {"nullable_to_nonnull", "AXL102", "fn value(holder: Holder<String?>) -> Supplier<List<String>> = { -> transform(Holder::read, holder) }"},
                new String[] {"conditional_borrowed", "AXL102", "fn value(flag: Boolean, holder: Holder<String>) -> Supplier<List<String?>> = { -> transform(if (flag) Holder::read else Holder::read, holder) }"},
                new String[] {"nested_nullable", "ok", "fn value(holder: Holder<List<String?>>) -> Supplier<List<List<String?>>> = { -> transform(Holder::read, holder) }"},
                new String[] {"nested_borrowed", "AXL102", "fn value(holder: Holder<List<String>>) -> Supplier<List<List<String?>>> = { -> transform(Holder::read, holder) }"},
                new String[] {"bound_nullable", "ok", "fn value(holder: Holder<String?>) -> Supplier<List<String?>> = holder::read"},
                new String[] {"bound_borrowed", "AXL102", "fn value(holder: Holder<String>) -> Supplier<List<String?>> = holder::read"},
                new String[] {"explicit_nullable", "ok", "fn value() -> Function<Holder<String?>, List<String?>> = Holder::read"},
                new String[] {"explicit_borrowed", "AXL102", "fn value() -> Function<Holder<String>, List<String?>> = Holder::read"},
                new String[] {"local_nullable", "ok", "fn value(values: List<String?>) -> Supplier<List<String?>> { val holder: Holder<String?> = Holder<String?>(values); return { -> transform(Holder::read, holder) } }"},
                new String[] {"new_nullable", "ok", "fn value(values: List<String?>) -> Supplier<List<String?>> = { -> transform(Holder::read, Holder<String?>(values)) }"},
                new String[] {"pair_nullable", "ok", "fn value(pair: Pair<String?, Int>) -> Supplier<Map<Int, String?>> = { -> transform(Pair::read, pair) }"},
                new String[] {"pair_borrowed", "AXL102", "fn value(pair: Pair<String, Int>) -> Supplier<Map<Int, String?>> = { -> transform(Pair::read, pair) }"},
                new String[] {"jdk_nullable", "ok", "fn value(values: List<String?>) -> Supplier<String?> = { -> transform(List::getFirst, values) }"},
                new String[] {"jdk_nonnull", "ok", "fn value(values: List<String>) -> Supplier<String> = { -> transform(List::getFirst, values)!! }"},
                new String[] {"jdk_unchecked_nonnull", "AXL104", "fn value(values: List<String>) -> Supplier<String> = { -> transform(List::getFirst, values) }"},
                new String[] {"inherited_nullable", "ok", "fn value(values: Flipped<String?, Int>) -> Supplier<Collection<String?>> = { -> transform(Map::values, values) }"},
                new String[] {"inherited_borrowed", "AXL102", "fn value(values: Flipped<String, Int>) -> Supplier<Collection<String?>> = { -> transform(Map::values, values) }"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import java.util.List
                        import java.util.Map
                        import java.util.HashMap
                        import java.util.Collection
                        import java.util.function.Function
                        import java.util.function.Supplier
                        class Holder<T>(val values: List<T>) { fn read() -> List<T> = values }
                        class Pair<A, B>(val values: Map<B, A>) { fn read() -> Map<B, A> = values }
                        class Flipped<A, B>() : HashMap<B, A>()
                        fn transform<T, R>(callback: Function<T, R>, value: T) -> R = callback.apply(value)!!
                        """ + test[2] + "\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                // NullAway still loses explicit nullable constructor inputs at a generic callback call.
                if (nullAway && test[0].equals("new_nullable")) {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.message().contains("type mismatch:")),
                            test[0] + ": " + result.diagnostics());
                } else if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void genericReferencesInferFromFreshInputsWithoutWideningAliases(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"conditional_fresh", "ok", "fn value(first: Boolean) -> Supplier<List<String?>> = { -> echo(if (first) Main::identity else Main::identity, ArrayList()) }"},
                new String[] {"conditional_nullable", "ok", "fn value(first: Boolean, values: List<String?>) -> Supplier<List<String?>> = { -> echo(if (first) Main::identity else Main::identity, values) }"},
                new String[] {"conditional_borrowed", "AXL102", "fn value(first: Boolean, values: List<String>) -> Supplier<List<String?>> = { -> echo(if (first) Main::identity else Main::identity, values) }"},
                new String[] {"bounded_input", "AXL102", """
                        fn bounded<T : List<String>>(callback: Function<T, T>, value: T) -> T = callback.apply(value)!!
                        fn value() -> Supplier<List<String?>> = { -> bounded(Main::identity, ArrayList()) }
                        """},
                new String[] {"bounded_nullable_input", "ok", """
                        fn bounded<T : List<String?>>(callback: Function<T, T>, value: T) -> T = callback.apply(value)!!
                        fn value(values: List<String?>) -> Supplier<List<String?>> = { -> bounded(Main::identity, values) }
                        """},
                new String[] {"recursive_fresh", "ok", """
                        fn recursive<T : Comparable<T>>(callback: Function<T, T>, value: T) -> T = callback.apply(value)!!
                        fn value() -> Supplier<Box<String?>> = { -> recursive(Main::identity, Box()) }
                        """},
                new String[] {"recursive_borrowed", "AXL102", """
                        fn recursive<T : Comparable<T>>(callback: Function<T, T>, value: T) -> T = callback.apply(value)!!
                        fn value(values: Box<String>) -> Supplier<Box<String?>> = { -> recursive(Main::identity, values) }
                        """},
                new String[] {"recursive_nullable", "ok", """
                        fn recursive<T : Comparable<T>>(callback: Function<T, T>, value: T) -> T = callback.apply(value)!!
                        fn value(values: Box<String?>) -> Supplier<Box<String?>> = { -> recursive(Main::identity, values) }
                        """},
                new String[] {"multiple_fresh", "ok", "fn value() -> Supplier<List<String?>> = { -> twice(Main::identity, Main::identity, ArrayList()) }"},
                new String[] {"multiple_conditional_fresh", "ok", "fn value(flag: Boolean) -> Supplier<List<String?>> = { -> twice(if (flag) Main::identity else Main::identity, if (flag) Main::identity else Main::identity, ArrayList()) }"},
                new String[] {"multiple_nullable", "ok", "fn value(values: List<String?>) -> Supplier<List<String?>> = { -> twice(Main::identity, Main::identity, values) }"},
                new String[] {"multiple_borrowed", "AXL102", "fn value(values: List<String>) -> Supplier<List<String?>> = { -> chain(Main::identity, Main::identity, values) }"},
                new String[] {"multiple_conditional_borrowed", "AXL102", "fn value(flag: Boolean, values: List<String>) -> Supplier<List<String?>> = { -> chain(if (flag) Main::identity else Main::identity, if (flag) Main::identity else Main::identity, values) }"},
                new String[] {"partial_constructor_lambda", "AXL102", """
                        class Sink<T, R>(val callback: Supplier<R>, val value: T, val hint: R)
                        fn value(values: List<String>, hint: List<String?>) -> Int {
                            val sink = Sink({ -> values }, 1, hint)
                            sink.callback.get()!!.add(null)
                            return values.getLast().length()
                        }
                        """},
                new String[] {"partial_constructor_reference", "AXL102", """
                        class Sink<T, R>(val callback: Supplier<R>, val value: T, val hint: R)
                        fn fixed() -> List<String> = ArrayList<String>()
                        fn value(hint: List<String?>) -> Int { val sink = Sink(Main::fixed, 1, hint); return 1 }
                        """},
                new String[] {"partial_constructor_conditional", "AXL102", """
                        class Sink<T, R>(val callback: Supplier<R>, val value: T, val hint: R)
                        fn value(flag: Boolean, values: List<String>, hint: List<String?>) -> Int {
                            val sink = Sink(if (flag) ({ -> values }) else ({ -> values }), 1, hint)
                            return 1
                        }
                        """},
                new String[] {"partial_constructor_nullable", "ok", """
                        class Sink<T, R>(val callback: Supplier<R>, val value: T, val hint: R)
                        fn value(values: List<String?>, hint: List<String?>) -> Int { val sink = Sink({ -> values }, 1, hint); return 1 }
                        """},
                new String[] {"partial_constructor_fresh", "ok", """
                        class Sink<T, R>(val callback: Supplier<R>, val value: T, val hint: R)
                        fn value(hint: List<String?>) -> Int { val sink = Sink({ -> ArrayList<String?>() }, 1, hint); return 1 }
                        """},
                new String[] {"partial_reference", "AXL102", "fn value(values: List<String>, hint: List<String?>) -> Supplier<List<String?>> = { -> hinted(Main::identity, Main::identity, values, hint) }"},
                new String[] {"partial_lambda", "AXL102", "fn value(values: List<String>, hint: List<String?>) -> Supplier<List<String?>> = { -> hinted({ value -> Main.identity(value) }, Main::identity, values, hint) }"},
                new String[] {"partial_reverse", "AXL102", "fn value(values: List<String?>, hint: List<String>) -> Supplier<List<String?>> = { -> hinted(Main::identity, Main::identity, values, hint) }"},
                new String[] {"partial_copy", "ok", "fn value(values: List<String>, hint: List<String?>) -> Supplier<List<String?>> = { -> hinted(ArrayList::new, Main::identity, values, hint) }"},
                new String[] {"partial_nullable", "ok", "fn value(values: List<String?>, hint: List<String?>) -> Supplier<List<String?>> = { -> hinted(Main::identity, Main::identity, values, hint) }"},
                new String[] {"partial_boxed", "ok", """
                        fn withValue<T>(callback: Supplier<List<T>>, value: T) -> List<T> = callback.get()!!
                        fn value() -> Supplier<List<Int?>> = { -> withValue({ -> Collections.singletonList(null) }, 1) }
                        """},
                new String[] {"partial_boxed_bound", "AXL102", """
                        fn withValue<T : Object>(callback: Supplier<List<T>>, value: T) -> List<T> = callback.get()!!
                        fn value() -> Supplier<List<Int?>> = { -> withValue({ -> Collections.singletonList(null) }, 1) }
                        """},
                new String[] {"partial_nullable_root", "ok", """
                        class Hint<T>(val value: T)
                        fn maybeList() -> List<String?>? = null
                        fn anchored<T, R>(callback: Supplier<R>, value: T, hint: Hint<R>) -> R = callback.get()
                        fn value(hint: Hint<List<String?>?>) -> Supplier<List<String?>?> = { -> anchored(Main::maybeList, 1, hint) }
                        """},
                new String[] {"identity_fresh", "ok", "fn value() -> Supplier<List<String?>> = { -> echo(Main::identity, ArrayList()) }"},
                new String[] {"identity_borrowed", "AXL102", "fn value(values: List<String>) -> Supplier<List<String?>> = { -> echo(Main::identity, values) }"},
                new String[] {"identity_nullable", "ok", "fn value(values: List<String?>) -> Supplier<List<String?>> = { -> echo(Main::identity, values) }"},
                new String[] {"list_identity_fresh", "ok", "fn value() -> Supplier<List<String?>> = { -> echo(Main::listIdentity, Collections.emptyList()) }"},
                new String[] {"list_identity_borrowed", "AXL102", "fn value(values: List<String>) -> Supplier<List<String?>> = { -> echo(Main::listIdentity, values) }"},
                new String[] {"reference_fresh_nested", "ok", "fn value() -> Supplier<List<List<String?>>> = { -> transform(Collections::singletonList, ArrayList<String?>()) }"},
                new String[] {"reference_borrowed_nested", "AXL102", "fn value(values: List<String>) -> Supplier<List<List<String?>>> = { -> transform(Collections::singletonList, values) }"},
                new String[] {"reference_nullable_nested", "ok", "fn value(values: List<String?>) -> Supplier<List<List<String?>>> = { -> transform(Collections::singletonList, values) }"},
                new String[] {"lambda_fresh_nested", "ok", "fn value() -> Supplier<List<List<String?>>> = { -> transform({ value -> Collections.singletonList(value) }, ArrayList<String?>()) }"},
                new String[] {"lambda_borrowed_nested", "AXL102", "fn value(values: List<String>) -> Supplier<List<List<String?>>> = { -> transform({ value -> Collections.singletonList(value) }, values) }"},
                new String[] {"lambda_nullable_nested", "ok", "fn value(values: List<String?>) -> Supplier<List<List<String?>>> = { -> transform({ value -> Collections.singletonList(value) }, values) }"},
                new String[] {"lambda_copy", "ok", "fn value(values: List<String>) -> Supplier<List<String?>> = { -> transform({ value -> ArrayList(value) }, values) }"},
                new String[] {"constructor_copy", "ok", "fn value(values: List<String>) -> Supplier<List<String?>> = { -> transform(ArrayList::new, values) }"},
                new String[] {"fixed_input", "AXL102", """
                        fn fixed(callback: Function<List<String>, List<String>>) -> List<String> = callback.apply(ArrayList<String>())!!
                        fn value() -> Supplier<List<String?>> = { -> fixed(Main::identity) }
                        """},
                new String[] {"fixed_receiver", "AXL102", """
                        class Relay<T>(val input: T) { fn call(callback: Function<T, T>) -> T = callback.apply(input)!! }
                        fn value(values: List<String>) -> Supplier<List<String?>> = { -> Relay<List<String>>(values).call(Main::identity) }
                        """},
                new String[] {"stored_callback", "AXL102", """
                        fn value() -> Supplier<List<String?>> {
                            val callback: Function<List<String>, List<String>> = Main::identity
                            return { -> echo(callback, ArrayList()) }
                        }
                        """},
                new String[] {"typed_input", "AXL102", "fn value() -> Supplier<List<String?>> = { -> echo({ value: List<String> -> value }, ArrayList()) }"},
                new String[] {"typed_nullable_input", "ok", "fn value() -> Supplier<List<String?>> = { -> echo({ value: List<String?> -> value }, ArrayList<String?>()) }"},
                new String[] {"nullable_lambda_input", "ok", "fn value(input: String?) -> Supplier<List<String?>> = { -> transform({ value -> Collections.singletonList(value) }, input) }"},
                new String[] {"nullable_input", "ok", "fn value(input: String?) -> Supplier<List<String?>> = { -> transform(Collections::singletonList, input) }"},
                new String[] {"fresh_map", "ok", "fn value() -> Supplier<Map<Int, String?>> = { -> echo(Main::identity, HashMap()) }"},
                new String[] {"borrowed_map", "AXL102", "fn value(values: Map<Int, String>) -> Supplier<Map<Int, String?>> = { -> echo(Main::identity, values) }"},
                new String[] {"fresh_reordered", "ok", "fn value() -> Supplier<Map<Int, String?>> = { -> echo(Main::identity, Flipped()) }"},
                new String[] {"borrowed_reordered", "AXL102", "fn value(values: Flipped<String, Int>) -> Supplier<Map<Int, String?>> = { -> echo(Main::identity, values) }"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import java.util.ArrayList
                        import java.util.Collections
                        import java.util.HashMap
                        import java.util.List
                        import java.util.Map
                        import java.util.function.Function
                        import java.util.function.Supplier
                        class Flipped<A, B>() : HashMap<B, A>()
                        class Box<T>() : Comparable<Box<T>> { val values: List<T> = ArrayList<T>(); fn compareTo(other: Box<T>) -> Int = 0 }
                        fn identity<T>(value: T) -> T = value
                        fn listIdentity<T>(value: List<T>) -> List<T> = value
                        fn echo<T>(callback: Function<T, T>, value: T) -> T = callback.apply(value)!!
                        fn transform<T, R>(callback: Function<T, R>, value: T) -> R = callback.apply(value)!!
                        fn twice<T>(first: Function<T, T>, second: Function<T, T>, value: T) -> T = second.apply(first.apply(value)!!)!!
                        fn chain<T, R, U>(first: Function<T, R>, second: Function<R, U>, value: T) -> U = second.apply(first.apply(value)!!)!!
                        fn hinted<T, R, U>(first: Function<T, R>, second: Function<R, U>, value: T, hint: R) -> U = second.apply(first.apply(value)!!)!!
                        """ + test[2]);
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                if (nullAway && List.of("reference_fresh_nested", "lambda_fresh_nested", "nullable_input", "recursive_fresh", "partial_copy").contains(test[0])) {
                    // NullAway still drops the nested nullable constructor input while inferring this generic callback.
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && (d.message().contains("type mismatch:") || d.message().contains("mismatched type parameter nullability"))),
                            test[0] + ": " + result.diagnostics());
                } else if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && (d.code().id().equals(test[1]) || nullAway && test[0].startsWith("partial_") && d.code().name().equals("JAVAC"))),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }


    @Test
    void assertedContainersKeepOnlyNestedNullability(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"local", "ok", "fn value() -> Int { val values = source().get()!!; values.add(null); return values.size() }"},
                new String[] {"inline", "ok", "fn value() -> Boolean = source().get()!!.add(null)"},
                new String[] {"typed", "ok", "fn value() -> Int { val values: List<String?> = source().get()!!; return values.size() }"},
                new String[] {"assignment", "ok", "fn value() -> Int { var values: List<String?> = ArrayList<String?>(); values = source().get()!!; return values.size() }"},
                new String[] {"parenthesized", "ok", "fn value() -> Boolean = (source().get()!!).add(null)"},
                new String[] {"conditional", "ok", "fn value(first: Boolean) -> Int { val values = if (first) source().get()!! else ArrayList<String?>(); return values.size() }"},
                new String[] {"explicit_objects", "ok", "fn value() -> Int { val values = Objects.requireNonNull(source().get()); return values.size() }"},
                new String[] {"nonnull_elements", "ok", """
                        fn nonnull() -> Supplier<List<String>?> = { -> ArrayList<String>() }
                        fn value() -> Int = nonnull().get()!!.getFirst().length()
                        """},
                new String[] {"scalar", "ok", """
                        fn scalar() -> Supplier<String?> = { -> "text" }
                        fn value() -> Int = scalar().get()!!.length()
                        """},
                new String[] {"nested", "ok", """
                        fn nested() -> Supplier<List<List<String?>?>?> = { -> ArrayList<List<String?>?>() }
                        fn value() -> Boolean = nested().get()!!.getFirst()!!.add(null)
                        """},
                new String[] {"lost_element", "AXL102", "fn value() -> Int { val values = source().get()!!; return values.getFirst().length() }"},
                new String[] {"lost_inline_element", "AXL102", "fn value() -> Int = source().get()!!.getFirst().length()"},
                new String[] {"lost_nested_root", "AXL102", """
                        fn nested() -> Supplier<List<List<String?>?>?> = { -> ArrayList<List<String?>?>() }
                        fn value() -> Int = nested().get()!!.getFirst().size()
                        """},
                new String[] {"lost_root", "AXL102", "fn value() -> Int = source().get().size()"},
                new String[] {"nullable_reassignment", "AXL102", "fn value() -> Int { var values = source().get()!!; values = source().get(); return values.size() }"},
                new String[] {"invariant_alias", "AXL102", """
                        fn nonnull() -> Supplier<List<String>?> = { -> ArrayList<String>() }
                        fn value() -> Supplier<List<String?>> = { -> nonnull().get()!! }
                        """});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(src.resolve("Main.axl"), "package app\nimport java.util.List\nimport java.util.ArrayList\n"
                        + "import java.util.Objects\nimport java.util.function.Supplier\n"
                        + "fn source() -> Supplier<List<String?>?> = { -> ArrayList<String?>() }\n" + test[2]);
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && (d.code().id().equals(test[1])
                                    || nullAway && d.code().name().equals("JAVAC"))),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }


    @Test
    void methodReferencesKeepPlatformResultsFromJavaJar(@TempDir Path tmp) throws Exception {
        Path source = Files.createDirectories(tmp.resolve("library/foreign"));
        Path classes = Files.createDirectories(tmp.resolve("library-classes"));
        Path api = source.resolve("Foreign.java");
        Files.writeString(api, """
                package foreign;
                import java.util.List;
                import org.jspecify.annotations.NullMarked;
                public final class Foreign {
                    public static String text() { return null; }
                    public static List<String> items() { return java.util.Arrays.asList((String) null); }
                    public String read() { return null; }
                    public static int count() { return 1; }
                    @NullMarked public static final class Known {
                        public static String text() { return "known"; }
                        public static List<String> items() { return List.of("known"); }
                    }
                }
                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", classpath, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("foreign.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        List<String[]> cases = List.of(
                new String[] {"asserted_root", "ok", "fn value() -> Supplier<String> = { -> Foreign.text()!! }"},
                new String[] {"asserted_nested", "bad", "fn value() -> Supplier<List<String>> = { -> Foreign.items()!! }"},
                new String[] {"asserted_nullable_nested", "ok", "fn value() -> Supplier<List<String?>> = { -> Foreign.items()!! }"},
                new String[] {"generic_root", "bad", """
                        fn count<T>(callback: Supplier<List<T>>) -> Int = callback.get().size()
                        fn value() -> Int = count(Foreign::items)
                        """},
                new String[] {"generic_root_checked", "ok", """
                        fn count<T>(callback: Supplier<List<T>>) -> Int = callback.get().size()
                        fn value() -> Int = count({ -> Foreign.items()!! })
                        """},
                new String[] {"root", "bad", "fn value() -> Supplier<String> = Foreign::text"},
                new String[] {"nullable_root", "ok", "fn value() -> Supplier<String?> = Foreign::text"},
                new String[] {"nested", "bad", "fn value() -> Supplier<List<String>?> = Foreign::items"},
                new String[] {"nullable_nested", "ok", "fn value() -> Supplier<List<String?>?> = Foreign::items"},
                new String[] {"missing_root", "bad", "fn value() -> Supplier<List<String?>> = Foreign::items"},
                new String[] {"wildcard", "ok", "fn value() -> Supplier<List<*>?> = Foreign::items"},
                new String[] {"bound", "bad", "fn value(receiver: Foreign) -> Supplier<String> = receiver::read"},
                new String[] {"nullable_bound", "ok", "fn value(receiver: Foreign) -> Supplier<String?> = receiver::read"},
                new String[] {"unbound", "bad", "fn value() -> Function<Foreign, String> = Foreign::read"},
                new String[] {"nullable_unbound", "ok", "fn value() -> Function<Foreign, String?> = Foreign::read"},
                new String[] {"discarded", "ok", "fn value() -> Runnable = Foreign::text"},
                new String[] {"primitive", "ok", "fn value() -> IntSupplier = Foreign::count"},
                new String[] {"constructor", "ok", "fn value() -> Supplier<Foreign> = Foreign::new"},
                new String[] {"known_root", "ok", "fn value() -> Supplier<String> = Foreign.Known::text"},
                new String[] {"known_nested", "ok", "fn value() -> Supplier<List<String>> = Foreign.Known::items"},
                new String[] {"factory_nested", "bad", """
                        fn from<T>(callback: Supplier<List<T>?>) -> List<T> = callback.get()!!
                        fn value() -> Supplier<List<String>> = { -> from(Foreign::items) }
                        """},
                new String[] {"factory_nullable", "ok", """
                        fn from<T>(callback: Supplier<List<T>?>) -> List<T> = callback.get()!!
                        fn value() -> Supplier<List<String?>> = { -> from(Foreign::items) }
                        """});
        for (String[] test : cases) {
            for (boolean strict : test[1].equals("bad") && !test[0].equals("missing_root")
                    ? List.of(false, true) : List.of(true)) {
                for (boolean nullAway : List.of(false, true)) {
                    Path work = tmp.resolve(test[0] + "-" + strict + "-" + nullAway);
                    Path src = Files.createDirectories(work.resolve("src/app"));
                    Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Foreign\nimport java.util.List\n"
                            + "import java.util.function.Supplier\nimport java.util.function.Function\nimport java.util.function.IntSupplier\n" + test[2]);
                    AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                            .classpath(List.of(library)).strictNull(strict).nullChecks(nullAway).run();
                    if (strict && test[1].equals("bad")) {
                        assertFalse(result.success(), test[0]);
                        assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals("AXL104")),
                                test[0] + ": " + result.diagnostics());
                    } else {
                        assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                    }
                }
            }
        }
        for (String trust : List.of("foreign", "foreign.Foreign", "foreign.Foreign.text")) {
            Path work = tmp.resolve("trusted-" + trust);
            Path src = Files.createDirectories(work.resolve("src/app"));
            Files.writeString(src.resolve("Main.axl"), "package app\nimport foreign.Foreign\n"
                    + "fn value() -> java.util.function.Supplier<String> = Foreign::text\n");
            AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                    .classpath(List.of(library)).trust(List.of(trust)).run();
            assertTrue(result.success(), trust + ": " + result.diagnostics());
        }
    }


    @Test
    void methodReferencesKeepStructuralNullability(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"repeated_result_variable", "AXL102", """
                        fn value() -> Supplier<Function<String?, String>> = Function::identity
                        """},
                new String[] {"matching_repeated_result_variable", "ok", """
                        fn value() -> Supplier<Function<String?, String?>> = Function::identity
                        """},
                new String[] {"bounded_factory", "AXL102", """
                        fn singleton<T : Object>(value: T) -> List<T> = Collections.singletonList(value)
                        fn value() -> Function<String, List<String?>> = Main::singleton
                        """},
                new String[] {"bound_result", "AXL102", """
                        class Holder(val values: List<String>) { fn read() -> List<String> = values }
                        fn value(holder: Holder) -> Supplier<List<String?>> = holder::read
                        """},
                new String[] {"unbound_result", "AXL102", """
                        class Holder(val values: List<String>) { fn read() -> List<String> = values }
                        fn value() -> Function<Holder, List<String?>> = Holder::read
                        """},
                new String[] {"fixed_result", "AXL102", """
                        fn fixed() -> List<String> = ArrayList<String>()
                        fn value() -> Supplier<List<String?>> = Main::fixed
                        """},
                new String[] {"generic_result", "AXL102", """
                        fn identity<T>(values: List<T>) -> List<T> = values
                        fn value() -> Function<List<String>, List<String?>> = Main::identity
                        """},
                new String[] {"nullable_input", "AXL102", """
                        fn length(values: List<String>) -> Int = values.getFirst().length()
                        fn value() -> ToIntFunction<List<String?>> = Main::length
                        """},
                new String[] {"invariant_input", "AXL102", """
                        fn add(values: List<String?>) -> Int { values.add(null); return values.size() }
                        fn value() -> ToIntFunction<List<String>> = Main::add
                        """},
                new String[] {"generic_input", "ok", """
                        fn size<T>(values: List<T>) -> Int = values.size()
                        fn value() -> ToIntFunction<List<String?>> = Main::size
                        """},
                new String[] {"bounded_input", "AXL102", """
                        fn size<T : Object>(values: List<T>) -> Int = values.size()
                        fn value() -> ToIntFunction<List<String?>> = Main::size
                        """},
                new String[] {"nested_bound_input", "AXL102", """
                        fn size<T : List<String?>>(values: List<T>) -> Int = values.size()
                        fn value() -> ToIntFunction<List<List<String>>> = Main::size
                        """},
                new String[] {"matching_bound_input", "ok", """
                        fn size<T : List<String?>>(values: List<T>) -> Int = values.size()
                        fn value() -> ToIntFunction<List<List<String?>>> = Main::size
                        """},
                new String[] {"nullable_result", "ok", """
                        class Holder(val values: List<String?>) { fn read() -> List<String?> = values }
                        fn value(holder: Holder) -> Supplier<List<String?>?> = holder::read
                        """},
                new String[] {"lost_result", "AXL102", """
                        class Holder(val values: List<String?>) { fn read() -> List<String?> = values }
                        fn value(holder: Holder) -> Supplier<List<String>> = holder::read
                        """},
                new String[] {"wildcard_result", "ok", """
                        class Holder(val values: List<String>) { fn read() -> List<String> = values }
                        fn value(holder: Holder) -> Supplier<List<*>?> = holder::read
                        """},
                new String[] {"factory", "ok", """
                        fn value() -> Supplier<List<List<String?>>> = Collections::emptyList
                        """},
                new String[] {"scalar_factory", "ok", """
                        fn value() -> Function<String, List<String?>> = Collections::singletonList
                        """},
                new String[] {"nullable_scalar_factory", "ok", """
                        fn value() -> Function<String?, List<String?>> = Collections::singletonList
                        """},
                new String[] {"constructor", "ok", """
                        fn value() -> Supplier<List<String?>> = ArrayList::new
                        """},
                new String[] {"nullable_constructor", "ok", """
                        class Box<T>(val value: T)
                        fn value() -> Function<String?, Box<String?>> = Box::new
                        """},
                new String[] {"bounded_constructor", "AXL102", """
                        class Box<T : Object>(val value: T)
                        fn value() -> Function<String?, Box<String?>> = Box::new
                        """},
                new String[] {"root_identity", "ok", """
                        fn identity<T>(value: T) -> T = value
                        fn value() -> Function<String?, String?> = Main::identity
                        """},
                new String[] {"lost_root_identity", "AXL102", """
                        fn identity<T>(value: T) -> T = value
                        fn value() -> Function<String?, String> = Main::identity
                        """},
                new String[] {"polymorphic_identity", "ok", """
                        fn identity<T>(value: T) -> T = value
                        fn value<U>() -> Function<U, U> = Main::identity
                        """},
                new String[] {"factory_callback", "ok", """
                        fn from<T>(callback: Supplier<List<T>>) -> List<T> = callback.get()!!
                        fn value() -> Supplier<List<String?>> = { -> from(Collections::emptyList) }
                        """},
                new String[] {"matching_callback", "ok", """
                        fn from<T>(callback: Supplier<List<T>>) -> List<T> = callback.get()!!
                        class Holder(val values: List<String?>) { fn read() -> List<String?> = values }
                        fn value(holder: Holder) -> Supplier<List<String?>> = { -> from(holder::read) }
                        """},
                new String[] {"borrowed_callback", "AXL102", """
                        fn from<T>(callback: Supplier<List<T>>) -> List<T> = callback.get()!!
                        class Holder(val values: List<String>) { fn read() -> List<String> = values }
                        fn value(holder: Holder) -> Supplier<List<String?>> = { -> from(holder::read) }
                        """},
                new String[] {"varargs", "ok", """
                        fn size<T>(vararg values: T) -> Int = values.size()
                        fn value() -> ToIntFunction<String?> = Main::size
                        """},
                new String[] {"varargs_extra", "AXL102", """
                        fn size(vararg values: String) -> Int = values.size()
                        fn value() -> ToIntBiFunction<String, String?> = Main::size
                        """},
                new String[] {"varargs_nullable", "ok", """
                        fn size(vararg values: String?) -> Int = values.size()
                        fn value() -> ToIntBiFunction<String?, String?> = Main::size
                        """},
                new String[] {"receiver_binding", "AXL102", """
                        class Holder<T>(val values: List<T>) { fn read() -> List<T> = values }
                        fn value(holder: Holder<String>) -> Supplier<List<String?>> = holder::read
                        """},
                new String[] {"receiver_nullable_binding", "ok", """
                        class Holder<T>(val values: List<T>) { fn read() -> List<T> = values }
                        fn value(holder: Holder<String?>) -> Supplier<List<String?>> = holder::read
                        """});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path source = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(source.resolve("Main.axl"), "package app\nimport java.util.Collections\nimport java.util.List\nimport java.util.ArrayList\nimport java.util.function.Function\nimport java.util.function.Supplier\nimport java.util.function.ToIntFunction\nimport java.util.function.ToIntBiFunction\n" + test[2]);
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                // NullAway still rejects these nullable generic references before our checker runs.
                if (nullAway && List.of("nullable_constructor", "root_identity").contains(test[0])) {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().name().equals("JAVAC")),
                            test[0] + ": " + result.diagnostics());
                } else if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && (d.code().id().equals(test[1]) || nullAway && d.code().name().equals("JAVAC"))),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void genericCallbacksKeepContextInferenceForFreshResults(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"supplier", "ok", """
                        fn from<T>(callback: Supplier<List<T>>) -> List<T> = callback.get()!!
                        fn value() -> Supplier<List<String?>> = { -> from({ -> Collections.singletonList("text") }) }
                        """},
                new String[] {"supplier_alias", "AXL102", """
                        fn from<T>(callback: Supplier<List<T>>) -> List<T> = callback.get()!!
                        fn value(values: List<String>) -> Supplier<List<String?>> = { -> from({ -> values }) }
                        """},
                new String[] {"function", "ok", """
                        fn from<T>(callback: Function<String, List<T>>) -> List<T> = callback.apply("input")!!
                        fn value() -> Supplier<List<String?>> = { -> from({ _ -> Collections.singletonList("text") }) }
                        """},
                new String[] {"function_alias", "AXL102", """
                        fn from<T>(callback: Function<String, List<T>>) -> List<T> = callback.apply("input")!!
                        fn value(values: List<String>) -> Supplier<List<String?>> = { -> from({ _ -> values }) }
                        """},
                new String[] {"coupled", "ok", """
                        fn from<T>(callback: Function<List<T>, List<T>>, values: List<T>) -> List<T> = callback.apply(values)!!
                        fn value() -> Supplier<List<String?>> = { -> from({ values -> values }, Collections.singletonList("text")) }
                        """},
                new String[] {"coupled_alias", "AXL102", """
                        fn from<T>(callback: Function<List<T>, List<T>>, values: List<T>) -> List<T> = callback.apply(values)!!
                        fn value(values: List<String>) -> Supplier<List<String?>> = { -> from({ items -> items }, values) }
                        """},
                new String[] {"explicit_parameter", "AXL102", """
                        fn from<T>(callback: Function<List<T>, List<T>>, values: List<T>) -> List<T> = callback.apply(values)!!
                        fn value() -> Supplier<List<String?>> = { -> from({ values: List<String> -> values }, Collections.singletonList("text")) }
                        """},
                new String[] {"nullable_parameter", "ok", """
                        fn from<T>(callback: Function<List<T>, List<T>>, values: List<T>) -> List<T> = callback.apply(values)!!
                        fn value() -> Supplier<List<String?>> = { -> from({ values: List<String?> -> values }, Collections.singletonList("text")) }
                        """},
                new String[] {"stored_callback", "AXL102", """
                        fn from<T>(callback: Supplier<List<T>>) -> List<T> = callback.get()!!
                        fn value() -> Supplier<List<String?>> {
                            val callback: Supplier<List<String>> = { -> Collections.singletonList("text") }
                            return { -> from(callback) }
                        }
                        """},
                new String[] {"constructor", "ok", """
                        fn from<T>(callback: Supplier<List<T>>) -> List<T> = callback.get()!!
                        fn value() -> Supplier<List<String?>> = { -> from({ -> ArrayList() }) }
                        """},
                new String[] {"block", "ok", """
                        fn from<T>(callback: Supplier<List<T>>) -> List<T> = callback.get()!!
                        fn value() -> Supplier<List<String?>> = { -> from({ ->
                            val ignored = 1
                            return Collections.singletonList("text")
                        }) }
                        """},
                new String[] {"nested", "ok", """
                        fn from<T>(callback: Supplier<Supplier<List<T>>>) -> List<T> = callback.get()!!.get()!!
                        fn value() -> Supplier<List<String?>> = { -> from({ -> { -> Collections.singletonList("text") } }) }
                        """},
                new String[] {"conditional", "ok", """
                        fn from<T>(callback: Supplier<List<T>>) -> List<T> = callback.get()!!
                        fn value(first: Boolean) -> Supplier<List<String?>> = {
                            -> from(if (first) ({ -> Collections.singletonList("first") }) else ({ -> Collections.singletonList("last") }))
                        }
                        """},
                new String[] {"fixed_input", "AXL102", """
                        fn from<T>(callback: Function<List<String>, List<T>>, values: List<String>) -> List<T> = callback.apply(values)!!
                        fn value(values: List<String>) -> Supplier<List<String?>> = { -> from({ items -> items }, values) }
                        """},
                new String[] {"fixed_input_fresh", "ok", """
                        fn from<T>(callback: Function<List<String>, List<T>>, values: List<String>) -> List<T> = callback.apply(values)!!
                        fn value(values: List<String>) -> Supplier<List<String?>> = { -> from({ _ -> Collections.singletonList("text") }, values) }
                        """},
                new String[] {"receiver_input", "AXL102", """
                        class Factory<T>(val values: T) {
                            fn make<R>(callback: Function<T, R>) -> List<R> = Collections.singletonList(callback.apply(values)!!)
                        }
                        fn value(values: List<String>) -> Supplier<List<List<String?>>> {
                            val factory = Factory<List<String>>(values)
                            return { -> factory.make({ items -> items }) }
                        }
                        """},
                new String[] {"receiver_input_fresh", "ok", """
                        class Factory<T>(val values: T) {
                            fn make<R>(callback: Function<T, R>) -> List<R> = Collections.singletonList(callback.apply(values)!!)
                        }
                        fn value(values: List<String>) -> Supplier<List<List<String?>>> {
                            val factory = Factory<List<String>>(values)
                            return { -> factory.make({ _ -> Collections.singletonList("text") }) }
                        }
                        """},
                new String[] {"null_layout", "ok", """
                        fn empty<U, T : List<U>>(unused: U?) -> List<T> = Collections.emptyList()
                        fn value() -> Supplier<List<List<List<String?>>>> = { -> empty(null) }
                        """},
                new String[] {"fixed_null_layout", "AXL102", """
                        fn empty<U : List<String>, T : List<U>>(unused: U?) -> List<T> = Collections.emptyList()
                        fn value() -> Supplier<List<List<List<String?>>>> = { -> empty(null) }
                        """},
                new String[] {"typed_intermediate", "ok", """
                        fn from<T>(callback: Supplier<List<T>>) -> List<T> = callback.get()!!
                        fn value() -> Supplier<List<String?>> = { ->
                            val result: List<String?> = from({ -> Collections.singletonList("text") })
                            return result
                        }
                        """},
                new String[] {"empty_nested", "ok", """
                        fn value() -> Supplier<List<List<String?>>> = { -> Collections.emptyList() }
                        """},
                new String[] {"bounded_empty", "AXL102", """
                        fn empty<T : List<String>>() -> List<T> = Collections.emptyList()
                        fn value() -> Supplier<List<List<String?>>> = { -> empty() }
                        """},
                new String[] {"bounded_nullable_empty", "ok", """
                        fn empty<T : List<String?>>() -> List<T> = Collections.emptyList()
                        fn value() -> Supplier<List<List<String?>>> = { -> empty() }
                        """},
                new String[] {"bounded_permuted", "ok", """
                        class Flipped<A, B>() : HashMap<B, A>()
                        fn empty<T : Map<Int, String?>>() -> List<T> = Collections.emptyList()
                        fn value() -> Supplier<List<Flipped<String?, Int>>> = { -> empty() }
                        """},
                new String[] {"bounded_permuted_alias", "AXL102", """
                        class Flipped<A, B>() : HashMap<B, A>()
                        fn empty<T : Map<Int, String>>() -> List<T> = Collections.emptyList()
                        fn value() -> Supplier<List<Flipped<String?, Int>>> = { -> empty() }
                        """},
                new String[] {"nonnull_constructor", "AXL102", """
                        class Box<T : Object>()
                        fn value() -> Supplier<Box<String?>> = { -> Box() }
                        """},
                new String[] {"nonnull_nested_constructor", "ok", """
                        class Box<T : Object>()
                        fn value() -> Supplier<Box<List<String?>>> = { -> Box() }
                        """});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path source = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(source.resolve("Main.axl"), "package app\nimport java.util.Collections\nimport java.util.List\nimport java.util.ArrayList\nimport java.util.Map\nimport java.util.HashMap\nimport java.util.function.Function\nimport java.util.function.Supplier\n" + test[2]);
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void lambdaArgumentsKeepAnnotationsFromJavaJar(@TempDir Path tmp) throws Exception {
        Path source = Files.createDirectories(tmp.resolve("library/app"));
        Path classes = Files.createDirectories(tmp.resolve("library-classes"));
        Path api = source.resolve("CallbackApi.java");
        Files.writeString(api, """
                package app;
                import java.util.List;
                import java.util.function.Function;
                import java.util.function.Supplier;
                import java.util.function.ToIntFunction;
                import org.jspecify.annotations.NullMarked;
                import org.jspecify.annotations.NonNull;
                import org.jspecify.annotations.Nullable;
                @NullMarked public final class CallbackApi {
                    public CallbackApi(Function<Exception, @Nullable List<@Nullable String>> callback) { }
                    public int size() { return 1; }
                    public static <T extends List<@Nullable String>> T list() { throw new UnsupportedOperationException(); }
                    public static int nonnull(Supplier<List<String>> callback) { return 1; }
                    public static class Factory<T extends List<@Nullable String>> { }
                    public static int factory(Supplier<Factory<List<@Nullable String>>> callback) { return 1; }
                    public static <T extends @Nullable Object> List<@NonNull T> clean(T value) { return List.of(java.util.Objects.requireNonNull(value)); }
                    public static Function<List<String>, String> strictReader() { return values -> values.getFirst(); }
                    public static Function<List<@Nullable String>, String> nullableReader() { return values -> "nullable"; }
                    public static List<String> fixed() { return List.of("text"); }
                    public static List<@Nullable String> nullable() { return new java.util.ArrayList<>(); }
                    public static int accepting(List<@Nullable String> values) { values.add(null); return values.size(); }
                    public static int rejecting(List<String> values) { return values.getFirst().length(); }
                    public static <T extends @Nullable Object, R extends @Nullable Object> int hinted(Supplier<R> callback, T value, R hint) { return 1; }
                    public static int supply(Supplier<List<@Nullable String>> callback) { return callback.get().size(); }
                    public static int input(ToIntFunction<List<@Nullable String>> callback) { return callback.applyAsInt(nullable()); }
                    public static int take(Function<Exception, @Nullable List<@Nullable String>> callback) { return 1; }
                    public static int covariant(Function<? super Exception, ? extends @Nullable List<@Nullable String>> callback) { return 1; }
                    public static class Outer {
                        public class Inner<T extends @Nullable Object> { }
                    }
                    public static int nested(Function<Exception, Outer.@Nullable Inner<@Nullable String>> callback) { return 1; }
                    @SafeVarargs public static int many(Function<Exception, @Nullable List<@Nullable String>>... callbacks) { return 1; }
                    public static <T extends @Nullable Object> int generic(Function<Exception, List<T>> callback) { return 1; }
                }
                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", classpath, "-d", classes.toString(), api.toString()));
        Path library = tmp.resolve("callbacks.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library))) {
            try (var files = Files.walk(classes)) {
                for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                    jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                    Files.copy(file, jar);
                    jar.closeEntry();
                }
            }
        }
        List<String[]> cases = List.of(
                new String[] {"conditional_input_factory_nullable", "ok", "input(if (true) CallbackApi.nullableReader() else CallbackApi.nullableReader())"},
                new String[] {"conditional_input_factory_mixed", "AXL102", "input(if (true) CallbackApi.nullableReader() else CallbackApi.strictReader())"},
                new String[] {"conditional_input_factory_reversed", "AXL102", "input(if (true) CallbackApi.strictReader() else CallbackApi.nullableReader())"},
                new String[] {"conditional_binary_nullable", "ok", "source(if (true) ({ -> CallbackApi.nullable() }) else ({ -> CallbackApi.nullable() })).size()"},
                new String[] {"conditional_binary_bound", "ok", "CallbackApi.supply(if (true) ({ -> CallbackApi.list() }) else ({ -> CallbackApi.list() }))"},
                new String[] {"conditional_binary_mixed", "AXL102", "source(if (true) ({ -> CallbackApi.nullable() }) else ({ -> CallbackApi.fixed() })).size()"},
                new String[] {"conditional_binary_clean_null", "AXL102", "source(if (true) ({ -> CallbackApi.nullable() }) else ({ -> CallbackApi.clean(null) })).size()"},
                new String[] {"conditional_binary_clean", "AXL102", "source(if (true) ({ -> CallbackApi.nullable() }) else ({ -> CallbackApi.clean(\"text\") })).size()"},
                new String[] {"conditional_binary_nonnull", "ok", "source(if (true) ({ -> CallbackApi.clean(\"text\") }) else ({ -> CallbackApi.clean(\"text\") })).size()"},
                new String[] {"partial_bound_nullable_alias", "ok", "CallbackApi.hinted({ -> CallbackApi.list() }, 1, values)"},
                new String[] {"partial_clean", "ok", "CallbackApi.hinted({ -> CallbackApi.clean(null) }, 1, values)"},
                new String[] {"partial_nullable_to_nonnull", "AXL102", "CallbackApi.hinted({ -> CallbackApi.nullable() }, 1, values)"},
                new String[] {"reference_bound_nullable", "ok", "CallbackApi.supply(CallbackApi::list)"},
                new String[] {"reference_bound_nonnull", "AXL102", "CallbackApi.nonnull(CallbackApi::list)"},
                new String[] {"reference_class_bound", "ok", "CallbackApi.factory(Factory::new)"},
                new String[] {"partial_nullable_alias", "ok", "CallbackApi.hinted({ -> CallbackApi.nullable() }, 1, values)"},
                new String[] {"reference_partial_nullable_alias", "AXL102", "CallbackApi.hinted(CallbackApi::fixed, 1, values)"},
                new String[] {"reference_fixed", "AXL102", "CallbackApi.supply(CallbackApi::fixed)"},
                new String[] {"reference_nullable", "ok", "CallbackApi.supply(CallbackApi::nullable)"},
                new String[] {"reference_factory", "ok", "CallbackApi.supply(Collections::emptyList)"},
                new String[] {"reference_factory_lambda", "ok", "CallbackApi.supply({ -> Collections.emptyList() })"},
                new String[] {"reference_rejecting", "AXL102", "CallbackApi.input(CallbackApi::rejecting)"},
                new String[] {"reference_accepting", "ok", "CallbackApi.input(CallbackApi::accepting)"},
                new String[] {"constructor_alias", "AXL102", "CallbackApi({ _ -> values }).size()"},
                new String[] {"constructor_fresh", "ok", "CallbackApi({ _ -> Collections.singletonList(\"text\") }).size()"},
                new String[] {"nested_alias", "AXL102", "CallbackApi.nested({ _ -> values })"},
                new String[] {"covariant_alias", "AXL102", "CallbackApi.covariant({ _ -> values })"},
                new String[] {"covariant_nullable_alias", "ok", "CallbackApi.covariant({ _ -> values })"},
                new String[] {"covariant_literal", "ok", "CallbackApi.covariant({ _ -> null })"},
                new String[] {"nullable_alias", "ok", "CallbackApi.take({ _ -> values })"},
                new String[] {"literal", "ok", "CallbackApi.take({ _ -> null })"},
                new String[] {"alias", "AXL102", "CallbackApi.take({ _ -> values })"},
                new String[] {"fresh", "ok", "CallbackApi.take({ _ -> Collections.singletonList(\"text\") })"},
                new String[] {"vararg_alias", "AXL102", "CallbackApi.many(({ _ -> values }))"},
                new String[] {"generic", "ok", "CallbackApi.generic({ _ -> Collections.singletonList(null) })"});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path src = Files.createDirectories(work.resolve("src/app"));
                String valueType = test[0].equals("nested_alias") ? "CallbackApi.Outer.Inner<String>"
                        : "List<" + (test[0].contains("nullable_alias") ? "String?" : "String") + ">";
                Files.writeString(src.resolve("Main.axl"), "package app\nimport app.CallbackApi.Factory\nimport java.util.List\nimport java.util.Collections\n"
                        + "fn input<T, R>(callback: java.util.function.Function<T, R>) -> Int = 1\n"
                        + "fn source<T>(callback: java.util.function.Supplier<T>) -> T = callback.get()\n"
                        + "fn value(values: " + valueType + ") -> Int = " + test[2] + "\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(List.of(library)).nullChecks(nullAway).run();
                // NullAway does not infer this JDK factory reference's nullable output at a binary API call.
                if (nullAway && test[0].equals("reference_factory")) {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().name().equals("JAVAC")),
                            test[0] + ": " + result.diagnostics());
                } else if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && (d.code().id().equals(test[1]) || nullAway && test[0].startsWith("reference_") && d.code().name().equals("JAVAC"))),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void lambdaResultsKeepInvariantContainerArguments(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"returned_alias", "AXL102", """
                        fn value(values: List<String>) -> Function<Exception, List<String?>?> = { _ -> values }
                        """},
                new String[] {"local_alias", "AXL102", """
                        fn value(values: List<String>) -> Int {
                            val callback: Function<Exception, List<String?>?> = { _ -> values }
                            return 1
                        }
                        """},
                new String[] {"block_alias", "AXL102", """
                        fn value(values: List<String>) -> Function<Exception, List<String?>?> {
                            return { _ -> return values }
                        }
                        """},
                new String[] {"nullable_alias", "AXL102", """
                        fn value(values: List<String>?) -> Function<Exception, List<String?>?> = { _ -> values }
                        """},
                new String[] {"fixed_call", "AXL102", """
                        fn fixed(values: List<String>) -> List<String> = values
                        fn value(values: List<String>) -> Function<Exception, List<String?>?> = { _ -> fixed(values) }
                        """},
                new String[] {"identity", "AXL102", """
                        fn identity<T>(value: T) -> T = value
                        fn value(values: List<String>) -> Function<Exception, List<String?>?> = { _ -> identity(values) }
                        """},
                new String[] {"list_identity", "AXL102", """
                        fn identity<T>(value: List<T>) -> List<T> = value
                        fn value(values: List<String>) -> Function<Exception, List<String?>?> = { _ -> identity(values) }
                        """},
                new String[] {"nested_alias", "AXL102", """
                        fn value(values: List<String>) -> Function<Exception, List<List<String?>>?> = { _ -> Collections.singletonList(values) }
                        """},
                new String[] {"conditional_alias", "AXL102", """
                        fn value(values: List<String>, text: String?, first: Boolean) -> Function<Exception, List<String?>?> = {
                            _ -> if (first) values else Collections.singletonList(text)
                        }
                        """},
                new String[] {"explicit_constructor", "AXL102", """
                        fn value() -> Function<Exception, List<String?>?> = { _ -> ArrayList<String>() }
                        """},
                new String[] {"assigned_alias", "AXL102", """
                        fn value(values: List<String>) -> Int {
                            var callback: Function<Exception, List<String?>?> = { _ -> null }
                            callback = { _ -> values }
                            return 1
                        }
                        """},
                new String[] {"argument_alias", "AXL102", """
                        fn take(callback: Function<Exception, List<String?>?>) -> Int = 1
                        fn value(values: List<String>) -> Int = take({ _ -> values })
                        """},
                new String[] {"fixed_subtype", "AXL102", """
                        class Flipped<A, B>() : java.util.HashMap<B, A>()
                        fn value(values: Flipped<String, Int>) -> Function<Exception, java.util.Map<Int, String?>?> = { _ -> values }
                        """},
                new String[] {"fresh_subtype", "ok", """
                        class Flipped<A, B>() : java.util.HashMap<B, A>()
                        fn fresh<A, B>(value: A, key: B) -> Flipped<A, B> {
                            val values = Flipped<A, B>()
                            values.put(key, value)
                            return values
                        }
                        fn value() -> Function<Exception, java.util.Map<Int, String?>?> = { _ -> fresh("text", 1) }
                        """},
                new String[] {"single_vararg", "ok", """
                        fn value() -> Function<Exception, List<String?>?> = { _ -> Arrays.asList("a") }
                        """},
                new String[] {"conditional_fresh_identity", "ok", """
                        fn identity<T>(value: T) -> T = value
                        fn value(first: Boolean) -> Function<Exception, List<String?>?> = {
                            _ -> identity(if (first) null else Collections.singletonList("text"))
                        }
                        """},
                new String[] {"generic_callback_inference", "ok", """
                        fn take<T>(callback: Function<Exception, List<T>>) -> Int = 1
                        fn value() -> Int = take({ _ -> Collections.singletonList(null) })
                        """},
                new String[] {"bounded_alias", "AXL102", """
                        fn value<R : List<String>>(values: R) -> Function<Exception, List<String?>?> = { _ -> values }
                        """},
                new String[] {"bounded_same_alias", "ok", """
                        fn value<R : List<String?>>(values: R) -> Function<Exception, List<String?>?> = { _ -> values }
                        """},
                new String[] {"property_alias", "AXL102", """
                        data class Holder(val values: List<String>)
                        fn value(holder: Holder) -> Function<Exception, List<String?>?> = { _ -> holder.values }
                        """},
                new String[] {"parenthesized_argument", "AXL102", """
                        fn take(callback: Function<Exception, List<String?>?>) -> Int = 1
                        fn value(values: List<String>) -> Int = take(({ _ -> values }))
                        """},
                new String[] {"conditional_argument", "AXL102", """
                        fn take(callback: Function<Exception, List<String?>?>) -> Int = 1
                        fn value(values: List<String>, first: Boolean) -> Int = take(if (first) ({ _ -> values }) else ({ _ -> null }))
                        """},
                new String[] {"vararg_argument", "AXL102", """
                        fn take(vararg callbacks: Function<Exception, List<String?>?>) -> Int = 1
                        fn value(values: List<String>) -> Int = take({ _ -> values })
                        """},
                new String[] {"conditional_fresh_argument", "ok", """
                        fn take(callback: Function<Exception, List<String?>?>) -> Int = 1
                        fn value(first: Boolean) -> Int = take(if (first) ({ _ -> Collections.singletonList("text") }) else ({ _ -> null }))
                        """},
                new String[] {"constructor_argument", "AXL102", """
                        data class Holder(val callback: Function<Exception, List<String?>?>)
                        fn value(values: List<String>) -> Holder = Holder({ _ -> values })
                        """},
                new String[] {"fresh_constructor_argument", "ok", """
                        data class Holder(val callback: Function<Exception, List<String?>?>)
                        fn value() -> Holder = Holder({ _ -> Collections.singletonList("text") })
                        """},
                new String[] {"same_alias", "ok", """
                        fn value(values: List<String?>) -> Function<Exception, List<String?>?> = { _ -> values }
                        """},
                new String[] {"wildcard", "ok", """
                        fn value(values: List<String>) -> Function<Exception, List<*>?> = { _ -> values }
                        """},
                new String[] {"fresh_factory", "ok", """
                        fn value() -> Function<Exception, List<String?>?> = { _ -> Collections.singletonList("text") }
                        """},
                new String[] {"fresh_constructor", "ok", """
                        fn value() -> Function<Exception, List<String?>?> = { _ -> ArrayList() }
                        """},
                new String[] {"fresh_explicit_constructor", "ok", """
                        fn value() -> Function<Exception, List<String?>?> = { _ -> ArrayList<String?>() }
                        """},
                new String[] {"fresh_nested_factory", "ok", """
                        fn value() -> Function<Exception, List<List<String?>>?> = { _ -> Collections.singletonList(Collections.singletonList("text")) }
                        """},
                new String[] {"fresh_identity", "ok", """
                        fn identity<T>(value: T) -> T = value
                        fn value() -> Function<Exception, List<String?>?> = { _ -> identity(Collections.singletonList("text")) }
                        """},
                new String[] {"fresh_list_identity", "ok", """
                        fn identity<T>(value: List<T>) -> List<T> = value
                        fn value() -> Function<Exception, List<String?>?> = { _ -> identity(Collections.singletonList("text")) }
                        """},
                new String[] {"varargs_factory", "ok", """
                        fn value() -> Function<Exception, List<String?>?> = { _ -> Arrays.asList("a", "b") }
                        """},
                new String[] {"copy_factory", "ok", """
                        fn value(values: List<String>) -> Function<Exception, List<String?>?> = { _ -> ArrayList(values) }
                        """},
                new String[] {"literal", "ok", """
                        fn value() -> Function<Exception, List<String?>?> = { _ -> null }
                        """},
                new String[] {"nested_callback", "ok", """
                        fn value(values: List<String?>) -> Function<Exception, Function<Exception, List<String?>?>> = { _ -> { _ -> values } }
                        """},
                new String[] {"unsafe_nested_callback", "AXL102", """
                        fn value(values: List<String>) -> Function<Exception, Function<Exception, List<String?>?>> = { _ -> { _ -> values } }
                        """});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path source = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(source.resolve("Main.axl"), "package app\nimport java.util.Collections\nimport java.util.List\nimport java.util.ArrayList\nimport java.util.Arrays\nimport java.util.function.Function\n" + test[2]);
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void liftedAttemptUsesNullableErrorContext(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"scalar", "ok", """
                        fn value(text: String?, digits: String) -> Result<Int, String?> {
                            val number = try attempt Integer.parseInt(digits) else text
                            return Ok(number)
                        }
                        """},
                new String[] {"literal", "ok", """
                        fn value(digits: String) -> Result<Int, String?> {
                            val number = try attempt Integer.parseInt(digits) else null
                            return Ok(number)
                        }
                        """},
                new String[] {"number", "ok", """
                        fn value(error: Int?, digits: String) -> Result<Int, Int?> {
                            val number = try attempt Integer.parseInt(digits) else error
                            return Ok(number)
                        }
                        """},
                new String[] {"typed_exception", "ok", """
                        fn value(text: String?, path: java.nio.file.Path) -> Result<String, String?> {
                            val content = try attempt java.nio.file.Files.readString(path) else e: java.io.IOException -> text
                            return Ok(content)
                        }
                        """},
                new String[] {"nested", "ok", """
                        fn value(text: String?, digits: String) -> Result<Int, List<String?>?> {
                            val number = try attempt Integer.parseInt(digits) else Collections.singletonList(text)
                            return Ok(number)
                        }
                        """},
                new String[] {"nullable_container", "ok", """
                        fn value(errors: List<String?>?, digits: String) -> Result<Int, List<String?>?> {
                            val number = try (attempt Integer.parseInt(digits) else errors)
                            return Ok(number)
                        }
                        """},
                new String[] {"generic", "ok", """
                        fn value<E>(error: E?, digits: String) -> Result<Int, E?> {
                            val number = try attempt Integer.parseInt(digits) else error
                            return Ok(number)
                        }
                        """},
                new String[] {"nullable_success", "ok", """
                        fn value(text: String?, digits: String) -> Result<List<String?>?, String?> {
                            val number = try attempt Integer.parseInt(digits) else text
                            return Ok(null)
                        }
                        """},
                new String[] {"throwing", "ok", """
                        fn parsed(digits: String) -> Result<Int, String?> = Ok(Integer.parseInt(digits))
                        fn value(digits: String) -> Result<Int, String?> {
                            val number = try attempt parsed(digits) else e -> throw IllegalStateException(e)
                            return Ok(number)
                        }
                        """},
                new String[] {"lambda_scope", "ok", """
                        fn value(digits: String) -> Result<Int, String?> {
                            val parser: java.util.function.Function<String, Result<Int, Int>> = { part: String ->
                                val number = try attempt Integer.parseInt(part) else 42
                                return Ok(number)
                            }
                            val checked = parser.apply("1")
                            if (checked is Err) { return Err("inner failure") }
                            val number = try attempt Integer.parseInt(digits) else null
                            return Ok(number)
                        }
                        """},
                new String[] {"unsafe_scalar", "AXL102", """
                        fn value(text: String?, digits: String) -> Result<Int, String> {
                            val number = try attempt Integer.parseInt(digits) else text
                            return Ok(number)
                        }
                        """},
                new String[] {"unsafe_nested", "AXL102", """
                        fn value(text: String?, digits: String) -> Result<Int, List<String>?> {
                            val number = try attempt Integer.parseInt(digits) else Collections.singletonList(text)
                            return Ok(number)
                        }
                        """},
                new String[] {"unsafe_invariant", "AXL102", """
                        fn value(errors: List<String>, digits: String) -> Result<Int, List<String?>?> {
                            val number = try attempt Integer.parseInt(digits) else errors
                            return Ok(number)
                        }
                        """});
        for (String[] test : cases) {
            for (boolean nullAway : test[1].equals("ok") ? List.of(false, true) : List.of(true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path source = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(source.resolve("Main.axl"), "package app\nimport java.util.Collections\nimport java.util.List\n" + test[2]);
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void tryChecksNestedNullableErrorsBeforePropagation(@TempDir Path tmp) throws Exception {
        Path library = Files.createDirectories(tmp.resolve("library/app"));
        Path libraryClasses = Files.createDirectories(tmp.resolve("library-classes"));
        Path foreign = library.resolve("Foreign.java");
        Files.writeString(foreign, """
                package app;
                public final class Foreign {
                    public static axl.lang.Result<Integer, java.util.List<String>> result() {
                        return new axl.lang.Err<>(java.util.Collections.singletonList(null));
                    }
                }
                """);
        String libraryClasspath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-classpath", libraryClasspath, "-d", libraryClasses.toString(), foreign.toString()));
        Path libraryJar = tmp.resolve("foreign.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(libraryJar))) {
            jar.putNextEntry(new JarEntry("app/Foreign.class"));
            Files.copy(libraryClasses.resolve("app/Foreign.class"), jar);
            jar.closeEntry();
        }
        List<String[]> cases = List.of(
                new String[] {"list", "ok", """
                        fn value(text: String?, digits: String) -> Result<Int, List<String?>> {
                            val number = try attempt Integer.parseInt(digits) else Collections.singletonList(text)
                            return Ok(number)
                        }
                        """},
                new String[] {"unsafe_list", "AXL102", """
                        fn value(text: String?, digits: String) -> Result<Int, List<String>> {
                            val number = try attempt Integer.parseInt(digits) else Collections.singletonList(text)
                            return Ok(number)
                        }
                        """},
                new String[] {"nullable_success", "ok", """
                        fn value(text: String?, digits: String) -> Result<List<String?>?, Map<String, List<String?>>> {
                            val number = try attempt Integer.parseInt(digits) else Map.of("k", Collections.singletonList(text))
                            return Ok(null)
                        }
                        """},
                new String[] {"unsafe_nullable_success", "AXL102", """
                        fn value(text: String?, digits: String) -> Result<List<String?>?, Map<String, List<String>>> {
                            val number = try attempt Integer.parseInt(digits) else Map.of("k", Collections.singletonList(text))
                            return Ok(null)
                        }
                        """},
                new String[] {"star_error", "ok", """
                        fn value(text: String?, digits: String) -> Result<Int, List<*>> {
                            val number = try attempt Integer.parseInt(digits) else Collections.singletonList(text)
                            return Ok(number)
                        }
                        """},
                new String[] {"star_value", "ok", """
                        fn value(text: String?) -> Result<Int, String> {
                            val values: List<*> = try attempt Collections.singletonList(text) else "failed"
                            return Ok(values.size())
                        }
                        """},
                new String[] {"permuted", "ok", """
                        class Flipped<A, B>() : HashMap<B, A>()
                        fn value(digits: String) -> Result<Int, Map<Int, String?>> {
                            val number = try attempt Integer.parseInt(digits) else Flipped<String?, Int>()
                            return Ok(number)
                        }
                        """},
                new String[] {"unsafe_permuted", "AXL102", """
                        class Flipped<A, B>() : HashMap<B, A>()
                        fn value(digits: String) -> Result<Int, Map<Int, String?>> {
                            val number = try attempt Integer.parseInt(digits) else Flipped<String, Int?>()
                            return Ok(number)
                        }
                        """},
                new String[] {"typed_nullable_error", "ok", """
                        fn value(text: String?, digits: String) -> Result<List<String?>?, String?> {
                            val outcome: Result<Int, String?> = attempt Integer.parseInt(digits) else text
                            val number = try outcome
                            return Ok(null)
                        }
                        """},
                new String[] {"typed_unsafe_error", "AXL102", """
                        fn value(text: String?, digits: String) -> Result<Int, String> {
                            val outcome: Result<Int, String?> = attempt Integer.parseInt(digits) else text
                            val number = try outcome
                            return Ok(number)
                        }
                        """},
                new String[] {"bounded_result", "ok", """
                        fn value<R : Result<Int, List<String?>>>(outcome: R) -> Result<Int, List<String?>> {
                            val number = try outcome
                            return Ok(number)
                        }
                        """},
                new String[] {"unsafe_bounded_result", "AXL102", """
                        fn value<R : Result<Int, List<String?>>>(outcome: R) -> Result<Int, List<String>> {
                            val number = try outcome
                            return Ok(number)
                        }
                        """},
                new String[] {"bounded_error", "ok", """
                        fn value<E : List<String?>>(outcome: Result<Int, E>) -> Result<Int, List<String?>> {
                            val number = try outcome
                            return Ok(number)
                        }
                        """},
                new String[] {"unsafe_bounded_error", "AXL102", """
                        fn value<E : List<String?>>(outcome: Result<Int, E>) -> Result<Int, List<String>> {
                            val number = try outcome
                            return Ok(number)
                        }
                        """},
                new String[] {"identity", "ok", """
                        fn value<T, E>(outcome: Result<T, E>) -> Result<T, E> {
                            val number = try outcome
                            return Ok(number)
                        }
                        """},
                new String[] {"star_mixed", "ok", """
                        fn value(text: String?) -> Result<Int, String> {
                            val values: Map<String?, *> = try attempt Collections.singletonMap(text, "value") else "failed"
                            return Ok(values.size())
                        }
                        """},
                new String[] {"java_star_error", "ok", """
                        fn value() -> Result<Int?, List<*>?> {
                            val number = try Foreign.result()!!
                            return Ok(number)
                        }
                        """},
                new String[] {"java_unknown_error", "AXL104", """
                        fn value() -> Result<Int?, List<String>?> {
                            val number = try Foreign.result()!!
                            return Ok(number)
                        }
                        """},
                new String[] {"identity_subtype", "ok", """
                        fn value<T, E, F : E>(outcome: Result<T, F>) -> Result<T, E> {
                            val number = try outcome
                            return Ok(number)
                        }
                        """},
                new String[] {"unsafe_nullable_bound", "AXL102", """
                        fn value<T, E, F : E?>(outcome: Result<T, F>) -> Result<T, E> {
                            val number = try outcome
                            return Ok(number)
                        }
                        """},
                new String[] {"invariant_error", "AXL102", """
                        fn value(outcome: Result<Int, List<String>>) -> Result<Int, List<String?>> {
                            val number = try outcome
                            return Ok(number)
                        }
                        """},
                new String[] {"java_nullable_error", "ok", """
                        fn value() -> Result<Int?, List<String?>?> {
                            val number = try Foreign.result()!!
                            return Ok(number)
                        }
                        """},
                new String[] {"direct_ok", "AXL102", """
                        fn value(text: String?) -> Result<List<String>, String> = Ok(Collections.singletonList(text))
                        """},
                new String[] {"direct_err", "AXL102", """
                        fn value(text: String?) -> Result<Int, List<String>> = Err(Collections.singletonList(text))
                        """});
        for (String[] test : cases) {
            // Explicit nullable assignments and constructors retain NullAway's existing checks.
            List<Boolean> modes = List.of("unsafe_permuted", "typed_unsafe_error", "unsafe_bounded_result", "unsafe_bounded_error", "unsafe_nullable_bound", "invariant_error", "direct_ok", "direct_err").contains(test[0])
                    ? List.of(true) : List.of(false, true);
            for (boolean nullAway : modes) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path source = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(source.resolve("Main.axl"), "package app\nimport java.util.Collections\nimport java.util.List\nimport java.util.Map\nimport java.util.HashMap\n" + test[2]);
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .classpath(test[0].startsWith("java_") ? List.of(libraryJar) : List.of())
                        .nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void resultPayloadsKeepNestedNullableArgumentsAfterInference(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"list", "ok", """
                        import java.util.Collections
                        import java.util.List
                        fn value(text: String?) -> Result<Int, String> {
                            val values: List<String?> = try attempt Collections.singletonList(text) else "failed"
                            return Ok(values.get(0)?.length() ?: 0)
                        }
                        """},
                new String[] {"http", "ok", """
                        import java.net.http.HttpClient
                        import java.net.http.HttpRequest
                        import java.net.http.HttpResponse
                        fn value(client: HttpClient, request: HttpRequest) -> Result<Int, String> {
                            val handler: HttpResponse.BodyHandler<String?> = HttpResponse.BodyHandlers.replacing(null)
                            val response: HttpResponse<String?> = try attempt client.send(request, handler) else "failed"
                            return Ok(response.body()?.length() ?: 0)
                        }
                        """},
                new String[] {"nested", "ok", """
                        import java.util.Collections
                        import java.util.List
                        import java.util.Map
                        fn value(text: String?) -> Result<Int, String> {
                            val values: Map<String, List<String?>> = try attempt Map.of("k", Collections.singletonList(text)) else "failed"
                            return Ok(values.size())
                        }
                        """},
                new String[] {"errors", "ok", """
                        import java.util.Collections
                        import java.util.List
                        fn value(text: String?, digits: String) -> Int {
                            val outcome = attempt Integer.parseInt(digits) else Collections.singletonList(text)
                            if (outcome is Ok) { return 0 }
                            val errors: List<String?> = outcome.error
                            return errors.get(0)?.length() ?: 0
                        }
                        """},
                new String[] {"unsafe_list", "AXL102", """
                        import java.util.Collections
                        import java.util.List
                        fn value(text: String?) -> Result<Int, String> {
                            val values: List<String> = try attempt Collections.singletonList(text) else "failed"
                            return Ok(values.get(0).length())
                        }
                        """},
                new String[] {"unsafe_http", "AXL102", """
                        import java.net.http.HttpClient
                        import java.net.http.HttpRequest
                        import java.net.http.HttpResponse
                        fn value(client: HttpClient, request: HttpRequest) -> Result<Int, String> {
                            val handler: HttpResponse.BodyHandler<String?> = HttpResponse.BodyHandlers.replacing(null)
                            val response: HttpResponse<String> = try attempt client.send(request, handler) else "failed"
                            return Ok(response.body().length())
                        }
                        """},
                new String[] {"unsafe_nested", "AXL102", """
                        import java.util.Collections
                        import java.util.List
                        import java.util.Map
                        fn value(text: String?) -> Result<Int, String> {
                            val values: Map<String, List<String>> = try attempt Map.of("k", Collections.singletonList(text)) else "failed"
                            return Ok(values.size())
                        }
                        """},
                new String[] {"unsafe_errors", "AXL102", """
                        import java.util.Collections
                        import java.util.List
                        fn value(text: String?, digits: String) -> Int {
                            val outcome = attempt Integer.parseInt(digits) else Collections.singletonList(text)
                            if (outcome is Ok) { return 0 }
                            val errors: List<String> = outcome.error
                            return errors.get(0).length()
                        }
                        """},
                new String[] {"invariant", "AXL102", """
                        import java.util.Collections
                        import java.util.List
                        fn value() -> Result<Int, String> {
                            val values: List<String?> = try attempt Collections.singletonList("text") else "failed"
                            return Ok(values.size())
                        }
                        """});
        for (String[] test : cases) {
            // NullAway enforces invariant additions of `?`; the own checker still follows inferred nullable payloads.
            List<Boolean> modes = test[0].equals("invariant") ? List.of(true) : List.of(false, true);
            for (boolean nullAway : modes) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path source = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(source.resolve("Main.axl"), "package app\n" + test[2]);
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void zipContractsKeepNullableLookupsAndGenericElementsChecked(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"entries", "ok", """
                        fn count(zip: java.util.zip.ZipFile) -> Int {
                            val entries = zip.entries()
                            var size = 0
                            while (entries.hasMoreElements()) { size += entries.nextElement().getName().length() }
                            return size
                        }
                        fn direct(zip: java.util.zip.ZipFile) -> String = zip.entries().nextElement().getName()
                        fn named(entry: java.util.zip.ZipEntry) -> String = entry.getName()
                        """},
                new String[] {"lookup", "AXL102", """
                        fn value(zip: java.util.zip.ZipFile) -> String = zip.getEntry("missing").getName()
                        """},
                new String[] {"stream", "AXL104", """
                        @Throws(java.io.IOException.class)
                        fn value(zip: java.util.zip.ZipFile, entry: java.util.zip.ZipEntry) -> Int = zip.getInputStream(entry).read()
                        """},
                new String[] {"comment", "AXL104", """
                        fn value(entry: java.util.zip.ZipEntry) -> Int = entry.getComment().length()
                        """},
                new String[] {"ordinary_enumeration", "AXL104", """
                        fn value(entries: java.util.Enumeration<*>) -> String = entries.nextElement().toString()
                        """});
        for (String[] test : cases) {
            for (boolean nullAway : List.of(false, true)) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path source = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(source.resolve("Main.axl"), "package app\n" + test[2]);
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void booleanResultGuardsPreserveNullnessAndStability(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"nullable_value", "AXL102", """
                        fn value(a: Result<Int, String>?) -> Int {
                            if (a is Err) { return 0 }
                            return a.value
                        }
                        """},
                new String[] {"nullable_error", "AXL102", """
                        fn value(a: Result<Int, String>?) -> Int {
                            if (a is Ok) { return 0 }
                            return a.error.length()
                        }
                        """},
                new String[] {"checked_value", "ok", """
                        fn value(a: Result<Int, String>?) -> Int {
                            if (a == null || a is Err) { return 0 }
                            return a.value
                        }
                        """},
                new String[] {"checked_error", "ok", """
                        fn value(a: Result<Int, String>?) -> Int {
                            if (a == null || a is Ok) { return 0 }
                            return a.error.length()
                        }
                        """},
                new String[] {"nullable_payload", "AXL102", """
                        fn value(a: Result<String?, String>, stop: Boolean) -> Int {
                            if (a is Err || stop) { return 0 }
                            return a.value.length()
                        }
                        """},
                new String[] {"mutable", "AXL100", """
                        fn value(initial: Result<Int, String>, stop: Boolean) -> Int {
                            var a = initial
                            if (a is Err || stop) { return 0 }
                            a = Err("changed")
                            return a.value
                        }
                        """},
                new String[] {"or_true", "AXL100", """
                        fn value(a: Result<Int, String>, stop: Boolean) -> Int {
                            if (a is Err || stop) { return a.error.length() }
                            return 0
                        }
                        """},
                new String[] {"nullable_choice", "AXL102", """
                        sealed interface Choice
                        data class Present(val value: Int) : Choice
                        data class Absent() : Choice
                        fn value(a: Choice?) -> Int {
                            if (a is Absent) { return 0 }
                            return a.value
                        }
                        """},
                new String[] {"three_choices", "AXL100", """
                        sealed interface Choice
                        data class Present(val value: Int) : Choice
                        data class Absent() : Choice
                        data class Third(val other: Int) : Choice
                        fn value(a: Choice, stop: Boolean) -> Int {
                            if (a is Absent || stop) { return 0 }
                            return a.value
                        }
                        """},
                new String[] {"process_start", "ok", """
                        fn value(builder: java.lang.ProcessBuilder) -> Result<Boolean, java.io.IOException> =
                            attempt builder.start().isAlive() else e: java.io.IOException -> e
                        """},
                new String[] {"process_directory", "AXL104", """
                        fn value(builder: java.lang.ProcessBuilder) -> String = builder.directory().getPath()
                        """});
        for (String[] test : cases) {
            // Explicitly nullable dereferences belong to NullAway; case availability and strict Java checks do not.
            List<Boolean> modes = test[0].startsWith("nullable_")
                    ? List.of(true) : List.of(false, true);
            for (boolean nullAway : modes) {
                Path work = tmp.resolve(test[0] + "-" + nullAway);
                Path source = Files.createDirectories(work.resolve("src/app"));
                Files.writeString(source.resolve("Main.axl"), "package app\n" + test[2]);
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(nullAway).run();
                if (test[1].equals("ok")) {
                    assertTrue(result.success(), test[0] + ": " + result.diagnostics());
                } else {
                    assertFalse(result.success(), test[0]);
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals(test[1])),
                            test[0] + ": " + result.diagnostics());
                }
            }
        }
    }

    @Test
    void inferredFactorySupertypeKeepsNullableElementsWithoutNullAway(@TempDir Path tmp) throws Exception {
        for (boolean checked : List.of(false, true)) {
            Path work = tmp.resolve(Boolean.toString(checked));
            Path src = Files.createDirectories(work.resolve("src/app"));
            String result = checked ? "val value = items.getFirst()\n    return if (value == null) 0 else value.length()"
                    : "return items.getFirst().length()";
            Files.writeString(src.resolve("Main.axl"), """
                    package app
                    import java.util.ArrayList
                    import java.util.List
                    fn length(xs: ArrayList<String?>?) -> Int {
                        val items = xs ?: List.of()
                        """ + result + "\n}\n");
            AxlBuild.Result build = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                    .nullChecks(false).run();
            if (checked) {
                assertTrue(build.success(), build.diagnostics().toString());
            } else {
                assertFalse(build.success());
                assertTrue(build.diagnostics().stream().anyMatch(d -> d.isError() && d.code().id().equals("AXL102")),
                        build.diagnostics().toString());
            }
        }
    }

    @Test
    void keepsElvisElementNullnessWithoutNullAway(@TempDir Path tmp) throws Exception {
        List<String[]> cases = List.of(
                new String[] {"ArrayList<String?>?", "List<String>", "List.of()"},
                new String[] {"List<String?>?", "List<String>", "List.of()"},
                new String[] {"Optional<List<String?>>?", "Optional<List<String>>", "Optional.empty()"});
        for (int i = 0; i < cases.size(); i++) {
            String[] test = cases.get(i);
            for (boolean allowed : List.of(false, true)) {
                Path work = tmp.resolve(i + "-" + allowed);
                Path src = Files.createDirectories(work.resolve("src/app"));
                String target = allowed ? test[1].replace("String", "String?") : test[1];
                Files.writeString(src.resolve("Main.axl"), """
                        package app
                        import java.util.ArrayList
                        import java.util.List
                        import java.util.Optional
                        """ + "fn choose(xs: " + test[0] + ") -> " + target + " = xs ?: " + test[2] + "\n");
                AxlBuild.Result result = new AxlBuild(work.resolve("src"), work.resolve("generated"), work.resolve("classes"))
                        .nullChecks(false).run();
                if (allowed) {
                    assertTrue(result.success(), result.diagnostics().toString());
                } else {
                    assertFalse(result.success(), test[0] + " must not lose its nullable elements");
                    assertTrue(result.diagnostics().stream().anyMatch(d -> d.isError() && d.message().contains("type argument")),
                            result.diagnostics().toString());
                }
            }
        }
    }

    @Test
    void wordsWarningsInAxolotlTerms(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                private val never = 3

                private fn unused(a: Int) -> Int = 1

                fn f(s: String) {
                    println(s.equals(1))
                    return
                }

                fn main() {
                    println(unused(1))
                }

                private fn forgotten() -> Int = 2
                """);
        assertEquals(List.of(
                "3:13 `never` is never read",
                "5:19 `a` is never read",
                "7:4 the `return` at the end of this function is unnecessary",
                "8:15 `String` and `Int` are never equal, so this `equals` is always false",
                "16:12 `forgotten` is never used"), warnings);
    }

    @Test
    void namesTheTypesWhoseTypeArgumentsDifferWithoutErrorPronesReason(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                data class Box<T>(val value: T)

                fn main() {
                    println(Box<Int>(1).equals(Box<String>("a")))
                }
                """);
        assertEquals(List.of(
                "6:25 `Box<Int>` and `Box<String>` are never equal: the type arguments differ, so this `equals` is always false"),
                warnings);
    }

    @Test
    void warnsAboutAListGivenAsTheOnlyValueOfObjectValues(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                import java.text.MessageFormat
                import java.util.List
                import java.util.Objects

                fn main() {
                    val values: List<Object> = List.of("x", 2)
                    println(MessageFormat.format("{0}-{1}", values))
                    println(MessageFormat.format("{0}", List.of(1, 2)))
                    println(MessageFormat.format("{0}-{1}", values.toArray()))
                    println(MessageFormat.format("{0}-{1}", "a", values))
                    println(String.format("items: %s", values))
                    println(Objects.hash(values))
                }
                """);
        assertEquals(List.of(
                "9:45 the list `values` is one value here, since `format` takes any number of values; pass its elements with "
                        + "`values.toArray()`, or the values one by one",
                "10:46 this list is one value here, since `format` takes any number of values; add `.toArray()` to pass its "
                        + "elements, or pass the values one by one"), warnings);
    }

    @Test
    void namesTypesOfAFindingWithoutTheirPackages(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                import java.util.List
                import java.util.concurrent.CompletableFuture

                fn later(x: Int) -> CompletableFuture<Result<List<Int>, String>> = CompletableFuture.completedFuture(Ok(List.of(x)))

                fn main() {
                    val f = CompletableFuture.supplyAsync({ -> later(1) }).thenCompose({ g -> g })
                    println(f.join())
                }
                """);
        assertEquals(List.of("9:31 method returns a nested type, CompletableFuture<CompletableFuture<Result<List<Int>, String>>>"),
                warnings);
    }

    @Test
    void namesTheErrorProneCheckOncePerBuild(@TempDir Path tmp) throws Exception {
        List<String> warnings = warningsWithChecks(tmp, """
                package app

                import java.io.BufferedReader
                import java.io.InputStreamReader

                @SuppressWarnings("DefaultCharset")
                fn reader() -> BufferedReader = BufferedReader(InputStreamReader(System.in))

                fn other() -> BufferedReader = BufferedReader(InputStreamReader(System.in))

                fn third() -> BufferedReader = BufferedReader(InputStreamReader(System.in))

                fn main() {
                    println(reader())
                    println(other())
                    println(third())
                }
                """);
        String charset = "this uses the computer's default character set, which differs between computers; pass one, such as "
                + "`java.nio.charset.StandardCharsets.UTF_8`";
        assertEquals(List.of(
                "9:47 " + charset + " (Error Prone check DefaultCharset; @SuppressWarnings(\"DefaultCharset\") turns it off)",
                "11:47 " + charset), warnings);
    }

    @Test
    void doesNotReportTheMembersOfPrivateTypes(@TempDir Path tmp) throws Exception {
        // Java would write them private; in Axolotl the rest of the file reads them, so they are public.
        Path src = tmp.resolve("src");
        Files.createDirectories(src.resolve("app"));
        Files.writeString(src.resolve("app/Main.axl"), """
                package app

                import java.util.List

                class Patch {
                    fn apply(target: List<String>) -> Int {
                        val ctx = Context(target)
                        ctx.fuzz += 1
                        val step: Step = Twice()
                        return ctx.fuzz + ctx.result.size() + Pair(1, 2).sum() + Size.SMALL.weight + step.apply(3)
                    }
                }

                private class Context(val result: List<String>) {
                    var fuzz: Int = 0
                }

                private data class Pair(val a: Int, val b: Int) {
                    fn sum() -> Int = a + b
                }

                private enum Size(val weight: Int) {
                    SMALL(1), LARGE(2)
                }

                private interface Step {
                    fn apply(n: Int) -> Int
                }

                private class Twice : Step {
                    fn apply(n: Int) -> Int = n * 2
                }

                fn main() {
                    println(Patch().apply(List.of("a")))
                }
                """);
        AxlBuild.Result result = new AxlBuild(src, tmp.resolve("generated"), tmp.resolve("classes")).run();
        assertTrue(result.success(), result.diagnostics().toString());
        assertEquals(List.of(), result.diagnostics());
    }

    @Test
    void warnsAboutCodeWithoutEffect(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                fn size(s: String, t: String?) -> Int {
                    var n = s?.length() ?: 0
                    var m = 0
                    m += 1
                    val u: String = "x"
                    println(u!!)
                    println(t?.length())
                    println(u.equals(t))
                    return n + m
                }

                fn main() {
                    println(size("a", null))
                }
                """);
        assertEquals(List.of(
                "4:9 `n` is never assigned again; declare it with `val`",
                "4:13 `s` has the type `String`, which is never null; write `.` instead of `?.`",
                "8:13 `u` has the type `String`, which is never null; remove `!!`"), warnings);
    }

    @Test
    void warnsAboutADroppedResult(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                import java.util.List

                interface Store {
                    fn put(key: String) -> Result<Int, String>
                }

                class Memory : Store {
                    fn put(key: String) -> Result<Int, String> = Ok(key.length())
                }

                class Bank(val names: List<String>) {
                    fn open(name: String) -> Result<Int, String> = if (names.contains(name)) Err(name) else Ok(1)

                    fn openAll() {
                        open("a")
                    }
                }

                fn check(n: Int) -> Result<Int, String> = if (n > 0) Ok(n) else Err("negative")

                fn log(n: Int) -> Int = n

                fn run(store: Store) -> Result<Int, String> {
                    val bank = Bank(List.of("b"))
                    bank.open("b")
                    store.put("k")
                    check(1)
                    log(2)
                    val unused = check(3)
                    try check(4)
                    attempt Integer.parseInt("5") else e -> println(e)
                    List.of(6) |> forEach { check(it) }
                    List.of(7) |> forEach { n ->
                        println(n)
                        check(n)
                    }
                    return Ok(0)
                }

                fn main() {
                    println(run(Memory()))
                }
                """);
        String dropped = "is dropped; handle the `Err` (`try`, `if (r is Err)`) or keep it with `val unused = ...`";
        assertEquals(List.of(
                "17:9 the `Result` of `open(...)` " + dropped,
                "27:5 the `Result` of `bank.open(...)` " + dropped,
                "28:5 the `Result` of `store.put(...)` " + dropped,
                "29:5 the `Result` of `check(...)` " + dropped), warnings);
    }

    @Test
    void warnsAboutNullChecksOfPropertiesAndValuesThatAreNeverNull(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                val top: String = "t"

                class Box(val name: String) {
                    fn size() -> Int = name?.length() ?: 0
                }

                fn f(s: String) -> String = s ?: "x"

                fn main() {
                    println(top!!)
                    println(f("a") + Box("b").size())
                }
                """);
        assertEquals(List.of(
                "6:24 `name` has the type `String`, which is never null; write `.` instead of `?.`",
                "9:29 `s` has the type `String`, which is never null; remove `?:` and its fallback",
                "12:13 `top` has the type `String`, which is never null; remove `!!`"), warnings);
    }

    @Test
    void warnsAboutComparingANameThatIsNeverNullWithNull(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                fn f(s: String, t: String?) -> Boolean = s == null || null != s || t == null

                fn main() {
                    println(f("a", null))
                }
                """);
        assertEquals(List.of(
                "3:42 `s` has the type `String`, which is never null; this comparison is always false",
                "3:63 `s` has the type `String`, which is never null; this comparison is always true"), warnings);
    }

    @Test
    void warnsAboutConstantComparisonsAndSameBranches(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                fn pick(c: Boolean) -> Int = if (c) 1000 else 1000

                fn main() {
                    println(!(1000 > 42))
                    println(pick(true))
                }
                """);
        assertEquals(List.of(
                "3:30 both branches give the same, so the condition makes no difference; keep one of them",
                "6:5 a comparison of constants here is always `true`; write `true` in its place"), warnings);
    }

    @Test
    void warnsAboutIntegerWrittenForInt(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                fn twice(n: Integer) -> Int = n * 2

                fn main() {
                    println(twice(2))
                }
                """);
        assertEquals(List.of("3:13 write `Int` instead of `Integer`; they are the same type, and `Int?` allows null"), warnings);
    }

    @Test
    void warnsAboutAMainWithAResultType(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                fn main() -> Int = 1
                """);
        assertEquals(List.of("3:4 a `main` with a result type does not start the program; remove `-> Int`"), warnings);
    }

    @Test
    void warnsAboutAMethodNamedLikeOneOfObject(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                class Loc(val offset: Int) {
                    fn equal(obj: Object?) -> Boolean = obj is Loc && obj.offset == offset

                    fn hashcode() -> Int = offset

                    fn tostring(prefix: String) -> String = prefix + offset
                }

                data class Point(val x: Int) {
                    fn toSting() -> String = "x" + x
                }

                class Both(val n: Int) {
                    fn equals(other: Object?) -> Boolean = other is Both && equal(other)

                    fn equal(other: Both) -> Boolean = other.n == n

                    fn hashCode() -> Int = n
                }
                """);
        assertEquals(List.of("4:8 `equal` takes the parameters of `equals` of `Object` but overrides nothing; did you mean `equals`?",
                "6:8 `hashcode` takes the parameters of `hashCode` of `Object` but overrides nothing; did you mean `hashCode`?",
                "12:8 `toSting` takes the parameters of `toString` of `Object` but overrides nothing; did you mean `toString`?"), warnings);
    }

    @Test
    void warnsAboutAMethodThatMissesOneOfAJavaSupertype(@TempDir Path tmp) throws Exception {
        Files.createDirectories(tmp.resolve("src/app"));
        Files.writeString(tmp.resolve("src/app/Base.java"), """
                package app;

                public abstract class Base {
                    public String check(String request, java.util.List<String> seen) { return "unimplemented"; }
                    public void watch(String request) {}
                    public void print(int n) {}
                    public void print(String s) {}
                    protected int count(int n) { return n; }
                }
                """);
        List<String> warnings = warnings(tmp, """
                package app

                import java.util.List

                class Service : Base() {
                    fn Check(request: String, seen: List<String>) -> String = request

                    fn watch(request: Int) {}

                    fn count(n: Int) -> Int = n + 1

                    fn print(n: Long) {}

                    fn helper(request: String, seen: List<String>) -> String = request
                }

                class Overloads : Base() {
                    fn watch(request: Int) {}

                    fn watch(request: Long) {}

                    @Deprecated
                    fn chek(request: String, seen: List<String>) -> String = request
                }

                class Task : Thread() {
                    fn rnu() {}
                }
                """);
        String silence = "`@SuppressWarnings(\"AXL001\")`";
        assertEquals(List.of("6:8 `Check` overrides nothing, and `Base` has `check` with the same parameters; did you mean `check`? If not, "
                        + silence + " on the method turns this warning off",
                "8:8 `watch` overrides nothing: `Base` has `watch(String)`, with other parameter types; declare the same types to override it, "
                        + "or write " + silence + " on the method when it is not meant to",
                "27:8 `rnu` overrides nothing, and `Thread` has `run` with the same parameters; did you mean `run`? If not, "
                        + silence + " on the method turns this warning off"), warnings);
    }

    @Test
    void dropsAWarningAtTheSamePlaceAsAnError(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                fn same(x: Int?, y: Int?) -> Boolean = x == y
                """);
        assertEquals(List.of(), warnings);
    }

    @Test
    void wordsErrorProneWarningsWithoutJavaTerms(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                class Empty

                class Named(val name: String) : Runnable {
                    fn run() { println(name) }
                    fn toString() -> String = name
                }

                fn main() {
                    val s = "a"
                    if (s.equals("a")) {
                        println(Empty())
                    }
                }
                """);
        assertEquals(List.of(
                "13:17 `Empty` has no `toString`, so it is shown as `Empty@4488aabb`; give it `fn toString() -> String`"),
                warnings);
    }

    @Test
    void wordsAStreamLeftOpenWithUse(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                import java.nio.file.Files
                import java.nio.file.Path

                fn main() {
                    val files = attempt Files.list(Path.of(".")) else e -> throw IllegalStateException(e)
                    println(files.count())
                }
                """);
        assertEquals(List.of("7:31 this stream keeps its file or directory open until it is closed; open it with `use (val files = "
                + "Files.list(Path.of(\".\"))) { ... } else e -> throw IllegalStateException(e)`"), warnings);
    }

    @Test
    void wordsCalculationAndCollectionWarningsWithoutJavaAdvice(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                import java.util.ArrayList
                import java.util.LinkedList
                import java.util.Random

                enum Color { RED, GREEN, BLUE }

                fn half(a: Int) -> Double = a / 2
                fn product(a: Int, b: Int) -> Long = a * b
                fn digit(r: Random) -> Int = Math.abs(r.nextInt()) % 10

                fn show(c: Color) {
                    when (c) {
                        Color.RED -> println("r")
                    }
                }

                fn main() {
                    var s: String? = null
                    s = "x"
                    println(s)
                    val xs = ArrayList<String>()
                    xs.add("a")
                    println(LinkedList<String>())
                    println(StringBuffer())
                    println(StringBuilder().append("x").toString())
                }
                """);
        assertEquals(List.of(
                "9:29 this division of whole numbers drops the fraction before the result becomes a `Double`; make one "
                        + "side a `Double`, as in `a / 2.0`",
                "10:42 this `Int` calculation may overflow before its result becomes a `Long`; start it with a `Long`, "
                        + "as in `1L * a * b`",
                "11:35 `Math.abs` of the smallest `Int` is still negative; for a remainder that is never negative, use "
                        + "`Math.floorMod(x, n)`",
                "14:11 this `when` has no branch for `GREEN` and `BLUE`; add the missing branches or an `else ->` branch",
                "20:9 the first value of `s` is replaced before it is read; declare `s` where its value is known",
                "23:14 `xs` is filled but never read; use its values or remove it",
                "25:13 `ArrayList` or `ArrayDeque` is almost always faster than `LinkedList`; use one of them",
                "26:13 `StringBuffer` locks on every call, which is rarely needed; use `StringBuilder`",
                "27:41 join strings with `+` instead of a `StringBuilder`; it reads better and is as fast"), warnings);
    }

    @Test
    void wordsErrorProneWarningsWithoutJavaNotation(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                import java.util.ArrayList
                import java.util.Date
                import java.util.HashMap
                import java.util.LinkedList

                fn f() -> Int = 1
                fn same() -> Boolean = f() == f()
                fn later(a: String, b: String) -> Boolean = a.compareTo(b) == 1
                fn size(m: HashMap<String, Int>) -> Int = m.size()
                fn queue() -> LinkedList<Int> = LinkedList<Int>()
                fn shout(s: String) -> String = s.toUpperCase()
                fn now() -> Date = Date()

                fn main() {
                    val xs = ArrayList<String>()
                    val ys = ArrayList<Int>()
                    ys.add(1)
                    ys.remove(0)
                    println(ys)
                }
                """);
        assertEquals(List.of(
                "9:28 both sides of this expression are the same, so its value is always `true` unless their calls give "
                        + "different values",
                "10:45 compare the result of `compareTo` with 0, as in `a.compareTo(b) > 0`; it need not be 1 or -1",
                "11:9 this type is a class, which ties callers to it; use `Map` instead",
                "12:33 `ArrayList` or `ArrayDeque` is almost always faster than `LinkedList`; use one of them",
                "14:20 `Date` is an old class that leads to bugs; use `java.time.Instant` or `LocalDate`",
                "17:9 `xs` is never read",
                "20:8 on a list of `Int`, `remove(i)` removes the element at index `i`, not the value `i`; to remove a "
                        + "value, write `remove(Integer.valueOf(i))`"), warnings);
    }

    @Test
    void doesNotWarnAboutTheVariableOfACountingLoop(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                import java.util.List

                fn count(xs: List<String>) -> Int {
                    var n = 0
                    for (x in xs) {
                        n += 1
                    }
                    val copy = n
                    return n
                }
                """);
        assertEquals(List.of("10:9 `copy` is never read"), warnings);
    }

    @Test
    void doesNotWarnAboutALoopOverTheCharactersOfAString(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                fn digits(s: String) -> Int {
                    var total = 0
                    for (c in s.toCharArray()) {
                        if (Character.isDigit(c)) {
                            total += c - '0'
                        }
                    }
                    return total
                }
                """);
        assertEquals(List.of(), warnings);
    }

    @Test
    void warnsAboutKotlinStringTemplates(@TempDir Path tmp) throws Exception {
        List<String> warnings = warnings(tmp, """
                package app

                fn main() {
                    val name = "a"
                    println("Hello, $name" + name)
                    println("$name.length()")
                    println("$t")
                    println("costs $5")
                }

                fn greet(a: Int, b: Int) {
                    val unread = 1
                    println("$a + $b")
                }
                """);
        String template = "Axolotl has no string templates, so `$` stays in the text; join the parts with `+`: "
                + "`\"value is \" + x`";
        assertEquals(List.of("5:13 " + template, "6:13 " + template, "12:9 `unread` is never read",
                "13:13 " + template), warnings);
    }

    @Test
    void explainsCreatingAnInterfaceOrAbstractClass(@TempDir Path tmp) throws Exception {
        Path src = tmp.resolve("src");
        Files.createDirectories(src.resolve("app"));
        Files.writeString(src.resolve("app/Main.axl"), """
                package app

                import java.util.AbstractList
                import java.util.List

                interface Named {
                    val name: String
                }

                fn main() {
                    println(List<String>())
                    println(Named())
                    println(AbstractList<String>())
                }
                """);
        AxlBuild.Result result = new AxlBuild(src, tmp.resolve("generated"), tmp.resolve("classes")).nullChecks(false).run();
        List<String> errors = result.diagnostics().stream().filter(AxlDiagnostic::isError)
                .map(d -> d.line() + ":" + d.column() + " " + d.message()).toList();
        assertEquals(List.of(
                "11:13 `List` is an interface and cannot be created; create a class that implements it, such as "
                        + "`ArrayList<String>()`",
                "12:13 `Named` is an interface and cannot be created; create a class that implements it",
                "13:13 `AbstractList` is abstract and cannot be created; use a class that extends it"), errors);
    }

    @Test
    void reportsAJoinedStringTooLongForJava(@TempDir Path tmp) throws Exception {
        Path src = tmp.resolve("src");
        Files.createDirectories(src.resolve("app"));
        String half = "\"" + "a".repeat(40000) + "\"";
        Files.writeString(src.resolve("app/Main.axl"),
                "package app\n\nfn main() {\n    val s = " + half + " + " + half + "\n    println(s)\n}\n");
        AxlBuild.Result result = new AxlBuild(src, tmp.resolve("generated"), tmp.resolve("classes")).nullChecks(false).run();
        List<String> errors = result.diagnostics().stream().filter(AxlDiagnostic::isError)
                .map(d -> d.line() + ":" + d.column() + " " + d.message().substring(0, 32)).toList();
        assertEquals(List.of("4:13 this string is too long for Java"), errors);
    }

    @Test
    void checksDeeplyNestedCallsInLinearTime(@TempDir Path tmp) throws Exception {
        String ids = "id(".repeat(30) + "1" + ")".repeat(30);
        String lists = "List.of(".repeat(30) + "1" + ")".repeat(30);
        String max = "x";
        for (int i = 0; i < 30; i++) {
            max = "Math.max(" + i + ", " + max + ")";
        }
        Path src = tmp.resolve("src");
        Files.createDirectories(src.resolve("app"));
        Files.writeString(src.resolve("app/Main.axl"), "package app\n\nimport java.util.List\n\nfn id(x: Int) -> Int = x\n\n"
                + "fn main() {\n    val x = 1\n    println(" + ids + ")\n    println(" + lists + ")\n    println(" + max + ")\n}\n");
        AxlBuild.Result result = assertTimeoutPreemptively(Duration.ofSeconds(20),
                () -> new AxlBuild(src, tmp.resolve("generated"), tmp.resolve("classes")).run());
        assertTrue(result.success());
    }

    @Test
    void checksOnlyTheTranslatedCodeUnlessAskedToCheckTheJavaToo(@TempDir Path tmp) throws Exception {
        // A space, a dot and a plus, which the pattern of excluded paths must escape.
        Path src = tmp.resolve("my src.d+1");
        Files.createDirectories(src.resolve("app"));
        Files.writeString(src.resolve("app/Main.axl"), """
                package app

                private val never = 3

                fn main() {
                    println(Legacy.describe(1))
                    println(Lookup.find("x").length())
                }
                """);
        Files.writeString(src.resolve("app/Legacy.java"), """
                package app;

                public class Legacy {
                    public static String describe(Object e) {
                        int count = 5;
                        return String.valueOf(e);
                    }
                }
                """);
        Files.writeString(src.resolve("app/Lookup.java"), """
                package app;

                import org.jspecify.annotations.NullMarked;
                import org.jspecify.annotations.Nullable;

                @NullMarked
                public class Lookup {
                    public static @Nullable String find(String key) {
                        return key.isEmpty() ? null : key;
                    }
                }
                """);
        List<String> generatedOnly = messages(new AxlBuild(src, tmp.resolve("generated"), tmp.resolve("classes")).run());
        assertEquals(List.of(
                "Main.axl:3:13 `never` is never read",
                "Main.axl:7:30 `Lookup.find(\"x\")` may be null: copy it to a `val` and check that, or use `?.`, `?:` or `!!`"),
                generatedOnly.stream().map(ErrorProneMessages::withoutSuppression).toList());

        List<String> all = messages(new AxlBuild(src, tmp.resolve("generated"), tmp.resolve("classes")).checkJava(true).run());
        assertTrue(all.containsAll(generatedOnly), all.toString());
        assertTrue(all.stream().anyMatch(m -> m.startsWith("Legacy.java:5:13 [UnusedVariable]")), all.toString());

        Files.writeString(src.resolve("app/Legacy.java"), """
                package app;

                public class Legacy {
                    public static String describe(Object e) {
                        return 1;
                    }
                }
                """);
        List<String> broken = messages(new AxlBuild(src, tmp.resolve("generated"), tmp.resolve("classes")).run());
        assertTrue(broken.stream().anyMatch(m -> m.startsWith("Legacy.java:5:16 incompatible types")), broken.toString());
    }

    @Test
    void keepsNullableTypeArgumentsOfRecordConstructorsInClasses(@TempDir Path tmp) throws Exception {
        // javac 21 writes the annotation of such an argument of a compact constructor's parameter for the field, which
        // made a later build that reads the class see `List<String>` and reject the `List<String?>` it passes.
        Path library = tmp.resolve("library");
        Files.createDirectories(library.resolve("app"));
        String header = "package app\n\nimport java.util.List\nimport java.util.Map\n\n";
        Files.writeString(library.resolve("app/Box.axl"), header + "data class Box(val items: List<String?>)\n");
        Files.writeString(library.resolve("app/Table.axl"), header + "data class Table(val cells: Map<String, Int?>, val label: String)\n");
        Files.writeString(library.resolve("app/Grid.axl"), header + "data class Grid(val rows: List<List<String?>>, val first: String?)\n");
        Files.writeString(library.resolve("app/Wrapper.axl"), header + "data class Wrapper<T>(val values: List<T?>)\n");
        Files.writeString(library.resolve("app/Checked.axl"), header + """
                data class Checked(val names: List<String?>) {
                    init {
                        if (names.size() > 9) {
                            throw IllegalArgumentException("too many")
                        }
                    }
                }
                """);
        Files.writeString(library.resolve("app/Plain.java"), """
                package app;

                import java.util.List;
                import org.jspecify.annotations.NullMarked;
                import org.jspecify.annotations.Nullable;

                @NullMarked
                public record Plain(List<@Nullable String> items) {
                    public Plain {
                        java.util.Objects.requireNonNull(items);
                    }
                }
                """);
        assertEquals(List.of(), messages(new AxlBuild(library, tmp.resolve("library-generated"), tmp.resolve("library-classes")).run()));

        Path user = tmp.resolve("user");
        Files.createDirectories(user.resolve("app"));
        Files.writeString(user.resolve("app/Make.axl"), """
                package app

                import java.util.List
                import java.util.Map

                fn box(xs: List<String?>) -> Box = Box(xs)

                fn table(m: Map<String, Int?>) -> Table = Table(m, "t")

                fn grid(rows: List<List<String?>>) -> Grid = Grid(rows, null)

                fn wrap(xs: List<String?>) -> Wrapper<String> = Wrapper<String>(xs)

                fn checked(xs: List<String?>) -> Checked = Checked(xs)

                fn plain(xs: List<String?>) -> Plain = Plain(xs)

                fn count(b: Box) -> Int = b.items().size() + 1
                """);
        // NullAway reads the constructor of the jar for Java callers as well.
        Files.writeString(user.resolve("app/Caller.java"), """
                package app;

                import java.util.List;
                import org.jspecify.annotations.NullMarked;
                import org.jspecify.annotations.Nullable;

                @NullMarked
                public class Caller {
                    public static Box make(List<@Nullable String> xs) {
                        return new Box(xs);
                    }
                }
                """);
        List<String> errors = messages(new AxlBuild(user, tmp.resolve("user-generated"), tmp.resolve("user-classes"))
                .classpath(List.of(tmp.resolve("library-classes"))).checkJava(true).run());
        assertEquals(List.of(), errors);
    }

    private static List<String> messages(AxlBuild.Result result) {
        return result.diagnostics().stream()
                .map(d -> Path.of(d.file()).getFileName() + ":" + d.line() + ":" + d.column() + " " + d.message()).toList();
    }

    /** The warnings without the Error Prone check that the first warning of each check names. */
    @Test
    void reportsMoreThanTheHundredErrorsJavacShows(@TempDir Path tmp) throws Exception {
        StringBuilder source = new StringBuilder("package app\n\n");
        for (int i = 0; i < 120; i++) {
            source.append("fn f").append(i).append("() -> Int = System.getenv(\"A\").length()\n");
        }
        Path src = tmp.resolve("src");
        Files.createDirectories(src.resolve("app"));
        Files.writeString(src.resolve("app/Main.axl"), source);
        AxlBuild.Result result = new AxlBuild(src, tmp.resolve("generated"), tmp.resolve("classes")).run();
        assertEquals(120, result.diagnostics().stream().filter(AxlDiagnostic::isError).count());
    }

    private static List<String> warnings(Path tmp, String source) throws Exception {
        return warningsWithChecks(tmp, source).stream().map(ErrorProneMessages::withoutSuppression).toList();
    }

    private static List<String> warningsWithChecks(Path tmp, String source) throws Exception {
        Path src = tmp.resolve("src");
        Files.createDirectories(src.resolve("app"));
        Files.writeString(src.resolve("app/Main.axl"), source);
        AxlBuild.Result result = new AxlBuild(src, tmp.resolve("generated"), tmp.resolve("classes")).run();
        return result.diagnostics().stream().filter(d -> d.severity() == AxlDiagnostic.Severity.WARNING)
                .map(d -> d.line() + ":" + d.column() + " " + d.message()).toList();
    }
}
