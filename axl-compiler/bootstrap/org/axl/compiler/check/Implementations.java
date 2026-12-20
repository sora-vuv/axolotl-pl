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
import org.axl.compiler.ast.TypeRef;

@NullMarked public final class Implementations {
    private Implementations() {}
    public record Mismatch(Pos pos, String message) {
        /** Creates the record, checking the values of its fields. */
        public Mismatch {
            Nulls.param(pos, "pos");
            Nulls.param(message, "message");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Mismatch withPos(Pos pos) {
            return new Mismatch(pos, message);
        }
        /**
         * Returns a copy with {@code message} set to the given value.
         *
         * @param message the new value
         * @return the copy
         */
        public Mismatch withMessage(String message) {
            return new Mismatch(pos, message);
        }
    }
    /** A value a type gives, with where it is declared. */
    public record Given(Pos pos, @Nullable TypeRef type) {
        /** Creates the record, checking the values of its fields. */
        public Given {
            Nulls.param(pos, "pos");
        }
        /**
         * Returns a copy with {@code pos} set to the given value.
         *
         * @param pos the new value
         * @return the copy
         */
        public Given withPos(Pos pos) {
            return new Given(pos, type);
        }
        /**
         * Returns a copy with {@code type} set to the given value.
         *
         * @param type the new value
         * @return the copy
         */
        public Given withType(@Nullable TypeRef type) {
            return new Given(pos, type);
        }
    }
    /** An interface a type implements, with the types it writes for the interface's type parameters. */
    public record Implemented(Decl.Interface iface, List<TypeRef> args) {
        /** Creates the record, checking the values of its fields. */
        public Implemented {
            Nulls.param(iface, "iface");
            Nulls.elements(args, "args");
        }
        /**
         * Returns a copy with {@code iface} set to the given value.
         *
         * @param iface the new value
         * @return the copy
         */
        public Implemented withIface(Decl.Interface iface) {
            return new Implemented(iface, args);
        }
        /**
         * Returns a copy with {@code args} set to the given value.
         *
         * @param args the new value
         * @return the copy
         */
        public Implemented withArgs(List<TypeRef> args) {
            return new Implemented(iface, args);
        }
    }
    /** A method of an interface the type implements, or of the type itself when from is null. */
    public record Inherited(Decl.Function method, @Nullable Implemented from) {
        /** Creates the record, checking the values of its fields. */
        public Inherited {
            Nulls.param(method, "method");
        }
        /**
         * Returns a copy with {@code method} set to the given value.
         *
         * @param method the new value
         * @return the copy
         */
        public Inherited withMethod(Decl.Function method) {
            return new Inherited(method, from);
        }
        /**
         * Returns a copy with {@code from} set to the given value.
         *
         * @param from the new value
         * @return the copy
         */
        public Inherited withFrom(@Nullable Implemented from) {
            return new Inherited(method, from);
        }
    }
    public static List<Mismatch> check(SourceFile file, List<SourceFile> siblings, JavaClasses classes) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(classes, "classes");
        final var problems = new ArrayList<Mismatch>();
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.DataClass decl$1) {
                implementer(file, siblings, classes, decl$1, withMethods(fieldsOf(decl$1.fields()), decl$1.methods()), decl$1.supertypes(), problems);
            } else if (decl instanceof Decl.ClassDecl decl$2) {
                implementer(file, siblings, classes, decl$2, propertiesOf(decl$2), decl$2.supertypes(), problems);
            } else if (decl instanceof Decl.EnumDecl decl$3) {
                implementer(file, siblings, classes, decl$3, withMethods(fieldsOf(decl$3.fields()), decl$3.methods()), decl$3.supertypes(), problems);
            }
        }
        return problems;
    }
    private static void implementer(SourceFile file, List<SourceFile> siblings, JavaClasses classes, Decl decl, Map<String, Given> given,
            List<TypeRef> supertypes, List<Mismatch> problems) {
        final var seen = new HashSet<String>();
        final var all = interfaces(file, siblings, supertypes, new HashSet<String>());
        final var inherited = new ArrayList<Inherited>();
        for (final var i : all) {
            for (final var method : i.iface().methods()) {
                if (!method.isPrivate()) {
                    inherited.add(new Inherited(method, i));
                }
            }
        }
        for (final var implemented : all) {
            final var iface = implemented.iface();
            for (final var member : iface.members()) {
                final var required = substitute(Nulls.sure(member.type()), iface.typeParams(), implemented.args());
                final var field = given.get(member.name());
                if (!seen.add(member.name() + "/")) {
                } else if (field == null) {
                    problems.add(new Mismatch(decl.namePos(), "`" + decl.name() + "` does not give `val " + member.name() + ": " +
                            text(required) +
                            "`, which the interface `" +
                            iface.name() +
                            "` requires; add it to its " +
                            ((decl instanceof Decl.EnumDecl decl$1 ? "fields" : "parameters")) +
                            ", or compute it in a method `fn " +
                            member.name() +
                            "() -> " +
                            text(required) +
                            "`"));
                } else {
                    compare(new Resolver(file, siblings, classes), member.name(), field, required, iface, problems);
                }
            }
            for (final var method : iface.methods()) {
                final var key = method.name() + "/" + String.join(",", parameterTypes(new Inherited(method, implemented)));
                if (method.isPrivate() || !seen.add(key)) {
                } else {
                    final var hasDefault = inherited.stream().anyMatch(d -> hasBody(d.method()) && d.method().name().equals(method.name()) &&
                            sameParameters(d, new Inherited(method, implemented)));
                    implementation(new Resolver(file, siblings, classes), decl, methodsOf(decl), method, implemented, inherited, hasDefault, problems);
                }
            }
        }
    }
    /**
     * A type that implements a sealed interface of another package of the build: Java lets only the types of the
     * interface's package implement it.
     */
    public static List<Mismatch> foreignSealed(SourceFile file, List<SourceFile> siblings) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        final var problems = new ArrayList<Mismatch>();
        for (final var decl : file.decls()) {
            for (final var type : supertypesOf(decl)) {
                final var qualified = qualifiedName(file, type.name());
                for (final var sibling : siblings) {
                    for (final var other : sibling.decls()) {
                        if (qualified != null && other instanceof Decl.Interface other$1 && other$1.isSealed() && !samePackage(file, sibling) &&
                                java.util.Objects.equals(qualified, javaName(sibling, other$1))) {
                            problems.add(new Mismatch(type.pos(), "`" + other$1.name() + "` is sealed, so only the types of its package `" +
                                    Nulls.or(sibling.packageName(), () -> "") +
                                    "` can implement it; move `" +
                                    decl.name() +
                                    "` there, or implement an interface " +
                                    "that is not sealed"));
                        }
                    }
                }
            }
        }
        return problems;
    }
    private static List<TypeRef> supertypesOf(Decl decl) {
        switch (decl) {
            case Decl.DataClass decl$1 -> {
                return decl$1.supertypes();
            }
            case Decl.ClassDecl decl$2 -> {
                return decl$2.supertypes();
            }
            case Decl.Interface decl$3 -> {
                return decl$3.supertypes();
            }
            case Decl.EnumDecl decl$4 -> {
                return decl$4.supertypes();
            }
            default -> {
                return List.of();
            }
        }
    }
    /** The name with its package, as written or as an import gives it; null for a name of the file's own package. */
    private static @Nullable String qualifiedName(SourceFile file, String name) {
        if (name.contains(".")) {
            final var head = name.substring(0, name.indexOf("."));
            for (final var imp : file.imports()) {
                if (imp.kind() == Import.Kind.TYPE && java.util.Objects.equals(imp.simpleName(), head)) {
                    return imp.name() + name.substring(head.length());
                }
            }
            return name;
        }
        for (final var imp : file.imports()) {
            if (imp.kind() == Import.Kind.TYPE && java.util.Objects.equals(imp.simpleName(), name)) {
                return imp.name();
            }
        }
        return null;
    }
    /** The package-private holder beside an interface contains its file's private types. */
    public static final String PRIVATE_TYPES = "$Private";
    /** `app.Shape` for the type of the file `Shape.axl`, `app.Shapes.Shape` for one nested in the class of `Shapes.axl`. */
    public static String javaName(SourceFile file, Decl decl) {
        Nulls.param(file, "file");
        Nulls.param(decl, "decl");
        final var pkg = file.packageName();
        final var prefix = (pkg == null ? "" : pkg + ".");
        if (java.util.Objects.equals(decl.name(), file.className())) {
            return prefix + decl.name();
        }
        final var held = decl.isPrivate() && (file.decls().stream().anyMatch(d -> d instanceof Decl.Interface d$1 && d$1.name().equals(file.className())));
        return prefix + file.className() + ((held ? PRIVATE_TYPES : "")) + "." + decl.name();
    }
    private static List<Decl.Function> methodsOf(Decl decl) {
        switch (decl) {
            case Decl.ClassDecl decl$1 -> {
                return decl$1.methods();
            }
            case Decl.DataClass decl$2 -> {
                return decl$2.methods();
            }
            case Decl.EnumDecl decl$3 -> {
                return decl$3.methods();
            }
            default -> {
                return List.of();
            }
        }
    }
    /**
     * A class or data class gives a method with the name, as many parameters, and types that fit the interface's; it
     * inherits one that has a default, or overrides it by the same rules. A method of the name whose parameter types
     * Java tells apart is an overload when another method implements the interface's, or implements another method of
     * the interfaces; otherwise it is taken as the implementation, with the wrong types. The result may be a subtype of the
     * required one, as in Java.
     */
    private static void implementation(Resolver resolver, Decl c, List<Decl.Function> methods, Decl.Function method, Implemented implemented,
            List<Inherited> interfaceMethods, boolean hasDefault, List<Mismatch> problems) {
        final var iface = implemented.iface();
        final var named = methods.stream().filter(m -> m.name().equals(method.name()) && m.params().size() == method.params().size()).toList();
        final var matching = Nulls.first(named.stream().filter(m -> sameParameters(new Inherited(m, null), new Inherited(method, implemented))).iterator());
        final var own = (matching != null ? matching : Nulls.first(named.stream().filter(m -> interfaceMethods.stream().noneMatch(i ->
                i.method().name().equals(m.name()) && sameParameters(new Inherited(m, null), i)))
                .iterator()));
        final var declaredReturn = method.returnType();
        final @Nullable TypeRef required = (declaredReturn == null ? null : substitute(declaredReturn, iface.typeParams(), implemented.args()));
        final var property = (own == null && method.params().isEmpty() ? propertyNamed(c, method.name()) : null);
        if (own == null && property != null && c instanceof Decl.DataClass c$1) {
            final var type = property.type();
            if (required == null || (type != null && !resultFits(resolver, type, required, iface))) {
                problems.add(new Mismatch(property.pos(), "`" + property.name() + "` is `" + returnText(type) + "` here, but the interface `" +
                        iface.name() +
                        "` requires `" +
                        signature(method) +
                        "`"));
            }
            return;
        }
        if (own == null && hasDefault) {
            return;
        }
        if (own == null) {
            final var where = (c instanceof Decl.DataClass c$2 ? "add it in a body after the fields: `data class " + c$2.name() + "(...) : " + iface.name() + " { fn ... }`" :
                    (property != null && required != null ? "its property `" + property.name() + "` is a field, which gives no method; " +
                    "write the interface's member as `val " +
                    property.name() +
                    ": " +
                    text(required) +
                    "`, which the property gives" :
                    "add the method"));
            problems.add(new Mismatch(c.namePos(), "`" + c.name() + "` does not give `" + signature(method) + "`, which the interface `" +
                    iface.name() +
                    "` requires; " +
                    where));
            return;
        }
        if (own.isPrivate()) {
            final var does = (hasBody(method) ? "overrides" : "implements");
            problems.add(new Mismatch(own.namePos(), "`" + own.name() + "` " + does + " a method of the interface `" + iface.name() +
                    "`, so it cannot be private"));
        }
        final var givenReturn = own.returnType();
        if ((required == null && givenReturn != null) ||
                (required != null && (givenReturn == null || !resultFits(resolver, givenReturn, required, iface)))) {
            problems.add(new Mismatch(own.namePos(), "`" + own.name() + "` returns `" + returnText(givenReturn) + "` here, but the interface `" +
                    iface.name() +
                    "` requires `" +
                    signature(method) +
                    "`"));
        }
        if (own.vararg() != method.vararg()) {
            final var last = own.params().getLast();
            problems.add(new Mismatch(last.pos(), "the parameter `" + last.name() + "` is " + ((own.vararg() ? "" : "not ")) +
                    "`vararg` here, but the interface `" +
                    iface.name() +
                    "` requires `" +
                    signature(method) +
                    "`"));
        }
        final var compared = (own.vararg() == method.vararg() ? own.params().size() : own.params().size() - 1);
        var i = 0;
        while (i < compared) {
            final var givenParam = own.params().get(i).type();
            final var declaredParam = method.params().get(i).type();
            final @Nullable TypeRef requiredParam = (declaredParam == null ? null : substitute(declaredParam, iface.typeParams(), implemented.args()));
            if (givenParam != null && requiredParam != null && !parameterFits(resolver, requiredParam, givenParam, iface)) {
                problems.add(new Mismatch(own.params().get(i).pos(), "the parameter `" + own.params().get(i).name() + "` is `" +
                        text(givenParam) +
                        "` here, but the interface `" +
                        iface.name() +
                        "` requires `" +
                        signature(method) +
                        "`"));
            }
            i += 1;
        }
    }
    /** The field of a data class or an enum, or the parameter or property of a class, of that name. */
    private static Expr.@Nullable Param propertyNamed(Decl c, String name) {
        switch (c) {
            case Decl.DataClass c$1 -> {
                return Nulls.first(c$1.fields().stream().filter(f -> f.name().equals(name)).iterator());
            }
            case Decl.EnumDecl c$2 -> {
                return Nulls.first(c$2.fields().stream().filter(f -> f.name().equals(name)).iterator());
            }
            case Decl.ClassDecl c$3 -> {
                final var all = new ArrayList<Decl.Property>(c$3.parameters());
                all.addAll(c$3.properties());
                final var found = Nulls.first(all.stream().filter(p -> p.name().equals(name)).iterator());
                return (found == null ? null : new Expr.Param(found.namePos(), found.name(), found.type(), List.of()));
            }
            default -> {
                return null;
            }
        }
    }
    private static String signature(Decl.Function method) {
        final var params = new ArrayList<String>(method.params().stream().map(Nulls.nonNull(p -> p.name() + ": " + text(Nulls.sure(p.type())))).toList());
        if (method.vararg()) {
            final var last = method.params().getLast();
            params.set(params.size() - 1, "vararg " + last.name() + ": " + text(Decl.elementType(last)));
        }
        final var returnType = method.returnType();
        return "fn " + method.name() + "(" + String.join(", ", params) + ")" + ((returnType == null ? "" : " -> " + text(returnType)));
    }
    private static String returnText(@Nullable TypeRef type) {
        return (type == null ? "nothing" : text(type));
    }
    private static void compare(Resolver resolver, String name, Given field, TypeRef required, Decl.Interface iface, List<Mismatch> problems) {
        final var type = field.type();
        if (type != null && !resultFits(resolver, type, required, iface)) {
            problems.add(new Mismatch(field.pos(), "`" + name + "` is `" + text(type) + "` here, but the interface `" +
                    iface.name() +
                    "` requires `val " +
                    name +
                    ": " +
                    text(required) +
                    "`"));
        }
    }
    /** The values the interfaces of the build among the supertypes require. */
    public static List<Expr.Param> requiredValues(SourceFile file, List<SourceFile> siblings, List<TypeRef> supertypes) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(supertypes, "supertypes");
        final var values = new ArrayList<Expr.Param>();
        for (final var implemented : interfaces(file, siblings, supertypes, new HashSet<String>())) {
            values.addAll(implemented.iface().members());
        }
        return values;
    }
    /** {@code T} of {@code interface Repository<T>} is {@code User} in {@code class Users : Repository<User>}. */
    public static TypeRef substitute(TypeRef type, List<Decl.TypeParam> params, List<TypeRef> args) {
        Nulls.param(type, "type");
        Nulls.param(params, "params");
        Nulls.param(args, "args");
        if (params.isEmpty() || params.size() != args.size()) {
            return type;
        }
        var i = 0;
        while (i < params.size()) {
            if (params.get(i).name().equals(type.name()) && type.args().isEmpty()) {
                final var arg = args.get(i);
                return new TypeRef(type.pos(), arg.name(), arg.args(), arg.nullable() || type.nullable(), type.annotations());
            }
            i += 1;
        }
        final var substituted = type.args().stream().map(Nulls.asGiven(a -> substitute(a, params, args))).toList();
        return new TypeRef(type.pos(), type.name(), substituted, type.nullable(), type.annotations());
    }
    /**
     * A method an interface requires, with where it has a type variable, which Java boxes an `Int` for; method is null for
     * one of a Java interface.
     */
    public record RequiredMethod(String name, List<Boolean> boxedParams, boolean boxedResult, @Nullable Inherited method) {
        /** Creates the record, checking the values of its fields. */
        public RequiredMethod {
            Nulls.param(name, "name");
            Nulls.elements(boxedParams, "boxedParams");
        }
        /**
         * Returns a copy with {@code name} set to the given value.
         *
         * @param name the new value
         * @return the copy
         */
        public RequiredMethod withName(String name) {
            return new RequiredMethod(name, boxedParams, boxedResult, method);
        }
        /**
         * Returns a copy with {@code boxedParams} set to the given value.
         *
         * @param boxedParams the new value
         * @return the copy
         */
        public RequiredMethod withBoxedParams(List<Boolean> boxedParams) {
            return new RequiredMethod(name, boxedParams, boxedResult, method);
        }
        /**
         * Returns a copy with {@code boxedResult} set to the given value.
         *
         * @param boxedResult the new value
         * @return the copy
         */
        public RequiredMethod withBoxedResult(boolean boxedResult) {
            return new RequiredMethod(name, boxedParams, boxedResult, method);
        }
        /**
         * Returns a copy with {@code method} set to the given value.
         *
         * @param method the new value
         * @return the copy
         */
        public RequiredMethod withMethod(@Nullable Inherited method) {
            return new RequiredMethod(name, boxedParams, boxedResult, method);
        }
    }
    /** Whether the method of a class is the one required: the name, as many parameters, and the same types where known. */
    public static boolean isRequired(RequiredMethod r, Decl.Function f) {
        Nulls.param(r, "r");
        Nulls.param(f, "f");
        final var method = r.method();
        return r.name().equals(f.name()) && r.boxedParams().size() == f.params().size() &&
                (method == null || sameParameters(new Inherited(f, null), method));
    }
    /** The methods the interfaces among the supertypes require: those of the build and those of Java classes that can be read. */
    public static List<RequiredMethod> requiredMethods(SourceFile file, List<SourceFile> siblings, JavaClasses classes, List<TypeRef> supertypes) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(classes, "classes");
        Nulls.param(supertypes, "supertypes");
        final var result = new ArrayList<RequiredMethod>();
        for (final var implemented : interfaces(file, siblings, supertypes, new HashSet<String>())) {
            final var iface = implemented.iface();
            final var names = Nulls.stream(iface.typeParams()).map(Nulls.asGiven(p -> p.name())).toList();
            for (final var member : iface.members()) {
                result.add(new RequiredMethod(member.name(), List.of(), isTypeVariable(names, member.type()), null));
            }
            for (final var method : iface.methods()) {
                if (!method.isPrivate()) {
                    final var params = new ArrayList<Boolean>(Nulls.stream(method.params()).map(Nulls.nonNull(p -> isTypeVariable(names, p.type()))).toList());
                    if (method.vararg()) {
                        params.set(params.size() - 1, isTypeVariable(names, Decl.elementType(method.params().getLast())));
                    }
                    result.add(new RequiredMethod(method.name(), params, isTypeVariable(names, method.returnType()), new Inherited(method, implemented)));
                }
            }
        }
        for (final var type : supertypes) {
            if (!type.args().isEmpty() && interfaceNamed(file, siblings, type.name()) == null) {
                final var library = Libraries.classNamed(file, classes, type.name());
                if (library != null) {
                    for (final var shape : classes.methods(library.name())) {
                        result.add(new RequiredMethod(shape.name(), shape.typeVariables(), shape.typeVariable(), null));
                    }
                }
            }
        }
        return result;
    }
    private static boolean isTypeVariable(List<String> names, @Nullable TypeRef type) {
        return type != null && type.args().isEmpty() && names.contains(type.name());
    }
    /**
     * The fields of a data class that give a method whose result is a type variable, {@code val key: Int} for {@code fn key() -> K}
     * of {@code Keyed<Int>}. A record's accessor returns the type of its field and Java allows no second {@code key()}, so the
     * field is an {@code Integer} in Java.
     */
    public static Set<String> boxedFields(SourceFile file, List<SourceFile> siblings, JavaClasses classes, Decl.DataClass dataClass) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(classes, "classes");
        Nulls.param(dataClass, "dataClass");
        final var result = new HashSet<String>();
        final var required = requiredMethods(file, siblings, classes, dataClass.supertypes());
        for (final var field : dataClass.fields()) {
            final var type = field.type();
            final var boxes = required.stream().anyMatch(r -> r.name().equals(field.name()) && r.boxedParams().isEmpty() && r.boxedResult());
            if (boxes && type != null && !type.nullable() && type.args().isEmpty() && PRIMITIVES.contains(type.name())) {
                result.add(field.name());
            }
        }
        return result;
    }
    private static final Set<String> PRIMITIVES = Set.of("Int", "Long", "Boolean", "Float", "Double");
    /**
     * Whether Java gives the box of the result of the method of a type of the build: one that implements a method
     * whose result is a type variable, {@code e.key()} on {@code data class Entry(val key: Int) : Keyed<Int>}, or one an interface
     * declares so, {@code k.key()} on a {@code Keyed<Int>}.
     */
    public static boolean boxedResult(SourceFile file, List<SourceFile> siblings, JavaClasses classes, TypeRef type, String method, int arity) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(classes, "classes");
        Nulls.param(type, "type");
        Nulls.param(method, "method");
        final var found = typeNamed(file, siblings, type.name());
        if (found == null) {
            return false;
        }
        final var decl = found.decl();
        final var supertypes = (decl instanceof Decl.Interface decl$1 ? List.of(type) : supertypesOf(decl));
        return requiredMethods(found.file(), siblings, classes, supertypes).stream()
                .anyMatch(r -> r.name().equals(method) && r.boxedParams().size() == arity && r.boxedResult());
    }
    /** A declaration with the file that declares it. */
    public record Located(SourceFile file, Decl decl) {
        /** Creates the record, checking the values of its fields. */
        public Located {
            Nulls.param(file, "file");
            Nulls.param(decl, "decl");
        }
        /**
         * Returns a copy with {@code file} set to the given value.
         *
         * @param file the new value
         * @return the copy
         */
        public Located withFile(SourceFile file) {
            return new Located(file, decl);
        }
        /**
         * Returns a copy with {@code decl} set to the given value.
         *
         * @param decl the new value
         * @return the copy
         */
        public Located withDecl(Decl decl) {
            return new Located(file, decl);
        }
    }
    /** The data class, class or interface of the build a type name means in the file: its own, its package's or an imported one. */
    public static @Nullable Located typeNamed(SourceFile file, List<SourceFile> siblings, String name) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(name, "name");
        return located(file, siblings, name, false);
    }
    /** As typeNamed, an enum too. */
    public static @Nullable Located typeOrEnumNamed(SourceFile file, List<SourceFile> siblings, String name) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(name, "name");
        return located(file, siblings, name, true);
    }
    /** As typeNamed, an enum too when withEnums. */
    private static @Nullable Located located(SourceFile file, List<SourceFile> siblings, String name, boolean withEnums) {
        final var beside = file.className() + ".";
        if (name.startsWith(beside)) {
            for (final var decl : file.decls()) {
                if ((isImplementer(decl) || (withEnums && decl instanceof Decl.EnumDecl decl$1)) && !java.util.Objects.equals(decl.name(), file.className()) &&
                        java.util.Objects.equals(decl.name(), name.substring(beside.length()))) {
                    return new Located(file, decl);
                }
            }
        }
        final var qualified = qualifiedName(file, name);
        if (qualified == null) {
            for (final var decl : file.decls()) {
                if ((isImplementer(decl) || (withEnums && decl instanceof Decl.EnumDecl decl$2)) && java.util.Objects.equals(decl.name(), name)) {
                    return new Located(file, decl);
                }
            }
        }
        for (final var sibling : siblings) {
            for (final var decl : sibling.decls()) {
                if ((isImplementer(decl) || (withEnums && decl instanceof Decl.EnumDecl decl$3)) && ((qualified == null ? samePackage(file, sibling) && java.util.Objects.equals(decl.name(), name) :
                        java.util.Objects.equals(qualified, javaName(sibling, decl))))) {
                    return new Located(sibling, decl);
                }
            }
        }
        return null;
    }
    private static boolean isImplementer(Decl decl) {
        return decl instanceof Decl.DataClass decl$1 || decl instanceof Decl.ClassDecl decl$2 || decl instanceof Decl.Interface decl$3;
    }
    /** A method of an interface with a body is a default method; one without is required of each implementation. */
    public static boolean hasBody(Decl.Function f) {
        Nulls.param(f, "f");
        return f.exprBody() != null || f.body() != null;
    }
    /**
     * The supertypes, among those written, through which a type inherits a default method of the build with the name and
     * as many parameters: `super.add(x)` calls it as Java's `Notes.super.add(x)`.
     */
    public static List<TypeRef> defaultsThrough(SourceFile file, List<SourceFile> siblings, List<TypeRef> supertypes, String name, int arity) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(supertypes, "supertypes");
        Nulls.param(name, "name");
        final var result = new ArrayList<TypeRef>();
        for (final var type : supertypes) {
            final var reached = interfaces(file, siblings, List.of(type), new HashSet<String>());
            final var found = reached.stream().anyMatch(i -> Nulls.stream(i.iface().methods()).anyMatch(m -> hasBody(m) && !m.isPrivate() &&
                    java.util.Objects.equals(m.name(), name) &&
                    m.params().size() == arity));
            if (found) {
                result.add(type);
            }
        }
        return result;
    }
    /** What the interfaces require or give: the values, which are methods without parameters, and the methods. */
    public record Overridable(Set<String> values, List<Inherited> methods) {
        /** Creates the record, checking the values of its fields. */
        public Overridable {
            Nulls.elements(values, "values");
            Nulls.elements(methods, "methods");
        }
        /**
         * Returns a copy with {@code values} set to the given value.
         *
         * @param values the new value
         * @return the copy
         */
        public Overridable withValues(Set<String> values) {
            return new Overridable(values, methods);
        }
        /**
         * Returns a copy with {@code methods} set to the given value.
         *
         * @param methods the new value
         * @return the copy
         */
        public Overridable withMethods(List<Inherited> methods) {
            return new Overridable(values, methods);
        }
    }
    public static Overridable overridable(SourceFile file, List<SourceFile> siblings, List<TypeRef> supertypes) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(supertypes, "supertypes");
        final var values = new HashSet<String>();
        final var methods = new ArrayList<Inherited>();
        for (final var implemented : interfaces(file, siblings, supertypes, new HashSet<String>())) {
            final var iface = implemented.iface();
            for (final var member : iface.members()) {
                values.add(member.name());
            }
            for (final var method : iface.methods()) {
                if (!method.isPrivate()) {
                    methods.add(new Inherited(method, implemented));
                }
            }
        }
        return new Overridable(values, methods);
    }
    /** Whether the method implements or overrides one of the interfaces, so that Java gets `@Override`. */
    public static boolean overrides(Decl.Function f, Overridable overridable) {
        Nulls.param(f, "f");
        Nulls.param(overridable, "overridable");
        return (f.params().isEmpty() && overridable.values().contains(f.name())) ||
                (overridable.methods().stream().anyMatch(m -> m.method().name().equals(f.name()) && sameParameters(new Inherited(f, null), m)));
    }
    /**
     * Whether two methods take parameters Java does not tell apart: the same types once `?` and type arguments are left
     * out, with `Int?` as `Integer`, a type parameter of the method as its bound, and a type variable of an interface as the
     * type argument the implementing type writes, which Java boxes, so that `Int` there is `Integer` on both sides.
     */
    public static boolean sameParameters(Inherited a, Inherited b) {
        Nulls.param(a, "a");
        Nulls.param(b, "b");
        if (a.method().params().size() != b.method().params().size()) {
            return false;
        }
        final var aVariables = typeVariables(a);
        final var bVariables = typeVariables(b);
        var i = 0;
        while (i < a.method().params().size()) {
            final var boxed = aVariables.get(i) || bVariables.get(i);
            if (!erasedParameter(a, i, boxed).equals(erasedParameter(b, i, boxed))) {
                return false;
            }
            i += 1;
        }
        return true;
    }
    /** The parameter types as Java tells methods apart, see sameParameters, with a type variable of the interface boxed. */
    public static List<String> parameterTypes(Inherited m) {
        Nulls.param(m, "m");
        final var variables = typeVariables(m);
        final var result = new ArrayList<String>();
        var i = 0;
        while (i < m.method().params().size()) {
            result.add(erasedParameter(m, i, variables.get(i)));
            i += 1;
        }
        return result;
    }
    /** For each parameter, whether its type is a type variable of the interface. */
    private static List<Boolean> typeVariables(Inherited m) {
        final var from = m.from();
        final List<String> names = (from == null ? List.of() : from.iface().typeParams().stream().map(Nulls.nonNull(p -> p.name())).toList());
        return m.method().params().stream().map(Nulls.nonNull(p -> isTypeVariable(names, p.type()))).toList();
    }
    private static String erasedParameter(Inherited m, int index, boolean boxed) {
        final var type = m.method().params().get(index).type();
        if (type == null) {
            return "?";
        }
        final var from = m.from();
        final var seen = (from == null ? type : substitute(type, from.iface().typeParams(), from.args()));
        return erasedName(seen, m.method().typeParams(), boxed);
    }
    /** `Int` is `int` and `Int?` `Integer`, a type parameter its bound or `Object`, a class its simple name. */
    public static String erasedName(TypeRef type, List<Decl.TypeParam> typeParams, boolean boxed) {
        Nulls.param(type, "type");
        Nulls.param(typeParams, "typeParams");
        for (final var p : typeParams) {
            if (p.name().equals(type.name()) && type.args().isEmpty()) {
                final var bound = p.bound();
                return (bound == null ? "Object" : erasedName(bound, List.of(), false));
            }
        }
        final var simple = type.name().substring(type.name().lastIndexOf(".") + 1);
        final var name = (simple.equals("Integer") ? "Int" : simple);
        return (PRIMITIVES.contains(name) && (boxed || type.nullable() || !simple.equals(name)) ? "java.lang." + name : name);
    }
    /**
     * The interfaces among the supertypes declared in the file or in another file of the build in the
     * same package, with the interfaces they extend and the type arguments each gets.
     */
    private static List<Implemented> interfaces(SourceFile file, List<SourceFile> siblings, List<TypeRef> supertypes, Set<String> seen) {
        final var result = new ArrayList<Implemented>();
        for (final var type : supertypes) {
            final var decl = interfaceNamed(file, siblings, type.name());
            if (decl != null && seen.add(decl.name())) {
                result.add(new Implemented(decl, type.args()));
                final var parents = decl.supertypes().stream().map(Nulls.asGiven(p -> substitute(p, decl.typeParams(), type.args()))).toList();
                result.addAll(interfaces(file, siblings, parents, seen));
            }
        }
        return result;
    }
    private static Decl.@Nullable Interface interfaceNamed(SourceFile file, List<SourceFile> siblings, String name) {
        final var beside = file.className() + ".";
        if (name.startsWith(beside)) {
            for (final var decl : file.decls()) {
                if (decl instanceof Decl.Interface decl$1 && !decl$1.name().equals(file.className()) && decl$1.name().equals(name.substring(beside.length()))) {
                    return decl$1;
                }
            }
        }
        final var qualified = (name.contains(".") ? qualifiedName(file, name) : null);
        if (qualified != null) {
            for (final var sibling : siblings) {
                for (final var decl : sibling.decls()) {
                    if (decl instanceof Decl.Interface decl$2 && samePackage(file, sibling) && javaName(sibling, decl$2).equals(qualified)) {
                        return decl$2;
                    }
                }
            }
            return null;
        }
        for (final var decl : file.decls()) {
            if (decl instanceof Decl.Interface decl$3 && decl$3.name().equals(name)) {
                return decl$3;
            }
        }
        Decl.@Nullable Interface found = null;
        for (final var sibling : siblings) {
            for (final var decl : sibling.decls()) {
                if (decl instanceof Decl.Interface decl$4 && decl$4.name().equals(name) && samePackage(file, sibling)) {
                    if (found != null) {
                        return null;
                    }
                    found = decl$4;
                }
            }
        }
        return found;
    }
    private static boolean samePackage(SourceFile file, SourceFile other) {
        final var own = file.packageName();
        final var theirs = other.packageName();
        return (own == null ? theirs == null : java.util.Objects.equals(own, theirs));
    }
    /** What the subtype of a result is looked up with. */
    @SuppressWarnings("EffectivelyPrivate") private record Resolver(SourceFile file, List<SourceFile> siblings, JavaClasses classes) {}
    /**
     * A result may be a subtype of the required one, as in Java: `ClassName` for the `TypeName` its class implements. The type
     * arguments of a path through types of the build must match; a Java class is read from the classpath, and its type
     * arguments are left to javac.
     */
    private static boolean resultFits(Resolver resolver, TypeRef given, TypeRef required, Decl.Interface iface) {
        if (fits(given, required)) {
            return true;
        }
        if ((given.nullable() && !required.nullable()) || PRIMITIVES.contains(given.name()) || given.name().equals(required.name())) {
            return false;
        }
        return reaches(resolver, given, resolver.file(), required, homeOf(resolver, iface), 0);
    }
    /** The file of the build that declares the interface, or the file being checked. */
    private static SourceFile homeOf(Resolver resolver, Decl.Interface iface) {
        var home = resolver.file();
        for (final var candidate : resolver.siblings()) {
            if (candidate.decls().contains(iface)) {
                home = candidate;
            }
        }
        return home;
    }
    /**
     * Whether a parameter the class writes takes what the interface's method requires, each type read in its own file:
     * `Chains.Node` is the `Node` that `Chains.axl` writes.
     */
    private static boolean parameterFits(Resolver resolver, TypeRef wanted, TypeRef taken, Decl.Interface iface) {
        if (fits(wanted, taken)) {
            return true;
        }
        if (wanted.nullable() && !taken.nullable()) {
            return false;
        }
        return sameType(resolver, wanted, homeOf(resolver, iface), taken);
    }
    private static boolean sameType(Resolver resolver, TypeRef a, SourceFile aFile, TypeRef b) {
        if (a.args().size() != b.args().size()) {
            return false;
        }
        if (!a.name().equals(b.name())) {
            final var first = located(aFile, resolver.siblings(), a.name(), true);
            final var second = located(resolver.file(), resolver.siblings(), b.name(), true);
            if (first == null || second == null || !first.decl().equals(second.decl())) {
                return false;
            }
        }
        var i = 0;
        while (i < a.args().size()) {
            if (a.args().get(i).nullable() != b.args().get(i).nullable() || !sameType(resolver, a.args().get(i), aFile, b.args().get(i))) {
                return false;
            }
            i += 1;
        }
        return true;
    }
    /** Whether the type is the required one or has it among the supertypes it inherits, where each is read in its own file. */
    private static boolean reaches(Resolver resolver, TypeRef given, SourceFile givenFile, TypeRef required, SourceFile requiredFile, int depth) {
        if (depth > 16) {
            return false;
        }
        final var siblings = resolver.siblings();
        final var wanted = located(requiredFile, siblings, required.name(), true);
        final var own = located(givenFile, siblings, given.name(), true);
        if (own != null) {
            if (wanted == null && "Object".equals(required.name())) {
                return true;
            }
            if (wanted != null && own.decl().equals(wanted.decl())) {
                return required.args().isEmpty() || sameArgs(given.args(), required.args());
            }
            final var params = typeParamsOf(own.decl());
            for (final var parent : supertypesOf(own.decl())) {
                if (reaches(resolver, substitute(parent, params, given.args()), own.file(), required, requiredFile, depth + 1)) {
                    return true;
                }
            }
            return false;
        }
        if (wanted != null) {
            return false;
        }
        final var library = Libraries.classNamed(givenFile, resolver.classes(), given.name());
        final var target = Libraries.classNamed(requiredFile, resolver.classes(), required.name());
        return library != null && target != null && javaSubtype(resolver.classes(), library.name(), target.name(), depth);
    }
    /** Whether a reference of one Java class or interface can be passed to another, both named canonically. */
    public static boolean javaSubtype(JavaClasses classes, String name, String target) {
        Nulls.param(classes, "classes");
        Nulls.param(name, "name");
        Nulls.param(target, "target");
        return target.equals("java.lang.Object") || javaSubtype(classes, name, target, 0);
    }
    private static boolean javaSubtype(JavaClasses classes, String name, String target, int depth) {
        if (name.equals(target)) {
            return true;
        }
        final var shape = classes.shape(name);
        if (shape == null || depth > 16) {
            return false;
        }
        return Nulls.stream(shape.supertypes()).anyMatch(s -> javaSubtype(classes, s.name(), target, depth + 1));
    }
    private static List<Decl.TypeParam> typeParamsOf(Decl decl) {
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
    /** A value may be narrower than required, `String` for `String?`, but its type arguments must match. */
    private static boolean fits(TypeRef given, TypeRef required) {
        if (given.nullable() && !required.nullable()) {
            return false;
        }
        return given.name().equals(required.name()) && sameArgs(given.args(), required.args());
    }
    private static boolean sameArgs(List<TypeRef> given, List<TypeRef> required) {
        if (given.size() != required.size()) {
            return false;
        }
        var i = 0;
        while (i < given.size()) {
            final var a = given.get(i);
            final var b = required.get(i);
            if (a.nullable() != b.nullable() || !a.name().equals(b.name()) || !sameArgs(a.args(), b.args())) {
                return false;
            }
            i += 1;
        }
        return true;
    }
    private static Map<String, Given> fieldsOf(List<Expr.Param> fields) {
        final var given = new HashMap<String, Given>();
        for (final var f : fields) {
            given.put(f.name(), new Given(f.pos(), f.type()));
        }
        return given;
    }
    private static Map<String, Given> propertiesOf(Decl.ClassDecl c) {
        final var given = new HashMap<String, Given>();
        for (final var p : c.parameters()) {
            given.put(p.name(), new Given(p.namePos(), p.type()));
        }
        for (final var p : c.properties()) {
            given.put(p.name(), new Given(p.namePos(), p.type()));
        }
        return withMethods(given, c.methods());
    }
    /** A method without parameters gives the value as well. */
    private static Map<String, Given> withMethods(Map<String, Given> given, List<Decl.Function> methods) {
        for (final var m : methods) {
            if (m.params().isEmpty()) {
                given.put(m.name(), new Given(m.namePos(), m.returnType()));
            }
        }
        return given;
    }
    /** A type as it is written, {@code Map<String, Int?>}. */
    public static String text(TypeRef type) {
        Nulls.param(type, "type");
        final var args = type.args().stream().map(Nulls.asGiven(a -> text(a))).toList();
        final var written = (args.isEmpty() ? type.name() : type.name() + "<" + String.join(", ", args) + ">");
        return (type.nullable() ? written + "?" : written);
    }
}
