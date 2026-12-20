package org.axl.javac;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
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
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Types;

/**
 * The top-level functions of a file named after a type are static methods of that type, so `fn count() -> Long =
 * Item.count()` in Item.axl hides the static `count()` that a Panache entity inherits and calls itself. Error Prone's
 * finding only says that the method always calls itself; the hidden method, which the code is about, tells it why.
 */
final class HiddenStatics extends Log.DiagnosticHandler implements TaskListener {

    private static final String TAG = "[InfiniteRecursion] ";

    private final Trees trees;
    private final Types types;
    private final JCDiagnostic.Factory factory;
    private final Map<URI, CompilationUnitTree> units = new HashMap<>();

    HiddenStatics(BasicJavacTask task) {
        this.trees = Trees.instance(task);
        this.types = task.getTypes();
        this.factory = JCDiagnostic.Factory.instance(task.getContext());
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
        CompilationUnitTree unit = diagnostic.getSource() == null ? null : units.get(diagnostic.getSource().toUri());
        ExecutableElement hidden = message.startsWith(TAG) && unit != null ? hidden(unit, diagnostic.getPosition()) : null;
        if (hidden != null) {
            prev.report(factory.create(diagnostic.getType(), diagnostic.getDiagnosticSource(), diagnostic.getDiagnosticPosition(),
                    "proc.messager", TAG + ErrorProneMessages.HIDES + hidden.getEnclosingElement().getSimpleName() + "."
                            + hidden.getSimpleName() + ". " + message.substring(TAG.length())));
            return;
        }
        prev.report(diagnostic);
    }

    /** The static method of a superclass that the static method around the position hides, or null. */
    private ExecutableElement hidden(CompilationUnitTree unit, long position) {
        Element[] found = new Element[1];
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMethod(MethodTree method, Void unused) {
                long start = trees.getSourcePositions().getStartPosition(unit, method);
                long end = trees.getSourcePositions().getEndPosition(unit, method);
                if (start <= position && position <= end) {
                    found[0] = trees.getElement(getCurrentPath());
                }
                return super.visitMethod(method, unused);
            }
        }.scan(unit, null);
        if (!(found[0] instanceof ExecutableElement method) || !method.getModifiers().contains(Modifier.STATIC)
                || !(method.getEnclosingElement() instanceof TypeElement type)) {
            return null;
        }
        for (TypeMirror s = type.getSuperclass(); s instanceof DeclaredType declared; ) {
            TypeElement superclass = (TypeElement) declared.asElement();
            for (Element member : superclass.getEnclosedElements()) {
                if (member.getKind() == ElementKind.METHOD && member.getModifiers().contains(Modifier.STATIC)
                        && member.getSimpleName().equals(method.getSimpleName()) && sameParameters((ExecutableElement) member, method)) {
                    return (ExecutableElement) member;
                }
            }
            s = superclass.getSuperclass();
        }
        return null;
    }

    private boolean sameParameters(ExecutableElement a, ExecutableElement b) {
        if (a.getParameters().size() != b.getParameters().size()) {
            return false;
        }
        for (int i = 0; i < a.getParameters().size(); i++) {
            if (!types.isSameType(types.erasure(a.getParameters().get(i).asType()), types.erasure(b.getParameters().get(i).asType()))) {
                return false;
            }
        }
        return true;
    }
}
