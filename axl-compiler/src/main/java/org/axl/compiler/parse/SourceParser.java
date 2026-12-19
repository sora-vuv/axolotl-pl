package org.axl.compiler.parse;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.antlr.v4.runtime.BailErrorStrategy;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.WritableToken;
import org.antlr.v4.runtime.atn.PredictionMode;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.antlr.v4.runtime.tree.ParseTree;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.ErrorCode;
import org.axl.compiler.LargeStack;
import org.axl.compiler.ast.Pos;
import org.axl.compiler.ast.SourceFile;

public final class SourceParser {

    // The escapes Java knows in strings and characters.
    private static final Pattern ESCAPE = Pattern.compile(
            "\\\\(?:[btnfr\"'\\\\]|[0-3]?[0-7]{1,2}|u+[0-9a-fA-F]{4})");

    // The class file format stores a string constant's length in two bytes.
    private static final int MAX_CONSTANT_BYTES = 65535;

    private static final Pattern BRACED_TEMPLATE = Pattern.compile("(?<!\\\\)\\$\\{");

    // The words the lexer takes as keywords, read from its vocabulary.
    private static final Set<String> LEXER_KEYWORDS = IntStream.rangeClosed(1, AxolotlLexer.VOCABULARY.getMaxTokenType())
            .mapToObj(AxolotlLexer.VOCABULARY::getLiteralName)
            .filter(literal -> literal != null && literal.matches("'[a-z]+'"))
            .map(literal -> literal.substring(1, literal.length() - 1))
            .collect(Collectors.toUnmodifiableSet());

    // The Axolotl keywords that Java reserves as well.
    private static final Set<String> JAVA_KEYWORDS = Set.of("package", "import", "private", "return", "break", "continue",
            "if", "else", "while", "class", "enum", "interface", "for", "try", "throw", "true", "false", "null");

    /** file is null when the source has syntax errors, except those that leave a valid tree. */
    public record Result(SourceFile file, List<AxlDiagnostic> diagnostics) {}

    /** The parse and the information an incremental build needs before choosing the files to translate. */
    public record BuildParse(Result result, boolean hasArgumentLabels) {
        private BuildParse(List<AxlDiagnostic> diagnostics) {
            this(new Result(null, diagnostics), false);
        }
    }

    private SourceParser() {}

    /**
     * The faster SLL prediction first; the line predicates make full LL prediction slow on long
     * expressions. Only input that SLL cannot handle, which includes all broken input, is parsed again,
     * with LL prediction around the places where it fails; windowed: false predicts with LL throughout.
     */
    private static AxolotlParser.CompilationUnitContext parseTree(CommonTokenStream tokens, BaseErrorListener errors, boolean windowed) {
        var fast = new AxolotlParser(tokens);
        fast.removeErrorListeners();
        fast.getInterpreter().setPredictionMode(PredictionMode.SLL);
        fast.setErrorHandler(new BailErrorStrategy());
        try {
            return fast.compilationUnit();
        } catch (ParseCancellationException e) {
            if (windowed) {
                return WindowedParse.parse(tokens, errors, e.getCause() instanceof RecognitionException cause ? cause : null);
            }
            tokens.seek(0);
            var full = new AxolotlParser(tokens);
            full.removeErrorListeners();
            full.addErrorListener(errors);
            return full.compilationUnit();
        }
    }

    private static String lexerMessage(String msg) {
        return "unexpected character `" + msg.replaceFirst("^token recognition error at: '", "").replaceFirst("'$", "") + "`";
    }

    private static final Set<Integer> DECLARATION_STARTS = Set.of(AxolotlLexer.FN, AxolotlLexer.VAL, AxolotlLexer.VAR,
            AxolotlLexer.PRIVATE, AxolotlLexer.IMPORT);

    /** Characters that cannot be seen are named by their number. */
    private static String unexpected(int c) {
        if (Character.isISOControl(c)) {
            return String.format("unexpected control character U+%04X", c);
        }
        int type = Character.getType(c);
        boolean invisible = Character.isWhitespace(c) || Character.isSpaceChar(c) || type == Character.FORMAT
                || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR;
        return invisible ? String.format("unexpected invisible character U+%04X; remove it or type a plain space", c)
                : "unexpected character `" + Character.toString(c) + "`";
    }

    /** Characters that start no token, names Java would reject, and unclosed strings and comments. */
    private static List<AxlDiagnostic> lexicalErrors(String path, CommonTokenStream tokens) {
        List<AxlDiagnostic> errors = new ArrayList<>();
        List<Token> all = tokens.getTokens();
        for (int i = 0; i < all.size(); i++) {
            Token t = all.get(i);
            // A word or symbol from Java or Kotlin gets more than "unexpected" from the parser; once is enough.
            String habit = Habits.of(all, i);
            String message = habit != null ? habit : tokenProblem(all, i);
            int line = t.getLine();
            boolean repeated = habit != null && errors.stream().anyMatch(d -> d.message().equals(habit));
            if (message != null && !repeated && errors.stream().noneMatch(d -> d.line() == line)) {
                errors.add(AxlDiagnostic.error(path, line, t.getCharPositionInLine() + 1, ErrorCode.SYNTAX, message));
            }
        }
        return errors;
    }

    private static String tokenProblem(List<Token> all, int i) {
        Token t = all.get(i);
        if (t.getType() == AxolotlLexer.UNKNOWN_CHAR) {
            return switch (t.getText()) {
                case "\"" -> "unclosed string: add `\"` before the end of the line";
                case "'" -> adjacent(all, i) && all.get(i + 1).getText().equals("'")
                        ? "a character literal holds one character; put one between the quotes"
                        : "unclosed character literal: add `'`";
                // The `[` before it has been explained, once per message.
                case "]" -> closesBracket(all, i) ? null : unexpected(']');
                default -> unexpected(t.getText().codePointAt(0));
            };
        }
        if ((t.getType() == AxolotlLexer.IMPORT || t.getType() == AxolotlLexer.PACKAGE)
                && (previousCode(all, i) < 0 || all.get(previousCode(all, i)).getLine() < t.getLine())
                && (nextCode(all, i) >= all.size() || all.get(nextCode(all, i)).getLine() > t.getLine())) {
            return "`" + t.getText() + "` needs a name after it on the same line";
        }
        if (t.getType() == AxolotlLexer.SLASH && i + 1 < all.size() && all.get(i + 1).getType() == AxolotlLexer.STAR
                && all.get(i + 1).getStartIndex() == t.getStopIndex() + 1) {
            return "unclosed comment: add `*/`";
        }
        if (t.getType() == AxolotlLexer.INT_LITERAL && t.getText().matches("0[0-9_]+[lL]?")) {
            return "a number cannot start with 0: Java would read `" + t.getText() + "` as octal";
        }
        if ((t.getType() == AxolotlLexer.PLUS || t.getType() == AxolotlLexer.MINUS) && adjacent(all, i)
                && all.get(i + 1).getType() == t.getType()) {
            return "Axolotl has no `" + t.getText() + t.getText() + "`; write `" + t.getText() + "= 1`";
        }
        if (t.getType() == AxolotlLexer.INT_LITERAL && adjacent(all, i) && all.get(i + 1).getType() == AxolotlLexer.DOT) {
            Token after = adjacent(all, i + 1) ? all.get(i + 2) : null;
            if (after != null && after.getType() == AxolotlLexer.DOT) {
                return Habits.inForHeader(all, i) ? null : Habits.ranges(all, i);
            }
            return numberWithDot(t, after);
        }
        if (t.getType() == AxolotlLexer.INT_LITERAL || t.getType() == AxolotlLexer.FLOAT_LITERAL) {
            return numberProblem(t, afterUnaryMinus(all, i), i + 1 < all.size() ? all.get(i + 1) : null);
        }
        if (t.getType() == AxolotlLexer.STRING_LITERAL || t.getType() == AxolotlLexer.CHAR_LITERAL) {
            return textProblem(t);
        }
        if (t.getType() == AxolotlLexer.IDENTIFIER && t.getText().startsWith("`")) {
            return quotedProblem(all, i);
        }
        if (t.getType() == AxolotlLexer.IDENTIFIER && !isJavaName(t.getText())) {
            return "`" + t.getText() + "` is not a valid name: use the letters A to Z and a to z, digits and `_`";
        }
        return null;
    }

    /**
     * Backticks quote an Axolotl keyword that Java takes as a name, such as Mockito's `when`; a name that is no keyword,
     * such as Kotlin's System.`in`, is written as it is.
     */
    private static String quotedProblem(List<Token> all, int i) {
        String text = all.get(i).getText();
        String name = text.substring(1, text.length() - 1);
        if (!isJavaName(name)) {
            return "`" + name + "` is not a valid name: use the letters A to Z and a to z, digits and `_`";
        }
        if (JAVA_KEYWORDS.contains(name)) {
            return "`" + name + "` cannot be a name: Java, which the code becomes, reserves it";
        }
        if (LEXER_KEYWORDS.contains(name)) {
            return null;
        }
        int dot = previousCode(all, i);
        String owner = dot >= 0 && all.get(dot).getType() == AxolotlLexer.DOT && previousCode(all, dot) >= 0
                ? all.get(previousCode(all, dot)).getText() + "." : "";
        return "backticks quote only a name that is an Axolotl keyword, such as Mockito's `when`; write this one as it is: `"
                + owner + name + "`";
    }

    /**
     * The doc comments by the position of the token after each, where the declaration they document starts: their text
     * without the delimiters and the `*` that starts a line. Backend-specific escaping is left to the generator.
     */
    private static Map<Pos, String> docComments(List<Token> tokens) {
        Map<Pos, String> docs = new HashMap<>();
        String doc = null;
        for (Token token : tokens) {
            if (token.getType() == AxolotlLexer.BLOCK_COMMENT) {
                doc = token.getText().startsWith("/**") && !token.getText().equals("/**/") ? docText(token.getText()) : null;
            } else if (token.getChannel() == Token.DEFAULT_CHANNEL) {
                if (doc != null && !doc.isEmpty()) {
                    docs.put(new Pos(token.getLine(), token.getCharPositionInLine() + 1), doc);
                }
                doc = null;
            }
        }
        return docs;
    }

    private static String docText(String comment) {
        List<String> lines = new ArrayList<>();
        for (String line : comment.substring(3, comment.length() - 2).split("\n", -1)) {
            String text = line.stripLeading();
            if (text.startsWith("*")) {
                text = text.substring(1);
                text = text.startsWith(" ") ? text.substring(1) : text;
            }
            lines.add(text.stripTrailing());
        }
        while (!lines.isEmpty() && lines.getFirst().isEmpty()) {
            lines.removeFirst();
        }
        while (!lines.isEmpty() && lines.getLast().isEmpty()) {
            lines.removeLast();
        }
        return String.join("\n", lines);
    }

    private static boolean closesBracket(List<Token> all, int i) {
        for (int j = i - 1; j >= 0 && all.get(j).getLine() == all.get(i).getLine(); j--) {
            if (all.get(j).getType() == AxolotlLexer.UNKNOWN_CHAR && all.get(j).getText().equals("[")) {
                return true;
            }
        }
        return false;
    }

    /** `3.`, `3.f` and `3.toString()`; after is the token after the dot, or null. */
    private static String numberWithDot(Token number, Token after) {
        String text = number.getText();
        if (after == null || after.getType() != AxolotlLexer.IDENTIFIER) {
            return "`" + text + ".` is not a valid number; write `" + text + ".0`";
        }
        if (after.getText().matches("[fFdD]|[eE]\\d*")) {
            // Java reads `3.f` as a float and `1.e5` as a double.
            String fixed = text + ".0" + (after.getText().matches("[eE].*") ? after.getText() : "");
            return "`" + text + "." + after.getText() + "` is not a valid number; write `" + fixed + "`";
        }
        return "a number has no members; for `" + text + "." + after.getText()
                + "`, call a method of its class, such as `Integer.toString(" + text + ")`";
    }

    /** Statements end at the end of a line or at `;`; the grammar alone would take `f() g()` as two. */
    private static void sharedLines(String path, CommonTokenStream tokens, ParseTree node, List<AxlDiagnostic> diagnostics) {
        List<? extends ParserRuleContext> statements = statements(node);
        int reportedLine = -1;
        for (int i = 1; i < statements.size(); i++) {
            Token end = statements.get(i - 1).getStop();
            Token start = statements.get(i).getStart();
            if (end.getLine() == start.getLine() && end.getType() != AxolotlLexer.SEMI
                    && start.getType() != AxolotlLexer.SEMI && start.getLine() != reportedLine) {
                AxlDiagnostic problem = sharedLine(path, tokens, statements.get(i - 1).getStart(), end, start);
                diagnostics.add(problem);
                // A misspelled or Java-style word splits one line into several statements; report it once.
                if (!problem.message().startsWith(OWN_LINE)) {
                    reportedLine = start.getLine();
                }
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            sharedLines(path, tokens, node.getChild(i), diagnostics);
        }
    }

    /** `downTo` and `step` of a counting `for` are going away; counting up and computing the value does the same. */
    private static void countingWords(String path, CommonTokenStream tokens, ParseTree node, List<AxlDiagnostic> diagnostics) {
        if (node instanceof AxolotlParser.CountStatementContext count) {
            String kind = count.countKind().getText();
            AxolotlParser.CountStepContext step = count.countStep();
            String loop = CountingRewrite.of(count.identifier().getText(), source(tokens, count.expression(0)), kind,
                    source(tokens, count.expression(1)), step == null ? null : source(tokens, step.expression()));
            if (kind.equals("downTo") && step != null) {
                diagnostics.add(AxlDiagnostic.warning(path, count.countKind().getStart().getLine(),
                        count.countKind().getStart().getCharPositionInLine() + 1, ErrorCode.SYNTAX,
                        "`downTo` with `step` is deprecated and will be removed; count the steps and compute the value, so that "
                                + "`continue` keeps working: " + loop));
            } else if (kind.equals("downTo")) {
                diagnostics.add(AxlDiagnostic.warning(path, count.countKind().getStart().getLine(),
                        count.countKind().getStart().getCharPositionInLine() + 1, ErrorCode.SYNTAX,
                        "`downTo` is deprecated and will be removed; count up and compute the value, so that `continue` "
                                + "keeps working: " + loop));
            } else if (step != null) {
                diagnostics.add(AxlDiagnostic.warning(path, step.getStart().getLine(), step.getStart().getCharPositionInLine() + 1,
                        ErrorCode.SYNTAX, "`step` is deprecated and will be removed; count the steps and compute the value, "
                                + "so that `continue` keeps working: " + loop));
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            countingWords(path, tokens, node.getChild(i), diagnostics);
        }
    }

    /** {@code Box<>(x)} is {@code Box(x)}: a class with type parameters takes them from the arguments or from where the object goes. */
    private static void diamonds(String path, ParseTree node, List<AxlDiagnostic> diagnostics) {
        if (node instanceof AxolotlParser.GenericConstructorContext creation && creation.typeArgs().type().isEmpty()
                && creation.LBRACE() == null) {
            Token open = creation.typeArgs().getStart();
            String name = creation.qualifiedName().getText();
            diagnostics.add(AxlDiagnostic.warning(path, open.getLine(), open.getCharPositionInLine() + 1, ErrorCode.SYNTAX,
                    "`<>` is deprecated and will be removed in 0.5; write `" + name + "(...)`, which takes the type arguments "
                            + "from its arguments or the type it is stored as; `axl fix` removes it"));
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            diamonds(path, node.getChild(i), diagnostics);
        }
    }

    /** The text of a rule on one line, as written. */
    private static String source(CommonTokenStream tokens, ParserRuleContext rule) {
        return tokens.getText(rule).replaceAll("\\s+", " ").strip();
    }

    /** {@code reader.readValues<Entry>(json)}, Java's {@code reader.<Entry>readValues(json)}, which parses as comparisons. */
    private static void typeArgumentCalls(String path, CommonTokenStream tokens, ParseTree node, List<AxlDiagnostic> diagnostics) {
        Mistakes.Placed found = node instanceof AxolotlParser.ComparisonContext comparison
                ? Mistakes.typeArgumentComparison(tokens, comparison)
                : node instanceof AxolotlParser.CallSuffixContext call ? Mistakes.typedCollectionFunction(tokens, call) : null;
        if (found != null) {
            diagnostics.add(error(path, found.at(), found.message()));
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            typeArgumentCalls(path, tokens, node.getChild(i), diagnostics);
        }
    }

    /**
     * `val c = a` and `+ b` on the next line: a line that starts with a sign starts a statement of its
     * own, which does nothing. The tree is still valid, and the translator drops the checker's error there.
     */
    private static void signedLines(String path, ParseTree node, List<AxlDiagnostic> diagnostics) {
        List<? extends ParserRuleContext> statements = statements(node);
        for (int i = 1; i < statements.size(); i++) {
            Token start = statements.get(i).getStart();
            boolean sign = start.getType() == AxolotlLexer.PLUS || start.getType() == AxolotlLexer.MINUS;
            boolean afterValue = givesValue(statements.get(i - 1)) && statements.get(i - 1).getStop().getLine() < start.getLine();
            if (sign && afterValue) {
                diagnostics.add(error(path, start, "a line that starts with `" + start.getText() + "` starts a new "
                        + "statement; to go on with the line before, end it with `" + start.getText() + "` instead"));
            } else if (afterValue && parenthesized(statements.get(i))) {
                diagnostics.add(error(path, start, "a line that starts with `(` starts a new statement; to go on with "
                        + "the line before, end it with an operator such as `+`"));
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            signedLines(path, node.getChild(i), diagnostics);
        }
    }

    /** `(b + 1)` as a statement of its own. */
    private static boolean parenthesized(ParserRuleContext statement) {
        Token start = statement.getStart();
        return start.getType() == AxolotlLexer.LPAREN && statement.getStop().getType() == AxolotlLexer.RPAREN
                && statement.getText().matches("\\((?:[^()]|\\([^()]*\\))*\\)");
    }

    /** A statement whose value the next line could be meant to go on with. */
    private static boolean givesValue(ParserRuleContext statement) {
        return statement instanceof AxolotlParser.ValStatementContext || statement instanceof AxolotlParser.VarStatementContext
                || statement instanceof AxolotlParser.AssignStatementContext
                || statement instanceof AxolotlParser.ReturnStatementContext;
    }

    /** The statements, declarations or imports directly in a node. */
    private static List<? extends ParserRuleContext> statements(ParseTree node) {
        return switch (node) {
            case AxolotlParser.CompilationUnitContext unit -> {
                List<ParserRuleContext> all = new ArrayList<>();
                if (unit.packageDecl() != null) {
                    all.add(unit.packageDecl());
                }
                all.addAll(unit.importDecl());
                all.addAll(unit.topLevel());
                yield all;
            }
            case AxolotlParser.BlockContext block -> block.statement();
            case AxolotlParser.LambdaContext lambda -> lambda.statement();
            default -> List.of();
        };
    }

    private static final List<String> KEYWORDS = List.of("return", "while", "else", "when", "val", "var", "for", "if",
            "try", "throw", "fn", "class", "enum", "data", "sealed", "interface", "import", "package", "private",
            "attempt", "null", "true", "false");

    private static final Map<String, String> JAVA_TYPES = Map.of("int", "Int", "long", "Long", "double", "Double",
            "boolean", "Boolean", "float", "Float", "char", "Character", "String", "String");

    /**
     * Two statements on one line often come from a word Axolotl does not have: a misspelled keyword, a
     * Java declaration, a cast or `new`. first and last are the tokens of the earlier statement.
     */
    private static final String OWN_LINE = "put this statement on its own line, or end the one before it with `;`";

    private static AxlDiagnostic sharedLine(String path, CommonTokenStream tokens, Token first, Token last, Token next) {
        String nextGuess = keywordLike(next);
        if (next.getType() == AxolotlLexer.IDENTIFIER && next.getText().equals("as")) {
            return error(path, next, "Axolotl has no casts; test the type with `is`: `if (x is String) { ... }`");
        }
        if (nextGuess != null) {
            return error(path, next, "unknown word `" + next.getText() + "`; did you mean `" + nextGuess + "`?");
        }
        if (last.getType() == AxolotlLexer.IDENTIFIER && last.getText().equals("new")) {
            return error(path, last, "Axolotl creates objects without `new`: `" + next.getText() + "(...)`");
        }
        Token beforeClose = last.getType() == AxolotlLexer.RPAREN ? previousToken(tokens, last) : null;
        if (beforeClose != null && beforeClose.getType() == AxolotlLexer.IDENTIFIER
                && previousToken(tokens, beforeClose).getType() == AxolotlLexer.LPAREN
                && (Character.isUpperCase(beforeClose.getText().charAt(0)) || JAVA_TYPES.containsKey(beforeClose.getText()))) {
            String conversion = Habits.numberConversion(beforeClose.getText());
            return error(path, previousToken(tokens, beforeClose), conversion != null ? conversion
                    : "Axolotl has no casts; test the type with `is`: `if (x is " + beforeClose.getText() + ") { ... }`");
        }
        String control = controlLike(tokens, first, last, next);
        if (control != null) {
            return error(path, first, "unknown word `" + first.getText() + "`; did you mean `" + control + "`?");
        }
        if (next.getType() == AxolotlLexer.LBRACE && Mistakes.anonymousBody(tokens, next) != null) {
            return error(path, next, Mistakes.anonymousBody(tokens, next));
        }
        if (next.getType() == AxolotlLexer.LBRACE && callee(tokens, last) != null) {
            return error(path, next, trailingLambda(tokens, callee(tokens, last)));
        }
        String text = first.getText();
        if (first == last && (text.equals("let") || text.equals("const"))) {
            return error(path, first, "declare a value with `val`, or a variable with `var`");
        }
        if (first == last && JAVA_TYPES.containsKey(text)) {
            return error(path, first, "declare a local with its type after the name: `val " + next.getText() + ": "
                    + JAVA_TYPES.get(text) + " = ...`");
        }
        String guess = keywordLike(first);
        if (guess != null) {
            return error(path, first, "unknown word `" + text + "`; did you mean `" + guess + "`?");
        }
        return error(path, next, OWN_LINE);
    }

    private static final Set<String> PIPE_STAGES = Set.of("filter", "map", "forEach", "sorted", "peek");

    private static final List<String> CONTROL_KEYWORDS = List.of("if", "while", "for", "when");

    /** `iff (c) {` looks like a call with a lambda after it; only `if`, `while`, `for` and `when` are written so. */
    private static String controlLike(CommonTokenStream tokens, Token first, Token last, Token next) {
        int open = nextCode(tokens.getTokens(), first.getTokenIndex());
        if (first.getType() != AxolotlLexer.IDENTIFIER || tokens.get(open).getType() != AxolotlLexer.LPAREN
                || last.getType() != AxolotlLexer.RPAREN || next.getType() != AxolotlLexer.LBRACE) {
            return null;
        }
        return controlKeyword(first.getText());
    }

    /** `if`, `while`, `for` or `when`, when the word is a slip of one of them. */
    static String controlKeyword(String word) {
        return closest(word, CONTROL_KEYWORDS);
    }

    /** The name of the call or member that ends a statement, or null: `xs.map` or `xs.forEach()`. */
    private static Token callee(CommonTokenStream tokens, Token last) {
        if (last.getType() == AxolotlLexer.IDENTIFIER) {
            return last;
        }
        if (last.getType() != AxolotlLexer.RPAREN) {
            return null;
        }
        int depth = 0;
        for (int i = last.getTokenIndex(); i >= 0; i--) {
            int type = tokens.get(i).getType();
            if (type == AxolotlLexer.RPAREN) {
                depth++;
            } else if (type == AxolotlLexer.LPAREN && --depth == 0) {
                Token name = previousToken(tokens, tokens.get(i));
                return name != null && name.getType() == AxolotlLexer.IDENTIFIER ? name : null;
            }
        }
        return null;
    }

    // Kotlin's scope functions, with the Axolotl form; `$x` stands for the receiver.
    private static final Map<String, String> KOTLIN_SCOPE = Map.of(
            "repeat", "count with `for (_ in 0 until n) { ... }`",
            "apply", "keep the object in a `val` and call its methods one by one",
            "also", "keep the object in a `val` and use it in the statements after",
            "let", "keep the value in a `val` and use it in the statements after: `val v = $x`",
            "run", "keep the object in a `val` and call its methods on it: `val v = $x`",
            "with", "keep the object in a `val` and call its methods on it: `val v = $x`",
            "takeIf", "test the value with `if`: `val v = if (...) $x else null`",
            "takeUnless", "test the value with `if`: `val v = if (...) null else $x`");

    /** Kotlin's `xs.forEach { ... }`, `xs.stream().mapToLong { ... }` and `s?.let { ... }`. */
    private static String trailingLambda(CommonTokenStream tokens, Token name) {
        Token dot = previousToken(tokens, name);
        boolean member = dot != null && (dot.getType() == AxolotlLexer.DOT || dot.getType() == AxolotlLexer.SAFE_DOT);
        Token receiver = member ? previousToken(tokens, dot) : null;
        String value = receiver != null && receiver.getType() == AxolotlLexer.IDENTIFIER ? receiver.getText() : "x";
        if (dot != null && dot.getType() == AxolotlLexer.SAFE_DOT && name.getText().equals("let")) {
            return "Axolotl has no `let`; check for null instead: `if (" + value + " != null) { ... }`";
        }
        // Kotlin's `with` and `repeat` are not members and take an argument, the others take none: `builder.with { ... }`
        // and `run(1) { ... }` call functions of their own.
        boolean arguments = tokens.get(nextCode(tokens.getTokens(), name.getTokenIndex())).getType() == AxolotlLexer.LPAREN;
        boolean kotlinForm = Set.of("with", "repeat").contains(name.getText()) ? !member && arguments : !arguments;
        if (member && kotlinForm && name.getText().equals("use")) {
            String resource = receiver.getType() == AxolotlLexer.IDENTIFIER ? receiver.getText() : "...";
            return "Axolotl has no `.use { }`; a `use` block closes the resource after it: `use (val r = " + resource + ") { ... }`";
        }
        String scope = kotlinForm ? KOTLIN_SCOPE.get(name.getText()) : null;
        if (scope != null && name.getText().equals("with")) {
            // `with(s) { ... }` names the object in its argument.
            int open = nextCode(tokens.getTokens(), name.getTokenIndex());
            int argument = nextCode(tokens.getTokens(), open);
            boolean named = tokens.get(argument).getType() == AxolotlLexer.IDENTIFIER
                    && tokens.get(nextCode(tokens.getTokens(), argument)).getType() == AxolotlLexer.RPAREN;
            value = named ? tokens.get(argument).getText() : value;
        }
        if (scope != null) {
            return "Axolotl has no `" + name.getText() + "`; " + scope.replace("$x", value);
        }
        // A receiver that is not a name, as in `xs.stream().mapToLong { ... }`, is left out.
        String owner = !member ? "" : receiver.getType() == AxolotlLexer.IDENTIFIER ? receiver.getText() + dot.getText() : dot.getText();
        String hint = "a lambda argument goes inside the parentheses: `" + owner + name.getText() + "({ ... })`";
        return member && PIPE_STAGES.contains(name.getText())
                ? hint + "; for a collection, use a pipe: `xs |> " + name.getText() + " { ... }`" : hint;
    }

    /** `is Ok -> for (u in users) { ... }`: a branch holds a value, a block or a single statement such as `return`. */
    private static String loopInBranch(CommonTokenStream tokens, Token arrow, Token loop) {
        Token before = previousToken(tokens, arrow);
        int start = arrow.getTokenIndex();
        // The condition of the branch as written, from the start of its line.
        while (start > 0 && tokens.get(start - 1).getLine() == arrow.getLine()) {
            start--;
        }
        String condition = before == null ? "..." : tokens.getText(tokens.get(start), before).strip();
        return "a `for` or `while` in a branch goes inside braces: `" + (condition.isEmpty() ? "..." : condition) + " -> { "
                + loop.getText() + " (...) { ... } }`";
    }

    private static AxlDiagnostic error(String path, Token at, String message) {
        return AxlDiagnostic.error(path, at.getLine(), at.getCharPositionInLine() + 1, ErrorCode.SYNTAX, message);
    }

    /** The keyword a word is a slip of: one or two letters off, or swapped. */
    static String keywordLike(Token token) {
        String text = token.getText();
        if (token.getType() != AxolotlLexer.IDENTIFIER) {
            return null;
        }
        if (Set.of("fun", "fnn", "fnc", "func", "def", "function").contains(text)) {
            return "fn";
        }
        if (text.length() < 3) {
            return text.equals("vl") ? "val" : text.equals("vr") ? "var" : null;
        }
        return closest(text, KEYWORDS.stream().filter(k -> k.length() >= 3).toList());
    }

    /** The keyword one or two letters away from the word, the nearest first, or null; a keyword itself is not misspelled. */
    private static String closest(String word, List<String> keywords) {
        return keywords.stream().filter(k -> distance(word, k) > 0 && distance(word, k) <= (k.length() > 4 ? 2 : 1))
                .min(java.util.Comparator.comparingInt(k -> distance(word, k))).orElse(null);
    }

    /** Edits that turn one word into the other, a swap of neighbours counting as one. */
    private static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            for (int j = 0; j <= b.length(); j++) {
                if (i == 0 || j == 0) {
                    d[i][j] = i + j;
                    continue;
                }
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }

    private static String floatProblem(String text) {
        float value = Float.parseFloat(text.replace("_", ""));
        if (Float.isInfinite(value)) {
            return "`" + text + "` is too large for a `Float`; write `" + text.substring(0, text.length() - 1) + "` for a `Double`";
        }
        boolean nonZeroDigits = !text.replace("_", "").matches("[0.]*([eE].*)?f");
        return value == 0 && nonZeroDigits ? "`" + text + "` is too small for a `Float` and would be 0" : null;
    }

    private static String doubleProblem(String text) {
        double value = Double.parseDouble(text.replace("_", "").replaceAll("[dD]$", ""));
        if (Double.isInfinite(value)) {
            return "`" + text + "` is too large for a `Double`";
        }
        boolean nonZeroDigits = !text.replace("_", "").matches("[0.]*([eE].*)?[dD]?");
        return value == 0 && nonZeroDigits ? "`" + text + "` is too small for a `Double` and would be 0" : null;
    }

    /** `-2147483648` and `- 2147483648`, but not `x - 2147483648`, which Java rejects too. */
    private static boolean afterUnaryMinus(List<Token> tokens, int i) {
        int minus = previousCode(tokens, i);
        if (minus < 0 || tokens.get(minus).getType() != AxolotlLexer.MINUS) {
            return false;
        }
        int before = previousCode(tokens, minus);
        return before < 0 || !Set.of(AxolotlLexer.IDENTIFIER, AxolotlLexer.INT_LITERAL, AxolotlLexer.FLOAT_LITERAL,
                AxolotlLexer.STRING_LITERAL, AxolotlLexer.CHAR_LITERAL, AxolotlLexer.RPAREN, AxolotlLexer.TRUE,
                AxolotlLexer.FALSE, AxolotlLexer.NULL).contains(tokens.get(before).getType());
    }

    static int nextCode(List<Token> tokens, int i) {
        int j = i + 1;
        while (j < tokens.size() && Set.of(AxolotlLexer.WS, AxolotlLexer.LINE_COMMENT, AxolotlLexer.BLOCK_COMMENT).contains(tokens.get(j).getType())) {
            j++;
        }
        return j;
    }

    static int previousCode(List<Token> tokens, int i) {
        int j = i - 1;
        while (j >= 0 && Set.of(AxolotlLexer.WS, AxolotlLexer.LINE_COMMENT, AxolotlLexer.BLOCK_COMMENT).contains(tokens.get(j).getType())) {
            j--;
        }
        return j;
    }

    private static String numberProblem(Token t, boolean afterUnaryMinus, Token next) {
        String text = t.getText();
        boolean adjacent = next != null && next.getStartIndex() == t.getStopIndex() + 1;
        if (adjacent && text.equals("0") && next.getText().matches("[bB][01][01_]*[lL]?")) {
            return binaryNumber(text + next.getText());
        }
        if (adjacent && (next.getType() == AxolotlLexer.IDENTIFIER || next.getType() == AxolotlLexer.INT_LITERAL)) {
            return "`" + text + next.getText() + "` is not a valid number";
        }
        boolean hex = text.startsWith("0x") || text.startsWith("0X");
        boolean misplacedUnderscore = hex ? text.matches("0[xX]_.*|.*_[lL]?")
                : text.matches(".*_([lLfFdD.eE]|$).*") || text.matches(".*[.eE+-]_.*");
        if (misplacedUnderscore) {
            return "`" + text + "`: an underscore in a number must stand between two digits";
        }
        if (!hex && text.matches(".*[0-9]F")) {
            return "write `" + text.substring(0, text.length() - 1) + "f` for a `Float`";
        }
        if (!hex && text.endsWith("f")) {
            return floatProblem(text);
        }
        if (t.getType() != AxolotlLexer.INT_LITERAL) {
            return doubleProblem(text);
        }
        boolean isLong = text.endsWith("l") || text.endsWith("L");
        String digits = text.replace("_", "").replaceAll("[lL]$", "");
        BigInteger value = new BigInteger(hex ? digits.substring(2) : digits, hex ? 16 : 10);
        BigInteger max = BigInteger.valueOf(isLong ? Long.MAX_VALUE : Integer.MAX_VALUE);
        // Hexadecimal numbers may use the sign bit; a decimal one may be the magnitude of the minimum after `-`.
        BigInteger limit = hex ? max.shiftLeft(1).add(BigInteger.ONE)
                : afterUnaryMinus ? max.add(BigInteger.ONE) : max;
        if (value.compareTo(limit) > 0) {
            return "`" + text + "` is too large for " + (isLong ? "a `Long`" : "an `Int`; add `L` for a `Long`");
        }
        return null;
    }

    /** Java's and Kotlin's `0b101`: the same number in decimal and in hexadecimal, which Axolotl has. */
    private static String binaryNumber(String text) {
        boolean isLong = text.endsWith("l") || text.endsWith("L");
        BigInteger value = new BigInteger(text.substring(2).replace("_", "").replaceAll("[lL]$", ""), 2);
        String suffix = isLong ? "L" : "";
        return "Axolotl has no binary numbers such as `" + text + "`; write `" + value + suffix + "`, or `0x"
                + value.toString(16).toUpperCase(Locale.ROOT) + suffix + "` in hexadecimal";
    }

    /** Escapes Java knows, and one character in a character literal. */
    private static String textProblem(Token t) {
        String text = t.getText();
        String inner = text.substring(1, text.length() - 1);
        int count = 0;
        int bytes = 0;
        for (int i = 0; i < inner.length(); count++) {
            if (inner.charAt(i) != '\\') {
                bytes += constantBytes(inner.codePointAt(i));
                i += Character.charCount(inner.codePointAt(i));
                continue;
            }
            Matcher escape = ESCAPE.matcher(inner).region(i, inner.length());
            if (!escape.lookingAt()) {
                String shown = inner.substring(i, Math.min(inner.length(), inner.charAt(i + 1) == 'u' ? i + 6 : i + 2));
                if (shown.equals("\\s")) {
                    return "write a space instead of `\\s`, which is easily misread";
                }
                return "unknown escape `" + shown + "`; write `\\\\` for a backslash";
            }
            bytes += constantBytes(escaped(escape.group()));
            i = escape.end();
        }
        if (text.startsWith("'") && count != 1) {
            return "a character literal holds one character; write text in double quotes";
        }
        if (text.startsWith("'") && Character.isSupplementaryCodePoint(inner.codePointAt(0))) {
            return "`" + inner + "` takes two Java chars, so it does not fit in a `Character`; write it in double quotes";
        }
        if (bytes > MAX_CONSTANT_BYTES) {
            return "this string is too long for Java, which allows " + MAX_CONSTANT_BYTES + " bytes of UTF-8 in a "
                    + "string constant; read long text from a file instead";
        }
        return null;
    }

    /** The character an escape stands for, or one of the same size in a class file. */
    private static int escaped(String escape) {
        if (escape.charAt(1) == 'u') {
            return Integer.parseInt(escape.substring(escape.length() - 4), 16);
        }
        return Character.isDigit(escape.charAt(1)) ? Integer.parseInt(escape.substring(1), 8) : 'n';
    }

    /** The size in a class file, whose UTF-8 writes U+0000 in two bytes and a surrogate pair in six. */
    private static int constantBytes(int c) {
        if (Character.isSupplementaryCodePoint(c)) {
            return 6;
        }
        return c == 0 || c >= 0x80 ? (c >= 0x800 ? 3 : 2) : 1;
    }

    private static boolean adjacent(List<Token> tokens, int i) {
        return i + 1 < tokens.size() && tokens.get(i + 1).getStartIndex() == tokens.get(i).getStopIndex() + 1;
    }

    /** Error Prone rejects other letters in code. */
    private static boolean isJavaName(String name) {
        return name.matches("[A-Za-z_$][A-Za-z0-9_$]*");
    }

    /** A token after which something must follow: a binary operator or a `.`. */
    private static boolean unfinished(Token token) {
        return switch (token.getType()) {
            case AxolotlLexer.PLUS, AxolotlLexer.MINUS, AxolotlLexer.STAR, AxolotlLexer.SLASH, AxolotlLexer.PERCENT,
                 AxolotlLexer.ANDAND, AxolotlLexer.OROR, AxolotlLexer.ELVIS, AxolotlLexer.EQ, AxolotlLexer.NEQ,
                 AxolotlLexer.IDENTICAL, AxolotlLexer.NOT_IDENTICAL, AxolotlLexer.LE, AxolotlLexer.GE, AxolotlLexer.ASSIGN,
                 AxolotlLexer.DOT, AxolotlLexer.SAFE_DOT, AxolotlLexer.PIPE, AxolotlLexer.ARROW -> true;
            default -> false;
        };
    }

    private static String parserMessage(String msg, Token at, CommonTokenStream tokens) {
        if (at != null && at.getType() == Token.EOF) {
            Token open = unclosedBrace(tokens);
            Token previous = previousToken(tokens, at);
            if (open != null) {
                return "unexpected end of file: the `{` at line " + open.getLine() + " is not closed";
            }
            boolean comparison = previous != null && (previous.getType() == AxolotlLexer.LT || previous.getType() == AxolotlLexer.GT);
            return comparison ? "`" + previous.getText() + "` needs a value after it"
                    : "the declaration is not finished at the end of this line";
        }
        String token = at == null ? "" : at.getText();
        String guess = at == null ? null : keywordLike(at);
        if (guess != null) {
            return "unknown word `" + token + "`; did you mean `" + guess + "`?";
        }
        Token previous = at == null ? null : previousToken(tokens, at);
        if (previous != null && (previous.getType() == AxolotlLexer.IF || previous.getType() == AxolotlLexer.WHILE)
                && at.getType() != AxolotlLexer.LPAREN) {
            return "missing `(` after `" + previous.getText() + "`: `" + previous.getText() + " (c) { ... }`";
        }
        if (previous != null && previous.getType() == AxolotlLexer.RPAREN && at.getType() != AxolotlLexer.LBRACE
                && controlWord(tokens, previous) != null) {
            return needsBraces(controlWord(tokens, previous));
        }
        // Kotlin's trailing lambda after a member, as in `xs.stream().mapToLong { it }.sum()` in a value.
        Token beforeName = previous != null && previous.getType() == AxolotlLexer.IDENTIFIER ? previousToken(tokens, previous) : null;
        if (at.getType() == AxolotlLexer.LBRACE && beforeName != null
                && (beforeName.getType() == AxolotlLexer.DOT || beforeName.getType() == AxolotlLexer.SAFE_DOT)) {
            return trailingLambda(tokens, previous);
        }
        if (previous != null && previous.getType() == AxolotlLexer.WHEN && at.getType() == AxolotlLexer.LBRACE) {
            return "`when` needs a subject in parentheses: `when (x) { ... }`; to test conditions, chain `if` and `else if`: `if (a) x else if (b) y else z`";
        }
        if (!token.equals("->") && (msg.contains("'->'") && !msg.startsWith("missing ") || brokenArm(msg, tokens, at))) {
            String guard = at.getType() == AxolotlLexer.IF ? Habits.guard(tokens.getTokens(), at.getTokenIndex()) : null;
            return guard != null ? guard : "missing `->` before `" + token + "`";
        }
        if (msg.startsWith("missing ")) {
            String missing = msg.substring("missing ".length(), msg.indexOf(" at "));
            return "missing " + describe(missing) + " before `" + token + "`";
        }
        if (msg.startsWith("mismatched input ")) {
            int expecting = msg.indexOf(" expecting ");
            String expected = expecting < 0 ? "" : msg.substring(expecting + " expecting ".length());
            return expected.startsWith("{") ? "unexpected `" + token + "`" : "unexpected `" + token + "`, expected " + describe(expected);
        }
        return "unexpected `" + token + "`";
    }

    /**
     * Collects annotations and reports whether a call has argument labels in the same walk. Strings in
     * annotations such as Spring's `@Value("${app.zone:UTC}")` can contain placeholders for frameworks.
     */
    private static boolean annotationsAndLabels(ParseTree node, List<ParserRuleContext> annotations) {
        if (node instanceof AxolotlParser.AnnotationContext annotation) {
            annotations.add(annotation);
            return false;
        }
        boolean labels = node instanceof AxolotlParser.ArgumentLabelContext;
        for (int i = 0; i < node.getChildCount(); i++) {
            // Keep collecting annotations even after the first label.
            labels |= annotationsAndLabels(node.getChild(i), annotations);
        }
        return labels;
    }

    private static boolean within(List<ParserRuleContext> nodes, Token token) {
        return nodes.stream().anyMatch(n -> n.getStart().getTokenIndex() <= token.getTokenIndex()
                && token.getTokenIndex() <= n.getStop().getTokenIndex());
    }

    /** A line that starts with `+` or `-` starts a new statement, which leaves the call on the line before open. */
    private static String missingParen(Token next) {
        boolean sign = next != null && (next.getType() == AxolotlLexer.PLUS || next.getType() == AxolotlLexer.MINUS);
        return sign ? "missing `)` at the end of the line: a line that starts with `" + next.getText()
                + "` starts a new statement, so end this line with the `" + next.getText() + "` instead"
                : "missing `)` at the end of the line";
    }

    /** The `if`, `while` or `for` whose header the `)` closes, or null. */
    static Token controlWord(CommonTokenStream tokens, Token close) {
        Token before = beforeParens(tokens, close);
        boolean control = before != null && (before.getType() == AxolotlLexer.IF || before.getType() == AxolotlLexer.WHILE
                || before.getType() == AxolotlLexer.FOR);
        return control ? before : null;
    }

    static String needsBraces(Token word) {
        return switch (word.getType()) {
            case AxolotlLexer.WHILE -> "a `while` loop needs braces: `while (c) { ... }`";
            case AxolotlLexer.FOR -> "a `for` loop needs braces: `for (x in xs) { ... }`";
            default -> "an `if` statement needs braces: `if (c) { ... }`";
        };
    }

    /** The token before the `(` that the `)` closes, or null. */
    private static Token beforeParens(CommonTokenStream tokens, Token close) {
        int depth = 0;
        for (int i = close.getTokenIndex(); i >= 0; i--) {
            int type = tokens.get(i).getType();
            if (type == AxolotlLexer.RPAREN) {
                depth++;
            } else if (type == AxolotlLexer.LPAREN && --depth == 0) {
                return previousToken(tokens, tokens.get(i));
            }
        }
        return null;
    }

    /** Whether the innermost `{` open at the token is the one of a `when`, not of an arm's block. */
    static boolean inWhenBraces(CommonTokenStream tokens, Token at) {
        int depth = 0;
        for (int i = at.getTokenIndex() - 1; i >= 0; i--) {
            int type = tokens.get(i).getType();
            if (type == AxolotlLexer.RBRACE) {
                depth++;
            } else if ((type == AxolotlLexer.LBRACE || type == AxolotlParser.BLOCK_START) && depth-- == 0) {
                Token close = previousToken(tokens, tokens.get(i));
                Token before = close == null || close.getType() != AxolotlLexer.RPAREN ? null : beforeParens(tokens, close);
                return before != null && before.getType() == AxolotlLexer.WHEN;
            }
        }
        return false;
    }

    /** ANTLR gives up on the whole `when` when an arm's condition runs into its value. */
    private static boolean brokenArm(String msg, CommonTokenStream tokens, Token at) {
        if (at == null || !msg.startsWith("no viable alternative at input 'when")) {
            return false;
        }
        Token first = lineStart(tokens, at);
        boolean arrowBefore = tokens.getTokens().subList(first.getTokenIndex(), at.getTokenIndex()).stream()
                .anyMatch(t -> t.getType() == AxolotlLexer.ARROW);
        return first != at && !arrowBefore && inWhenBraces(tokens, at);
    }

    /** A token name or literal from an ANTLR message, as a person would say it. */
    private static String describe(String expected) {
        return switch (expected) {
            case "IDENTIFIER" -> "a name";
            case "INT_LITERAL", "FLOAT_LITERAL" -> "a number";
            case "STRING_LITERAL" -> "a string";
            default -> expected.startsWith("'") ? "`" + expected.substring(1, expected.length() - 1) + "`" : expected;
        };
    }

    static Token nextToken(CommonTokenStream tokens, Token at) {
        return tokens.get(Math.min(nextCode(tokens.getTokens(), at.getTokenIndex()), tokens.size() - 1));
    }

    static Token previousToken(CommonTokenStream tokens, Token at) {
        for (int i = at.getTokenIndex() - 1; i >= 0; i--) {
            Token t = tokens.get(i);
            if (t.getChannel() == Token.DEFAULT_CHANNEL) {
                return t;
            }
        }
        return null;
    }

    /**
     * Whether the token that ends a line ends a statement with a message: it is on the line of one, or it closes a
     * bracket opened there, as the `}` of a `when { ... }` whose header has the message.
     */
    private static boolean afterReportedStatement(CommonTokenStream tokens, Token last, List<AxlDiagnostic> diagnostics) {
        int line = last.getLine();
        if (last.getType() == AxolotlLexer.RBRACE || last.getType() == AxolotlLexer.RPAREN) {
            int depth = 0;
            for (int i = last.getTokenIndex(); i >= 0; i--) {
                int t = tokens.get(i).getType();
                depth += t == AxolotlLexer.RBRACE || t == AxolotlLexer.RPAREN ? 1
                        : t == AxolotlLexer.LBRACE || t == AxolotlLexer.LPAREN ? -1 : 0;
                if (depth == 0) {
                    line = tokens.get(i).getLine();
                    break;
                }
            }
        }
        int opened = line;
        return diagnostics.stream().anyMatch(d -> d.line() == opened);
    }

    /** The parentheses open before the token, which may be on earlier lines. */
    private static int parenDepth(CommonTokenStream tokens, Token at) {
        int depth = 0;
        for (int i = 0; at != null && i < at.getTokenIndex(); i++) {
            int type = tokens.get(i).getType();
            depth += type == AxolotlLexer.LPAREN ? 1 : type == AxolotlLexer.RPAREN ? -1 : 0;
        }
        return depth;
    }

    private static int openParens(CommonTokenStream tokens, int line) {
        int open = 0;
        for (Token t : tokens.getTokens()) {
            if (t.getLine() == line && t.getType() == AxolotlLexer.LPAREN) {
                open++;
            } else if (t.getLine() == line && t.getType() == AxolotlLexer.RPAREN) {
                open--;
            }
        }
        return open;
    }

    /**
     * The `{` left open. A `}` indented less than the line of the `{` it would close most likely
     * belongs to an outer block, so that `{` is the one without its `}`.
     */
    private static Token unclosedBrace(CommonTokenStream tokens) {
        java.util.ArrayDeque<Token> open = new java.util.ArrayDeque<>();
        for (Token t : tokens.getTokens()) {
            if (t.getType() == AxolotlLexer.LBRACE) {
                open.push(t);
            } else if (t.getType() == AxolotlLexer.RBRACE && !open.isEmpty()) {
                Token start = lineStart(tokens, open.peek());
                Token before = previousToken(tokens, t);
                boolean startsLine = before == null || before.getLine() < t.getLine();
                if (open.size() > 1 && startsLine && t.getCharPositionInLine() < start.getCharPositionInLine()) {
                    return open.peek();
                }
                open.pop();
            }
        }
        return open.peek();
    }

    static Token lineStart(CommonTokenStream tokens, Token at) {
        Token first = at;
        for (Token t = previousToken(tokens, at); t != null && t.getLine() == at.getLine(); t = previousToken(tokens, t)) {
            first = t;
        }
        return first;
    }

    /** All tokens, comments and whitespace included, and the parse tree. */
    public record Syntax(List<Token> tokens, AxolotlParser.CompilationUnitContext tree) {}

    /**
     * For tools that rewrite the text, such as the formatter: source has `\n` line ends and no byte order
     * mark, and {@link #parse} found no syntax errors in it.
     */
    public static Syntax syntax(String source) {
        var lexer = new AxolotlLexer(CharStreams.fromString(source));
        lexer.removeErrorListeners();
        var tokens = new BlockTokens(lexer);
        tokens.fill();
        tokens.markIfBlocks();
        return new Syntax(tokens.getTokens(), parseTree(tokens, new BaseErrorListener(), true));
    }

    public static Result parse(String path, String className, String source) {
        return parseForBuild(path, className, source).result();
    }

    /** As {@link #parse}, also retaining the presence of argument labels for incremental builds. */
    public static BuildParse parseForBuild(String path, String className, String source) {
        return parse(path, className, source, true);
    }

    /** The parse with LL prediction throughout where SLL fails, whose errors the windowed one has; for tests. */
    static Result parseWithLl(String path, String className, String source) {
        return parse(path, className, source, false).result();
    }

    private static BuildParse parse(String path, String className, String source, boolean windowed) {
        return LargeStack.call(() -> parseHere(path, className, source, windowed), () -> new BuildParse(List.of(
                AxlDiagnostic.error(path, 1, 1, ErrorCode.SYNTAX, "the code is nested too deeply to translate; "
                        + "split it into smaller expressions"))));
    }

    private static BuildParse parseHere(String path, String className, String source, boolean windowed) {
        List<AxlDiagnostic> diagnostics = new ArrayList<>();
        // A byte order mark is not code, and a lone \r ends a line in every editor.
        String text = source.replaceFirst("^\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n');
        var lexer = new AxolotlLexer(CharStreams.fromString(text, path));
        var tokens = new BlockTokens(lexer);
        var lexerErrors = new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                    int charPositionInLine, String msg, RecognitionException e) {
                if (diagnostics.stream().noneMatch(d -> d.line() == line)) {
                    diagnostics.add(AxlDiagnostic.error(path, line, charPositionInLine + 1, ErrorCode.SYNTAX, lexerMessage(msg)));
                }
            }
        };
        lexer.removeErrorListeners();
        lexer.addErrorListener(lexerErrors);
        tokens.fill();
        tokens.markIfBlocks();
        diagnostics.addAll(lexicalErrors(path, tokens));
        if (!diagnostics.isEmpty()) {
            // The parser's errors after a broken token only repeat the problem.
            return new BuildParse(diagnostics);
        }
        var parserErrors = new BaseErrorListener() {
            // After an unclosed `(`, the parser's recovery reports the lines after it too.
            boolean unclosedParen;
            // A known mistake that leaves the rest of the parse meaningless.
            boolean explained;
            // Prediction may look ahead over a whole `when` and fail at a later line first; the
            // recovery then parses the tokens before that point again and reports them too.
            int furthest = -1;

            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                    int charPositionInLine, String msg, RecognitionException e) {
                Token at = offendingSymbol instanceof Token t ? t : null;
                if (unclosedParen || explained || at != null && at.getTokenIndex() < furthest) {
                    return;
                }
                furthest = at == null ? furthest : at.getTokenIndex();
                Mistakes.Placed known = at == null ? null : Mistakes.find(tokens, at);
                if (known != null) {
                    report(known);
                    return;
                }
                Token previous = at == null ? null : previousToken(tokens, at);
                int reportLine = line;
                int column = charPositionInLine + 1;
                boolean closes = at == null || at.getType() == Token.EOF || at.getType() == AxolotlLexer.RBRACE
                        || at.getType() == AxolotlLexer.RPAREN;
                // The next declaration, where the parser notices that the one before is not finished.
                boolean nextDeclaration = at != null && at.getCharPositionInLine() == 0 && DECLARATION_STARTS.contains(at.getType());
                // Something missing at the end of a line is reported there, not where the next line starts.
                if (previous != null && previous.getLine() < line && previous.getType() != AxolotlLexer.COMMA
                        && (unfinished(previous) || nextDeclaration || !msg.startsWith("extraneous input")
                        && (closes || msg.startsWith("missing ") || openParens(tokens, previous.getLine()) > 0))) {
                    reportLine = previous.getLine();
                    column = previous.getCharPositionInLine() + previous.getText().codePointCount(0, previous.getText().length()) + 1;
                }
                int finalLine = reportLine;
                boolean notFinished = reportLine < line && nextDeclaration && !unfinished(previous);
                if (notFinished && Mistakes.unfinished(tokens, previous) != null) {
                    report(Mistakes.unfinished(tokens, previous));
                    return;
                }
                unclosedParen = reportLine < line && (openParens(tokens, reportLine) > 0 || parenDepth(tokens, at) > 0);
                String message = unclosedParen ? missingParen(at)
                        : notFinished ? "the declaration is not finished at the end of this line"
                        : previous != null && previous.getType() == AxolotlLexer.ARROW && at != null
                        && (at.getType() == AxolotlLexer.FOR || at.getType() == AxolotlLexer.WHILE) ? loopInBranch(tokens, previous, at)
                        : previous != null && unfinished(previous) ? "`" + previous.getText() + "` needs "
                                + (previous.getType() == AxolotlLexer.DOT ? "a name"
                                : previous.getType() == AxolotlLexer.ARROW ? "a value or a block" : "a value") + " after it"
                        : parserMessage(msg, at, tokens);
                // ANTLR recovery tends to report the same broken line several times, the branches,
                // braces and end of file after a broken `when` branch, statements left outside their
                // function when it took a `}` too early, and the line after a statement with a message.
                boolean cascade = !diagnostics.isEmpty() && (notFinished || msg.startsWith("extraneous input")
                        || at != null && (at.getType() == AxolotlLexer.ELSE
                        || at.getType() == AxolotlLexer.ARROW || at.getType() == Token.EOF || at.getType() == AxolotlLexer.RBRACE)
                        || at != null && previous != null && previous.getLine() < at.getLine()
                        && afterReportedStatement(tokens, previous, diagnostics));
                if (!cascade && diagnostics.stream().noneMatch(d -> d.line() == finalLine)) {
                    diagnostics.add(AxlDiagnostic.error(path, reportLine, column, ErrorCode.SYNTAX, message));
                }
            }

            private void report(Mistakes.Placed known) {
                explained = known.last();
                Token at = known.at();
                if (diagnostics.stream().noneMatch(d -> d.line() == at.getLine())) {
                    diagnostics.add(AxlDiagnostic.error(path, at.getLine(), at.getCharPositionInLine() + 1,
                            ErrorCode.SYNTAX, known.message()));
                }
            }
        };
        var tree = parseTree(tokens, parserErrors, windowed);
        if (diagnostics.isEmpty()) {
            sharedLines(path, tokens, tree, diagnostics);
            typeArgumentCalls(path, tokens, tree, diagnostics);
        }
        if (!diagnostics.isEmpty()) {
            return new BuildParse(diagnostics);
        }
        List<ParserRuleContext> annotations = new ArrayList<>();
        boolean labels = annotationsAndLabels(tree, annotations);
        for (Token token : tokens.getTokens()) {
            if (token.getType() == AxolotlLexer.IDENTIFIER && token.getText().indexOf('$') >= 0) {
                diagnostics.add(AxlDiagnostic.error(path, token.getLine(), token.getCharPositionInLine() + 1,
                        ErrorCode.DOLLAR_IN_NAME, "`$` is not allowed in names: `" + token.getText() + "`"));
            }
            if (token.getType() != AxolotlLexer.STRING_LITERAL || within(annotations, token)) {
                continue;
            }
            // `${...}` is never meant as text; `$` before a word is, unless the word is a value there, see Checker.
            if (BRACED_TEMPLATE.matcher(token.getText()).find()) {
                diagnostics.add(AxlDiagnostic.error(path, token.getLine(), token.getCharPositionInLine() + 1,
                        ErrorCode.SYNTAX, "Axolotl has no string templates, so `${...}` would stay in the text; "
                                + "join the parts with `+`: `\"value is \" + x`; to keep `${` as text, write `\\u0024{`"));
            }
        }
        signedLines(path, tree, diagnostics);
        countingWords(path, tokens, tree, diagnostics);
        diamonds(path, tree, diagnostics);
        for (Token token : tokens.getTokens()) {
            if (token.getType() == AxolotlLexer.IDENTIFIER && token.getText().startsWith("`")) {
                ((WritableToken) token).setText(token.getText().substring(1, token.getText().length() - 1));
            }
        }
        try {
            SourceFile file = AstBuilder.build(path, className, tree, docComments(tokens.getTokens()));
            return new BuildParse(new Result(file, diagnostics), labels);
        } catch (Rejected e) {
            diagnostics.add(AxlDiagnostic.error(path, e.pos.line(), e.pos.column(), ErrorCode.SYNTAX, e.getMessage()));
            return new BuildParse(diagnostics);
        }
    }
}
