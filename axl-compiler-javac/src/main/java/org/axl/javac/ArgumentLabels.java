package org.axl.javac;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.type.TypeKind;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.ErrorCode;
import org.axl.compiler.ast.Expr;

/** Check the selected overload after record accessors have been completed. */
final class ArgumentLabels extends TreePathScanner<Void, Void> {

    private final Trees trees;
    private final CompilationUnitTree unit;
    private final Map<Integer, Expr.Label> labels;
    private final String display;
    private final List<AxlDiagnostic> diagnostics;
    private final NavigableSet<Long> failures;

    ArgumentLabels(Trees trees, CompilationUnitTree unit, Map<Integer, Expr.Label> labels,
                   String display, List<AxlDiagnostic> diagnostics, NavigableSet<Long> failures) {
        this.trees = trees;
        this.unit = unit;
        this.labels = labels;
        this.display = display;
        this.diagnostics = diagnostics;
        this.failures = failures;
    }

    @Override
    public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
        check(call.getArguments());
        return super.visitMethodInvocation(call, unused);
    }

    @Override
    public Void visitNewClass(NewClassTree call, Void unused) {
        check(call.getArguments());
        return super.visitNewClass(call, unused);
    }

    private void check(List<? extends ExpressionTree> arguments) {
        if (arguments.isEmpty() || !(trees.getElement(getCurrentPath()) instanceof ExecutableElement selected)) {
            return;
        }
        var type = trees.getTypeMirror(getCurrentPath());
        if (type == null || type.getKind() == TypeKind.ERROR) {
            return;
        }
        // For an ambiguous call javac can still expose the first candidate as its symbol.
        var positions = trees.getSourcePositions();
        var call = getCurrentPath().getLeaf();
        Long error = failures.ceiling(positions.getStartPosition(unit, call));
        if (error != null && error < positions.getEndPosition(unit, call)) {
            return;
        }
        var params = selected.getParameters();
        for (int i = 0; i < arguments.size(); i++) {
            long offset = positions.getStartPosition(unit, arguments.get(i));
            var label = labels.get((int) offset);
            if (label == null) {
                continue;
            }
            String name = (selected.getKind() == ElementKind.CONSTRUCTOR ? selected.getEnclosingElement() : selected)
                    .getSimpleName().toString();
            var declaration = trees.getPath(selected);
            if (declaration == null) {
                // A dependency class file may not store its parameter names.
                return;
            }
            String problem;
            if (!NullChecker.isGenerated(declaration.getCompilationUnit())) {
                problem = "labels are for Axolotl declarations only, and the selected overload of `" + name + "` is Java";
            } else if (i >= params.size()) {
                if (!selected.isVarArgs()) {
                    return;
                }
                problem = "only the first value of the `vararg` parameter `" + params.getLast().getSimpleName()
                        + "` takes its label";
            } else {
                String parameter = params.get(i).getSimpleName().toString();
                if (parameter.equals(label.name())) {
                    continue;
                }
                problem = "in the selected overload of `" + name + "`, the value here goes to `" + parameter
                        + "`, not to `" + label.name() + "`";
            }
            diagnostics.add(AxlDiagnostic.error(display, label.pos().line(), label.pos().column(), ErrorCode.SYNTAX, problem));
            return;
        }
    }
}
