package org.axl.javac;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.CompoundAssignmentTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewClassTree;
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
import javax.lang.model.util.Elements;
import javax.tools.Diagnostic;
import org.axl.compiler.gen.Generator;

/**
 * The classes of a file are nested in its Java class, where Java lets any of them reach the private
 * members of the others, and Axolotl lets the types of a file do the same. The functions of a file that
 * declares no type of its name are not one of its types: they and other files cannot use the private
 * members and constructors of a class, nor `p.x` on a data class, which the plugin reports here.
 */
final class PrivateAccess implements TaskListener {

    static final String PREFIX = "private access: ";

    private final Trees trees;
    private final Elements elements;
    // Printed once every class is analyzed, as RawTypes does.
    private final List<Runnable> found = new ArrayList<>();

    PrivateAccess(JavacTask task) {
        this.trees = Trees.instance(task);
        this.elements = task.getElements();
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

    static String message(Element member) {
        String name = member.getSimpleName().toString();
        String owner = member.getEnclosingElement().getSimpleName().toString();
        if (member.getEnclosingElement().getKind() == ElementKind.RECORD) {
            return "read the field `" + name + "` of the data class `" + owner + "` with parentheses: `" + name + "()`";
        }
        return "`" + name + "` is private to `" + owner + "`; only the code of `" + owner + "` and the types of its file can use it";
    }

    private final class Scanner extends TreePathScanner<Void, Void> {

        private final CompilationUnitTree unit;

        Scanner(CompilationUnitTree unit) {
            this.unit = unit;
        }

        @Override
        public Void visitMemberSelect(MemberSelectTree select, Void unused) {
            Element member = trees.getElement(getCurrentPath());
            boolean checked = member != null && member.getModifiers().contains(Modifier.PRIVATE)
                    && (member.getKind() == ElementKind.FIELD || member.getKind() == ElementKind.METHOD);
            boolean reported = !assigned(select) || !member.getModifiers().contains(Modifier.FINAL);
            if (checked && reported && sameFile(member) && !visible(member)) {
                String message = PREFIX + message(member);
                found.add(() -> trees.printMessage(Diagnostic.Kind.ERROR, message, select, unit));
            }
            return super.visitMemberSelect(select, unused);
        }

        /** `Opt(1.0)` for a `private constructor(a: Double)` of a class the call is not in. */
        @Override
        public Void visitNewClass(NewClassTree creation, Void unused) {
            Element constructor = trees.getElement(getCurrentPath());
            // A private class's own constructor is private too, without a `private` written for it.
            boolean hidden = constructor != null && constructor.getKind() == ElementKind.CONSTRUCTOR
                    && constructor.getModifiers().contains(Modifier.PRIVATE)
                    && elements.getOrigin(constructor) != Elements.Origin.MANDATED;
            if (hidden && sameFile(constructor) && !visible(constructor)) {
                String owner = constructor.getEnclosingElement().getSimpleName().toString();
                String message = PREFIX + "this constructor is private to `" + owner + "`; only the code of `" + owner + "` and the types of its file can use it";
                found.add(() -> trees.printMessage(Diagnostic.Kind.ERROR, message, creation, unit));
            }
            return super.visitNewClass(creation, unused);
        }

        /** javac itself reports members of other files, and an assignment to a `val` as one to a final field. */
        private boolean sameFile(Element member) {
            TreePath declaration = trees.getPath(member);
            return declaration != null && declaration.getCompilationUnit() == unit;
        }

        private boolean assigned(MemberSelectTree select) {
            Tree parent = getCurrentPath().getParentPath().getLeaf();
            return parent instanceof AssignmentTree a && a.getVariable() == select
                    || parent instanceof CompoundAssignmentTree c && c.getVariable() == select;
        }

        /** The members of a data class are not private to Java, so a type of the file reads them as other code does. */
        private boolean visible(Element member) {
            Element owner = member.getEnclosingElement();
            return inside(owner) || owner.getKind() != ElementKind.RECORD && insideType();
        }

        /** In a type of the file: a named class that is not the class a file with no type of its name makes of its functions. */
        private boolean insideType() {
            for (TreePath path = getCurrentPath(); path != null; path = path.getParentPath()) {
                if (path.getLeaf() instanceof ClassTree type && !type.getSimpleName().isEmpty() && !holder(type, path)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * `private Main() {}` with nothing but static members: the generated class of the functions of `Main.axl`. Not the
         * class beside an interface, `Shape$Private`: its functions belong to the interface, and its types are the file's.
         */
        private boolean holder(ClassTree type, TreePath path) {
            if (!(path.getParentPath().getLeaf() instanceof CompilationUnitTree) || type.getKind() != Tree.Kind.CLASS
                    || type.getSimpleName().toString().endsWith(Generator.PRIVATE_TYPES)) {
                return false;
            }
            boolean closed = false;
            for (Tree member : type.getMembers()) {
                if (member instanceof MethodTree method && method.getName().contentEquals("<init>")) {
                    closed = method.getModifiers().getFlags().contains(Modifier.PRIVATE) && method.getParameters().isEmpty();
                } else if (member instanceof MethodTree method) {
                    if (!method.getModifiers().getFlags().contains(Modifier.STATIC)) {
                        return false;
                    }
                } else if (member instanceof VariableTree field) {
                    if (!field.getModifiers().getFlags().contains(Modifier.STATIC)) {
                        return false;
                    }
                }
            }
            return closed;
        }

        private boolean inside(Element owner) {
            for (TreePath path = getCurrentPath(); path != null; path = path.getParentPath()) {
                if (path.getLeaf() instanceof ClassTree && owner.equals(trees.getElement(path))) {
                    return true;
                }
            }
            return false;
        }
    }
}
