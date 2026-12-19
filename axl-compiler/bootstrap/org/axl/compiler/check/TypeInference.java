package org.axl.compiler.check;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.axl.compiler.JavaClasses;
import org.axl.compiler.JavaClasses.GenericResult;
import org.axl.compiler.JavaClasses.TypeTerm;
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
    /** An inherited method can hide a function of the file even when we do not know the method's result. */
    public @Nullable Predicate<Expr.Call> inheritedCall;
    /** When typing a local, a generic function's result may contain type parameters unknown at the call site. */
    public @Nullable Predicate<Decl.Function> unboundResult;
    /** In a local scope even an unknown type can hide a value of the file. */
    public @Nullable Function<Expr.Name, @Nullable TypeRef> resolveName;
    /** The classes of the classpath, whose methods may tell a primitive result; null where only the build counts. */
    public @Nullable JavaClasses classes;
    /** The classes of the classpath that tell whether a class created by its name, `ArrayList()`, has type parameters. */
    public @Nullable JavaClasses creations;
    /** How many operators deep the expression being typed is. */
    private int operators;
    public TypeInference(SourceFile file, Map<String, TypeRef> known, List<SourceFile> siblings) {
        Nulls.param(file, "file");
        Nulls.param(known, "known");
        Nulls.param(siblings, "siblings");
        this.file = file;
        this.known = known;
        this.siblings = siblings;
        this.inProgress = new HashSet<String>();
        this.methods = List.of();
        this.inheritedCall = null;
        this.unboundResult = null;
        this.resolveName = null;
        this.classes = null;
        this.creations = null;
        this.operators = 0;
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
                return (expr$3.op().equals("!") ? simple("Boolean", expr$3.pos()) : of(expr$3.operand()));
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
                final var resolve = resolveName;
                return (resolve == null ? Nulls.<@Nullable TypeRef>or(known.get(expr$7.name()), () -> topLevelValue(expr$7.name())) : resolve.apply(expr$7));
            }
            case Expr.Call expr$8 -> {
                return (!expr$8.typeArgs().isEmpty() ? explicitCall(expr$8) : (expr$8.target() == null ? call(expr$8) : Nulls.<@Nullable TypeRef>or(siblingCall(expr$8), () -> member(expr$8))));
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
    /** The value type of a {@code Result<T, E>}. */
    private @Nullable TypeRef okType(@Nullable TypeRef result) {
        if (result == null || !(result.name().equals("Result") || result.name().equals("axl.lang.Result")) || result.args().size() != 2) {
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
        if (text.equals("true") || text.equals("false")) {
            return simple("Boolean", l.pos());
        }
        if (text.equals("null") || text.startsWith("'")) {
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
        if (operators >= MAX_OPERATORS) {
            return null;
        }
        operators += 1;
        final var left = of(b.left());
        final var right = of(b.right());
        operators -= 1;
        if (b.op().equals("+") && (isString(left) || isString(right))) {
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
    /** Unique classpath static signatures can retain written nested qualifiers before probing Java. */
    private @Nullable TypeRef explicitCall(Expr.Call c) {
        final var target = c.target();
        final var owner = (target == null ? null : Expr.pathName(target));
        final var own = ((file.packageName() == null ? "" : file.packageName() + ".")) + file.className();
        if (owner == null || known.containsKey(owner.substring(0, (owner.contains(".") ? owner.indexOf('.') : owner.length()))) ||
                typeNamed(owner) != null ||
                java.util.Objects.equals(owner, file.className()) ||
                java.util.Objects.equals(owner, own) ||
                (siblings.stream().anyMatch(s -> java.util.Objects.equals(owner, s.className()) || java.util.Objects.equals(owner, ((s.packageName() == null ? "" : s.packageName() + ".")) + s.className())))) {
            return null;
        }
        final var available = Nulls.or(classes, () -> creations);
        final var library = (available == null ? null : Libraries.classNamed(file, available, owner));
        final var modeled = library != null && java.util.Objects.equals(library.name(), "java.util.Collections") &&
                List.of("emptyList", "emptySet", "emptyMap", "singletonList", "singleton", "singletonMap").contains(c.name());
        return (available == null || library == null || !modeled ? null : staticResult(available, library, c));
    }
    private @Nullable TypeRef call(Expr.Call c) {
        final var creates = Character.isUpperCase(c.name().charAt(0)) && typeNamed(c.name()) != null;
        final var inherited = inheritedCall;
        if (!creates && inherited != null && inherited.test(c)) {
            return null;
        }
        final java.util.List<Decl.Function> own = (creates ? List.of() : methods.stream().filter(m -> m.name().equals(c.name()) && Decl.takes(m, c.args().size())).toList());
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
            final var f = candidates.getFirst();
            final var unbound = unboundResult;
            return (unbound != null && unbound.test(f) ? null : f.returnType());
        }
        if (candidates.size() > 1) {
            return null;
        }
        if (isImportedFunction(c.name())) {
            return importedCall(c);
        }
        if (Character.isUpperCase(c.name().charAt(0)) && !c.name().equals("Ok") && !c.name().equals("Err")) {
            return (hasTypeParameters(c.name()) ? null : simple(c.name(), c.pos()));
        }
        return null;
    }
    /** Whether the class of the build or the classpath that the name stands for has type parameters. */
    private boolean hasTypeParameters(String name) {
        final var decl = typeNamed(name);
        if (decl instanceof Decl.DataClass decl$1) {
            return !decl$1.typeParams().isEmpty();
        }
        if (decl instanceof Decl.ClassDecl decl$2) {
            return !decl$2.typeParams().isEmpty();
        }
        final var available = Nulls.or(creations, () -> classes);
        final var library = (decl != null || available == null ? null : Libraries.classNamed(file, available, name));
        return library != null && !library.shape().typeParameters().isEmpty();
    }
    /**
     * `view(id)` of `import fn app.Views.view`, or of a file of the package, which the file imports too: what the
     * function of the build returns, when it is the only one the name and the arguments can call.
     */
    private @Nullable TypeRef importedCall(Expr.Call c) {
        @Nullable TypeRef found = null;
        var count = 0;
        for (final var i : file.imports()) {
            if (i.kind() == Import.Kind.FN && java.util.Objects.equals(i.simpleName(), c.name())) {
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
     * {@code java.util.List<String>} for {@code List<String>}.
     */
    private TypeRef asWrittenHere(TypeRef type, SourceFile owner) {
        if (owner.path().equals(file.path())) {
            return type;
        }
        final var name = type.name();
        final var head = (name.contains(".") ? name.substring(0, name.indexOf(".")) : name);
        final var qualifiedHead = qualifiedIn(head, owner);
        final var qualified = (qualifiedHead == null ? null : qualifiedHead + name.substring(head.length()));
        final var imported = qualifiedHead != null && (file.imports().stream().anyMatch(i -> i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.name(), qualifiedHead)));
        final var written = (qualified == null || imported ? name : qualified);
        return new TypeRef(type.pos(), written, type.args().stream().map(Nulls.nonNull(a -> asWrittenHere(a, owner))).toList(), type.nullable(), type.annotations());
    }
    /**
     * The qualified name of a type that a file names by its simple name: one it imports, declares inside its own class or
     * finds in another file of its package.
     */
    private @Nullable String qualifiedIn(String name, SourceFile owner) {
        final var imported = Nulls.first(owner.imports().stream().filter(i -> i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.simpleName(), name)).iterator());
        if (imported != null) {
            return imported.name();
        }
        final var files = new ArrayList<SourceFile>(siblings);
        files.add(file);
        final var named = (sameName(file.packageName(), owner.packageName()) ? null :
                Nulls.first(files.stream().filter(s -> sameName(s.packageName(), owner.packageName()) && s.className().equals(name) &&
                (Nulls.stream(s.decls()).anyMatch(d -> isType(d) && java.util.Objects.equals(d.name(), name) && (s.path().equals(owner.path()) || !d.isPrivate()))))
                .iterator()));
        if (named != null) {
            final var namedPackage = named.packageName();
            return (!java.util.Objects.equals(named.path(), owner.path()) && java.util.Objects.equals(named.path(), file.path()) ? null :
                    ((namedPackage == null ? "" : namedPackage + ".")) + name);
        }
        final var declaring = (nestsType(owner, name, true) ? owner :
                Nulls.first(files.stream().filter(s -> !s.path().equals(owner.path()) && sameName(s.packageName(), owner.packageName()) &&
                nestsType(s, name, false))
                .iterator()));
        if (declaring == null || (!java.util.Objects.equals(declaring.path(), owner.path()) && java.util.Objects.equals(declaring.path(), file.path()))) {
            return null;
        }
        final var packageName = declaring.packageName();
        return ((packageName == null ? "" : packageName + ".")) + declaring.className() + "." + name;
    }
    private boolean nestsType(SourceFile source, String name, boolean own) {
        return !name.equals(source.className()) && (source.decls().stream().anyMatch(d -> isType(d) && java.util.Objects.equals(d.name(), name) && (own || !d.isPrivate())));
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
            if (sibling.decls().contains(decl)) {
                return sibling;
            }
        }
        return file;
    }
    private boolean samePackage(SourceFile other) {
        final var own = file.packageName();
        final var theirs = other.packageName();
        return (own == null ? theirs == null : java.util.Objects.equals(own, theirs));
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
        final var type = Nulls.or(own, () -> Nulls.or(methodOf(receiver, c), () -> Nulls.or(jdkMethod(receiver, c), () -> classpathMethod(receiver.name(), receiver, c))));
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
        final var value = (decl instanceof Decl.Interface decl$1 && c.args().isEmpty() ? Nulls.first(decl$1.members().stream().filter(m -> m.name().equals(c.name())).iterator()) : null);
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
        final var field = Nulls.first(fieldsOf(decl).stream().filter(f -> f.name().equals(name)).iterator());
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
        return Nulls.map(Implementations.typeNamed(file, siblings, name), $n1 -> $n1.decl());
    }
    /** A few methods of the types every program uses, typed as javac types them. */
    private @Nullable TypeRef jdkMethod(TypeRef receiver, Expr.Call c) {
        final var name = c.name();
        final var owner = simpleName(receiver.name());
        final var pos = c.pos();
        final var arity = c.args().size();
        if (name.equals("toString") && arity == 0) {
            return simple("String", pos);
        }
        if (name.equals("hashCode") && arity == 0) {
            return simple("Int", pos);
        }
        if (name.equals("equals") && arity == 1) {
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
            if (name.equals("lines") && arity == 0) {
                return new TypeRef(pos, STREAM, List.of(simple("String", pos)), false, List.of());
            }
            return (name.equals("charAt") ? simple("Character", pos) : null);
        }
        if (owner.equals("Stream") && STREAM_KEEPS.contains(name)) {
            return (receiver.args().size() == 1 ? nonNull(receiver) : null);
        }
        if (owner.equals("Optional") && name.equals("filter")) {
            return (receiver.args().size() == 1 ? nonNull(receiver) : null);
        }
        if (COLLECTIONS.contains(owner)) {
            if (name.equals("stream") && arity == 0) {
                return (receiver.args().size() == 1 ? new TypeRef(pos, STREAM, receiver.args(), false, List.of()) : null);
            }
            if (name.equals("size") || name.equals("indexOf")) {
                return simple("Int", pos);
            }
            if (name.equals("isEmpty") || name.equals("contains") || name.equals("add")) {
                return simple("Boolean", pos);
            }
            if ((name.equals("subList") || name.equals("reversed")) && owner.equals("List")) {
                return nonNull(receiver);
            }
            final var element = receiver.args().size() == 1 && arity <= 1 && (name.equals("get") || name.equals("getFirst") || name.equals("getLast"));
            return (element ? receiver.args().getFirst() : null);
        }
        if (MAPS.contains(owner)) {
            if (name.equals("size")) {
                return simple("Int", pos);
            }
            if (name.equals("isEmpty") || name.equals("containsKey") || name.equals("containsValue")) {
                return simple("Boolean", pos);
            }
            if (receiver.args().size() != 2) {
                return null;
            }
            final var value = receiver.args().get(1);
            if (name.equals("keySet")) {
                return new TypeRef(pos, "Set", List.of(receiver.args().get(0)), false, List.of());
            }
            if (name.equals("values")) {
                return new TypeRef(pos, "Collection", List.of(value), false, List.of());
            }
            return (name.equals("get") && arity == 1 ? new TypeRef(pos, value.name(), value.args(), true, List.of()) : null);
        }
        return null;
    }
    /** `System.nanoTime()`, `Math.max(a, b)`, `Integer.parseInt(s)`, `Instant.now()`: the JDK's static methods every program uses. */
    private @Nullable TypeRef staticCall(String owner, Expr.Call c) {
        final var name = c.name();
        final var pos = c.pos();
        final var arity = c.args().size();
        if (owner.equals("System")) {
            if (name.equals("nanoTime") || name.equals("currentTimeMillis")) {
                return simple("Long", pos);
            }
            if (name.equals("lineSeparator")) {
                return simple("String", pos);
            }
            return ((name.equals("getProperty") || name.equals("getenv")) && arity == 1 ? new TypeRef(pos, "String", new ArrayList<TypeRef>(), true, List.of()) : null);
        }
        if (owner.equals("Math")) {
            if (MATH_DOUBLES.contains(name)) {
                return simple("Double", pos);
            }
            if (name.equals("round") && arity == 1) {
                final var $t1 = Nulls.map(of(c.args().getFirst()), $n1 -> $n1.name());
                return simple(("Float".equals($t1) ? "Int" : "Long"), pos);
            }
            if (!(name.equals("max") || name.equals("min") || name.equals("abs")) || arity == 0) {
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
            if (name.startsWith("parse") || name.equals("valueOf") || name.equals("sum") || name.equals("max") || name.equals("min")) {
                return simple(own, pos);
            }
            if (name.equals("compare") || name.equals("signum") || name.equals("bitCount")) {
                return simple("Int", pos);
            }
            return (name.equals("toString") || name.equals("toHexString") || name.equals("toBinaryString") ? simple("String", pos) : null);
        }
        if (owner.equals("Character")) {
            if (name.startsWith("is")) {
                return simple("Boolean", pos);
            }
            if (name.equals("toUpperCase") || name.equals("toLowerCase") || name.equals("valueOf")) {
                return simple("Character", pos);
            }
            return (name.equals("getNumericValue") || name.equals("compare") || name.equals("digit") ? simple("Int", pos) : null);
        }
        if (owner.equals("String")) {
            return (name.equals("valueOf") || name.equals("join") || name.equals("format") ? simple("String", pos) : null);
        }
        if (owner.equals("Objects")) {
            if (name.equals("equals") || name.equals("isNull") || name.equals("nonNull")) {
                return simple("Boolean", pos);
            }
            if (name.equals("hash") || name.equals("hashCode")) {
                return simple("Int", pos);
            }
            if (name.equals("toString")) {
                return simple("String", pos);
            }
            return (name.equals("requireNonNull") && arity >= 1 ? nonNull(of(c.args().getFirst())) : null);
        }
        if (owner.equals("List") || owner.equals("Set") || owner.equals("Stream")) {
            return (name.equals("of") && arity > 0 ? elementsOf(owner, c.args(), pos) : null);
        }
        if (owner.equals("Files")) {
            if (name.equals("lines")) {
                return new TypeRef(pos, STREAM, List.of(simple("String", pos)), false, List.of());
            }
            final var paths = name.equals("list") || name.equals("walk") || name.equals("find");
            return (paths ? new TypeRef(pos, STREAM, List.of(simple("java.nio.file.Path", pos)), false, List.of()) : null);
        }
        if (VALUE_TYPES.contains(owner)) {
            return simple((owner.equals("Paths") ? "Path" : owner), pos);
        }
        return classpathMethod(owner, null, c);
    }
    /**
     * {@code reader.read()}, {@code Byte.toUnsignedInt(b)}: a method of a class of the classpath whose overloads of that
     * arity agree on a primitive result, which cannot be null. Other results keep the nullness Java gives them.
     * Where the result is a type of the class's type parameters, the receiver's type arguments give it:
     * {@code entry.getValue()} of a {@code Map.Entry<String, Int>} is an {@code Int?}, and {@code Optional.of(1000)} an {@code Optional<Int>}.
     */
    private @Nullable TypeRef classpathMethod(String owner, @Nullable TypeRef receiver, Expr.Call c) {
        final var known = classes;
        if (known == null || typeNamed(owner) != null) {
            return null;
        }
        final var library = Libraries.classNamed(file, known, owner);
        if (library == null) {
            return null;
        }
        final var result = known.result(library.name(), c.name(), c.args().size());
        final var primitive = (result == null ? null : PRIMITIVE_RESULTS.get(result));
        if (primitive != null) {
            return simple(primitive, c.pos());
        }
        if (receiver == null) {
            return staticResult(known, library, c);
        }
        final var arguments = receiver.args();
        if (arguments.isEmpty() || arguments.size() != library.shape().typeParameters().size()) {
            return null;
        }
        return told(known.resultTerm(library.name(), c.name(), c.args().size()), arguments, c.pos());
    }
    /** `Optional.of(1000)`: the type parameters of the method that its arguments tell, as the parameters that are one of them say. */
    private @Nullable TypeRef staticResult(JavaClasses known, Libraries.Library library, Expr.Call c) {
        final var generic = known.staticResultTerm(library.name(), c.name(), c.args().size());
        if (generic == null) {
            return null;
        }
        if (!c.typeArgs().isEmpty()) {
            return (c.typeArgs().size() == generic.typeParameters() ? told(generic.result(), c.typeArgs(), c.pos()) : null);
        }
        final var bound = new ArrayList<TypeRef>();
        final var $t1 = Nulls.bound(generic.typeParameters());
        for (var n = Math.min(0, $t1); n < $t1; n++) {
            bound.add(new TypeRef(c.pos(), TypeRef.ANY, List.of(), false, List.of()));
        }
        var i = 0;
        while (i < c.args().size()) {
            final var term = generic.parameters().get(i);
            if (term.parameter() >= 0) {
                final var type = nonNull(of(c.args().get(i)));
                final var before = bound.get(term.parameter());
                if (type == null || (!before.name().equals(TypeRef.ANY) && !sameType(before, type))) {
                    return null;
                }
                bound.set(term.parameter(), type);
            }
            i += 1;
        }
        return told(generic.result(), bound, c.pos());
    }
    /**
     * A result type of a call of Java in terms of type parameters, with the arguments for them; null when one is not known
     * or the result does not mention a type parameter. A result that is a type parameter may be null, as Java does not say.
     */
    private @Nullable TypeRef told(TypeTerm term, List<TypeRef> arguments, Pos pos) {
        final var type = (mentionsParameter(term) ? substituted(term, arguments, pos) : null);
        return (type == null || term.parameter() < 0 ? type : new TypeRef(type.pos(), type.name(), type.args(), true, type.annotations()));
    }
    private boolean mentionsParameter(TypeTerm term) {
        return term.parameter() >= 0 || (Nulls.stream(term.arguments()).anyMatch(a -> mentionsParameter(a)));
    }
    private @Nullable TypeRef substituted(TypeTerm term, List<TypeRef> arguments, Pos pos) {
        if (term.parameter() >= 0) {
            if (term.parameter() >= arguments.size()) {
                return null;
            }
            final var argument = arguments.get(term.parameter());
            return (argument.name().equals(TypeRef.ANY) ? null : argument);
        }
        if (term.isUnknown()) {
            return null;
        }
        final var args = new ArrayList<TypeRef>();
        for (final var argument : term.arguments()) {
            final var type = substituted(argument, arguments, pos);
            if (type == null) {
                return null;
            }
            args.add(type);
        }
        return new TypeRef(pos, term.name(), args, false, List.of());
    }
    /** {@code List.of(1, 2)} is a {@code List<Int>} when every element has that type. */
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
                final var fields = new ArrayList<Expr.Param>(decl$2.parameters().stream().map(Nulls.nonNull(p -> new Expr.Param(p.pos(), p.name(), p.type(), List.of()))).toList());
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
            if (decl instanceof Decl.Value decl$1 && decl$1.name().equals(name)) {
                return value(decl$1);
            }
        }
        return null;
    }
    private static final List<String> numbers = List.of("Int", "Long", "Float", "Double");
    private static final int MAX_OPERATORS = 100;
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
        inferAll(file, known, null);
    }
    /** As above, with the classes of the classpath, which tell whether `ArrayList()` creates a generic class. */
    public static void inferAll(SourceFile file, Map<String, TypeRef> known, @Nullable JavaClasses classes) {
        Nulls.param(file, "file");
        Nulls.param(known, "known");
        final var inference = new TypeInference(file, known, List.of());
        inference.creations = classes;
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
        return propertyTypes(file, siblings, c, null);
    }
    public static Map<String, TypeRef> propertyTypes(SourceFile file, List<SourceFile> siblings, Decl.@Nullable ClassDecl c, @Nullable JavaClasses classes) {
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
        inference.creations = classes;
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
        return type != null && (type.name().equals("String") || type.name().equals("java.lang.String"));
    }
    private static @Nullable TypeRef nonNull(@Nullable TypeRef type) {
        return (type == null ? null : new TypeRef(type.pos(), type.name(), type.args(), false, type.annotations()));
    }
    private static TypeRef simple(String name, Pos pos) {
        return new TypeRef(pos, name, new ArrayList<TypeRef>(), false, List.of());
    }
    /** {@code attempt X else Y} is a {@code Result<T, E>} when the types of {@code X} and {@code Y} are known. */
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
