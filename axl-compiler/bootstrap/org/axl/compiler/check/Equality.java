package org.axl.compiler.check;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Set;
import org.axl.compiler.JavaClasses;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.ast.TypeRef;

/**
 * How `==` and `!=` compare. Numbers, booleans and characters that cannot be null, enum constants and `null` are compared
 * as Java's `==` does. Any other value is compared with `equals`, so that `a == b` holds for equal strings, data classes and
 * lists. A comparison of two values whose types the compiler does not know stays Java's `==`, where Error Prone reports the
 * objects that define their own `equals`.
 */
@NullMarked public final class Equality {
    public final SourceFile file;
    public final List<SourceFile> siblings;
    public final @Nullable JavaClasses classes;
    public final Set<String> variables;
    public Equality(SourceFile file, List<SourceFile> siblings, @Nullable JavaClasses classes, Set<String> variables) {
        Nulls.param(file, "file");
        Nulls.param(siblings, "siblings");
        Nulls.param(variables, "variables");
        this.file = file;
        this.siblings = siblings;
        this.classes = classes;
        this.variables = variables;
    }
    public Operand operand(Expr e, @Nullable TypeRef written) {
        Nulls.param(e, "e");
        final var inner = unparenthesized(e);
        if (inner instanceof Expr.Literal inner$1 && inner$1.text().equals("null")) {
            return Operand.NULL;
        }
        final var type = typed(inner, written);
        if (type == null) {
            return Operand.UNKNOWN;
        }
        final var name = canonical(type.name());
        if (isBasic(name)) {
            return (type.nullable() || isBoxed(type.name()) ? Operand.OBJECT : Operand.PRIMITIVE);
        }
        return (isEnum(name) ? Operand.ENUM : Operand.OBJECT);
    }
    /**
     * Whether one side is a boxed number, boolean or character that may be null and the other the same type that cannot be:
     * {@code counts.get(key) == 3} compares like {@code a != null && a == 3} and boxes nothing, which {@code equals} would.
     */
    public boolean comparesUnboxed(Expr left, @Nullable TypeRef leftWritten, Expr right, @Nullable TypeRef rightWritten) {
        Nulls.param(left, "left");
        Nulls.param(right, "right");
        final var leftType = typed(unparenthesized(left), leftWritten);
        final var rightType = typed(unparenthesized(right), rightWritten);
        if (leftType == null || rightType == null) {
            return false;
        }
        final var l = operand(left, leftWritten);
        final var r = operand(right, rightWritten);
        final var boxed = (l == Operand.OBJECT && r == Operand.PRIMITIVE ? leftType : Nulls.box((r == Operand.OBJECT && l == Operand.PRIMITIVE ? rightType : null)));
        if (boxed == null || !UNBOXED_PAIRS.contains(canonical(boxed.name()))) {
            return false;
        }
        final var boxedName = canonical(boxed.name());
        final var primitive = (Nulls.identical(boxed, leftType) ? right : left);
        final var primitiveName = canonical(((Nulls.identical(boxed, leftType) ? rightType : leftType)).name());
        return primitiveName.equals(boxedName) || widensTo(primitive, boxedName);
    }
    /** Whether the comparison calls `equals`: a value that has one, against anything but `null` and an enum constant. */
    public boolean byValue(Operand left, Operand right) {
        Nulls.param(left, "left");
        Nulls.param(right, "right");
        if (left == Operand.NULL || right == Operand.NULL || left == Operand.ENUM || right == Operand.ENUM) {
            return false;
        }
        return left == Operand.OBJECT || right == Operand.OBJECT;
    }
    /** Whether `equals` can be called on a value of this type: it is an object that is not null, and not a type variable. */
    public boolean callsEquals(@Nullable TypeRef type) {
        if (type == null || type.nullable() || variables.contains(type.name())) {
            return false;
        }
        final var name = canonical(type.name());
        return !isBasic(name) && !isArray(name);
    }
    /** Whether `===` has nothing to test: one side is a number, a boolean or a character that cannot be null. */
    public boolean hasNoIdentity(Expr left, @Nullable TypeRef leftWritten, Expr right, @Nullable TypeRef rightWritten) {
        Nulls.param(left, "left");
        Nulls.param(right, "right");
        return operand(left, leftWritten) == Operand.PRIMITIVE || operand(right, rightWritten) == Operand.PRIMITIVE;
    }
    /**
     * Why two values can never be equal, or null: types that are different and final (a `String` and an `Int`, a `Long?` and
     * an `Int`, two data classes), and arrays, whose `equals` is Java's `==`. Types the compiler does not know, interfaces
     * and type variables may be equal to anything.
     */
    public @Nullable String problem(String op, Expr left, @Nullable TypeRef leftWritten, Expr right, @Nullable TypeRef rightWritten) {
        Nulls.param(op, "op");
        Nulls.param(left, "left");
        Nulls.param(right, "right");
        if (!byValue(operand(left, leftWritten), operand(right, rightWritten))) {
            return null;
        }
        final var leftType = typed(unparenthesized(left), leftWritten);
        final var rightType = typed(unparenthesized(right), rightWritten);
        final var array = (leftType != null && isArray(canonical(leftType.name()))) || (rightType != null && isArray(canonical(rightType.name())));
        if (array) {
            return "`" + op + "` on arrays compares the arrays, not their elements; compare the elements with " +
                    "`java.util.Arrays.equals(a, b)`";
        }
        if (leftType == null || rightType == null) {
            return null;
        }
        final var ln = canonical(leftType.name());
        final var rn = canonical(rightType.name());
        if (ln.equals(rn) || !isFinal(ln) || !isFinal(rn) || widensTo(left, rn) || widensTo(right, ln)) {
            return null;
        }
        return "`" + op + "` cannot be applied to `" + shown(leftType) + "` and `" + shown(rightType) +
                "`: values of different types are never equal";
    }
    /** `5` beside a `Long?`, a `Float?` or a `Double?`: the number is written in that type. */
    public boolean widensTo(Expr e, String name) {
        Nulls.param(e, "e");
        Nulls.param(name, "name");
        if (!name.equals("Long") && !name.equals("Float") && !name.equals("Double")) {
            return false;
        }
        final var inner = unparenthesized(e);
        final var digits = (inner instanceof Expr.Unary inner$1 && inner$1.op().equals("-") ? unparenthesized(inner$1.operand()) : inner);
        return digits instanceof Expr.Literal digits$2 && digits$2.text().matches("[0-9][0-9_]*");
    }
    /** A character literal is a `Character`, which the inference of types leaves out. */
    private @Nullable TypeRef typed(Expr e, @Nullable TypeRef type) {
        if (type == null && e instanceof Expr.Literal e$1 && e$1.text().startsWith("'")) {
            return new TypeRef(e$1.pos(), "Character", List.of(), false, List.of());
        }
        return type;
    }
    /** The types that no other type's values equal: strings, numbers and booleans, and the data classes of the build. */
    private boolean isFinal(String name) {
        return name.equals("String") || isBasic(name) || declared(name) instanceof Decl.DataClass;
    }
    private boolean isEnum(String name) {
        final var decl = declared(name);
        if (decl != null) {
            return decl instanceof Decl.EnumDecl decl$1;
        }
        final var known = classes;
        if (known == null) {
            return false;
        }
        final var library = Libraries.classNamed(file, known, name);
        return library != null && !library.shape().constants().isEmpty();
    }
    /** The type of the build that the name stands for, or null for a type of the classpath. */
    private @Nullable Decl declared(String name) {
        if (variables.contains(name)) {
            return null;
        }
        if (name.contains(".")) {
            return Nulls.map(Implementations.typeOrEnumNamed(file, siblings, name), $n1 -> $n1.decl());
        }
        for (final var decl : file.decls()) {
            if (isTypeDecl(decl) && java.util.Objects.equals(decl.name(), name)) {
                return decl;
            }
        }
        for (final var sibling : siblings) {
            for (final var decl : sibling.decls()) {
                if (isTypeDecl(decl) && !decl.isPrivate() && java.util.Objects.equals(decl.name(), name)) {
                    return decl;
                }
            }
        }
        return null;
    }
    private String shown(TypeRef type) {
        return canonical(type.name()) + ((type.nullable() ? "?" : ""));
    }
    /** What one side of `==` or `!=` is, as far as the compiler knows its type. */
    public enum Operand { NULL, PRIMITIVE, ENUM, OBJECT, UNKNOWN }
    /** The types whose `Nulls.equal` takes the primitive beside the boxed value. */
    private static final Set<String> UNBOXED_PAIRS = Set.of("Int", "Long", "Boolean", "Character");
    private static final Set<String> NUMBER_TYPES = Set.of("Int", "Long", "Short", "Byte", "Float", "Double");
    /** Numbers, booleans and characters: the types Java compares as primitives when they cannot be null. */
    private static boolean isBasic(String name) {
        return NUMBER_TYPES.contains(name) || name.equals("Boolean") || name.equals("Character");
    }
    /** `Integer` and `java.lang.Long` as written are the classes of Java, which hold null like `Int?` and `Long?`. */
    private static boolean isBoxed(String name) {
        return name.equals("Integer") || name.startsWith("java.lang.");
    }
    private static String canonical(String name) {
        final var simple = (name.startsWith("java.lang.") ? name.substring("java.lang.".length()) : name);
        return (simple.equals("Integer") ? "Int" : simple);
    }
    private static boolean isArray(String name) {
        return name.equals("ByteArray") || name.equals("CharArray") || name.endsWith("[]");
    }
    private static boolean isTypeDecl(Decl d) {
        return d instanceof Decl.DataClass d$1 || d instanceof Decl.ClassDecl d$2 || d instanceof Decl.Interface d$3 || d instanceof Decl.EnumDecl d$4;
    }
    private static Expr unparenthesized(Expr e) {
        return (e instanceof Expr.Paren e$1 ? unparenthesized(e$1.inner()) : e);
    }
}
