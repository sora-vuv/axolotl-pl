package org.axl.compiler.check;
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
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.ast.Stmt;
import org.axl.compiler.ast.TypeRef;
import static org.axl.compiler.check.Implementations.typeNamed;

/**
 * The type of a top-level `val` without a written type, from what the file itself says: literals,
 * operators, constructors, other values and the result types of its functions. Anything that needs
 * the classpath is left to javac (see JavaTypes).
 */
@NullMarked public final class TypeInference {
    public final SourceFile file;
    public final Map<String, TypeRef> known;
    public final List<SourceFile> siblings;
    public final HashSet<String> inProgress;
    /** The methods of the class whose properties are being typed: a call without a receiver may be to one. */
    public List<Decl.Function> methods;
    /** The classes of the classpath, whose methods may tell a primitive result; null where only the build counts. */
    public @Nullable JavaClasses classes;
    public TypeInference(SourceFile file, Map<String, TypeRef> known, List<SourceFile> siblings) {
        Nulls.param(file, "file");
        Nulls.param(known, "known");
        Nulls.param(siblings, "siblings");
        this.file = file;
        this.known = known;
        this.siblings = siblings;
        this.inProgress = new HashSet<String>();
        this.methods = List.of();
        this.classes = null;
    }
    public @Nullable TypeRef value(Decl.Value value) {
        Nulls.param(value, "value");
        if (value.type() != null) {
            return value.type();
        }
        if (known.containsKey(value.name())) {
            return known.get(value.name());
        }
        if (!inProgress.add(value.name())) {
            return null;
        }
        final var type = of(value.init());
        inProgress.remove(value.name());
        return type;
    }
    public @Nullable TypeRef of(Expr expr) {
        Nulls.param(expr, "expr");
        switch (expr) {
            case Expr.Literal expr$1 -> {
                return literal(expr$1);
            }
            case Expr.Paren expr$2 -> {
                return of(expr$2.inner());
            }
            case Expr.Unary expr$3 -> {
                return (java.util.Objects.equals(expr$3.op(), "!") ? simple("Boolean", expr$3.pos()) : of(expr$3.operand()));
            }
            case Expr.Binary expr$4 -> {
                return binary(expr$4);
            }
            case Expr.Elvis expr$5 -> {
                return elvis(expr$5);
            }
            case Expr.Is expr$6 -> {
                return simple("Boolean", expr$6.pos());
            }
            case Expr.Name expr$7 -> {
                return Nulls.or(known.get(expr$7.name()), () -> topLevelValue(expr$7.name()));
            }
            case Expr.Call expr$8 -> {
                return (expr$8.target() == null ? call(expr$8) : Nulls.<@Nullable TypeRef>or(siblingCall(expr$8), () -> member(expr$8)));
            }
            case Expr.Member expr$9 -> {
                return field(expr$9);
            }
            case Expr.GenericNew expr$10 -> {
                return (expr$10.typeArgs().isEmpty() ? null : new TypeRef(expr$10.pos(), expr$10.type(), expr$10.typeArgs(), false, List.of()));
            }
            case Expr.NotNull expr$11 -> {
                return nonNull(of(expr$11.target()));
            }
            case Expr.Conditional expr$12 -> {
                return (isThrow(expr$12.then()) ? of(expr$12.otherwise()) : (isThrow(expr$12.otherwise()) ? of(expr$12.then()) :
                        common(of(expr$12.then()), of(expr$12.otherwise()))));
            }
            case Expr.When expr$13 -> {
                return whenType(expr$13);
            }
            case Expr.Try expr$14 -> {
                return okType(of(expr$14.inner()));
            }
            case Expr.ClassLiteral expr$15 -> {
                return classOf(expr$15);
            }
            case Expr.Attempt expr$16 -> {
                return (throwsInstead(expr$16) ? of(expr$16.body()) : resultOf(of(expr$16.body()), of(expr$16.handler()), expr$16.pos()));
            }
            default -> {
                return null;
            }
        }
    }
    /** The type of a `when` whose branches end with values of the same simple type; a `throw` gives none. */
    private @Nullable TypeRef whenType(Expr.When w) {
        @Nullable TypeRef type = null;
        for (final var arm : w.arms()) {
            final var last = (arm.body().isEmpty() ? null : arm.body().getLast());
            if (!(last instanceof Stmt.ExprStmt last$1)) {
                return null;
            }
            if (!isThrow(last$1.expr())) {
                final var value = of(last$1.expr());
                type = (type == null || value == null ? value : common(type, value));
                if (type == null) {
                    return null;
                }
            }
        }
        return type;
    }
    private @Nullable TypeRef classOf(Expr.ClassLiteral e) {
        final var name = Expr.pathName(e.target());
        return (name == null ? null : new TypeRef(e.pos(), "Class", List.of(simple(name, e.pos())), false, List.of()));
    }
    /** The value type of a `Result<T, E>`. */
    private @Nullable TypeRef okType(@Nullable TypeRef result) {
        if (result == null || !(java.util.Objects.equals(result.name(), "Result") || java.util.Objects.equals(result.name(), "axl.lang.Result")) || result.args().size() != 2) {
            return null;
        }
        return result.args().getFirst();
    }
    /** The type of two branches when they have the same simple type, such as `Int` and `Int?`. */
    private @Nullable TypeRef common(@Nullable TypeRef a, @Nullable TypeRef b) {
        if (a == null || b == null || !a.name().equals(b.name()) || !a.args().isEmpty() || !b.args().isEmpty()) {
            return null;
        }
        return new TypeRef(a.pos(), a.name(), a.args(), a.nullable() || b.nullable(), a.annotations());
    }
    private @Nullable TypeRef literal(Expr.Literal l) {
        final var text = l.text();
        if (text.startsWith("\"")) {
            return simple("String", l.pos());
        }
        if (java.util.Objects.equals(text, "true") || java.util.Objects.equals(text, "false")) {
            return simple("Boolean", l.pos());
        }
        if (java.util.Objects.equals(text, "null") || text.startsWith("'")) {
            return null;
        }
        final var last = Character.toLowerCase(text.charAt(text.length() - 1));
        if (last == 'l') {
            return simple("Long", l.pos());
        }
        final var hex = text.startsWith("0x") || text.startsWith("0X");
        if (!hex && (text.contains(".") || text.contains("e") || text.contains("E") || last == 'd')) {
            return simple((last == 'f' ? "Float" : "Double"), l.pos());
        }
        return simple((last == 'f' && !hex ? "Float" : "Int"), l.pos());
    }
    private @Nullable TypeRef binary(Expr.Binary b) {
        if (comparisons.contains(b.op())) {
            return simple("Boolean", b.pos());
        }
        final var left = of(b.left());
        final var right = of(b.right());
        if (java.util.Objects.equals(b.op(), "+") && (isString(left) || isString(right))) {
            return simple("String", b.pos());
        }
        if (left == null || right == null || !numbers.contains(left.name()) || !numbers.contains(right.name())) {
            return null;
        }
        return (numbers.indexOf(left.name()) >= numbers.indexOf(right.name()) ? nonNull(left) : nonNull(right));
    }
    /** `a ?: b` has the type of `b` when both sides agree; otherwise javac decides. */
    private @Nullable TypeRef elvis(Expr.Elvis e) {
        final var left = of(e.left());
        if (isThrow(e.right())) {
            return (left == null ? null : new TypeRef(left.pos(), left.name(), left.args(), false, left.annotations()));
        }
        final var right = of(e.right());
        return (right != null && left != null && sameType(left, right) ? right : null);
    }
    private @Nullable TypeRef call(Expr.Call c) {
        final var own = methods.stream().filter(m -> m.name().equals(c.name()) && Decl.takes(m, c.args().size())).toList();
        if (!own.isEmpty()) {
            return (own.size() == 1 && own.getFirst().typeParams().isEmpty() ? own.getFirst().returnType() : null);
        }
        final var candidates = new ArrayList<Decl.Function>();
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.Function decl$1 && decl$1.name().equals(c.name()) && Decl.takes(decl$1, c.args().size())) {
                candidates.add(decl$1);
            }
        }
        if (candidates.size() == 1) {
            return candidates.getFirst().returnType();
        }
        if (candidates.size() > 1) {
            return null;
        }
        if (isImportedFunction(c.name())) {
            return importedCall(c);
        }
        if (Character.isUpperCase(c.name().charAt(0)) && !java.util.Objects.equals(c.name(), "Ok") && !java.util.Objects.equals(c.name(), "Err")) {
            return simple(c.name(), c.pos());
        }
        return null;
    }
    /**
     * `view(id)` of `import fn app.Views.view`, or of a file of the package, which the file imports too: what the
     * function of the build returns, when it is the only one the name and the arguments can call.
     */
    private @Nullable TypeRef importedCall(Expr.Call c) {
        @Nullable TypeRef found = null;
        var count = 0;
        for (final var i : file.imports()) {
            if (i.kind() == Import.Kind.FN && i.simpleName().equals(c.name())) {
                final var owner = i.name().substring(0, i.name().lastIndexOf("."));
                final var sibling = Nulls.first(siblings.stream().filter(s -> qualifiedClass(s).equals(owner)).iterator());
                if (sibling == null) {
                    return null;
                }
                for (final var decl : sibling.decls()) {
                    if (decl instanceof Decl.Function decl$1 && !decl$1.isPrivate() && decl$1.name().equals(c.name()) && Decl.takes(decl$1, c.args().size())) {
                        count += 1;
                        final var type = decl$1.returnType();
                        found = (type == null || !decl$1.typeParams().isEmpty() ? null : asWrittenHere(type, sibling));
                    }
                }
            }
        }
        return (count == 1 ? found : null);
    }
    private String qualifiedClass(SourceFile source) {
        final var packageName = source.packageName();
        return (packageName == null || packageName.isEmpty() ? source.className() : packageName + "." + source.className());
    }
    /** `Parse.number(s)`: what the function of that file of the build returns, when the file is known. */
    private @Nullable TypeRef siblingCall(Expr.Call c) {
        final var target = c.target();
        if (!(target instanceof Expr.Name target$1) || c.safe()) {
            return null;
        }
        for (final var sibling : siblings) {
            if (sibling.className().equals(target$1.name()) && samePackage(sibling)) {
                final var candidates = new ArrayList<Decl.Function>();
                for (final var decl : sibling.decls()) {
                    if (decl instanceof Decl.Function decl$2 && !decl$2.isPrivate() && decl$2.name().equals(c.name()) && Decl.takes(decl$2, c.args().size())) {
                        candidates.add(decl$2);
                    }
                }
                final var type = (candidates.size() == 1 && candidates.getFirst().typeParams().isEmpty() ? candidates.getFirst().returnType() : null);
                return (type == null ? null : asWrittenHere(type, sibling));
            }
        }
        return null;
    }
    /**
     * A type written in another file of the build, with the names that file imports or declares inside its own
     * class written out where this file does not import them, so that the Java of this file can name it:
     * `java.util.List<String>` for `List<String>`.
     */
    private TypeRef asWrittenHere(TypeRef type, SourceFile owner) {
        if (owner.path().equals(file.path())) {
            return type;
        }
        final var name = type.name();
        final var qualified = (name.contains(".") ? null : qualifiedIn(name, owner));
        final var imported = qualified != null && (Nulls.stream(file.imports()).anyMatch(i -> i.kind() == Import.Kind.TYPE && i.name().equals(qualified)));
        final var written = (qualified == null || imported ? name : qualified);
        return new TypeRef(type.pos(), written, Nulls.stream(type.args()).map(Nulls.nonNull(a -> asWrittenHere(a, owner))).toList(), type.nullable(), type.annotations());
    }
    /**
     * The qualified name of a type that a file names by its simple name: one it imports, declares inside its own class or
     * finds in another file of its package.
     */
    private @Nullable String qualifiedIn(String name, SourceFile owner) {
        final var imported = Nulls.first(Nulls.stream(owner.imports()).filter(i -> i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.simpleName(), name)).iterator());
        if (imported != null) {
            return imported.name();
        }
        final var files = new ArrayList<SourceFile>(siblings);
        files.add(file);
        final var declaring = (nestsType(owner, name, true) ? owner :
                Nulls.first(files.stream().filter(s -> !s.path().equals(owner.path()) && sameName(s.packageName(), owner.packageName()) &&
                nestsType(s, name, false))
                .iterator()));
        if (declaring == null || (!declaring.path().equals(owner.path()) && declaring.path().equals(file.path()))) {
            return null;
        }
        final var packageName = declaring.packageName();
        return ((packageName == null ? "" : packageName + ".")) + declaring.className() + "." + name;
    }
    private boolean nestsType(SourceFile source, String name, boolean own) {
        return !name.equals(source.className()) && (Nulls.stream(source.decls()).anyMatch(d -> isType(d) && java.util.Objects.equals(d.name(), name) && (own || !d.isPrivate())));
    }
    private boolean sameName(@Nullable String a, @Nullable String b) {
        return (a == null ? b == null : java.util.Objects.equals(a, b));
    }
    /** The file of the build that declares a type that `typeNamed` found. */
    private SourceFile declaringFile(Decl decl) {
        if (file.decls().contains(decl)) {
            return file;
        }
        for (final var sibling : siblings) {
            if (samePackage(sibling) && sibling.decls().contains(decl)) {
                return sibling;
            }
        }
        return file;
    }
    private boolean samePackage(SourceFile other) {
        final var own = file.packageName();
        final var theirs = other.packageName();
        return (own == null ? Boolean.valueOf(theirs == null) : own.equals(theirs));
    }
    /**
     * `p.x()` on a data class or class of the build, `s.length()` on a String, `System.nanoTime()`: what
     * the receiver's declaration or the JDK's gives, when the receiver's type is known.
     */
    private @Nullable TypeRef member(Expr.Call c) {
        final var target = c.target();
        if (target == null) {
            return null;
        }
        if (target instanceof Expr.Name target$1 && Character.isUpperCase(target$1.name().charAt(0)) && !known.containsKey(target$1.name())) {
            return staticCall(target$1.name(), c);
        }
        final var receiver = of(target);
        if (receiver == null) {
            return null;
        }
        final var own = (c.args().isEmpty() ? fieldOf(receiver, c.name()) : null);
        final var type = Nulls.or(own, () -> Nulls.or(methodOf(receiver, c), () -> Nulls.or(jdkMethod(receiver, c), () -> classpathMethod(receiver.name(), c))));
        return (type == null || !c.safe() ? type : new TypeRef(type.pos(), type.name(), type.args(), true, type.annotations()));
    }
    /** `options.columnWidth`: the written type of that field of a data class or class of the build. */
    private @Nullable TypeRef field(Expr.Member m) {
        final var receiver = of(m.target());
        final var type = (receiver == null ? null : fieldOf(receiver, m.name()));
        return (type == null || !m.safe() ? type : new TypeRef(type.pos(), type.name(), type.args(), true, type.annotations()));
    }
    /** The written result of the one method of that name and arity of a type of the build, with the receiver's type arguments. */
    private @Nullable TypeRef methodOf(TypeRef receiver, Expr.Call c) {
        final var decl = typeNamed(receiver.name());
        if (decl == null) {
            return null;
        }
        final var params = typeParamsOf(decl);
        if (!params.isEmpty() && params.size() != receiver.args().size()) {
            return null;
        }
        final var value = (decl instanceof Decl.Interface decl$1 && c.args().isEmpty() ? Nulls.first(Nulls.stream(decl$1.members()).filter(m -> m.name().equals(c.name())).iterator()) : null);
        final var valueType = Nulls.map(value, $n1 -> $n1.type());
        if (valueType != null) {
            return Implementations.substitute(asWrittenHere(valueType, declaringFile(decl)), params, receiver.args());
        }
        final List<Decl.Function> methods = switch (decl) {
            case Decl.DataClass decl$2 -> decl$2.methods();
            case Decl.ClassDecl decl$3 -> decl$3.methods();
            case Decl.Interface decl$4 -> decl$4.methods();
            case null, default -> List.of();
        };
        final var named = methods.stream().filter(m -> m.name().equals(c.name()) && Decl.takes(m, c.args().size())).toList();
        if (named.size() != 1 || !named.getFirst().typeParams().isEmpty()) {
            return null;
        }
        final var type = named.getFirst().returnType();
        return (type == null ? null : Implementations.substitute(asWrittenHere(type, declaringFile(decl)), params, receiver.args()));
    }
    /** The field a data class or class of the build gives under this name, with the receiver's type arguments. */
    private @Nullable TypeRef fieldOf(TypeRef receiver, String name) {
        final var decl = typeNamed(receiver.name());
        if (decl == null) {
            return null;
        }
        final var params = typeParamsOf(decl);
        if (!params.isEmpty() && params.size() != receiver.args().size()) {
            return null;
        }
        final var field = Nulls.first(fieldsOf(decl).stream().filter(f -> java.util.Objects.equals(f.name(), name)).iterator());
        final var type = Nulls.map(field, $n1 -> $n1.type());
        return (type == null ? null : Implementations.substitute(asWrittenHere(type, declaringFile(decl)), params, receiver.args()));
    }
    private @Nullable Decl typeNamed(String name) {
        final var simple = simpleName(name);
        for (final var decl : file.decls()) {
            if ((decl instanceof Decl.DataClass decl$1 || decl instanceof Decl.ClassDecl decl$2 || decl instanceof Decl.Interface decl$3) && java.util.Objects.equals(decl.name(), simple)) {
                return decl;
            }
        }
        for (final var sibling : siblings) {
            if (samePackage(sibling)) {
                for (final var decl : sibling.decls()) {
                    if ((decl instanceof Decl.DataClass decl$4 || decl instanceof Decl.ClassDecl decl$5 || decl instanceof Decl.Interface decl$6) && java.util.Objects.equals(decl.name(), simple)) {
                        return decl;
                    }
                }
            }
        }
        return null;
    }
    /** A few methods of the types every program uses, typed as javac types them. */
    private @Nullable TypeRef jdkMethod(TypeRef receiver, Expr.Call c) {
        final var name = c.name();
        final var owner = simpleName(receiver.name());
        final var pos = c.pos();
        final var arity = c.args().size();
        if (java.util.Objects.equals(name, "toString") && arity == 0) {
            return simple("String", pos);
        }
        if (java.util.Objects.equals(name, "hashCode") && arity == 0) {
            return simple("Int", pos);
        }
        if (java.util.Objects.equals(name, "equals") && arity == 1) {
            return simple("Boolean", pos);
        }
        if (owner.equals("String")) {
            if (STRING_STRINGS.contains(name)) {
                return simple("String", pos);
            }
            if (STRING_INTS.contains(name)) {
                return simple("Int", pos);
            }
            if (STRING_BOOLEANS.contains(name)) {
                return simple("Boolean", pos);
            }
            if (java.util.Objects.equals(name, "lines") && arity == 0) {
                return new TypeRef(pos, STREAM, List.of(simple("String", pos)), false, List.of());
            }
            return (java.util.Objects.equals(name, "charAt") ? simple("Character", pos) : null);
        }
        if (owner.equals("Stream") && STREAM_KEEPS.contains(name)) {
            return (receiver.args().size() == 1 ? nonNull(receiver) : null);
        }
        if (owner.equals("Optional") && java.util.Objects.equals(name, "filter")) {
            return (receiver.args().size() == 1 ? nonNull(receiver) : null);
        }
        if (COLLECTIONS.contains(owner)) {
            if (java.util.Objects.equals(name, "stream") && arity == 0) {
                return (receiver.args().size() == 1 ? new TypeRef(pos, STREAM, receiver.args(), false, List.of()) : null);
            }
            if (java.util.Objects.equals(name, "size") || java.util.Objects.equals(name, "indexOf")) {
                return simple("Int", pos);
            }
            if (java.util.Objects.equals(name, "isEmpty") || java.util.Objects.equals(name, "contains") || java.util.Objects.equals(name, "add")) {
                return simple("Boolean", pos);
            }
            if ((java.util.Objects.equals(name, "subList") || java.util.Objects.equals(name, "reversed")) && owner.equals("List")) {
                return nonNull(receiver);
            }
            final var element = receiver.args().size() == 1 && arity <= 1 && (java.util.Objects.equals(name, "get") || java.util.Objects.equals(name, "getFirst") || java.util.Objects.equals(name, "getLast"));
            return (element ? receiver.args().getFirst() : null);
        }
        if (MAPS.contains(owner)) {
            if (java.util.Objects.equals(name, "size")) {
                return simple("Int", pos);
            }
            if (java.util.Objects.equals(name, "isEmpty") || java.util.Objects.equals(name, "containsKey") || java.util.Objects.equals(name, "containsValue")) {
                return simple("Boolean", pos);
            }
            if (receiver.args().size() != 2) {
                return null;
            }
            final var value = receiver.args().get(1);
            if (java.util.Objects.equals(name, "keySet")) {
                return new TypeRef(pos, "Set", List.of(receiver.args().get(0)), false, List.of());
            }
            if (java.util.Objects.equals(name, "values")) {
                return new TypeRef(pos, "Collection", List.of(value), false, List.of());
            }
            return (java.util.Objects.equals(name, "get") && arity == 1 ? new TypeRef(pos, value.name(), value.args(), true, List.of()) : null);
        }
        return null;
    }
    /** `System.nanoTime()`, `Math.max(a, b)`, `Integer.parseInt(s)`, `Instant.now()`: the JDK's static methods every program uses. */
    private @Nullable TypeRef staticCall(String owner, Expr.Call c) {
        final var name = c.name();
        final var pos = c.pos();
        final var arity = c.args().size();
        if (owner.equals("System")) {
            if (java.util.Objects.equals(name, "nanoTime") || java.util.Objects.equals(name, "currentTimeMillis")) {
                return simple("Long", pos);
            }
            if (java.util.Objects.equals(name, "lineSeparator")) {
                return simple("String", pos);
            }
            return ((java.util.Objects.equals(name, "getProperty") || java.util.Objects.equals(name, "getenv")) && arity == 1 ? new TypeRef(pos, "String", new ArrayList<TypeRef>(), true, List.of()) : null);
        }
        if (owner.equals("Math")) {
            if (MATH_DOUBLES.contains(name)) {
                return simple("Double", pos);
            }
            if (java.util.Objects.equals(name, "round") && arity == 1) {
                final var $t1 = Nulls.map(of(c.args().getFirst()), $n1 -> $n1.name());
                return simple(("Float".equals($t1) ? "Int" : "Long"), pos);
            }
            if (!(java.util.Objects.equals(name, "max") || name.equals("min") || java.util.Objects.equals(name, "abs")) || arity == 0) {
                return null;
            }
            @Nullable TypeRef widest = null;
            for (final var arg : c.args()) {
                final var type = of(arg);
                if (type == null || !numbers.contains(type.name())) {
                    return null;
                }
                widest = (widest == null || numbers.indexOf(type.name()) > numbers.indexOf(widest.name()) ? nonNull(type) : widest);
            }
            return widest;
        }
        if (owner.equals("Integer") || owner.equals("Long") || owner.equals("Float") || owner.equals("Double") || owner.equals("Boolean")) {
            final var own = (owner.equals("Integer") ? "Int" : owner);
            if (name.startsWith("parse") || java.util.Objects.equals(name, "valueOf") || java.util.Objects.equals(name, "sum") || java.util.Objects.equals(name, "max") || java.util.Objects.equals(name, "min")) {
                return simple(own, pos);
            }
            if (java.util.Objects.equals(name, "compare") || java.util.Objects.equals(name, "signum") || java.util.Objects.equals(name, "bitCount")) {
                return simple("Int", pos);
            }
            return (java.util.Objects.equals(name, "toString") || java.util.Objects.equals(name, "toHexString") || java.util.Objects.equals(name, "toBinaryString") ? simple("String", pos) : null);
        }
        if (owner.equals("Character")) {
            if (name.startsWith("is")) {
                return simple("Boolean", pos);
            }
            if (java.util.Objects.equals(name, "toUpperCase") || java.util.Objects.equals(name, "toLowerCase") || java.util.Objects.equals(name, "valueOf")) {
                return simple("Character", pos);
            }
            return (java.util.Objects.equals(name, "getNumericValue") || java.util.Objects.equals(name, "compare") || java.util.Objects.equals(name, "digit") ? simple("Int", pos) : null);
        }
        if (owner.equals("String")) {
            return (java.util.Objects.equals(name, "valueOf") || java.util.Objects.equals(name, "join") || java.util.Objects.equals(name, "format") ? simple("String", pos) : null);
        }
        if (owner.equals("Objects")) {
            if (java.util.Objects.equals(name, "equals") || java.util.Objects.equals(name, "isNull") || java.util.Objects.equals(name, "nonNull")) {
                return simple("Boolean", pos);
            }
            if (java.util.Objects.equals(name, "hash") || java.util.Objects.equals(name, "hashCode")) {
                return simple("Int", pos);
            }
            if (java.util.Objects.equals(name, "toString")) {
                return simple("String", pos);
            }
            return (java.util.Objects.equals(name, "requireNonNull") && arity >= 1 ? nonNull(of(c.args().getFirst())) : null);
        }
        if (owner.equals("List") || owner.equals("Set") || owner.equals("Stream")) {
            return (java.util.Objects.equals(name, "of") && arity > 0 ? elementsOf(owner, c.args(), pos) : null);
        }
        if (owner.equals("Files")) {
            if (java.util.Objects.equals(name, "lines")) {
                return new TypeRef(pos, STREAM, List.of(simple("String", pos)), false, List.of());
            }
            final var paths = java.util.Objects.equals(name, "list") || java.util.Objects.equals(name, "walk") || java.util.Objects.equals(name, "find");
            return (paths ? new TypeRef(pos, STREAM, List.of(simple("java.nio.file.Path", pos)), false, List.of()) : null);
        }
        if (VALUE_TYPES.contains(owner)) {
            return simple((owner.equals("Paths") ? "Path" : owner), pos);
        }
        return classpathMethod(owner, c);
    }
    /**
     * `reader.read()`, `Byte.toUnsignedInt(b)`: a method of a class of the classpath whose overloads of that
     * arity agree on a primitive result, which cannot be null. Other results keep the nullness Java gives them.
     */
    private @Nullable TypeRef classpathMethod(String owner, Expr.Call c) {
        final var known = classes;
        if (known == null || typeNamed(owner) != null) {
            return null;
        }
        final var library = Libraries.classNamed(file, known, owner);
        final var result = (library == null ? null : known.result(library.name(), c.name(), c.args().size()));
        final var type = (result == null ? null : PRIMITIVE_RESULTS.get(result));
        return (type == null ? null : simple(type, c.pos()));
    }
    /** `List.of(1, 2)` is a `List<Int>` when every element has that type. */
    private @Nullable TypeRef elementsOf(String owner, List<Expr> args, Pos pos) {
        @Nullable TypeRef element = null;
        for (final var arg : args) {
            final var type = of(arg);
            if (type == null || type.nullable() || (element != null && !sameType(element, type))) {
                return null;
            }
            element = type;
        }
        return (element == null ? null : new TypeRef(pos, owner, List.of(element), false, List.of()));
    }
    private List<Decl.TypeParam> typeParamsOf(Decl decl) {
        switch (decl) {
            case Decl.DataClass decl$1 -> {
                return decl$1.typeParams();
            }
            case Decl.ClassDecl decl$2 -> {
                return decl$2.typeParams();
            }
            case Decl.Interface decl$3 -> {
                return decl$3.typeParams();
            }
            default -> {
                return List.of();
            }
        }
    }
    /** The fields of a data class, or the parameters and typed properties of a class, as read by `x.name()`. */
    private List<Expr.Param> fieldsOf(Decl decl) {
        switch (decl) {
            case Decl.DataClass decl$1 -> {
                return decl$1.fields();
            }
            case Decl.ClassDecl decl$2 -> {
                final var fields = new ArrayList<Expr.Param>(Nulls.stream(decl$2.parameters()).map(Nulls.nonNull(p -> new Expr.Param(p.pos(), p.name(), p.type(), List.of()))).toList());
                for (final var p : decl$2.properties()) {
                    fields.add(new Expr.Param(p.pos(), p.name(), p.type(), List.of()));
                }
                return fields;
            }
            default -> {
                return List.of();
            }
        }
    }
    private boolean isImportedFunction(String name) {
        return file.imports().stream().anyMatch(i -> i.kind() != Import.Kind.TYPE && java.util.Objects.equals(i.simpleName(), name));
    }
    private @Nullable TypeRef topLevelValue(String name) {
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.Value decl$1 && java.util.Objects.equals(decl$1.name(), name)) {
                return value(decl$1);
            }
        }
        return null;
    }
    private static final List<String> numbers = List.of("Int", "Long", "Float", "Double");
    private static final Map<String, String> PRIMITIVE_RESULTS = Map.of("int", "Int", "long", "Long", "float", "Float", "double", "Double",
            "boolean", "Boolean", "char", "Character");
    private static final Set<String> STRING_STRINGS = Set.of("toUpperCase", "toLowerCase", "trim", "strip", "stripLeading", "stripTrailing",
            "substring", "replace", "replaceAll", "replaceFirst", "repeat", "concat", "formatted", "intern", "indent");
    private static final Set<String> STRING_INTS = Set.of("length", "indexOf", "lastIndexOf", "compareTo", "compareToIgnoreCase", "codePointAt");
    private static final Set<String> STRING_BOOLEANS = Set.of("isEmpty", "isBlank", "startsWith", "endsWith", "contains", "equalsIgnoreCase",
            "matches", "contentEquals");
    private static final Set<String> COLLECTIONS = Set.of("List", "ArrayList", "LinkedList", "Set", "HashSet", "LinkedHashSet", "TreeSet", "Collection");
    private static final Set<String> STREAM_KEEPS = Set.of("filter", "sorted", "distinct", "limit", "skip", "peek", "takeWhile", "dropWhile");
    private static final Set<String> MAPS = Set.of("Map", "HashMap", "LinkedHashMap", "TreeMap", "ConcurrentHashMap");
    private static final Set<String> MATH_DOUBLES = Set.of("sqrt", "pow", "floor", "ceil", "random", "log", "log10", "exp", "sin", "cos", "tan",
            "atan2", "hypot", "cbrt", "rint", "toRadians", "toDegrees");
    private static final String STREAM = "java.util.stream.Stream";
    private static final Set<String> VALUE_TYPES = Set.of("Instant", "Duration", "LocalDate", "LocalDateTime", "LocalTime", "ZonedDateTime",
            "Path", "Paths", "UUID", "BigDecimal", "BigInteger", "URI");
    private static String simpleName(String name) {
        return name.substring(name.lastIndexOf('.') + 1);
    }
    private static boolean isType(Decl d) {
        return d instanceof Decl.DataClass d$1 || d instanceof Decl.ClassDecl d$2 || d instanceof Decl.Interface d$3 || d instanceof Decl.EnumDecl d$4;
    }
    private static final List<String> comparisons = List.of("==", "!=", "===", "!==", "<", "<=", ">", ">=", "&&", "||");
    /** Infers every untyped top-level value it can; the result maps value names to types. */
    public static void inferAll(SourceFile file, Map<String, TypeRef> known) {
        Nulls.param(file, "file");
        Nulls.param(known, "known");
        final var inference = new TypeInference(file, known, List.of());
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.Value decl$1 && decl$1.type() == null) {
                final var type = inference.value(decl$1);
                if (type != null) {
                    known.put(decl$1.name(), type);
                }
            }
        }
    }
    /** The type of an expression of the file as far as the file alone tells, or null. */
    public static @Nullable TypeRef typeOf(SourceFile file, Expr expr) {
        Nulls.param(file, "file");
        Nulls.param(expr, "expr");
        return new TypeInference(file, new HashMap<String, TypeRef>(), List.of()).of(expr);
    }
    /** The type of an expression, also through the functions of the other files of the build. */
    public static @Nullable TypeRef typeOf(SourceFile file, List<SourceFile> siblings, Expr expr) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(expr, "expr");
        return new TypeInference(file, new HashMap<String, TypeRef>(), siblings).of(expr);
    }
    /**
     * The parameters and properties of a class with their types, written or told by their values, which
     * may read the parameters and the properties set before them: `val upper = label.toUpperCase()`.
     */
    public static Map<String, TypeRef> propertyTypes(SourceFile file, List<SourceFile> siblings, Decl.@Nullable ClassDecl c) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        final var result = new HashMap<String, TypeRef>();
        if (c == null) {
            return result;
        }
        for (final var p : c.parameters()) {
            final var type = p.type();
            if (type != null) {
                result.put(p.name(), type);
            }
        }
        final var inference = new TypeInference(file, result, siblings);
        inference.methods = c.methods();
        for (final var p : c.properties()) {
            final var init = p.init();
            final var type = Nulls.or(p.type(), () -> ((init == null ? null : inference.of(init))));
            if (type != null) {
                result.put(p.name(), type);
            }
        }
        return result;
    }
    private static boolean sameType(TypeRef a, TypeRef b) {
        if (!a.name().equals(b.name()) || a.args().size() != b.args().size()) {
            return false;
        }
        var i = 0;
        while (i < a.args().size()) {
            final var left = a.args().get(i);
            final var right = b.args().get(i);
            if (!sameType(left, right) || left.nullable() != right.nullable()) {
                return false;
            }
            i += 1;
        }
        return true;
    }
    private static boolean isString(@Nullable TypeRef type) {
        return type != null && (java.util.Objects.equals(type.name(), "String") || java.util.Objects.equals(type.name(), "java.lang.String"));
    }
    private static @Nullable TypeRef nonNull(@Nullable TypeRef type) {
        return (type == null ? null : new TypeRef(type.pos(), type.name(), type.args(), false, type.annotations()));
    }
    private static TypeRef simple(String name, Pos pos) {
        return new TypeRef(pos, name, new ArrayList<TypeRef>(), false, List.of());
    }
    /** `attempt X else Y` is a `Result<T, E>` when the types of `X` and `Y` are known. */
    private static @Nullable TypeRef resultOf(@Nullable TypeRef value, @Nullable TypeRef error, Pos pos) {
        if (value == null || error == null) {
            return null;
        }
        return new TypeRef(pos, "Result", List.of(value, error), false, List.of());
    }
    /** `attempt X else e -> throw Y` has the type of `X`. */
    private static boolean throwsInstead(Expr.Attempt a) {
        return isThrow(a.handler());
    }
    private static boolean isThrow(Expr e) {
        return e instanceof Expr.Throw e$1 || (e instanceof Expr.Paren e$2 && isThrow(e$2.inner()));
    }
}
