package org.axl.intellij.refactor;

import com.intellij.codeInsight.completion.CompletionContributor;
import com.intellij.codeInsight.completion.CompletionParameters;
import com.intellij.codeInsight.completion.CompletionProvider;
import com.intellij.codeInsight.completion.CompletionResultSet;
import com.intellij.codeInsight.completion.CompletionType;
import com.intellij.codeInsight.completion.PrioritizedLookupElement;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.patterns.PlatformPatterns;
import com.intellij.psi.PsiElement;
import com.intellij.psi.util.PsiTreeUtil;
import com.intellij.util.ProcessingContext;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.axl.compiler.parse.AxolotlLexer;
import org.axl.intellij.AxlLanguage;
import org.axl.intellij.lexer.AxlTokenTypes;
import org.axl.intellij.parser.AxlElementTypes;
import org.axl.intellij.psi.AxlArgumentLabel;
import org.axl.intellij.psi.AxlReference;
import org.axl.intellij.psi.AxlReferenceExpression;
import org.jetbrains.annotations.NotNull;

/**
 * Keywords that fit the place, prelude functions, and the labels of the parameters at the start of an argument; names and
 * members come from the references themselves.
 */
public final class AxlCompletionContributor extends CompletionContributor {

    private static final List<String> PRELUDE = List.of("println", "print", "readLine", "Ok", "Err");
    private static final List<String> PIPE_STAGES = List.of("filter", "map", "flatMap", "mapResult", "peek", "sorted", "distinct",
            "limit", "skip", "forEach", "anyMatch", "allMatch", "noneMatch", "count", "first", "toSet", "join", "groupBy", "sum");

    public AxlCompletionContributor() {
        extend(CompletionType.BASIC, PlatformPatterns.psiElement().withLanguage(AxlLanguage.INSTANCE), new CompletionProvider<>() {
            @Override
            protected void addCompletions(@NotNull CompletionParameters parameters, @NotNull ProcessingContext context,
                                          @NotNull CompletionResultSet result) {
                PsiElement position = parameters.getPosition();
                if (position.getParent().getNode().getElementType() == AxlElementTypes.PIPE_STAGE) {
                    PIPE_STAGES.forEach(stage -> result.addElement(LookupElementBuilder.create(stage)));
                    return;
                }
                if (position.getParent() instanceof AxlArgumentLabel label) {
                    labels(label, false, result);
                    return;
                }
                if (position.getParent() instanceof AxlReferenceExpression ref && ref.qualifier() == null) {
                    labels(ref, true, result);
                }
                if (position.getParent() instanceof AxlReferenceExpression ref && ref.qualifier() != null
                        || AxlReference.isInType(position) || AxlReference.isAnnotationName(position)) {
                    return;
                }
                AxlKeywords.at(position).forEach(k -> result.addElement(LookupElementBuilder.create(k).bold()));
                PRELUDE.forEach(p -> result.addElement(LookupElementBuilder.create(p).withTailText("()", true)));
            }
        });
    }

    /**
     * At the start of an argument, the labels of the parameters of what the call calls, the parameter of this argument
     * first; equals: with ` = ` after the name, where no label is written yet.
     */
    private static void labels(PsiElement argument, boolean equals, CompletionResultSet result) {
        PsiElement arguments = argument.getParent();
        PsiElement before = PsiTreeUtil.prevCodeLeaf(argument);
        if (arguments == null || arguments.getNode().getElementType() != AxlElementTypes.ARGUMENTS || before == null
                || before.getNode().getElementType() != AxlTokenTypes.LPAREN && before.getNode().getElementType() != AxlTokenTypes.of(AxolotlLexer.COMMA)) {
            return;
        }
        int index = 0;
        for (PsiElement child = arguments.getFirstChild(); child != null && child != argument; child = child.getNextSibling()) {
            index += child.getNode().getElementType() == AxlTokenTypes.of(AxolotlLexer.COMMA) ? 1 : 0;
        }
        Set<String> offered = new HashSet<>();
        for (AxlParameterInfoHandler.Signature signature : AxlParameterInfoHandler.signatures(arguments.getParent())) {
            for (int i = 0; i < signature.parameters().size(); i++) {
                String name = signature.name(i);
                if (name != null && offered.add(name)) {
                    LookupElementBuilder label = LookupElementBuilder.create(AxlNamesValidator.quoted(name) + (equals ? " = " : ""))
                            .withPresentableText(name + " =").withLookupString(name).withTypeText(signature.parameters().get(i));
                    result.addElement(PrioritizedLookupElement.withPriority(label, i == index ? 2 : 1));
                }
            }
        }
    }
}
