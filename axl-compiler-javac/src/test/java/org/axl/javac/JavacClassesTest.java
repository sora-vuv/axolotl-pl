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
