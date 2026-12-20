package org.axl.compiler;

import java.util.Map;

/**
 * Asks a Java compiler for the types it gives `var` locals. The translator uses it for top-level
 * values and class properties whose type depends on library code; build tools pass an implementation with their
 * classpath.
 */
@FunctionalInterface
public interface JavaTypes {

    /** Name of the method that holds the probed values in a probe source. */
    String PROBE_METHOD = "$infer";

    String NULLABLE = "@Nullable ";

    /**
     * Starts the entry of a local that may be null only because strict null mode does not trust the Java code without
     * nullness annotations it comes from. The rest is the name of the method or field, its type as Axolotl writes it,
     * each followed by `:`, and then the type with {@link #NULLABLE}.
     */
    String UNANNOTATED = "unannotated: ";

    /**
     * Starts the entry of a local whose type is unknown. The rest is the line of the probe source and
     * the name the compiler points at, each followed by `:`, and then its reason.
     */
    String ERROR = "error: ";

    /**
     * @param qualifiedClassName the class the source declares
     * @param javaSource         Java source with a static method {@link #PROBE_METHOD} declaring `var` locals, and in a
     *                           class `Name` a method {@code $infer$Name} whose locals are named `Name.local` in the result
     * @return Java source text of each local's type, starting with {@link #NULLABLE} when the value may be
     *         null, or {@link #UNANNOTATED} when only strict null mode makes it so; for a local whose type is unknown,
     *         {@link #ERROR} and the reason, or nothing
     */
    Map<String, String> localTypes(String qualifiedClassName, String javaSource);
}
