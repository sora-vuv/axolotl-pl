package org.axl.compiler.gen;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.axl.compiler.JavaClasses;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.ast.Stmt;
import org.axl.compiler.ast.TypeRef;
import org.axl.compiler.check.Implementations;
import org.axl.compiler.check.Libraries;
import org.axl.compiler.check.TypeInference;

/**
 * A private function or method that the code only refers to, as `Main::mapAuthor` or `this::mapRow`, where Java
 * interfaces whose method declares checked exceptions are expected, such as Spring's `RowMapper`, declares them in
 * Java: javac then checks each reference against its interface, as it checks the lambda that would stand there.
 * A function that is also called declares nothing, since Axolotl code cannot pass the exceptions on.
 * The files of a package share the same index of functions whose references are followed.
 */
@NullMarked public final class References {
    public final SourceFile file;
    public final JavaClasses classes;
    public final Map<String, List<Decl.Function>> byName;
    public final HashSet<String> called;
    public final HashSet<String> unknown;
    public final HashSet<String> referred;
    public final HashMap<String, List<String>> allowed;
    public HashMap<String, TypeRef> types;
    public @Nullable TypeRef result;
    public References(SourceFile file, JavaClasses classes, Map<String, List<Decl.Function>> byName) {
        Nulls.param(file, "file");
        Nulls.param(classes, "classes");
        Nulls.param(byName, "byName");
        this.file = file;
        this.classes = classes;
        this.byName = byName;
        this.called = new HashSet<String>();
        this.unknown = new HashSet<String>();
        this.referred = new HashSet<String>();
        this.allowed = new HashMap<String, List<String>>();
        this.types = new HashMap<String, TypeRef>();
        this.result = null;
    }
    public void visitFile() {
        for (final var d : file.decls()) {
            if (d instanceof Decl.Value d$1) {
                final var type = d$1.type();
                if (type != null) {
                    types.put(d$1.name(), type);
                }
            }
        }
        final var topLevel = new HashMap<String, TypeRef>(types);
        final var signatures = new HashSet<String>();
        for (final var d : file.decls()) {
            types = new HashMap<String, TypeRef>(topLevel);
            switch (d) {
                case Decl.Value d$2 -> {
                    visit(d$2.init(), slotOf(d$2.type()));
                }
                case Decl.Function d$3 -> {
                    function(d$3, signatures);
                }
                case Decl.ClassDecl d$4 -> {
                    for (final var p : d$4.parameters()) {
                        member(p);
                    }
                    for (final var p : d$4.properties()) {
                        member(p);
                    }
                    final var members = new HashMap<String, TypeRef>(types);
                    for (final var p : d$4.properties()) {
                        final var init = p.init();
                        if (init != null) {
                            visit(init, slotOf(p.type()));
                        }
                    }
                    final var superArgs = d$4.superArgs();
                    if (superArgs != null) {
                        visitAll(superArgs);
                    }
                    for (final var k : d$4.constructors()) {
                        types = new HashMap<String, TypeRef>(members);
                        params(k.params());
                        visitAll(k.args());
                    }
                    methods(d$4.methods(), members);
                }
                case Decl.DataClass d$5 -> {
                    params(d$5.fields());
                    final var members = new HashMap<String, TypeRef>(types);
                    final var init = d$5.init();
                    if (init != null) {
                        statement(init);
                    }
                    for (final var k : d$5.constructors()) {
                        types = new HashMap<String, TypeRef>(members);
                        params(k.params());
                        visitAll(k.args());
                    }
                    methods(d$5.methods(), members);
                }
                case Decl.EnumDecl d$6 -> {
                    for (final var args : d$6.arguments()) {
                        visitAll(args);
                    }
                    params(d$6.fields());
                    methods(d$6.methods(), new HashMap<String, TypeRef>(types));
                }
                case Decl.Interface d$7 -> {
                    params(d$7.members());
                    methods(d$7.methods(), new HashMap<String, TypeRef>(types));
                }
            }
        }
    }
    private void member(Decl.Property p) {
        final var type = Nulls.or(p.type(), () -> resultOf(p.init()));
        if (type != null) {
            types.put(p.name(), type);
        }
    }
    /**
     * `Router()`, or `Javalin.create()`: the class created, or the class a static method of a library returns when all its
     * overloads that take as many arguments agree.
     */
    private @Nullable TypeRef resultOf(@Nullable Expr init) {
        if (!(init instanceof Expr.Call init$1)) {
            return null;
        }
        final var target = init$1.target();
        if (target == null && Character.isUpperCase(init$1.name().charAt(0))) {
            return new TypeRef(init$1.pos(), init$1.name(), List.of(), false, List.of());
        }
        if (!(target instanceof Expr.Name target$2) || !Character.isUpperCase(target$2.name().charAt(0)) || types.containsKey(target$2.name())) {
            return null;
        }
        final var library = Libraries.classNamed(file, classes, target$2.name());
        final var result = (library == null ? null : classes.result(library.name(), init$1.name(), init$1.args().size()));
        return (result == null || !result.contains(".") ? null : new TypeRef(init$1.pos(), result, List.of(), false, List.of()));
    }
    private void params(List<Expr.Param> params) {
        for (final var p : params) {
            final var type = p.type();
            if (type != null) {
                types.put(p.name(), type);
            }
        }
    }
    private void methods(List<Decl.Function> methods, Map<String, TypeRef> members) {
        final var signatures = new HashSet<String>();
        for (final var m : methods) {
            types = new HashMap<String, TypeRef>(members);
            function(m, signatures);
        }
    }
    private void function(Decl.Function f, Set<String> signatures) {
        if (byName.containsKey(f.name()) && !signatures.add(f.name() + "/" + f.params().size()) && Nulls.equal(arityOf(f.name()), f.params().size())) {
            unknown.add(f.name());
        }
        params(f.params());
        result = f.returnType();
        final var exprBody = f.exprBody();
        if (exprBody != null) {
            visit(exprBody, slotOf(f.returnType()));
        }
        final var body = f.body();
        if (body != null) {
            statement(body);
        }
        result = null;
    }
    private @Nullable Slot slotOf(@Nullable TypeRef type) {
        return (type == null ? null : new Slot(type, null, "", List.of(), 0));
    }
    public void visit(Expr e, @Nullable Slot slot) {
        Nulls.param(e, "e");
        switch (e) {
            case Expr.Literal e$1 -> {
            }
            case Expr.Name e$2 -> {
            }
            case Expr.Member e$3 -> {
                visit(e$3.target(), null);
            }
            case Expr.Call e$4 -> {
                final var named = byName.get(e$4.name());
                if (byName.isEmpty() || (named != null && (named.stream().anyMatch(f -> Decl.takes(f, e$4.args().size()))))) {
                    called.add(e$4.name());
                }
                final var target = e$4.target();
                if (target != null) {
                    visit(target, null);
                }
                final var owner = ownerOf(e$4);
                final var method = (target == null && Character.isUpperCase(e$4.name().charAt(0)) ? "<init>" : e$4.name());
                var i = 0;
                for (final var a : e$4.args()) {
                    visit(a, (owner == null && target != null ? null : new Slot(null, owner, method, e$4.args(), i)));
                    i += 1;
                }
            }
            case Expr.GenericNew e$5 -> {
                var i = 0;
                for (final var a : e$5.args()) {
                    visit(a, new Slot(null, e$5.type(), "<init>", e$5.args(), i));
                    i += 1;
                }
            }
            case Expr.MethodRef e$6 -> {
                visit(e$6.target(), null);
                referred.add(e$6.name());
                refer(e$6.name(), slot);
            }
            case Expr.ClassLiteral e$7 -> {
            }
            case Expr.NotNull e$8 -> {
                visit(e$8.target(), null);
            }
            case Expr.Unary e$9 -> {
                visit(e$9.operand(), null);
            }
            case Expr.Binary e$10 -> {
                visit(e$10.left(), null);
                visit(e$10.right(), null);
            }
            case Expr.Elvis e$11 -> {
                visit(e$11.left(), null);
                visit(e$11.right(), null);
            }
            case Expr.Is e$12 -> {
                visit(e$12.target(), null);
            }
            case Expr.Conditional e$13 -> {
                visit(e$13.condition(), null);
                visit(e$13.then(), slot);
                visit(e$13.otherwise(), slot);
            }
            case Expr.Throw e$14 -> {
                visit(e$14.value(), null);
            }
            case Expr.When e$15 -> {
                visit(e$15.subject(), null);
                for (final var arm : e$15.arms()) {
                    statements(arm.body());
                }
            }
            case Expr.Paren e$16 -> {
                visit(e$16.inner(), slot);
            }
            case Expr.Try e$17 -> {
                visit(e$17.inner(), null);
            }
            case Expr.Attempt e$18 -> {
                visit(e$18.body(), null);
                visit(e$18.handler(), null);
            }
            case Expr.Lambda e$19 -> {
                final var outer = result;
                result = null;
                statements(e$19.body());
                result = outer;
            }
            case Expr.Pipe e$20 -> {
                visit(e$20.source(), null);
                for (final var stage : e$20.stages()) {
                    if (byName.isEmpty()) {
                        called.add(stage.name());
                    }
                    visitAll(stage.args());
                    final var lambda = stage.lambda();
                    if (lambda != null) {
                        visit(lambda, null);
                    }
                }
            }
        }
    }
    private void visitAll(List<Expr> exprs) {
        for (final var e : exprs) {
            visit(e, null);
        }
    }
    private void statements(List<Stmt> statements) {
        for (final var s : statements) {
            statement(s);
        }
    }
    private void statement(Stmt s) {
        switch (s) {
            case Stmt.Local s$1 -> {
                visit(s$1.init(), slotOf(s$1.type()));
                final var type = Nulls.or(s$1.type(), () -> resultOf(s$1.init()));
                if (type != null) {
                    types.put(s$1.name(), type);
                }
            }
            case Stmt.Assign s$2 -> {
                visit(s$2.target(), null);
                visit(s$2.value(), null);
            }
            case Stmt.Return s$3 -> {
                final var value = s$3.value();
                if (value != null) {
                    visit(value, slotOf(result));
                }
            }
            case Stmt.Jump s$4 -> {
            }
            case Stmt.AttemptExit s$5 -> {
                visit(s$5.body(), null);
                statement(s$5.exit());
            }
            case Stmt.Use s$6 -> {
                visit(s$6.resource(), null);
                statement(s$6.body());
                final var handler = s$6.handler();
                if (handler != null) {
                    visit(handler, null);
                }
                final var exit = s$6.exit();
                if (exit != null) {
                    statement(exit);
                }
            }
            case Stmt.If s$7 -> {
                visit(s$7.condition(), null);
                statement(s$7.then());
                final var otherwise = s$7.elseBranch();
                if (otherwise != null) {
                    statement(otherwise);
                }
            }
            case Stmt.While s$8 -> {
                visit(s$8.condition(), null);
                statement(s$8.body());
            }
            case Stmt.For s$9 -> {
                visit(s$9.iterable(), null);
                statement(s$9.body());
            }
            case Stmt.Count s$10 -> {
                visit(s$10.from(), null);
                visit(s$10.to(), null);
                final var step = s$10.step();
                if (step != null) {
                    visit(step, null);
                }
                statement(s$10.body());
            }
            case Stmt.ExprStmt s$11 -> {
                visit(s$11.expr(), null);
            }
            case Stmt.Block s$12 -> {
                statements(s$12.statements());
            }
        }
    }
    /** A class named before the dot, the type of a named receiver or the class created. */
    private @Nullable String ownerOf(Expr.Call call) {
        final var target = call.target();
        if (target == null) {
            return (Character.isUpperCase(call.name().charAt(0)) ? call.name() : null);
        }
        if (!(target instanceof Expr.Name target$1)) {
            return null;
        }
        final var type = types.get(target$1.name());
        if (type != null) {
            return type.name();
        }
        return (Character.isUpperCase(target$1.name().charAt(0)) ? target$1.name() : null);
    }
    private void refer(String name, @Nullable Slot slot) {
        final var arity = arityOf(name);
        final var here = (slot == null || arity == null ? null : allowedAt(slot, arity));
        if (here == null) {
            unknown.add(name);
            return;
        }
        final var before = allowed.get(name);
        allowed.put(name, (before == null ? here : before.stream().filter(x -> here.contains(x)).toList()));
    }
    /** The number of parameters of the target functions and methods of that name, or null when they differ or there is none. */
    private @Nullable Integer arityOf(String name) {
        final var named = byName.get(name);
        if (named == null) {
            return null;
        }
        final var count = named.getFirst().params().size();
        return (named.stream().allMatch(f -> f.params().size() == count) ? count : null);
    }
    /**
     * The checked exceptions that the method of each Java interface that may stand in the slot declares, the interfaces
     * whose method takes that many parameters; null when the slot takes none.
     */
    private @Nullable List<String> allowedAt(Slot slot, int arity) {
        @Nullable List<String> result = null;
        for (final var candidate : interfacesAt(slot)) {
            for (final var method : Nulls.stream(classes.methods(candidate)).filter(m -> m.typeVariables().size() == arity).toList()) {
                final var declared = classes.thrown(candidate, method.name(), arity);
                final List<String> thrown = (declared == null ? List.of() : declared);
                final var common = result;
                result = (common == null ? thrown : common.stream().filter(x -> thrown.contains(x)).toList());
            }
        }
        return result;
    }
    /** The interfaces that may stand in the slot: the written type, or the parameters at its place of the methods of its owner. */
    private List<String> interfacesAt(Slot slot) {
        final var result = new ArrayList<String>();
        final var type = slot.type();
        if (type != null) {
            final var library = Libraries.classNamed(file, classes, type.name());
            if (library != null && library.shape().isInterface()) {
                result.add(library.name());
            }
            return result;
        }
        final var owner = slot.owner();
        final var owners = (owner != null ? List.of(owner) : file.imports().stream()
                .filter(i -> i.kind() != Import.Kind.TYPE && java.util.Objects.equals(i.simpleName(), slot.method()) && i.name().contains("."))
                .map(Nulls.nonNull(i -> i.name().substring(0, i.name().lastIndexOf(".")))).distinct().toList());
        for (final var name : owners) {
            final var library = Libraries.classNamed(file, classes, name);
            if (library == null) {
                return List.of();
            }
            final var signatures = (owner == null ? classes.importedSignatures(library.name(), slot.method(), Nulls.<String>or(file.packageName(), () -> "")) :
                    classes.signatures(library.name(), slot.method()));
            for (final var signature : signatures) {
                final var parameters = signature.parameters();
                final var fixed = (signature.varargs() ? parameters.size() - 1 : parameters.size());
                if (slot.args().size() < fixed || (!signature.varargs() && slot.args().size() != fixed)) {
                    continue;
                }
                if (owner == null && !argumentsFit(slot, parameters, fixed)) {
                    continue;
                }
                if (slot.index() >= fixed && owner != null) {
                    continue;
                }
                final var parameter = (slot.index() < fixed ? parameters.get(slot.index()) :
                        parameters.getLast().substring(0, parameters.getLast().length() - 2));
                final var shape = classes.shape(parameter);
                if (shape != null && shape.isInterface()) {
                    result.add(parameter);
                } else if (owner == null && shape == null && !parameter.endsWith("[]") && !JAVA_PRIMITIVES.contains(parameter)) {
                    return List.of();
                }
            }
        }
        return result;
    }
    /** Drop only overloads that cannot take a literal at another fixed position. */
    private boolean argumentsFit(Slot slot, List<String> parameters, int fixed) {
        var i = 0;
        while (i < fixed) {
            if (i != slot.index() && !literalFits(slot.args().get(i), parameters.get(i))) {
                return false;
            }
            i += 1;
        }
        return true;
    }
    private boolean literalFits(Expr arg, String parameter) {
        if (arg instanceof Expr.Paren arg$1) {
            return literalFits(arg$1.inner(), parameter);
        }
        if (arg instanceof Expr.Unary arg$2 && (arg$2.op().equals("-") || arg$2.op().equals("+"))) {
            return literalFits(arg$2.operand(), parameter);
        }
        if (!(arg instanceof Expr.Literal arg$3)) {
            return true;
        }
        final var type = TypeInference.typeOf(file, arg$3);
        if (type == null) {
            return true;
        }
        final var name = type.name();
        if (parameter.equals("boolean")) {
            return java.util.Objects.equals(name, "Boolean");
        }
        if (parameter.equals("byte") || parameter.equals("short") || parameter.equals("char")) {
            return false;
        }
        final var rank = List.of("int", "long", "float", "double").indexOf(parameter);
        if (rank >= 0) {
            final var actual = List.of("Int", "Long", "Float", "Double").indexOf(name);
            return actual >= 0 && actual <= rank;
        }
        final var boxed = (java.util.Objects.equals(name, "Int") ? "java.lang.Integer" : "java.lang." + name);
        return !parameter.contains(".") || classes.shape(parameter) == null || classes.shape(boxed) == null ||
                Implementations.javaSubtype(classes, boxed, parameter);
    }
    private static final Set<String> JAVA_PRIMITIVES = Set.of("boolean", "byte", "short", "char", "int", "long", "float", "double");
    /** A written type or an argument of a call. Without a written type or owner, look up the static imports. */
    @SuppressWarnings("EffectivelyPrivate") private record Slot(@Nullable TypeRef type, @Nullable String owner, String method, List<Expr> args, int index) {}
    /** The private functions of a file and the private methods of its types, which only the file can call. */
    private static List<Decl.Function> privateFunctions(SourceFile file) {
        final var result = new ArrayList<Decl.Function>();
        for (final var d : file.decls()) {
            final List<Decl.Function> methods = switch (d) {
                case Decl.Function d$1 -> List.of(d$1);
                case Decl.ClassDecl d$2 -> d$2.methods();
                case Decl.DataClass d$3 -> d$3.methods();
                case Decl.EnumDecl d$4 -> d$4.methods();
                case null, default -> List.of();
            };
            result.addAll(methods.stream().filter(m -> m.isPrivate()).toList());
        }
        return result;
    }
    /** The names the file calls or refers to with `::`, which tell the methods of a private type that it uses. */
    public static Set<String> usedNames(SourceFile file, JavaClasses classes) {
        Nulls.param(file, "file");
        Nulls.param(classes, "classes");
        final var references = new References(file, classes, Map.of());
        references.visitFile();
        final var names = new HashSet<String>(references.called);
        names.addAll(references.referred);
        return names;
    }
    /** The checked exceptions each private function or method that the file only refers to declares, by name; none for the others. */
    public static Map<String, List<String>> referenceThrows(SourceFile file, JavaClasses classes) {
        Nulls.param(file, "file");
        Nulls.param(classes, "classes");
        final var functions = privateFunctions(file);
        final var references = new References(file, classes, Nulls.groupBy(functions.stream(), f -> f.name()));
        references.visitFile();
        final var result = new HashMap<String, List<String>>();
        for (final var f : functions) {
            final var name = f.name();
            final var allowed = references.allowed.get(name);
            if (allowed != null && !allowed.isEmpty() && !references.called.contains(name) && !references.unknown.contains(name)) {
                result.put(name, allowed);
            }
        }
        return result;
    }
    /**
     * The checked exceptions that a function or method of the package which its files only refer to may throw, by name: those
     * that every Java interface it is referred to as allows, such as Javalin's `Handler` for `app.get("/x", controller::show)`.
     * files are the files of one package. Its Java declares the ones its body throws (see Completions in the javac module), so
     * that a call from another package handles them as a call of a Java method that declares them.
     */
    public static Map<String, List<String>> packageReferenceThrows(List<SourceFile> files, JavaClasses classes) {
        Nulls.param(files, "files");
        Nulls.param(classes, "classes");
        final var targets = new ArrayList<Decl.Function>();
        for (final var file : files) {
            for (final var d : file.decls()) {
                final List<Decl.Function> functions = switch (d) {
                    case Decl.Function d$1 -> List.of(d$1);
                    case Decl.ClassDecl d$2 -> d$2.methods();
                    case Decl.DataClass d$3 -> d$3.methods();
                    case Decl.EnumDecl d$4 -> d$4.methods();
                    case null, default -> List.of();
                };
                targets.addAll(functions.stream().filter(f -> !f.isPrivate()).toList());
            }
        }
        final var byName = Nulls.groupBy(targets.stream(), f -> f.name());
        final var called = new HashSet<String>();
        final var unknown = new HashSet<String>();
        final var allowed = new HashMap<String, List<String>>();
        for (final var file : files) {
            final var references = new References(file, classes, byName);
            references.visitFile();
            called.addAll(references.called);
            unknown.addAll(references.unknown);
            for (final var entry : references.allowed.entrySet()) {
                final var before = allowed.get(entry.getKey());
                final var here = entry.getValue();
                allowed.put(entry.getKey(), (before == null ? here : before.stream().filter(x -> here.contains(x)).toList()));
            }
        }
        final var result = new HashMap<String, List<String>>();
        for (final var entry : allowed.entrySet()) {
            final var name = entry.getKey();
            if (!entry.getValue().isEmpty() && !called.contains(name) && !unknown.contains(name)) {
                result.put(name, entry.getValue());
            }
        }
        return result;
    }
}
