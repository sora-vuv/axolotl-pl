package org.axl.intellij.psi;

import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiType;
import org.jetbrains.annotations.Nullable;

/** The types a name has at a place: the one written, the one a test narrows it to, and the one its value tells. */
public final class AxlVariableTypes {

    private AxlVariableTypes() {}

    /** The type an `is` test narrows an unchanging value to at a place, as written in the test; null elsewhere. */
    public static @Nullable AxlType narrowed(AxlVariable variable, PsiElement place) {
        return AxlNarrowing.typeAt(place, variable);
    }

    /**
     * The Java type of a variable without a written type, from its value, a loop, or the call a lambda is given to, as far as
     * it can be told without full inference; null when it cannot.
     */
    public static @Nullable PsiType inferred(AxlVariable variable, PsiElement place) {
        return AxlExpressionTypes.variableType(place, variable);
    }
}
