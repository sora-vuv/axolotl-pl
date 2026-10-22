package org.axl.compiler.check;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Map;
import java.util.Set;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.TypeRef;

@NullMarked public record Analysis(
        Set<Expr.Name> mutableRefs,
        Set<Expr.Lambda> implicitIt,
        Set<Expr.Name> stableNames,
        Set<Expr.Name> staticNames,
        Set<Expr.Name> fieldNames,
        Map<Expr.Stage, TypeRef> mapResultTypes,
        Map<Expr.Name, String> superOwners,
        Map<Expr, String> spreads) {
    public Analysis {
        Nulls.elements(mutableRefs, "mutableRefs");
        Nulls.elements(implicitIt, "implicitIt");
        Nulls.elements(stableNames, "stableNames");
        Nulls.elements(staticNames, "staticNames");
        Nulls.elements(fieldNames, "fieldNames");
        Nulls.entries(mapResultTypes, "mapResultTypes", true, true);
        Nulls.entries(superOwners, "superOwners", true, true);
        Nulls.entries(spreads, "spreads", true, true);
    }
}
