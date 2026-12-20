package org.axl.intellij.psi;

import com.intellij.extapi.psi.ASTWrapperPsiElement;
import com.intellij.lang.ASTNode;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiReference;

/**
 * The label of an argument, `customer` in `Order(customer = c)`, whose reference is the parameter it names. It is no
 * AxlPsiElement, so that the AxlPsiElements of the arguments are their values.
 */
public final class AxlArgumentLabel extends ASTWrapperPsiElement {

    public AxlArgumentLabel(ASTNode node) {
        super(node);
    }

    /** The name, as the compiler reads it: without backticks. */
    public String labelName() {
        return getText().replace("`", "");
    }

    @Override
    public PsiReference getReference() {
        return new AxlLabelReference(this, new TextRange(0, getTextLength()));
    }
}
