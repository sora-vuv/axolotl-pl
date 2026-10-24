package org.axl.intellij.refactor;

import com.intellij.lang.documentation.AbstractDocumentationProvider;
import com.intellij.lang.documentation.DocumentationMarkup;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiType;
import com.intellij.psi.tree.IElementType;
import java.util.ArrayList;
import java.util.List;
import org.axl.intellij.annotate.AxlServer;
import org.axl.intellij.lexer.AxlTokenTypes;
import org.axl.intellij.parser.AxlElementTypes;
import org.axl.intellij.psi.AxlFile;
import org.axl.intellij.psi.AxlFunction;
import org.axl.intellij.psi.AxlType;
import org.axl.intellij.psi.AxlTypeDeclaration;
import org.axl.intellij.psi.AxlTypeParameter;
import org.axl.intellij.psi.AxlVariable;
import org.axl.intellij.psi.AxlVariableTypes;
import org.jetbrains.annotations.Nullable;

/**
 * What the language server's hover shows for a name, in Axolotl's terms: a value with its declared, inferred or
 * narrowed type (`val n: Int`), a function with its signature, a type with its header and members, and a type parameter
 * with the declaration that takes it. Java declarations keep the IDE's own documentation. Where the language server
 * runs (Ultimate), its hover answers instead.
 */
public final class AxlDocumentationProvider extends AbstractDocumentationProvider {

    @Override
    public @Nullable String getQuickNavigateInfo(PsiElement element, PsiElement originalElement) {
        return generateDoc(element, originalElement);
    }

    @Override
    public @Nullable String generateDoc(PsiElement element, @Nullable PsiElement originalElement) {
        PsiElement place = originalElement == null ? element : originalElement;
        if (element == null || !(place.getContainingFile() instanceof AxlFile) || AxlServer.languageServerRuns(element.getProject())) {
            return null;
        }
        String text = describe(element.getNavigationElement(), place);
        return text == null ? null : DocumentationMarkup.DEFINITION_START + StringUtil.escapeXmlEntities(text) + DocumentationMarkup.DEFINITION_END;
    }

    /** The declaration of a name as Axolotl writes it; place: where the name is used, which narrowing depends on. */
    static @Nullable String describe(PsiElement element, PsiElement place) {
        return switch (element) {
            case AxlVariable variable -> variable(variable, place);
            case AxlFunction function -> signature(function);
            case AxlTypeDeclaration declaration -> declaration(declaration);
            case AxlTypeParameter parameter when parameter.getParent() instanceof AxlFunction function -> signature(function);
            case AxlTypeParameter parameter when parameter.getParent() instanceof AxlTypeDeclaration declaration -> declaration(declaration);
            case PsiClass cls when cls.getNavigationElement() instanceof AxlTypeDeclaration declaration -> declaration(declaration);
            case PsiMethod method when method.getNavigationElement() instanceof AxlFunction function -> signature(function);
            default -> null;
        };
    }

    /** `val n: Int`, `var count: Int`, `late var spec: CommandSpec`, `vararg ids: String`, a parameter as `name: Type`. */
    private static String variable(AxlVariable variable, PsiElement place) {
        IElementType kind = variable.getNode().getElementType();
        boolean parameter = kind == AxlElementTypes.LAMBDA_PARAMETER || variable.getParent() != null
                && variable.getParent().getNode().getElementType() == AxlElementTypes.PARAMETER_LIST;
        String keyword = parameter ? (variable.isVararg() ? "vararg " : "")
                : kind == AxlElementTypes.LOOP_VARIABLE ? "val " : kind == AxlElementTypes.ENUM_CONSTANT ? ""
                : (isLate(variable) ? "late var " : variable.isMutable() ? "var " : "val ");
        String type = typeText(variable, place);
        return keyword + variable.getName() + (type == null ? "" : ": " + type);
    }

    /** The type narrowed by an `is` test around the place, otherwise the written type, otherwise the one the value tells. */
    private static @Nullable String typeText(AxlVariable variable, PsiElement place) {
        AxlType narrowed = AxlVariableTypes.narrowed(variable, place);
        if (narrowed != null) {
            return narrowed.getText();
        }
        if (variable.type() != null) {
            return variable.type().getText();
        }
        PsiType inferred = AxlVariableTypes.inferred(variable, variable);
        return inferred == null ? null : AxlParameterInfoHandler.display(inferred);
    }

    private static boolean isLate(AxlVariable variable) {
        for (PsiElement child = variable.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child.getNode().getElementType() == AxlTokenTypes.CONTEXTUAL_KEYWORD && child.getText().equals("late")) {
                return true;
            }
        }
        return false;
    }

    /** `private fn largest<T : Comparable<T>>(xs: List<T>) -> T?`. */
    private static String signature(AxlFunction function) {
        return (function.isPrivate() ? "private " : "") + AxlParameterInfoHandler.function(function).text();
    }

    /**
     * The header of a type as it is written, and the members it has to offer: the values and methods an interface
     * requires, the constructors of a class or data class, and the methods of a data class or enum.
     */
    private static String declaration(AxlTypeDeclaration declaration) {
        List<String> members = new ArrayList<>();
        if (declaration.isInterface()) {
            declaration.fields().forEach(f -> members.add("val " + f.getName() + (f.type() == null ? "" : ": " + f.type().getText())));
        }
        if (declaration.isDataClass() || declaration.getNode().getElementType() == AxlElementTypes.CLASS) {
            for (List<AxlVariable> parameters : declaration.constructorParameters()) {
                members.add("constructor(" + String.join(", ", AxlParameterInfoHandler.parameters(parameters)) + ")");
            }
        }
        if (declaration.getNode().getElementType() != AxlElementTypes.CLASS) {
            declaration.methods().forEach(m -> members.add(signature(m)));
        }
        String header = header(declaration);
        return members.isEmpty() ? header : header + " {\n    " + String.join("\n    ", members) + "\n}";
    }

    /** From the keyword to the brace of the body, on one line: `data class Circle(val name: String, val radius: Double) : Shape`. */
    private static String header(AxlTypeDeclaration declaration) {
        PsiElement start = declaration.getFirstChild();
        while (start != null && (start.getNode().getElementType() == AxlElementTypes.ANNOTATION || start.getText().isBlank()
                || AxlTokenTypes.COMMENTS.contains(start.getNode().getElementType()))) {
            start = start.getNextSibling();
        }
        PsiElement end = declaration.getLastChild();
        for (PsiElement child = start; child != null; child = child.getNextSibling()) {
            if (child.getNode().getElementType() == AxlTokenTypes.LBRACE) {
                end = child.getPrevSibling();
                break;
            }
        }
        if (start == null || end == null) {
            return declaration.getName();
        }
        int from = start.getStartOffsetInParent();
        int to = end.getStartOffsetInParent() + end.getTextLength();
        return declaration.getText().substring(from, Math.max(from, to)).replaceAll("\\s+", " ").strip();
    }
}
