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
    private static final Set<String> ENTITY_ANNOTATIONS = Set.of(
            "jakarta.persistence.Entity", "jakarta.persistence.Embeddable", "jakarta.persistence.MappedSuperclass",
            "javax.persistence.Entity", "javax.persistence.Embeddable", "javax.persistence.MappedSuperclass");
    private static final Set<String> SET_BY_REFLECTION = Set.of(
            "picocli.CommandLine.Option",
            "picocli.CommandLine.Parameters",
            "org.springframework.beans.factory.annotation.Autowired",
            "org.springframework.beans.factory.annotation.Value",
            "jakarta.inject.Inject",
            "javax.inject.Inject",
            "org.mockito.Mock",
            "org.springframework.test.context.bean.override.mockito.MockitoBean");
    private static final Set<String> JAVA_LANG = Set.of("Deprecated", "FunctionalInterface", "Override", "SafeVarargs", "SuppressWarnings");
    /** Whether the class or one of its methods carries an annotation of the preset or of `extra`, the build's own. */
    public static boolean isOpen(SourceFile file, Decl.ClassDecl c, JavaClasses classes, List<String> extra) {
        Nulls.param(file, "file");
        Nulls.param(c, "c");
        Nulls.param(classes, "classes");
        Nulls.param(extra, "extra");
        final var wanted = new HashSet<String>(OPEN_ANNOTATIONS);
        wanted.addAll(extra);
        return carries(file, c.annotations(), classes, wanted) || (Nulls.stream(c.methods()).anyMatch(m -> carries(file, m.annotations(), classes, wanted)));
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
            if (imp.kind() == Import.Kind.TYPE && imp.simpleName().equals(first)) {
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
