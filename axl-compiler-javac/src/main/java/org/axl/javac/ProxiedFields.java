package org.axl.javac;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.CompoundAssignmentTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.tools.Diagnostic;

/**
 * A class of the build that frameworks may subclass is the only one the generator leaves without `final`. Spring's
 * CGLIB proxy of such a bean is a subclass object with fields of its own, left at 0 or null, that passes each method
 * call on to the bean: `svc.calls` from outside reads the proxy's field and gives a wrong value without a word, while
 * `svc.count()` is right. The receiver is often a bean from `getBean` or a Java method, whose type only javac knows.
 * Inside the class only `this` is sure to be the object itself: `other.balance` in `equals` or `compareTo` reads the
 * field of what may be a proxy too, as a Hibernate proxy of an entity in `allOpen` is. A bean of a CDI normal scope,
 * such as `@ApplicationScoped`, stays final in the Java, but Quarkus's ArC removes `final` when it builds the client
 * proxy that other beans hold, so its fields are read through a proxy just the same.
 */
final class ProxiedFields implements TaskListener {

    static final String PREFIX = "proxied field: ";

    // Micronaut's advice, which its annotations such as `@Retryable` and an interceptor's own carry.
    private static final Set<String> MICRONAUT_ADVICE = Set.of("io.micronaut.aop.Around", "io.micronaut.aop.Introduction",
            "io.micronaut.aop.InterceptorBinding");
    // What makes Micronaut validate the arguments of a bean's method.
    private static final Set<String> VALIDATING = Set.of("jakarta.validation.Valid", "jakarta.validation.Constraint",
            "javax.validation.Valid", "javax.validation.Constraint");
    // CDI's normal scopes, which carry `@NormalScope`, named for a classpath that lacks the CDI API itself.
    private static final Set<String> NORMAL_SCOPES = Set.of("jakarta.enterprise.context.NormalScope",
            "jakarta.enterprise.context.ApplicationScoped", "jakarta.enterprise.context.RequestScoped",
            "jakarta.enterprise.context.SessionScoped", "jakarta.enterprise.context.ConversationScoped",
            "javax.enterprise.context.NormalScope", "javax.enterprise.context.ApplicationScoped",
            "javax.enterprise.context.RequestScoped", "javax.enterprise.context.SessionScoped",
            "javax.enterprise.context.ConversationScoped");

    private final Trees trees;
    // The build's own annotations and classes that leave a class open.
    private final Set<String> allOpen;
    // Printed once every class is analyzed, as RawTypes does.
    private final List<Runnable> found = new ArrayList<>();

    ProxiedFields(JavacTask task, List<String> allOpen) {
        this.trees = Trees.instance(task);
        this.allOpen = Set.copyOf(allOpen);
    }

    @Override
    public void finished(TaskEvent event) {
        if (event.getKind() == TaskEvent.Kind.ANALYZE && NullChecker.isGenerated(event.getCompilationUnit())) {
            new Scanner(event.getCompilationUnit()).scan(new TreePath(event.getCompilationUnit()), null);
        }
    }

    void report() {
        found.forEach(Runnable::run);
        found.clear();
    }

    /** The annotation of the class that is a CDI normal scope or carries `@NormalScope`, as Quarkus's own do; or null. */
    static TypeElement normalScope(Element owner) {
        for (var mirror : owner.getAnnotationMirrors()) {
            TypeElement annotation = (TypeElement) mirror.getAnnotationType().asElement();
            if (NORMAL_SCOPES.contains(annotation.getQualifiedName().toString())
                    || annotation.getAnnotationMirrors().stream().anyMatch(carried -> NORMAL_SCOPES.contains(
                            ((TypeElement) carried.getAnnotationType().asElement()).getQualifiedName().toString()))) {
                return annotation;
            }
        }
        return null;
    }

    /**
     * receiver: the variable the field is read on inside its class, null outside it; accessor: whether the class has a
     * method of the field's name without parameters; why: why the class is open, or nothing.
     */
    static String message(String name, String owner, boolean set, String receiver, boolean accessor, String why) {
        String verb = set ? "set" : "read";
        String subject = receiver == null ? "`" + name + "` of `" + owner + "` is " : "`" + name + "` of another `" + owner + "` may be ";
        String instead = receiver == null ? verb + " it through a method of `" + owner + "`"
                : !set && accessor ? "call `" + receiver + "." + name + "()` instead"
                : "call a method of `" + receiver + "` that " + verb + "s it instead";
        return subject + verb + " through a framework's proxy, which has its own fields; " + instead + why;
    }

    private final class Scanner extends TreePathScanner<Void, Void> {

        private final CompilationUnitTree unit;

        Scanner(CompilationUnitTree unit) {
            this.unit = unit;
        }

        @Override
        public Void visitMemberSelect(MemberSelectTree select, Void unused) {
            Element member = trees.getElement(getCurrentPath());
            // javac copies the value of a constant into the code that reads it.
            boolean checked = member instanceof VariableElement field && member.getKind() == ElementKind.FIELD
                    && !member.getModifiers().contains(Modifier.STATIC) && field.getConstantValue() == null;
            if (checked && proxied(member.getEnclosingElement()) && !throughThis(select)) {
                TypeElement owner = (TypeElement) member.getEnclosingElement();
                String name = member.getSimpleName().toString();
                String receiver = !inside(owner) ? null
                        : select.getExpression() instanceof IdentifierTree id ? id.getName().toString() : "that object";
                String message = PREFIX + message(name, owner.getSimpleName().toString(), assigned(select), receiver,
                        hasAccessor(owner, name), why(owner));
                found.add(() -> trees.printMessage(Diagnostic.Kind.ERROR, message, select, unit));
            }
            return super.visitMemberSelect(select, unused);
        }

        /** A named class of an .axl file without `final`, or with a CDI normal scope. */
        private boolean proxied(Element owner) {
            if (!(owner instanceof TypeElement type) || owner.getKind() != ElementKind.CLASS
                    || owner.getModifiers().contains(Modifier.FINAL) && normalScope(owner) == null
                    || type.getNestingKind() == NestingKind.LOCAL
                    || type.getNestingKind() == NestingKind.ANONYMOUS) {
                return false;
            }
            TreePath declaration = trees.getPath(owner);
            return declaration != null && NullChecker.isGenerated(declaration.getCompilationUnit());
        }

        /** `this.calls`, `super.calls` and `Outer.this.calls` read the object itself, never a proxy. */
        private boolean throughThis(MemberSelectTree select) {
            Tree receiver = select.getExpression();
            String name = receiver instanceof IdentifierTree id ? id.getName().toString()
                    : receiver instanceof MemberSelectTree outer ? outer.getIdentifier().toString() : "";
            return name.equals("this") || name.equals("super");
        }

        private boolean assigned(MemberSelectTree select) {
            Tree parent = getCurrentPath().getParentPath().getLeaf();
            return parent instanceof AssignmentTree a && a.getVariable() == select
                    || parent instanceof CompoundAssignmentTree c && c.getVariable() == select;
        }

        private boolean inside(Element owner) {
            for (TreePath path = getCurrentPath(); path != null; path = path.getParentPath()) {
                if (path.getLeaf() instanceof ClassTree && owner.equals(trees.getElement(path))) {
                    return true;
                }
            }
            return false;
        }

        private static boolean hasAccessor(TypeElement owner, String name) {
            return owner.getEnclosedElements().stream().anyMatch(e -> e.getKind() == ElementKind.METHOD
                    && e.getSimpleName().contentEquals(name) && ((ExecutableElement) e).getParameters().isEmpty());
        }

        /**
         * The scope of a CDI bean, whatever else the class carries. Nothing for a class that Spring's annotations open,
         * which say why themselves. Another class is open because of Micronaut's advice, which an annotation may carry,
         * as `@Timed` carries `@Around`; because the build's `allOpen` lists one of its annotations, such as `@Entity`, or
         * one they carry, or names the class; or because Micronaut validates the arguments of its methods.
         */
        private String why(TypeElement owner) {
            TypeElement scope = normalScope(owner);
            if (scope != null) {
                return " (`" + owner.getSimpleName() + "` has the CDI normal scope `@" + scope.getSimpleName()
                        + "`, whose beans are reached through a client proxy)";
            }
            List<TypeElement> annotations = new ArrayList<>();
            owner.getAnnotationMirrors().forEach(a -> annotations.add((TypeElement) a.getAnnotationType().asElement()));
            for (Element e : owner.getEnclosedElements()) {
                if (e.getKind() == ElementKind.METHOD) {
                    e.getAnnotationMirrors().forEach(a -> annotations.add((TypeElement) a.getAnnotationType().asElement()));
                }
            }
            if (annotations.stream().anyMatch(a -> spring(a, new HashSet<>()))) {
                return "";
            }
            String type = "`" + owner.getSimpleName() + "`";
            Set<String> opening = new HashSet<>(allOpen);
            opening.addAll(MICRONAUT_ADVICE);
            for (TypeElement annotation : annotations) {
                List<TypeElement> chain = chain(annotation, opening, new HashSet<>());
                if (chain == null) {
                    continue;
                }
                TypeElement last = chain.getLast();
                boolean micronaut = MICRONAUT_ADVICE.contains(last.getQualifiedName().toString());
                String opener = (micronaut ? "Micronaut's `@" : "`@") + last.getSimpleName() + "`";
                if (chain.size() == 1) {
                    return " (" + type + " is open because of " + opener + (micronaut ? ")" : " in `allOpen`)");
                }
                return " (" + type + " is open because `@" + annotation.getSimpleName() + "` carries " + opener
                        + (micronaut ? ")" : ", which `allOpen` lists)");
            }
            if (allOpen.contains(owner.getQualifiedName().toString())) {
                return " (" + type + " is open because `allOpen` names it)";
            }
            return validated(owner) ? " (" + type + " is open because Micronaut validates the arguments of its methods)" : "";
        }

        /** The annotation and those it carries, down to one of the wanted ones; null when it carries none of them. */
        private static List<TypeElement> chain(TypeElement annotation, Set<String> wanted, Set<String> seen) {
            String name = annotation.getQualifiedName().toString();
            if (wanted.contains(name)) {
                return new ArrayList<>(List.of(annotation));
            }
            if (name.startsWith("java.lang.") || !seen.add(name)) {
                return null;
            }
            for (var carried : annotation.getAnnotationMirrors()) {
                List<TypeElement> rest = chain((TypeElement) carried.getAnnotationType().asElement(), wanted, seen);
                if (rest != null) {
                    rest.addFirst(annotation);
                    return rest;
                }
            }
            return null;
        }

        /** A method whose parameters or result Bean Validation checks, with `@Valid` or a constraint such as `@NotBlank`. */
        private static boolean validated(TypeElement owner) {
            List<Element> checked = new ArrayList<>();
            for (Element e : owner.getEnclosedElements()) {
                if (e.getKind() == ElementKind.METHOD) {
                    checked.add(e);
                    checked.addAll(((ExecutableElement) e).getParameters());
                }
            }
            return checked.stream().flatMap(e -> e.getAnnotationMirrors().stream())
                    .anyMatch(a -> chain((TypeElement) a.getAnnotationType().asElement(), VALIDATING, new HashSet<>()) != null);
        }

        /** An annotation of Spring, or one that carries one, as `@Service` carries `@Component`. */
        private static boolean spring(TypeElement annotation, Set<String> seen) {
            String name = annotation.getQualifiedName().toString();
            if (name.startsWith("org.springframework.") || name.equals("jakarta.transaction.Transactional")) {
                return true;
            }
            if (name.startsWith("java.lang.") || !seen.add(name)) {
                return false;
            }
            return annotation.getAnnotationMirrors().stream()
                    .anyMatch(a -> spring((TypeElement) a.getAnnotationType().asElement(), seen));
        }
    }
}
