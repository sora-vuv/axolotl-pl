package org.axl.compiler.check;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.axl.compiler.JavaClasses;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.SourceFile;

@NullMarked public final class Frameworks {
    private Frameworks() {}
    private static final Set<String> OPEN_ANNOTATIONS = Set.of(
            "org.springframework.stereotype.Component",
            "org.springframework.transaction.annotation.Transactional",
            "jakarta.transaction.Transactional",
            "org.springframework.scheduling.annotation.Async",
            "org.springframework.cache.annotation.Cacheable",
            "org.springframework.cache.annotation.CachePut",
            "org.springframework.cache.annotation.CacheEvict",
            "org.springframework.cache.annotation.Caching",
            "org.springframework.validation.annotation.Validated",
            "org.springframework.retry.annotation.Retryable",
            "org.springframework.resilience.annotation.Retryable",
            "org.springframework.security.access.prepost.PreAuthorize",
            "org.springframework.security.access.prepost.PostAuthorize",
            "org.springframework.security.access.annotation.Secured",
            "org.springframework.boot.test.context.SpringBootTest");
    private static final Set<String> MICRONAUT_OPEN_ANNOTATIONS = Set.of(
            "io.micronaut.aop.Around",
            "io.micronaut.aop.Introduction",
            "io.micronaut.aop.InterceptorBinding",
            "io.micronaut.transaction.annotation.Transactional",
            "io.micronaut.runtime.context.scope.Refreshable",
            "io.micronaut.retry.annotation.Retryable",
            "io.micronaut.cache.annotation.Cacheable");
    private static final Set<String> MICRONAUT_BEANS = Set.of(
            "io.micronaut.context.annotation.Bean", "io.micronaut.context.annotation.DefaultScope", "jakarta.inject.Scope");
    private static final Set<String> VALIDATING = Set.of(
            "jakarta.validation.Valid", "jakarta.validation.Constraint", "javax.validation.Valid", "javax.validation.Constraint");
    private static final Set<String> ENTITY_ANNOTATIONS = Set.of(
            "jakarta.persistence.Entity", "jakarta.persistence.Embeddable", "jakarta.persistence.MappedSuperclass",
            "javax.persistence.Entity", "javax.persistence.Embeddable", "javax.persistence.MappedSuperclass");
    private static final Set<String> SET_BY_REFLECTION = Set.of(
            "picocli.CommandLine.Option",
            "picocli.CommandLine.Parameters",
            "org.springframework.beans.factory.annotation.Autowired",
            "org.springframework.beans.factory.annotation.Value",
            "io.micronaut.context.annotation.Value",
            "io.micronaut.context.annotation.Property",
            "org.eclipse.microprofile.config.inject.ConfigProperty",
            "jakarta.inject.Inject",
            "javax.inject.Inject",
            "jakarta.ws.rs.core.Context",
            "javax.ws.rs.core.Context",
            "org.mockito.Mock",
            "org.springframework.test.context.bean.override.mockito.MockitoBean",
            "io.quarkus.test.InjectMock",
            "io.quarkus.test.junit.mockito.InjectMock");
    private static final Set<String> TEST_METHODS = Set.of(
            "org.junit.jupiter.api.Test",
            "org.junit.jupiter.params.ParameterizedTest",
            "org.junit.jupiter.api.RepeatedTest",
            "org.junit.jupiter.api.TestFactory",
            "org.junit.jupiter.api.TestTemplate",
            "org.junit.jupiter.api.BeforeEach",
            "org.junit.jupiter.api.AfterEach",
            "org.junit.jupiter.api.BeforeAll",
            "org.junit.jupiter.api.AfterAll",
            "org.junit.Test",
            "org.junit.Before",
            "org.junit.After");
    private static final Set<String> JAVA_LANG = Set.of("Deprecated", "FunctionalInterface", "Override", "SafeVarargs", "SuppressWarnings");
    /**
     * Whether the class or one of its methods carries an annotation of the presets or of `extra`, the build's own, or
     * Micronaut validates its methods, or `extra` names the class itself, as for a class that tests mock.
     */
    public static boolean isOpen(SourceFile file, Decl.ClassDecl c, JavaClasses classes, List<String> extra) {
        Nulls.param(file, "file");
        Nulls.param(c, "c");
        Nulls.param(classes, "classes");
        Nulls.param(extra, "extra");
        final var wanted = new HashSet<String>(OPEN_ANNOTATIONS);
        wanted.addAll(MICRONAUT_OPEN_ANNOTATIONS);
        wanted.addAll(extra);
        return carries(file, c.annotations(), classes, wanted) || (Nulls.stream(c.methods()).anyMatch(m -> carries(file, m.annotations(), classes, wanted))) ||
                validatedBean(file, c, classes) ||
                extra.contains(canonicalName(file, c));
    }
    /**
     * Micronaut's validation adds advice to a bean whose non-private methods have a parameter or a result with `@Valid` or
     * a constraint such as `@NotBlank`, without an annotation on the class or the method.
     */
    private static boolean validatedBean(SourceFile file, Decl.ClassDecl c, JavaClasses classes) {
        if (classes.shape("io.micronaut.validation.Validated") == null) {
            return false;
        }
        final var bean = carries(file, c.annotations(), classes, MICRONAUT_BEANS) ||
                carries(file, c.constructorAnnotations(), classes, Set.of("jakarta.inject.Inject"));
        return bean && (Nulls.stream(c.methods()).anyMatch(m -> !m.isPrivate() && (carries(file, m.annotations(), classes, VALIDATING) ||
                (Nulls.stream(m.params()).anyMatch(p -> carries(file, p.annotations(), classes, VALIDATING))))));
    }
    /** `app.Main.Prices`, or `app.Prices` in a file that is that class. */
    private static String canonicalName(SourceFile file, Decl.ClassDecl c) {
        final var pkg = file.packageName();
        final var prefix = (pkg == null ? "" : pkg + ".");
        return (c.name().equals(file.className()) ? prefix + c.name() : prefix + file.className() + "." + c.name());
    }
    /** A class JPA creates and fills: an entity, an embeddable or a mapped superclass. */
    public static boolean isEntity(SourceFile file, Decl.ClassDecl c, JavaClasses classes) {
        Nulls.param(file, "file");
        Nulls.param(c, "c");
        Nulls.param(classes, "classes");
        return carries(file, c.annotations(), classes, ENTITY_ANNOTATIONS);
    }
    /** The annotation of a property whose framework sets the field by reflection, or null. */
    public static Decl.@Nullable Annotation setByReflection(SourceFile file, List<Decl.Annotation> annotations) {
        Nulls.param(file, "file");
        Nulls.param(annotations, "annotations");
        for (final var a : annotations) {
            if (SET_BY_REFLECTION.contains(qualifiedAnnotation(file, a.name()))) {
                return a;
            }
        }
        return null;
    }
    /** A method of JUnit's test engine, by the annotations written on it: its Java declares `throws Exception`. */
    public static boolean isTestMethod(SourceFile file, List<Decl.Annotation> annotations) {
        Nulls.param(file, "file");
        Nulls.param(annotations, "annotations");
        return annotations.stream().anyMatch(a -> TEST_METHODS.contains(qualifiedAnnotation(file, a.name())));
    }
    private static boolean carries(SourceFile file, List<Decl.Annotation> annotations, JavaClasses classes, Set<String> wanted) {
        final var seen = new HashSet<String>();
        return annotations.stream().anyMatch(a -> standsFor(qualifiedAnnotation(file, a.name()), classes, wanted, seen));
    }
    /** The annotation is wanted, or the annotations on its type are, read from the classpath. */
    private static boolean standsFor(String name, JavaClasses classes, Set<String> wanted, Set<String> seen) {
        if (wanted.contains(name)) {
            return true;
        }
        if (name.startsWith("java.lang.") || !seen.add(name)) {
            return false;
        }
        return Nulls.stream(classes.annotations(name)).anyMatch(a -> standsFor(a, classes, wanted, seen));
    }
    /** `@Service` imported, `@org.springframework.stereotype.Service`, or one of the file's package or of java.lang. */
    private static String qualifiedAnnotation(SourceFile file, String name) {
        final var dot = name.indexOf(".");
        final var first = (dot < 0 ? name : name.substring(0, dot));
        for (final var imp : file.imports()) {
            if (imp.kind() == Import.Kind.TYPE && java.util.Objects.equals(imp.simpleName(), first)) {
                return imp.name() + name.substring(first.length());
            }
        }
        if (dot >= 0) {
            return name;
        }
        final var pkg = file.packageName();
        if (JAVA_LANG.contains(name)) {
            return "java.lang." + name;
        }
        return (pkg == null ? name : pkg + "." + name);
    }
}
