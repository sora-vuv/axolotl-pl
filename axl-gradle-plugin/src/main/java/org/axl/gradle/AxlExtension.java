package org.axl.gradle;

import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;

/** The `axl { }` block. */
public abstract class AxlExtension {

    /** Adds `org.axl:axl-runtime` to the `implementation` configuration of every source set. */
    public abstract Property<Boolean> getAddRuntime();

    /** Runs Error Prone and NullAway on `compileJava`. */
    public abstract Property<Boolean> getNullAway();

    /**
     * Runs Error Prone and NullAway on the hand-written Java of the source sets too; by default they check
     * only the code translated from .axl files.
     */
    public abstract Property<Boolean> getCheckJava();

    /** `--release` for Java compilation. */
    public abstract Property<Integer> getJavaRelease();

    /** Expands statement-level `?:` without a lambda. */
    public abstract Property<Boolean> getInlineElvis();

    /**
     * Checks the non-null parameters of public functions and constructors on entry, so that a null passed
     * from Java fails there and names the parameter.
     */
    public abstract Property<Boolean> getParamChecks();

    /**
     * The canonical names of annotations that leave a class open to the subclasses frameworks make, also through
     * the annotations that carry them, and of classes to leave open, such as those that tests mock; Spring's proxied
     * annotations, such as `@Component` and `@Transactional`, and Micronaut's advice always do.
     */
    public abstract ListProperty<String> getAllOpen();

    /**
     * Makes compiled classes name the .axl file and its lines in stack traces and debuggers, and adds
     * a JSR-45 SMAP. When off, the classes keep the lines of the generated .java files.
     */
    public abstract Property<Boolean> getSmap();

    /**
     * Treats values from Java code without nullness annotations as nullable, which is the default; `false` takes them as
     * non-null, as NullAway does.
     */
    public abstract Property<Boolean> getStrictNull();

    /**
     * In strict null mode, the packages, classes or members, such as `com.fasterxml.jackson` or `picocli`, whose
     * methods count as annotated non-null, except where they say `@Nullable`.
     */
    public abstract ListProperty<String> getTrustedPackages();
}
