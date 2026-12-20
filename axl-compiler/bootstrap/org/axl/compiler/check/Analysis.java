package org.axl.compiler.check;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.TypeRef;

/**
 * Facts about names the generator relies on.
 *
 * implicitIt: lambdas without parameters whose body uses `it`.
 * mutableRefs: references to `var` locals.
 * stableNames: references to locals, parameters and top-level values of the file, which no call can
 * change while an expression is evaluated.
 * staticNames: references that are not Axolotl declarations: Java classes and packages.
 * fieldNames: references to the parameters and properties of a class, the fields of a data class or an enum and
 * the values of an interface, by name in their methods.
 * mapResultTypes: element type of the list each `mapResult` stage builds.
 * superOwners: the `super` of a call of a default method, with the interface it reaches it through: `Notes.super`.
 * spreads: the lists after `*` in calls, with the type of the `vararg` parameter's values: a primitive such as `Int`, the
 * qualified class whose array the method takes, or an empty string where Java infers it.
 * tryLambdas: lambdas that return a `Result` and have a `try` in them, which returns the `Err` from the lambda.
 * lambdaTypes: the types of the parameters of lambdas, by position, that the Axolotl function, method or constructor they
 * are passed to, or the type they are stored as, tells; null for a parameter that is written or not known.
 * overloadLabels: labels that depend on overload resolution, including calls that may inherit a Java method.
 */
@NullMarked public record Analysis(
        Set<Expr.Name> mutableRefs,
        Set<Expr.Lambda> implicitIt,
        Set<Expr.Name> stableNames,
        Set<Expr.Name> staticNames,
        Set<Expr.Name> fieldNames,
        Map<Expr.Stage, TypeRef> mapResultTypes,
        Map<Expr.Name, String> superOwners,
        Map<Expr, String> spreads,
        Set<Expr.Lambda> tryLambdas,
        Map<Expr.Lambda, List<@Nullable TypeRef>> lambdaTypes,
        Set<Expr.Label> overloadLabels) {
    /** Creates the record, checking the values of its fields. */
    public Analysis {
        Nulls.elements(mutableRefs, "mutableRefs");
        Nulls.elements(implicitIt, "implicitIt");
        Nulls.elements(stableNames, "stableNames");
        Nulls.elements(staticNames, "staticNames");
        Nulls.elements(fieldNames, "fieldNames");
        Nulls.entries(mapResultTypes, "mapResultTypes", true, true);
        Nulls.entries(superOwners, "superOwners", true, true);
        Nulls.entries(spreads, "spreads", true, true);
        Nulls.elements(tryLambdas, "tryLambdas");
        Nulls.entries(lambdaTypes, "lambdaTypes", true, true);
        Nulls.elements(overloadLabels, "overloadLabels");
    }
    public Analysis(Set<Expr.Name> mutableRefs, Set<Expr.Lambda> implicitIt, Set<Expr.Name> stableNames,
            Set<Expr.Name> staticNames, Set<Expr.Name> fieldNames, Map<Expr.Stage, TypeRef> mapResultTypes,
            Map<Expr.Name, String> superOwners, Map<Expr, String> spreads, Set<Expr.Lambda> tryLambdas,
            Map<Expr.Lambda, List<@Nullable TypeRef>> lambdaTypes) {
        this(Nulls.param(mutableRefs, "mutableRefs"), Nulls.param(implicitIt, "implicitIt"), Nulls.param(stableNames, "stableNames"), Nulls.param(staticNames, "staticNames"), Nulls.param(fieldNames, "fieldNames"), Nulls.param(mapResultTypes, "mapResultTypes"), Nulls.param(superOwners, "superOwners"), Nulls.param(spreads, "spreads"), Nulls.param(tryLambdas, "tryLambdas"), Nulls.param(lambdaTypes, "lambdaTypes"), Set.of());
    }
    /**
     * Returns a copy with {@code mutableRefs} set to the given value.
     *
     * @param mutableRefs the new value
     * @return the copy
     */
    public Analysis withMutableRefs(Set<Expr.Name> mutableRefs) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
    /**
     * Returns a copy with {@code implicitIt} set to the given value.
     *
     * @param implicitIt the new value
     * @return the copy
     */
    public Analysis withImplicitIt(Set<Expr.Lambda> implicitIt) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
    /**
     * Returns a copy with {@code stableNames} set to the given value.
     *
     * @param stableNames the new value
     * @return the copy
     */
    public Analysis withStableNames(Set<Expr.Name> stableNames) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
    /**
     * Returns a copy with {@code staticNames} set to the given value.
     *
     * @param staticNames the new value
     * @return the copy
     */
    public Analysis withStaticNames(Set<Expr.Name> staticNames) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
    /**
     * Returns a copy with {@code fieldNames} set to the given value.
     *
     * @param fieldNames the new value
     * @return the copy
     */
    public Analysis withFieldNames(Set<Expr.Name> fieldNames) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
    /**
     * Returns a copy with {@code mapResultTypes} set to the given value.
     *
     * @param mapResultTypes the new value
     * @return the copy
     */
    public Analysis withMapResultTypes(Map<Expr.Stage, TypeRef> mapResultTypes) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
    /**
     * Returns a copy with {@code superOwners} set to the given value.
     *
     * @param superOwners the new value
     * @return the copy
     */
    public Analysis withSuperOwners(Map<Expr.Name, String> superOwners) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
    /**
     * Returns a copy with {@code spreads} set to the given value.
     *
     * @param spreads the new value
     * @return the copy
     */
    public Analysis withSpreads(Map<Expr, String> spreads) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
    /**
     * Returns a copy with {@code tryLambdas} set to the given value.
     *
     * @param tryLambdas the new value
     * @return the copy
     */
    public Analysis withTryLambdas(Set<Expr.Lambda> tryLambdas) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
    /**
     * Returns a copy with {@code lambdaTypes} set to the given value.
     *
     * @param lambdaTypes the new value
     * @return the copy
     */
    public Analysis withLambdaTypes(Map<Expr.Lambda, List<@Nullable TypeRef>> lambdaTypes) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
    /**
     * Returns a copy with {@code overloadLabels} set to the given value.
     *
     * @param overloadLabels the new value
     * @return the copy
     */
    public Analysis withOverloadLabels(Set<Expr.Label> overloadLabels) {
        return new Analysis(mutableRefs, implicitIt, stableNames, staticNames, fieldNames, mapResultTypes, superOwners, spreads, tryLambdas, lambdaTypes, overloadLabels);
    }
}
