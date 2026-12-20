package org.axl.intellij.annotate;

import com.intellij.codeInspection.util.IntentionFamilyName;
import com.intellij.modcommand.ActionContext;
import com.intellij.modcommand.ModCommandAction;
import com.intellij.modcommand.ModPsiUpdater;
import com.intellij.modcommand.PsiUpdateModCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.tree.IElementType;
import com.intellij.psi.util.PsiTreeUtil;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.axl.compiler.MessageFix;
import org.axl.compiler.parse.AxolotlLexer;
import org.axl.intellij.lexer.AxlTokenTypes;
import org.axl.intellij.parser.AxlElementTypes;
import org.axl.intellij.psi.AxlFile;
import org.axl.intellij.psi.AxlFunction;
import org.axl.intellij.psi.AxlImport;
import org.axl.intellij.psi.AxlNamedElement;
import org.axl.intellij.psi.AxlReferenceExpression;
import org.axl.intellij.psi.AxlResolver;
import org.axl.intellij.psi.AxlType;
import org.axl.intellij.refactor.AxlNamesValidator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Quick fixes for the messages that show their rewrite, read with the compiler's {@link MessageFix} as the language
 * server reads them: the import to add, the Axolotl word or call for a Java or Kotlin habit, the `!!` or `?` a value
 * that may be null needs, and the `val` a lambda reads instead of a `var`. A fix is offered only where the code at the
 * message is what the message names.
 */
final class MessageFixes {

    /** `[AXL100]` after a message of `axl check`. */
    private static final Pattern CODE = Pattern.compile(" \\[AXL\\d+]$");

    /** A replacement of a range of the file's text. */
    record Edit(int start, int end, String text) {}

    private MessageFixes() {}

    /** The fix for a message at an offset of a file, or null. */
    static @Nullable ModCommandAction fixFor(PsiFile file, int offset, String message) {
        MessageFix shown = MessageFix.of(CODE.matcher(message).replaceFirst(""));
        PsiElement token = file.findElementAt(offset);
        if (shown == null || token == null || !(file instanceof AxlFile)) {
            return null;
        }
        String name = shown.name();
        String replacement = shown.replacement();
        return switch (shown.kind()) {
            case ADD_IMPORT -> fix(token, "Add `import " + replacement + "`", t -> addImport((AxlFile) t.getContainingFile(), replacement));
            case REPLACE_NAME -> fix(token, "Change to `" + replacement + "`", t -> is(t, AxlTokenTypes.IDENTIFIER) && t.getText().equals(name)
                    ? List.of(new Edit(t.getTextRange().getStartOffset(), t.getTextRange().getEndOffset(), replacement)) : null);
            case REMOVE_NEW -> fix(token, "Remove `new`", MessageFixes::removeNew);
            case CALL_METHOD -> fix(token, "Call `" + name + "()`", t -> t.getText().equals(name)
                    ? List.of(insert(t.getTextRange().getEndOffset(), "()")) : null);
            case LAMBDA_IN_PARENTHESES -> fix(token, "Put the lambda inside the parentheses", MessageFixes::lambdaInParentheses);
            case NOT_NULL_VALUE -> fix(token, "Add `!!` after `" + name + "`", t -> notNull(t, name));
            case NOT_NULL_RESULT -> fix(token, "Add `!!` after the call of `" + name + "`", t -> notNullResult(t, name));
            case NULLABLE_RESULT -> {
                AxlType type = resultType(token);
                yield type == null ? null : fix(token, "Make the result type `" + type.getText() + "?`", t -> {
                    AxlType written = resultType(t);
                    return written == null ? null : List.of(insert(written.getTextRange().getEndOffset(), "?"));
                });
            }
            case COPY_VAR -> is(token, AxlTokenTypes.IDENTIFIER)
                    ? fix(token, "Copy `" + token.getText() + "` to a `val` before the statement", MessageFixes::copyToVal) : null;
        };
    }

    /** The fix when its edits can be made at the token now; they are found again in the copy that the fix changes. */
    private static @Nullable ModCommandAction fix(PsiElement token, String title, Function<PsiElement, List<Edit>> edits) {
        List<Edit> now = edits.apply(token);
        return now == null || now.isEmpty() ? null : new TextFix(token, title, edits);
    }

    /** After the last import, or after the `package` line with an empty line between them. */
    private static @Nullable List<Edit> addImport(AxlFile file, String name) {
        List<AxlImport> imports = file.imports();
        if (imports.stream().anyMatch(i -> i.kind() == AxlImport.Kind.TYPE && i.qualifiedName().equals(name))) {
            return null;
        }
        if (!imports.isEmpty()) {
            return List.of(insert(imports.getLast().getTextRange().getEndOffset(), "\nimport " + name));
        }
        PsiElement pkg = file.getNode().findChildByType(AxlElementTypes.PACKAGE) == null ? null
                : file.getNode().findChildByType(AxlElementTypes.PACKAGE).getPsi();
        return List.of(pkg != null ? insert(pkg.getTextRange().getEndOffset(), "\n\nimport " + name) : insert(0, "import " + name + "\n\n"));
    }

    private static @Nullable List<Edit> removeNew(PsiElement token) {
        PsiElement next = token.getText().equals("new") ? PsiTreeUtil.nextCodeLeaf(token) : null;
        return next == null ? null : List.of(new Edit(token.getTextRange().getStartOffset(), next.getTextRange().getStartOffset(), ""));
    }

    /**
     * `xs.forEach { ... }` becomes `xs.forEach({ ... })`, and `f(a) { ... }` becomes `f(a, { ... })`: the lambda moves into
     * the parentheses of the call before its brace.
     */
    private static @Nullable List<Edit> lambdaInParentheses(PsiElement brace) {
        PsiElement close = is(brace, AxlTokenTypes.LBRACE) ? closing(brace) : null;
        PsiElement before = PsiTreeUtil.prevCodeLeaf(brace);
        if (close == null || before == null) {
            return null;
        }
        List<Edit> edits = new ArrayList<>();
        int braceStart = brace.getTextRange().getStartOffset();
        if (is(before, AxlTokenTypes.RPAREN)) {
            PsiElement inside = PsiTreeUtil.prevCodeLeaf(before);
            edits.add(new Edit(before.getTextRange().getStartOffset(), braceStart, inside != null && is(inside, AxlTokenTypes.LPAREN) ? "" : ", "));
        } else if (is(before, AxlTokenTypes.IDENTIFIER)) {
            edits.add(new Edit(before.getTextRange().getEndOffset(), braceStart, "("));
        } else {
            return null;
        }
        edits.add(insert(close.getTextRange().getEndOffset(), ")"));
        return edits;
    }

    /** `n.length()` becomes `n!!.length()` when the value before the dot is the one the message names. */
    private static @Nullable List<Edit> notNull(PsiElement token, String value) {
        PsiElement dot = is(token, AxlTokenTypes.of(AxolotlLexer.DOT)) ? token : PsiTreeUtil.prevCodeLeaf(token);
        PsiElement receiver = dot == null || !is(dot, AxlTokenTypes.of(AxolotlLexer.DOT)) ? null : PsiTreeUtil.prevCodeLeaf(dot);
        if (receiver == null || !is(receiver, AxlTokenTypes.IDENTIFIER) || !receiver.getText().equals(value)) {
            return null;
        }
        return List.of(insert(receiver.getTextRange().getEndOffset(), "!!"));
    }

    private static @Nullable List<Edit> notNullResult(PsiElement token, String name) {
        PsiElement close = token.getText().equals(name) ? closing(PsiTreeUtil.nextCodeLeaf(token)) : null;
        return close == null ? null : List.of(insert(close.getTextRange().getEndOffset(), "!!"));
    }

    /** The written result type of the function around a place, when it has no `?`. */
    private static @Nullable AxlType resultType(PsiElement place) {
        AxlFunction function = PsiTreeUtil.getParentOfType(place, AxlFunction.class);
        AxlType type = function == null ? null : function.returnType();
        return type == null || type.getText().endsWith("?") ? null : type;
    }

    /**
     * `xs |> map { it + v }` for a `var v` gets `val vCopy = v` on a line of its own before the statement, and the lambda
     * reads `vCopy`.
     */
    private static @Nullable List<Edit> copyToVal(PsiElement name) {
        PsiElement lambda = PsiTreeUtil.findFirstParent(name, e -> e.getNode() != null && e.getNode().getElementType() == AxlElementTypes.LAMBDA);
        PsiElement statement = lambda;
        while (statement != null && statement.getParent() != null && statement.getParent().getNode().getElementType() != AxlElementTypes.BLOCK) {
            statement = statement.getParent();
        }
        PsiElement target = targetOf(name);
        Document document = name.getContainingFile().getViewProvider().getDocument();
        if (statement == null || statement.getParent() == null || target == null || document == null) {
            return null;
        }
        int start = statement.getTextRange().getStartOffset();
        int lineStart = document.getLineStartOffset(document.getLineNumber(start));
        String indent = document.getText(new TextRange(lineStart, start));
        if (!indent.isBlank()) {
            return null;
        }
        String text = name.getText().replace("`", "");
        String copy = text + "Copy";
        for (int n = 2; isUsed(name, copy); n++) {
            copy = text + "Copy" + n;
        }
        List<Edit> edits = new ArrayList<>();
        edits.add(insert(lineStart, indent + "val " + copy + " = " + AxlNamesValidator.quoted(text) + "\n"));
        for (PsiElement leaf = PsiTreeUtil.firstChild(lambda); leaf != null && lambda.getTextRange().contains(leaf.getTextRange());
                leaf = PsiTreeUtil.nextLeaf(leaf)) {
            PsiElement previous = PsiTreeUtil.prevCodeLeaf(leaf);
            boolean member = previous != null && (is(previous, AxlTokenTypes.of(AxolotlLexer.DOT)) || is(previous, AxlTokenTypes.of(AxolotlLexer.SAFE_DOT)));
            if (is(leaf, AxlTokenTypes.IDENTIFIER) && leaf.getText().equals(name.getText()) && !member && target.equals(targetOf(leaf))) {
                edits.add(new Edit(leaf.getTextRange().getStartOffset(), leaf.getTextRange().getEndOffset(), copy));
            }
        }
        return edits;
    }

    private static @Nullable PsiElement targetOf(PsiElement identifier) {
        return identifier.getParent() instanceof AxlReferenceExpression ref && ref.getReference() != null ? ref.getReference().resolve() : null;
    }

    /** A name the file spells somewhere, or one visible at a place. */
    private static boolean isUsed(PsiElement place, String name) {
        for (PsiElement leaf = PsiTreeUtil.firstChild(place.getContainingFile()); leaf != null; leaf = PsiTreeUtil.nextLeaf(leaf)) {
            if (is(leaf, AxlTokenTypes.IDENTIFIER) && leaf.getText().replace("`", "").equals(name)) {
                return true;
            }
        }
        return AxlResolver.visibleDeclarations(place).stream()
                .anyMatch(d -> d instanceof AxlNamedElement named && name.equals(named.getName()));
    }

    /** The `)` or `}` that closes a `(` or `{`. */
    private static @Nullable PsiElement closing(@Nullable PsiElement open) {
        if (open == null || !is(open, AxlTokenTypes.LPAREN) && !is(open, AxlTokenTypes.LBRACE)) {
            return null;
        }
        int depth = 0;
        for (PsiElement token = open; token != null; token = PsiTreeUtil.nextCodeLeaf(token)) {
            if (is(token, AxlTokenTypes.LPAREN) || is(token, AxlTokenTypes.LBRACE)) {
                depth++;
            } else if ((is(token, AxlTokenTypes.RPAREN) || is(token, AxlTokenTypes.RBRACE)) && --depth == 0) {
                return token;
            }
        }
        return null;
    }

    private static boolean is(PsiElement element, IElementType type) {
        return element.getNode() != null && element.getNode().getElementType() == type;
    }

    private static Edit insert(int offset, String text) {
        return new Edit(offset, offset, text);
    }

    /** Replaces ranges of the text; the edits are found from the token in the copy of the file that the fix changes. */
    private static final class TextFix extends PsiUpdateModCommandAction<PsiElement> {

        private final String title;
        private final Function<PsiElement, List<Edit>> edits;

        TextFix(PsiElement token, String title, Function<PsiElement, List<Edit>> edits) {
            super(token);
            this.title = title;
            this.edits = edits;
        }

        @Override
        public @IntentionFamilyName @NotNull String getFamilyName() {
            return title;
        }

        @Override
        protected void invoke(@NotNull ActionContext context, @NotNull PsiElement token, @NotNull ModPsiUpdater updater) {
            PsiFile file = token.getContainingFile();
            Document document = file.getViewProvider().getDocument();
            List<Edit> ordered = new ArrayList<>(Objects.requireNonNullElse(edits.apply(token), List.of()));
            ordered.sort(Comparator.comparingInt(Edit::start).reversed());
            for (Edit edit : ordered) {
                document.replaceString(edit.start(), edit.end(), edit.text());
            }
            PsiDocumentManager.getInstance(file.getProject()).commitDocument(document);
        }
    }
}
