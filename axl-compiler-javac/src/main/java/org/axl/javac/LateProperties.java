package org.axl.javac;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.tools.Diagnostic;

/**
 * A `late var` property has no value until a framework sets it, and its class's own code reads it through
 * `Nulls.late`, which names it when it is not set yet. A read through another object, such as `ledger.spec`, would get
 * the null without a word, so it must go through a method of the class. The generator marks the field with the
 * `@SuppressWarnings("NullAway.Init")` it needs anyway.
 */
final class LateProperties implements TaskListener {

    static final String PREFIX = "late property: ";
    private static final String MARK = "NullAway.Init";

    private final Trees trees;
    // Printed once every class is analyzed, as RawTypes does.
    private final List<Runnable> found = new ArrayList<>();

    LateProperties(JavacTask task) {
        this.trees = Trees.instance(task);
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

    static String message(String name, String owner) {
        return "`" + name + "` is a late property of `" + owner + "`, which only the code of `" + owner + "` reads, as `" + name
                + "` or `this." + name + "`, so that a read before it is set fails with its name; read it through a method of `"
                + owner + "`";
    }

    private final class Scanner extends TreePathScanner<Void, Void> {

        private final CompilationUnitTree unit;

        Scanner(CompilationUnitTree unit) {
            this.unit = unit;
        }

        @Override
        public Void visitMemberSelect(MemberSelectTree select, Void unused) {
            Element member = trees.getElement(getCurrentPath());
            if (member != null && member.getKind() == ElementKind.FIELD && !member.getModifiers().contains(Modifier.STATIC)
                    && late(member) && !assigned(select) && !checked(select) && !leftToProxiedFields(member)) {
                String message = PREFIX + message(member.getSimpleName().toString(),
                        member.getEnclosingElement().getSimpleName().toString());
                found.add(() -> trees.printMessage(Diagnostic.Kind.ERROR, message, select, unit));
            }
            return super.visitMemberSelect(select, unused);
        }

        /** A field of an .axl class with the mark of a late property. */
        private boolean late(Element field) {
            TreePath declaration = trees.getPath(field);
            if (declaration == null || !NullChecker.isGenerated(declaration.getCompilationUnit())
                    || !(declaration.getLeaf() instanceof VariableTree variable)) {
                return false;
            }
            for (AnnotationTree annotation : variable.getModifiers().getAnnotations()) {
                if (annotation.getAnnotationType().toString().equals("SuppressWarnings") && annotation.getArguments().size() == 1
                        && value(annotation.getArguments().getFirst()) instanceof LiteralTree literal && MARK.equals(literal.getValue())) {
                    return true;
                }
            }
            return false;
        }

        private static ExpressionTree value(ExpressionTree argument) {
            return argument instanceof AssignmentTree assignment ? assignment.getExpression() : argument;
        }

        private boolean assigned(MemberSelectTree select) {
            Tree parent = getCurrentPath().getParentPath().getLeaf();
            return parent instanceof AssignmentTree a && a.getVariable() == select;
        }

        /** The value `Nulls.late` checks. */
        private boolean checked(MemberSelectTree select) {
            Tree parent = getCurrentPath().getParentPath().getLeaf();
            return parent instanceof MethodInvocationTree call && !call.getArguments().isEmpty() && call.getArguments().getFirst() == select
                    && call.getMethodSelect() instanceof MemberSelectTree method && method.getIdentifier().contentEquals("late")
                    && method.getExpression().toString().equals("Nulls");
        }

        /** A read from outside a class that frameworks may subclass, which ProxiedFields reports. */
        private boolean leftToProxiedFields(Element field) {
            Element owner = field.getEnclosingElement();
            if (owner.getModifiers().contains(Modifier.FINAL)) {
                return false;
            }
            for (TreePath path = getCurrentPath(); path != null; path = path.getParentPath()) {
                if (path.getLeaf() instanceof ClassTree && owner.equals(trees.getElement(path))) {
                    return false;
                }
            }
            return true;
        }
    }
}
