package org.axl.lsp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.axl.compiler.ast.TypeRef;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.ErrorCode;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.ast.Stmt;

/**
 * The names used as values that nothing in the file declares: no parameter, local, property, function or import of any
 * place of the file, which the translator leaves to javac. A name declared elsewhere in the file, in another function
 * say, is not reported, and neither is one in a type whose supertypes are not all declared in .axl files, whose members
 * it may be, or a lowercase name that starts a package such as `java.util.List`. What it reports is what javac reports
 * as an unknown name after a save, with the same words, so that the editor shows the typo while it is typed.
 */
final class UnknownNames {

    private final SourceFile file;
    private final List<SourceFile> siblings;
    private final Set<String> declared = new HashSet<>();
    private final List<Expr.Name> uses = new ArrayList<>();
    private final Set<Expr.Name> qualifiers = new HashSet<>();
    // How many types with supertypes the walk is inside of: their members may come from the supertypes.
    private int inherited;

    private UnknownNames(SourceFile file, List<SourceFile> siblings) {
        this.file = file;
        this.siblings = siblings;
    }

    /** packageRoots: the first segments of the packages that exist, such as `java`, `org` and `app`. */
    static List<AxlDiagnostic> of(Document document, Set<String> packageRoots) {
        SourceFile file = document.withPackage();
        if (file == null) {
            return List.of();
        }
        UnknownNames names = new UnknownNames(file, document.siblings());
        try {
            names.walk();
        } catch (StackOverflowError e) {
            // Code nested deeper than a thread's stack goes without the check.
            return List.of();
        }
        List<AxlDiagnostic> result = new ArrayList<>();
        for (Expr.Name use : names.uses) {
            String name = use.name();
            boolean unknown = Character.isLowerCase(name.charAt(0)) && !name.equals("this") && !name.equals("super") && !names.declared.contains(name)
                    && !(names.qualifiers.contains(use) && packageRoots.contains(name));
            if (unknown) {
                result.add(AxlDiagnostic.error(document.uri, use.pos().line(), use.pos().column(), ErrorCode.JAVAC,
                        "unknown name `" + name + "`; " + hint(name, names.declared)));
            }
        }
        result.sort(Comparator.comparingInt(AxlDiagnostic::line).thenComparingInt(AxlDiagnostic::column));
        return result;
    }

    /** The name one or two letters away from the unknown one, or the advice of the build. */
    private static String hint(String name, Set<String> declared) {
        int allowed = name.length() > 4 ? 2 : 1;
        String similar = declared.stream().filter(d -> !d.equals(name) && Character.isLowerCase(d.charAt(0))
                        && distance(name, d) <= allowed)
                .min(Comparator.comparingInt((String d) -> distance(name, d)).thenComparing(Comparator.naturalOrder())).orElse(null);
        return similar != null ? "did you mean `" + similar + "`?" : "check the spelling or add an import";
    }

    /** The edits that turn a into b, a swap of two neighbours counting as one, as the build counts them. */
    private static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            for (int j = 0; j <= b.length(); j++) {
                if (i == 0 || j == 0) {
                    d[i][j] = i + j;
                    continue;
                }
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }

    private void walk() {
        for (Import imp : file.imports()) {
            declared.add(imp.simpleName());
        }
        for (Decl decl : file.decls()) {
            declaration(decl);
        }
    }

    private void declaration(Decl decl) {
        declared.add(decl.name());
        switch (decl) {
            case Decl.Function fn -> function(fn);
            case Decl.Value value -> expr(value.init());
            case Decl.DataClass data -> typeBody(data.supertypes(), false, () -> {
                data.fields().forEach(f -> declared.add(f.name()));
                data.methods().forEach(this::declaration);
                if (data.init() != null) {
                    statement(data.init());
                }
                data.constructors().forEach(this::constructor);
            });
            case Decl.Interface iface -> {
                typeBody(iface.supertypes(), false, () -> {
                    iface.members().forEach(m -> declared.add(m.name()));
                    iface.methods().forEach(this::declaration);
                });
                implementers(iface);
            }
            case Decl.ClassDecl type -> typeBody(type.supertypes(), type.superArgs() != null, () -> {
                type.parameters().forEach(this::property);
                type.properties().forEach(this::property);
                type.methods().forEach(this::declaration);
                if (type.superArgs() != null) {
                    type.superArgs().forEach(this::expr);
                }
                type.constructors().forEach(this::constructor);
            });
            case Decl.EnumDecl enumeration -> typeBody(enumeration.supertypes(), false, () -> {
                declared.addAll(enumeration.constants());
                enumeration.fields().forEach(f -> declared.add(f.name()));
                enumeration.arguments().forEach(arguments -> arguments.forEach(this::expr));
                enumeration.methods().forEach(this::declaration);
            });
        }
    }

    /**
     * In a method of an interface, `this is Circle` and `when (this)` make the members of the types that implement it readable
     * by their names, whichever file declares them: they count as declared, matching the types by their simple name.
     */
    private void implementers(Decl.Interface iface) {
        List<SourceFile> files = new ArrayList<>(siblings);
        files.add(file);
        for (SourceFile source : files) {
            for (Decl decl : source.decls()) {
                if (decl != iface && supertypesOf(decl).stream().anyMatch(t -> t.name().substring(t.name().lastIndexOf('.') + 1).equals(iface.name()))) {
                    declared.addAll(ownMembers(decl));
                }
            }
        }
    }

    private static List<TypeRef> supertypesOf(Decl decl) {
        return switch (decl) {
            case Decl.DataClass data -> data.supertypes();
            case Decl.ClassDecl type -> type.supertypes();
            case Decl.EnumDecl enumeration -> enumeration.supertypes();
            case Decl.Interface sub -> sub.supertypes();
            default -> List.of();
        };
    }

    private static Set<String> ownMembers(Decl decl) {
        Set<String> names = new HashSet<>();
        switch (decl) {
            case Decl.DataClass data -> {
                data.fields().forEach(f -> names.add(f.name()));
                data.methods().forEach(m -> names.add(m.name()));
            }
            case Decl.ClassDecl type -> {
                type.parameters().forEach(p -> names.add(p.name()));
                type.properties().forEach(p -> names.add(p.name()));
                type.methods().forEach(m -> names.add(m.name()));
            }
            case Decl.EnumDecl enumeration -> {
                enumeration.fields().forEach(f -> names.add(f.name()));
                enumeration.methods().forEach(m -> names.add(m.name()));
            }
            case Decl.Interface sub -> {
                sub.members().forEach(m -> names.add(m.name()));
                sub.methods().forEach(m -> names.add(m.name()));
            }
            default -> { }
        }
        return names;
    }

    /** javaSuper: the first supertype is a Java class. The body sees the members of supertypes that are all declared in .axl files. */
    private void typeBody(List<TypeRef> supertypes, boolean javaSuper, Runnable body) {
        Set<String> members = javaSuper ? null : members(supertypes, new HashSet<>());
        if (members != null) {
            declared.addAll(members);
        } else {
            inherited++;
        }
        body.run();
        if (members == null) {
            inherited--;
        }
    }

    /** The names the supertypes declare and the supertypes of those declare, or null when one of them is not an .axl declaration. */
    private Set<String> members(List<TypeRef> supertypes, Set<Decl> visited) {
        Set<String> result = new HashSet<>();
        for (TypeRef type : supertypes) {
            Decl decl = declarationOf(type);
            if (decl == null) {
                return null;
            }
            if (!visited.add(decl)) {
                continue;
            }
            List<TypeRef> above;
            switch (decl) {
                case Decl.Interface iface -> {
                    iface.members().forEach(m -> result.add(m.name()));
                    iface.methods().forEach(m -> result.add(m.name()));
                    above = iface.supertypes();
                }
                case Decl.DataClass data -> {
                    data.fields().forEach(f -> result.add(f.name()));
                    data.methods().forEach(m -> result.add(m.name()));
                    above = data.supertypes();
                }
                case Decl.ClassDecl superclass -> {
                    if (superclass.superArgs() != null) {
                        return null;
                    }
                    superclass.parameters().forEach(p -> result.add(p.name()));
                    superclass.properties().forEach(p -> result.add(p.name()));
                    superclass.methods().forEach(m -> result.add(m.name()));
                    above = superclass.supertypes();
                }
                case Decl.EnumDecl enumeration -> {
                    result.addAll(enumeration.constants());
                    enumeration.fields().forEach(f -> result.add(f.name()));
                    enumeration.methods().forEach(m -> result.add(m.name()));
                    above = enumeration.supertypes();
                }
                default -> {
                    return null;
                }
            }
            Set<String> inheritedMembers = members(above, visited);
            if (inheritedMembers == null) {
                return null;
            }
            result.addAll(inheritedMembers);
        }
        return result;
    }

    /** The type a supertype names, of this file or an imported or same-package file; null when it is not found or is nested. */
    private Decl declarationOf(TypeRef type) {
        String name = type.name();
        int dot = name.lastIndexOf('.');
        String simple = name.substring(dot + 1);
        String samePackage = file.packageName() == null || file.packageName().isEmpty() ? simple : file.packageName() + "." + simple;
        String qualified = dot >= 0 ? name : file.imports().stream().filter(i -> i.kind() == Import.Kind.TYPE
                && i.simpleName().equals(simple)).map(Import::name).findFirst().orElse(samePackage);
        if (dot < 0) {
            Decl own = file.decls().stream().filter(d -> d.name().equals(simple)).findFirst().orElse(null);
            if (own != null) {
                return own;
            }
        }
        for (SourceFile other : siblings) {
            String prefix = other.packageName() == null ? "" : other.packageName() + ".";
            for (Decl decl : other.decls()) {
                if ((prefix + decl.name()).equals(qualified)) {
                    return decl;
                }
            }
        }
        return null;
    }

    private void property(Decl.Property property) {
        declared.add(property.name());
        if (property.init() != null) {
            expr(property.init());
        }
    }

    private void constructor(Decl.Constructor constructor) {
        constructor.params().forEach(p -> declared.add(p.name()));
        constructor.args().forEach(this::expr);
    }

    private void function(Decl.Function fn) {
        fn.params().forEach(p -> declared.add(p.name()));
        if (fn.name().equals("main")) {
            // The arguments of the program, which `fn main()` reads without declaring them.
            declared.add("args");
        }
        if (fn.body() != null) {
            statement(fn.body());
        }
        if (fn.exprBody() != null) {
            expr(fn.exprBody());
        }
    }

    private void statement(Stmt stmt) {
        switch (stmt) {
            case Stmt.Local local -> {
                declared.add(local.name());
                expr(local.init());
            }
            case Stmt.Assign assign -> {
                expr(assign.target());
                expr(assign.value());
            }
            case Stmt.Return ret -> {
                if (ret.value() != null) {
                    expr(ret.value());
                }
            }
            case Stmt.Use use -> {
                if (use.name() != null) {
                    declared.add(use.name());
                }
                if (use.errorName() != null) {
                    declared.add(use.errorName());
                }
                expr(use.resource());
                statement(use.body());
                if (use.handler() != null) {
                    expr(use.handler());
                }
                if (use.exit() != null) {
                    statement(use.exit());
                }
            }
            case Stmt.Jump jump -> { }
            case Stmt.AttemptExit attempt -> {
                if (attempt.errorName() != null) {
                    declared.add(attempt.errorName());
                }
                expr(attempt.body());
                statement(attempt.exit());
            }
            case Stmt.If ifStmt -> {
                expr(ifStmt.condition());
                statement(ifStmt.then());
                if (ifStmt.elseBranch() != null) {
                    statement(ifStmt.elseBranch());
                }
            }
            case Stmt.While loop -> {
                expr(loop.condition());
                statement(loop.body());
            }
            case Stmt.For loop -> {
                declared.add(loop.name());
                expr(loop.iterable());
                statement(loop.body());
            }
            case Stmt.Count loop -> {
                declared.add(loop.name());
                expr(loop.from());
                expr(loop.to());
                if (loop.step() != null) {
                    expr(loop.step());
                }
                statement(loop.body());
            }
            case Stmt.ExprStmt exprStmt -> expr(exprStmt.expr());
            case Stmt.Block block -> block.statements().forEach(this::statement);
        }
    }

    private void expr(Expr expr) {
        switch (expr) {
            case Expr.Name name -> {
                if (inherited == 0) {
                    uses.add(name);
                }
            }
            case Expr.Member member -> {
                qualifier(member.target());
                expr(member.target());
            }
            case Expr.Call call -> {
                if (call.target() != null) {
                    qualifier(call.target());
                    expr(call.target());
                }
                call.args().forEach(this::expr);
            }
            case Expr.GenericNew creation -> creation.args().forEach(this::expr);
            case Expr.MethodRef reference -> {
                qualifier(reference.target());
                expr(reference.target());
            }
            case Expr.NotNull notNull -> expr(notNull.target());
            case Expr.Unary unary -> expr(unary.operand());
            case Expr.Binary binary -> {
                expr(binary.left());
                expr(binary.right());
            }
            case Expr.Is is -> expr(is.target());
            case Expr.When when -> {
                if (when.bindingName() != null) {
                    declared.add(when.bindingName());
                }
                expr(when.subject());
                for (Expr.Arm arm : when.arms()) {
                    arm.body().forEach(this::statement);
                }
            }
            case Expr.Conditional conditional -> {
                expr(conditional.condition());
                expr(conditional.then());
                expr(conditional.otherwise());
            }
            case Expr.Throw thrown -> expr(thrown.value());
            case Expr.Elvis elvis -> {
                expr(elvis.left());
                expr(elvis.right());
            }
            case Expr.Paren paren -> expr(paren.inner());
            case Expr.Try attempt -> expr(attempt.inner());
            case Expr.Attempt attempt -> {
                if (attempt.errorName() != null) {
                    declared.add(attempt.errorName());
                }
                expr(attempt.body());
                expr(attempt.handler());
            }
            case Expr.Lambda lambda -> {
                lambda.params().forEach(p -> declared.add(p.name()));
                if (lambda.params().isEmpty() && !lambda.arrow()) {
                    declared.add("it");
                }
                lambda.body().forEach(this::statement);
            }
            case Expr.Pipe pipe -> {
                expr(pipe.source());
                for (Expr.Stage stage : pipe.stages()) {
                    stage.args().forEach(this::expr);
                    if (stage.lambda() != null) {
                        expr(stage.lambda());
                    }
                }
            }
            default -> { }
        }
    }

    /** A name that something is selected from may start a package. */
    private void qualifier(Expr target) {
        if (target instanceof Expr.Name name) {
            qualifiers.add(name);
        }
    }
}
