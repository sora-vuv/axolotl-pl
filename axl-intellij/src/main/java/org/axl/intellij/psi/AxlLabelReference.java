package org.axl.intellij.psi;

import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiParameter;
import com.intellij.psi.PsiReferenceBase;
import com.intellij.util.IncorrectOperationException;
import java.util.ArrayList;
import java.util.List;
import org.axl.compiler.parse.AxolotlLexer;
import org.axl.intellij.lexer.AxlTokenTypes;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The parameter a label names: of the Axolotl function, method or constructor a call is of, the field of a data class or,
 * for a wither, the field it changes, or the parameter of a Java method. Of several signatures, the one whose parameter
 * at the label's argument has the name.
 */
public final class AxlLabelReference extends PsiReferenceBase<AxlArgumentLabel> {

    AxlLabelReference(AxlArgumentLabel label, TextRange range) {
        super(label, range);
    }

    @Override
    public @Nullable PsiElement resolve() {
        PsiElement arguments = getElement().getParent();
        if (arguments == null || arguments.getParent() == null) {
            return null;
        }
        String name = getElement().labelName();
        int index = argumentIndex(arguments);
        PsiElement found = null;
        for (PsiElement target : AxlResolver.callTargets(arguments.getParent())) {
            for (List<? extends PsiElement> parameters : parameterLists(target)) {
                for (int i = 0; i < parameters.size(); i++) {
                    if (name.equals(nameOf(parameters.get(i))) && (found == null || i == index)) {
                        found = parameters.get(i);
                    }
                }
            }
        }
        return found;
    }

    /** How many arguments come before the label's. */
    private int argumentIndex(PsiElement arguments) {
        int commas = 0;
        for (PsiElement child = arguments.getFirstChild(); child != null && child != getElement(); child = child.getNextSibling()) {
            if (child.getNode().getElementType() == AxlTokenTypes.of(AxolotlLexer.COMMA)) {
                commas++;
            }
        }
        return commas;
    }

    /** The parameter lists a call of a target may pass values to. */
    private static List<List<? extends PsiElement>> parameterLists(PsiElement target) {
        List<List<? extends PsiElement>> result = new ArrayList<>();
        switch (target) {
            case AxlFunction function -> result.add(function.parameters());
            case AxlTypeDeclaration declaration -> addConstructors(declaration, result);
            case AxlVariable field -> result.add(List.of(field));
            case PsiMethod method when method.getNavigationElement() instanceof AxlFunction function -> result.add(function.parameters());
            case PsiMethod method -> result.add(javaParameters(method));
            case PsiClass cls when cls.getNavigationElement() instanceof AxlTypeDeclaration declaration -> addConstructors(declaration, result);
            case PsiClass cls -> {
                for (PsiMethod constructor : cls.getConstructors()) {
                    result.add(javaParameters(constructor));
                }
            }
            default -> { }
        }
        return result;
    }

    private static void addConstructors(AxlTypeDeclaration declaration, List<List<? extends PsiElement>> result) {
        if (declaration.isDataClass()) {
            result.add(declaration.fields());
        } else if (!declaration.isEnum() && !declaration.isInterface()) {
            result.add(declaration.classParameters());
            result.addAll(declaration.constructorParameters());
        }
    }

    /** The parameters of a Java method as its source names them. */
    private static List<PsiParameter> javaParameters(PsiMethod method) {
        PsiMethod source = method.getNavigationElement() instanceof PsiMethod navigation
                && navigation.getParameterList().getParametersCount() == method.getParameterList().getParametersCount() ? navigation : method;
        return List.of(source.getParameterList().getParameters());
    }

    private static @Nullable String nameOf(PsiElement parameter) {
        return parameter instanceof AxlNamedElement named ? named.getName() : parameter instanceof PsiParameter java ? java.getName() : null;
    }

    @Override
    public PsiElement handleElementRename(@NotNull String newName) throws IncorrectOperationException {
        PsiElement identifier = getElement().getFirstChild();
        if (identifier != null) {
            identifier.replace(AxlPsiFactory.identifier(getElement().getProject(), newName));
        }
        return getElement();
    }

    @Override
    public Object @NotNull [] getVariants() {
        return new Object[0];
    }
}
