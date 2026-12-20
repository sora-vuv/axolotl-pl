package org.axl.compiler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReflectedClassesTest {

    sealed interface Option<T> permits Some, None {}

    record Some<T>(boolean present, T value) implements Option<T> {}

    record None<T>(boolean present) implements Option<T> {}

    public static final class Checks {
        public static String text(String value) {
            return value;
        }

        public static int length(String value) {
            return value.length();
        }
    }

    @Retention(RetentionPolicy.RUNTIME)
    @interface Plain {}

    private final JavaClasses classes = ReflectedClasses.JDK;

    public static class Generic<T> {
        @SuppressWarnings("unchecked")
        public T choose(T... values) { return values[0]; }
    }

    public static class Strings extends Generic<String> {
        @Override
        public String choose(String[] values) { return values[0]; }
    }

    static class Hidden {
        public String pick(Object... values) { return ""; }
    }

    public static class Visible extends Hidden {}

    @Test
    void aVisibilityBridgeKeepsTheInheritedVararg() {
        assertEquals(List.of(new JavaClasses.Signature(List.of("java.lang.Object[]"), true, false)),
                classes.inheritedSignatures(Visible.class.getCanonicalName(), "pick", "other"));
    }

    @Test
    void aBridgeHidesTheErasedVararg() {
        assertEquals(List.of(new JavaClasses.Signature(List.of("java.lang.String[]"), false, false)),
                classes.inheritedSignatures(Strings.class.getCanonicalName(), "choose", "other"));
    }

    public interface Named {
        static void pick(double x) {}
        default void pick(float... values) {}
    }

    public static class Base {
        static void pick(String key, Object... values) {}
        protected static void pick(boolean flag) {}
        public static void pick(int... values) {}
        protected void pick(byte... values) {}
        void pick(short... values) {}
        public void pick(String... values) {}
    }

    public static class Api extends Base implements Named {
        static { if (true) { throw new AssertionError("metadata must not initialize a class"); } }
        public static void pick(int[] values) {}
        public static void pick(long n) {}
        private static void pick(char x) {}
        private void pick(double... values) {}
        public void pick(String[] values) {}
    }

    @Test
    void importsAndInheritsOverloadsVisibleFromEachPackage() {
        String owner = Api.class.getCanonicalName();
        var local = new JavaClasses.Signature(List.of("java.lang.String", "java.lang.Object[]"), true, true);
        var flag = new JavaClasses.Signature(List.of("boolean"), false, true);
        var same = classes.importedSignatures(owner, "pick", Api.class.getPackageName());
        assertEquals(4, same.size());
        assertTrue(same.contains(local));
        assertTrue(same.contains(flag));
        var other = classes.importedSignatures(owner, "pick", "other");
        assertEquals(2, other.size());
        assertTrue(other.contains(new JavaClasses.Signature(List.of("int[]"), false, true)));
        assertTrue(other.contains(new JavaClasses.Signature(List.of("long"), false, true)));
        assertFalse(classes.signatures(owner, "pick", true).contains(local));

        var defaults = new JavaClasses.Signature(List.of("float[]"), true, true);
        assertEquals(List.of(defaults), classes.inheritedSignatures(Named.class.getCanonicalName(), "pick", "other"));
        var away = classes.inheritedSignatures(owner, "pick", "other");
        assertEquals(6, away.size());
        assertTrue(away.containsAll(other));
        assertTrue(away.containsAll(List.of(defaults, flag,
                new JavaClasses.Signature(List.of("byte[]"), true, true),
                new JavaClasses.Signature(List.of("java.lang.String[]"), false, true))));
        var home = classes.inheritedSignatures(owner, "pick", Api.class.getPackageName());
        assertEquals(8, home.size());
        assertTrue(home.containsAll(away));
        assertTrue(home.contains(local));
        assertTrue(home.contains(new JavaClasses.Signature(List.of("short[]"), true, true)));
    }

    @FunctionalInterface
    public interface Confirmed { String apply(String value); default int size() { return 1; } }

    public interface Unconfirmed { String apply(String value); }

    public static class Parent { public double inherited; }

    public static final class Fields<T> extends Parent {
        static { if (true) { throw new AssertionError("metadata must not initialize a class"); } }
        public double value;
        public Float boxed;
        public T variable;
        private double hidden;
    }

    @Test
    void readsOnlyDeclaredPublicFieldsWithoutInitializingTheClass() {
        String owner = Fields.class.getCanonicalName();
        assertEquals("double", classes.fieldType("java.lang.Double", "NaN"));
        assertEquals("double", classes.fieldType(owner, "value"));
        assertEquals("java.lang.Float", classes.fieldType(owner, "boxed"));
        for (String name : List.of("inherited", "hidden", "variable", "missing")) {
            assertNull(classes.fieldType(owner, name), name);
        }
    }

    @Test
    void confirmsOnlyValidatedFunctionalInterfacesInReflectionFallback() {
        assertTrue(classes.functionalInterface("java.util.function.Function"));
        assertTrue(classes.functionalInterface(Confirmed.class.getCanonicalName()));
        assertFalse(classes.functionalInterface(Unconfirmed.class.getCanonicalName()));
        assertFalse(classes.functionalInterface("java.lang.String"));
        assertFalse(classes.functionalInterface("java.lang.FunctionalInterface"));
        assertFalse(classes.functionalInterface("missing.Type"));
    }

    public static final class ForeignCallbacks {
        static { if (true) { throw new AssertionError("metadata must not initialize a class"); } }
        public static <R> R run(java.util.function.Supplier<R> source) { return source.get(); }
    }

    @Test
    void readsOnlyPlatformCallbackResultVariablesWithoutInitializingApplicationClasses() {
        String futures = "java.util.concurrent.CompletableFuture";
        assertEquals(List.of(0), classes.lambdaResultTypeParameters(futures, "supplyAsync", 1, 0, 0, 1));
        assertEquals(List.of(0), classes.lambdaResultTypeParameters(futures, "thenApply", 1, 0, 1, 1));
        assertEquals(List.of(0), classes.lambdaResultTypeParameters(futures, "handle", 1, 0, 2, 1));
        assertEquals(List.of(1), classes.lambdaResultTypeParameters(futures, "thenCombine", 2, 1, 2, 2));
        assertEquals(List.of(-1), classes.lambdaResultTypeParameters(futures, "thenCompose", 1, 0, 1, 1));
        assertEquals(List.of(-1), classes.lambdaResultTypeParameters("java.util.function.Function", "compose", 1, 0, 1, 1));
        assertEquals(List.of(0), classes.lambdaResultTypeParameters("java.util.function.Function", "andThen", 1, 0, 1, 1));
        assertEquals(List.of(0), classes.lambdaResultTypeParameters("java.util.Arrays", "parallelPrefix", 2, 1, 2, 1));
        assertEquals(List.of(0), classes.lambdaResultTypeParameters("java.util.Arrays", "setAll", 2, 1, 1, 1));
        assertEquals(List.of(1), classes.lambdaResultTypeParameters("java.util.Comparator", "comparing", 1, 0, 1, 2));
        assertEquals(List.of(-1), classes.lambdaResultTypeParameters("java.util.Collections", "sort", 2, 1, 2, 1));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(futures, "thenApply", 1, 0, 0, 1));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(futures, "thenApply", 1, 0, 1, 2));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(futures, "thenApply", 1, -1, 1, 1));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(futures, "thenApply", 1, 1, 1, 1));
        assertEquals(List.of(), classes.lambdaResultTypeParameters("missing.Type", "run", 1, 0, 0, 1));
        assertEquals(List.of(), classes.lambdaResultTypeParameters(ForeignCallbacks.class.getCanonicalName(), "run", 1, 0, 0, 1));
    }

    @Test
    void readsTheTargetsOfAnAnnotationType() {
        assertEquals(List.of("TYPE"), classes.targets("java.lang.FunctionalInterface"));
        assertTrue(classes.targets("java.lang.SafeVarargs").containsAll(List.of("CONSTRUCTOR", "METHOD")));
        assertEquals(JavaClasses.DECLARATIONS, classes.targets("org.axl.compiler.ReflectedClassesTest.Plain"));
        assertNull(classes.targets("java.lang.String"));
    }

    @Test
    void readsTheCheckedExceptionsThatAnOverrideMayThrow() {
        assertEquals(List.of("java.io.IOException"), classes.thrown("java.io.Reader", "read", 0));
        assertEquals(List.of("java.lang.Exception"), classes.thrown("java.lang.AutoCloseable", "close", 0));
        assertEquals(List.of(), classes.thrown("java.lang.Runnable", "run", 0));
        assertNull(classes.thrown("java.lang.Runnable", "run", 1));
    }

    @Test
    void readsTheWildcardsAndCharsOfTheMethodsASubclassOverrides() {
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

    @Test
    void readsTheTypeParametersAndSupertypesOfAJdkClass() {
        JavaClasses.ClassShape list = classes.shape("java.util.ArrayList");
        assertEquals(List.of("E"), list.typeParameters());
        assertTrue(list.supertypes().contains(new JavaClasses.Supertype("java.util.List", List.of("E"))));
        assertFalse(list.isInterface());
        assertNull(classes.shape("java.util.NoSuchClass"));
    }

    @Test
    void readsNestedClassesByTheirCanonicalNames() {
        String some = "org.axl.compiler.ReflectedClassesTest.Some";
        JavaClasses.ClassShape shape = classes.shape(some);
        assertEquals(List.of("T"), shape.typeParameters());
        assertEquals(List.of("present", "value"), shape.components());
        assertTrue(shape.supertypes().contains(
                new JavaClasses.Supertype("org.axl.compiler.ReflectedClassesTest.Option", List.of("T"))));
        assertEquals(List.of(some, "org.axl.compiler.ReflectedClassesTest.None"),
                classes.shape("org.axl.compiler.ReflectedClassesTest.Option").permitted());
    }

    @Test
    void readsTheConstantsOfAnEnum() {
        assertEquals(List.of("NANOSECONDS", "MICROSECONDS", "MILLISECONDS", "SECONDS", "MINUTES", "HOURS", "DAYS"),
                classes.shape("java.util.concurrent.TimeUnit").constants());
        assertEquals(List.of(), classes.shape("java.util.ArrayList").constants());
    }

    @Test
    void tellsWhereAnInterfaceHasATypeVariable() {
        List<JavaClasses.MethodShape> methods = classes.methods("java.util.function.Function");
        assertTrue(methods.contains(new JavaClasses.MethodShape("apply", List.of(true), true)));
        assertEquals(List.of(), classes.methods("java.util.ArrayList"));
    }

    @Test
    void readsTheErasedParametersOfMethodsAndConstructors() {
        assertEquals(List.of(new JavaClasses.Signature(List.of("java.util.concurrent.CompletableFuture[]"), true)),
                classes.signatures("java.util.concurrent.CompletableFuture", "allOf"));
        assertTrue(classes.signatures("java.util.Arrays", "asList")
                .contains(new JavaClasses.Signature(List.of("T[]"), true)));
        List<JavaClasses.Signature> builders = classes.signatures("java.lang.ProcessBuilder", "<init>");
        assertTrue(builders.contains(new JavaClasses.Signature(List.of("java.util.List"), false)));
        assertTrue(builders.contains(new JavaClasses.Signature(List.of("java.lang.String[]"), true)));
        assertEquals(List.of(), classes.signatures("java.util.NoSuchClass", "of"));
        assertEquals(List.of(), classes.signatures("java.lang.String", "formatted", true));
        assertEquals(classes.signatures("java.lang.String", "format"), classes.signatures("java.lang.String", "format", true));
    }

    @Test
    void tellsWhichStaticMethodsGiveTheTypeOfTheirFirstParameter() {
        assertEquals("", classes.validated("java.util.Objects", "requireNonNull", 2));
        assertEquals("java.lang.String", classes.validated("org.axl.compiler.ReflectedClassesTest.Checks", "text", 1));
        assertNull(classes.validated("org.axl.compiler.ReflectedClassesTest.Checks", "length", 1));
        assertNull(classes.validated("java.util.Objects", "toString", 1));
        assertNull(classes.validated("java.util.Objects", "requireNonNull", 3));
    }

    @Test
    void readsTheAnnotationsKeptAtRunTime() {
        assertEquals(List.of("java.lang.annotation.Documented", "java.lang.annotation.Retention", "java.lang.annotation.Target"),
                classes.annotations("java.lang.FunctionalInterface").stream().sorted().toList());
        assertEquals(List.of(), classes.annotations("java.util.NoSuchClass"));
    }
}
