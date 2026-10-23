package org.axl.intellij.refactor;

import com.intellij.find.findUsages.FindUsagesHandler;
import com.intellij.find.findUsages.FindUsagesHandlerFactory;
import com.intellij.psi.PsiElement;
import org.axl.intellij.psi.AxlNamedElement;
import org.jetbrains.annotations.NotNull;

/**
 * Find usages of a member of an .axl type also finds the uses of the members of its name in the .axl types connected
 * through supertypes, as the language server does: `n.name()` on an interface and `p.name()` on a data class that
 * implements it.
 */
public final class AxlFindUsagesHandlerFactory extends FindUsagesHandlerFactory {

    @Override
    public boolean canFindUsages(@NotNull PsiElement element) {
        return element instanceof AxlNamedElement && AxlMembers.isMember(element);
    }

    @Override
    public FindUsagesHandler createFindUsagesHandler(@NotNull PsiElement element, boolean forHighlightUsages) {
        if (forHighlightUsages) {
            return null;
        }
        return new FindUsagesHandler(element) {
            @Override
            public PsiElement @NotNull [] getPrimaryElements() {
                return AxlMembers.related((AxlNamedElement) getPsiElement()).toArray(PsiElement[]::new);
            }
        };
    }
}
