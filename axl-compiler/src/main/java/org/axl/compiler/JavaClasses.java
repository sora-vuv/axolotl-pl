package org.axl.compiler;

import java.util.List;

/**
 * Reads classes that no file of the build declares: those of the JDK, of jars and class directories on
 * the classpath, and of Java sources. The translator asks for the type parameters of a sealed type it
 * narrows, the components of a record it takes apart, the methods of a generic interface a class
 * implements, the parameters of the methods a list is passed to, and the cases of a sealed type or an
 * enum that a `when` without `else` must name. Names are canonical,
 * `java.util.Map.Entry`.
 */
public interface JavaClasses {

    /** Where an annotation type without {@code @Target} may stand: every declaration, no type use. */
    List<String> DECLARATIONS = List.of("ANNOTATION_TYPE", "CONSTRUCTOR", "FIELD", "LOCAL_VARIABLE", "METHOD", "MODULE",
            "PACKAGE", "PARAMETER", "RECORD_COMPONENT", "TYPE", "TYPE_PARAMETER");

    /**
     * A supertype of a class, with for each of its type arguments the name of the type parameter of the
     * class written there, or an empty string for any other type.
     */
    record Supertype(String name, List<String> arguments) {}

    /**
     * @param isInterface    whether it is an interface
     * @param typeParameters the names of its type parameters
     * @param supertypes     the class it extends and the interfaces it implements
     * @param components     the components of a record, empty for any other class
     * @param permitted      the classes a sealed class or interface permits, empty for any other class
     * @param constants      the constants of an enum, empty for any other class
     */
    record ClassShape(boolean isInterface, List<String> typeParameters, List<Supertype> supertypes,
                      List<String> components, List<String> permitted, List<String> constants) {}

    /**
     * An instance method of an interface.
     *
     * @param typeVariables for each parameter, whether its type is a type variable of the interface
     * @param typeVariable  whether the result type is a type variable
     */
    record MethodShape(String name, List<Boolean> typeVariables, boolean typeVariable) {}

    /**
     * The parameters of a method or constructor, each as its erased canonical type, `java.lang.String[]`;
     * an array of a type variable is written with the name of the variable, `T[]`.
     *
     * @param varargs     whether the last parameter takes any number of arguments
     * @param returnsVoid whether it is a method without a result
     */
    record Signature(List<String> parameters, boolean varargs, boolean returnsVoid) {
        public Signature(List<String> parameters, boolean varargs) {
            this(parameters, varargs, false);
        }
    }

    /**
     * An instance method that a subclass can override, public or protected and neither final nor static.
     *
     * @param parameters    the parameter types, erased and canonical as in {@link Signature}, a type variable by its name
     * @param typeVariables for each parameter, whether its type is a type variable, of the class or of the method
     * @param result        the erased result type, as javac erases it, `void`, `int` or `java.lang.String[]`; empty when
     *                      unknown
     * @param wildcards     for each parameter, its type arguments when one of them is a wildcard: `extends` or `super`
     *                      and the canonical bound, `?` for an unbounded one, and an empty string for any other
     *                      argument; empty for a parameter without a wildcard, and for all of them when unknown. A bound
     *                      that is or has a type variable is written as `extends` or `super` alone.
     */
    record OverridableMethod(String name, List<String> parameters, List<Boolean> typeVariables, String result,
                             List<List<String>> wildcards) {
        public OverridableMethod(String name, List<String> parameters, List<Boolean> typeVariables, String result) {
            this(name, parameters, typeVariables, result, parameters.stream().map(p -> List.<String>of()).toList());
        }

        public OverridableMethod(String name, List<String> parameters, List<Boolean> typeVariables) {
            this(name, parameters, typeVariables, "");
        }
    }

    /**
     * A type in terms of the type parameters of a class: the type parameter at that position when {@code parameter} is not
     * negative, otherwise the class {@code name} with its {@code arguments}. Wildcards are read as their bounds; a type that
     * is not known or not a class, such as a type variable of a method, a primitive type or an array, has the name `*`.
     */
    record TypeTerm(String name, int parameter, List<TypeTerm> arguments) {

        /** A type that is not known. */
        public static final TypeTerm UNKNOWN = new TypeTerm("*", -1, List.of());

        public boolean isUnknown() {
            return parameter < 0 && name.equals("*");
        }
    }

    /** The class, or null when it cannot be read. */
    ClassShape shape(String qualifiedName);

    /** Whether this model can confirm a non-sealed functional interface; false also covers unknown types. */
    default boolean functionalInterface(String qualifiedName) {
        return false;
    }

    /**
     * The instance methods of the interface and of the interfaces it extends; empty when it is not an
     * interface that can be read. A method that has a type variable where an `Int` is written gets the
     * box `Integer` in Java, not `int`.
     */
    List<MethodShape> methods(String qualifiedName);

    /**
     * The public methods of that name, static or not and also inherited, or the public constructors for
     * {@code <init>}; empty when the class cannot be read. The translator passes a list where Java takes an array,
     * and writes a lambda whose body is a {@code ?.} call of a method without a result as a statement.
     */
    default List<Signature> signatures(String qualifiedName, String name) {
        return List.of();
    }

    /**
     * As {@link #signatures(String, String)}, restricting a call through a class name to static methods when
     * {@code staticOnly} is true. Models without modifier information keep the original set of candidates.
     */
    default List<Signature> signatures(String qualifiedName, String name, boolean staticOnly) {
        return signatures(qualifiedName, name);
    }

    /**
     * The static methods of that name available to a static import from {@code packageName}
     * (empty for the unnamed package). A model with package information includes accessible
     * package-private and protected overloads. The owner can itself be a nested class.
     */
    default List<Signature> importedSignatures(String qualifiedName, String name, String packageName) {
        return signatures(qualifiedName, name, true);
    }

    /**
     * The methods of that name a direct subclass in {@code packageName} inherits, including protected
     * methods across packages and package-private methods inherited all the way to the subclass.
     */
    default List<Signature> inheritedSignatures(String qualifiedName, String name, String packageName) {
        return signatures(qualifiedName, name);
    }

    /**
     * The fully qualified Java type of the parameter at index of a single method with that name
     * and arity, for an assignment that needs the invocation's target type. Null if the method
     * or an accessible concrete parameter type cannot be established.
     */
    default String parameterType(String qualifiedName, String name, int arity, int index) {
        return null;
    }

    /**
     * The types of the parameters that a lambda with {@code count} parameters gets as argument number {@code index} of the
     * public instance methods of that name that take {@code arity} arguments (the public constructors for {@code <init>}), one list
     * per such method: the parameter types of the functional interface there, in terms of the type parameters of the class,
     * with the type arguments the class's supertypes give them. Empty when the class cannot be read or no method has a
     * functional interface with that many parameters there. The translator gives the parameters of a lambda the types that
     * follow from the receiver's type arguments, as {@code Predicate<? super T>} makes the parameter of
     * {@code users.stream().anyMatch({ u -> ... })} a {@code User}.
     */
    default List<List<TypeTerm>> lambdaParameters(String qualifiedName, String name, int arity, int index, int count) {
        return List.of();
    }

    /**
     * For each matching public non-vararg method, the index of the method type parameter
     * returned directly by the SAM at argument {@code index}, or -1 when its result is
     * unknown, nullable, or not a method type parameter. Methods must have the given
     * argument, SAM parameter and explicit method type-argument counts. Both static
     * and instance methods participate; nonfunctional parameters are not candidates.
     * This describes a lambda context only, not a nullness or overload-resolution proof.
     */
    default List<Integer> lambdaResultTypeParameters(String qualifiedName, String name, int arity,
                                                     int index, int count, int typeArguments) {
        return List.of();
    }

    /**
     * The result of a static generic method and the types of its parameters, in terms of the type parameters of the method:
     * the type parameter at that position when {@link TypeTerm#parameter} is not negative.
     *
     * @param typeParameters the number of type parameters of the method
     */
    record GenericResult(TypeTerm result, List<TypeTerm> parameters, int typeParameters) {}

    /**
     * The result type of the public instance methods of that name that take that many arguments, in terms of the type
     * parameters of the class, with the type arguments the class's supertypes give them: `E` for {@code List.get}, and
     * {@code Set<Map.Entry<K, V>>} for {@code Map.entrySet}. {@link TypeTerm#UNKNOWN} when the class cannot be read, no method
     * has that name and arity, they differ, one has varargs, or the result is a primitive type, an array or a type variable of
     * the method; a type variable of the method inside the result is unknown there, as in {@code Optional<*>}. The translator
     * types a call from the type arguments of its receiver.
     */
    default TypeTerm resultTerm(String qualifiedName, String name, int arity) {
        return TypeTerm.UNKNOWN;
    }

    /**
     * The result and parameters of the one public static method of that name that takes that many arguments, when it has type
     * parameters of its own and no varargs; null otherwise. The translator types {@code Optional.of(1000)} from its argument.
     */
    default GenericResult staticResultTerm(String qualifiedName, String name, int arity) {
        return null;
    }

    /**
     * The erased canonical type of a public field declared directly by this class, e.g. `double`
     * for `Double.NaN`. Null for a type variable, an inherited field or missing information.
     */
    default String fieldType(String qualifiedName, String name) {
        return null;
    }

    /**
     * The result type of the public methods of that name that take that many arguments, as an erased canonical
     * type such as `int` or `java.lang.String`; null when there is none, when they differ, when one is a type
     * variable, or when a method with varargs might take the arguments. The translator types a local set from
     * such a call, as `val ch = reader.read()`.
     */
    default String result(String qualifiedName, String name, int arity) {
        return null;
    }

    /**
     * What the public static methods of that name that take that many arguments validate: each takes null in its
     * first parameter, which says nothing of null or that it is nullable, and returns that parameter's type, the
     * same type variable or class, as {@code <T> T checkNotNull(T reference, Object message)}. The canonical name
     * of that class, an empty string for a type variable, or null when there is none or one is not such a method.
     * The translator leaves the null check of a parameter to a body that begins by passing it to one.
     */
    default String validated(String qualifiedName, String name, int arity) {
        return null;
    }

    /**
     * The canonical names of the annotations on the class, such as those on an annotation type; empty when it
     * cannot be read. The translator follows them from an annotation of a class to the annotations it stands for,
     * as `@Service` stands for `@Component`.
     */
    default List<String> annotations(String qualifiedName) {
        return List.of();
    }

    /**
     * Where an annotation type may stand, as the names of the {@code ElementType} constants of its {@code @Target}, every
     * declaration for one without; null when it cannot be read or is not an annotation type. The translator puts an
     * annotation of a class parameter on the constructor parameter, the field or both.
     */
    default List<String> targets(String qualifiedName) {
        return null;
    }

    /**
     * The checked exceptions that the instance methods of that name and number of parameters which a subclass can override
     * all declare, by canonical name and without one whose superclass is among them; null when the class has no such
     * method or cannot be read. The body of an Axolotl method that overrides one may throw them, as Java's would.
     */
    default List<String> thrown(String qualifiedName, String name, int arity) {
        return null;
    }

    /**
     * The methods of the class and of its supertypes that a subclass can override, without those of `Object`; empty when
     * the class cannot be read. The translator writes `@Override` on the methods of a class that override one, and warns
     * about a method that overrides none although one of these has its name or one close to it.
     */
    default List<OverridableMethod> overridable(String qualifiedName) {
        return List.of();
    }
}
