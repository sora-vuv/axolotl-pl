package org.axl.compiler.check;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.axl.compiler.JavaClasses;
import org.axl.compiler.JavaClasses.OverridableMethod;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.ast.TypeRef;
import org.axl.compiler.check.Implementations.Overridable;

@NullMarked public final class Overrides {
    private Overrides() {}
    private static final Map<String, String> PRIMITIVES = Map.of("Int", "int", "Long", "long", "Boolean", "boolean", "Double", "double",
            "Float", "float");
    private static final Map<String, String> BOXES = Map.of("Int", "Integer", "Long", "Long", "Boolean", "Boolean", "Double", "Double",
            "Float", "Float");
    private static final Map<String, String> ARRAYS = Map.of("ByteArray", "byte[]", "CharArray", "char[]");
    private static final Set<String> JAVA_PRIMITIVES = Set.of("int", "long", "boolean", "double", "float", "char", "byte", "short");
    private static final Set<String> NARROW_PRIMITIVES = Set.of("Char", "Byte", "Short");
    private static final String SILENCE = "`@SuppressWarnings(\"AXL001\")`";
    /**
     * A method of a Java class or interface, with the supertype written in the class that it comes through; boxes: that is a
     * generic interface, whose type variables the class's methods take as boxes, `Integer` where `Int` is written.
     */
    public record JavaMethod(OverridableMethod method, TypeRef through, boolean boxes) {
        /** Creates the record, checking the values of its fields. */
        public JavaMethod {
            Nulls.param(method, "method");
            Nulls.param(through, "through");
        }
        /**
         * Returns a copy with {@code method} set to the given value.
         *
         * @param method the new value
         * @return the copy
         */
        public JavaMethod withMethod(OverridableMethod method) {
            return new JavaMethod(method, through, boxes);
        }
        /**
         * Returns a copy with {@code through} set to the given value.
         *
         * @param through the new value
         * @return the copy
         */
        public JavaMethod withThrough(TypeRef through) {
            return new JavaMethod(method, through, boxes);
        }
        /**
         * Returns a copy with {@code boxes} set to the given value.
         *
         * @param boxes the new value
         * @return the copy
         */
        public JavaMethod withBoxes(boolean boxes) {
            return new JavaMethod(method, through, boxes);
        }
    }
    /** The methods a class can override of the Java classes and interfaces among its supertypes; not those of the build's types. */
    public static List<JavaMethod> javaMethods(SourceFile file, List<SourceFile> siblings, JavaClasses classes, List<TypeRef> supertypes) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(classes, "classes");
        Nulls.param(supertypes, "supertypes");
        final var result = new ArrayList<JavaMethod>();
        for (final var type : supertypes) {
            if (Implementations.typeNamed(file, siblings, type.name()) == null) {
                final var library = Libraries.classNamed(file, classes, type.name());
                if (library != null) {
                    final var boxes = !type.args().isEmpty() && library.shape().isInterface();
                    for (final var m : classes.overridable(library.name())) {
                        result.add(new JavaMethod(m, type, boxes));
                    }
                }
            }
        }
        return result;
    }
    /**
     * Whether the method overrides one of the Java methods: the name and the parameter types, where a type variable of the
     * Java method takes any class unless the class declares another method of that name and as many parameters, which the
     * type arguments would tell apart.
     */
    public static boolean overridesJava(Decl.Function f, List<JavaMethod> methods, List<Decl.Function> own, List<Decl.TypeParam> typeParams) {
        Nulls.param(f, "f");
        Nulls.param(methods, "methods");
        Nulls.param(own, "own");
        Nulls.param(typeParams, "typeParams");
        return overriddenJava(f, methods, own, typeParams) != null;
    }
    /**
     * The Java method the method overrides, see overridesJava; null when none. A `Character` is also the `char` of a Java
     * method, which has no type of its own in Axolotl, unless another method takes the class `Character` there.
     */
    public static @Nullable JavaMethod overriddenJava(Decl.Function f, List<JavaMethod> methods, List<Decl.Function> own, List<Decl.TypeParam> typeParams) {
        Nulls.param(f, "f");
        Nulls.param(methods, "methods");
        Nulls.param(own, "own");
        Nulls.param(typeParams, "typeParams");
        if (f.isPrivate()) {
            return null;
        }
        final var loose = (Nulls.first(own.stream().filter(o -> o.name().equals(f.name()) && o.params().size() == f.params().size()).skip(1).iterator())) == null;
        final var exact = Nulls.first(methods.stream().filter(m -> java.util.Objects.equals(m.method().name(), f.name()) && sameParameters(f, m, typeParams, loose, false)).iterator());
        return Nulls.or(exact, () -> (Nulls.first(methods.stream().filter(m -> java.util.Objects.equals(m.method().name(), f.name()) && sameParameters(f, m, typeParams, loose, true)).iterator())));
    }
    /** The parameters of the method that are the `char` of the Java method it overrides, which are written `Character`. */
    public static Set<String> charParameters(Decl.Function f, JavaMethod inherited) {
        Nulls.param(f, "f");
        Nulls.param(inherited, "inherited");
        final var result = new HashSet<String>();
        var i = 0;
        while (i < f.params().size()) {
            if (java.util.Objects.equals(inherited.method().parameters().get(i), "char") && isCharacter(f.params().get(i).type())) {
                result.add(f.params().get(i).name());
            }
            i += 1;
        }
        return result;
    }
    /** Whether the method gives the `char` of the Java method it overrides, written `Character`. */
    public static boolean givesChar(Decl.Function f, JavaMethod inherited) {
        Nulls.param(f, "f");
        Nulls.param(inherited, "inherited");
        return java.util.Objects.equals(inherited.method().result(), "char") && isCharacter(f.returnType());
    }
    private static boolean isCharacter(@Nullable TypeRef type) {
        return type != null && type.name().equals("Character") && !type.nullable();
    }
    /**
     * The warning for a public method of a class that overrides nothing although a Java supertype has a method of the same
     * name and as many parameters of other types, or a method with the same parameters whose name is the case or one or two
     * letters away; null when there is none. Methods with annotations, which frameworks call, those the build's
     * interfaces ask for, and overloads the class declares get none. Nor does a method whose result could not override
     * the near one, or a getter next to its plural, as `getValue` and `getValues` of Java APIs.
     */
    public static @Nullable String nearMiss(Decl.Function f, List<JavaMethod> methods, List<Decl.Function> own, List<Decl.TypeParam> typeParams,
            Overridable fromBuild) {
        Nulls.param(f, "f");
        Nulls.param(methods, "methods");
        Nulls.param(own, "own");
        Nulls.param(typeParams, "typeParams");
        Nulls.param(fromBuild, "fromBuild");
        if (f.isPrivate() || !f.annotations().isEmpty() || fromBuild.values().contains(f.name()) ||
                (fromBuild.methods().stream().anyMatch(m -> m.method().name().equals(f.name()))) ||
                overridesJava(f, methods, own, typeParams)) {
            return null;
        }
        final var arity = f.params().size();
        final var sameName = methods.stream().filter(m -> java.util.Objects.equals(m.method().name(), f.name()) && m.method().parameters().size() == arity).toList();
        if (!sameName.isEmpty()) {
            final var single = sameName.size() == 1 && (Nulls.first(own.stream().filter(o -> o.name().equals(f.name())).skip(1).iterator())) == null;
            if (!single || (methods.stream().anyMatch(m -> java.util.Objects.equals(m.method().name(), f.name()) && m.method().parameters().size() != arity))) {
                return null;
            }
            final var meant = sameName.getFirst();
            return "`" + f.name() + "` overrides nothing: `" + simpleName(meant.through().name()) + "` has `" + shown(meant.method()) +
                    "`, with other parameter types; declare the same types to override it, or write " +
                    SILENCE +
                    " on the method when it is not meant to";
        }
        if (methods.stream().anyMatch(m -> java.util.Objects.equals(m.method().name(), f.name()))) {
            return null;
        }
        final var close = Nulls.first(methods.stream().filter(m -> m.method().parameters().size() == arity && closeNames(m.method().name(), f.name()) &&
                (own.stream().noneMatch(o -> o.name().equals(m.method().name()))) &&
                sameParameters(f, m, typeParams, true, true) &&
                resultFits(f, m, typeParams) &&
                !(givesValue(f) && plural(m.method().name(), f.name())))
                .iterator());
        return (close == null ? null : "`" + f.name() + "` overrides nothing, and `" + simpleName(close.through().name()) +
                "` has `" +
                close.method().name() +
                "` with the same parameters; did you mean `" +
                close.method().name() +
                "`? If not, " +
                SILENCE +
                " on the method turns this warning off");
    }
    /**
     * Whether the method's result could override the Java method's: not a value for `void` or none for a value, and the
     * same type where the Java method gives a primitive or an array, which an override cannot change. A class may be a
     * subtype of another, so only a primitive is known not to fit a class; an unknown result fits.
     */
    private static boolean resultFits(Decl.Function f, JavaMethod inherited, List<Decl.TypeParam> typeParams) {
        final var result = inherited.method().result();
        final var type = f.returnType();
        if (result.isEmpty()) {
            return true;
        }
        if (type == null) {
            return f.exprBody() != null || java.util.Objects.equals(result, "void");
        }
        final var written = erasedName(type, f.typeParams(), typeParams);
        if (java.util.Objects.equals(result, "void") || written == null) {
            return !java.util.Objects.equals(result, "void");
        }
        if (result.endsWith("[]")) {
            return java.util.Objects.equals(written, simpleName(result));
        }
        if (JAVA_PRIMITIVES.contains(result)) {
            return java.util.Objects.equals(written, result) || NARROW_PRIMITIVES.contains(written) || (java.util.Objects.equals(result, "char") && java.util.Objects.equals(written, "Character"));
        }
        return !PRIMITIVES.containsValue(written) || inherited.boxes();
    }
    /** Whether the method gives a value: one written with a result type or as `= expression`. */
    private static boolean givesValue(Decl.Function f) {
        return f.returnType() != null || f.exprBody() != null;
    }
    /** `getValues` for `getValue`, or `getBoxes` for `getBox`, either way round. */
    private static boolean plural(String a, String b) {
        final var one = (a.length() < b.length() ? a : b);
        final var many = (a.length() < b.length() ? b : a);
        return many.startsWith(one) && ((many.length() == one.length() + 1 && many.endsWith("s")) ||
                (many.length() == one.length() + 2 && many.endsWith("es")));
    }
    private static boolean sameParameters(Decl.Function f, JavaMethod inherited, List<Decl.TypeParam> typeParams, boolean loose, boolean chars) {
        final var m = inherited.method();
        if (m.parameters().size() != f.params().size()) {
            return false;
        }
        var i = 0;
        while (i < f.params().size()) {
            final var written = parameterName(f, i, typeParams);
            if (written == null) {
                return false;
            }
            if (m.typeVariables().get(i)) {
                if (!loose || (PRIMITIVES.containsValue(written) && !inherited.boxes())) {
                    return false;
                }
            } else if (!java.util.Objects.equals(written, simpleName(m.parameters().get(i))) && !(chars && java.util.Objects.equals(m.parameters().get(i), "char") && isCharacter(f.params().get(i).type()))) {
                return false;
            }
            i += 1;
        }
        return true;
    }
    /** The simple name of the erased Java type of a parameter, `String[]` for a `vararg` of strings; null when unknown. */
    private static @Nullable String parameterName(Decl.Function f, int index, List<Decl.TypeParam> typeParams) {
        final var param = f.params().get(index);
        final var type = param.type();
        if (type == null) {
            return null;
        }
        if (f.vararg() && index == f.params().size() - 1) {
            final var element = (type.args().isEmpty() ? null : type.args().getFirst());
            final var name = (element == null ? null : erasedName(element, f.typeParams(), typeParams));
            return (name == null ? null : name + "[]");
        }
        return erasedName(type, f.typeParams(), typeParams);
    }
    private static @Nullable String erasedName(TypeRef type, List<Decl.TypeParam> own, List<Decl.TypeParam> outer) {
        for (final var p : own) {
            if (p.name().equals(type.name())) {
                final var bound = p.bound();
                return (bound == null ? "Object" : erasedName(bound, List.of(), outer));
            }
        }
        for (final var p : outer) {
            if (p.name().equals(type.name())) {
                final var bound = p.bound();
                return (bound == null ? "Object" : erasedName(bound, List.of(), List.of()));
            }
        }
        if (type.name().equals(TypeRef.ANY)) {
            return null;
        }
        final var array = ARRAYS.get(type.name());
        if (array != null) {
            return array;
        }
        final var primitive = PRIMITIVES.get(type.name());
        if (primitive != null) {
            return (type.nullable() ? BOXES.get(type.name()) : primitive);
        }
        return simpleName(type.name());
    }
    /** `java.util.Map.Entry[]` as `Entry[]`. */
    private static String simpleName(String name) {
        final var brackets = name.indexOf("[");
        final var base = (brackets < 0 ? name : name.substring(0, brackets));
        final var suffix = (brackets < 0 ? "" : name.substring(brackets));
        return base.substring(base.lastIndexOf(".") + 1) + suffix;
    }
    private static String shown(OverridableMethod m) {
        return m.name() + "(" + String.join(", ", Nulls.stream(m.parameters()).map(Nulls.nonNull(p -> simpleName(p))).toList()) + ")";
    }
    /** The case apart, or one edit apart, or two for names longer than four letters; a swap of neighbours is one edit. */
    private static boolean closeNames(String a, String b) {
        final var x = a.toLowerCase();
        final var y = b.toLowerCase();
        return distance(x, y) <= ((Math.min(x.length(), y.length()) > 4 ? 2 : 1));
    }
    private static int distance(String a, String b) {
        var before = new ArrayList<Integer>();
        var row = new ArrayList<Integer>();
        var j = 0;
        while (j <= b.length()) {
            row.add(j);
            j += 1;
        }
        var i = 1;
        while (i <= a.length()) {
            final var next = new ArrayList<Integer>();
            next.add(i);
            j = 1;
            while (j <= b.length()) {
                final var cost = (Nulls.same(a.charAt(i - 1), b.charAt(j - 1)) ? 0 : 1);
                var d = Math.min(Math.min(row.get(j) + 1, next.get(j - 1) + 1), row.get(j - 1) + cost);
                if (i > 1 && j > 1 && Nulls.same(a.charAt(i - 1), b.charAt(j - 2)) && Nulls.same(a.charAt(i - 2), b.charAt(j - 1))) {
                    d = Math.min(d, before.get(j - 2) + 1);
                }
                next.add(d);
                j += 1;
            }
            before = row;
            row = next;
            i += 1;
        }
        return row.get(b.length());
    }
}
