package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.sun.source.util.JavacTask;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClassfileTypesTest {
    @Test
    void binaryContractsKeepEveryAnnotationLocationAndOriginalSymbols(@TempDir Path tmp) throws Exception {
        Path source = tmp.resolve("Layouts.java");
        Files.writeString(source, """
                package binary;
                import java.util.*;
                import java.lang.annotation.*;
                import org.jspecify.annotations.*;
                public class Layouts<X extends @Nullable Object> {
                    @Target(ElementType.TYPE_USE) @Retention(RetentionPolicy.RUNTIME) public @interface Tag {}
                    public class Inner<Y> {}
                    public @Tag @NonNull List<@Nullable String> stored;
                    public @NonNull String @Nullable [] @NonNull [] matrix;
                    public @Nullable Layouts<@NonNull String>.@NonNull Inner<@Nullable String> storedOwner;
                    public @Tag @NonNull X scalar;
                    public static @Tag @NonNull List<@Nullable String> mixed() { return null; }
                    public static @NonNull String @Nullable [] @NonNull [] arrays() { return null; }
                    public static @NonNull List<@Nullable ? extends @NonNull List<@Nullable String>> wild() { return null; }
                    public @Nullable Layouts<@NonNull String>.@NonNull Inner<@Nullable String> owner() { return null; }
                    public @Tag Layouts.@NonNull Inner rawOwner() { return null; }
                    public static <T extends @Nullable Object> @Tag @NonNull T variable(@Tag @Nullable T value) { return null; }
                    public static <T extends @NonNull Runnable & @Tag @Nullable Comparable<@Nullable T>> T bounds() { return null; }
                    public static void params(@NonNull List<@Nullable String> value, @Tag @Nullable String @NonNull [] other) {}
                }
                """);
        String classpath = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        var compiler = ToolProvider.getSystemJavaCompiler();
        Path classes = Files.createDirectories(tmp.resolve("library"));
        assertEquals(0, compiler.run(null, null, null, "--release", "21", "-proc:none", "-classpath", classpath,
                "-d", classes.toString(), source.toString()));
        Path library = tmp.resolve("layouts.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        Path stub = tmp.resolve("Stub.java");
        Files.writeString(stub, "class Stub {}\n");
        try (var manager = compiler.getStandardFileManager(null, null, null)) {
            JavacTask task = (JavacTask) compiler.getTask(null, manager, null,
                    List.of("--release", "21", "-proc:none", "-processorpath", "",
                            "-classpath", library + java.io.File.pathSeparator + classpath),
                    null, manager.getJavaFileObjects(stub));
            task.parse();
            task.analyze();
            var api = task.getElements().getTypeElement("binary.Layouts");
            var types = task.getTypes();
            Map<String, ExecutableElement> methods = api.getEnclosedElements().stream()
                    .filter(element -> element.getKind() == ElementKind.METHOD).map(ExecutableElement.class::cast)
                    .collect(Collectors.toMap(method -> method.getSimpleName().toString(), method -> method));
            for (ExecutableElement method : methods.values()) {
                String original = layout(method.getReturnType());
                String restored = layout(ClassfileTypes.returned(method, types));
                assertEquals(restored, layout(ClassfileTypes.returned(method, types)), method.getSimpleName().toString());
                assertEquals(original, layout(method.getReturnType()), "changed original return symbol");
                for (int i = 0; i < method.getParameters().size(); i++) {
                    String parameter = layout(method.getParameters().get(i).asType());
                    String result = layout(ClassfileTypes.parameter(method, i, types));
                    assertEquals(result, layout(ClassfileTypes.parameter(method, i, types)));
                    assertEquals(parameter, layout(method.getParameters().get(i).asType()), "changed original parameter symbol");
                }
            }
            Map<String, VariableElement> fields = api.getEnclosedElements().stream()
                    .filter(element -> element.getKind() == ElementKind.FIELD).map(VariableElement.class::cast)
                    .collect(Collectors.toMap(field -> field.getSimpleName().toString(), field -> field));
            for (VariableElement field : fields.values()) {
                String original = layout(field.asType());
                String restored = layout(ClassfileTypes.field(field, types));
                assertEquals(restored, layout(ClassfileTypes.field(field, types)), field.getSimpleName().toString());
                assertEquals(original, layout(field.asType()), "changed original field symbol");
            }
            DeclaredType stored = (DeclaredType) ClassfileTypes.field(fields.get("stored"), types);
            assertQualifiers(stored, "Tag", "NonNull");
            assertQualifiers(stored.getTypeArguments().getFirst(), "Nullable");
            ArrayType matrix = (ArrayType) ClassfileTypes.field(fields.get("matrix"), types);
            assertQualifiers(matrix, "Nullable");
            assertQualifiers(matrix.getComponentType(), "NonNull");
            assertQualifiers(((ArrayType) matrix.getComponentType()).getComponentType(), "NonNull");
            DeclaredType storedOwner = (DeclaredType) ClassfileTypes.field(fields.get("storedOwner"), types);
            assertQualifiers(storedOwner, "NonNull");
            assertQualifiers(storedOwner.getTypeArguments().getFirst(), "Nullable");
            assertQualifiers(storedOwner.getEnclosingType(), "Nullable");
            assertQualifiers(((DeclaredType) storedOwner.getEnclosingType()).getTypeArguments().getFirst(), "NonNull");
            assertQualifiers(ClassfileTypes.field(fields.get("scalar"), types), "Tag", "NonNull");
            DeclaredType mixed = (DeclaredType) ClassfileTypes.returned(methods.get("mixed"), types);
            assertQualifiers(mixed, "Tag", "NonNull");
            assertQualifiers(mixed.getTypeArguments().getFirst(), "Nullable");
            ArrayType arrays = (ArrayType) ClassfileTypes.returned(methods.get("arrays"), types);
            assertQualifiers(arrays, "Nullable");
            ArrayType innerArray = (ArrayType) arrays.getComponentType();
            assertQualifiers(innerArray, "NonNull");
            assertQualifiers(innerArray.getComponentType(), "NonNull");
            DeclaredType wild = (DeclaredType) ClassfileTypes.returned(methods.get("wild"), types);
            assertQualifiers(wild, "NonNull");
            WildcardType wildcard = (WildcardType) wild.getTypeArguments().getFirst();
            assertQualifiers(wildcard, "Nullable");
            DeclaredType upper = (DeclaredType) wildcard.getExtendsBound();
            assertQualifiers(upper, "NonNull");
            assertQualifiers(upper.getTypeArguments().getFirst(), "Nullable");
            DeclaredType member = (DeclaredType) ClassfileTypes.returned(methods.get("owner"), types);
            assertQualifiers(member, "NonNull");
            assertQualifiers(member.getTypeArguments().getFirst(), "Nullable");
            DeclaredType owner = (DeclaredType) member.getEnclosingType();
            assertQualifiers(owner, "Nullable");
            assertQualifiers(owner.getTypeArguments().getFirst(), "NonNull");
            DeclaredType rawOwner = (DeclaredType) ClassfileTypes.returned(methods.get("rawOwner"), types);
            assertQualifiers(rawOwner, "NonNull");
            assertQualifiers(rawOwner.getEnclosingType(), "Tag");
            assertQualifiers(ClassfileTypes.returned(methods.get("variable"), types), "Tag", "NonNull");
            assertQualifiers(ClassfileTypes.parameter(methods.get("variable"), 0, types), "Tag", "Nullable");
            var bounds = ClassfileTypes.bounds(methods.get("bounds").getTypeParameters().getFirst(), types);
            assertEquals(2, bounds.size());
            assertQualifiers(bounds.get(0), "NonNull");
            assertQualifiers(bounds.get(1), "Tag", "Nullable");
            assertQualifiers(((DeclaredType) bounds.get(1)).getTypeArguments().getFirst(), "Nullable");
            assertQualifiers(ClassfileTypes.bounds(api.getTypeParameters().getFirst(), types).getFirst(), "Nullable");
            DeclaredType parameter = (DeclaredType) ClassfileTypes.parameter(methods.get("params"), 0, types);
            assertQualifiers(parameter, "NonNull");
            assertQualifiers(parameter.getTypeArguments().getFirst(), "Nullable");
            ArrayType other = (ArrayType) ClassfileTypes.parameter(methods.get("params"), 1, types);
            assertQualifiers(other, "NonNull");
            assertQualifiers(other.getComponentType(), "Tag", "Nullable");
        }
    }

    @Test
    void restoredSupertypesKeepIndicesReplacementRootsAndOriginalSymbols(@TempDir Path tmp) throws Exception {
        Path source = tmp.resolve("Projections.java");
        Files.writeString(source, """
                package binary;
                import java.util.*;
                import java.lang.annotation.*;
                import org.jspecify.annotations.*;
                public class Projections {
                    @Target(ElementType.TYPE_USE) @Retention(RetentionPolicy.CLASS) public @interface Tag {}
                    public static class Parent<X> {}
                    public interface First<X> {}
                    public interface Second<X> {}
                    public static class Edges<T> extends Parent<@Tag @Nullable T>
                        implements First<@NonNull T>, Second<List<@Nullable T>> {}
                    public interface Step<X> { X get(); }
                    public interface Hop<X> extends Step<X> {}
                    public interface Middle<X> extends Hop<@Nullable X> {}
                    public class Inner<Y> {}
                    public @Tag Projections.@NonNull Inner<List<@Nullable String>> value() { return null; }
                    public static class Replace<X> extends Parent<@Nullable X> {}
                }
                """);
        String cp = String.join(java.io.File.pathSeparator, RuntimeClasspath.entries().stream().map(Path::toString).toList());
        var compiler = ToolProvider.getSystemJavaCompiler();
        Path classes = Files.createDirectories(tmp.resolve("library"));
        assertEquals(0, compiler.run(null, null, null, "--release", "21", "-proc:none", "-classpath", cp,
                "-d", classes.toString(), source.toString()));
        Path library = tmp.resolve("projections.jar");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(library)); var files = Files.walk(classes)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                jar.putNextEntry(new JarEntry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, jar);
                jar.closeEntry();
            }
        }
        Path stub = tmp.resolve("Stub.java");
        Files.writeString(stub, "class Stub {}\n");
        try (var manager = compiler.getStandardFileManager(null, null, null)) {
            JavacTask task = (JavacTask) compiler.getTask(null, manager, null,
                    List.of("--release", "21", "-proc:none", "-processorpath", "",
                            "-classpath", library + java.io.File.pathSeparator + cp),
                    null, manager.getJavaFileObjects(stub));
            task.parse(); task.analyze();
            var elements = task.getElements();
            var types = task.getTypes();
            var preserving = ClassfileTypes.preservingTypes(task);
            assertNotNull(preserving);
            var edges = elements.getTypeElement("binary.Projections.Edges");
            String original = layout(edges.getSuperclass()) + edges.getInterfaces().stream().map(ClassfileTypesTest::layout).toList();
            var restored = ClassfileTypes.directSupertypes((DeclaredType) edges.asType(), types, preserving).stream()
                    .map(DeclaredType.class::cast).collect(Collectors.toMap(t -> t.asElement().getSimpleName().toString(), t -> t));
            assertQualifiers(restored.get("Parent").getTypeArguments().getFirst(), "Tag", "Nullable");
            assertQualifiers(restored.get("First").getTypeArguments().getFirst(), "NonNull");
            DeclaredType nested = (DeclaredType) restored.get("Second").getTypeArguments().getFirst();
            assertQualifiers(nested.getTypeArguments().getFirst(), "Nullable");
            assertEquals(original, layout(edges.getSuperclass()) + edges.getInterfaces().stream().map(ClassfileTypesTest::layout).toList());
            assertEquals(restored.values().stream().map(ClassfileTypesTest::layout).sorted().toList(),
                    ClassfileTypes.directSupertypes((DeclaredType) edges.asType(), types, preserving).stream()
                            .map(ClassfileTypesTest::layout).sorted().toList());
            var middle = elements.getTypeElement("binary.Projections.Middle");
            var first = ClassfileTypes.directSupertypes((DeclaredType) middle.asType(), types, preserving).stream()
                    .filter(t -> t instanceof DeclaredType d && d.asElement().getSimpleName().contentEquals("Hop"))
                    .map(DeclaredType.class::cast).findFirst().orElseThrow();
            var second = ClassfileTypes.directSupertypes(first, types, preserving).stream()
                    .filter(t -> t instanceof DeclaredType d && d.asElement().getSimpleName().contentEquals("Step"))
                    .map(DeclaredType.class::cast).findFirst().orElseThrow();
            assertQualifiers(first.getTypeArguments().getFirst(), "Nullable");
            assertQualifiers(second.getTypeArguments().getFirst(), "Nullable");
            var container = elements.getTypeElement("binary.Projections");
            var method = container.getEnclosedElements().stream().filter(e -> e.getSimpleName().contentEquals("value"))
                    .map(ExecutableElement.class::cast).findFirst().orElseThrow();
            TypeMirror value = ClassfileTypes.returned(method, types);
            String before = layout(value);
            var replace = elements.getTypeElement("binary.Projections.Replace");
            var applied = types.getDeclaredType(replace, value);
            DeclaredType parent = (DeclaredType) ClassfileTypes.directSupertypes(applied, types, preserving).getFirst();
            DeclaredType replacement = (DeclaredType) parent.getTypeArguments().getFirst();
            assertQualifiers(replacement, "NonNull", "Nullable");
            assertQualifiers(replacement.getEnclosingType(), "Tag");
            assertQualifiers(((DeclaredType) replacement.getTypeArguments().getFirst()).getTypeArguments().getFirst(), "Nullable");
            assertEquals(before, layout(value), "changed supplied argument metadata");
        }
    }

    private static void assertQualifiers(TypeMirror type, String... names) {
        assertEquals(Set.of(names), type.getAnnotationMirrors().stream()
                .map(annotation -> annotation.getAnnotationType().asElement().getSimpleName().toString()).collect(Collectors.toSet()),
                type.toString());
    }

    private static String layout(TypeMirror type) {
        String result = type.getKind() + type.getAnnotationMirrors().toString();
        if (type instanceof DeclaredType declared) {
            result += declared.asElement().getSimpleName();
            if (declared.getEnclosingType() instanceof DeclaredType owner) { result += layout(owner); }
            result += declared.getTypeArguments().stream().map(ClassfileTypesTest::layout).toList();
        } else if (type instanceof ArrayType array) {
            result += layout(array.getComponentType());
        } else if (type instanceof WildcardType wildcard) {
            if (wildcard.getExtendsBound() != null) { result += "extends" + layout(wildcard.getExtendsBound()); }
            if (wildcard.getSuperBound() != null) { result += "super" + layout(wildcard.getSuperBound()); }
        }
        return result;
    }
}
