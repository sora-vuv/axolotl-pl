package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.axl.compiler.JavaClasses;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JavacClassesTest {

    @Test
    void importsAndInheritsOverloadsVisibleFromEachPackage(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("sample"));
        Files.writeString(src.resolve("Api.java"), """
                package sample;
                interface Named {
                    static void pick(double x) {}
                    default void pick(float... values) {}
                }
                class Base {
                    static void pick(String key, Object... values) {}
                    protected static void pick(boolean flag) {}
                    public static void pick(int... values) {}
                    protected void pick(byte... values) {}
                    void pick(short... values) {}
                    public void pick(String... values) {}
                }
                public class Api extends Base implements Named {
                    public static void pick(int[] values) {}
                    public static void pick(long n) {}
                    private static void pick(char x) {}
                    private void pick(double... values) {}
                    public void pick(String[] values) {}
                }
                """);
        Files.writeString(Files.createDirectories(tmp.resolve("other")).resolve("Middle.java"),
                "package other; public class Middle extends sample.Api {}");
        Files.writeString(src.resolve("Leaf.java"), "package sample; public class Leaf extends other.Middle {}");
        try (var classes = new JavacClasses(List.of(), List.of(tmp))) {
            var local = new JavaClasses.Signature(List.of("java.lang.String", "java.lang.Object[]"), true, true);
            var flag = new JavaClasses.Signature(List.of("boolean"), false, true);
            var same = classes.importedSignatures("sample.Api", "pick", "sample");
            assertEquals(4, same.size());
            assertTrue(same.contains(local));
            assertTrue(same.contains(flag));
            var other = classes.importedSignatures("sample.Api", "pick", "other");
            assertEquals(2, other.size());
            assertTrue(other.contains(new JavaClasses.Signature(List.of("int[]"), false, true)));
            assertTrue(other.contains(new JavaClasses.Signature(List.of("long"), false, true)));
            var throughOther = classes.importedSignatures("sample.Leaf", "pick", "sample");
            assertFalse(throughOther.contains(local));
            assertTrue(throughOther.contains(flag));
            assertFalse(classes.signatures("sample.Api", "pick", true).contains(local));

            var defaults = new JavaClasses.Signature(List.of("float[]"), true, true);
            assertEquals(List.of(defaults), classes.inheritedSignatures("sample.Named", "pick", "other"));
            var away = classes.inheritedSignatures("sample.Api", "pick", "other");
            assertEquals(6, away.size());
            assertTrue(away.containsAll(other));
            assertTrue(away.containsAll(List.of(defaults, flag,
                    new JavaClasses.Signature(List.of("byte[]"), true, true),
                    new JavaClasses.Signature(List.of("java.lang.String[]"), false, true))));
            var home = classes.inheritedSignatures("sample.Api", "pick", "sample");
            assertEquals(8, home.size());
            assertTrue(home.containsAll(away));
            assertTrue(home.contains(local));
            assertTrue(home.contains(new JavaClasses.Signature(List.of("short[]"), true, true)));
            var back = classes.inheritedSignatures("sample.Leaf", "pick", "sample");
            assertEquals(away.size(), back.size());
            assertTrue(back.containsAll(away));
        }
    }

    @Test
    void readsOnlyDeclaredPublicFields(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("sample"));
        Files.writeString(src.resolve("Api.java"), """
                package sample;
                class Parent { public double inherited; }
                public class Api<T> extends Parent {
                    public double value;
                    public Float boxed;
                    public T variable;
                    private double hidden;
                }
                """);
        try (var classes = new JavacClasses(List.of(), List.of(tmp))) {
            assertEquals("double", classes.fieldType("java.lang.Double", "NaN"));
            assertEquals("double", classes.fieldType("sample.Api", "value"));
            assertEquals("java.lang.Float", classes.fieldType("sample.Api", "boxed"));
            for (String name : List.of("inherited", "hidden", "variable", "missing")) {
                assertNull(classes.fieldType("sample.Api", name), name);
            }
        }
    }

    @Test
    void readsOnlyUnambiguousConcreteParameterTypes(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("sample"));
        Files.writeString(src.resolve("Api.java"), """
                package sample;
                import java.util.List;
                class Hidden {}
                public class Api<T> {
                    public void take(List<Object> xs, int n) {}
                    public static void consume(List<Integer> xs, int n) {}
                    public void hidden(List<Hidden> xs, int n) {}
                    public void variable(List<T> xs, int n) {}
                    public void wildcard(List<? extends Number> xs, int n) {}
                    public void overloaded(List<Object> xs, int n) {}
                    public void overloaded(List<String> xs, long n) {}
                    public void spread(List<String> xs, int n) {}
                    public void spread(List<String> xs, int... args) {}
                }
                """);
        try (var classes = new JavacClasses(List.of(), List.of(tmp))) {
            assertEquals("java.util.List<java.lang.Object>", classes.parameterType("sample.Api", "take", 2, 0));
            assertEquals("java.util.List<java.lang.Integer>", classes.parameterType("sample.Api", "consume", 2, 0));
            for (String name : List.of("hidden", "variable", "wildcard", "overloaded", "spread", "missing")) {
                assertNull(classes.parameterType("sample.Api", name, 2, 0), name);
            }
        }
    }

    @Test
    void confirmsFunctionalInterfacesIncludingInheritedMethods(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("sample"));
        Files.writeString(src.resolve("Api.java"), """
                package sample;
                public class Api {
                    public interface Parent { String apply(String value); }
                    public interface Child extends Parent { }
                    public interface Defaults extends Parent { default int size() { return 1; } }
                    public interface Multiple extends Parent { void other(); }
                    public interface Marker { }
                    public sealed interface Closed permits Impl { String apply(String value); }
                    public static final class Impl implements Closed { public String apply(String value) { return value; } }
                    public @interface Tag { String value(); }
                }
                """);
        try (var classes = new JavacClasses(List.of(), List.of(tmp))) {
            for (String name : List.of("java.util.function.Function", "sample.Api.Parent", "sample.Api.Child", "sample.Api.Defaults")) {
                assertTrue(classes.functionalInterface(name), name);
            }
            for (String name : List.of("sample.Api.Multiple", "sample.Api.Marker", "sample.Api.Closed", "sample.Api.Impl",
                    "sample.Api.Tag", "sample.Missing")) {
                assertFalse(classes.functionalInterface(name), name);
            }
            classes.close();
            assertTrue(classes.functionalInterface("sample.Api.Child"));
        }
    }

    @Test
    void readsTheClassesOfTheJdk() throws Exception {
        try (var classes = new JavacClasses(List.of(), List.of())) {
            JavaClasses.ClassShape list = classes.shape("java.util.ArrayList");
            assertEquals(List.of("E"), list.typeParameters());
            assertTrue(list.supertypes().contains(new JavaClasses.Supertype("java.util.List", List.of("E"))));
            assertFalse(list.isInterface());
            assertTrue(classes.shape("java.util.Map.Entry").isInterface());
            assertNull(classes.shape("java.util.NoSuchClass"));
            assertEquals(List.of("NANOSECONDS", "MICROSECONDS", "MILLISECONDS", "SECONDS", "MINUTES", "HOURS", "DAYS"),
                    classes.shape("java.util.concurrent.TimeUnit").constants());
            assertEquals(List.of(), list.constants());
            assertTrue(classes.methods("java.util.function.Function")
                    .contains(new JavaClasses.MethodShape("apply", List.of(true), true)));
            assertEquals(List.of(), classes.methods("java.util.ArrayList"));
            assertEquals(List.of(new JavaClasses.Signature(List.of("java.util.concurrent.CompletableFuture[]"), true)),
                    classes.signatures("java.util.concurrent.CompletableFuture", "allOf"));
            assertTrue(classes.signatures("java.util.Arrays", "asList")
                    .contains(new JavaClasses.Signature(List.of("T[]"), true)));
            List<JavaClasses.Signature> builders = classes.signatures("java.lang.ProcessBuilder", "<init>");
            assertTrue(builders.contains(new JavaClasses.Signature(List.of("java.util.List"), false)));
            assertTrue(builders.contains(new JavaClasses.Signature(List.of("java.lang.String[]"), true)));
            assertEquals("", classes.validated("java.util.Objects", "requireNonNull", 2));
            assertNull(classes.validated("java.util.Objects", "toString", 1));
            assertNull(classes.validated("java.lang.String", "valueOf", 1));
            assertEquals(List.of("TYPE"), classes.targets("java.lang.FunctionalInterface"));
            assertTrue(classes.targets("java.lang.SafeVarargs").containsAll(List.of("CONSTRUCTOR", "METHOD")));
            assertNull(classes.targets("java.lang.String"));
            assertEquals(List.of("java.io.IOException"), classes.thrown("java.io.Reader", "read", 0));
            assertEquals(List.of("java.lang.Exception"), classes.thrown("java.lang.AutoCloseable", "close", 0));
            assertEquals(List.of(), classes.thrown("java.lang.Runnable", "run", 0));
            assertNull(classes.thrown("java.lang.Runnable", "run", 1));
        }
    }

    @Test
    void readsTheWildcardsAndCharsOfTheMethodsASubclassOverrides() throws Exception {
        try (var classes = new JavacClasses(List.of(), List.of())) {
            var visitor = classes.overridable("javax.lang.model.util.SimpleAnnotationValueVisitor8").stream()
                    .filter(m -> m.name().equals("visitArray")).findFirst().orElseThrow();
            assertEquals(List.of("java.util.List", "P"), visitor.parameters());
            assertEquals(List.of(List.of("extends javax.lang.model.element.AnnotationValue"), List.of()), visitor.wildcards());
            var addAll = classes.overridable("java.util.ArrayList").stream()
                    .filter(m -> m.name().equals("addAll") && m.parameters().size() == 1).findFirst().orElseThrow();
            assertEquals(List.of(List.of("extends")), addAll.wildcards());
            var append = classes.overridable("java.lang.Appendable").stream()
                    .filter(m -> m.name().equals("append") && m.parameters().equals(List.of("char"))).findFirst().orElseThrow();
            assertEquals(List.of(List.of()), append.wildcards());
            assertEquals("java.lang.Appendable", append.result());
        }
    }

    @Test
    void readsTheParametersOfTheLambdasAMethodTakes() throws Exception {
        try (var classes = new JavacClasses(List.of(), List.of())) {
            var element = new JavaClasses.TypeTerm("", 0, List.of());
            var key = element;
            var value = new JavaClasses.TypeTerm("", 1, List.of());
            // Predicate<? super T>, a type parameter of the class
            assertEquals(List.of(List.of(element)), classes.lambdaParameters("java.util.stream.Stream", "anyMatch", 1, 0, 1));
            // BiConsumer<? super K, ? super V>
            assertEquals(List.of(List.of(key, value)), classes.lambdaParameters("java.util.Map", "forEach", 1, 0, 2));
            // declared by Collection<E>, seen through ArrayList<E>
            assertEquals(List.of(List.of(element)), classes.lambdaParameters("java.util.ArrayList", "removeIf", 1, 0, 1));
            // Comparator<? super E>, and not its abstract equals
            assertEquals(List.of(List.of(element, element)), classes.lambdaParameters("java.util.List", "sort", 1, 0, 2));
            assertEquals(List.of(List.of(key)), classes.lambdaParameters("java.util.Map", "computeIfAbsent", 2, 1, 1));
            // a type parameter of the method is not known, one of the class is
            var combine = classes.lambdaParameters("java.util.concurrent.CompletableFuture", "thenCombine", 2, 1, 2);
            assertEquals(List.of(List.of(element, JavaClasses.TypeTerm.UNKNOWN)), combine);
            assertEquals(List.of(List.of(element)), classes.lambdaParameters("java.util.Optional", "map", 1, 0, 1));
            // a class of the signature
            assertEquals(List.of(List.of(element, new JavaClasses.TypeTerm("java.lang.Throwable", -1, List.of()))),
                    classes.lambdaParameters("java.util.concurrent.CompletableFuture", "handle", 1, 0, 2));
            // the constructor of a class with a comparator
            assertTrue(classes.lambdaParameters("java.util.TreeMap", "<init>", 1, 0, 2).contains(List.of(key, key)));
            // no functional interface of that many parameters, a class that is not there, an index that is not a lambda
            assertEquals(List.of(), classes.lambdaParameters("java.util.Map", "forEach", 1, 0, 1));
            assertEquals(List.of(), classes.lambdaParameters("java.util.NoSuchClass", "forEach", 1, 0, 2));
            assertEquals(List.of(), classes.lambdaParameters("java.util.Map", "put", 2, 0, 1));
            // static methods and primitive parameters
            assertEquals(List.of(), classes.lambdaParameters("java.util.Comparator", "comparing", 1, 0, 1));
            assertEquals(List.of(List.of(JavaClasses.TypeTerm.UNKNOWN)), classes.lambdaParameters("java.util.stream.IntStream", "filter", 1, 0, 1));
        }
    }

    @Test
    void callbackMetadataFallsBackWithoutCompilerExports(@TempDir Path tmp) throws Exception {
        var entries = new java.util.ArrayList<Path>(RuntimeClasspath.entries());
        entries.add(Path.of(JavacClasses.class.getProtectionDomain().getCodeSource().getLocation().toURI()));
        entries.add(Path.of(JavaClasses.class.getProtectionDomain().getCodeSource().getLocation().toURI()));
        String cp = String.join(java.io.File.pathSeparator, entries.stream().map(Path::toString).toList());
        Path source = tmp.resolve("NoExports.java");
        Files.writeString(source, """
                import org.axl.javac.JavacClasses;
                import java.util.List;
                public class NoExports {
                    public static void main(String[] args) throws Exception {
                        try (var classes = new JavacClasses(List.of(), List.of())) {
                            System.out.println(classes.lambdaResultTypeParameters(
                                "java.util.concurrent.CompletableFuture", "thenApply", 1, 0, 1, 1));
                        }
                    }
                }
                """);
        assertEquals(0, javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "21", "-proc:none",
                "-cp", cp, "-d", tmp.toString(), source.toString()));
        String executable = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        ProcessBuilder builder = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", executable).toString(),
                "-cp", tmp + java.io.File.pathSeparator + cp, "NoExports").redirectErrorStream(true);
        builder.environment().remove("JAVA_TOOL_OPTIONS");
        builder.environment().remove("JDK_JAVA_OPTIONS");
        Process process = builder.start();
        try {
            assertTrue(process.waitFor(30, java.util.concurrent.TimeUnit.SECONDS), "metadata query timed out");
            String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertEquals(0, process.exitValue(), output);
            assertEquals("[0]", output.strip());
        } finally { process.destroyForcibly(); }
    }

    @Test
    void readsWrittenMethodVariablesReturnedByCallbacks() throws Exception {
        try (var classes = new JavacClasses(List.of(), List.of())) {
            String futures = "java.util.concurrent.CompletableFuture";
            assertEquals(List.of(0), classes.lambdaResultTypeParameters(futures, "supplyAsync", 1, 0, 0, 1));
            assertEquals(List.of(0), classes.lambdaResultTypeParameters(futures, "thenApply", 1, 0, 1, 1));
            assertEquals(List.of(0), classes.lambdaResultTypeParameters(futures, "handle", 1, 0, 2, 1));
            assertEquals(List.of(1), classes.lambdaResultTypeParameters(futures, "thenCombine", 2, 1, 2, 2));
            assertEquals(List.of(-1), classes.lambdaResultTypeParameters(futures, "thenCompose", 1, 0, 1, 1));
            assertEquals(List.of(-1), classes.lambdaResultTypeParameters("java.util.Collections", "sort", 2, 1, 2, 1));
            assertEquals(List.of(), classes.lambdaResultTypeParameters(futures, "thenApply", 1, 0, 0, 1));
            assertEquals(List.of(), classes.lambdaResultTypeParameters(futures, "thenApply", 1, 0, 1, 2));
            assertEquals(List.of(), classes.lambdaResultTypeParameters(futures, "thenApply", 1, -1, 1, 1));
            assertEquals(List.of(), classes.lambdaResultTypeParameters(futures, "thenApply", 1, 1, 1, 1));
            assertEquals(List.of(), classes.lambdaResultTypeParameters("missing.Type", "run", 1, 0, 0, 1));
            // Cached answers remain usable after releasing the compiler.
            classes.close();
            assertEquals(List.of(0), classes.lambdaResultTypeParameters(futures, "thenApply", 1, 0, 1, 1));
        }
    }

    @Test
    void keepsUnknownAndNullableCallbackResultsFromJavaSources(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectories(tmp.resolve("sample"));
        Files.writeString(src.resolve("Callbacks.java"), """
                package sample;
                import java.util.function.Supplier;
                import java.util.concurrent.Callable;
                import java.lang.annotation.*;
                @Target({ElementType.TYPE_USE, ElementType.METHOD}) @interface Nullable {}
                public class Callbacks {
                 public interface Child<T> extends Supplier<T> {}
                 public interface NullableChild<T> extends Supplier<@Nullable T> {}
                 public interface Deep<T> extends NullableChild<T> {}
                 public static <R> R nullableChild(NullableChild<R> source) { throw new UnsupportedOperationException(); }
                 public static <R> R deep(Deep<R> source) { throw new UnsupportedOperationException(); }
                 public interface Maybe<T> { @Nullable T get(); }
                 public static <R> R child(Child<R> f) { return f.get(); }
                 public static <R> R maybe(Maybe<R> f) { return f.get(); }
                 public static <R> R nullable(Supplier<@Nullable R> f) { return f.get(); }
                 public static <R> R overloaded(Supplier<R> f) { return f.get(); }
                 public static <R> R overloaded(Callable<String> f) { return null; }
                }
                """);
        try (var classes = new JavacClasses(List.of(), List.of(tmp))) {
            assertEquals(List.of(0), classes.lambdaResultTypeParameters("sample.Callbacks", "child", 1, 0, 0, 1));
            assertEquals(List.of(-1), classes.lambdaResultTypeParameters("sample.Callbacks", "nullableChild", 1, 0, 0, 1));
            assertEquals(List.of(-1), classes.lambdaResultTypeParameters("sample.Callbacks", "deep", 1, 0, 0, 1));
            assertEquals(List.of(-1), classes.lambdaResultTypeParameters("sample.Callbacks", "maybe", 1, 0, 0, 1));
            assertEquals(List.of(-1), classes.lambdaResultTypeParameters("sample.Callbacks", "nullable", 1, 0, 0, 1));
            assertEquals(List.of(-1, 0), classes.lambdaResultTypeParameters("sample.Callbacks", "overloaded", 1, 0, 0, 1).stream().sorted().toList());
        }
    }

    @Test
    void readsTheResultsOfMethodsInTermsOfTheTypeParameters() throws Exception {
        try (var classes = new JavacClasses(List.of(), List.of())) {
            var key = new JavaClasses.TypeTerm("", 0, List.of());
            var value = new JavaClasses.TypeTerm("", 1, List.of());
            var unknown = JavaClasses.TypeTerm.UNKNOWN;
            // a type parameter of the interface
            assertEquals(value, classes.resultTerm("java.util.Map.Entry", "getValue", 0));
            assertEquals(key, classes.resultTerm("java.util.Optional", "get", 0));
            // declared by List<E>, seen through ArrayList<E>
            assertEquals(key, classes.resultTerm("java.util.ArrayList", "get", 1));
            // a class with the type parameters in its arguments
            var entry = new JavaClasses.TypeTerm("java.util.Map.Entry", -1, List.of(key, value));
            assertEquals(new JavaClasses.TypeTerm("java.util.Set", -1, List.of(entry)), classes.resultTerm("java.util.HashMap", "entrySet", 0));
            // a type parameter of the method is unknown inside the result, an array and a primitive type altogether; methods that
            // differ, none of that name, no such class
            assertEquals(new JavaClasses.TypeTerm("java.util.Optional", -1, List.of(unknown)), classes.resultTerm("java.util.Optional", "map", 1));
            assertEquals(unknown, classes.resultTerm("java.util.ArrayList", "toArray", 0));
            assertEquals(unknown, classes.resultTerm("java.util.ArrayList", "size", 0));
            assertEquals(unknown, classes.resultTerm("java.util.List", "remove", 1));
            assertEquals(unknown, classes.resultTerm("java.util.Map", "nothing", 0));
            assertEquals(unknown, classes.resultTerm("java.util.NoSuchClass", "get", 0));
            // static methods are not instance methods
            assertEquals(unknown, classes.resultTerm("java.util.Optional", "of", 1));
        }
    }

    @Test
    void readsTheResultsOfGenericStaticMethodsInTermsOfTheirTypeParameters() throws Exception {
        try (var classes = new JavacClasses(List.of(), List.of())) {
            var t = new JavaClasses.TypeTerm("", 0, List.of());
            var v = new JavaClasses.TypeTerm("", 1, List.of());
            var optional = classes.staticResultTerm("java.util.Optional", "of", 1);
            assertEquals(new JavaClasses.TypeTerm("java.util.Optional", -1, List.of(t)), optional.result());
            assertEquals(List.of(t), optional.parameters());
            assertEquals(1, optional.typeParameters());
            var entry = classes.staticResultTerm("java.util.Map", "entry", 2);
            assertEquals(new JavaClasses.TypeTerm("java.util.Map.Entry", -1, List.of(t, v)), entry.result());
            assertEquals(2, entry.typeParameters());
            // a parameter that is not a type parameter itself
            var unmodifiable = classes.staticResultTerm("java.util.Collections", "unmodifiableList", 1);
            assertEquals(List.of(new JavaClasses.TypeTerm("java.util.List", -1, List.of(t))), unmodifiable.parameters());
            // varargs, a method without type parameters, an instance method, several overloads, no such class
            assertNull(classes.staticResultTerm("java.util.List", "of", 3));
            assertNull(classes.staticResultTerm("java.lang.Integer", "valueOf", 1));
            assertNull(classes.staticResultTerm("java.util.Optional", "get", 0));
            assertNull(classes.staticResultTerm("java.util.stream.Stream", "of", 1));
            assertEquals(List.of(), classes.staticResultTerm("java.util.Collections", "emptyList", 0).parameters());
            assertNull(classes.staticResultTerm("java.util.NoSuchClass", "of", 1));
        }
    }

    @Test
    void answersTheQuestionsOfARunWithOneCompiler() throws Exception {
        JavacClasses classes = JavacClasses.perQuestion(List.of(), List.of());
        List<String> typeParameters = classes.keptOpenFor(() -> classes.shape("java.util.ArrayList").typeParameters());
        assertEquals(List.of("E"), typeParameters);
        assertEquals(List.of("java.io.IOException"), classes.keptOpenFor(() -> classes.thrown("java.io.Reader", "read", 0)));
        assertTrue(classes.shape("java.util.Map.Entry").isInterface());
    }

    @Test
    void readsJavaSourcesAndCompiledClassesOfTheClasspath(@TempDir Path tmp) throws Exception {
        Path sources = Files.createDirectories(tmp.resolve("src/lib"));
        Files.writeString(sources.resolve("Feed.java"), """
                package lib;

                public interface Feed<T> {
                    T next();

                    void push(T item);
                }
                """);
        Files.writeString(sources.resolve("Shapes.java"), """
                package lib;

                public sealed interface Shapes<T> permits Shapes.Circle, Shapes.Square {
                    record Circle<T>(T radius) implements Shapes<T> {}

                    record Square<T>(T side, boolean filled) implements Shapes<T> {}
                }
                """);
        Files.writeString(sources.resolve("Service.java"), """
                package lib;

                @Component
                @java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.CLASS)
                public @interface Service {}

                @interface Component {}
                """);
        try (var classes = new JavacClasses(List.of(), List.of(tmp.resolve("src")))) {
            assertEquals(List.of("lib.Component", "java.lang.annotation.Retention"), classes.annotations("lib.Service"));
            assertEquals(List.of(), classes.annotations("lib.NoSuchClass"));
            assertTrue(classes.methods("lib.Feed").contains(new JavaClasses.MethodShape("next", List.of(), true)));
            assertTrue(classes.methods("lib.Feed").contains(new JavaClasses.MethodShape("push", List.of(true), false)));
            JavaClasses.ClassShape square = classes.shape("lib.Shapes.Square");
            assertEquals(List.of("T"), square.typeParameters());
            assertEquals(List.of("side", "filled"), square.components());
            assertTrue(square.supertypes().contains(new JavaClasses.Supertype("lib.Shapes", List.of("T"))));
            assertEquals(List.of("lib.Shapes.Circle", "lib.Shapes.Square"), classes.shape("lib.Shapes").permitted());
        }
    }
}
