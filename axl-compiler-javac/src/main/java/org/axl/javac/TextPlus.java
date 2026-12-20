package org.axl.javac;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;

/**
 * `xs + "b"` with a list `xs` joins text, as Java's `+` does when either side is a `String`, and gives `[a]b`; written
 * as Kotlin's adding of an element, it compiles and is wrong without a sign. Text is written with the text on the left,
 * so a collection or map on the left of a `+` that makes text is an error; `"items: " + xs` stays text. Error Prone
 * reports an array there already.
 */
final class TextPlus implements TaskListener {

    static final String PREFIX = "text plus: ";
    static final String START = "`+` joins text";

    private final Trees trees;
    private final Types types;
    private final JavacTask task;
    // Printed once every class is analyzed, as RawTypes does.
    private final List<Runnable> found = new ArrayList<>();

    TextPlus(JavacTask task) {
        this.task = task;
        this.trees = Trees.instance(task);
        this.types = task.getTypes();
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

    /** kind: `list`, `set`, `collection` or `map`; name: the value on the left, or null; arguments: its type arguments. */
    static String message(String kind, String name, List<String> arguments) {
        String start = START + ", so the " + kind + " on its left becomes text, such as ";
        if (kind.equals("map")) {
            String value = name == null ? "m" : name;
            String types = arguments.size() == 2 ? "<" + arguments.get(0) + ", " + arguments.get(1) + ">" : "<K, V>";
            return start + "`{a=1}b`; to add an entry, copy it: `val more = HashMap" + types + "(" + value + ")`, then "
                    + "`more.put(k, v)`; for its text, write `" + value + ".toString() + ...`";
        }
        String value = name == null ? "xs" : name;
        String copy = kind.equals("set") ? "LinkedHashSet" : "ArrayList";
        String element = arguments.size() == 1 ? arguments.get(0) : "E";
        return start + "`[a]b`; to add an element, copy it: `val more = " + copy + "<" + element + ">(" + value + ")`, then "
                + "`more.add(x)`; for its text, write `" + value + ".toString() + ...`";
    }

    private final class Scanner extends TreePathScanner<Void, Void> {

        private final CompilationUnitTree unit;

        Scanner(CompilationUnitTree unit) {
            this.unit = unit;
        }

        @Override
        public Void visitBinary(BinaryTree binary, Void unused) {
            if (binary.getKind() == Tree.Kind.PLUS && isString(trees.getTypeMirror(getCurrentPath()))) {
                ExpressionTree left = binary.getLeftOperand();
                TypeMirror type = trees.getTypeMirror(new TreePath(getCurrentPath(), left));
                String kind = kind(type);
                if (kind != null) {
                    String name = left instanceof IdentifierTree identifier ? identifier.getName().toString() : null;
                    List<String> arguments = type instanceof DeclaredType declared
                            ? declared.getTypeArguments().stream().map(t -> Messages.axlType(t.toString())).toList() : List.of();
                    String text = PREFIX + message(kind, name, arguments);
                    found.add(() -> trees.printMessage(Diagnostic.Kind.ERROR, text, binary, unit));
                }
            }
            return super.visitBinary(binary, unused);
        }

        private String kind(TypeMirror type) {
            if (type == null) {
                return null;
            }
            if (type.getKind() != TypeKind.DECLARED) {
                return null;
            }
            for (String[] candidate : new String[][] {{"java.util.List", "list"}, {"java.util.Set", "set"},
                    {"java.util.Collection", "collection"}, {"java.util.Map", "map"}}) {
                if (isA(type, candidate[0])) {
                    return candidate[1];
                }
            }
            return null;
        }

        private boolean isA(TypeMirror type, String name) {
            TypeElement element = task.getElements().getTypeElement(name);
            return element != null && types.isAssignable(types.erasure(type), types.erasure(element.asType()));
        }

        private boolean isString(TypeMirror type) {
            return type instanceof DeclaredType declared
                    && ((TypeElement) declared.asElement()).getQualifiedName().contentEquals("java.lang.String");
        }
    }
}
