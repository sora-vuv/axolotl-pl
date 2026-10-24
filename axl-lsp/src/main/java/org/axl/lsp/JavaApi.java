package org.axl.lsp;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import javax.lang.model.element.Modifier;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;

/**
 * What the other files of a compilation can see of a Java source: its package, imports, and the declarations of its
 * classes and members, private ones too, without the bodies of methods and the initializers of fields that are not
 * constants. Two versions of a source with the same API are checked the same way in every other file.
 */
final class JavaApi {

    private JavaApi() {}

    /** The API of a source as text, or null when it cannot be read. */
    static String of(String source) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            return null;
        }
        var errors = new DiagnosticCollector<JavaFileObject>();
        JavaFileObject file = new SimpleJavaFileObject(URI.create("string:///Source.java"), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return source;
            }
        };
        try (var files = compiler.getStandardFileManager(errors, Locale.ROOT, StandardCharsets.UTF_8)) {
            JavacTask task = (JavacTask) compiler.getTask(null, files, errors, List.of("-proc:none"), null, List.of(file));
            StringBuilder api = new StringBuilder();
            for (CompilationUnitTree unit : task.parse()) {
                api.append(unit.getPackage()).append('\n');
                for (ImportTree imported : unit.getImports()) {
                    api.append(imported).append('\n');
                }
                for (Tree type : unit.getTypeDecls()) {
                    if (type instanceof ClassTree declared) {
                        describe(declared, api);
                    } else {
                        api.append(type).append('\n');
                    }
                }
            }
            return api.toString();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void describe(ClassTree type, StringBuilder api) {
        api.append(type.getModifiers()).append(' ').append(type.getKind()).append(' ').append(type.getSimpleName())
                .append(type.getTypeParameters()).append(" extends ").append(type.getExtendsClause())
                .append(" implements ").append(type.getImplementsClause()).append(" permits ").append(type.getPermitsClause())
                .append(" {\n");
        boolean constants = type.getKind() == Tree.Kind.INTERFACE || type.getKind() == Tree.Kind.ANNOTATION_TYPE;
        for (Tree member : type.getMembers()) {
            if (member instanceof ClassTree nested) {
                describe(nested, api);
            } else if (member instanceof MethodTree method) {
                api.append(method.getModifiers()).append(' ').append(method.getTypeParameters()).append(' ')
                        .append(method.getReturnType()).append(' ').append(method.getName()).append(method.getParameters())
                        .append(" throws ").append(method.getThrows()).append(" default ").append(method.getDefaultValue())
                        .append('\n');
            } else if (member instanceof VariableTree field) {
                api.append(field.getModifiers()).append(' ').append(field.getType()).append(' ').append(field.getName());
                if (type.getKind() == Tree.Kind.ENUM && field.getInitializer() instanceof NewClassTree creation
                        && creation.getIdentifier().toString().equals(String.valueOf(field.getType()))) {
                    // An enum constant: its arguments, not the body of its class.
                    api.append(" = ").append(creation.getArguments());
                } else if (constants || field.getModifiers().getFlags().contains(Modifier.FINAL)) {
                    // A constant is copied into the code that reads it.
                    api.append(" = ").append(field.getInitializer());
                }
                api.append('\n');
            } else if (!(member instanceof BlockTree)) {
                api.append(member).append('\n');
            }
        }
        api.append("}\n");
    }
}
