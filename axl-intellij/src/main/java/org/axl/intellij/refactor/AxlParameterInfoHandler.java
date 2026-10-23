package org.axl.intellij.refactor;

import com.intellij.lang.ASTNode;
import com.intellij.lang.parameterInfo.CreateParameterInfoContext;
import com.intellij.lang.parameterInfo.ParameterInfoHandler;
import com.intellij.lang.parameterInfo.ParameterInfoUIContext;
import com.intellij.lang.parameterInfo.ParameterInfoUtils;
import com.intellij.lang.parameterInfo.UpdateParameterInfoContext;
import com.intellij.psi.PsiAnnotation;
import com.intellij.psi.PsiArrayType;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiClassType;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiEllipsisType;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiParameter;
import com.intellij.psi.PsiPrimitiveType;
import com.intellij.psi.PsiType;
import com.intellij.psi.PsiTypes;
import com.intellij.psi.PsiWildcardType;
import com.intellij.psi.impl.compiled.ClsParameterImpl;
import com.intellij.psi.tree.IElementType;
import com.intellij.psi.util.PsiTreeUtil;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.axl.compiler.parse.AxolotlLexer;
import org.axl.intellij.lexer.AxlTokenTypes;
import org.axl.intellij.parser.AxlElementTypes;
import org.axl.intellij.psi.AxlFile;
import org.axl.intellij.psi.AxlFunction;
import org.axl.intellij.psi.AxlPsiElement;
import org.axl.intellij.psi.AxlResolver;
import org.axl.intellij.psi.AxlTypeDeclaration;
import org.axl.intellij.psi.AxlTypeParameter;
import org.axl.intellij.psi.AxlVariable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Parameter info: the parameters of the functions, methods and constructors a call may be of, with the one that fits
 * its arguments best highlighted, as the language server's signature help shows them. Axolotl declarations show as
 * they are written; Java methods with Axolotl's type names and the parameter names the IDE knows, from Java sources and
 * from classes compiled with `-parameters`.
 */
public final class AxlParameterInfoHandler implements ParameterInfoHandler<PsiElement, AxlParameterInfoHandler.Signature> {

    /** A signature: what comes before the parentheses, the parameters, and what comes after. */
    public record Signature(String before, List<String> parameters, String after, boolean vararg) {
        /** Whether the signature takes an argument at an index. */
        boolean takes(int index) {
            return index < parameters.size() || vararg && !parameters.isEmpty();
        }

        String text() {
            return before + "(" + String.join(", ", parameters) + ")" + after;
        }
    }

    private static final Map<String, String> AXL_NAMES = Map.of("int", "Int", "Integer", "Int", "long", "Long",
            "boolean", "Boolean", "float", "Float", "double", "Double");

    @Override
    public @Nullable PsiElement findElementForParameterInfo(@NotNull CreateParameterInfoContext context) {
        PsiElement arguments = argumentsAt(context.getFile(), context.getOffset());
        List<Signature> signatures = arguments == null ? List.of() : signatures(arguments.getParent());
        if (signatures.isEmpty()) {
            return null;
        }
        context.setItemsToShow(signatures.toArray());
        return arguments;
    }

    @Override
    public void showParameterInfo(@NotNull PsiElement arguments, @NotNull CreateParameterInfoContext context) {
        context.showHint(arguments, arguments.getTextRange().getStartOffset(), this);
    }

    @Override
    public @Nullable PsiElement findElementForUpdatingParameterInfo(@NotNull UpdateParameterInfoContext context) {
        PsiElement arguments = argumentsAt(context.getFile(), context.getOffset());
        return arguments != null && arguments.equals(context.getParameterOwner()) ? arguments : null;
    }

    @Override
    public void updateParameterInfo(@NotNull PsiElement arguments, @NotNull UpdateParameterInfoContext context) {
        int index = ParameterInfoUtils.getCurrentParameterIndex(arguments.getNode(), context.getOffset(), AxlTokenTypes.of(AxolotlLexer.COMMA));
        context.setCurrentParameter(index);
        List<String> types = PsiTreeUtil.getChildrenOfTypeAsList(arguments, AxlPsiElement.class).stream()
                .map(AxlParameterInfoHandler::literalType).toList();
        Object best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Object item : context.getObjectsToView()) {
            int score = item instanceof Signature signature ? fit(signature, index, types) : Integer.MIN_VALUE;
            if (score > bestScore) {
                best = item;
                bestScore = score;
            }
        }
        context.setHighlightedParameter(best);
    }

    @Override
    public void updateUI(Signature signature, @NotNull ParameterInfoUIContext context) {
        int index = context.getCurrentParameterIndex();
        int current = signature.vararg() ? Math.min(index, signature.parameters().size() - 1) : index;
        int start = -1;
        int end = -1;
        StringBuilder text = new StringBuilder(signature.before()).append('(');
        for (int i = 0; i < signature.parameters().size(); i++) {
            if (i > 0) {
                text.append(", ");
            }
            if (i == current) {
                start = text.length();
                end = start + signature.parameters().get(i).length();
            }
            text.append(signature.parameters().get(i));
        }
        text.append(')').append(signature.after());
        context.setupUIComponentPresentation(text.toString(), start, end, index >= 0 && !signature.takes(index), false, false,
                context.getDefaultParameterColor());
    }

    /**
     * The `(...)` of a call around an offset, when the offset is inside its parentheses and not inside a lambda or block
     * there; null elsewhere, also in the parameters of a declaration.
     */
    static @Nullable PsiElement argumentsAt(PsiFile file, int offset) {
        if (!(file instanceof AxlFile)) {
            return null;
        }
        // The token before the offset: the one after it may be the `{` of a lambda argument.
        PsiElement at = offset > 0 ? file.findElementAt(offset - 1) : file.findElementAt(offset);
        for (PsiElement e = at; e != null && !(e instanceof PsiFile); e = e.getParent()) {
            IElementType type = e.getNode().getElementType();
            if (type == AxlElementTypes.LAMBDA || type == AxlElementTypes.BLOCK) {
                return null;
            }
            ASTNode close = e.getNode().getLastChildNode();
            boolean closed = close != null && close.getElementType() == AxlTokenTypes.RPAREN;
            if (type == AxlElementTypes.ARGUMENTS && offset > e.getTextRange().getStartOffset()
                    && (!closed || offset <= close.getStartOffset())) {
                return e;
            }
        }
        return null;
    }

    /** The signatures of the functions, methods and constructors a call may be of, those with fewer parameters first. */
    static List<Signature> signatures(PsiElement call) {
        List<Signature> result = new ArrayList<>();
        for (PsiElement target : AxlResolver.callTargets(call)) {
            switch (target) {
                case AxlFunction function -> result.add(function(function));
                case AxlTypeDeclaration declaration -> result.addAll(constructors(declaration));
                case PsiMethod method when method.getNavigationElement() instanceof AxlFunction function -> result.add(function(function));
                case PsiMethod method -> result.add(java(method, method.getName()));
                case PsiClass cls when cls.getNavigationElement() instanceof AxlTypeDeclaration declaration -> result.addAll(constructors(declaration));
                case PsiClass cls -> result.addAll(constructors(cls));
                default -> { }
            }
        }
        result.sort(Comparator.comparingInt(s -> s.parameters().size()));
        return result;
    }

    /**
     * Higher for a better fit: a signature that takes the argument at the cursor, then one whose parameters have the
     * types of the arguments written as literals; of equal ones the one with fewer parameters.
     */
    private static int fit(Signature signature, int argument, List<String> arguments) {
        int score = signature.takes(argument) ? 1000 : 0;
        for (int i = 0; i < arguments.size() && i < signature.parameters().size(); i++) {
            String parameter = signature.parameters().get(i);
            String type = parameter.substring(parameter.indexOf(": ") + 1).strip().replace("?", "");
            if (arguments.get(i) != null) {
                score += arguments.get(i).equals(type) ? 10 : -10;
            }
        }
        return score;
    }

    /** The type of a literal argument as Axolotl names it; null for other arguments. */
    private static @Nullable String literalType(PsiElement argument) {
        if (argument.getNode().getElementType() != AxlElementTypes.LITERAL || argument.getFirstChild() == null) {
            return null;
        }
        IElementType token = argument.getFirstChild().getNode().getElementType();
        if (token == AxlTokenTypes.STRING) {
            return "String";
        }
        if (token == AxlTokenTypes.INT) {
            return argument.getText().toLowerCase(Locale.ROOT).endsWith("l") ? "Long" : "Int";
        }
        if (token == AxlTokenTypes.FLOAT) {
            return "Double";
        }
        return token == AxlTokenTypes.of(AxolotlLexer.TRUE) || token == AxlTokenTypes.of(AxolotlLexer.FALSE) ? "Boolean" : null;
    }

    private static Signature function(AxlFunction function) {
        return new Signature("fn " + function.getName() + AxlTypeParameter.text(function.typeParameters()), parameters(function.parameters()),
                function.returnType() == null ? "" : " -> " + function.returnType().getText(), function.isVararg());
    }

    private static List<String> parameters(List<AxlVariable> parameters) {
        return parameters.stream().map(p -> (p.isVararg() ? "vararg " : "") + p.getName() + ": " + (p.type() == null ? "?" : p.type().getText()))
                .toList();
    }

    /** A data class's fields, a class's parameters and its other constructors; enums and interfaces are not called. */
    private static List<Signature> constructors(AxlTypeDeclaration declaration) {
        IElementType kind = declaration.getNode().getElementType();
        if (kind == AxlElementTypes.DATA_CLASS) {
            return List.of(new Signature(declaration.getName(), parameters(declaration.fields()), "", false));
        }
        if (kind != AxlElementTypes.CLASS) {
            return List.of();
        }
        List<Signature> result = new ArrayList<>();
        result.add(new Signature(declaration.getName(), parameters(primaryParameters(declaration)), "", false));
        for (PsiElement child : declaration.getChildren()) {
            PsiElement list = child.getNode().getElementType() == AxlElementTypes.CONSTRUCTOR
                    ? child.getNode().findChildByType(AxlElementTypes.PARAMETER_LIST) == null ? null
                    : child.getNode().findChildByType(AxlElementTypes.PARAMETER_LIST).getPsi() : null;
            if (list != null) {
                List<AxlVariable> parameters = PsiTreeUtil.getChildrenOfTypeAsList(list, AxlVariable.class);
                boolean vararg = !parameters.isEmpty() && parameters.getLast().isVararg();
                result.add(new Signature(declaration.getName(), parameters(parameters), "", vararg));
            }
        }
        return result;
    }

    /** `class Counter(val name: String, var step: Int)`: the fields in the parentheses after the name. */
    private static List<AxlVariable> primaryParameters(AxlTypeDeclaration declaration) {
        List<AxlVariable> result = new ArrayList<>();
        boolean inside = false;
        for (PsiElement child = declaration.getFirstChild(); child != null; child = child.getNextSibling()) {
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

    /** A Java class's constructors; one without parameters when it declares none. */
    private static List<Signature> constructors(PsiClass cls) {
        if (cls.isInterface() || cls.isEnum() || cls.isAnnotationType()) {
            return List.of();
        }
        PsiMethod[] constructors = cls.getConstructors();
        if (constructors.length == 0) {
            return List.of(new Signature(cls.getName(), List.of(), "", false));
        }
        return Arrays.stream(constructors).map(c -> java(c, cls.getName())).toList();
    }

    /** `substring(beginIndex: Int, endIndex: Int) -> String`; a parameter the IDE knows no name of shows its type only. */
    private static Signature java(PsiMethod method, String name) {
        PsiMethod source = method.getNavigationElement() instanceof PsiMethod navigation ? navigation : method;
        PsiParameter[] params = method.getParameterList().getParameters();
        PsiParameter[] named = source.getParameterList().getParametersCount() == params.length ? source.getParameterList().getParameters() : params;
        List<String> parameters = new ArrayList<>();
        for (int i = 0; i < params.length; i++) {
            PsiType type = params[i].getType();
            boolean vararg = type instanceof PsiEllipsisType;
            String text = display(vararg ? ((PsiEllipsisType) type).getComponentType() : type);
            boolean unknown = named[i] instanceof ClsParameterImpl compiled && compiled.isAutoGeneratedName();
            String parameter = unknown ? text : named[i].getName() + ": " + text;
            parameters.add(vararg ? "vararg " + parameter : parameter);
        }
        PsiType result = method.getReturnType();
        boolean nothing = method.isConstructor() || result == null || PsiTypes.voidType().equals(result);
        return new Signature(name, parameters, nothing ? "" : " -> " + display(result), method.isVarArgs());
    }

    /** A Java type as Axolotl writes it: `Int` for `int` and `Integer`, classes by their simple name, `?` after a nullable type. */
    static String display(PsiType type) {
        String text = switch (type) {
            case PsiClassType classType -> {
                String name = classType.getClassName();
                String arguments = classType.getParameterCount() == 0 ? ""
                        : Arrays.stream(classType.getParameters()).map(AxlParameterInfoHandler::display).collect(Collectors.joining(", ", "<", ">"));
                yield AXL_NAMES.getOrDefault(name, name) + arguments;
            }
            case PsiArrayType array -> display(array.getComponentType()) + "[]";
            case PsiWildcardType wildcard -> wildcard.isExtends() ? display(wildcard.getExtendsBound()) : "?";
            case PsiPrimitiveType primitive -> AXL_NAMES.getOrDefault(primitive.getName(), primitive.getName());
            default -> type.getPresentableText();
        };
        boolean nullable = Arrays.stream(type.getAnnotations()).map(PsiAnnotation::getQualifiedName)
                .anyMatch(n -> n != null && (n.equals("Nullable") || n.endsWith(".Nullable")));
        return nullable && !text.endsWith("?") ? text + "?" : text;
    }
}
