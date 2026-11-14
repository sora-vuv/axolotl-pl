package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
                    public static @Tag @NonNull List<@Nullable String> mixed() { return null; }
                    public static @NonNull String @Nullable [] @NonNull [] arrays() { return null; }
                    public static @NonNull List<@Nullable ? extends @NonNull List<@Nullable String>> wild() { return null; }
                    public @Nullable Layouts<@NonNull String>.@NonNull Inner<@Nullable String> owner() { return null; }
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
                    List.of("--release", "21", "-proc:none", "-classpath", library + java.io.File.pathSeparator + classpath),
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
