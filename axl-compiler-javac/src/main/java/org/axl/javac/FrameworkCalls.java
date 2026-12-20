package org.axl.javac;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import com.sun.tools.javac.api.BasicJavacTask;
import com.sun.tools.javac.util.JCDiagnostic;
import com.sun.tools.javac.util.Log;
import java.net.URI;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;

/**
 * Methods that a framework calls, such as a CDI producer or observer, a scheduled job or a JAX-RS resource method. Error
 * Prone's UnusedMethod and UnusedVariable report such a method, or a parameter of it, as never used when it is private,
 * as Axolotl's `private fn` is, since nothing in the code calls it; those warnings are dropped here.
 */
final class FrameworkCalls extends Log.DiagnosticHandler implements TaskListener {

    // On the method: CDI's producers, initializers and interceptor methods; the jobs, event consumers and REST handlers of
    // Quarkus, Spring and Micronaut. Error Prone knows `@PostConstruct`, `@PreDestroy` and Spring's `@Bean` itself.
    private static final Set<String> CALLED = Set.of(
            "jakarta.enterprise.inject.Produces", "javax.enterprise.inject.Produces",
            "jakarta.inject.Inject", "javax.inject.Inject",
            "jakarta.interceptor.AroundInvoke", "javax.interceptor.AroundInvoke",
            "jakarta.interceptor.AroundConstruct", "javax.interceptor.AroundConstruct",
            "jakarta.ws.rs.Path", "javax.ws.rs.Path", "jakarta.ws.rs.HttpMethod", "javax.ws.rs.HttpMethod",
            "io.quarkus.scheduler.Scheduled", "io.quarkus.runtime.Startup", "io.quarkus.vertx.ConsumeEvent",
            "org.jboss.resteasy.reactive.server.ServerExceptionMapper",
            "org.jboss.resteasy.reactive.server.ServerRequestFilter",
            "org.jboss.resteasy.reactive.server.ServerResponseFilter",
            "org.eclipse.microprofile.reactive.messaging.Incoming", "org.eclipse.microprofile.reactive.messaging.Outgoing",
            "org.springframework.scheduling.annotation.Scheduled", "org.springframework.context.event.EventListener",
            "io.micronaut.scheduling.annotation.Scheduled", "io.micronaut.runtime.event.annotation.EventListener");
    // On a parameter: CDI's observers and disposers.
    private static final Set<String> CALLED_WITH = Set.of(
            "jakarta.enterprise.event.Observes", "javax.enterprise.event.Observes",
            "jakarta.enterprise.event.ObservesAsync", "javax.enterprise.event.ObservesAsync",
            "jakarta.enterprise.inject.Disposes", "javax.enterprise.inject.Disposes");

    private final Trees trees;
    private final Map<URI, CompilationUnitTree> units = new HashMap<>();

    FrameworkCalls(BasicJavacTask task) {
        this.trees = Trees.instance(task);
        task.addTaskListener(this);
        install(Log.instance(task.getContext()));
    }

    @Override
    public void finished(TaskEvent event) {
        if (event.getKind() == TaskEvent.Kind.PARSE && NullChecker.isGenerated(event.getCompilationUnit())) {
            units.put(event.getCompilationUnit().getSourceFile().toUri(), event.getCompilationUnit());
        }
    }

    @Override
    public void report(JCDiagnostic diagnostic) {
        String message = diagnostic.getMessage(Locale.ROOT);
        boolean unused = message.startsWith("[UnusedMethod] ") || message.startsWith("[UnusedVariable] The parameter ");
        CompilationUnitTree unit = diagnostic.getSource() == null ? null : units.get(diagnostic.getSource().toUri());
        if (!unused || unit == null || !inCalledHeader(unit, diagnostic.getPosition())) {
            prev.report(diagnostic);
        }
    }

    /** Whether the position is in the annotations, name or parameters of a method that a framework calls. */
    private boolean inCalledHeader(CompilationUnitTree unit, long position) {
        SourcePositions positions = trees.getSourcePositions();
        boolean[] found = new boolean[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMethod(MethodTree method, Void unused) {
                long start = positions.getStartPosition(unit, method);
                long end = method.getBody() != null ? positions.getStartPosition(unit, method.getBody())
                        : positions.getEndPosition(unit, method);
                if (start <= position && position < end && called(trees.getElement(getCurrentPath()))) {
                    found[0] = true;
                }
                return super.visitMethod(method, unused);
            }
        }.scan(unit, null);
        return found[0];
    }

    private static boolean called(Element element) {
        if (!(element instanceof ExecutableElement method)) {
            return false;
        }
        return method.getAnnotationMirrors().stream().anyMatch(a -> carries(a.getAnnotationType().asElement(), CALLED))
                || method.getParameters().stream().flatMap(p -> p.getAnnotationMirrors().stream())
                        .anyMatch(a -> carries(a.getAnnotationType().asElement(), CALLED_WITH));
    }

    /** The annotation is one of these, or carries one, as `@GET` carries `@HttpMethod`. */
    private static boolean carries(Element annotation, Set<String> names) {
        if (!(annotation instanceof TypeElement type)) {
            return false;
        }
        return names.contains(type.getQualifiedName().toString()) || type.getAnnotationMirrors().stream()
                .anyMatch(a -> names.contains(((TypeElement) a.getAnnotationType().asElement()).getQualifiedName().toString()));
    }
}
