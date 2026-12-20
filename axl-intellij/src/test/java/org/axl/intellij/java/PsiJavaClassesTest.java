package org.axl.intellij.java;

import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFileFactory;
import com.intellij.psi.PsiMethod;
import com.intellij.testFramework.LightProjectDescriptor;
import com.intellij.testFramework.PsiTestUtil;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;
import java.nio.file.Path;
import java.util.List;
import org.axl.compiler.JavaClasses;
import org.axl.compiler.JavaTypes;
import org.axl.compiler.ReflectedClasses;
import org.axl.compiler.Translator;
import org.axl.intellij.AxlFileType;
import org.axl.intellij.psi.AxlFile;
import org.jetbrains.annotations.NotNull;

public class PsiJavaClassesTest extends LightJavaCodeInsightFixtureTestCase {

    private static final String USES = """
            package app

            import java.util.List
            import lib.Option
            import lib.Option.None
            import lib.Option.Some
            import lib.Texts
            import lib.Transformer

            class Doubler : Transformer<Int, Int> {
                fn apply(input: Int) -> Int = input * 2
            }

            fn show(o: Option<String>) -> String = when (o) {
                is Some -> o.value().toUpperCase()
                is None -> "-"
            }

            fn joined(parts: List<String>) -> String = Texts.join(parts)

            fn counted(parts: List<String>) -> Int = Texts.count(parts)
            """;

    @Override
    protected @NotNull LightProjectDescriptor getProjectDescriptor() {
        return JAVA_21;
    }

    public void testDistinguishesCurrencyByLocaleFromCurrencyByCode() {
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", "package app\n");
        var types = new PsiJavaTypes(file, true, List.of()).localTypes("app.Main", """
                package app;
                import java.text.DecimalFormat;
                import java.util.Currency;
                import java.util.Locale;
                public class Main {
                    static void $infer() {
                        var code = Currency.getInstance("USD");
                        var country = Currency.getInstance(Locale.US);
                        var formatted = new DecimalFormat().getCurrency();
                    }
                }
                """);
        assertEquals(types.toString(), "java.util.Currency", types.get("code"));
        assertEquals(types.toString(), JavaTypes.NULLABLE + "java.util.Currency", types.get("country"));
        assertEquals(types.toString(), JavaTypes.NULLABLE + "java.util.Currency", types.get("formatted"));
    }

    public void testDistinguishesDateTimeFormatterParseOverloads() {
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", "package app\n");
        var types = new PsiJavaTypes(file, true, List.of()).localTypes("app.Main", """
                package app;
                import java.text.ParsePosition;
                import java.time.format.DateTimeFormatter;
                import java.time.temporal.TemporalQueries;
                public class Main {
                    static void $infer() {
                        var fmt = DateTimeFormatter.ISO_DATE_TIME;
                        var value = fmt.parse("2025-03-30T09:15", new ParsePosition(0));
                        var zone = fmt.parse("2025-03-30T09:15", TemporalQueries.zoneId());
                        var id = TemporalQueries.zoneId().queryFrom(value);
                    }
                }
                """);
        assertEquals(types.toString(), "java.time.temporal.TemporalAccessor", types.get("value"));
        assertTrue(types.toString(), types.get("zone").startsWith(JavaTypes.UNANNOTATED + "parse:"));
        assertEquals(types.toString(), JavaTypes.NULLABLE + "java.time.ZoneId", types.get("id"));
    }

    public void testComparesFloatingPointFieldsAsNumbers() {
        myFixture.addFileToProject("sample/Api.java", """
                package sample;
                public class Api<T> {
                    public double value;
                    public Float boxed;
                    public T variable;
                    private double hidden;
                }
                """);
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", """
                package app
                import sample.Api
                fn same(x: Double?, a: Api<String>) -> Boolean = x == a.value
                """);
        JavaClasses classes = PsiJavaClasses.of(file);
        assertEquals("double", classes.fieldType("sample.Api", "value"));
        assertEquals("java.lang.Float", classes.fieldType("sample.Api", "boxed"));
        assertNull(classes.fieldType("sample.Api", "variable"));
        assertNull(classes.fieldType("sample.Api", "hidden"));
        String java = translation(file);
        assertTrue(java, java.contains("return Nulls.same(x, a.value);"));
    }

    public void testConfirmsFunctionalInterfacesWithDefaultsAndInheritedMethods() {
        myFixture.addFileToProject("sample/Api.java", """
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
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Query.axl", "package app\nfn value() -> Int = 1\n");
        JavaClasses classes = PsiJavaClasses.of(file);
        for (String name : List.of("java.util.function.Function", "sample.Api.Parent", "sample.Api.Child", "sample.Api.Defaults")) {
            assertTrue(name, classes.functionalInterface(name));
        }
        for (String name : List.of("sample.Api.Multiple", "sample.Api.Marker", "sample.Api.Closed", "sample.Api.Impl", "sample.Api.Tag")) {
            assertFalse(name, classes.functionalInterface(name));
        }
    }

    public void testTranslatesWithTheLibrariesOfTheModule() {
        addLibrary();
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", USES);
        String java = translation(file);
        assertTrue(java, java.contains("public Integer apply(Integer input)"));
        assertTrue(java, java.contains("case Some<String> o$1 ->"));
        assertTrue(java, java.contains("Texts.join(parts.toArray(new String[0]))"));
        assertTrue(java, java.contains("Texts.count(parts.toArray(new String[0]))"));
        // Java code sees the method that implements the library's interface.
        PsiMethod apply = myFixture.findClass("app.Main.Doubler").findMethodsByName("apply", false)[0];
        assertEquals("java.lang.Integer", apply.getReturnType().getCanonicalText());
    }

    public void testChecksAWhenOverTheTypesOfALibrary() {
        addLibrary();
        myFixture.configureByText("Main.axl", """
                package app

                import lib.Level
                import lib.Option
                import lib.Option.Some

                fn show(o: Option<String>) -> String = when (o) {
                    is Some -> o.value()
                }

                fn weight(l: Level) -> Int = when (l) {
                    Level.LOW -> 1
                    Level.MID -> 2
                    Level.HIGH -> 3
                }
                """);
        assertEquals(List.of("this `when` does not test `is None`; add a branch for each, or an `else ->` branch"), errors());
    }

    public void testTranslatesWithTheJavaSourcesOfTheModule() {
        myFixture.addClass("""
                package shapes;

                public sealed interface Shape {
                    record Circle(int r) implements Shape {}

                    record Dot() implements Shape {}
                }
                """);
        myFixture.addClass("""
                package shapes;

                public interface Measure<T> {
                    T size();
                }
                """);
        myFixture.configureByText("Area.axl", """
                package app

                import shapes.Shape
                import shapes.Shape.Circle

                fn area(s: Shape) -> Int = when (s) {
                    is Circle -> 3 * s.r() * s.r()
                }
                """);
        assertEquals(List.of("this `when` does not test `is Dot`; add a branch for each, or an `else ->` branch"), errors());
        myFixture.configureByText("Ruler.axl", """
                package app

                import shapes.Measure

                class Ruler : Measure<Long> {
                    fn size() -> Long = 3L
                }
                """);
        String java = translation((AxlFile) myFixture.getFile());
        assertTrue(java, java.contains("public Long size()"));
    }

    public void testLeavesOpenAClassWhoseAnnotationCarriesComponent() {
        myFixture.addClass("package org.springframework.stereotype; public @interface Component {}");
        myFixture.addClass("package org.springframework.stereotype; @Component public @interface Service {}");
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Accounts.axl", """
                package app

                import org.springframework.stereotype.Service

                @Service
                class Accounts {
                    fn count() -> Int = 0
                }
                """);
        String java = translation(file);
        assertTrue(java, java.contains("@Service public class Accounts"));
    }

    public void testReadsResultsValidatorsTargetsAndExceptionsAsJavacDoes() {
        myFixture.addClass("package org.jspecify.annotations; public @interface NullMarked {}");
        myFixture.addClass("package checks; public @interface NonNull {}");
        myFixture.addClass("""
                package checks;

                public final class Checks {
                    public static <T> T notNull(T value, String message) { return value; }

                    public static String text(String value) { return value; }

                    public static String trimmed(@NonNull String value) { return value; }

                    public static int count(int value) { return value; }

                    public static String[] parts(String text) { return new String[0]; }
                }
                """);
        myFixture.addFileToProject("marked/package-info.java", "@org.jspecify.annotations.NullMarked\npackage marked;\n");
        myFixture.addClass("package marked; public final class Checks { public static <T> T notNull(T value) { return value; } }");
        myFixture.addClass("""
                package marks;

                import java.lang.annotation.ElementType;
                import java.lang.annotation.Target;
                import static java.lang.annotation.ElementType.PARAMETER;

                @Target({ElementType.FIELD, ElementType.METHOD})
                public @interface Both {}

                @Target(PARAMETER)
                @interface Param {}

                @interface Anywhere {}
                """);
        myFixture.addClass("""
                package io;

                import java.io.FileNotFoundException;
                import java.io.IOException;

                public interface Source {
                    String read() throws IOException, FileNotFoundException;

                    void reset() throws InterruptedException;

                    void skip(int count) throws IllegalStateException;
                }
                """);
        myFixture.addClass("""
                package io;

                public abstract class Base {
                    public abstract Object next() throws java.io.IOException;

                    public final void close() throws java.io.IOException {}
                }
                """);
        myFixture.addClass("""
                package io;

                public class Narrow extends Base {
                    @Override
                    public String next() throws java.io.FileNotFoundException { return ""; }
                }
                """);
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", "package app\n");
        JavaClasses classes = PsiJavaClasses.of(file);
        assertInstanceOf(classes, PsiJavaClasses.class);
        assertEquals("", classes.validated("checks.Checks", "notNull", 2));
        assertEquals("java.lang.String", classes.validated("checks.Checks", "text", 1));
        assertNull(classes.validated("checks.Checks", "trimmed", 1));
        assertNull(classes.validated("checks.Checks", "count", 1));
        assertNull(classes.validated("marked.Checks", "notNull", 1));
        assertEquals("java.lang.String", classes.result("checks.Checks", "text", 1));
        assertEquals("int", classes.result("checks.Checks", "count", 1));
        assertEquals("java.lang.String[]", classes.result("checks.Checks", "parts", 1));
        assertNull(classes.result("checks.Checks", "notNull", 2));
        assertEquals("java.lang.String", classes.result("io.Narrow", "next", 0));
        assertEquals(List.of("FIELD", "METHOD"), classes.targets("marks.Both"));
        assertEquals(List.of("PARAMETER"), classes.targets("marks.Param"));
        assertEquals(JavaClasses.DECLARATIONS, classes.targets("marks.Anywhere"));
        assertNull(classes.targets("checks.Checks"));
        assertEquals(List.of("java.io.IOException"), classes.thrown("io.Source", "read", 0));
        assertEquals(List.of("java.lang.InterruptedException"), classes.thrown("io.Source", "reset", 0));
        assertEquals(List.of(), classes.thrown("io.Source", "skip", 1));
        assertNull(classes.thrown("io.Source", "read", 1));
        assertEquals(List.of("java.io.FileNotFoundException"), classes.thrown("io.Narrow", "next", 0));
        assertNull(classes.thrown("io.Narrow", "close", 0));
    }

    public void testPutsTheAnnotationOfAClassParameterWhereItsTargetAllows() {
        myFixture.addClass("""
                package marks;

                @java.lang.annotation.Target(java.lang.annotation.ElementType.PARAMETER)
                public @interface Param {}
                """);
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Form.axl", """
                package app

                import marks.Param

                class Form(@Param val name: String)
                """);
        String java = translation(file);
        assertTrue(java, java.contains("(@Param String name)"));
        assertFalse(java, java.contains("@Param public final String name"));
    }

    public void testKeepsTheClassesOfAModuleUntilItsRootsChange() {
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", "package app\n");
        JavaClasses first = PsiJavaClasses.of(file);
        assertInstanceOf(first, PsiJavaClasses.class);
        assertSame(first, PsiJavaClasses.of(file));
        assertNull(first.shape("lib.Option"));
        addLibrary();
        JavaClasses second = PsiJavaClasses.of(file);
        assertNotSame(first, second);
        assertEquals(List.of("lib.Option.Some", "lib.Option.None"), second.shape("lib.Option").permitted());
        assertEquals(List.of("LOW", "MID", "HIGH"), second.shape("lib.Level").constants());
    }

    public void testExplicitResultCallbackContextUsesMethodTypeVariables() {
        myFixture.addFileToProject("sample/Calls.java", """
                package sample;
                public class Calls {
                    public interface Step<T> { T get(); }
                    public static <R> R run(Step<R> step) { return step.get(); }
                }
                """);
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", """
                package app
                import sample.Calls
                fn parse(text: String) -> Result<Int,String> = attempt Integer.parseInt(text) else "bad"
                fn run() -> Result<Int,String> = Calls.run<Result<Int,String>>({ ->
                    val number = try parse("2")
                    return Ok(number)
                })
                """);
        assertEquals(List.of(0), PsiJavaClasses.of(file).lambdaResultTypeParameters("sample.Calls", "run", 1, 0, 0, 1));
        assertTrue(translation(file).contains("Attempts.propagate"));
        myFixture.configureFromExistingVirtualFile(file.getVirtualFile());
        assertEquals(List.of(), errors());
        myFixture.configureByText("Bad.axl", """
                package app
                import sample.Calls
                fn parse(text: String) -> Result<Int,String> = attempt Integer.parseInt(text) else "bad"
                fn run() -> Int = Calls.run<Int>({ ->
                    val number = try parse("2")
                    return number
                })
                """);
        assertTrue(errors().toString(), errors().stream().anyMatch(e -> e.contains("the lambda would have to return a `Result`")));
    }

    public void testReadsResultCallbackVariablesAndNullableBinaryContracts() {
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Query.axl", "package app\n");
        JavaClasses before = PsiJavaClasses.of(file);
        assertEquals(List.of(), before.lambdaResultTypeParameters("lib.CallbackLibrary", "run", 1, 0, 0, 1));
        addLibrary();
        JavaClasses classes = PsiJavaClasses.of(file);
        assertNotSame(before, classes);
        String owner = "lib.CallbackLibrary";
        for (String method : List.of("run", "child", "chosen", "shadow")) {
            assertEquals(method, List.of(0), classes.lambdaResultTypeParameters(owner, method, 1, 0, 0, 1));
        }
        for (String method : List.of("maybe", "nullable", "covariant", "nested", "receiver", "nullableChild")) {
            assertEquals(method, List.of(-1), classes.lambdaResultTypeParameters(owner, method, 1, 0, 0, 1));
        }
        assertEquals(List.of(0), classes.lambdaResultTypeParameters(owner, "nullableInput", 1, 0, 1, 1));
        assertEquals(List.of(-1, 0), classes.lambdaResultTypeParameters(owner, "overloaded", 1, 0, 0, 1).stream().sorted().toList());
        assertEquals(List.of(1), classes.lambdaResultTypeParameters(owner, "second", 2, 1, 0, 2));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(owner, "generic", 1, 0, 0, 1));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(owner, "many", 2, 0, 0, 1));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(owner, "hidden", 1, 0, 0, 1));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(owner, "run", 1, 0, 1, 1));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(owner, "run", 1, 0, 0, 2));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(owner, "run", 1, -1, 0, 1));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(owner, "run", 1, 1, 0, 1));
    }

    public void testKeepsNullableCallbackResultsFromJavaSourcesUnknown() {
        myFixture.addFileToProject("sample/Returns.java", """
                package sample;
                import java.lang.annotation.*;
                public class Returns {
                    @Target({ElementType.TYPE_USE, ElementType.METHOD}) @Retention(RetentionPolicy.CLASS)
                    public @interface Nullable {}
                    public interface Step<T> { T get(); }
                    public interface Maybe<T> { @Nullable T get(); }
                    public interface Child<T> extends Step<@Nullable T> {}
                    public interface Function<A,B> { B apply(A value); }
                    public static <R> R inherited(Child<R> source) { throw new UnsupportedOperationException(); }
                    public static <R> R input(Function<@Nullable String,R> source) { throw new UnsupportedOperationException(); }
                    public static <R> R run(Step<R> source) { throw new UnsupportedOperationException(); }
                    public static <R> R maybe(Maybe<R> source) { throw new UnsupportedOperationException(); }
                    public static <R> R nullable(Step<@Nullable R> source) { throw new UnsupportedOperationException(); }
                    public static <R> R covariant(Step<? extends @Nullable R> source) { throw new UnsupportedOperationException(); }
                }
                """);
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Query.axl", "package app\n");
        JavaClasses classes = PsiJavaClasses.of(file);
        // Query the projected qualifier before any other method/annotation lookup warms PSI.
        for (String name : List.of("nullable", "covariant", "inherited", "maybe")) {
            assertEquals(name, List.of(-1), classes.lambdaResultTypeParameters("sample.Returns", name, 1, 0, 0, 1));
        }
        assertEquals(List.of(0), classes.lambdaResultTypeParameters("sample.Returns", "run", 1, 0, 0, 1));
        assertEquals(List.of(0), classes.lambdaResultTypeParameters("sample.Returns", "input", 1, 0, 1, 1));
    }

    public void testRefreshesCallbackContextAfterJavaSourceEdit() {
        String original = """
                package sample;
                public class Changing {
                    public interface Step<T> { T get(); }
                    public static <R> R run(Step<R> step) { throw new UnsupportedOperationException(); }
                }
                """;
        var source = myFixture.addFileToProject("sample/Changing.java", original);
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Query.axl", "package app\n");
        JavaClasses first = PsiJavaClasses.of(file);
        assertEquals(List.of(0), first.lambdaResultTypeParameters("sample.Changing", "run", 1, 0, 0, 1));
        var document = PsiDocumentManager.getInstance(getProject()).getDocument(source);
        assertNotNull(document);
        WriteCommandAction.runWriteCommandAction(getProject(), () -> {
            document.setText(original.replace("Step<R> step", "Step<String> step"));
            PsiDocumentManager.getInstance(getProject()).commitDocument(document);
        });
        JavaClasses second = PsiJavaClasses.of(file);
        assertNotSame(first, second);
        assertEquals(List.of(-1), second.lambdaResultTypeParameters("sample.Changing", "run", 1, 0, 0, 1));
    }

    public void testRecognizesJdkResultCallbacksOutsideAModule() {
        AxlFile file = (AxlFile) PsiFileFactory.getInstance(getProject()).createFileFromText("Main.axl", AxlFileType.INSTANCE, """
                package app
                import java.util.concurrent.CompletableFuture
                fn parse(text: String) -> Result<Int,String> = attempt Integer.parseInt(text) else "bad"
                fn run() -> Result<Int,String> = CompletableFuture.supplyAsync<Result<Int,String>>({ ->
                    val number = try parse("2")
                    return Ok(number)
                }).join()
                """);
        assertSame(ReflectedClasses.JDK, PsiJavaClasses.of(file));
        assertTrue(translation(file).contains("Attempts.propagate"));
    }

    public void testReadsTheParametersOfLambdasAsJavacDoes() {
        addStreamTypes();
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", "package app\n");
        JavaClasses classes = PsiJavaClasses.of(file);
        JavaClasses.TypeTerm element = new JavaClasses.TypeTerm("", 0, List.of());
        JavaClasses.TypeTerm unknown = JavaClasses.TypeTerm.UNKNOWN;
        // Pred<? super T>, a type parameter of the class
        assertEquals(List.of(List.of(element)), classes.lambdaParameters("par.Stream", "anyMatch", 1, 0, 1));
        // declared by Base<E>, seen through Stream<T>
        assertEquals(List.of(List.of(element)), classes.lambdaParameters("par.Stream", "filter", 1, 0, 1));
        // a type parameter of the method is not known, one of the class is
        assertEquals(List.of(List.of(element, unknown)), classes.lambdaParameters("par.Stream", "thenCombine", 2, 1, 2));
        assertEquals(List.of(List.of(element)), classes.lambdaParameters("par.Stream", "map", 1, 0, 1));
        // Order<? super T> has an abstract equals, which is not what a lambda implements
        assertEquals(List.of(List.of(element, element)), classes.lambdaParameters("par.Stream", "sort", 1, 0, 2));
        // the constructors, and an index that is not a lambda
        assertEquals(List.of(List.of(element, element)), classes.lambdaParameters("par.Stream", "<init>", 1, 0, 2));
        assertEquals(List.of(List.of(element)), classes.lambdaParameters("par.Stream", "<init>", 2, 1, 1));
        assertEquals(List.of(), classes.lambdaParameters("par.Stream", "<init>", 2, 0, 1));
        // a class of the signature, a wildcard without a bound, a raw interface
        assertEquals(List.of(List.of(new JavaClasses.TypeTerm("java.util.List", -1, List.of(element)))),
                classes.lambdaParameters("par.Stream", "nested", 1, 0, 1));
        JavaClasses.TypeTerm object = new JavaClasses.TypeTerm("java.lang.Object", -1, List.of());
        assertEquals(List.of(List.of(object)), classes.lambdaParameters("par.Stream", "unbounded", 1, 0, 1));
        assertEquals(List.of(List.of(object)), classes.lambdaParameters("par.Stream", "raw", 1, 0, 1));
        // primitive parameters, no functional interface of that many parameters, static methods, varargs, other classes
        assertEquals(List.of(List.of(unknown)), classes.lambdaParameters("par.Stream", "primitive", 1, 0, 1));
        assertEquals(List.of(), classes.lambdaParameters("par.Stream", "each", 1, 0, 1));
        assertEquals(List.of(), classes.lambdaParameters("par.Stream", "anyMatch", 1, 0, 2));
        assertEquals(List.of(), classes.lambdaParameters("par.Stream", "fixed", 1, 0, 1));
        assertEquals(List.of(), classes.lambdaParameters("par.Stream", "many", 1, 0, 1));
        assertEquals(List.of(), classes.lambdaParameters("par.NoSuchClass", "anyMatch", 1, 0, 1));
        // both methods of that name and arity, and a library read from class files
        assertEquals(List.of(List.of(element)), classes.lambdaParameters("par.Stream", "run", 1, 0, 1));
        addLibrary();
        JavaClasses library = PsiJavaClasses.of(file);
        assertEquals(List.of(List.of(element)), library.lambdaParameters("lib.Chain", "anyMatch", 1, 0, 1));
        assertEquals(List.of(List.of(element)), library.lambdaParameters("lib.Chain", "filter", 1, 0, 1));
        assertEquals(List.of(List.of(element, unknown)), library.lambdaParameters("lib.Chain", "combine", 2, 1, 2));
        assertEquals(List.of(List.of(element)), library.lambdaParameters("lib.Chain", "<init>", 1, 0, 1));
    }

    public void testReadsTheResultsOfMethodsInTermsOfTheTypeParameters() {
        addStreamTypes();
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", "package app\n");
        JavaClasses classes = PsiJavaClasses.of(file);
        JavaClasses.TypeTerm element = new JavaClasses.TypeTerm("", 0, List.of());
        JavaClasses.TypeTerm unknown = JavaClasses.TypeTerm.UNKNOWN;
        // a type parameter of the class, declared by Base<E> and seen through Stream<T>
        assertEquals(element, classes.resultTerm("par.Stream", "get", 0));
        assertEquals(element, classes.resultTerm("par.Stream", "first", 0));
        // a class with the type parameter in its arguments
        JavaClasses.TypeTerm entry = new JavaClasses.TypeTerm("java.util.Map.Entry", -1,
                List.of(new JavaClasses.TypeTerm("java.lang.String", -1, List.of()), element));
        assertEquals(new JavaClasses.TypeTerm("java.util.Set", -1, List.of(entry)), classes.resultTerm("par.Stream", "pairs", 0));
        // a type parameter of the method is unknown inside the result, an array, a primitive type and varargs altogether
        assertEquals(new JavaClasses.TypeTerm("java.util.Optional", -1, List.of(unknown)), classes.resultTerm("par.Stream", "maybe", 1));
        assertEquals(new JavaClasses.TypeTerm("par.Stream", -1, List.of(unknown)), classes.resultTerm("par.Stream", "map", 1));
        assertEquals(unknown, classes.resultTerm("par.Stream", "names", 0));
        assertEquals(unknown, classes.resultTerm("par.Stream", "number", 0));
        assertEquals(unknown, classes.resultTerm("par.Stream", "count", 0));
        assertEquals(unknown, classes.resultTerm("par.Stream", "all", 1));
        // none of that name or arity, a static method, no such class
        assertEquals(unknown, classes.resultTerm("par.Stream", "nothing", 0));
        assertEquals(unknown, classes.resultTerm("par.Stream", "get", 1));
        assertEquals(unknown, classes.resultTerm("par.Stream", "single", 2));
        assertEquals(unknown, classes.resultTerm("par.NoSuchClass", "get", 0));
        addLibrary();
        JavaClasses library = PsiJavaClasses.of(file);
        assertEquals(element, library.resultTerm("lib.Chain", "first", 0));
    }

    public void testReadsTheResultsOfGenericStaticMethodsInTermsOfTheirTypeParameters() {
        addStreamTypes();
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", "package app\n");
        JavaClasses classes = PsiJavaClasses.of(file);
        JavaClasses.TypeTerm first = new JavaClasses.TypeTerm("", 0, List.of());
        JavaClasses.TypeTerm second = new JavaClasses.TypeTerm("", 1, List.of());
        JavaClasses.GenericResult merging = classes.staticResultTerm("par.Stream", "merging", 2);
        JavaClasses.TypeTerm stream = new JavaClasses.TypeTerm("par.Stream", -1, List.of(first));
        assertEquals(new JavaClasses.TypeTerm("par.Merge", -1,
                List.of(first, new JavaClasses.TypeTerm("java.util.List", -1, List.of(second)), stream)), merging.result());
        assertEquals(List.of(first, new JavaClasses.TypeTerm("java.util.List", -1, List.of(second))), merging.parameters());
        assertEquals(2, merging.typeParameters());
        JavaClasses.GenericResult single = classes.staticResultTerm("par.Stream", "single", 2);
        assertEquals(stream, single.result());
        assertEquals(1, single.typeParameters());
        assertEquals(List.of(first, first), single.parameters());
        // several overloads of that arity, varargs, no type parameters, an instance method, none of that arity, no such class
        assertNull(classes.staticResultTerm("par.Stream", "several", 1));
        assertNull(classes.staticResultTerm("par.Stream", "all", 1));
        assertNull(classes.staticResultTerm("par.Stream", "fixed", 1));
        assertNull(classes.staticResultTerm("par.Stream", "get", 0));
        assertNull(classes.staticResultTerm("par.Stream", "single", 1));
        assertNull(classes.staticResultTerm("par.Stream", "nothing", 0));
        assertNull(classes.staticResultTerm("par.NoSuchClass", "single", 2));
    }

    public void testReadsOverridableMethodsWithTheirResultsAndWildcards() {
        addStreamTypes();
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", "package app\n");
        JavaClasses classes = PsiJavaClasses.of(file);
        List<JavaClasses.OverridableMethod> methods = classes.overridable("par.Stream");
        assertEquals(new JavaClasses.OverridableMethod("hook", List.of("java.util.List", "java.util.Map", "java.util.List", "java.util.List"),
                List.of(false, false, false, false), "void", List.of(List.of("extends java.lang.Number"), List.of("", "super"), List.of("?"), List.of("extends"))),
                method(methods, "hook"));
        assertEquals(new JavaClasses.OverridableMethod("thenCombine", List.of("par.Stream", "par.Merge"), List.of(false, false), "java.lang.Object",
                List.of(List.of(), List.of("super", "super", "extends"))), method(methods, "thenCombine"));
        assertEquals("par.Stream", method(methods, "map").result());
        assertEquals("int[]", method(methods, "ints").result());
        assertEquals("java.lang.String[]", method(methods, "names").result());
        assertEquals("java.lang.Number", method(methods, "number").result());
        assertEquals("java.lang.Comparable", method(methods, "largest").result());
        assertEquals("par.Stream.Entry", method(methods, "entry").result());
        assertEquals("java.lang.Object", method(methods, "get").result());
        assertEquals("void", method(methods, "old").result());
        // a method that has the erased parameters of another one is no override of it
        assertNotNull(method(methods, "filter"));
        assertNotNull(method(methods, "anyMatch"));
        assertEquals(List.of("par.Fn", "int"), methods.stream().filter(m -> m.name().equals("run") && m.parameters().size() == 2)
                .findFirst().orElseThrow().parameters());
        // a final method is not overridable and hides what it overrides: Enum.compareTo, a record's equals
        assertNull(method(methods, "sealed"));
        myFixture.addClass("package par; public enum Level { LOW }");
        myFixture.addClass("package par; public record Dot(int x) {}");
        assertEquals(List.of("toString"), PsiJavaClasses.of(file).overridable("par.Level").stream().map(JavaClasses.OverridableMethod::name).toList());
        assertEquals(List.of("x"), PsiJavaClasses.of(file).overridable("par.Dot").stream().map(JavaClasses.OverridableMethod::name).toList());
    }

    public void testImportsAndInheritsOverloadsVisibleFromEachPackage() {
        myFixture.addClass("""
                package sample;
                public interface Named {
                    static void pick(double x) {}
                    default void pick(float... values) {}
                }
                """);
        myFixture.addClass("""
                package sample;
                public class Base {
                    static void pick(String key, Object... values) {}
                    protected static void pick(boolean flag) {}
                    public static void pick(int... values) {}
                    protected void pick(byte... values) {}
                    void pick(short... values) {}
                    public void pick(String... values) {}
                }
                """);
        myFixture.addClass("""
                package sample;
                public class Api extends Base implements Named {
                    public static void pick(int[] values) {}
                    public static void pick(long n) {}
                    private static void pick(char x) {}
                    private void pick(double... values) {}
                    public void pick(String[] values) {}
                }
                """);
        myFixture.addClass("package other; public class Middle extends sample.Api {}");
        myFixture.addClass("package sample; public class Leaf extends other.Middle {}");
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", "package app\n");
        JavaClasses classes = PsiJavaClasses.of(file);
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

    public void testReadsTheMethodsAClassHasAsJavacDoes() {
        addStreamTypes();
        myFixture.addClass("package par; public interface Make { static Make none() { return null; } void run(); }");
        myFixture.addClass("package par; public abstract class Made implements Make { public void run() {} }");
        AxlFile file = (AxlFile) myFixture.addFileToProject("app/Main.axl", "package app\n");
        JavaClasses classes = PsiJavaClasses.of(file);
        // a class without constructors has the default one, public like the class
        assertEquals(List.of(new JavaClasses.Signature(List.of(), false)), classes.signatures("par.Base", "<init>"));
        assertEquals(List.of(), classes.signatures("par.Make", "<init>"));
        // the static methods of an interface are not inherited, and what is overridden counts once
        assertEquals(List.of(new JavaClasses.Signature(List.of(), false, true)), classes.signatures("par.Made", "run"));
        assertEquals(List.of(), classes.signatures("par.Made", "none"));
        assertEquals(List.of(new JavaClasses.Signature(List.of(), false, false)), classes.signatures("par.Make", "none"));
        assertEquals(List.of(new JavaClasses.Signature(List.of("par.Pred"), false, true)), classes.signatures("par.Stream", "filter"));
        assertEquals(List.of(new JavaClasses.Signature(List.of("par.Pred[]"), true, true)), classes.signatures("par.Stream", "many"));
        assertEquals(List.of(), classes.signatures("par.Stream", "many", true));
        assertEquals(classes.signatures("par.Make", "none"), classes.signatures("par.Make", "none", true));
    }

    private static JavaClasses.OverridableMethod method(List<JavaClasses.OverridableMethod> methods, String name) {
        return methods.stream().filter(m -> m.name().equals(name)).findFirst().orElse(null);
    }

    /** Functional interfaces and a class that takes them, as a stream class of a library does. */
    private void addStreamTypes() {
        myFixture.addClass("package par; public interface Pred<T> { boolean test(T value); }");
        myFixture.addClass("package par; public interface Fn<T, R> { R apply(T value); }");
        myFixture.addClass("package par; public interface Merge<A, B, C> { C merge(A first, B second); }");
        myFixture.addClass("package par; public interface Order<T> { int compare(T a, T b); boolean equals(Object other); }");
        myFixture.addClass("package par; public interface Two { void a(); void b(); }");
        myFixture.addClass("package par; public interface Ints { boolean test(int value); }");
        myFixture.addClass("package par; public interface Sink<T> extends Pred<T> {}");
        myFixture.addClass("""
                package par;

                public class Base<E> {
                    public void filter(Pred<? super E> test) {}

                    public E first() { return null; }

                    protected int[] ints() { return null; }

                    public <X extends Comparable<X>> X largest(java.util.List<X> xs) { return null; }

                    public void run(Fn<E, E> step) {}

                    public void run(Fn<E, E> step, int times) {}

                    public final void sealed() {}
                }
                """);
        myFixture.addClass("""
                package par;

                import java.util.List;
                import java.util.Map;

                public class Stream<T> extends Base<T> {
                    public Stream(Order<? super T> order) {}

                    public Stream(Order<? super T> order, Fn<T, String> naming) {}

                    public boolean anyMatch(Pred<? super T> test) { return false; }

                    public <R> Stream<R> map(Fn<? super T, ? extends R> mapping) { return null; }

                    public <U, V> V thenCombine(Stream<U> other, Merge<? super T, ? super U, ? extends V> merge) { return null; }

                    public void sort(Order<? super T> order) {}

                    public void each(Two both) {}

                    public static boolean fixed(Pred<String> test) { return false; }

                    public void many(Pred<String>... tests) {}

                    public void raw(Pred test) {}

                    public void primitive(Ints test) {}

                    public void sink(Sink<? extends T> sink) {}

                    public void nested(Fn<List<? super T>, T[]> mapping) {}

                    public void unbounded(Pred<?> test) {}

                    public T get() { return null; }

                    public java.util.Set<Map.Entry<String, T>> pairs() { return null; }

                    public <Q> java.util.Optional<Q> maybe(Fn<T, Q> mapping) { return null; }

                    public int count() { return 0; }

                    public static <A, B> Merge<A, java.util.List<B>, Stream<A>> merging(A first, java.util.List<B> rest) { return null; }

                    public static <A> Stream<A> single(A first, A second) { return null; }

                    public static <A> Stream<A> several(A only) { return null; }

                    public static <A> Stream<A> several(List<A> only) { return null; }

                    public static <A> Stream<A> all(A... all) { return null; }

                    public String[] names() { return null; }

                    public <Z extends Number> Z number() { return null; }

                    public void run(Fn<T, T> step) {}

                    protected void hook(List<? extends Number> numbers, Map<String, ? super T> sink, List<?> any, List<? extends T> own) {}

                    public static class Entry {}

                    public Entry entry() { return null; }

                    @Deprecated public void old() {}
                }
                """);
    }

    public void testReadsTheJdkOutsideAModule() {
        AxlFile file = (AxlFile) PsiFileFactory.getInstance(getProject()).createFileFromText("Main.axl", AxlFileType.INSTANCE, "package app\n");
        assertSame(ReflectedClasses.JDK, PsiJavaClasses.of(file));
    }

    private static String translation(AxlFile file) {
        return Translator.translate(file.sourcePath(), file.getName(), file.getText(), TranslationOptions.of(file)).unit().javaSource();
    }

    private List<String> errors() {
        return myFixture.doHighlighting().stream().filter(h -> h.getSeverity() == HighlightSeverity.ERROR)
                .map(h -> h.getDescription()).toList();
    }

    /** Puts the jar of src/testLibrary on the module's classpath for the test. */
    private void addLibrary() {
        Path jar = TestLibrary.jar();
        PsiTestUtil.addLibrary(getTestRootDisposable(), getModule(), "lib", jar.getParent() + "/", jar.getFileName().toString());
    }
}
