package org.axl.lsp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.ast.Decl;
import org.axl.compiler.ast.Expr;
import org.axl.compiler.ast.Import;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.Stmt;
import org.axl.compiler.ast.TypeRef;
import org.axl.compiler.parse.AxolotlLexer;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.CodeActionKind;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.WorkspaceEdit;

/**
 * Quick fixes for the diagnostics whose message shows the rewrite: the import to add, the Axolotl word or call for a
 * Java or Kotlin habit, the `!!` or `?` a value that may be null needs, and the `val` a lambda reads instead of a `var`.
 * The messages are read, so that a fix is offered for exactly what the message says.
 */
final class QuickFixes {

    private static final Pattern ADD_IMPORT = Pattern.compile("add `import ([\\w.]+)`");
    private static final Pattern DID_YOU_MEAN = Pattern.compile("^unknown (?:word|type|function|name|value)? ?`(\\w+)[^`]*`.*?; did you mean `(\\w+)`\\?");
    private static final Pattern WRITE_CALL = Pattern.compile("^unknown function `(\\w+)\\([^`]*\\)`; write `([\\w.]+)\\((?:\\.\\.\\.)?\\)`$");
    private static final Pattern NEW = Pattern.compile("^Axolotl creates objects without `new`");
    private static final Pattern METHOD = Pattern.compile("`(\\w+)` is a method: `\\1\\(\\)`");
    private static final Pattern LAMBDA_ARGUMENT = Pattern.compile("^a lambda argument goes inside the parentheses");
    private static final Pattern MAY_BE_NULL = Pattern.compile("^`(\\w+)` may be null\\b.*`!!`");
    private static final Pattern RESULT_MAY_BE_NULL = Pattern.compile("^the result of `(\\w+)\\(.*`!!`");
    private static final Pattern RESULT_TYPE = Pattern.compile("may be null, but the result type has no `\\?`; add `\\?` to the result type");
    private static final Pattern CHANGING_VAR = Pattern.compile("^a lambda uses a `var` that changes; copy it to a `val` first");

    private final Workspace workspace;
    private final References references;

    QuickFixes(Workspace workspace) {
        this.workspace = workspace;
        this.references = new References(workspace);
    }

    /** The fixes for the diagnostics of a document that the editor asks about. */
    List<CodeAction> fixes(String uri, List<Diagnostic> diagnostics) {
        Document document = workspace.document(uri);
        List<CodeAction> result = new ArrayList<>();
        if (document == null) {
            return result;
        }
        for (Diagnostic diagnostic : diagnostics) {
            CodeAction fix = fix(document, diagnostic);
            if (fix != null) {
                fix.setDiagnostics(List.of(diagnostic));
                fix.setKind(CodeActionKind.QuickFix);
                fix.setIsPreferred(true);
                result.add(fix);
            }
        }
        return result;
    }

    private CodeAction fix(Document document, Diagnostic diagnostic) {
        String message = diagnostic.getMessage();
        int line = diagnostic.getRange().getStart().getLine();
        Token token = line < document.lines.size() ? document.tokenAt(line, diagnostic.getRange().getStart().getCharacter()) : null;
        Matcher m;
        if ((m = ADD_IMPORT.matcher(message)).find()) {
            return addImport(document, m.group(1));
        }
        if (token == null) {
            return null;
        }
        String text = token.getText();
        if ((m = DID_YOU_MEAN.matcher(message)).find() && m.group(1).equals(text) && token.getType() == AxolotlLexer.IDENTIFIER) {
            return action("Change to `" + m.group(2) + "`", document, replace(document, token, m.group(2)));
        }
        if ((m = WRITE_CALL.matcher(message)).find() && m.group(1).equals(text)) {
            return action("Change to `" + m.group(2) + "`", document, replace(document, token, m.group(2)));
        }
        if (NEW.matcher(message).find() && text.equals("new")) {
            Token next = document.next(token);
            return next == null ? null : action("Remove `new`", document,
                    new TextEdit(new Range(start(document, token), start(document, next)), ""));
        }
        if ((m = METHOD.matcher(message)).find() && m.group(1).equals(text)) {
            Position end = end(document, token);
            return action("Call `" + text + "()`", document, new TextEdit(new Range(end, end), "()"));
        }
        if (LAMBDA_ARGUMENT.matcher(message).find() && token.getType() == AxolotlLexer.LBRACE) {
            return lambdaInParentheses(document, token);
        }
        if ((m = MAY_BE_NULL.matcher(message)).find()) {
            return notNull(document, token, m.group(1));
        }
        if ((m = RESULT_MAY_BE_NULL.matcher(message)).find() && m.group(1).equals(text)) {
            Token close = closing(document, document.next(token));
            if (close == null) {
                return null;
            }
            Position end = end(document, close);
            return action("Add `!!` after the call of `" + text + "`", document, new TextEdit(new Range(end, end), "!!"));
        }
        if (RESULT_TYPE.matcher(message).find()) {
            return nullableResult(document, line);
        }
        if (CHANGING_VAR.matcher(message).find() && token.getType() == AxolotlLexer.IDENTIFIER) {
            return copyToVal(document, token);
        }
        return null;
    }

    /** After the last import, or after the `package` line with an empty line around it. */
    private static CodeAction addImport(Document document, String name) {
        if (document.ast == null || document.ast.imports().stream().anyMatch(i -> i.kind() == Import.Kind.TYPE && i.name().equals(name))) {
            return null;
        }
        List<Import> imports = document.ast.imports();
        Position at;
        String text;
        if (!imports.isEmpty()) {
            at = new Position(imports.getLast().pos().line(), 0);
            text = "import " + name + "\n";
        } else if (document.ast.packagePos() != null) {
            at = new Position(document.ast.packagePos().line(), 0);
            text = "\nimport " + name + "\n";
        } else {
            at = new Position(0, 0);
            text = "import " + name + "\n\n";
        }
        return action("Add `import " + name + "`", document, new TextEdit(new Range(at, at), text));
    }

    /**
     * `xs.forEach { ... }` becomes `xs.forEach({ ... })`, and `f(a) { ... }` becomes `f(a, { ... })`: the lambda moves into
     * the parentheses of the call before its brace.
     */
    private static CodeAction lambdaInParentheses(Document document, Token brace) {
        Token close = closing(document, brace);
        Token before = document.previous(brace);
        if (close == null || before == null) {
            return null;
        }
        List<TextEdit> edits = new ArrayList<>();
        if (before.getType() == AxolotlLexer.RPAREN) {
            Token inside = document.previous(before);
            String separator = inside != null && inside.getType() == AxolotlLexer.LPAREN ? "" : ", ";
            edits.add(new TextEdit(new Range(start(document, before), start(document, brace)), separator));
        } else if (before.getType() == AxolotlLexer.IDENTIFIER) {
            edits.add(new TextEdit(new Range(end(document, before), start(document, brace)), "("));
        } else {
            return null;
        }
        Position end = end(document, close);
        edits.add(new TextEdit(new Range(end, end), ")"));
        return action("Put the lambda inside the parentheses", document, edits.toArray(TextEdit[]::new));
    }

    /** `n.length()` becomes `n!!.length()` when the value before the dot is the one the message names. */
    private static CodeAction notNull(Document document, Token token, String value) {
        Token dot = token.getType() == AxolotlLexer.DOT ? token : document.previous(token);
        Token receiver = dot == null || dot.getType() != AxolotlLexer.DOT ? null : document.previous(dot);
        if (receiver == null || !receiver.getText().equals(value) || receiver.getType() != AxolotlLexer.IDENTIFIER) {
            return null;
        }
        Position end = end(document, receiver);
        return action("Add `!!` after `" + value + "`", document, new TextEdit(new Range(end, end), "!!"));
    }

    /** The result type of the function around a line gets a `?`. */
    private static CodeAction nullableResult(Document document, int line) {
        if (document.ast == null) {
            return null;
        }
        Pos at = new Pos(line + 1, document.lines.get(line).length() + 1);
        Decl.Function function = null;
        for (Decl decl : document.ast.decls()) {
            List<Decl.Function> candidates = switch (decl) {
                case Decl.Function fn -> List.of(fn);
                case Decl.ClassDecl c -> c.methods();
                case Decl.DataClass d -> d.methods();
                case Decl.EnumDecl e -> e.methods();
                case Decl.Interface i -> i.methods();
                default -> List.of();
            };
            for (Decl.Function fn : candidates) {
                if (Symbols.before(fn.pos(), at) && (function == null || Symbols.before(function.pos(), fn.pos()))) {
                    function = fn;
                }
            }
        }
        TypeRef type = function == null ? null : function.returnType();
        if (type == null || type.nullable()) {
            return null;
        }
        Token last = typeEnd(document, type);
        if (last == null) {
            return null;
        }
        Position end = end(document, last);
        return action("Make the result type `" + Hovers.typeText(type) + "?`", document, new TextEdit(new Range(end, end), "?"));
    }

    /** The last token of a written type: its name, maybe qualified, and its type arguments. */
    private static Token typeEnd(Document document, TypeRef type) {
        int index = document.firstTokenFrom(type.pos());
        Token last = index < document.tokens.size() ? document.tokens.get(index) : null;
        if (last == null || last.getType() != AxolotlLexer.IDENTIFIER) {
            return null;
        }
        Token next = document.next(last);
        while (next != null && next.getType() == AxolotlLexer.DOT && document.next(next) != null
                && document.next(next).getType() == AxolotlLexer.IDENTIFIER) {
            last = document.next(next);
            next = document.next(last);
        }
        if (next == null || next.getType() != AxolotlLexer.LT) {
            return last;
        }
        int depth = 0;
        for (Token token = next; token != null; token = document.next(token)) {
            if (token.getType() == AxolotlLexer.LT) {
                depth++;
            } else if (token.getType() == AxolotlLexer.GT && --depth == 0) {
                return token;
            }
        }
        return null;
    }

    /**
     * `xs |> map { it + v }` for a `var v` gets `val vCopy = v` on a line of its own before the statement, and the lambda
     * reads `vCopy`.
     */
    private CodeAction copyToVal(Document document, Token name) {
        if (document.ast == null) {
            return null;
        }
        Pos pos = Document.start(name);
        Expr.Lambda lambda = Statements.lambdaAt(document.ast, pos);
        Stmt statement = lambda == null ? null : Statements.containing(document.ast, lambda.pos());
        if (statement == null) {
            return null;
        }
        int line = statement.pos().line() - 1;
        String lineText = document.lines.get(line);
        String indent = lineText.substring(0, lineText.length() - lineText.stripLeading().length());
        if (indent.length() != statement.pos().column() - 1) {
            return null;
        }
        String copy = name.getText() + "Copy";
        for (int n = 2; isVisible(document, pos, copy); n++) {
            copy = name.getText() + "Copy" + n;
        }
        References.Place target = references.target(document, document, name.getLine() - 1, document.utf16Column(name.getLine() - 1,
                name.getCharPositionInLine()));
        List<TextEdit> edits = new ArrayList<>();
        edits.add(new TextEdit(new Range(new Position(line, 0), new Position(line, 0)),
                indent + "val " + copy + " = " + Keywords.quoted(name.getText()) + "\n"));
        for (Token token : document.tokens.subList(document.firstTokenFrom(lambda.pos()), document.firstTokenFrom(lambda.end()))) {
            Token previous = document.previous(token);
            boolean member = previous != null && (previous.getType() == AxolotlLexer.DOT || previous.getType() == AxolotlLexer.SAFE_DOT);
            if (token.getType() == AxolotlLexer.IDENTIFIER && token.getText().equals(name.getText()) && !member
                    && target != null && target.equals(references.target(document, document, token.getLine() - 1,
                    document.utf16Column(token.getLine() - 1, token.getCharPositionInLine())))) {
                edits.add(replace(document, token, copy));
            }
        }
        return action("Copy `" + name.getText() + "` to a `val` before the statement", document, edits.toArray(TextEdit[]::new));
    }

    private static boolean isVisible(Document document, Pos pos, String name) {
        return Symbols.visibleAt(document.withPackage(), pos).stream().anyMatch(s -> s.name().equals(name))
                || document.tokens.stream().anyMatch(t -> t.getType() == AxolotlLexer.IDENTIFIER && t.getText().equals(name));
    }

    /** The `)` or `}` that closes the `(` or `{` token. */
    private static Token closing(Document document, Token open) {
        if (open == null || open.getType() != AxolotlLexer.LPAREN && open.getType() != AxolotlLexer.LBRACE) {
            return null;
        }
        int depth = 0;
        for (Token token = open; token != null; token = document.next(token)) {
            int kind = token.getType();
            if (kind == AxolotlLexer.LPAREN || kind == AxolotlLexer.LBRACE) {
                depth++;
            } else if (kind == AxolotlLexer.RPAREN || kind == AxolotlLexer.RBRACE) {
                depth--;
                if (depth == 0) {
                    return token;
                }
            }
        }
        return null;
    }

    private static TextEdit replace(Document document, Token token, String text) {
        return new TextEdit(new Range(start(document, token), end(document, token)), text);
    }

    private static Position start(Document document, Token token) {
        return document.position(Document.start(token));
    }

    private static Position end(Document document, Token token) {
        return document.position(Document.end(token));
    }

    private static CodeAction action(String title, Document document, TextEdit... edits) {
        CodeAction action = new CodeAction(title);
        action.setEdit(new WorkspaceEdit(Map.of(document.uri, List.of(edits))));
        return action;
    }
}
