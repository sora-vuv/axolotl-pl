package org.axl.compiler.check;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.ErrorCode;
import org.axl.compiler.JavaClasses;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.ast.Stmt;
import org.axl.compiler.ast.TypeRef;
import static org.axl.compiler.check.Frameworks.setByReflection;
import static org.axl.compiler.check.Implementations.erasedName;

/**
 * Name and placement rules that need no types: scopes, shadowing, where `try` may appear,
 * mandatory type annotations. Also records what the generator needs to know about names.
 */
@NullMarked public final class Checker {
    public final SourceFile file;
    public final List<SourceFile> siblings;
    public final JavaClasses classes;
    public final ArrayList<AxlDiagnostic> diagnostics;
    public final LinkedHashMap<Pos, String> unassigned;
    public final Set<Expr.Lambda> implicitIt;
    public final Set<Expr.Name> mutableRefs;
    public final Set<Expr.Name> stableNames;
    public final Set<Expr.Name> staticNames;
    public final Set<Expr.Name> fieldNames;
    public final Set<Expr.Label> overloadLabels;
    public final IdentityHashMap<Expr.Name, String> superOwners;
    public final HashSet<String> typeNames;
    public final IdentityHashMap<Expr.When, Boolean> whenResults;
    public int valueWhenDepth;
    /** Loops around the statement being checked, within the current function or lambda. */
    public int loopDepth;
    public int conditionalDepth;
    public final Set<Expr.Throw> allowedThrows;
    public final IdentityHashMap<Expr.Stage, TypeRef> mapResultTypes;
    public Scope scope;
    /** The types that the values of `val` locals without a written type tell, by where the local is declared. */
    public final HashMap<Pos, TypeRef> inferred;
    public Decl.@Nullable Function current;
    /** Type parameters of the enclosing declarations without a bound, or with a nullable one: their values may be null. */
    public Set<String> openTypeParams;
    /** The type parameters of the type whose methods are being checked, which a method's must not hide. */
    public List<String> enclosingTypeParams;
    public @Nullable Stmt lastInLambda;
    public final HashMap<Pos, String> createdTypes;
    public final HashMap<Pos, String> callbackOwners;
    public final HashSet<Pos> collections;
    public int lambdaDepth;
    public final Set<Expr.Lambda> resultLambdas;
    public boolean lambdaResult;
    public Expr.@Nullable Lambda currentLambda;
    public final IdentityHashMap<Expr.Lambda, List<@Nullable TypeRef>> lambdaTypes;
    public final Set<Expr.Lambda> tryLambdas;
    public boolean inAttempt;
    public int safeTailDepth;
    /** Inside the methods of a class that implements a Java interface, where `Integer` is Java's box. */
    public boolean integerAllowed;
    /** Inside the lambda of a pipe stage that gives a value, where a lone `attempt` is the value. */
    public boolean valueStage;
    public Decl.@Nullable ClassDecl currentClass;
    /** The data class whose `init` block is being checked. */
    public Decl.@Nullable DataClass initOf;
    /** The supertypes of the type whose methods are being checked, whose default methods `super` reaches. */
    public List<TypeRef> currentSupertypes;
    /** Inside the methods of a data class, an enum or an interface. */
    public boolean inBodyMethods;
    /** The values of the interface whose methods are being checked. */
    public List<String> interfaceValues;
    /** The methods of the class or data class whose body is being checked. */
    public List<Decl.Function> currentMethods;
    public @Nullable TypeRef declaredType;
    public final IdentityHashMap<Expr, String> spreads;
    public Checker(SourceFile file, List<SourceFile> siblings, JavaClasses classes) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(classes, "classes");
        this.file = file;
        this.siblings = siblings;
        this.classes = classes;
        this.diagnostics = new ArrayList<AxlDiagnostic>();
        this.unassigned = new LinkedHashMap<Pos, String>();
        this.implicitIt = Collections.newSetFromMap(new IdentityHashMap<Expr.Lambda, Boolean>());
        this.mutableRefs = Collections.newSetFromMap(new IdentityHashMap<Expr.Name, Boolean>());
        this.stableNames = Collections.newSetFromMap(new IdentityHashMap<Expr.Name, Boolean>());
        this.staticNames = Collections.newSetFromMap(new IdentityHashMap<Expr.Name, Boolean>());
        this.fieldNames = Collections.newSetFromMap(new IdentityHashMap<Expr.Name, Boolean>());
        this.overloadLabels = Collections.newSetFromMap(new IdentityHashMap<Expr.Label, Boolean>());
        this.superOwners = new IdentityHashMap<Expr.Name, String>();
        this.typeNames = new HashSet<String>();
        this.whenResults = new IdentityHashMap<Expr.When, Boolean>();
        this.valueWhenDepth = -1;
        this.loopDepth = 0;
        this.conditionalDepth = 0;
        this.allowedThrows = Collections.newSetFromMap(new IdentityHashMap<Expr.Throw, Boolean>());
        this.mapResultTypes = new IdentityHashMap<Expr.Stage, TypeRef>();
        this.scope = new Scope(null, true);
        this.inferred = new HashMap<Pos, TypeRef>();
        this.current = null;
        this.openTypeParams = new HashSet<String>();
        this.enclosingTypeParams = List.of();
        this.lastInLambda = null;
        this.createdTypes = new HashMap<Pos, String>();
        this.callbackOwners = new HashMap<Pos, String>();
        this.collections = new HashSet<Pos>();
        this.lambdaDepth = 0;
        this.resultLambdas = Collections.newSetFromMap(new IdentityHashMap<Expr.Lambda, Boolean>());
        this.lambdaResult = false;
        this.currentLambda = null;
        this.lambdaTypes = new IdentityHashMap<Expr.Lambda, List<@Nullable TypeRef>>();
        this.tryLambdas = Collections.newSetFromMap(new IdentityHashMap<Expr.Lambda, Boolean>());
        this.inAttempt = false;
        this.safeTailDepth = 0;
        this.integerAllowed = false;
        this.valueStage = false;
        this.currentClass = null;
        this.initOf = null;
        this.currentSupertypes = List.of();
        this.inBodyMethods = false;
        this.interfaceValues = List.of();
        this.currentMethods = List.of();
        this.declaredType = null;
        this.spreads = new IdentityHashMap<Expr, String>();
    }
    public void run() {
        checkFileName();
        checkPackage();
        checkImports();
        declareTopLevel();
        for (final var decl : file.decls()) {
            switch (decl) {
                case Decl.Value decl$1 -> {
                    topLevelValue(decl$1);
                }
                case Decl.Function decl$2 -> {
                    checkMainSignature(decl$2);
                    function(decl$2);
                }
                case Decl.ClassDecl decl$3 -> {
                    checkObjectMethodNames(decl$3.methods());
                    checkJavaOverrides(decl$3.methods(), decl$3.supertypes(), decl$3.typeParams());
                    classDecl(decl$3);
                }
                case Decl.EnumDecl decl$4 -> {
                    enumConstants(decl$4);
                    checkObjectMethodNames(decl$4.methods());
                    checkJavaOverrides(decl$4.methods(), decl$4.supertypes(), List.of());
                    enumMethods(decl$4);
                }
                case Decl.DataClass decl$5 -> {
                    members(decl$5.fields(), "field");
                    if (!decl$5.isPrivate()) {
                        for (final var f : decl$5.fields()) {
                            warnUselessNotNull(f.annotations(), f.name(), f.type(), decl$5.typeParams(), "val");
                        }
                    }
                    checkObjectMethodNames(decl$5.methods());
                    checkJavaOverrides(decl$5.methods(), decl$5.supertypes(), decl$5.typeParams());
                    dataClassMethods(decl$5);
                    dataClassInit(decl$5);
                    dataClassConstructors(decl$5);
                }
                case Decl.Interface decl$6 -> {
                    members(decl$6.members(), "member");
                    interfaceMethods(decl$6);
                }
            }
        }
        checkInitOrder();
        for (final var entry : unassigned.entrySet()) {
            diagnostics.add(AxlDiagnostic.warning(file.path(), entry.getKey().line(), entry.getKey().column(), ErrorCode.UNNEEDED,
                    "`" + entry.getValue() + "` is never assigned again; declare it with `val`"));
        }
        checkFileTypeMembers();
        for (final var mismatch : Implementations.check(file, siblings, classes)) {
            error(mismatch.pos(), ErrorCode.INTERFACE_MEMBER, mismatch.message());
        }
        for (final var mismatch : Implementations.foreignSealed(file, siblings)) {
            error(mismatch.pos(), ErrorCode.SYNTAX, mismatch.message());
        }
    }
    /** `main-file` and `2d shapes` as `MainFile` and `Shapes2d`, or null when nothing usable is left. */
    private @Nullable String classNameLike(String name) {
        final var sb = new StringBuilder();
        for (final var part : Pattern.compile("[^A-Za-z0-9]+").splitAsStream(name).toList()) {
            if (!part.isEmpty()) {
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        var digits = 0;
        while (digits < sb.length() && Character.isDigit(sb.charAt(digits))) {
            digits += 1;
        }
        final var result = sb.substring(digits) + sb.substring(0, digits);
        return (result.isEmpty() || !Character.isLetter(result.charAt(0)) || RESERVED.contains(result) || CLASS_RESERVED.contains(result) ? null : result);
    }
    /** `fn main() -> Int` compiles, but `axl run` and Java look for a main that gives nothing. */
    private void checkMainSignature(Decl.Function f) {
        final var result = f.returnType();
        if (f.name().equals("main") && f.params().isEmpty() && !f.isPrivate() && result != null) {
            diagnostics.add(AxlDiagnostic.warning(file.path(), f.namePos().line(), f.namePos().column(), ErrorCode.SYNTAX,
                    "a `main` with a result type does not start the program; remove `-> " + result.name() + "`"));
        }
    }
    /**
     * `fn equal(obj: Object?)` compiles as a method of its own, and the class keeps the `equals` of `Object`; a class
     * that has both may mean them both.
     */
    private void checkObjectMethodNames(List<Decl.Function> methods) {
        for (final var m : methods) {
            final var meant = objectMethodLike(m);
            if (meant != null && (methods.stream().noneMatch(other -> other.name().equals(meant) && other.params().size() == m.params().size()))) {
                diagnostics.add(AxlDiagnostic.warning(file.path(), m.namePos().line(), m.namePos().column(), ErrorCode.SYNTAX,
                        "`" + m.name() + "` takes the parameters of `" + meant + "` of `Object` but overrides nothing; did you mean `" +
                        meant +
                        "`?"));
            }
        }
    }
    /** Methods override by name, so a misspelled one of a Java base class compiles, and the base class keeps its own. */
    private void checkJavaOverrides(List<Decl.Function> methods, List<TypeRef> supertypes, List<Decl.TypeParam> typeParams) {
        if (supertypes.isEmpty()) {
            return;
        }
        final var inherited = Overrides.javaMethods(file, siblings, classes, supertypes);
        if (inherited.isEmpty()) {
            return;
        }
        final var fromBuild = Implementations.overridable(file, siblings, supertypes);
        for (final var m : methods) {
            final var warning = Overrides.nearMiss(m, inherited, methods, typeParams, fromBuild);
            if (warning != null) {
                diagnostics.add(AxlDiagnostic.warning(file.path(), m.namePos().line(), m.namePos().column(), ErrorCode.SYNTAX, warning));
            }
        }
    }
    private void checkFileName() {
        final var name = file.className();
        if (!isJavaIdentifier(name) || RESERVED.contains(name) || CLASS_RESERVED.contains(name)) {
            final var suggestion = classNameLike(name);
            final var hint = (suggestion == null ? "" : "; rename it to `" + suggestion + ".axl`");
            error(new Pos(1, 1), ErrorCode.INVALID_FILE_NAME, "file name `" + name + "` is not a valid class name" + hint);
        } else if (PACKAGE_ROOTS.contains(name)) {
            error(new Pos(1, 1), ErrorCode.INVALID_FILE_NAME, "file name `" + name + "` would hide the `" +
                    name +
                    "` package that the generated code uses; rename the file");
        } else if (GENERATED_CODE_CLASSES.contains(name)) {
            error(new Pos(1, 1), ErrorCode.INVALID_FILE_NAME, "file name `" + name +
                    "` would hide the class `" +
                    name +
                    "` that the generated code uses; rename the file");
        }
    }
    private void checkPackage() {
        final var packageName = file.packageName();
        if (packageName == null) {
            error(new Pos(1, 1), ErrorCode.MISSING_PACKAGE,
                    "missing `package` declaration: every .axl file starts with `package name`");
            return;
        }
        for (final var segment : Pattern.compile("\\.").splitAsStream(packageName).toList()) {
            if (RESERVED.contains(segment)) {
                error(Nulls.<Pos>or(file.packagePos(), () -> new Pos(1, 1)), ErrorCode.RESERVED_NAME, "`" + segment +
                        "` is a reserved word in Java and cannot be part of a package name");
            }
        }
    }
    private void checkImports() {
        for (final var imp : file.imports()) {
            if (imp.kind() != Import.Kind.TYPE) {
                scope.names.putIfAbsent(imp.simpleName(), new Symbol(Kind.IMPORTED, imp.pos(), null));
            } else if (hidesGeneratedClass(imp)) {
                error(imp.pos(), ErrorCode.RESERVED_NAME, "`" + imp.simpleName() + "` would hide the class `" +
                        imp.simpleName() +
                        "` that the generated code uses; write `" +
                        imp.name() +
                        "` in full instead");
            }
        }
    }
    private boolean hidesGeneratedClass(Import imp) {
        if (!GENERATED_CODE_CLASSES.contains(imp.simpleName())) {
            return false;
        }
        final var packageName = imp.name().substring(0, Math.max(imp.name().lastIndexOf("."), 0));
        return !GENERATED_CODE_PACKAGES.contains(packageName);
    }
    private void declareTopLevel() {
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.Value decl$1) {
                final var existing = scope.names.get(decl$1.name());
                if (existing != null) {
                    error(decl$1.namePos(), ErrorCode.DUPLICATE_NAME,
                            "`" + decl$1.name() + "` is already declared at line " + existing.pos().line());
                }
                scope.names.put(decl$1.name(), new Symbol(Kind.TOP_LEVEL, decl$1.pos(), decl$1.type()));
                writtenType(decl$1.type(), false);
            } else if (isTypeDecl(decl)) {
                checkTypeName(decl);
            } else {
                scope.names.putIfAbsent(decl.name(), new Symbol(Kind.TOP_LEVEL, decl.pos(), null));
            }
            checkReserved(decl.namePos(), decl.name());
            annotations(decl.annotations());
            typeParams(decl);
            if (decl instanceof Decl.Function decl$2) {
                checkFunctionName(decl$2);
            }
            if (decl instanceof Decl.Value decl$3) {
                checkValueName(decl$3);
            }
        }
    }
    private void checkValueName(Decl.Value value) {
        if (value.isPrivate() && fileIsInterface()) {
            error(value.namePos(), ErrorCode.SYNTAX, "a value in the file of an interface cannot be private");
        }
        if (value.name().equals("args") && hasMain()) {
            error(value.namePos(), ErrorCode.RESERVED_NAME, "`args` is the parameter of the generated `main` " +
                    "method, which would read it instead of this value; choose another name");
        }
    }
    private boolean hasMain() {
        return file.decls().stream().anyMatch(d -> d instanceof Decl.Function d$1 && isMain(d$1));
    }
    /** The type a file is shares its Java class with the values and functions of the file. */
    private void checkFileTypeMembers() {
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.ClassDecl decl$1 && decl$1.name().equals(file.className())) {
                classFileMembers(decl$1);
            } else if (decl instanceof Decl.DataClass decl$2 && decl$2.name().equals(file.className())) {
                recordFileMembers(decl$2);
            } else if (decl instanceof Decl.Interface decl$3 && decl$3.name().equals(file.className())) {
                interfaceFileMembers(decl$3);
            } else if (decl instanceof Decl.EnumDecl decl$4 && decl$4.name().equals(file.className())) {
                enumFileMembers(decl$4);
            }
        }
    }
    private void enumFileMembers(Decl.EnumDecl e) {
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.Function decl$1 && (e.methods().stream().anyMatch(m -> m.name().equals(decl$1.name()) && m.params().size() == decl$1.params().size()))) {
                error(decl$1.namePos(), ErrorCode.DUPLICATE_NAME, "`" + e.name() + "`, the type of this file, has a method `" +
                        decl$1.name() +
                        "` with as many parameters, so a function of the file cannot have its name; rename one");
            }
        }
    }
    /** The functions of the file become static methods of its interface, next to the methods it requires. */
    private void interfaceFileMembers(Decl.Interface iface) {
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.Function decl$1 && hasSignatureLike(iface, decl$1)) {
                final var given = iface.methods().stream().anyMatch(m -> m.name().equals(decl$1.name()) && m.params().size() == decl$1.params().size() &&
                        Implementations.hasBody(m));
                error(decl$1.namePos(), ErrorCode.DUPLICATE_NAME, "`" + iface.name() + "`, the type of this file, " +
                        ((given ? "has" : "requires")) +
                        " a method `" +
                        decl$1.name() +
                        "` with as many parameters, so a function of the file cannot have its name; rename one");
            }
        }
    }
    private boolean hasSignatureLike(Decl.Interface iface, Decl.Function f) {
        return (iface.methods().stream().anyMatch(m -> m.name().equals(f.name()) && m.params().size() == f.params().size())) ||
                (f.params().isEmpty() && (iface.members().stream().anyMatch(m -> m.name().equals(f.name()))));
    }
    private void classFileMembers(Decl.ClassDecl c) {
        final var properties = new HashSet<String>();
        for (final var p : c.parameters()) {
            properties.add(p.name());
        }
        for (final var p : c.properties()) {
            properties.add(p.name());
        }
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.Value decl$1 && properties.contains(decl$1.name())) {
                error(decl$1.namePos(), ErrorCode.DUPLICATE_NAME, "`" + decl$1.name() + "` is a property of `" + c.name() +
                        "`, the type of this file, so a value of the file cannot have its name; rename one");
            } else if (decl instanceof Decl.Function decl$2 && hasMethodLike(c, decl$2)) {
                error(decl$2.namePos(), ErrorCode.DUPLICATE_NAME, "`" + c.name() + "`, the type of this file, has a method `" +
                        decl$2.name() +
                        "` with as many parameters, so a function of the file cannot have its name; rename one");
            }
        }
    }
    private boolean hasMethodLike(Decl.ClassDecl c, Decl.Function f) {
        return c.methods().stream().anyMatch(m -> m.name().equals(f.name()) && m.params().size() == f.params().size());
    }
    private void recordFileMembers(Decl.DataClass data) {
        for (final var decl : file.decls()) {
            final var accessor = decl instanceof Decl.Function decl$1 && decl$1.params().isEmpty() && hasField(data, decl$1.name());
            if (accessor) {
                error(decl.namePos(), ErrorCode.DUPLICATE_NAME, "`" + decl.name() + "()` reads the field `" + decl.name() +
                        "` of `" +
                        data.name() +
                        "`, the type of this file; give the function another name");
            } else if (decl instanceof Decl.Function decl$2 && (data.methods().stream().anyMatch(m -> m.name().equals(decl$2.name()) && m.params().size() == decl$2.params().size()))) {
                error(decl$2.namePos(), ErrorCode.DUPLICATE_NAME, "`" + data.name() + "`, the type of this file, has a method `" +
                        decl$2.name() +
                        "` with as many parameters, so a function of the file cannot have its name; rename one");
            }
        }
    }
    private boolean hasField(Decl.DataClass data, String name) {
        return data.fields().stream().anyMatch(f -> f.name().equals(name));
    }
    private boolean hasTopLevelValue(String name) {
        return file.decls().stream().anyMatch(d -> d instanceof Decl.Value d$1 && d$1.name().equals(name));
    }
    private void checkInitOrder() {
        for (final var problem : InitOrder.check(file)) {
            final var value = problem.value();
            if (problem.later().equals(value.name())) {
                error(value.namePos(), ErrorCode.INIT_ORDER, readsItself(value.name()));
                continue;
            }
            error(value.namePos(), ErrorCode.INIT_ORDER, "`" + value.name() + "` is computed from `" + problem.later() +
                    "`, which is declared later; top-level values are set in order, so declare `" +
                    problem.later() +
                    "` first");
        }
        for (final var problem : InitOrder.checkProperties(file)) {
            propertyProblem(problem.property(), problem.later(), problem.kept());
        }
    }
    private void propertyProblem(Decl.Property property, String later, InitOrder.@Nullable Kept kept) {
        if (later.equals(property.name()) && hasTopLevelValue(property.name())) {
            error(property.namePos(), ErrorCode.INIT_ORDER, "`" + property.name() + "` reads itself: in a class the " +
                    "name means the property; write `" +
                    file.className() +
                    "." +
                    property.name() +
                    "` for the value of the file");
            return;
        }
        if (later.equals("this")) {
            error(property.namePos(), ErrorCode.INIT_ORDER, "`" + property.name() + "` passes `this` on before the " +
                    "properties declared after it are set, so the code it reaches may read them as null; declare `" +
                    property.name() +
                    "` last, or compute it in a function");
            return;
        }
        if (kept != null && !later.equals(property.name())) {
            error(property.namePos(), ErrorCode.INIT_ORDER, "`" + property.name() + "` keeps `" + kept.ref() + "`, which reads `" +
                    later +
                    "`, declared later; declare `" +
                    later +
                    "` first, since `" +
                    kept.callee() +
                    "` may call it while it is created");
            return;
        }
        if (later.equals(property.name())) {
            error(property.namePos(), ErrorCode.INIT_ORDER, readsItself(property.name()));
            return;
        }
        error(property.namePos(), ErrorCode.INIT_ORDER, "`" + property.name() + "` is computed from `" + later +
                "`, which is declared later; properties are set in order, so declare `" +
                later +
                "` first");
    }
    /** A value that refers to itself, also in a lambda passed to a call, which the check takes to run at once. */
    private String readsItself(String name) {
        return "`" + name + "` reads itself while its value is computed, also in a lambda " +
                "passed to a call, which may run it at once; a value cannot refer to itself, so pass it to the code that needs it " +
                "as a parameter, or keep the reference in a `var` of a class";
    }
    private void classDecl(Decl.ClassDecl c) {
        currentClass = c;
        currentMethods = c.methods();
        final var outerOpen = openTypeParams;
        openTypeParams = openTypeParams(c.typeParams());
        constructors(c);
        scope = new Scope(scope, false);
        for (final var p : c.parameters()) {
            declare(p.namePos(), p.name(), fieldKind(p), p.type());
            annotations(p.annotations());
            if (!c.isPrivate() && !c.privateConstructor()) {
                warnUselessNotNull(p.annotations(), p.name(), p.type(), c.typeParams(), (p.mutable() ? "var" : "val"));
            }
        }
        final var superArgs = c.superArgs();
        if (superArgs != null) {
            final var parent = c.supertypes().getFirst();
            if (file.decls().stream().anyMatch(d -> d instanceof Decl.Interface d$1 && d$1.name().equals(parent.name()))) {
                error(parent.pos(), ErrorCode.SYNTAX, "an interface takes no `()`: `: " + parent.name() + "`");
            }
            final var extended = Implementations.typeNamed(file, siblings, parent.name());
            if (extended != null && (extended.decl() instanceof Decl.ClassDecl || extended.decl() instanceof Decl.DataClass)) {
                error(parent.pos(), ErrorCode.SYNTAX, "`" + parent.name() + "` is written in Axolotl and cannot be extended; " +
                        "keep one in a property and give both an interface");
            }
            exprs(superArgs);
        }
        for (final var p : c.properties()) {
            annotations(p.annotations());
            setByReflection(p);
            final var type = propertyType(p);
            if (type == null && p.init() == null) {
                final var keyword = (p.mutable() ? "var " : "val ");
                error(p.pos(), ErrorCode.TYPE_REQUIRED, "a property needs a type: `" + keyword + p.name() + ": Type = ...`");
            }
            declare(p.namePos(), p.name(), fieldKind(p), type);
        }
        for (final var p : c.properties()) {
            final var init = p.init();
            if (init != null) {
                expectLambda(init, propertyType(p), file);
                expr(init);
            }
        }
        integerAllowed = c.supertypes().stream().anyMatch(t -> !declaresType(t.name()));
        enclosingTypeParams = c.typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList();
        currentSupertypes = c.supertypes();
        for (final var m : c.methods()) {
            checkReserved(m.namePos(), m.name());
            typeParams(m);
            function(m);
        }
        currentSupertypes = List.of();
        enclosingTypeParams = List.of();
        integerAllowed = false;
        pop();
        openTypeParams = outerOpen;
        currentClass = null;
        currentMethods = List.of();
    }
    /**
     * picocli's `@Option`, Spring's `@Autowired` and Mockito's `@Mock` set the field by reflection once the object is built,
     * also a final one, so a `val` would change; Micronaut's `@Value` and Quarkus's `@ConfigProperty` leave a final field
     * as it is without a word. On a class parameter they are constructor injection, which is right.
     */
    private void setByReflection(Decl.Property p) {
        final var a = (p.mutable() ? null : Frameworks.setByReflection(file, p.annotations()));
        if (a != null) {
            diagnostics.add(AxlDiagnostic.warning(file.path(), a.pos().line(), a.pos().column(), ErrorCode.ASSIGN_TO_VAL,
                    "`@" + a.name() + "` sets `" + p.name() + "` after the object is built, which a `val` does not allow: " +
                    "Spring, picocli and Mockito change the final field anyway, Micronaut and Quarkus leave it as it was; " +
                    "declare it with `var` or `late var`"));
        }
    }
    /**
     * `constructor(a: String) = this(a, 0)`: `this(...)` sees the constructor's own parameters only, since Java runs it
     * before the fields are set. Java tells constructors apart by the erased types of their parameters.
     */
    private void constructors(Decl.ClassDecl c) {
        final var primary = new ArrayList<@Nullable TypeRef>();
        for (final var p : c.parameters()) {
            primary.add(p.type());
        }
        constructors(c.name(), c.parameters().stream().map(Nulls.nonNull(p -> p.name())).toList(), primary, c.typeParams(), c.constructorAnnotations(),
                c.constructors(), false);
    }
    /** The constructors of a data class pass their values to the canonical one, which takes all the fields. */
    private void constructors(Decl.DataClass data) {
        final var primary = new ArrayList<@Nullable TypeRef>();
        for (final var f : data.fields()) {
            primary.add(f.type());
        }
        constructors(data.name(), data.fields().stream().map(Nulls.nonNull(f -> f.name())).toList(), primary, data.typeParams(), List.of(), data.constructors(), true);
    }
    private void constructors(String name, List<String> fieldNames, List<@Nullable TypeRef> primary, List<Decl.TypeParam> typeParams,
            List<Decl.Annotation> primaryAnnotations, List<Decl.Constructor> constructors, boolean data) {
        final var taken = new HashMap<String, Integer>();
        taken.put(erasure(primary, typeParams), 0);
        annotations(primaryAnnotations);
        for (final var k : constructors) {
            annotations(k.annotations());
            scope = new Scope(scope, false);
            for (final var p : k.params()) {
                declare(p.pos(), p.name(), Kind.PARAM, p.type());
                annotations(p.annotations());
            }
            final var arity = k.args().size();
            final var others = constructors.stream().filter(o -> !o.pos().equals(k.pos())).map(Nulls.asGiven(o -> o.params().size())).toList();
            final var varargs = constructors.stream().anyMatch(o -> o.vararg() && arity >= o.params().size() - 1);
            if (arity != primary.size() && !others.contains(arity) && k.params().size() != arity && !varargs) {
                final var names = fieldNames.stream().map(Nulls.asGiven(n -> "`" + n + "`")).toList();
                final var listed = (names.isEmpty() ? "none" : String.join(", ", names));
                error(k.thisPos(), ErrorCode.SYNTAX, (others.isEmpty() ?
                        "`this(...)` passes a value to each " + ((data ? "field" : "parameter")) + " of `" + name + "` (" + listed + "): " +
                        primary.size() +
                        " values, not " +
                        arity :
                        "`this(...)` passes " + arity + " values, but no constructor of `" + name + "` takes " + arity +
                        ": " +
                        ((data ? "the fields" : "the class's parameters")) +
                        " (" +
                        listed +
                        ") take " +
                        primary.size() +
                        ", the other constructors " +
                        arities(others)));
            }
            exprs(k.args());
            pop();
            final var types = new ArrayList<@Nullable TypeRef>();
            for (final var p : k.params()) {
                types.add((k.vararg() && java.util.Objects.equals(p, k.params().getLast()) ? Decl.elementType(p) : p.type()));
            }
            final var earlier = taken.putIfAbsent(erasure(types, typeParams) + ((k.vararg() ? "[]" : "")), k.namePos().line());
            if (earlier != null && Nulls.equal(earlier, 0) && types.isEmpty() && !data) {
                error(k.namePos(), ErrorCode.DUPLICATE_NAME, "`" + name + "` already has a constructor without " +
                        "parameters; to make it private or annotate it, write it after the class name: `class " +
                        name +
                        " " +
                        headerText(k) +
                        "constructor()`");
            } else if (earlier != null) {
                final var other = (!Nulls.equal(earlier, 0) ? "the one at line " + earlier :
                        (data ? "the canonical one, which takes all the fields" : "the one the class's parameters make"));
                error(k.namePos(), ErrorCode.DUPLICATE_NAME, "Java cannot tell this constructor from " + other + ": the " +
                        "parameter types are the same once `?` and type arguments are left out; give it other parameters, or " +
                        "create the object in a function of the file");
            }
        }
        constructorCycles(primary.size(), constructors, data);
    }
    /** `1`, `1 or 2`, `1, 2 or 3`: the parameter counts, each once, in order. */
    private String arities(List<Integer> counts) {
        final var texts = counts.stream().distinct().sorted(java.util.Comparator.naturalOrder()).map(Nulls.asGiven(n -> "" + n)).toList();
        return (texts.size() == 1 ? texts.getFirst() :
                String.join(", ", texts.subList(0, texts.size() - 1)) + " or " + texts.getLast());
    }
    /**
     * Constructors whose `this(...)` leads back to themselves never set the class's parameters. Where several constructors
     * take as many values, Java picks one by the types, and javac reports a cycle through it.
     */
    private void constructorCycles(int primarySize, List<Decl.Constructor> constructors, boolean data) {
        final var targets = new HashMap<Pos, Decl.Constructor>();
        final var unset = (data ? "the fields are" : "the class's parameters are");
        final var values = (data ? "the canonical constructor" : "the class's parameters");
        for (final var k : constructors) {
            final var arity = k.args().size();
            final var candidates = constructors.stream().filter(o -> o.params().size() == arity).toList();
            if (arity != primarySize && candidates.size() == 1) {
                targets.put(k.pos(), candidates.getFirst());
            }
        }
        for (final var k : constructors) {
            final var through = new ArrayList<Integer>();
            var next = targets.get(k.pos());
            while (next != null && !next.pos().equals(k.pos()) && through.size() < targets.size()) {
                through.add(next.namePos().line());
                next = targets.get(next.pos());
            }
            if (next != null && next.pos().equals(k.pos()) && through.isEmpty()) {
                error(k.thisPos(), ErrorCode.SYNTAX, "`this(...)` calls this same constructor, so " + unset + " " +
                        "never set; pass the values to " +
                        values +
                        " or to another constructor");
            } else if (next != null && next.pos().equals(k.pos())) {
                final var lines = through.stream().map(Nulls.asGiven(line -> "" + line)).toList();
                final var path = " through the " + ((lines.size() == 1 ? "one" : "ones")) + " at line " + String.join(", ", lines);
                error(k.thisPos(), ErrorCode.SYNTAX, "`this(...)` leads back to this constructor" + path + ", so " + unset +
                        " never set; let one of these constructors pass its values to " +
                        values);
            }
        }
    }
    /** `@Deprecated private `: what a constructor carries before its keyword. */
    private String headerText(Decl.Constructor k) {
        final var sb = new StringBuilder();
        for (final var a : k.annotations()) {
            sb.append("@").append(a.name()).append((a.args().isEmpty() ? " " : "(...) "));
        }
        return sb.toString() + ((k.isPrivate() ? "private " : ""));
    }
    /** The parameter types as Java tells methods apart: `Int` is `int` and `Int?` `Integer`, a type parameter its bound. */
    private String erasure(List<@Nullable TypeRef> types, List<Decl.TypeParam> typeParams) {
        final var erased = new ArrayList<String>();
        for (final var type : types) {
            erased.add((type == null ? "?" : erasedName(type, typeParams)));
        }
        return String.join(",", erased);
    }
    private String erasedName(TypeRef type, List<Decl.TypeParam> typeParams) {
        for (final var p : typeParams) {
            final var bound = p.bound();
            if (p.name().equals(type.name())) {
                return (bound == null ? "Object" : erasedName(bound, typeParams));
            }
        }
        final var simple = type.name().substring(type.name().lastIndexOf(".") + 1);
        final var boxed = BOXES.get(simple);
        return (boxed != null && type.nullable() ? boxed : simple);
    }
    /** The parameter types of a method of an interface as Java tells overloads apart, see erasure. */
    private String interfaceErasure(Decl.Function m, Decl.Interface iface) {
        final var typeParams = new ArrayList<Decl.TypeParam>(m.typeParams());
        typeParams.addAll(iface.typeParams());
        final var erased = new ArrayList<String>();
        for (final var p : m.params()) {
            final var type = (m.vararg() && p.equals(m.params().getLast()) ? Decl.elementType(p) : p.type());
            erased.add((type == null ? "?" : Implementations.erasedName(type, typeParams, false)));
        }
        return String.join(",", erased) + ((m.vararg() ? "[]" : ""));
    }
    /** The open type parameters inside a declaration with these parameters; `T : Object` closes a `T` of the class. */
    private Set<String> openTypeParams(List<Decl.TypeParam> params) {
        final var result = new HashSet<String>(openTypeParams);
        for (final var p : params) {
            final var bound = p.bound();
            if (bound == null || bound.nullable()) {
                result.add(p.name());
            } else {
                result.remove(p.name());
            }
        }
        return result;
    }
    private boolean isOpenTypeParam(TypeRef type) {
        return type.args().isEmpty() && openTypeParams.contains(type.name());
    }
    /**
     * `init { ... }` of a data class is Java's compact canonical constructor: it sees the values by the names of the fields
     * before they are set, so it may check them and throw, but not change them, and the methods, which read the fields,
     * are not called yet.
     */
    private void dataClassInit(Decl.DataClass data) {
        final var init = data.init();
        if (init == null) {
            return;
        }
        final var outerOpen = openTypeParams;
        openTypeParams = openTypeParams(data.typeParams());
        enclosingTypeParams = data.typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList();
        initOf = data;
        function(new Decl.Function(init.pos(), init.pos(), false, "init", data.fields(), null, null, init, List.of(), List.of(), false));
        initOf = null;
        enclosingTypeParams = List.of();
        openTypeParams = outerOpen;
    }
    /** `constructor(a: Int) = this(a, 0)` of a data class: Java's record constructors that call the canonical one. */
    private void dataClassConstructors(Decl.DataClass data) {
        if (data.constructors().isEmpty()) {
            return;
        }
        final var outerOpen = openTypeParams;
        openTypeParams = openTypeParams(data.typeParams());
        enclosingTypeParams = data.typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList();
        constructors(data);
        enclosingTypeParams = List.of();
        openTypeParams = outerOpen;
    }
    /** The methods of a data class see its fields by name, like the methods of a class. */
    private void dataClassMethods(Decl.DataClass data) {
        for (final var m : data.methods()) {
            if (m.params().isEmpty() && (data.fields().stream().anyMatch(f -> f.name().equals(m.name())))) {
                error(m.namePos(), ErrorCode.DUPLICATE_NAME, "`" + m.name() + "()` already reads the field `" + m.name() +
                        "` of `" +
                        data.name() +
                        "`; give the method another name");
            }
            final var changed = data.fields().stream().filter(f -> java.util.Objects.equals(Decl.witherName(f.name()), m.name())).toList();
            if (m.params().size() == 1 && !changed.isEmpty()) {
                final var field = changed.getFirst().name();
                error(m.namePos(), ErrorCode.DUPLICATE_NAME, "`" + m.name() + "(" + field + ")` is already a method of `" + data.name() +
                        "`, as every data class has for each field: it returns a copy with `" +
                        field +
                        "` changed; give this method " +
                        "another name");
            }
        }
        bodyMethods(data.fields(), data.typeParams(), data.supertypes(), data.methods(), data.methods());
    }
    /** The methods of an enum see its fields by name, as a data class's do; Java's `Enum` keeps its own methods. */
    private void enumMethods(Decl.EnumDecl e) {
        for (final var m : e.methods()) {
            if (ENUM_METHODS.contains(m.name() + "/" + m.params().size())) {
                error(m.namePos(), ErrorCode.DUPLICATE_NAME, "`" + m.name() + "` is a method every Java enum has, which " +
                        "cannot be replaced; give the method another name");
            }
        }
        bodyMethods(e.fields(), List.of(), e.supertypes(), e.methods(), e.methods());
    }
    /** methods are those with a body, which read the fields by name; all are the methods a bare call may mean. */
    private void bodyMethods(List<Expr.Param> fields, List<Decl.TypeParam> typeParams, List<TypeRef> supertypes,
            List<Decl.Function> methods, List<Decl.Function> all) {
        if (methods.isEmpty()) {
            return;
        }
        scope = new Scope(scope, false);
        for (final var f : fields) {
            scope.names.put(f.name(), new Symbol(Kind.FIELD, f.pos(), f.type()));
        }
        final var outerMethods = currentMethods;
        final var outerOpen = openTypeParams;
        openTypeParams = openTypeParams(typeParams);
        currentMethods = all;
        currentSupertypes = supertypes;
        inBodyMethods = true;
        integerAllowed = supertypes.stream().anyMatch(t -> !declaresType(t.name()));
        enclosingTypeParams = typeParams.stream().map(Nulls.nonNull(p -> p.name())).toList();
        for (final var m : methods) {
            checkReserved(m.namePos(), m.name());
            typeParams(m);
            function(m);
        }
        enclosingTypeParams = List.of();
        integerAllowed = false;
        currentSupertypes = List.of();
        inBodyMethods = false;
        currentMethods = outerMethods;
        openTypeParams = outerOpen;
        pop();
    }
    private boolean declaresType(String name) {
        return file.decls().stream().anyMatch(d -> isTypeDecl(d) && java.util.Objects.equals(d.name(), name));
    }
    /** The written type of a property, or the one its value tells: {@code val items = ArrayList<String>()}. */
    private @Nullable TypeRef propertyType(Decl.Property p) {
        final var written = p.type();
        if (written != null) {
            return written;
        }
        return TypeInference.propertyTypes(file, siblings, currentClass, classes).get(p.name());
    }
    /** {@code <T>} and {@code <K : Comparable<K>>}: names of types, distinct and new in this file. */
    private void typeParams(Decl decl) {
        final List<Decl.TypeParam> params = switch (decl) {
            case Decl.DataClass decl$1 -> decl$1.typeParams();
            case Decl.ClassDecl decl$2 -> decl$2.typeParams();
            case Decl.Interface decl$3 -> decl$3.typeParams();
            case Decl.Function decl$4 -> decl$4.typeParams();
            default -> List.of();
        };
        final var seen = new HashSet<String>();
        for (final var p : params) {
            final var name = p.name();
            if (!Character.isUpperCase(name.charAt(0))) {
                error(p.pos(), ErrorCode.SYNTAX, "a type parameter is a type, so its name starts with a capital letter, as `" +
                        Character.toUpperCase(name.charAt(0)) +
                        name.substring(1) +
                        "`");
            } else if (SHADOWED_TYPES.contains(name) || typeNames.contains(name) || JAVA_PRIMITIVES.containsKey(name)) {
                error(p.pos(), ErrorCode.RESERVED_NAME, "a type parameter named `" + name + "` would hide the type `" + name +
                        "`; choose another name, such as `T`");
            } else if (decl instanceof Decl.Function decl$5 && enclosingTypeParams.contains(name)) {
                error(p.pos(), ErrorCode.DUPLICATE_NAME, "the type parameter `" + name + "` hides the `" + name +
                        "` of the type around the method, which the method can use as it is; for a type of its own choose another name, such as `R`");
            } else if (!seen.add(name)) {
                error(p.pos(), ErrorCode.DUPLICATE_NAME, "the type parameter `" + name + "` is declared twice");
            }
            writtenType(p.bound(), false);
        }
    }
    private Kind fieldKind(Decl.Property p) {
        return (p.mutable() ? Kind.MUTABLE_FIELD : Kind.FIELD);
    }
    private void pop() {
        scope = java.util.Objects.requireNonNull(scope.parent);
    }
    private boolean fileIsInterface() {
        return file.decls().stream().anyMatch(d -> d instanceof Decl.Interface d$1 && d$1.name().equals(file.className()));
    }
    private void checkTypeName(Decl decl) {
        final var name = decl.name();
        if (!Character.isUpperCase(name.charAt(0))) {
            error(decl.namePos(), ErrorCode.SYNTAX, "the name of a type starts with a capital letter, as `" +
                    Character.toUpperCase(name.charAt(0)) +
                    name.substring(1) +
                    "`: `Name(...)` creates an object");
        } else if (java.util.Objects.equals(name, file.className()) && decl.isPrivate()) {
            error(decl.namePos(), ErrorCode.SYNTAX, "`" + name + "` is the type of this file and cannot be private");
        } else if (SHADOWED_TYPES.contains(name)) {
            error(decl.namePos(), ErrorCode.RESERVED_NAME, "a type named `" + name + "` would hide the `" + name +
                    "` that every Axolotl file uses; choose another name");
        } else if (!typeNames.add(name)) {
            error(decl.namePos(), ErrorCode.DUPLICATE_NAME, "the type `" + name + "` is already declared in this file");
        }
    }
    private void members(List<Expr.Param> list, String what) {
        final var seen = new HashSet<String>();
        for (final var member : list) {
            annotations(member.annotations());
            if (!seen.add(member.name())) {
                error(member.pos(), ErrorCode.DUPLICATE_NAME, "the " + what + " `" + member.name() + "` is declared twice");
            } else if (OBJECT_METHOD_NAMES.contains(member.name())) {
                error(member.pos(), ErrorCode.RESERVED_NAME, "`" + member.name() + "` is a method of every Java object " +
                        "and cannot be the name of a " +
                        what +
                        "; choose another name");
            } else {
                checkReserved(member.pos(), member.name());
            }
            writtenType(member.type(), false);
        }
    }
    /**
     * The methods of an interface: signatures, which each implementation writes, and methods with a body, Java's default
     * methods, which read the values of the interface by name and call its other methods.
     */
    private void interfaceMethods(Decl.Interface iface) {
        final var values = iface.members().stream().map(Nulls.asGiven(m -> m.name())).toList();
        final var seen = new HashSet<String>();
        enclosingTypeParams = iface.typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList();
        for (final var m : iface.methods()) {
            annotations(m.annotations());
            typeParams(m);
            if (m.params().isEmpty() && values.contains(m.name())) {
                error(m.namePos(), ErrorCode.DUPLICATE_NAME, "`" + m.name() + "` is already a value of `" + iface.name() +
                        "`, and a value is read as `" +
                        m.name() +
                        "()`; remove one");
            } else if (!seen.add(m.name() + "/" + interfaceErasure(m, iface))) {
                error(m.namePos(), ErrorCode.DUPLICATE_NAME, "the method `" + m.name() + "` of `" + iface.name() +
                        "` is declared twice with the same parameter types, as Java sees them once `?` and type arguments are left out");
            } else if (Implementations.hasBody(m) && OBJECT_METHODS.contains(m.name() + "/" + m.params().size())) {
                error(m.namePos(), ErrorCode.RESERVED_NAME, "every Java object has a method `" + m.name() + "` with as many " +
                        "parameters, which a method of an interface cannot give; write it in each class, or give the method another name");
            } else if (m.isPrivate() && !Implementations.hasBody(m)) {
                error(m.namePos(), ErrorCode.SYNTAX, "`" + m.name() + "` is private, so no class can write it; give it a body, " +
                        "`private fn " +
                        m.name() +
                        "(...) = ...`, or remove `private`");
            } else {
                checkReserved(m.namePos(), m.name());
            }
            if (!Implementations.hasBody(m)) {
                writtenType(m.returnType(), true);
                scope = new Scope(scope, false);
                for (final var p : m.params()) {
                    declare(p.pos(), p.name(), Kind.PARAM, p.type());
                    annotations(p.annotations());
                }
                pop();
            }
        }
        if (iface.methods().stream().anyMatch(m -> Implementations.hasBody(m))) {
            final var all = new ArrayList<Expr.Param>(iface.members());
            for (final var inherited : Implementations.requiredValues(file, siblings, iface.supertypes())) {
                if (all.stream().noneMatch(m -> m.name().equals(inherited.name()))) {
                    all.add(inherited);
                }
            }
            interfaceValues = all.stream().map(Nulls.nonNull(m -> m.name())).toList();
            bodyMethods(all, iface.typeParams(), iface.supertypes(), iface.methods().stream().filter(m -> Implementations.hasBody(m)).toList(),
                    iface.methods());
            interfaceValues = List.of();
        }
        enclosingTypeParams = List.of();
    }
    private void enumConstants(Decl.EnumDecl e) {
        members(e.fields(), "field");
        final var seen = new HashSet<String>();
        var i = 0;
        while (i < e.constants().size()) {
            final var constant = e.constants().get(i);
            final var arguments = e.arguments().get(i);
            if (!seen.add(constant)) {
                error(e.namePos(), ErrorCode.DUPLICATE_NAME, "the constant `" + constant + "` of `" + e.name() + "` is declared twice");
            } else {
                checkReserved(e.namePos(), constant);
            }
            if (arguments.size() != e.fields().size()) {
                final var names = e.fields().stream().map(Nulls.asGiven(f -> f.name())).toList();
                error(e.namePos(), ErrorCode.SYNTAX, (e.fields().isEmpty() ?
                        "`" + constant + "` takes no arguments: `" + e.name() + "` declares no fields; declare them after the name: `enum " +
                        e.name() +
                        "(val code: Int)`" :
                        "`" + constant + "` gives a value for each field of `" + e.name() + "`: `" + constant + "(" + String.join(", ", names) + ")`"));
            }
            exprs(arguments);
            i += 1;
        }
    }
    private void topLevelValue(Decl.Value value) {
        final var init = value.init();
        expectLambda(init, value.type(), file);
        if (init instanceof Expr.Try init$1) {
            error(init$1.pos(), ErrorCode.TRY_OUTSIDE_RESULT_FUNCTION, TRY_NEEDS_RESULT);
            expr(init$1.inner());
        } else {
            expr(init);
        }
    }
    private void function(Decl.Function f) {
        current = f;
        writtenType(f.returnType(), true);
        final var outerOpen = openTypeParams;
        openTypeParams = openTypeParams(f.typeParams());
        scope = new Scope(scope, false);
        for (final var p : f.params()) {
            declare(p.pos(), p.name(), Kind.PARAM, p.type());
            annotations(p.annotations());
        }
        final var exprBody = f.exprBody();
        final var body = f.body();
        if (exprBody != null) {
            expressionBody(f, exprBody);
        } else if (body != null) {
            statements(body.statements());
        }
        pop();
        openTypeParams = outerOpen;
        current = null;
    }
    private void expressionBody(Decl.Function f, Expr body) {
        expectLambda(body, f.returnType(), file);
        final var inner = unparenthesized(body);
        if (inner instanceof Expr.When inner$1) {
            whenResults.put(inner$1, f.returnType() != null);
        }
        if (body instanceof Expr.Try body$2) {
            if (!returnsResult(f)) {
                statementTry(body$2);
            } else {
                error(body$2.pos(), ErrorCode.RETURN_TRY, RETURN_TRY);
                expr(body$2.inner());
            }
            return;
        }
        if (f.returnType() == null && !doesSomething(body)) {
            error(body.pos(), ErrorCode.SYNTAX, "a function without a result type runs its body as a " +
                    "statement, where this expression does nothing; to return it, add the type: `-> Type`");
        }
        expr(body);
    }
    private void statements(List<Stmt> list) {
        scope = new Scope(scope, false);
        for (final var stmt : list) {
            statement(stmt);
        }
        pop();
    }
    private void statement(Stmt stmt) {
        switch (stmt) {
            case Stmt.Local stmt$1 -> {
                local(stmt$1);
            }
            case Stmt.Assign stmt$2 -> {
                assign(stmt$2);
            }
            case Stmt.Return stmt$3 -> {
                returnStatement(stmt$3);
            }
            case Stmt.Jump stmt$4 -> {
                jump(stmt$4);
            }
            case Stmt.AttemptExit stmt$5 -> {
                attemptExit(stmt$5);
            }
            case Stmt.Use stmt$6 -> {
                use(stmt$6);
            }
            case Stmt.If stmt$7 -> {
                expr(stmt$7.condition());
                statements(stmt$7.then().statements());
                final var elseBranch = stmt$7.elseBranch();
                if (elseBranch != null) {
                    statement(elseBranch);
                }
            }
            case Stmt.While stmt$8 -> {
                expr(stmt$8.condition());
                loopDepth = loopDepth + 1;
                statements(stmt$8.body().statements());
                loopDepth = loopDepth - 1;
            }
            case Stmt.For stmt$9 -> {
                expr(stmt$9.iterable());
                scope = new Scope(scope, false);
                if (!stmt$9.name().equals("_")) {
                    declare(stmt$9.namePos(), stmt$9.name(), Kind.LOOP_VARIABLE, null);
                }
                loopDepth = loopDepth + 1;
                statements(stmt$9.body().statements());
                loopDepth = loopDepth - 1;
                pop();
            }
            case Stmt.Count stmt$10 -> {
                countLoop(stmt$10);
            }
            case Stmt.ExprStmt stmt$11 -> {
                expressionStatement(stmt$11);
            }
            case Stmt.Block stmt$12 -> {
                statements(stmt$12.statements());
            }
        }
    }
    /** `for (i in 0 until n step 2)`: the variable is the `Int` or `Long` of the bounds and the step, which the body cannot assign. */
    private void countLoop(Stmt.Count stmt) {
        final var parts = new ArrayList<Expr>(List.of(stmt.from(), stmt.to()));
        final var step = stmt.step();
        if (step != null) {
            parts.add(step);
        }
        @Nullable String type = null;
        var allKnown = true;
        for (final var part : parts) {
            expr(part);
            final var partType = countPartType(part);
            if (partType == null) {
                allKnown = false;
            } else if (!java.util.Objects.equals(partType, "Int") && !java.util.Objects.equals(partType, "Long")) {
                error(part.pos(), ErrorCode.SYNTAX, "a counting `for` counts with `Int` or `Long` values; this is a `" + partType + "`");
                allKnown = false;
            } else if (type == null || java.util.Objects.equals(partType, "Long")) {
                type = partType;
            }
        }
        final var stepValue = (step == null ? null : Expr.integerValue(step));
        if (step != null && stepValue != null && stepValue.signum() <= 0) {
            final var fix = (stmt.kind().equals("downTo") ? ", also with `downTo`: " : "; to count down, write `downTo`: ");
            error(step.pos(), ErrorCode.SYNTAX, "the step of a counting `for` is a positive number" + fix + "`for (i in 10 downTo 0 step 2)`");
        }
        final var loopType = (type != null && (allKnown || java.util.Objects.equals(type, "Long")) ? new TypeRef(stmt.namePos(), type, List.of(), false, List.of()) : null);
        scope = new Scope(scope, false);
        if (!stmt.name().equals("_")) {
            declare(stmt.namePos(), stmt.name(), Kind.LOOP_VARIABLE, loopType);
        }
        loopDepth = loopDepth + 1;
        statements(stmt.body().statements());
        loopDepth = loopDepth - 1;
        pop();
    }
    /** The type of a bound or step as far as the code tells: literals, typed locals and parameters, values and functions. */
    private @Nullable String countPartType(Expr e) {
        final var inner = unparenthesized(e);
        if (inner instanceof Expr.Literal inner$1 && inner$1.text().startsWith("'")) {
            return "Char";
        }
        return Nulls.map(new TypeInference(file, knownTypes(false), siblings).of(inner), $n1 -> $n1.name());
    }
    /** The types of the names in scope, as written and, with told, as their values tell. */
    private Map<String, TypeRef> knownTypes(boolean told) {
        final var known = new HashMap<String, TypeRef>();
        @Nullable Scope s = scope;
        while (s != null) {
            for (final var entry : s.names.entrySet()) {
                final var written = Nulls.or(entry.getValue().type(), () -> ((told ? inferred.get(entry.getValue().pos()) : null)));
                if (written != null) {
                    known.putIfAbsent(entry.getKey(), written);
                }
            }
            s = s.parent;
        }
        return known;
    }
    /** `a == b` between values that are never equal: a `String` and an `Int`, a `Long?` and an `Int`, arrays. */
    private void equality(Expr.Binary e) {
        final var identity = e.op().equals("===") || e.op().equals("!==");
        if (!e.op().equals("==") && !e.op().equals("!=") && !identity) {
            return;
        }
        if (!identity && comparesThisInEquals(e)) {
            final var same = (e.op().equals("==") ? "===" : "!==");
            error(e.pos(), ErrorCode.SYNTAX, "in `fn equals`, `" + e.op() + "` on `this` would call `equals` again; write `" + same +
                    "` to test whether it is the same object");
            return;
        }
        final var inference = new TypeInference(file, knownTypes(true), siblings);
        inference.classes = classes;
        final var equality = new Equality(file, siblings, classes, openTypeParams);
        if (identity) {
            if (equality.hasNoIdentity(e.left(), inference.of(e.left()), e.right(), inference.of(e.right()))) {
                final var plain = e.op().substring(0, 2);
                error(e.pos(), ErrorCode.SYNTAX, "`" + e.op() + "` tests whether two references are the same object, which a number, " +
                        "a boolean or a character is not; write `" +
                        plain +
                        "`");
            }
            return;
        }
        final var problem = equality.problem(e.op(), e.left(), inference.of(e.left()), e.right(), inference.of(e.right()));
        if (problem != null) {
            error(e.pos(), ErrorCode.SYNTAX, problem);
        }
    }
    /** `this == other` or `other == this` in a function `equals(o)`. */
    private boolean comparesThisInEquals(Expr.Binary e) {
        final var f = current;
        if (f == null || !f.name().equals("equals") || f.params().size() != 1) {
            return false;
        }
        return isThis(e.left()) || isThis(e.right());
    }
    private boolean isThis(Expr e) {
        final var inner = unparenthesized(e);
        return inner instanceof Expr.Name inner$1 && inner$1.name().equals("this");
    }
    /**
     * Infer a list in a call just as when it is stored in a local. Inferring arbitrary Java factory results
     * can erase the argument's nullability. A singleton list keeps it, so a list of {@code Int?} values
     * must not select {@code int...} and unbox null.
     */
    private @Nullable TypeRef inferredType(Expr value) {
        final var inference = new TypeInference(file, knownTypes(true), siblings);
        inference.creations = classes;
        inference.methods = currentMethods;
        inference.unboundResult = f -> {
            final var result = f.returnType();
            return result != null && !f.typeParams().isEmpty() && mentions(result, Set.copyOf(Nulls.stream(f.typeParams()).map(Nulls.nonNull(p -> p.name())).toList()));
        };
        inference.resolveName = name -> {
            final var symbol = scope.lookup(name.name());
            if (symbol == null) {
                return null;
            }
            if (symbol.kind() == Kind.TOP_LEVEL && symbol.type() == null) {
                final var top = new TypeInference(file, Map.of(), siblings);
                top.creations = classes;
                top.unboundResult = inference.unboundResult;
                return top.of(name);
            }
            return Nulls.or(symbol.type(), () -> inferred.get(symbol.pos()));
        };
        final var parents = Nulls.or(Nulls.map(currentClass, $n1 -> $n1.supertypes()), () -> currentSupertypes);
        if (!parents.isEmpty()) {
            inference.inheritedCall = c -> {
                final var arity = c.args().size();
                return (Implementations.overridable(file, siblings, parents).methods().stream().anyMatch(m ->
                        m.method().name().equals(c.name()) && Decl.takes(m.method(), arity))) ||
                        (inheritedSignatures(parents, c.name(), new HashSet<String>()).stream().anyMatch(s ->
                        s.parameters().size() == arity || (s.varargs() && arity >= s.parameters().size() - 1)));
            };
        }
        final var type = inference.of(value);
        if (type != null || !(value instanceof Expr.Call value$1) || !value$1.name().equals("singletonList") || value$1.args().size() != 1 ||
                !value$1.typeArgs().isEmpty()) {
            return type;
        }
        final var owner = classReceiver(value$1.target());
        if (owner == null || !"java.util.Collections".equals(className(file, owner))) {
            return null;
        }
        final var element = inference.of(value$1.args().getFirst());
        return (element == null ? null : new TypeRef(value$1.pos(), "java.util.List", List.of(element), false, List.of()));
    }
    private void local(Stmt.Local stmt) {
        final var init = unparenthesized(stmt.init());
        if ((init instanceof Expr.Lambda init$1 || isNull(init) || buildsResult(init)) && stmt.type() == null) {
            final var keyword = (stmt.mutable() ? "var" : "val");
            final var what = (init instanceof Expr.Lambda init$2 ? "a lambda" : (isNull(init) ? "`null`" : "branches that build an `Ok` or an `Err`"));
            error(stmt.pos(), ErrorCode.TYPE_REQUIRED, "`" + keyword + " " + stmt.name() +
                    "` needs a type when it is initialized with " +
                    what +
                    ": `" +
                    keyword +
                    " " +
                    stmt.name() +
                    ": Type = ...`");
        }
        declaredType = stmt.type();
        final var value = stmt.init();
        expectLambda(value, stmt.type(), file);
        if (value instanceof Expr.Try value$3) {
            statementTry(value$3);
        } else {
            expr(value);
        }
        declaredType = null;
        final var type = stmt.type();
        if (type != null && !type.nullable() && isNull(value)) {
            error(value.pos(), ErrorCode.NULLABLE_DEREFERENCE, notNullable(stmt.name(), type));
        }
        final var kind = (stmt.mutable() ? Kind.MUTABLE_LOCAL : Kind.LOCAL);
        if (type == null) {
            final var told = inferredType(init);
            if (told != null) {
                inferred.put(stmt.namePos(), told);
            }
        }
        final var callbackSource = (init instanceof Expr.Name init$4 ? scope.lookup(init$4.name()) : null);
        final var callbackOwner = (init instanceof Expr.Call init$5 ? resultClass(init$5) : Nulls.box((callbackSource == null ? null :
                Nulls.box(Nulls.or(Nulls.map(callbackSource.type(), $n1 -> $n1.name()), () -> Nulls.<@Nullable String>or(Nulls.map(inferred.get(callbackSource.pos()), $n2 -> $n2.name()), () -> callbackOwners.get(callbackSource.pos())))))));
        if (type == null && callbackOwner != null) {
            callbackOwners.put(stmt.namePos(), callbackOwner);
        }
        declare(stmt.namePos(), stmt.name(), kind, type);
        if (type == null && init instanceof Expr.Call init$6 && init$6.target() == null && typeOfBuild(init$6.name()) != null) {
            createdTypes.put(stmt.namePos(), init$6.name());
        }
        if (type == null && !stmt.mutable() && isCollection(init)) {
            collections.add(stmt.namePos());
        }
        if (stmt.mutable()) {
            unassigned.put(stmt.namePos(), stmt.name());
        }
    }
    private void assign(Stmt.Assign stmt) {
        final var target = stmt.target();
        if (target instanceof Expr.Name target$1) {
            final var symbol = scope.lookup(target$1.name());
            final var notNull = declaredNotNull(symbol);
            if (symbol != null) {
                unassigned.remove(symbol.pos());
            }
            if (symbol != null && symbol.kind() != Kind.MUTABLE_LOCAL && symbol.kind() != Kind.MUTABLE_FIELD) {
                error(stmt.pos(), ErrorCode.ASSIGN_TO_VAL, assignmentProblem(target$1.name(), symbol));
            } else if (notNull != null && isNull(stmt.value())) {
                error(stmt.value().pos(), ErrorCode.NULLABLE_DEREFERENCE, notNullable(target$1.name(), notNull));
            }
        }
        expr(target);
        expr(stmt.value());
    }
    private @Nullable TypeRef declaredNotNull(@Nullable Symbol symbol) {
        if (symbol == null) {
            return null;
        }
        final var type = symbol.type();
        if (type != null && !type.nullable() && !isOpenTypeParam(type)) {
            return type;
        }
        return null;
    }
    /** `use (val r = open()) { ... } else e -> handler`: `r` lives in the block; the handler does something or leaves. */
    private void use(Stmt.Use stmt) {
        declaredType = stmt.type();
        expr(stmt.resource());
        declaredType = null;
        scope = new Scope(scope, false);
        final var name = stmt.name();
        final var namePos = stmt.namePos();
        if (name != null && namePos != null) {
            declare(namePos, name, Kind.LOCAL, stmt.type());
        }
        statements(stmt.body().statements());
        pop();
        final var handler = stmt.handler();
        final var exit = stmt.exit();
        if (handler != null || exit != null) {
            scope = new Scope(scope, false);
            final var errorName = stmt.errorName();
            final var errorPos = stmt.errorNamePos();
            if (errorName != null && errorPos != null) {
                declare(errorPos, errorName, Kind.PARAM, caught(stmt.errorType()));
            }
            if (exit != null) {
                statement(exit);
            }
            if (handler != null) {
                final var inner = unparenthesized(handler);
                if (inner instanceof Expr.Throw inner$1) {
                    allowedThrows.add(inner$1);
                } else if (!(inner instanceof Expr.Call inner$2) && !(inner instanceof Expr.GenericNew inner$3)) {
                    error(handler.pos(), ErrorCode.SYNTAX, "the `else` of `use` needs a handler that does something: " +
                            "a call such as `println(e)`, `throw IllegalStateException(e)`, or `return`, `break` or `continue`");
                }
                expr(handler);
            }
            pop();
        }
    }
    /** `break` and `continue` belong to the loop around them, in the same function and outside a `when` value. */
    private void jump(Stmt.Jump stmt) {
        final var word = (stmt.isBreak() ? "break" : "continue");
        if (loopDepth == 0) {
            error(stmt.pos(), ErrorCode.SYNTAX, "`" + word + "` works only inside a `while` or `for` loop" +
                    ((lambdaDepth > 0 ? ", not in a lambda; a lambda ends with `return`" : ", and there is none around it")));
        } else if (valueWhenDepth == lambdaDepth) {
            error(stmt.pos(), ErrorCode.SYNTAX, "`" + word + "` cannot leave a `when` that gives a value; " +
                    "write the `when` as a statement");
        }
    }
    private void returnStatement(Stmt.Return stmt) {
        if (initOf != null && lambdaDepth == 0) {
            error(stmt.pos(), ErrorCode.SYNTAX, "an `init` block runs to its end, where Java sets the fields, so it has no " +
                    "`return`; to reject the values, `throw`");
        }
        if (valueWhenDepth == lambdaDepth) {
            error(stmt.pos(), ErrorCode.SYNTAX, "`return` cannot leave a `when` that gives a value; " +
                    "write the `when` as a statement or as `return when ...`");
        }
        final var value = stmt.value();
        if (value == null) {
            return;
        }
        final var inner = unparenthesized(value);
        if (inner instanceof Expr.When inner$1) {
            whenResults.put(inner$1, true);
        }
        if (lambdaDepth == 0) {
            final var $t1 = Nulls.map(current, $n1 -> $n1.returnType());
            expectLambda(value, $t1, file);
        }
        if (!(value instanceof Expr.Try value$2)) {
            expr(value);
        } else if ((lambdaDepth > 0 ? !lambdaResult || inAttempt : !returnsResult(current))) {
            statementTry(value$2);
        } else {
            error(value$2.pos(), ErrorCode.RETURN_TRY, (lambdaDepth > 0 ? RETURN_TRY.replace("function", "lambda") : RETURN_TRY));
            expr(value$2.inner());
        }
    }
    private void expressionStatement(Stmt.ExprStmt stmt) {
        final var e = stmt.expr();
        final var inner = unparenthesized(e);
        if (inner instanceof Expr.When inner$1) {
            whenResults.put(inner$1, false);
        }
        if (e instanceof Expr.Throw e$2) {
            allowedThrows.add(e$2);
        }
        if (inner instanceof Expr.Attempt inner$3) {
            attemptStatementShape(inner$3);
        }
        if (e instanceof Expr.Lambda e$4) {
            error(e$4.pos(), ErrorCode.SYNTAX, "a lambda on its own does nothing; to run these statements, remove the braces");
        } else if (inner instanceof Expr.Conditional inner$5 && !stmt.equals(lastInLambda)) {
            error(e.pos(), ErrorCode.SYNTAX, "an `if` statement needs braces: `if (c) { ... } else { ... }`");
        } else if (!doesSomething(e)) {
            final var hint = (stmt.equals(lastInLambda) ? "to return it from the lambda, write `return` before it" : "use its value, for example in a `val`, or remove it");
            error(e.pos(), ErrorCode.SYNTAX, "this expression does nothing on its own; " + hint);
        }
        if (inner instanceof Expr.Call inner$6 && !stmt.equals(lastInLambda) && dropsResult(inner$6)) {
            final var receiver = inner$6.target();
            final var shown = ((receiver instanceof Expr.Name receiver$7 ? receiver$7.name() + "." : "")) + inner$6.name() + "(...)";
            final var at = Nulls.or(Nulls.map(receiver, $n1 -> $n1.pos()), () -> e.pos());
            diagnostics.add(AxlDiagnostic.warning(file.path(), at.line(), at.column(), ErrorCode.UNNEEDED,
                    "the `Result` of `" + shown + "` is dropped; handle the `Err` (`try`, `if (r is Err)`) or keep it with `val unused = ...`"));
        }
        if (e instanceof Expr.Try e$8) {
            statementTry(e$8);
        } else {
            expr(e);
        }
    }
    /** A call on a line of its own of functions of the build that all return a `Result`. */
    private boolean dropsResult(Expr.Call c) {
        final var called = calledFunctions(c);
        return !called.isEmpty() && (called.stream().allMatch(f -> returnsResult(f)));
    }
    /** The functions of the build with that name and number of parameters that the call may run; empty when the receiver does not tell. */
    private List<Decl.Function> calledFunctions(Expr.Call c) {
        final var target = c.target();
        if (c.safe()) {
            return List.of();
        }
        if (target == null) {
            final var own = functionsNamed(currentMethods, c);
            if (!own.isEmpty()) {
                return own;
            }
            final var topLevel = functionsNamed(functionsIn(file.decls()), c);
            if (!topLevel.isEmpty()) {
                return topLevel;
            }
            final var imported = new ArrayList<Decl.Function>();
            for (final var owner : importedOwners(c)) {
                imported.addAll(functionsOfFile(owner, c));
            }
            return imported;
        }
        if (!(target instanceof Expr.Name target$1)) {
            final var path = writtenPath(target);
            return (path == null ? List.of() : functionsOfFile(path, c));
        }
        final var symbol = scope.lookup(target$1.name());
        if (symbol == null) {
            return (Character.isUpperCase(target$1.name().charAt(0)) ? functionsOfFile(target$1.name(), c) : List.of());
        }
        final var written = symbol.type();
        final var typeName = (written != null && written.args().isEmpty() ? written.name() : createdTypes.get(symbol.pos()));
        final var decl = (typeName == null ? null : typeOfBuild(typeName));
        switch (decl) {
            case Decl.ClassDecl decl$2 -> {
                return functionsNamed(decl$2.methods(), c);
            }
            case Decl.DataClass decl$3 -> {
                return functionsNamed(decl$3.methods(), c);
            }
            case Decl.Interface decl$4 -> {
                return functionsNamed(decl$4.methods(), c);
            }
            case Decl.EnumDecl decl$5 -> {
                return functionsNamed(decl$5.methods(), c);
            }
            case null, default -> {
                return List.of();
            }
        }
    }
    /** For spread, account for all static imports. Importing a field can bring in a method of the same name. */
    private List<String> importedOwners(Expr.Call c) {
        return file.imports().stream().filter(i -> (i.kind() == Import.Kind.FN || (c.spread() && i.kind() == Import.Kind.VAL)) &&
                java.util.Objects.equals(i.simpleName(), c.name()) &&
                i.name().contains("."))
                .map(Nulls.nonNull(i -> i.name().substring(0, i.name().lastIndexOf('.')))).toList();
    }
    /** The functions of the file whose class has that name, `Parse` in this package or `util.Parse`. */
    private List<Decl.Function> functionsOfFile(String name, Expr.Call c) {
        final var owner = fileNamed(name);
        if (owner == null) {
            return List.of();
        }
        final var declared = functionsNamed(functionsIn(owner.decls()), c);
        return (Nulls.identical(owner, file) ? declared : declared.stream().filter(f -> !f.isPrivate()).toList());
    }
    private @Nullable SourceFile fileNamed(String name) {
        final var dot = name.lastIndexOf('.');
        final var packageName = (dot < 0 ? file.packageName() : name.substring(0, dot));
        final var className = name.substring(dot + 1);
        final var ownPackage = (packageName == null ? file.packageName() == null : java.util.Objects.equals(packageName, file.packageName()));
        if (ownPackage && className.equals(file.className())) {
            return file;
        }
        for (final var sibling : siblings) {
            final var theirs = sibling.packageName();
            final var same = (packageName == null ? theirs == null : java.util.Objects.equals(packageName, theirs));
            if (same && sibling.className().equals(className)) {
                return sibling;
            }
        }
        return null;
    }
    /** A data class, class or interface of this file or of another file of the package. */
    private @Nullable Decl typeOfBuild(String name) {
        for (final var decl : file.decls()) {
            if (java.util.Objects.equals(decl.name(), name) && isTypeDecl(decl)) {
                return decl;
            }
        }
        for (final var sibling : siblings) {
            final var own = file.packageName();
            final var theirs = sibling.packageName();
            if ((own == null ? theirs == null : java.util.Objects.equals(own, theirs))) {
                for (final var decl : sibling.decls()) {
                    if (java.util.Objects.equals(decl.name(), name) && isTypeDecl(decl)) {
                        return decl;
                    }
                }
            }
        }
        return null;
    }
    /** On a line of its own `attempt` becomes a `try`, so its call and its handler must be statements in Java. */
    private void attemptStatementShape(Expr.Attempt a) {
        attemptBodyShape(a.body());
        final var handler = unparenthesized(a.handler());
        if (!(handler instanceof Expr.Call handler$1) && !(handler instanceof Expr.GenericNew handler$2) && !(handler instanceof Expr.Throw handler$3)) {
            error(a.handler().pos(), ErrorCode.SYNTAX, "`attempt` on a line of its own needs a handler that does something: " +
                    "a call such as `println(e)`, or `throw IllegalStateException(e)`");
        }
    }
    private void attemptBodyShape(Expr body) {
        final var call = unparenthesized(body);
        if (!(call instanceof Expr.Call call$1) && !(call instanceof Expr.GenericNew call$2)) {
            error(body.pos(), ErrorCode.SYNTAX, "`attempt` on a line of its own runs a call: " +
                    "`attempt conn.commit() else e -> ...`; to use a value, keep the result in a `val`");
        }
    }
    /** `attempt send() else e -> continue`: the exit runs in the `catch`, so it leaves what a statement there would. */
    private void attemptExit(Stmt.AttemptExit stmt) {
        attemptBodyShape(stmt.body());
        lambdaDepth = lambdaDepth + 1;
        final var outerAttempt = inAttempt;
        inAttempt = true;
        expr(stmt.body());
        inAttempt = outerAttempt;
        lambdaDepth = lambdaDepth - 1;
        scope = new Scope(scope, false);
        final var errorName = stmt.errorName();
        final var errorPos = stmt.errorNamePos();
        if (errorName != null && errorPos != null) {
            declare(errorPos, errorName, Kind.PARAM, caught(stmt.errorType()));
        }
        statement(stmt.exit());
        pop();
    }
    /** `else e: IOException ->`: the class a handler catches, as a `catch` names it. */
    private @Nullable TypeRef caught(@Nullable TypeRef type) {
        if (type == null) {
            return null;
        }
        if (type.nullable()) {
            error(type.pos(), ErrorCode.SYNTAX, "a caught exception is never null; remove the `?`: `" + type.name() + "`");
        } else if (!type.args().isEmpty()) {
            error(type.pos(), ErrorCode.SYNTAX, "an exception class takes no type arguments; write `" + type.name() + "`");
        }
        return type;
    }
    private String assignmentProblem(String name, Symbol symbol) {
        final var kind = symbol.kind();
        final var init = initOf;
        if (init != null && kind == Kind.PARAM && (init.fields().stream().anyMatch(f -> f.name().equals(name)))) {
            return "an `init` block checks the values `" + init.name() + "` is made with and cannot change them; give the " +
                    "changed value where it is made, as in a function that returns `" +
                    init.name() +
                    "(...)`";
        }
        if (kind == Kind.PARAM) {
            return "cannot assign to the parameter `" + name + "`; copy it into a `var` first: `var current = " + name + "`";
        }
        if (kind == Kind.LOOP_VARIABLE) {
            return "cannot assign to the loop variable `" + name + "`; copy it into a `var` first: `var current = " + name + "`";
        }
        if (kind == Kind.TOP_LEVEL) {
            return topLevelProblem(name);
        }
        if (kind == Kind.FIELD && interfaceValues.contains(name)) {
            return "cannot assign to `" + name + "`, a value of the interface, which each class that implements it gives";
        }
        if (kind == Kind.FIELD) {
            return "cannot assign to the `val` property `" + name + "`; declare it with `var`";
        }
        return "cannot assign to `val` `" + name + "`; declare it with `var`";
    }
    private String topLevelProblem(String name) {
        final var isFunction = file.decls().stream().anyMatch(d -> d instanceof Decl.Function d$1 && d$1.name().equals(name));
        if (isFunction) {
            return "`" + name + "` is a function, not a variable";
        }
        return "cannot assign to the top-level value `" + name + "`; top-level values cannot change";
    }
    /** A `try` in one of the two allowed statement positions. */
    private void statementTry(Expr.Try t) {
        checkTryPlace(t.pos(), "`try`");
        expr(t.inner());
    }
    /** `try` and `mapResult` return from the function, so they need one that returns `Result`. */
    private void checkTryPlace(Pos pos, String what) {
        final var isTry = what.equals("`try`");
        if (conditionalDepth > 0) {
            error(pos, ErrorCode.TRY_IN_EXPRESSION, what + " cannot be used in an `if` that gives a value; " +
                    "write an `if` statement");
        } else if (valueWhenDepth == lambdaDepth) {
            error(pos, ErrorCode.TRY_IN_EXPRESSION, what + " cannot be used in a `when` that gives a value, since it " +
                    "would return from the function in the middle of the `when`; write the `when` as a statement " +
                    "or as `return when ...`");
        } else if (lambdaDepth > 0 && !(isTry && lambdaResult && !inAttempt)) {
            final var message = (isTry && inAttempt ? TRY_IN_ATTEMPT : (isTry ? TRY_IN_LAMBDA :
                    what + " cannot be used in a lambda: it would return from the lambda, not the function"));
            error(pos, ErrorCode.TRY_IN_EXPRESSION, message);
        } else if (safeTailDepth > 0) {
            final var message = (isTry ? TRY_AFTER_SAFE_CALL :
                    what + " after `?.` runs only for a non-null value; move it into a separate `val`");
            error(pos, ErrorCode.TRY_IN_EXPRESSION, message);
        } else if (lambdaDepth > 0) {
            final var lambda = currentLambda;
            if (lambda != null) {
                tryLambdas.add(lambda);
            }
        } else if (returnsNullableResult()) {
            error(pos, ErrorCode.TRY_OUTSIDE_RESULT_FUNCTION, what + " needs a function that returns `Result` without `?`; " +
                    "this one may return null instead");
        } else if (!returnsResult(current)) {
            error(pos, ErrorCode.TRY_OUTSIDE_RESULT_FUNCTION, what + " can only be used in a function that returns `Result`");
        }
    }
    private boolean returnsNullableResult() {
        final var f = current;
        if (f == null) {
            return false;
        }
        final var type = f.returnType();
        return type != null && type.nullable() && isResult(type);
    }
    private void expr(Expr e) {
        switch (e) {
            case Expr.Literal e$1 -> {
                template(e$1);
            }
            case Expr.Name e$2 -> {
                name(e$2);
            }
            case Expr.Member e$3 -> {
                if (e$3.safe()) {
                    warnNeverNull(e$3.target(), "write `.` instead of `?.`");
                }
                expr(e$3.target());
            }
            case Expr.Call e$4 -> {
                call(e$4);
            }
            case Expr.GenericNew e$5 -> {
                genericNew(e$5);
            }
            case Expr.MethodRef e$6 -> {
                expr(e$6.target());
            }
            case Expr.ClassLiteral e$7 -> {
                classLiteral(e$7);
            }
            case Expr.NotNull e$8 -> {
                if (isNull(e$8.target())) {
                    diagnostics.add(AxlDiagnostic.warning(file.path(), e$8.pos().line(), e$8.pos().column(), ErrorCode.UNNEEDED,
                            "`null!!` always fails; throw an exception that says what went wrong instead"));
                }
                warnNeverNull(e$8.target(), "remove `!!`");
                expr(e$8.target());
            }
            case Expr.Unary e$9 -> {
                expr(e$9.operand());
            }
            case Expr.Binary e$10 -> {
                nullComparison(e$10);
                equality(e$10);
                expr(e$10.left());
                expr(e$10.right());
            }
            case Expr.Elvis e$11 -> {
                warnNeverNull(e$11.left(), "remove `?:` and its fallback");
                warnNeverNullValue(e$11);
                expr(e$11.left());
                final var fallback = unparenthesized(e$11.right());
                if (fallback instanceof Expr.Throw fallback$12) {
                    allowedThrows.add(fallback$12);
                }
                expr(e$11.right());
            }
            case Expr.Is e$13 -> {
                expr(e$13.target());
            }
            case Expr.Conditional e$14 -> {
                expr(e$14.condition());
                conditionalThrows(e$14);
                checkBranchTypes(e$14.pos(), "`if`", List.of(e$14.then(), e$14.otherwise()));
                checkAllNull(e$14.pos(), "`if`", List.of(e$14.then(), e$14.otherwise()));
                conditionalDepth = conditionalDepth + 1;
                expr(e$14.then());
                expr(e$14.otherwise());
                conditionalDepth = conditionalDepth - 1;
            }
            case Expr.Throw e$15 -> {
                if (!allowedThrows.contains(e$15)) {
                    error(e$15.pos(), ErrorCode.SYNTAX, "`throw` can stand as a statement, as a branch of an `if` or a `when`, " +
                            "after `?:` or as the handler of an `attempt`, not inside an expression");
                }
                expr(e$15.value());
            }
            case Expr.When e$16 -> {
                whenExpr(e$16);
            }
            case Expr.Paren e$17 -> {
                expr(e$17.inner());
            }
            case Expr.Try e$18 -> {
                checkTryPlace(e$18.pos(), "`try`");
                if (buildsResult(e$18.inner())) {
                    error(e$18.pos(), ErrorCode.TYPE_REQUIRED, "`try` needs the type of these `Ok` and `Err` branches: " +
                            "compute them in a `val` with a type first, such as `val r: Result<Int, String> = ...`");
                }
                expr(e$18.inner());
            }
            case Expr.Attempt e$19 -> {
                attemptExpr(e$19);
            }
            case Expr.Pipe e$20 -> {
                pipeExpr(e$20);
            }
            case Expr.Lambda e$21 -> {
                lambdaExpr(e$21, false);
            }
        }
    }
    private void exprs(List<Expr> list) {
        for (final var item : list) {
            expr(item);
        }
    }
    /**
     * Kotlin's `"Hello, $name"` where `name` is a value here. Other text with a `$` is meant as it is: the formats of
     * JavaPoet and shell text, `"package $L;"`, `"$1"`.
     */
    private void template(Expr.Literal e) {
        if (!e.text().startsWith("\"")) {
            return;
        }
        final var words = TEMPLATE_NAME.matcher(e.text());
        while (words.find()) {
            if (isValue(Nulls.sure(words.group(1)))) {
                diagnostics.add(AxlDiagnostic.warning(file.path(), e.pos().line(), e.pos().column(), ErrorCode.SYNTAX,
                        "Axolotl has no string templates, so `$` stays in the text; join the parts with `+`: `\"value is \" + x`"));
                return;
            }
        }
    }
    /** Whether the name is a local, a parameter, a field or a top-level `val` here. */
    private boolean isValue(String name) {
        final var symbol = scope.lookup(name);
        if (symbol == null || symbol.kind() == Kind.IMPORTED) {
            return false;
        }
        return symbol.kind() != Kind.TOP_LEVEL || (file.decls().stream().anyMatch(d -> d instanceof Decl.Value d$1 && d$1.name().equals(name)));
    }
    private void name(Expr.Name e) {
        if (e.name().equals("super")) {
            error(e.pos(), ErrorCode.SYNTAX, "`super` stands only before a call of a method of the Java class the class " +
                    "extends or of an interface it implements, as in `super.read()`");
            return;
        }
        if (e.name().equals("_")) {
            error(e.pos(), ErrorCode.SYNTAX, "`_` names a lambda parameter that the body does not read, so it has no value; " +
                    "name the parameter to read it: `{ x -> ... x ... }`");
            return;
        }
        final var init = initOf;
        if (init != null && e.name().equals("this")) {
            error(e.pos(), ErrorCode.SYNTAX, "`init` runs before the fields of `" + init.name() + "` are set, so it has no " +
                    "`this` yet; read the values by their names");
        }
        final var symbol = scope.lookup(e.name());
        if (symbol == null) {
            staticNames.add(e);
            return;
        }
        if (symbol.kind() == Kind.MUTABLE_LOCAL) {
            mutableRefs.add(e);
        }
        if (symbol.kind() == Kind.FIELD || symbol.kind() == Kind.MUTABLE_FIELD) {
            fieldNames.add(e);
        }
        if (symbol.kind() != Kind.IMPORTED && symbol.kind() != Kind.MUTABLE_FIELD) {
            stableNames.add(e);
        }
    }
    private void call(Expr.Call e) {
        for (final var argument : e.typeArgs()) {
            writtenType(argument, false);
        }
        final var target = e.target();
        final var init = initOf;
        if (init != null && target == null && ((init.methods().stream().anyMatch(m -> m.name().equals(e.name()))) ||
                (init.fields().stream().anyMatch(f -> java.util.Objects.equals(Decl.witherName(f.name()), e.name()))))) {
            error(e.pos(), ErrorCode.SYNTAX, "`" + e.name() + "` is a method of `" + init.name() + "`, which reads the fields, " +
                    "and `init` runs before they are set; call a function of the file with the values instead");
        }
        if (target != null && e.safe()) {
            warnNeverNull(target, "write `.` instead of `?.`");
        }
        if (target instanceof Expr.Name target$1 && target$1.name().equals("super")) {
            superCall(target$1, e);
        } else if (target != null) {
            expr(target);
        } else if (e.name().equals("super")) {
            error(e.pos(), ErrorCode.SYNTAX, "the Java class a class extends gets its arguments after the colon, as in " +
                    "`class Worker : Thread(\"w\")`; `super(...)` cannot be called");
        } else if (localLookup(e.name()) != null && !functionExists(e.name())) {
            error(e.pos(), ErrorCode.JAVAC, "`" + e.name() + "` is a value, not a function; " +
                    "call its method, such as `" +
                    e.name() +
                    ".apply(...)` or `" +
                    e.name() +
                    ".get()`");
        }
        final var safeTail = e.safe() || (target != null && hasSafeStep(target));
        if (safeTail) {
            safeTailDepth = safeTailDepth + 1;
        }
        typeLambdaArguments(e);
        exprs(e.args());
        if (safeTail) {
            safeTailDepth = safeTailDepth - 1;
        }
        if (e.spread()) {
            spreadArgument(e);
        } else {
            varargValue(e);
        }
        if (target == null && e.args().isEmpty()) {
            entityConstructor(e);
        }
        checkLabels(e);
    }
    /**
     * The lambda arguments of a call, told by the function, method or constructor of the build that it runs: the types of
     * their parameters, and whether they give a `Result`. The type arguments of the value the method is called on put
     * the types of its type parameters in, those of the other arguments the function's own.
     */
    private void typeLambdaArguments(Expr.Call c) {
        if (c.args().stream().noneMatch(a -> unparenthesized(a) instanceof Expr.Lambda)) {
            return;
        }
        final var build = callees(c);
        typeLambdaArguments(c.args(), build);
        if (build.isEmpty() && !c.typeArgs().isEmpty()) {
            writtenJavaLambdaResults(c);
        }
    }
    /** A written Java method variable can identify a Result-returning callback before javac runs. */
    private void writtenJavaLambdaResults(Expr.Call c) {
        final var target = (c.target() == null ? null : unparenthesized(Nulls.sure(c.target())));
        final var symbol = (target instanceof Expr.Name target$1 ? scope.lookup(target$1.name()) : null);
        final var told = Nulls.or(Nulls.map(symbol, $n1 -> $n1.type()), () -> ((symbol == null ? null : inferred.get(symbol.pos()))));
        final var localOwner = (symbol == null ? null : callbackOwners.get(symbol.pos()));
        final var owner = (told != null ? Nulls.box(told.name()) : Nulls.box((localOwner != null ? Nulls.box(localOwner) : Nulls.box((target instanceof Expr.Call target$2 ? resultClass(target$2) :
                Nulls.box((target instanceof Expr.GenericNew target$3 ? target$3.type() : Nulls.box((target == null ? null : libraryClass(target))))))))));
        final var library = (owner == null ? null : Libraries.classNamed(file, classes, owner));
        if (library == null) {
            return;
        }
        var i = 0;
        while (i < c.args().size()) {
            final var lambda = unparenthesized(c.args().get(i));
            if (lambda instanceof Expr.Lambda lambda$4) {
                final var count = (!lambda$4.arrow() && localLookup("it") == null && mentionsIt(lambda$4.body()) ? 1 : lambda$4.params().size());
                final var positions = classes.lambdaResultTypeParameters(library.name(), c.name(), c.args().size(), i, count, c.typeArgs().size());
                if (!positions.isEmpty() && (Nulls.stream(positions).allMatch(p -> p >= 0 && p < c.typeArgs().size() && isPlainResult(c.typeArgs().get(p))))) {
                    resultLambdas.add(lambda$4);
                }
            }
            i += 1;
        }
    }
    private void typeLambdaArguments(List<Expr> args, List<Callee> callees) {
        if (callees.isEmpty()) {
            return;
        }
        final var unified = callees.stream().map(Nulls.asGiven(k -> unify(k, args))).toList();
        var i = 0;
        while (i < args.size()) {
            final var lambda = unparenthesized(args.get(i));
            if (lambda instanceof Expr.Lambda lambda$1) {
                final var index = i;
                if (callees.stream().allMatch(k -> givesResultAt(k, index))) {
                    resultLambdas.add(lambda$1);
                }
                final var parameters = callees.stream().map(Nulls.asGiven(k -> lambdaParametersOf(k, index, unified.get(callees.indexOf(k))))).toList();
                final var first = parameters.getFirst();
                if (first != null && (Nulls.stream(parameters).allMatch(p -> p != null && sameTypes(p, first)))) {
                    typeLambda(lambda$1, first);
                }
            }
            i += 1;
        }
    }
    private boolean givesResultAt(Callee k, int index) {
        final var type = functionTypeOf(k, index);
        return type != null && lambdaGivesResult(substituted(type, k.bindings()), k.file());
    }
    private @Nullable TypeRef functionTypeOf(Callee k, int index) {
        final var written = (index < k.params().size() && !(k.vararg() && index == k.params().size() - 1) ? k.params().get(index).type() : null);
        return (written == null || k.typeParams().contains(written.name()) ? null : written);
    }
    /** The parameter types of the lambda that goes to the parameter at that index, null where they are not known. */
    private @Nullable List<@Nullable TypeRef> lambdaParametersOf(Callee k, int index, Map<String, TypeRef> bound) {
        final var written = functionTypeOf(k, index);
        if (written == null) {
            return null;
        }
        final var free = new HashSet<String>(k.typeParams());
        free.removeAll(bound.keySet());
        return lambdaParameterTypes(substituted(written, bound), k.file(), free);
    }
    /** Remembers the types for a lambda whose parameters are not written; the checker of lambdas drops what does not fit. */
    private void typeLambda(Expr.Lambda lambda, List<@Nullable TypeRef> types) {
        if (lambda.params().isEmpty() || lambda.params().size() == types.size()) {
            var i = 0;
            final var shown = new ArrayList<@Nullable TypeRef>();
            while (i < types.size()) {
                final var written = i < lambda.params().size() && lambda.params().get(i).type() != null;
                shown.add((written ? null : types.get(i)));
                i += 1;
            }
            if (shown.stream().anyMatch(t -> t != null)) {
                lambdaTypes.put(lambda, shown);
            }
        }
    }
    /** The type arguments that the callee's type parameters have by the values of the call that are not lambdas. */
    private Map<String, TypeRef> unify(Callee k, List<Expr> args) {
        final var bound = new HashMap<String, TypeRef>(k.bindings());
        if (k.typeParams().isEmpty() || k.vararg()) {
            return bound;
        }
        final var inference = new TypeInference(file, knownTypes(true), siblings);
        inference.creations = classes;
        var i = 0;
        while (i < args.size() && i < k.params().size()) {
            final var param = k.params().get(i).type();
            final var arg = unparenthesized(args.get(i));
            if (param != null && !(arg instanceof Expr.Lambda arg$1)) {
                final var told = inference.of(arg);
                if (told != null) {
                    bind(param, told, k.typeParams(), bound);
                }
            }
            i += 1;
        }
        return bound;
    }
    private void bind(TypeRef param, TypeRef arg, List<String> free, Map<String, TypeRef> into) {
        if (param.args().isEmpty() && free.contains(param.name())) {
            if (!into.containsKey(param.name()) && !arg.name().equals(TypeRef.ANY)) {
                into.put(param.name(), new TypeRef(arg.pos(), arg.name(), arg.args(), arg.nullable() || param.nullable(), arg.annotations()));
            }
            return;
        }
        if (param.name().equals(arg.name()) && param.args().size() == arg.args().size()) {
            var i = 0;
            while (i < param.args().size()) {
                bind(param.args().get(i), arg.args().get(i), free, into);
                i += 1;
            }
        }
    }
    /** The type with the type parameters that have a type argument replaced by it. */
    private TypeRef substituted(TypeRef type, Map<String, TypeRef> bound) {
        final var argument = (type.args().isEmpty() ? bound.get(type.name()) : null);
        if (argument != null) {
            return new TypeRef(type.pos(), argument.name(), argument.args(), argument.nullable() || type.nullable(), type.annotations());
        }
        return new TypeRef(type.pos(), type.name(), type.args().stream().map(Nulls.nonNull(a -> substituted(a, bound))).toList(), type.nullable(), type.annotations());
    }
    private boolean mentions(TypeRef type, Set<String> names) {
        return names.contains(type.name()) || type.name().equals(TypeRef.ANY) || (type.args().stream().anyMatch(a -> mentions(a, names)));
    }
    private boolean sameTypes(List<@Nullable TypeRef> a, List<@Nullable TypeRef> b) {
        if (a.size() != b.size()) {
            return false;
        }
        var i = 0;
        while (i < a.size()) {
            final var left = a.get(i);
            final var right = b.get(i);
            if ((left == null) != (right == null) || (left != null && right != null && !sameType(left, right))) {
                return false;
            }
            i += 1;
        }
        return true;
    }
    private boolean sameType(TypeRef a, TypeRef b) {
        return sameType(a, file, b, file);
    }
    /** Different files can import different classes as Date, even inside {@code List<Date>}. */
    private boolean sameType(TypeRef a, SourceFile aFile, TypeRef b, SourceFile bFile) {
        if (a.nullable() != b.nullable() || a.args().size() != b.args().size()) {
            return false;
        }
        if (Nulls.identical(aFile, bFile) || PRIMITIVE_ELEMENTS.contains(a.name()) || PRIMITIVE_ELEMENTS.contains(b.name())) {
            if (!a.name().equals(b.name())) {
                return false;
            }
        } else {
            if (a.name().equals(TypeRef.ANY) || b.name().equals(TypeRef.ANY)) {
                return false;
            }
            final var name = className(aFile, a.name());
            if (name == null || !java.util.Objects.equals(name, className(bFile, b.name()))) {
                return false;
            }
        }
        var i = 0;
        while (i < a.args().size()) {
            if (!sameType(a.args().get(i), aFile, b.args().get(i), bFile)) {
                return false;
            }
            i += 1;
        }
        return true;
    }
    /**
     * The types a lambda gets for its parameters from the function type it stands for: the type arguments of a Java
     * `Predicate`, `Function` and the like, the parameters of the one method without a body of an interface of the build.
     * A parameter whose type has a type parameter that is not known, or `*`, is null; null altogether for any other type.
     */
    private @Nullable List<@Nullable TypeRef> lambdaParameterTypes(TypeRef type, SourceFile from, Set<String> unknown) {
        final var positions = PARAMETER_ARGUMENTS.get(type.name().substring(type.name().lastIndexOf('.') + 1));
        if (positions == null) {
            return interfaceParameters(type, from, unknown);
        }
        final var result = new ArrayList<@Nullable TypeRef>();
        for (final var position : positions) {
            if (position >= type.args().size()) {
                return null;
            }
            result.add(known(type.args().get(position), unknown));
        }
        return result;
    }
    /** The parameters of the one method without a body of an interface of the build, with its type arguments put in. */
    private @Nullable List<@Nullable TypeRef> interfaceParameters(TypeRef type, SourceFile from, Set<String> unknown) {
        final var decl = Nulls.map(Implementations.typeNamed(from, siblings, type.name()), $n1 -> $n1.decl());
        if (!(decl instanceof Decl.Interface decl$1) || !decl$1.members().isEmpty()) {
            return null;
        }
        final var required = decl$1.methods().stream().filter(m -> m.exprBody() == null && m.body() == null).toList();
        if (required.size() != 1 || required.getFirst().vararg()) {
            return null;
        }
        final var names = decl$1.typeParams().stream().map(Nulls.asGiven(p -> p.name())).toList();
        final var bound = new HashMap<String, TypeRef>();
        final var open = new HashSet<String>(unknown);
        var i = 0;
        while (i < names.size()) {
            if (i < type.args().size()) {
                bound.put(names.get(i), type.args().get(i));
            } else {
                open.add(names.get(i));
            }
            i += 1;
        }
        final var result = new ArrayList<@Nullable TypeRef>();
        for (final var param : required.getFirst().params()) {
            final var written = param.type();
            result.add((written == null ? null : known(substituted(written, bound), open)));
        }
        return result;
    }
    private @Nullable TypeRef known(TypeRef type, Set<String> unknown) {
        return (mentions(type, unknown) ? null : type);
    }
    /** The lambda that stands for a value of that type gets its parameters' types and its kind of result from it. */
    private void expectLambda(Expr value, @Nullable TypeRef type, SourceFile from) {
        final var lambda = unparenthesized(value);
        if (!(lambda instanceof Expr.Lambda lambda$1) || type == null) {
            return;
        }
        if (lambdaGivesResult(type, from)) {
            resultLambdas.add(lambda$1);
        }
        final var unknown = new HashSet<String>(enclosingTypeParams);
        final var f = current;
        if (f != null) {
            unknown.addAll(f.typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList());
        }
        final var parameters = lambdaParameterTypes(type, from, unknown);
        if (parameters != null) {
            typeLambda(lambda$1, parameters);
        }
    }
    /**
     * Whether the one method that a lambda of this type implements gives a `Result`: the result of a Java `Function`, `Supplier`
     * and the like, or of the one method without a body of an interface of the build, with its type arguments put in.
     */
    private boolean lambdaGivesResult(TypeRef type, SourceFile from) {
        final var simple = type.name().substring(type.name().lastIndexOf('.') + 1);
        final var position = RESULT_ARGUMENT.get(simple);
        if (position != null) {
            return position < type.args().size() && isPlainResult(type.args().get(position));
        }
        final var decl = Nulls.map(Implementations.typeNamed(from, siblings, type.name()), $n1 -> $n1.decl());
        if (!(decl instanceof Decl.Interface decl$1)) {
            return false;
        }
        final var required = decl$1.methods().stream().filter(m -> m.exprBody() == null && m.body() == null).toList();
        final var result = (required.size() == 1 ? required.getFirst().returnType() : null);
        if (result == null) {
            return false;
        }
        if (isPlainResult(result)) {
            return true;
        }
        final var names = decl$1.typeParams().stream().map(Nulls.asGiven(p -> p.name())).toList();
        final var at = names.indexOf(result.name());
        return at >= 0 && at < type.args().size() && !result.nullable() && isPlainResult(type.args().get(at));
    }
    private boolean isPlainResult(TypeRef type) {
        return isResult(type) && !type.nullable();
    }
    /**
     * `Order(id = "1", customer = c)`: each label names the parameter its value goes to, in the order of the parameters.
     * What the call runs must be known here: a function, constructor or method declared in an `.axl` file of the build;
     * the parameters of a Java method or constructor are no names that Axolotl code relies on.
     */
    private void checkLabels(Expr.Call c) {
        final var labels = c.labels();
        final var first = Nulls.first(Nulls.nonNulls(labels.stream().filter(l -> l != null)).iterator());
        if (first == null) {
            return;
        }
        final var target = c.target();
        if (c.name().equals("copy") && target instanceof Expr.Name target$1 && labeledCopy(c, target$1)) {
            return;
        }
        final var build = callees(c);
        if (!build.isEmpty()) {
            compareLabels(c, labels, build.stream().map(Nulls.nonNull(k -> new LabelTarget(Nulls.stream(k.params()).map(Nulls.nonNull(p -> p.name())).toList(), k.vararg()))).toList());
            return;
        }
        if (knownToBuild(c)) {
            return;
        }
        if (callsJava(c)) {
            error(first.pos(), ErrorCode.SYNTAX, "labels are for Axolotl declarations only, and `" + c.name().substring(c.name().lastIndexOf('.') + 1) +
                    "` is a Java " +
                    ((isConstructorCall(c) ? "constructor" : "method")) +
                    "; leave out `" +
                    first.name() +
                    " =`");
            return;
        }
        if (c.target() == null && (c.name().equals("Ok") || c.name().equals("Err"))) {
            error(first.pos(), ErrorCode.SYNTAX, "labels are for Axolotl declarations only, and `" + c.name() + "` takes its " +
                    ((c.name().equals("Ok") ? "value" : "error")) +
                    " without one; leave out `" +
                    first.name() +
                    " =`");
            return;
        }
        error(first.pos(), ErrorCode.SYNTAX, "which function `" + c.name() + "(...)` calls is not known here, so its labels " +
                "cannot be checked; give the value it is called on a type, or leave out the labels");
    }
    /** The labels of {@code Box<String>(value = x)}, as those of the call of a constructor. */
    private void newLabels(Expr.GenericNew e) {
        checkLabels(new Expr.Call(e.pos(), null, e.type(), e.args(), false, false, e.labels(), List.of()));
    }
    /** Reject labels that match no candidate now. Leave disagreements between overloads to javac. */
    private void compareLabels(Expr.Call call, List<Expr.@Nullable Label> labels, List<LabelTarget> targets) {
        final var name = call.name();
        if (targets.stream().anyMatch(t -> labelProblem(labels, t) < 0)) {
            final var receiver = call.target();
            final var inherited = (receiver == null ? !isConstructorCall(call) && !currentSupertypes.isEmpty() :
                    (receiver instanceof Expr.Name receiver$1 ? valueTypeOfBuild(receiver$1) != null : receiver instanceof Expr.Call receiver$2));
            if (inherited || (targets.size() > 1 && (targets.stream().anyMatch(t -> labelProblem(labels, t) >= 0)))) {
                for (final var label : labels) {
                    if (label != null) {
                        overloadLabels.add(label);
                    }
                }
            }
            return;
        }
        final var target = targets.getFirst();
        final var i = labelProblem(labels, target);
        final var label = java.util.Objects.requireNonNull(labels.get(i));
        final var names = target.names();
        final var last = names.size() - 1;
        final var shown = name.substring(name.lastIndexOf('.') + 1);
        final var message = (target.vararg() && i > last ? "only the first value of the `vararg` parameter `" + names.get(last) +
                "` takes its label; leave out `" +
                label.name() +
                " =` here" :
                (i > last ? "`" + shown + "` takes " + names.size() + " values, so this one has no parameter to name" :
                (names.contains(label.name()) ? "the value here goes to `" + names.get(i) + "`, not to `" + label.name() +
                "`: the arguments of `" +
                shown +
                "` keep the order of its parameters, where `" +
                label.name() +
                "` comes " +
                ((names.indexOf(label.name()) < i ? "before" : "after")) +
                " `" +
                names.get(i) +
                "`" :
                "`" + shown + "` has no parameter `" + label.name() + "`; the value here goes to `" + names.get(i) + "`")));
        error(label.pos(), ErrorCode.SYNTAX, message);
    }
    /** Kotlin's `p.copy(room = next)` on a data class, whose withers change one field each: `p.withRoom(next)`. */
    private boolean labeledCopy(Expr.Call c, Expr.Name target) {
        if (!(valueTypeOfBuild(target) instanceof Decl.DataClass)) {
            return false;
        }
        final var withers = new StringBuilder(target.name());
        for (final var label : c.labels()) {
            if (label != null) {
                withers.append(".").append(Decl.witherName(label.name())).append("(...)");
            }
        }
        error(c.pos(), ErrorCode.SYNTAX, "a data class has no `copy`, but each of its fields has a method that returns a copy " +
                "with that field changed: `" +
                withers +
                "`");
        return true;
    }
    /** The data class, class or interface of the build that a name's value is a value of, as its type or creation tells. */
    private @Nullable Decl valueTypeOfBuild(Expr.Name name) {
        final var symbol = scope.lookup(name.name());
        if (symbol == null) {
            return null;
        }
        final var written = symbol.type();
        final var typeName = (written != null ? written.name() : createdTypes.get(symbol.pos()));
        return (typeName == null ? null : typeOfBuild(typeName));
    }
    /** Whether a call runs a function, a constructor or a method of a value of the build, whatever the number of its values. */
    private boolean knownToBuild(Expr.Call c) {
        final var target = c.target();
        if (target == null) {
            return functionExists(c.name()) || Implementations.typeNamed(file, siblings, c.name()) != null;
        }
        final var created = (c.safe() || !Character.isUpperCase(c.name().charAt(0)) ? null : writtenPath(target));
        if (created != null && Implementations.typeNamed(file, siblings, created + "." + c.name()) != null) {
            return true;
        }
        return target instanceof Expr.Name target$1 && valueTypeOfBuild(target$1) != null;
    }
    /** Whether the class the code tells a call runs a method or constructor of, the class created or the class or written type of the receiver, is Java. */
    private boolean callsJava(Expr.Call c) {
        final var target = c.target();
        final var typeName = (isConstructorCall(c) ? c.name() : Nulls.box((target == null ? null : (target instanceof Expr.Call target$1 ? resultClass(target$1) : libraryClass(target)))));
        return typeName != null && Libraries.classNamed(file, classes, typeName) != null;
    }
    private boolean isConstructorCall(Expr.Call c) {
        return c.target() == null && Character.isUpperCase(c.name().substring(c.name().lastIndexOf('.') + 1).charAt(0));
    }
    /** The constructor without parameters that an entity gets is JPA's, which sets the fields after it; Axolotl code passes them. */
    private void entityConstructor(Expr.Call c) {
        if (!Character.isUpperCase(c.name().charAt(0)) || functionExists(c.name())) {
            return;
        }
        final var found = Implementations.typeNamed(file, siblings, c.name());
        final var type = Nulls.map(found, $n1 -> $n1.decl());
        if (found != null && type instanceof Decl.ClassDecl type$1 && !type$1.parameters().isEmpty() && callees(c).isEmpty() &&
                Frameworks.isEntity(found.file(), type$1, classes)) {
            final var names = type$1.parameters().stream().map(Nulls.asGiven(p -> p.name())).toList();
            error(c.pos(), ErrorCode.SYNTAX, "the constructor of `" + c.name() + "` without arguments is for JPA, which sets the " +
                    "fields after it; pass their values: `" +
                    c.name() +
                    "(" +
                    String.join(", ", names) +
                    ")`");
        }
    }
    /**
     * `f(a, *rest)`: the elements of the list are the values of the `vararg` parameter of a function or constructor of the
     * build, or of the varargs parameter of a Java method, whose array the generated code makes from the list.
     */
    private void spreadArgument(Expr.Call c) {
        final var list = c.args().getLast();
        final var declared = c.target() != null || c.safe() || (currentMethods.stream().anyMatch(f -> f.name().equals(c.name()))) ||
                (functionsIn(file.decls()).stream().anyMatch(f -> f.name().equals(c.name())));
        final List<Decl.Function> inherited = (declared || currentSupertypes.isEmpty() ? List.of() :
                Implementations.overridable(file, siblings, currentSupertypes).methods().stream()
                .filter(m -> m.method().name().equals(c.name())).map(Nulls.nonNull(m -> m.method())).toList());
        final var local = declared || !inherited.isEmpty();
        final var build = (inherited.isEmpty() ? callees(c) : functionCallees(c, functionsNamed(inherited, c)));
        final List<JavaClasses.Signature> library = (local && !build.isEmpty() ? List.of() : librarySignatures(c));
        final List<Callee> callees = (local || library.isEmpty() ? build : List.of());
        final var available = new ArrayList<JavaClasses.Signature>(library);
        var incomplete = false;
        if (!local && library.isEmpty()) {
            for (final var owner : importedOwners(c)) {
                if (fileNamed(owner) != null) {
                    continue;
                }
                final var methods = classes.importedSignatures(owner, c.name(), Nulls.<String>or(file.packageName(), () -> ""));
                if (methods.isEmpty()) {
                    incomplete = true;
                }
                available.addAll(methods);
            }
        }
        final var signatures = available.stream().filter(s -> s.parameters().size() == c.args().size() || (s.varargs() && c.args().size() >= s.parameters().size() - 1)).toList();
        final var index = c.args().size() - 1;
        final var matching = callees.stream().filter(k -> k.vararg() && k.params().size() - 1 == index).toList();
        final var visible = matching.stream().filter(k -> !k.isPrivate() || k.file().equals(file)).toList();
        final var fitting = (visible.isEmpty() ? matching : visible);
        final var javaFitting = signatures.stream().filter(s -> s.varargs() && s.parameters().size() - 1 == index).toList();
        final var uncertain = index > 0 && !fitting.isEmpty() && (incomplete ||
                (signatures.stream().anyMatch(s -> !s.varargs() && acceptsArray(s.parameters().getLast()))));
        final var preferred = (!uncertain && fitting.size() + javaFitting.size() > 1 ? spreadElement(c, fitting, javaFitting) : null);
        final var selected = (preferred == null && fitting.size() > 1 && (uncertain || !javaFitting.isEmpty()) &&
                (index == 0 || (Nulls.stream(fitting).allMatch(k -> Nulls.identical(k.file(), fitting.getFirst().file())))) ?
                spreadElement(c, fitting, List.of()) :
                Nulls.box(preferred));
        if (!fitting.isEmpty()) {
            final var callee = fitting.getFirst();
            final var element = Decl.elementType(callee.params().getLast());
            spreads.put(list, (selected != null ? JAVA_PRIMITIVES.getOrDefault(selected, selected) :
                    (!element.nullable() && PRIMITIVE_ELEMENTS.contains(element.name()) ? element.name() :
                    (!element.args().isEmpty() || callee.typeParams().contains(element.name()) ? "" :
                    witness(className(callee.file(), element.name()))))));
        } else if (!javaFitting.isEmpty()) {
            final var array = javaFitting.getFirst().parameters().getLast();
            final var name = Nulls.or(selected, () -> array.substring(0, array.length() - 2));
            final var element = JAVA_PRIMITIVES.getOrDefault(name, "");
            if (element.isEmpty() || PRIMITIVE_ELEMENTS.contains(element)) {
                spreads.put(list, (element.isEmpty() ? witness(name) : element));
            } else {
                error(list.pos(), ErrorCode.SYNTAX, "`" + c.name() + "` takes `" + name + "...`, which no list " +
                        "becomes; pass the values one by one");
            }
        } else if ((callees.stream().anyMatch(k -> k.vararg())) || (signatures.stream().anyMatch(s -> s.varargs()))) {
            error(list.pos(), ErrorCode.SYNTAX, "the list after `*` gives all the values of the `vararg` parameter, so it comes " +
                    "right after one value for each parameter before that one");
        } else if (!callees.isEmpty() || !signatures.isEmpty()) {
            error(list.pos(), ErrorCode.SYNTAX, "`" + c.name() + "` has no `vararg` parameter for the elements of the list after " +
                    "`*`; pass the list itself");
        } else {
            error(list.pos(), ErrorCode.SYNTAX, "`*` passes the elements of a list to a `vararg` parameter, and which method `" +
                    c.name() +
                    "(...)` calls is not known here; give the value it is called on a type");
        }
    }
    /** An array can also be passed as one object, including to an unbounded type variable. */
    private boolean acceptsArray(String name) {
        return name.endsWith("[]") || name.equals("java.lang.Object") || name.equals("java.lang.Cloneable") ||
                name.equals("java.io.Serializable") ||
                (!name.contains(".") && !JAVA_PRIMITIVES.containsKey(name));
    }
    /** Compare the declared prefixes before erasure. Different files may import different types by the same name. */
    private @Nullable String spreadElement(Expr.Call c, List<Callee> fitting, List<JavaClasses.Signature> javaFitting) {
        final var element = spreadListElement(c.args().getLast());
        if (element == null) {
            return null;
        }
        final var choices = new ArrayList<SpreadOverload>();
        for (final var k : fitting) {
            final var first = fitting.getFirst();
            final var param = Decl.elementType(k.params().getLast());
            if (!k.typeParams().isEmpty() || !param.args().isEmpty()) {
                return null;
            }
            final var name = (!param.nullable() && PRIMITIVE_ELEMENTS.contains(param.name()) ? Nulls.box(param.name().toLowerCase(Locale.ROOT)) :
                    className(k.file(), BOXES.getOrDefault(param.name(), param.name())));
            if (name == null || !simpleSpreadType(name)) {
                return null;
            }
            final var fixed = new ArrayList<String>();
            var i = 0;
            while (i < k.params().size() - 1) {
                final var t = k.params().get(i).type();
                final var original = first.params().get(i).type();
                if (t != null && PRIMITIVE_ELEMENTS.contains(t.name())) {
                    if (!Nulls.identical(k.file(), first.file()) && (original == null || !PRIMITIVE_ELEMENTS.contains(original.name()))) {
                        return null;
                    }
                    fixed.add((!t.nullable() ? t.name().toLowerCase(Locale.ROOT) :
                            (java.util.Objects.equals(t.name(), "Int") ? "java.lang.Integer" : "java.lang." + t.name())));
                } else if (t != null && original != null && sameType(t, k.file(), original, first.file())) {
                    if (javaFitting.isEmpty()) {
                        fixed.add(original.name());
                    } else {
                        final var canonical = className(first.file(), original.name());
                        if (!original.args().isEmpty() || canonical == null || !simpleSpreadType(canonical)) {
                            return null;
                        }
                        fixed.add(canonical);
                    }
                } else {
                    return null;
                }
                i += 1;
            }
            if (!element.nullable() || param.nullable()) {
                choices.add(new SpreadOverload(fixed, name));
            }
        }
        final var nullable = (element.nullable() && !javaFitting.isEmpty() ? spreadOverload(c, element, choices) : null);
        for (final var s : javaFitting) {
            final var fixed = s.parameters().subList(0, s.parameters().size() - 1);
            final var values = s.parameters().getLast();
            final var name = values.substring(0, values.length() - 2);
            if (!simpleSpreadType(name) || (Nulls.stream(fixed).anyMatch(p -> !simpleSpreadType(p)))) {
                return null;
            }
            choices.add(new SpreadOverload(fixed, name));
        }
        if (nullable != null && (choices.stream().allMatch(k -> k.fixed().equals(choices.getFirst().fixed())))) {
            return nullable;
        }
        return spreadOverload(c, element, choices);
    }
    /**
     * For (float, Object...) and (int, String...), an int and a list of strings fit the latter more
     * closely on both counts. A long, however, needs the former and its writable Object[].
     */
    private @Nullable String spreadOverload(Expr.Call c, TypeRef element, List<SpreadOverload> choices) {
        if (choices.isEmpty()) {
            return null;
        }
        final var fixed = choices.getFirst().fixed();
        if (choices.stream().allMatch(k -> fixed.equals(k.fixed()))) {
            return preferredSpreadElement(element, choices.stream().map(Nulls.nonNull(k -> k.element())).distinct().toList());
        }
        if (element.nullable() || (choices.stream().anyMatch(k -> JAVA_PRIMITIVES.containsKey(k.element())))) {
            return null;
        }
        final var boxed = className(file, BOXES.getOrDefault(element.name(), element.name()));
        if (boxed == null || classes.shape(boxed) == null) {
            return null;
        }
        var candidates = choices.stream().filter(k -> Implementations.javaSubtype(classes, boxed, k.element())).toList();
        var i = 0;
        while (i < fixed.size()) {
            final var index = i;
            if (choices.stream().anyMatch(k -> !k.fixed().get(index).equals(fixed.get(index)))) {
                final var arg = unparenthesized(c.args().get(index));
                final var rank = spreadNumber(arg);
                if (rank < 0) {
                    return null;
                }
                final var allowBox = fixed.size() == 1 && !(arg instanceof Expr.Name arg$1);
                if (choices.stream().anyMatch(k -> {
                    final var target = k.fixed().get(index);
                    return !SPREAD_NUMBERS.contains(target) && !(allowBox && SPREAD_BOXES.contains(target));
                })) {
                    return null;
                }
                candidates = candidates.stream().filter(k -> SPREAD_NUMBERS.indexOf(k.fixed().get(index)) >= rank).toList();
            }
            i += 1;
        }
        final var preferred = preferredSpreadElement(element, candidates.stream().map(Nulls.nonNull(k -> k.element())).distinct().toList());
        if (preferred == null) {
            return null;
        }
        for (final var k : candidates) {
            if (k.element().equals(preferred) && (candidates.stream().allMatch(other -> noWider(k.fixed(), other.fixed())))) {
                return preferred;
            }
        }
        return null;
    }
    private boolean noWider(List<String> left, List<String> right) {
        var i = 0;
        while (i < left.size()) {
            if (SPREAD_NUMBERS.indexOf(left.get(i)) > SPREAD_NUMBERS.indexOf(right.get(i))) {
                return false;
            }
            i += 1;
        }
        return true;
    }
    private int spreadNumber(Expr e) {
        final var type = (e instanceof Expr.Name e$1 ? Nulls.map(scope.lookup(e$1.name()), $n1 -> $n1.type()) :
                Nulls.box((e instanceof Expr.Literal e$2 || (e instanceof Expr.Unary e$3 && e$3.op().equals("-") && unparenthesized(e$3.operand()) instanceof Expr.Literal) ?
                TypeInference.typeOf(file, e) :
                null)));
        return (type == null || type.nullable() || !PRIMITIVE_ELEMENTS.contains(type.name()) ? Integer.valueOf(-1) :
                SPREAD_NUMBERS.indexOf(type.name().toLowerCase(Locale.ROOT)));
    }
    private @Nullable TypeRef spreadListElement(Expr list) {
        final var type = inferredType(unparenthesized(list));
        if (type == null || type.args().size() != 1) {
            return null;
        }
        final var simple = type.name().substring(type.name().lastIndexOf('.') + 1);
        if (!COLLECTION_TYPES.contains(simple)) {
            return null;
        }
        final var owner = className(file, type.name());
        if (owner != null && !java.util.Objects.equals(owner, "java.util." + simple)) {
            return null;
        }
        final var element = type.args().getFirst();
        final var f = current;
        if (enclosingTypeParams.contains(element.name()) || (f != null && (f.typeParams().stream().anyMatch(p -> p.name().equals(element.name()))))) {
            return null;
        }
        return element;
    }
    /**
     * When overloads differ only in their varargs, use the list's element type, even for an empty list.
     * Make the array of the selected parameter's type. A method taking {@code CharSequence...} can store
     * a StringBuilder even when given only strings.
     */
    private @Nullable String preferredSpreadElement(TypeRef element, List<String> names) {
        if (!element.nullable() && PRIMITIVE_ELEMENTS.contains(element.name())) {
            for (final var name : names) {
                if (element.name().equals(JAVA_PRIMITIVES.get(name))) {
                    return name;
                }
            }
        }
        final var boxed = className(file, BOXES.getOrDefault(element.name(), element.name()));
        if (boxed == null) {
            return null;
        }
        if (names.contains(boxed)) {
            return boxed;
        }
        final var source = spreadSourceClass(element, boxed);
        if (source == null) {
            return null;
        }
        final var refs = names.stream().filter(n -> !JAVA_PRIMITIVES.containsKey(n)).toList();
        final var applicable = refs.stream().filter(n -> Implementations.javaSubtype(classes, source, n)).toList();
        final var best = applicable.stream().filter(n -> applicable.stream().allMatch(other -> Implementations.javaSubtype(classes, n, other))).toList();
        return (best.size() == 1 ? best.getFirst() : null);
    }
    private boolean simpleSpreadType(String name) {
        return JAVA_PRIMITIVES.containsKey(name) || (!name.endsWith("[]") && !witness(name).isEmpty());
    }
    /** For an enum with no additional interfaces, all its Java supertypes come from Enum. */
    private @Nullable String spreadSourceClass(TypeRef element, String boxed) {
        if (classes.shape(boxed) != null) {
            return boxed;
        }
        final var decl = Nulls.map(Implementations.typeOrEnumNamed(file, siblings, element.name()), $n1 -> $n1.decl());
        return (decl instanceof Decl.EnumDecl decl$1 && decl$1.supertypes().isEmpty() ? "java.lang.Enum" : null);
    }
    /** The qualified name of the class a file means by a name: a type of the build, or a class of the classpath. */
    private @Nullable String className(SourceFile declaring, String name) {
        final var found = Nulls.or(Implementations.typeOrEnumNamed(declaring, siblings, name),
                () -> ((Nulls.identical(declaring, file) ? null : Implementations.typeOrEnumNamed(declaring, List.of(file), name))));
        if (found == null) {
            return Nulls.map(Libraries.classNamed(declaring, classes, name), $n1 -> $n1.name());
        }
        if (!Nulls.identical(found.file(), declaring) && found.decl().isPrivate()) {
            return null;
        }
        return Implementations.javaName(found.file(), found.decl());
    }
    /**
     * The class Java creates the array of a list after {@code *} of, written out for a class without type parameters: inferred
     * from the list, {@code List<Circle>} would give a {@code Circle[]} where the method takes {@code Shape...}, which Java takes as one value.
     */
    private String witness(@Nullable String className) {
        final var shape = (className == null || !className.contains(".") ? null : classes.shape(className));
        return (className != null && className.contains(".") && (shape == null || shape.typeParameters().isEmpty()) ? className : "");
    }
    /**
     * The methods of a Java class that `Type.f(...)`, `java.nio.file.Paths.get(...)`, `value.f(...)` or `make().f(...)` may
     * call, where the code tells the class.
     */
    private List<JavaClasses.Signature> librarySignatures(Expr.Call c) {
        final var target = c.target();
        final var own = !c.safe() && (target == null || (target instanceof Expr.Name target$1 && target$1.name().equals("this")));
        final var typeName = (target == null || c.safe() ? null : (target instanceof Expr.Call target$2 ? resultClass(target$2) : libraryClass(target)));
        final var library = (typeName == null ? null : Libraries.classNamed(file, classes, typeName));
        return (own ? inheritedSignatures(currentSupertypes, c.name(), new HashSet<String>()) :
                (library == null ? List.of() : classes.signatures(library.name(), c.name(), classReceiver(target) != null)));
    }
    /** The methods of that name the Java supertypes give, also those of the supertypes of the types of the build among them. */
    private List<JavaClasses.Signature> inheritedSignatures(List<TypeRef> supertypes, String name, Set<String> seen) {
        final var result = new ArrayList<JavaClasses.Signature>();
        for (final var t : supertypes) {
            if (!seen.add(t.name())) {
                continue;
            }
            final var found = Implementations.typeNamed(file, siblings, t.name());
            final var decl = Nulls.map(found, $n1 -> $n1.decl());
            if (decl instanceof Decl.ClassDecl decl$1) {
                result.addAll(inheritedSignatures(decl$1.supertypes(), name, seen));
            } else if (decl instanceof Decl.Interface decl$2) {
                result.addAll(inheritedSignatures(decl$2.supertypes(), name, seen));
            } else if (found == null) {
                final var library = Libraries.classNamed(file, classes, t.name());
                if (library != null) {
                    result.addAll(classes.inheritedSignatures(library.name(), name, Nulls.<String>or(file.packageName(), () -> "")));
                }
            }
        }
        return result;
    }
    /** A class named directly, as opposed to a value or the result of a call. */
    private @Nullable String classReceiver(@Nullable Expr target) {
        final var path = (target == null ? null : Expr.pathName(target));
        return (path == null || receiverSymbol(path) != null ? null : path);
    }
    private @Nullable Symbol receiverSymbol(String path) {
        return scope.lookup((path.contains(".") ? path.substring(0, path.indexOf('.')) : path));
    }
    /** The class that `Type`, `java.nio.file.Paths` or a value of a written type names as a receiver, or null. */
    private @Nullable String libraryClass(Expr target) {
        final var path = Expr.pathName(target);
        if (path == null) {
            return null;
        }
        final var symbol = receiverSymbol(path);
        final var written = Nulls.map(symbol, $n1 -> $n1.type());
        return (symbol == null ? Nulls.box(path) : Nulls.box((path.contains(".") ? null : Nulls.map(written, $n2 -> $n2.name()))));
    }
    /**
     * The class of the value of a call that a chain goes on from, as `joiner()` in `joiner().append(*parts)`: the class a
     * constructor creates, the result type written on the functions of the build that the call runs, or the result of the
     * Java methods of the receiver's class. A name of a type of the build or a canonical Java name; null when not known.
     */
    private @Nullable String resultClass(Expr.Call c) {
        final var target = c.target();
        if (c.safe()) {
            return null;
        }
        if (target == null && Character.isUpperCase(c.name().charAt(0)) && !functionExists(c.name())) {
            return (Implementations.typeNamed(file, siblings, c.name()) != null ? c.name() : Nulls.map(Libraries.classNamed(file, classes, c.name()), $n1 -> $n1.name()));
        }
        final var receiver = (target instanceof Expr.Call target$1 ? resultClass(target$1) : null);
        final var found = (receiver == null ? null : Implementations.typeNamed(file, siblings, receiver));
        final var owner = Nulls.map(found, $n2 -> $n2.decl());
        final @Nullable List<Decl.Function> methods = switch (owner) {
            case Decl.ClassDecl owner$2 -> owner$2.methods();
            case Decl.DataClass owner$3 -> owner$3.methods();
            case Decl.Interface owner$4 -> owner$4.methods();
            case Decl.EnumDecl owner$5 -> owner$5.methods();
            case null, default -> null;
        };
        final List<Decl.Function> called = (!(target instanceof Expr.Call target$6) ? calledFunctions(c) : (methods == null ? List.of() : functionsNamed(methods, c)));
        if (!called.isEmpty()) {
            final var outer = (owner == null ? enclosingTypeParams : typeParamsOf(owner));
            final var result = called.getFirst().returnType();
            if (result == null || outer.contains(result.name())) {
                return null;
            }
            final var name = result.name();
            return (called.stream().allMatch(f -> returnsClass(f, name)) ? name : null);
        }
        final var javaClass = (target instanceof Expr.Call target$7 ? Nulls.box(receiver) : Nulls.box((target == null ? null : libraryClass(target))));
        final var library = (javaClass == null || found != null ? null : Libraries.classNamed(file, classes, javaClass));
        final var result = (library == null ? null : classes.result(library.name(), c.name(), c.args().size()));
        return (result == null || !result.contains(".") || result.endsWith("]") ? null : result);
    }
    /** Whether the written result of a function is a value of the class of that name, not of a type parameter of its own. */
    private boolean returnsClass(Decl.Function f, String name) {
        final var result = f.returnType();
        return result != null && !result.nullable() && result.name().equals(name) && (f.typeParams().stream().noneMatch(p -> p.name().equals(name)));
    }
    /**
     * `f(names)` for `fn f(vararg names: String)`: a list is not one of the values there, as Java would say too. A lone
     * `null` would be the whole array in Java, not one value.
     */
    private void varargValue(Expr.Call c) {
        final var arg = (c.args().isEmpty() ? null : c.args().getLast());
        final var lone = arg != null && isNull(arg);
        if (arg == null || !(lone || isCollection(arg))) {
            return;
        }
        final var callees = callees(c);
        final var index = c.args().size() - 1;
        final var others = callees.stream().filter(k -> !k.vararg() || k.params().size() - 1 != index || (!lone && takesList(k))).toList();
        if (callees.isEmpty() || !others.isEmpty()) {
            return;
        }
        final var callee = callees.getFirst();
        final var param = callee.params().getLast().name();
        if (lone) {
            final var element = Decl.elementType(callee.params().getLast());
            final var hint = (element.nullable() || callee.typeParams().contains(element.name()) ?
                    "; to pass one null value, write `*Collections.singletonList(null)`" : ", which cannot be null");
            error(arg.pos(), ErrorCode.JAVAC, "a lone `null` would be the whole array of the `vararg` parameter `" + param +
                    "` in Java, not one of its values" +
                    hint);
        } else {
            final var shown = (arg instanceof Expr.Name arg$1 ? arg$1.name() : "...");
            error(arg.pos(), ErrorCode.JAVAC, "a list is not one of the values of the `vararg` parameter `" + param +
                    "`; to pass its elements, write `*" +
                    shown +
                    "`");
        }
    }
    /** Whether a list can be one value of the `vararg` parameter: it takes `Object`, a type variable or a type not known here. */
    private boolean takesList(Callee k) {
        final var element = Decl.elementType(k.params().getLast());
        return !element.args().isEmpty() || k.typeParams().contains(element.name()) ||
                !(VALUE_TYPES.contains(element.name()) || typeOfBuild(element.name()) != null);
    }
    /** A value the code shows is a collection: a name of that type, `List.of(...)` or a new collection. */
    private boolean isCollection(Expr e) {
        if (e instanceof Expr.Name e$1) {
            final var symbol = localLookup(e$1.name());
            final var type = Nulls.map(symbol, $n1 -> $n1.type());
            return (symbol != null && collections.contains(symbol.pos())) ||
                    (type != null && COLLECTION_TYPES.contains(type.name().substring(type.name().lastIndexOf('.') + 1)));
        }
        if (e instanceof Expr.GenericNew e$2) {
            return COLLECTION_TYPES.contains(e$2.type().substring(e$2.type().lastIndexOf('.') + 1));
        }
        final var target = (e instanceof Expr.Call e$3 ? e$3.target() : null);
        return e instanceof Expr.Call e$4 && target instanceof Expr.Name target$5 && (target$5.name().equals("List") || target$5.name().equals("Set")) &&
                (e$4.name().equals("of") || e$4.name().equals("copyOf"));
    }
    /** The constructors of a data class or class of the build that take that many values. */
    private List<Callee> constructors(Implementations.@Nullable Located found, int arity) {
        final var type = Nulls.map(found, $n1 -> $n1.decl());
        if (found != null && type instanceof Decl.DataClass type$1) {
            final var names = type$1.typeParams().stream().map(Nulls.asGiven(p -> p.name())).toList();
            final var result = new ArrayList<Callee>();
            if (type$1.fields().size() == arity) {
                result.add(new Callee(type$1.fields(), false, names, found.file(), Map.of(), false));
            }
            for (final var k : type$1.constructors()) {
                if (k.params().size() == arity || (k.vararg() && arity >= k.params().size() - 1)) {
                    result.add(new Callee(k.params(), k.vararg(), names, found.file(), Map.of(), k.isPrivate()));
                }
            }
            return result;
        }
        if (found == null || !(type instanceof Decl.ClassDecl type$2)) {
            return List.of();
        }
        final var names = type$2.typeParams().stream().map(Nulls.asGiven(p -> p.name())).toList();
        final var result = new ArrayList<Callee>();
        if (type$2.parameters().size() == arity) {
            result.add(new Callee(type$2.parameters().stream().map(Nulls.nonNull(p -> new Expr.Param(p.namePos(), p.name(), p.type(), List.of()))).toList(), false, names,
                    found.file(), Map.of(), type$2.privateConstructor()));
        }
        for (final var k : type$2.constructors()) {
            if (k.params().size() == arity || (k.vararg() && arity >= k.params().size() - 1)) {
                result.add(new Callee(k.params(), k.vararg(), names, found.file(), Map.of(), k.isPrivate()));
            }
        }
        return result;
    }
    /** `Shapes` or `app.Shapes` as written before a `.`, when no variable has its first name; null for any other expression. */
    private @Nullable String writtenPath(Expr e) {
        if (e instanceof Expr.Name e$1) {
            return (scope.lookup(e$1.name()) == null ? e$1.name() : null);
        }
        if (e instanceof Expr.Member e$2 && !e$2.safe()) {
            final var before = writtenPath(e$2.target());
            return (before == null ? null : before + "." + e$2.name());
        }
        return null;
    }
    /**
     * The functions and constructors of the build that a call may run, by name and number of arguments; empty when not
     * known. A value's methods are those of its written type's class, also generic or of another package; a call's are
     * those of the class of its result (see resultClass).
     */
    private List<Callee> callees(Expr.Call c) {
        final var arity = c.args().size();
        final var target = c.target();
        if (target == null && Character.isUpperCase(c.name().charAt(0)) && !functionExists(c.name())) {
            return constructors(Implementations.typeNamed(file, siblings, c.name()), arity);
        }
        final var created = (target == null || c.safe() || !Character.isUpperCase(c.name().charAt(0)) ? null : writtenPath(target));
        final var nested = (created == null ? null : Implementations.typeNamed(file, siblings, created + "." + c.name()));
        if (nested != null) {
            return constructors(nested, arity);
        }
        final var symbol = (target instanceof Expr.Name target$1 && !c.safe() ? scope.lookup(target$1.name()) : null);
        final var written = Nulls.map(symbol, $n1 -> $n1.type());
        final var typeName = (symbol != null ? Nulls.box(Nulls.or(Nulls.map(written, $n2 -> $n2.name()), () -> createdTypes.get(symbol.pos()))) :
                Nulls.box((target instanceof Expr.Call target$2 && !c.safe() ? resultClass(target$2) : null)));
        final var found = (typeName == null ? null : Implementations.typeNamed(file, siblings, typeName));
        final var type = Nulls.map(found, $n3 -> $n3.decl());
        final @Nullable List<Decl.Function> methods = switch (type) {
            case Decl.ClassDecl type$3 -> type$3.methods();
            case Decl.DataClass type$4 -> type$4.methods();
            case Decl.Interface type$5 -> type$5.methods();
            case null, default -> null;
        };
        if (found != null && methods != null) {
            final var outer = typeParamsOf(found.decl());
            final var bound = receiverBindings(outer, written);
            final var result = new ArrayList<Callee>(functionsNamed(methods, c).stream().map(Nulls.nonNull(f ->
                    new Callee(f.params(), f.vararg(), typeParamNames(f, outer), found.file(), methodBindings(f, c, bound), f.isPrivate()))).toList());
            if (type instanceof Decl.DataClass type$6 && arity == 1) {
                for (final var field : type$6.fields()) {
                    if (java.util.Objects.equals(Decl.witherName(field.name()), c.name())) {
                        result.add(new Callee(List.of(field), false, outer, found.file(), bound, false));
                    }
                }
            }
            return result;
        }
        return functionCallees(c, calledFunctions(c));
    }
    private List<Callee> functionCallees(Expr.Call c, List<Decl.Function> functions) {
        return functions.stream().map(Nulls.nonNull(f ->
                new Callee(f.params(), f.vararg(), typeParamNames(f, enclosingTypeParams), declaringFile(f), methodBindings(f, c, Map.of()), f.isPrivate()))).toList();
    }
    /** Written method arguments precede value inference and do not consume receiver parameters. */
    private Map<String, TypeRef> methodBindings(Decl.Function f, Expr.Call call, Map<String, TypeRef> receiver) {
        final var bound = new HashMap<String, TypeRef>(receiver);
        if (!call.typeArgs().isEmpty() && call.typeArgs().size() == f.typeParams().size()) {
            var i = 0;
            while (i < call.typeArgs().size()) {
                bound.put(f.typeParams().get(i).name(), call.typeArgs().get(i));
                i += 1;
            }
        }
        return bound;
    }
    /** The type arguments of a value's written type, by the type parameters of its class. */
    private Map<String, TypeRef> receiverBindings(List<String> names, @Nullable TypeRef receiver) {
        final var result = new HashMap<String, TypeRef>();
        if (receiver != null && receiver.args().size() == names.size()) {
            var i = 0;
            while (i < names.size()) {
                if (!receiver.args().get(i).name().equals(TypeRef.ANY)) {
                    result.put(names.get(i), receiver.args().get(i));
                }
                i += 1;
            }
        }
        return result;
    }
    /** The type parameters a function's parameters may name: its own and its type's. */
    private List<String> typeParamNames(Decl.Function f, List<String> outer) {
        final var names = new ArrayList<String>(outer);
        names.addAll(f.typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList());
        return names;
    }
    private List<String> typeParamsOf(Decl decl) {
        switch (decl) {
            case Decl.ClassDecl decl$1 -> {
                return decl$1.typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList();
            }
            case Decl.DataClass decl$2 -> {
                return decl$2.typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList();
            }
            case Decl.Interface decl$3 -> {
                return decl$3.typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList();
            }
            default -> {
                return List.of();
            }
        }
    }
    /** The file of the build that declares a function, as one of its own or as a method of one of its types. */
    private SourceFile declaringFile(Decl.Function f) {
        for (final var candidate : siblings) {
            if (declares(candidate, f)) {
                return candidate;
            }
        }
        return file;
    }
    private boolean declares(SourceFile candidate, Decl.Function f) {
        return candidate.decls().stream().anyMatch(d ->
                Nulls.identical(d, f) || (d instanceof Decl.ClassDecl d$1 && (d$1.methods().stream().anyMatch(m -> Nulls.identical(m, f)))) ||
                (d instanceof Decl.DataClass d$2 && (d$2.methods().stream().anyMatch(m -> Nulls.identical(m, f)))) ||
                (d instanceof Decl.Interface d$3 && (d$3.methods().stream().anyMatch(m -> Nulls.identical(m, f)))) ||
                (d instanceof Decl.EnumDecl d$4 && (d$4.methods().stream().anyMatch(m -> Nulls.identical(m, f)))));
    }
    /**
     * `super.read()` runs the method of the Java class that the class extends, as a method that overrides it needs; javac
     * reports a method that class does not have. Axolotl classes, data classes and enums extend none. `super.add(x)` runs
     * the method with a body of the one interface of the build it implements that has one, as Java's `Notes.super.add(x)`.
     */
    private void superCall(Expr.Name target, Expr.Call call) {
        staticNames.add(target);
        final var c = currentClass;
        final var extended = c != null && c.superArgs() != null;
        final var owners = Implementations.defaultsThrough(file, siblings, currentSupertypes, call.name(), call.args().size());
        if (owners.size() > 1) {
            final var names = owners.stream().map(Nulls.asGiven(t -> t.name())).toList();
            error(target.pos(), ErrorCode.SYNTAX, "`super." + call.name() + "(...)` could mean the method of `" +
                    String.join("` or of `", names) +
                    "`; call a function that both share instead, or write the body here");
        } else if (owners.size() == 1 && !(extended && inheritsMethod(java.util.Objects.requireNonNull(c).supertypes().getFirst(), call.name()))) {
            superOwners.put(target, owners.getFirst().name());
        } else if (!extended) {
            final var none = "no interface it implements has a method `" + call.name() + "` with a body";
            final var here = (c != null ? "`" + c.name() + "` extends no Java class, and " + none :
                    (inBodyMethods ? none : "only the methods of a type have it"));
            error(target.pos(), ErrorCode.SYNTAX, "`super` calls a method of the Java class a class extends, such as " +
                    "`super.read()` in `class Lines(val input: Reader) : BufferedReader(input)`, or a method with a body of an " +
                    "interface it implements; " +
                    here);
        }
    }
    /** A value is never called with `(...)`, so `add(add)` calls the function or method `add` that a local hides. */
    private boolean functionExists(String name) {
        if ((currentMethods.stream().anyMatch(f -> f.name().equals(name))) ||
                (functionsIn(file.decls()).stream().anyMatch(f -> f.name().equals(name))) ||
                (file.imports().stream().anyMatch(i -> i.kind() == Import.Kind.FN && java.util.Objects.equals(i.simpleName(), name)))) {
            return true;
        }
        final var c = currentClass;
        return c != null && (c.supertypes().stream().anyMatch(t -> inheritsMethod(t, name)));
    }
    private boolean inheritsMethod(TypeRef supertype, String name) {
        final var library = Libraries.classNamed(file, classes, supertype.name());
        return library != null && !classes.signatures(library.name(), name).isEmpty();
    }
    /** The body and the handler of `attempt` run inside lambdas. */
    private void attemptExpr(Expr.Attempt e) {
        lambdaDepth = lambdaDepth + 1;
        final var outerAttempt = inAttempt;
        inAttempt = true;
        expr(e.body());
        scope = new Scope(scope, false);
        final var errorName = e.errorName();
        final var errorPos = e.errorNamePos();
        if (errorName != null && errorPos != null) {
            declare(errorPos, errorName, Kind.PARAM, caught(e.errorType()));
        }
        final var handler = unparenthesized(e.handler());
        if (handler instanceof Expr.Throw handler$1) {
            allowedThrows.add(handler$1);
        }
        if (handler instanceof Expr.Lambda handler$2 && !handler$2.arrow()) {
            error(handler$2.pos(), ErrorCode.SYNTAX, "the handler of `attempt` is one expression, the error of the `Result`, " +
                    "not a block; to run statements when it fails, keep the `Result`: `val r = attempt ... else e -> e`, then " +
                    "`if (r is Err) { ...; return }` and `r.value()` after it");
        } else {
            expr(e.handler());
        }
        pop();
        inAttempt = outerAttempt;
        lambdaDepth = lambdaDepth - 1;
    }
    /** The arms are checked as the statements they become in the places where a `when` stands. */
    private void whenExpr(Expr.When w) {
        final var result = whenResults.get(w);
        final var gives = result == null;
        final var returns = result != null && result;
        expr(w.subject());
        scope = new Scope(scope, false);
        final var bindingName = w.bindingName();
        final var bindingPos = w.bindingPos();
        if (bindingName != null && bindingPos != null) {
            declare(bindingPos, bindingName, Kind.LOCAL, null);
        }
        checkArms(w, gives || returns);
        if (gives || returns) {
            final var values = armValues(w);
            checkBranchTypes(w.pos(), "`when`", values);
            if (values.size() == w.arms().size()) {
                checkAllNull(w.pos(), "`when`", values);
            }
        }
        final var outerDepth = valueWhenDepth;
        if (gives) {
            valueWhenDepth = lambdaDepth;
        }
        for (final var arm : w.arms()) {
            checkArm(arm, gives, returns);
        }
        valueWhenDepth = outerDepth;
        pop();
    }
    /** A branch of an `if` value may throw, as one of a `when` may; when both do, the `if` gives no value. */
    private void conditionalThrows(Expr.Conditional c) {
        final var then = unparenthesized(c.then());
        final var otherwise = unparenthesized(c.otherwise());
        if (then instanceof Expr.Throw then$1 && otherwise instanceof Expr.Throw otherwise$2) {
            error(c.pos(), ErrorCode.SYNTAX, "both branches of this `if` throw, so it gives no value; write it as a statement: " +
                    "`if (c) { throw ... } else { throw ... }`");
        }
        if (then instanceof Expr.Throw then$3) {
            allowedThrows.add(then$3);
        }
        if (otherwise instanceof Expr.Throw otherwise$4) {
            allowedThrows.add(otherwise$4);
        }
    }
    /** Java would give such a value a type like {@code Object & Serializable}, which no Axolotl type names. */
    private void checkBranchTypes(Pos pos, String construct, List<Expr> branches) {
        final var types = new LinkedHashSet<String>();
        for (final var b : branches) {
            final var type = TypeInference.typeOf(file, b);
            if (type != null && !type.nullable() && BASIC_TYPES.contains(type.name())) {
                types.add((NUMBER_TYPES.contains(type.name()) ? "number" : type.name()));
            }
        }
        if (types.size() > 1) {
            final var names = String.join("` and `", types.stream().map(Nulls.nonNull(t -> (t.equals("number") ? "Int" : t))).toList());
            error(pos, ErrorCode.SYNTAX, "the branches of this " + construct + " give values of different types, `" +
                    names +
                    "`; give every branch the same type");
        }
    }
    /** Java cannot give a type to a value that is null in every branch. */
    private void checkAllNull(Pos pos, String construct, List<Expr> branches) {
        if (branches.size() > 1 && (branches.stream().allMatch(b -> isNull(b)))) {
            error(pos, ErrorCode.SYNTAX, "every branch of this " + construct + " gives `null`; write `null` instead");
        }
    }
    private List<Expr> armValues(Expr.When w) {
        final var values = new ArrayList<Expr>();
        for (final var arm : w.arms()) {
            final var body = arm.body();
            final var last = (body.size() == 1 ? body.getFirst() : null);
            if (last instanceof Stmt.ExprStmt last$1) {
                values.add(last$1.expr());
            }
        }
        return values;
    }
    private void checkArm(Expr.Arm arm, boolean gives, boolean returns) {
        final var ifTail = !arm.body().isEmpty() && Whens.ifValues(arm.body().getLast()) != null;
        final var body = (returns ? Whens.returning(arm) : arm.body());
        if (gives && !endsWithValue(arm.body()) && !ifTail && !endsWithJump(arm.body())) {
            error(arm.pos(), ErrorCode.SYNTAX, "each branch of a `when` that gives a value ends with the value");
        }
        if (gives || (returns && ifTail)) {
            valueArm(arm.body());
        } else {
            statements(body);
        }
    }
    /** Each branch of the `if` is checked as a branch of the `when`: its last expression is a value, not a statement. */
    private void valueIf(Stmt stmt) {
        if (stmt instanceof Stmt.If stmt$1) {
            expr(stmt$1.condition());
            valueArm(stmt$1.then().statements());
            final var elseBranch = stmt$1.elseBranch();
            if (elseBranch != null) {
                valueIf(elseBranch);
            }
        } else if (stmt instanceof Stmt.Block stmt$2) {
            valueArm(stmt$2.statements());
        }
    }
    private boolean endsWithValue(List<Stmt> body) {
        return !body.isEmpty() && body.getLast() instanceof Stmt.ExprStmt;
    }
    /** A branch that leaves with `break`, `continue` or `return` gets the error about leaving the `when`, which says it all. */
    private boolean endsWithJump(List<Stmt> body) {
        return !body.isEmpty() && (body.getLast() instanceof Stmt.Jump || body.getLast() instanceof Stmt.Return);
    }
    /** All but the last statement are statements; the last is the value, or an `if` whose branches end with the values. */
    private void valueArm(List<Stmt> body) {
        scope = new Scope(scope, false);
        var i = 0;
        while (i < body.size()) {
            final var stmt = body.get(i);
            final var last = i == body.size() - 1;
            if (last && stmt instanceof Stmt.ExprStmt stmt$1) {
                final var value = stmt$1.expr();
                if (value instanceof Expr.Throw value$2) {
                    allowedThrows.add(value$2);
                }
                expr(value);
            } else if (last && Whens.ifValues(stmt) != null) {
                valueIf(stmt);
            } else {
                statement(stmt);
            }
            i += 1;
        }
        pop();
    }
    private void checkArms(Expr.When w, boolean needsElse) {
        if (w.arms().isEmpty()) {
            error(w.pos(), ErrorCode.SYNTAX, "this `when` has no branches; add one for each case, or an `else ->` branch");
            return;
        }
        var sawElse = false;
        var types = false;
        var constants = false;
        for (final var arm : w.arms()) {
            if (sawElse) {
                error(arm.pos(), ErrorCode.SYNTAX, "`else` must be the last branch of a `when`");
            }
            if (arm.conditions().isEmpty()) {
                sawElse = true;
            }
            for (final var condition : arm.conditions()) {
                if (condition.type() != null) {
                    types = true;
                } else if (!isNullConstant(condition)) {
                    constants = true;
                }
            }
        }
        if (types && constants) {
            error(w.pos(), ErrorCode.SYNTAX, "a `when` tests either types with `is` or constants, not both");
        } else if (constants && needsElse && !sawElse && !coversEnum(w) && !Exhaustiveness.coversLibraryEnum(w, file, classes)) {
            final var missing = Nulls.or(Exhaustiveness.missingConstants(w, file, siblings), () -> Exhaustiveness.missingLibraryConstants(w, file, classes));
            error(w.pos(), ErrorCode.SYNTAX, (missing == null ? elseMessage(w) :
                    "this `when` does not name " + missing + "; add a branch for each, or an `else ->` branch"));
        } else if (types && !sawElse) {
            final var subject = unparenthesized(w.subject());
            final var written = (w.bindingName() == null && subject instanceof Expr.Name subject$1 ? Nulls.map(scope.lookup(subject$1.name()), $n1 -> $n1.type()) : null);
            final var problem = Nulls.or(Exhaustiveness.typesProblem(w, file, siblings, written),
                    () -> Exhaustiveness.libraryTypesProblem(w, file, siblings, classes));
            if (problem != null) {
                error(w.pos(), ErrorCode.SYNTAX, problem);
            }
        }
    }
    private String elseMessage(Expr.When w) {
        final var booleans = w.arms().stream().allMatch(a -> Nulls.stream(a.conditions()).allMatch(c -> isBooleanConstant(c)));
        return (booleans ? "a `when` over `true` and `false` that gives a value still needs an `else` branch; use `if (c) a else b`" :
                "a `when` over constants that gives a value needs an `else` branch");
    }
    private boolean isBooleanConstant(Expr.Cond c) {
        final var text = Nulls.map(c.constant(), $n1 -> $n1.text());
        return "true".equals(text) || "false".equals(text);
    }
    /** Whether the constants are all the constants of an enum of this file, which leaves nothing for `else`. */
    private boolean coversEnum(Expr.When w) {
        final var named = new HashSet<String>();
        for (final var arm : w.arms()) {
            for (final var condition : arm.conditions()) {
                final var constant = condition.constant();
                if (constant != null && !isNullConstant(condition)) {
                    named.add(constant.text());
                }
            }
        }
        final var written = Exhaustiveness.withoutOuter(named);
        for (final var decl : Exhaustiveness.declsOf(file, siblings)) {
            if (decl instanceof Decl.EnumDecl decl$1 && !decl$1.constants().isEmpty() && namesAll(decl$1, written)) {
                return true;
            }
        }
        return false;
    }
    private boolean namesAll(Decl.EnumDecl e, Set<String> named) {
        final var allowed = new HashSet<String>();
        for (final var c : e.constants()) {
            allowed.add(c);
            allowed.add(e.name() + "." + c);
        }
        final var covered = e.constants().stream().allMatch(c -> named.contains(e.name() + "." + c) || named.contains(c));
        return covered && allowed.containsAll(named);
    }
    private void pipeExpr(Expr.Pipe p) {
        final var declared = declaredType;
        declaredType = null;
        expr(p.source());
        final var stages = p.stages();
        var i = 0;
        while (i < stages.size()) {
            final var stage = stages.get(i);
            final var isLast = i == stages.size() - 1;
            final var lambda = stage.lambda();
            checkStage(stage, isLast);
            if (stage.name().equals("mapResult") && lambda != null) {
                mapResult(stage, lambda, (isLast ? declared : null));
            }
            if (stage.name().equals("map") && lambda != null) {
                mapToResults(stage, lambda, (isLast ? declared : null));
            }
            exprs(stage.args());
            if (lambda != null) {
                final var outerStage = valueStage;
                valueStage = !stage.name().equals("forEach") && !stage.name().equals("peek");
                lambdaExpr(lambda, !stage.name().equals("sorted"));
                valueStage = outerStage;
            }
            i += 1;
        }
    }
    private void checkStage(Expr.Stage stage, boolean isLast) {
        final var name = stage.name();
        final var hasLambda = stage.lambda() != null;
        final var noArguments = STAGES_WITHOUT_ARGUMENTS.contains(name);
        final var known = STAGES_WITH_LAMBDA.contains(name) || STAGES_WITH_ARGUMENT.contains(name) ||
                noArguments ||
                name.equals("sorted") ||
                name.equals("join");
        if (!known) {
            error(stage.pos(), ErrorCode.PIPE_STAGE, "unknown pipe stage `" + name + "`; use filter, map, flatMap, mapResult, " +
                    "peek, sorted, distinct, limit, skip, forEach, anyMatch, allMatch, noneMatch, count, first, toSet, join, " +
                    "groupBy or sum; for a maximum or another reduction use the stream: `xs.stream().max(..)`, `.reduce(..)`");
        } else if (name.equals("join") && (hasLambda || stage.args().size() > 1)) {
            error(stage.pos(), ErrorCode.PIPE_STAGE, "`join` takes the separator, if any: `|> join(\", \")`");
        } else if (STAGES_WITH_LAMBDA.contains(name) && (!hasLambda || !stage.args().isEmpty())) {
            error(stage.pos(), ErrorCode.PIPE_STAGE, "`" + name + "` takes a lambda: `|> " + name + " { ... }`");
        } else if (STAGES_WITH_ARGUMENT.contains(name) && (hasLambda || stage.args().size() != 1)) {
            error(stage.pos(), ErrorCode.PIPE_STAGE, "`" + name + "` takes one argument: `|> " + name + "(n)`");
        } else if (name.equals("sorted") && (stage.args().size() > 1 || (hasLambda && !stage.args().isEmpty()))) {
            error(stage.pos(), ErrorCode.PIPE_STAGE, "`sorted` takes a comparator, `sorted(byName)`, or a lambda, `sorted { a, b -> ... }`");
        } else if ((noArguments && !stage.args().isEmpty()) || (noArguments && hasLambda)) {
            error(stage.pos(), ErrorCode.PIPE_STAGE, "`" + name + "` takes no arguments");
        } else if (TERMINAL_STAGES.contains(name) && !isLast) {
            error(stage.pos(), ErrorCode.PIPE_STAGE, "`" + name + "` ends a pipe and must be its last stage");
        }
    }
    /** `map { if (c) Ok(x) else Err(e) }`: Java finds no common type for the branches without the element type. */
    private void mapToResults(Expr.Stage stage, Expr.Lambda lambda, @Nullable TypeRef declared) {
        final var body = lambda.body();
        final var last = (body.size() == 1 ? body.getFirst() : null);
        if (!(last instanceof Stmt.ExprStmt last$1) || (!buildsResult(last$1.expr()) && !isResultCall(last$1.expr()))) {
            final var mapped = (last instanceof Stmt.ExprStmt last$2 && declared == null ? MapResultTypes.mappedResult(stage, file, currentMethods) : null);
            if (mapped != null) {
                mapResultTypes.put(stage, mapped);
            }
            return;
        }
        if (declared != null && declared.args().size() == 1) {
            mapResultTypes.put(stage, declared.args().getFirst());
        } else {
            error(stage.pos(), ErrorCode.TYPE_REQUIRED, "a `map` whose lambda builds an `Ok` or an `Err` needs the " +
                    "element type: declare the result as `val name: List<Result<T, E>> = ...`");
        }
    }
    /** The loop of `mapResult` needs the element type of the list it builds. */
    private void mapResult(Expr.Stage stage, Expr.Lambda lambda, @Nullable TypeRef declared) {
        checkTryPlace(stage.pos(), "`mapResult`");
        final var body = lambda.body();
        if (body.size() != 1 || !(body.getFirst() instanceof Stmt.ExprStmt)) {
            error(stage.pos(), ErrorCode.PIPE_STAGE, "the lambda of `mapResult` must be a single expression");
            return;
        }
        final var element = MapResultTypes.elementType(stage, file, currentMethods, declared);
        if (element == null) {
            error(stage.pos(), ErrorCode.TYPE_REQUIRED, "`mapResult` needs the element type: call a function of this file " +
                    "that returns `Result<T, E>`, or declare the result as `val name: List<T> = ...`");
        } else {
            mapResultTypes.put(stage, element);
        }
    }
    private void lambdaExpr(Expr.Lambda l, boolean takesElement) {
        scope = new Scope(scope, false);
        lambdaDepth = lambdaDepth + 1;
        final var outerResult = lambdaResult;
        final var outerLambda = currentLambda;
        lambdaResult = resultLambdas.contains(l);
        currentLambda = l;
        final var outerAttempt = inAttempt;
        inAttempt = false;
        final var outerLoops = loopDepth;
        loopDepth = 0;
        for (final var p : l.params()) {
            declare(p.pos(), p.name(), Kind.PARAM, p.type());
        }
        declareIt(l, takesElement);
        final var body = l.body();
        final var single = onlyExpression(body);
        final var lone = (single == null ? null : unparenthesized(single));
        if (lone instanceof Expr.Attempt lone$1 && isAttemptStatement(lone$1, valueStage)) {
            attemptStatementShape(lone$1);
            statements(body);
        } else if (single != null && !isWhenStatement(single, valueStage)) {
            if (single instanceof Expr.Throw single$2) {
                allowedThrows.add(single$2);
            }
            expr(single);
        } else {
            final var outerLast = lastInLambda;
            final var outerSafeTails = safeTailDepth;
            safeTailDepth = 0;
            lastInLambda = lastOf(body);
            if (isIfValue(body, valueStage)) {
                valueIf(body.getFirst());
            } else {
                statements(body);
            }
            lastInLambda = outerLast;
            safeTailDepth = outerSafeTails;
        }
        loopDepth = outerLoops;
        inAttempt = outerAttempt;
        lambdaResult = outerResult;
        currentLambda = outerLambda;
        lambdaDepth = lambdaDepth - 1;
        pop();
    }
    private void declareIt(Expr.Lambda l, boolean takesElement) {
        final var outerIt = localLookup("it");
        if (l.arrow()) {
            return;
        }
        if (takesElement && outerIt != null) {
            error(l.pos(), ErrorCode.SHADOWING, "this lambda's `it` would shadow the `it` declared at line " +
                    outerIt.pos().line() +
                    "; name the parameter: `{ x -> ... }`");
        } else if (outerIt == null && (takesElement || mentionsIt(l.body()))) {
            implicitIt.add(l);
            scope.names.put("it", new Symbol(Kind.PARAM, l.pos(), null));
        }
    }
    /** The expression of a body that is nothing else, other than a `try`. */
    private @Nullable Expr onlyExpression(List<Stmt> body) {
        if (body.size() != 1) {
            return null;
        }
        final var first = body.getFirst();
        if (first instanceof Stmt.ExprStmt first$1 && !(first$1.expr() instanceof Expr.Try)) {
            return first$1.expr();
        }
        return null;
    }
    private @Nullable Stmt lastOf(List<Stmt> body) {
        if (body.isEmpty()) {
            return null;
        }
        return body.getLast();
    }
    /** A local, parameter or lambda parameter; file-level names do not count. */
    private @Nullable Symbol localLookup(String name) {
        @Nullable Scope s = scope;
        while (s != null && !s.fileScope) {
            final var symbol = s.names.get(name);
            if (symbol != null && symbol.kind() != Kind.FIELD && symbol.kind() != Kind.MUTABLE_FIELD) {
                return symbol;
            }
            s = s.parent;
        }
        return null;
    }
    private void declare(Pos pos, String name, Kind kind, @Nullable TypeRef type) {
        checkReserved(pos, name);
        writtenType(type, false);
        @Nullable Scope s = scope;
        while (s != null && !s.fileScope) {
            final var existing = s.names.get(name);
            final var property = existing != null && !java.util.Objects.equals(s, scope) && (existing.kind() == Kind.FIELD || existing.kind() == Kind.MUTABLE_FIELD);
            if (existing == null || property) {
                s = s.parent;
            } else {
                if (java.util.Objects.equals(s, scope)) {
                    error(pos, ErrorCode.DUPLICATE_NAME, "`" + name + "` is already declared at line " + existing.pos().line());
                } else {
                    error(pos, ErrorCode.SHADOWING, "`" + name + "` shadows the `" + name + "` declared at line " +
                            existing.pos().line() +
                            "; choose another name");
                }
                s = null;
            }
        }
        scope.names.put(name, new Symbol(kind, pos, type));
    }
    private void checkFunctionName(Decl.Function f) {
        final var signature = f.name() + "/" + f.params().size();
        if (f.name().equals("Ok") || f.name().equals("Err")) {
            error(f.namePos(), ErrorCode.RESERVED_NAME, "`" + f.name() + "(...)` makes a `Result`, so a function of " +
                    "this name would never be called; choose another name");
        } else if (OBJECT_METHODS.contains(signature)) {
            error(f.namePos(), ErrorCode.RESERVED_NAME, "every Java object has a method `" + f.name() +
                    "` with as many parameters, which a function cannot replace; choose another name");
        }
    }
    private void checkReserved(Pos pos, String name) {
        if (name.equals("_")) {
            error(pos, ErrorCode.RESERVED_NAME, "`_` cannot be used as a name: only a lambda parameter that the body does not " +
                    "read can be `_`, as in `{ _, v -> ... }`");
        } else if (RESERVED.contains(name)) {
            error(pos, ErrorCode.RESERVED_NAME, "`" + name + "` cannot be used as a name: Java, which the code becomes, reserves it");
        } else if (PACKAGE_ROOTS.contains(name)) {
            error(pos, ErrorCode.RESERVED_NAME, "`" + name + "` would hide the `" + name +
                    "` package that the generated code uses; choose another name");
        } else if (GENERATED_CODE_RECEIVERS.contains(name)) {
            error(pos, ErrorCode.RESERVED_NAME, "`" + name + "` would hide the class `" + name +
                    "` that the generated code uses; choose another name");
        } else if (name.equals("args") && inMain()) {
            error(pos, ErrorCode.RESERVED_NAME, "`args` is the parameter of the generated `main` method; choose another name");
        }
    }
    private boolean inMain() {
        final var f = current;
        return f != null && isMain(f);
    }
    /** A name whose written type has no `?` holds a value. */
    private void warnNeverNull(Expr target, String fix) {
        if (!(target instanceof Expr.Name target$1)) {
            return;
        }
        final var symbol = scope.lookup(target$1.name());
        final var written = declaredNotNull(symbol);
        if (symbol != null && written != null && symbol.kind() != Kind.IMPORTED) {
            diagnostics.add(AxlDiagnostic.warning(file.path(), target$1.pos().line(), target$1.pos().column(), ErrorCode.UNNEEDED,
                    "`" + target$1.name() + "` has the type `" + written.name() + "`, which is never null; " + fix));
        }
    }
    /**
     * `"Hello, " + name ?: "stranger"`: `?:` binds looser than the operators, so its left side is their result, which is
     * never null; so are literals, `!!`, `is` and lambdas.
     */
    private void warnNeverNullValue(Expr.Elvis e) {
        final var left = unparenthesized(e.left());
        @Nullable String message = null;
        if (left instanceof Expr.Binary left$1) {
            var fix = "";
            if (isPlain(left$1.left()) && isPlain(left$1.right()) && isPlain(e.right())) {
                fix = ", as in `" + plainText(left$1.left()) + " " + left$1.op() + " (" + plainText(left$1.right()) + " ?: " + plainText(e.right()) + ")`";
            }
            message = "`?:` binds looser than `" + left$1.op() + "`, so it gets the result of `" + left$1.op() + "`, which is never null; " +
                    "put the `?:` and the value that may be null in parentheses" +
                    fix;
        } else if (left instanceof Expr.Unary left$2 || left instanceof Expr.NotNull left$3 || left instanceof Expr.Is left$4 || left instanceof Expr.Lambda left$5 || (left instanceof Expr.Literal left$6 && !isNull(left$6))) {
            message = "the left side of `?:` is never null; remove `?:` and its fallback";
        }
        if (message != null) {
            diagnostics.add(AxlDiagnostic.warning(file.path(), e.left().pos().line(), e.left().pos().column(), ErrorCode.UNNEEDED, message));
        }
    }
    /** Nullness is written as `?`; the values of an annotation are constants, as in Java. */
    private void annotations(List<Decl.Annotation> list) {
        for (final var a : list) {
            final var simple = a.name().substring(a.name().lastIndexOf('.') + 1);
            if (isNullness(a.name())) {
                error(a.pos(), ErrorCode.SYNTAX, "nullness is part of the type: write `T?` for a value that may be null " +
                        "and `T` for one that may not, instead of `@" +
                        simple +
                        "`");
            }
            for (final var arg : a.args()) {
                annotationArg(arg);
            }
        }
    }
    /**
     * Bean Validation's `@NotNull` on a field or parameter of a public constructor whose type has no `?`: the constructor
     * rejects null first, so the validator never sees one. `@NotBlank` and `@NotEmpty` still report blank and empty values.
     */
    private void warnUselessNotNull(List<Decl.Annotation> list, String name, @Nullable TypeRef type, List<Decl.TypeParam> typeParams, String keyword) {
        if (type == null || type.nullable() || (typeParams.stream().anyMatch(p -> p.name().equals(type.name())))) {
            return;
        }
        for (final var a : list) {
            if (isValidationNotNull(a.name())) {
                final var simple = a.name().substring(a.name().lastIndexOf('.') + 1);
                diagnostics.add(AxlDiagnostic.warning(file.path(), a.pos().line(), a.pos().column(), ErrorCode.UNNEEDED,
                        "`@" + simple + "` on `" + name + "` can never report: the constructor rejects null first, so Bean Validation " +
                        "never sees it; to have it name the field, write the type with `?`: `@" +
                        simple +
                        " " +
                        keyword +
                        " " +
                        name +
                        ": " +
                        typeSource(type) +
                        "?`"));
            }
        }
    }
    private boolean isValidationNotNull(String name) {
        final var dot = name.indexOf(".");
        final var head = (dot < 0 ? name : name.substring(0, dot));
        @Nullable String qualified = (dot < 0 ? null : name);
        for (final var i : file.imports()) {
            if (i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.simpleName(), head)) {
                qualified = i.name() + ((dot < 0 ? "" : name.substring(dot)));
            }
        }
        final var known = qualified;
        return known != null && VALIDATION_NOT_NULL.contains(known);
    }
    /** A type as written, {@code Map<String, Int>}, without its {@code ?}. */
    private String typeSource(TypeRef type) {
        if (type.args().isEmpty()) {
            return type.name();
        }
        return type.name() + "<" + String.join(", ", type.args().stream().map(Nulls.nonNull(a -> typeSource(a) + ((a.nullable() ? "?" : "")))).toList()) + ">";
    }
    /** {@code List<@NotBlank String>}; {@code List<@Nullable String>} is {@code List<String?>}. */
    private void typeArgAnnotations(TypeRef type) {
        for (final var arg : type.args()) {
            annotations(arg.annotations());
            typeArgAnnotations(arg);
        }
    }
    /**
     * An annotation of a nullness package by its import or qualified name. One without an import is JSpecify's, which
     * the generated Java imports, or unknown.
     */
    private boolean isNullness(String name) {
        if (!NULLNESS_ANNOTATIONS.contains(name.substring(name.lastIndexOf('.') + 1))) {
            return false;
        }
        final var dot = name.indexOf(".");
        final var head = (dot < 0 ? name : name.substring(0, dot));
        @Nullable String qualified = (dot < 0 ? null : name);
        for (final var i : file.imports()) {
            if (i.kind() == Import.Kind.TYPE && java.util.Objects.equals(i.simpleName(), head)) {
                qualified = i.name() + ((dot < 0 ? "" : name.substring(dot)));
            }
        }
        final var known = qualified;
        return known == null || NULLNESS_PACKAGES.contains(known.substring(0, known.lastIndexOf('.')));
    }
    private void annotationArg(Decl.AnnotationArg arg) {
        final var value = arg.value();
        if (value != null && !isConstant(value)) {
            error(value.pos(), ErrorCode.SYNTAX, "an annotation takes constants: a literal, a name such as `Color.RED`, " +
                    "`String.class`, or `{ a, b }` for several");
        }
        for (final var element : arg.elements()) {
            annotationArg(element);
        }
    }
    /** `.class` follows a type name: `String.class`, `java.util.List.class`, `Shapes.Circle.class`. */
    private void classLiteral(Expr.ClassLiteral e) {
        final var path = Expr.pathName(e.target());
        final var target = e.target();
        final var value = path != null && !path.contains(".") && Character.isLowerCase(path.charAt(0));
        if (path == null || value) {
            error(e.pos(), ErrorCode.SYNTAX, "`.class` goes after the name of a type, as in `String.class`; for the class " +
                    "of a value call `getClass()`");
        } else if (target instanceof Expr.Name target$1) {
            staticNames.add(target$1);
        }
    }
    /** `s == null` on a name that is never null is always false. */
    private void nullComparison(Expr.Binary e) {
        if (!e.op().equals("==") && !e.op().equals("!=")) {
            return;
        }
        final var always = (e.op().equals("==") ? "false" : "true");
        if (isNull(e.right())) {
            warnNeverNull(e.left(), "this comparison is always " + always);
        } else if (isNull(e.left())) {
            warnNeverNull(e.right(), "this comparison is always " + always);
        }
    }
    /** `int`, `void` and `Integer` are Java's names, which Java accepts in the generated code too. */
    private void writtenType(@Nullable TypeRef type, boolean isResult) {
        if (type == null) {
            return;
        }
        typeArgAnnotations(type);
        final var name = type.name();
        final var own = JAVA_PRIMITIVES.get(name);
        if (own != null) {
            error(type.pos(), ErrorCode.SYNTAX, "`" + name + "` is Java's name for this type; write `" + own + "`");
        } else if (isResult && name.equals("void")) {
            error(type.pos(), ErrorCode.SYNTAX, "a function that returns nothing has no result type; remove `-> " + name + "`");
        } else if (name.equals("void")) {
            error(type.pos(), ErrorCode.SYNTAX, "`void` is not the type of a value; only Java functions return it");
        } else if (name.equals("Integer") && !integerAllowed) {
            diagnostics.add(AxlDiagnostic.warning(file.path(), type.pos().line(), type.pos().column(), ErrorCode.SYNTAX,
                    "write `Int` instead of `Integer`; they are the same type, and `Int?` allows null"));
        }
    }
    /**
     * {@code HttpRequest.GET<Object>("/items")} reads as the constructor of a nested class {@code GET}, which javac would call an
     * unknown type; a static method of that name is what Java's {@code HttpRequest.<Object>GET(...)} calls.
     */
    private void genericNew(Expr.GenericNew e) {
        final var dot = e.type().lastIndexOf(".");
        final var owner = (dot < 0 ? null : Libraries.classNamed(file, classes, e.type().substring(0, dot)));
        final var method = e.type().substring(dot + 1);
        if (owner != null && classes.shape(owner.name() + "." + method) == null && !classes.signatures(owner.name(), method).isEmpty()) {
            final var arguments = String.join(", ", e.typeArgs().stream().map(Nulls.nonNull(a -> Implementations.text(a))).toList());
            final var result = classes.result(owner.name(), method, e.args().size());
            final var resultShape = (result == null ? null : classes.shape(result));
            final var simple = (result == null ? "Type" : result.substring(result.lastIndexOf(".") + 1));
            final var generic = resultShape != null && resultShape.typeParameters().size() == e.typeArgs().size();
            final var call = e.type() + ((e.args().isEmpty() ? "()" : "(...)"));
            error(e.pos(), ErrorCode.SYNTAX, "`" + method + "` is a method of `" + e.type().substring(0, dot) + "`, and uppercase call names keep constructor syntax; remove `<" + arguments + ">` and give the type to the value instead: `val v: " + simple +
                    ((generic ? "<" + arguments + ">" : "")) +
                    " = " +
                    call +
                    "`");
        }
        if (e.args().stream().anyMatch(a -> unparenthesized(a) instanceof Expr.Lambda)) {
            final var built = constructors(Implementations.typeNamed(file, siblings, e.type()), e.args().size());
            final var named = new TypeRef(e.pos(), e.type(), e.typeArgs(), false, List.of());
            typeLambdaArguments(e.args(), built.stream().map(Nulls.nonNull(k ->
                    new Callee(k.params(), k.vararg(), k.typeParams(), k.file(), receiverBindings(k.typeParams(), named), k.isPrivate()))).toList());
        }
        exprs(e.args());
        newLabels(e);
    }
    private void error(Pos pos, ErrorCode code, String message) {
        diagnostics.add(AxlDiagnostic.error(file.path(), pos.line(), pos.column(), code, message));
    }
    public static final String TRY_IN_LAMBDA =
            "`try` in a lambda returns the `Err` from the lambda, not from the function, so the lambda would have to return a " +
            "`Result`, which the type it is passed or stored as must say, as `Function<Int, Result<Int, String>>` does; otherwise " +
            "move the steps into a function that returns `Result` and handle its result in the lambda, as in `when (val r = " +
            "steps(x)) { is Ok -> ...; is Err -> ... }`, or use `|> mapResult` for a collection";
    public static final String TRY_IN_ATTEMPT =
            "`try` cannot be used in `attempt`: it would not return from the function; move it into a `val` before the `attempt`";
    public static final String TRY_AFTER_SAFE_CALL =
            "`try` after `?.` runs only for a non-null value; move `try` into a separate `val`";
    public static final String RETURN_TRY =
            "`return try e` makes no sense: `try` unwraps the value, but the function returns `Result`; write `return e`";
    public static final String TRY_NEEDS_RESULT = "`try` can only be used in a function that returns `Result`";
    private static final Pattern TEMPLATE_NAME = Pattern.compile("(?<!\\\\)\\$([A-Za-z_]\\w*)");
    private static final Set<String> STAGES_WITH_LAMBDA = Set.of("filter", "map", "flatMap", "peek", "mapResult", "forEach",
            "anyMatch", "allMatch", "noneMatch", "groupBy");
    private static final Set<String> STAGES_WITH_ARGUMENT = Set.of("limit", "skip");
    private static final Set<String> STAGES_WITHOUT_ARGUMENTS = Set.of("distinct", "count", "first", "toSet", "sum");
    public static final Set<String> TERMINAL_STAGES = Set.of("forEach", "anyMatch", "allMatch", "noneMatch", "count", "first", "toSet", "join",
            "groupBy", "sum");
    private static final Set<String> RESERVED = Set.of(
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
            "continue", "default", "do", "double", "enum", "extends", "final", "finally", "float", "for",
            "goto", "implements", "instanceof", "int", "interface", "long", "native", "new", "protected",
            "public", "short", "static", "strictfp", "super", "switch", "synchronized", "this", "throw",
            "throws", "transient", "void", "volatile", "_",
            "var", "yield", "sealed", "true", "false", "null",
            "package", "import", "if", "else", "while", "return", "try");
    private static final Set<String> CLASS_RESERVED = Set.of("record", "permits");
    private static final Set<String> GENERATED_CODE_CLASSES = Set.of("Nulls", "Attempts", "Result", "Ok", "Err", "System", "Nullable",
            "NullMarked", "String", "Integer", "Long", "Double", "Boolean", "Object", "Exception");
    private static final Set<String> OBJECT_METHODS = Set.of("toString/0", "hashCode/0", "equals/1", "getClass/0",
            "notify/0", "notifyAll/0", "wait/0", "wait/1", "wait/2", "clone/0", "finalize/0");
    private static final Set<String> OBJECT_METHOD_NAMES = Set.of("toString", "hashCode", "getClass", "clone", "finalize",
            "notify", "notifyAll", "wait");
    private static final Set<String> ENUM_METHODS = Set.of("name/0", "ordinal/0", "compareTo/1", "getDeclaringClass/0", "equals/1",
            "hashCode/0", "clone/0", "finalize/0", "describeConstable/0", "values/0", "valueOf/1");
    private static final Map<String, String> BOXES = Map.of("Int", "Integer", "Long", "java.lang.Long", "Float", "java.lang.Float",
            "Double", "java.lang.Double", "Boolean", "java.lang.Boolean");
    private static final Map<String, String> JAVA_PRIMITIVES = Map.of("int", "Int", "long", "Long", "boolean", "Boolean",
            "double", "Double", "char", "Character", "byte", "Byte", "short", "Short", "float", "Float");
    private static final Set<String> NULLNESS_ANNOTATIONS = Set.of("Nullable", "NonNull", "NotNull", "Nonnull", "NullMarked", "NullUnmarked");
    private static final Set<String> VALIDATION_NOT_NULL = Set.of("jakarta.validation.constraints.NotNull", "javax.validation.constraints.NotNull");
    private static final Set<String> NULLNESS_PACKAGES = Set.of("org.jspecify.annotations", "org.jetbrains.annotations", "javax.annotation",
            "jakarta.annotation", "org.checkerframework.checker.nullness.qual", "org.checkerframework.checker.nullness.compatqual",
            "android.annotation", "androidx.annotation", "android.support.annotation", "org.springframework.lang", "lombok",
            "edu.umd.cs.findbugs.annotations", "org.eclipse.jdt.annotation", "reactor.util.annotation");
    private static final Set<String> GENERATED_CODE_PACKAGES = Set.of("axl.lang", "java.lang", "org.jspecify.annotations");
    private static final Set<String> SHADOWED_TYPES = Set.of("Ok", "Err", "Int", "Long", "Double", "Boolean", "Char", "String",
            "Object", "Integer", "Character", "Number", "Byte", "Short", "Float", "Void", "Math", "Exception",
            "RuntimeException", "Throwable", "Error", "Iterable", "Comparable", "Runnable", "CharSequence", "StringBuilder",
            "Override", "Record", "Enum", "Class", "Thread", "NullMarked", "Nullable", "ByteArray", "CharArray");
    private static final Set<String> GENERATED_CODE_RECEIVERS = Set.of("System", "Nulls", "Attempts", "Result");
    private static final Set<String> PACKAGE_ROOTS = Set.of("java", "axl");
    private static final Set<String> BASIC_TYPES = Set.of("Int", "Long", "Float", "Double", "Boolean", "String", "Char");
    private static final Set<String> NUMBER_TYPES = Set.of("Int", "Long", "Float", "Double");
    private static final Set<String> PRIMITIVE_ELEMENTS = Set.of("Int", "Long", "Float", "Double", "Boolean");
    private static final Set<String> VALUE_TYPES = Set.of("Int", "Long", "Float", "Double", "Boolean", "String", "Character");
    private static final Map<String, Integer> RESULT_ARGUMENT = Map.ofEntries(Map.entry("Function", 1), Map.entry("BiFunction", 2),
            Map.entry("Supplier", 0), Map.entry("Callable", 0), Map.entry("UnaryOperator", 0), Map.entry("BinaryOperator", 0),
            Map.entry("IntFunction", 0), Map.entry("LongFunction", 0), Map.entry("DoubleFunction", 0));
    private static final Map<String, List<Integer>> PARAMETER_ARGUMENTS = Map.ofEntries(Map.entry("Predicate", List.of(0)),
            Map.entry("Function", List.of(0)), Map.entry("Consumer", List.of(0)), Map.entry("UnaryOperator", List.of(0)),
            Map.entry("ToIntFunction", List.of(0)), Map.entry("ToLongFunction", List.of(0)), Map.entry("ToDoubleFunction", List.of(0)),
            Map.entry("BiFunction", List.of(0, 1)), Map.entry("BiConsumer", List.of(0, 1)), Map.entry("BiPredicate", List.of(0, 1)),
            Map.entry("ToIntBiFunction", List.of(0, 1)), Map.entry("ToLongBiFunction", List.of(0, 1)),
            Map.entry("ToDoubleBiFunction", List.of(0, 1)), Map.entry("BinaryOperator", List.of(0, 0)),
            Map.entry("Comparator", List.of(0, 0)));
    private static final Set<String> COLLECTION_TYPES = Set.of("List", "ArrayList", "LinkedList", "Set", "HashSet", "LinkedHashSet",
            "TreeSet", "Collection");
    /**
     * The parameters of a function or constructor of the build that a call may run, with the type parameters of it and of its
     * type, and the file that declares it, whose imports tell what the types of the parameters are.
     * @param bindings What the type of the value a method is called on gives its type's type parameters: {@code T} is {@code Int} for a {@code Parser<Int>}.
     */
    @SuppressWarnings("EffectivelyPrivate") private record Callee(
            List<Expr.Param> params,
            boolean vararg,
            List<String> typeParams,
            SourceFile file,
            Map<String, TypeRef> bindings,
            boolean isPrivate) {}
    /** A candidate array type together with the parameters preceding it, in Java names. */
    @SuppressWarnings("EffectivelyPrivate") private record SpreadOverload(List<String> fixed, String element) {}
    private static final List<String> SPREAD_NUMBERS = List.of("int", "long", "float", "double");
    private static final Set<String> SPREAD_BOXES = Set.of("java.lang.Integer", "java.lang.Long", "java.lang.Float", "java.lang.Double");
    /** The names of the parameters of one function, constructor or Java method a call may run, which its labels must match. */
    @SuppressWarnings("EffectivelyPrivate") private record LabelTarget(List<String> names, boolean vararg) {}
    public enum Kind { LOCAL, MUTABLE_LOCAL, LOOP_VARIABLE, PARAM, TOP_LEVEL, IMPORTED, FIELD, MUTABLE_FIELD }
    /** type is the written type of a local, or null. */
    public record Symbol(Kind kind, Pos pos, @Nullable TypeRef type) {
        /** Creates the record, checking the values of its fields. */
        public Symbol {
            Nulls.param(kind, "kind");
            Nulls.param(pos, "pos");
        }
        /**
         * Returns a copy with {@code kind} set to the given value.
         *
         * @param kind the new value
         * @return the copy
         */
        public Symbol withKind(Kind kind) {
            return new Symbol(kind, pos, type);
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Symbol withPos(Pos pos) {
            return new Symbol(kind, pos, type);
        }
        /**
         * Returns a copy with {@code type} set to the given value.
         *
         * @param type the new value
         * @return the copy
         */
        public Symbol withType(@Nullable TypeRef type) {
            return new Symbol(kind, pos, type);
        }
    }
    public static final class Scope {
        public final @Nullable Scope parent;
        public final boolean fileScope;
        public final HashMap<String, Symbol> names;
        public Scope(@Nullable Scope parent, boolean fileScope) {
            this.parent = parent;
            this.fileScope = fileScope;
            this.names = new HashMap<String, Symbol>();
        }
        public @Nullable Symbol lookup(String name) {
            Nulls.param(name, "name");
            @Nullable Scope s = this;
            while (s != null) {
                final var symbol = s.names.get(name);
                if (symbol != null) {
                    return symbol;
                }
                s = s.parent;
            }
            return null;
        }
    }
    public static Analysis check(SourceFile file, List<SourceFile> siblings, JavaClasses classes, List<AxlDiagnostic> diagnostics) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(classes, "classes");
        Nulls.param(diagnostics, "diagnostics");
        final var checker = new Checker(file, siblings, classes);
        checker.run();
        diagnostics.addAll(checker.diagnostics);
        return new Analysis(checker.mutableRefs, checker.implicitIt, checker.stableNames, checker.staticNames,
                checker.fieldNames, checker.mapResultTypes, checker.superOwners, checker.spreads, checker.tryLambdas,
                checker.lambdaTypes, checker.overloadLabels);
    }
    private static boolean isNullConstant(Expr.Cond c) {
        final var constant = c.constant();
        return constant != null && constant.text().equals("null");
    }
    /**
     * A lone `attempt` whose handler does something, a call or a `throw`, is a statement: `{ -> attempt
     * conn.commit() else e -> log(e) }` is the body of a Runnable. In a pipe stage that gives a value, such
     * as `map`, it is the value instead.
     */
    public static boolean isAttemptStatement(Expr e, boolean valueStage) {
        Nulls.param(e, "e");
        final var inner = unparenthesized(e);
        if (valueStage || !(inner instanceof Expr.Attempt inner$1)) {
            return false;
        }
        final var handler = unparenthesized(inner$1.handler());
        return handler instanceof Expr.Call handler$2 || handler instanceof Expr.GenericNew handler$3 || handler instanceof Expr.Throw handler$4;
    }
    /**
     * A lone `when` whose branches run calls or statements is a statement: `{ x -> when (x) { is Circle -> draw(x) else ->
     * skip(x) } }` is the body of a Consumer. In a pipe stage that gives a value, or when a branch ends with a value that does
     * nothing on its own, such as `"low"`, it is the value.
     */
    public static boolean isWhenStatement(Expr e, boolean valueStage) {
        Nulls.param(e, "e");
        final var inner = unparenthesized(e);
        return !valueStage && inner instanceof Expr.When inner$1 && (inner$1.arms().stream().allMatch(a -> runsStatements(a.body())));
    }
    /** A lone `if` whose branches end with values, `{ x -> if (x > 0) { "a" } else { "b" } }`, is the value as a lone `when` is. */
    public static boolean isIfValue(List<Stmt> body, boolean valueStage) {
        Nulls.param(body, "body");
        final var values = (body.size() == 1 ? Whens.ifValues(body.getFirst()) : null);
        return values != null && (valueStage || !(Nulls.stream(values).allMatch(v -> runsStatements(List.of(v)))));
    }
    private static boolean runsStatements(List<Stmt> body) {
        final var last = (body.isEmpty() ? null : body.getLast());
        if (!(last instanceof Stmt.ExprStmt last$1)) {
            return true;
        }
        final var value = unparenthesized(last$1.expr());
        final var call = value instanceof Expr.Call value$2 && Character.isLowerCase(value$2.name().charAt(0));
        return call || value instanceof Expr.Throw value$3 || value instanceof Expr.Attempt value$4 || isWhenStatement(value, false);
    }
    /** An `if` or `when` with an `Ok(...)` or `Err(...)` branch, also in an `else if` or a nested `if`. */
    private static boolean buildsResult(Expr e) {
        final var inner = unparenthesized(e);
        if (inner instanceof Expr.Conditional inner$1) {
            return isResultCall(inner$1.then()) || isResultCall(inner$1.otherwise()) || buildsResult(inner$1.then()) ||
                    buildsResult(inner$1.otherwise());
        }
        if (inner instanceof Expr.When inner$2) {
            return inner$2.arms().stream().anyMatch(a -> armBuildsResult(a));
        }
        return false;
    }
    private static boolean armBuildsResult(Expr.Arm arm) {
        final var last = (arm.body().isEmpty() ? null : arm.body().getLast());
        return last instanceof Stmt.ExprStmt last$1 && (isResultCall(last$1.expr()) || buildsResult(last$1.expr()));
    }
    private static boolean isResultCall(Expr e) {
        final var inner = unparenthesized(e);
        return inner instanceof Expr.Call inner$1 && inner$1.target() == null && (inner$1.name().equals("Ok") || inner$1.name().equals("Err"));
    }
    /** The index of the first label that does not name the parameter at its place, or -1 when every label does. */
    private static int labelProblem(List<Expr.@Nullable Label> labels, LabelTarget target) {
        var i = 0;
        while (i < labels.size()) {
            final var label = labels.get(i);
            if (label != null && (i >= target.names().size() || !label.name().equals(target.names().get(i)))) {
                return i;
            }
            i += 1;
        }
        return -1;
    }
    private static boolean isTypeDecl(Decl decl) {
        return decl instanceof Decl.DataClass decl$1 || decl instanceof Decl.Interface decl$2 || decl instanceof Decl.ClassDecl decl$3 || decl instanceof Decl.EnumDecl decl$4;
    }
    /** The method of `Object` with the same parameters whose name is one letter or the case away from the method's, or null. */
    private static @Nullable String objectMethodLike(Decl.Function m) {
        final var type = (m.params().size() == 1 ? m.params().getFirst().type() : null);
        final var takesObject = type != null && (java.util.Objects.equals(type.name(), "Object") || java.util.Objects.equals(type.name(), "java.lang.Object"));
        final List<String> candidates = (m.params().isEmpty() ? List.of("toString", "hashCode") : (takesObject ? List.of("equals") : List.of()));
        return Nulls.first(candidates.stream().filter(c -> !c.equals(m.name()) && (c.equalsIgnoreCase(m.name()) || oneEditApart(c, m.name()))).iterator());
    }
    /** Whether one letter changed, added or removed turns one name into the other. */
    private static boolean oneEditApart(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) {
            return false;
        }
        var i = 0;
        while (i < a.length() && i < b.length() && Nulls.same(a.charAt(i), b.charAt(i))) {
            i += 1;
        }
        return rest(a, i + 1).equals(rest(b, i + 1)) || rest(a, i + 1).equals(rest(b, i)) || rest(a, i).equals(rest(b, i + 1));
    }
    private static String rest(String s, int from) {
        return (from >= s.length() ? "" : s.substring(from));
    }
    private static boolean isMain(Decl.Function f) {
        return f.name().equals("main") && f.params().isEmpty() && f.returnType() == null && !f.isPrivate();
    }
    private static boolean isConstant(Expr e) {
        switch (e) {
            case Expr.Literal e$1 -> {
                return true;
            }
            case Expr.Name e$2 -> {
                return true;
            }
            case Expr.Member e$3 -> {
                return !e$3.safe() && isConstant(e$3.target());
            }
            case Expr.ClassLiteral e$4 -> {
                return true;
            }
            case Expr.Unary e$5 -> {
                return isConstant(e$5.operand());
            }
            case Expr.Binary e$6 -> {
                return isConstant(e$6.left()) && isConstant(e$6.right());
            }
            case Expr.Paren e$7 -> {
                return isConstant(e$7.inner());
            }
            default -> {
                return false;
            }
        }
    }
    private static boolean isNull(Expr e) {
        final var inner = unparenthesized(e);
        return inner instanceof Expr.Literal inner$1 && inner$1.text().equals("null");
    }
    private static String notNullable(String name, TypeRef type) {
        return "`" + name + "` is declared as `" + type.name() + "`, which does not allow null; declare it as `" + type.name() + "?`";
    }
    private static Expr unparenthesized(Expr e) {
        return (e instanceof Expr.Paren e$1 ? unparenthesized(e$1.inner()) : e);
    }
    /** A name or a literal, which a message can show as written. */
    private static boolean isPlain(Expr e) {
        return e instanceof Expr.Name e$1 || e instanceof Expr.Literal e$2;
    }
    private static String plainText(Expr e) {
        return (e instanceof Expr.Name e$1 ? e$1.name() : (e instanceof Expr.Literal e$2 ? e$2.text() : ""));
    }
    /** Whether an expression can stand as a statement: it calls something or creates an object. */
    private static boolean doesSomething(Expr e) {
        switch (e) {
            case Expr.Paren e$1 -> {
                return doesSomething(e$1.inner());
            }
            case Expr.Binary e$2 -> {
                return (e$2.op().equals("&&") || e$2.op().equals("||")) && doesSomething(e$2.right());
            }
            case Expr.Elvis e$3 -> {
                return doesSomething(e$3.right());
            }
            case Expr.Member e$4 -> {
                return true;
            }
            case Expr.Call e$5 -> {
                return true;
            }
            case Expr.GenericNew e$6 -> {
                return true;
            }
            case Expr.Try e$7 -> {
                return true;
            }
            case Expr.Pipe e$8 -> {
                return true;
            }
            case Expr.Throw e$9 -> {
                return true;
            }
            case Expr.When e$10 -> {
                return true;
            }
            case Expr.Attempt e$11 -> {
                return true;
            }
            case Expr.NotNull e$12 -> {
                return true;
            }
            case Expr.Lambda e$13 -> {
                return true;
            }
            default -> {
                return false;
            }
        }
    }
    private static List<Decl.Function> functionsNamed(List<Decl.Function> functions, Expr.Call c) {
        return functions.stream().filter(f -> f.name().equals(c.name()) && Decl.takes(f, c.args().size())).toList();
    }
    private static List<Decl.Function> functionsIn(List<Decl> decls) {
        final var result = new ArrayList<Decl.Function>();
        for (final var decl : decls) {
            if (decl instanceof Decl.Function decl$1) {
                result.add(decl$1);
            }
        }
        return result;
    }
    private static boolean returnsResult(Decl.@Nullable Function f) {
        if (f == null) {
            return false;
        }
        final var type = f.returnType();
        return type != null && !type.nullable() && isResult(type);
    }
    private static boolean isResult(TypeRef type) {
        return type.name().equals("Result") || type.name().equals("axl.lang.Result");
    }
    private static boolean hasSafeStep(Expr e) {
        switch (e) {
            case Expr.Member e$1 -> {
                return e$1.safe() || hasSafeStep(e$1.target());
            }
            case Expr.Call e$2 -> {
                final var target = e$2.target();
                return e$2.safe() || (target != null && hasSafeStep(target));
            }
            default -> {
                return false;
            }
        }
    }
    private static boolean mentionsIt(List<Stmt> list) {
        for (final var stmt : list) {
            if (ItFinder.usesIt(stmt)) {
                return true;
            }
        }
        return false;
    }
    private static boolean isJavaIdentifier(String name) {
        if (name.isEmpty() || !Character.isJavaIdentifierStart(name.charAt(0))) {
            return false;
        }
        var i = 0;
        while (i < name.length()) {
            if (!Character.isJavaIdentifierPart(name.charAt(i)) || name.charAt(i) == 36) {
                return false;
            }
            i += 1;
        }
        return true;
    }
}
