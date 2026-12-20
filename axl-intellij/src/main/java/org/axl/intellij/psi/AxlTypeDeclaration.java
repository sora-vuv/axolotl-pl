package org.axl.intellij.psi;

import com.intellij.lang.ASTNode;
import com.intellij.navigation.ItemPresentation;
import com.intellij.psi.PsiElement;
import com.intellij.psi.tree.IElementType;
import com.intellij.psi.util.PsiTreeUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.Icon;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.parse.AxolotlLexer;
import org.axl.intellij.lexer.AxlTokenTypes;
import org.axl.intellij.parser.AxlElementTypes;
import org.jetbrains.annotations.Nullable;

/** A `data class`, `class`, `enum` or `interface` of a file, which Java sees as a class nested in the class of the file. */
public final class AxlTypeDeclaration extends AxlNamedElement {

    public AxlTypeDeclaration(ASTNode node) {
        super(node);
    }

    public boolean isInterface() {
        return getNode().getElementType() == AxlElementTypes.INTERFACE;
    }

    public boolean isEnum() {
        return getNode().getElementType() == AxlElementTypes.ENUM;
    }

    /** The word that declares it, as users say it. */
    public String keyword() {
        var type = getNode().getElementType();
        if (type == AxlElementTypes.INTERFACE) {
            return "interface";
        }
        return type == AxlElementTypes.CLASS ? "class" : type == AxlElementTypes.ENUM ? "enum" : "data class";
    }

    public boolean isSealed() {
        return getNode().findChildByType(AxlTokenTypes.of(AxolotlLexer.SEALED)) != null;
    }

    /** `<T, U : Bound>` after the name: types only inside the declaration. */
    public List<AxlTypeParameter> typeParameters() {
        return PsiTreeUtil.getChildrenOfTypeAsList(this, AxlTypeParameter.class);
    }

    /** The components of a data class, the fields of a class, the constants of an enum, or the values an interface requires. */
    public List<AxlVariable> fields() {
        return PsiTreeUtil.getChildrenOfTypeAsList(this, AxlVariable.class);
    }

    /** The types after `:`: the interfaces it implements and the class it extends. */
    public List<AxlType> supertypes() {
        return PsiTreeUtil.getChildrenOfTypeAsList(this, AxlType.class);
    }

    public List<AxlFunction> methods() {
        return PsiTreeUtil.getChildrenOfTypeAsList(this, AxlFunction.class);
    }

    public boolean isDataClass() {
        return getNode().getElementType() == AxlElementTypes.DATA_CLASS;
    }

    /** The field of a data class whose wither a name is, `room` for `withRoom`; null for other names and types. */
    public @Nullable AxlVariable witherField(String name) {
        return !isDataClass() ? null
                : fields().stream().filter(f -> f.getName() != null && Decl.witherName(f.getName()).equals(name)).findFirst().orElse(null);
    }

    /** `Box<T>`: a data class as its own methods name it. */
    public String selfType() {
        List<AxlTypeParameter> parameters = typeParameters();
        return getName() + (parameters.isEmpty() ? "" : parameters.stream().map(AxlTypeParameter::getName).collect(Collectors.joining(", ", "<", ">")));
    }

    /** `class Counter(val name: String, var step: Int)`: the parameters in the parentheses after the name of a class. */
    public List<AxlVariable> classParameters() {
        List<AxlVariable> result = new ArrayList<>();
        boolean inside = false;
        for (PsiElement child = getFirstChild(); child != null; child = child.getNextSibling()) {
            IElementType type = child.getNode().getElementType();
            if (type == AxlTokenTypes.LBRACE || type == AxlTokenTypes.RPAREN && inside) {
                break;
            }
            if (type == AxlTokenTypes.LPAREN) {
                inside = true;
            } else if (inside && child instanceof AxlVariable variable) {
                result.add(variable);
            }
        }
        return result;
    }

    /** The parameters of each `constructor(...)` of a class. */
    public List<List<AxlVariable>> constructorParameters() {
        List<List<AxlVariable>> result = new ArrayList<>();
        for (PsiElement child : getChildren()) {
            ASTNode list = child.getNode().getElementType() == AxlElementTypes.CONSTRUCTOR
                    ? child.getNode().findChildByType(AxlElementTypes.PARAMETER_LIST) : null;
            if (list != null) {
                result.add(PsiTreeUtil.getChildrenOfTypeAsList(list.getPsi(), AxlVariable.class));
            }
        }
        return result;
    }

    @Override
    public ItemPresentation getPresentation() {
        return new ItemPresentation() {
            @Override
            public String getPresentableText() {
                return getName() + AxlTypeParameter.text(typeParameters());
            }

            @Override
            public Icon getIcon(boolean unused) {
                if (isInterface()) {
                    return com.intellij.icons.AllIcons.Nodes.Interface;
                }
                return isEnum() ? com.intellij.icons.AllIcons.Nodes.Enum : com.intellij.icons.AllIcons.Nodes.Class;
            }
        };
    }
}
