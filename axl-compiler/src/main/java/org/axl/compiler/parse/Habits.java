package org.axl.compiler.parse;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.antlr.v4.runtime.BailErrorStrategy;
import org.antlr.v4.runtime.CommonToken;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.ListTokenSource;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.misc.ParseCancellationException;

/**
 * Words and symbols that Java and Kotlin have and Axolotl does not. They are found in the tokens,
 * before parsing, since the parser could only call them unexpected.
 */
final class Habits {

    private static final Set<String> MODIFIERS = Set.of("public", "protected", "static", "final", "abstract",
            "override", "open", "const", "lateinit");

    private static final Set<Integer> DECLARATION_WORDS = Set.of(AxolotlLexer.FN, AxolotlLexer.VAL, AxolotlLexer.VAR,
            AxolotlLexer.CLASS, AxolotlLexer.INTERFACE, AxolotlLexer.ENUM, AxolotlLexer.SEALED, AxolotlLexer.PRIVATE,
            AxolotlLexer.IDENTIFIER);

    private static final Set<Integer> VALUE_ENDS = Set.of(AxolotlLexer.IDENTIFIER, AxolotlLexer.RPAREN,
            AxolotlLexer.INT_LITERAL, AxolotlLexer.FLOAT_LITERAL, AxolotlLexer.STRING_LITERAL, AxolotlLexer.CHAR_LITERAL,
            AxolotlLexer.TRUE, AxolotlLexer.FALSE, AxolotlLexer.NULL);

    private static final Set<Integer> VALUE_STARTS = Set.of(AxolotlLexer.IDENTIFIER, AxolotlLexer.LPAREN,
            AxolotlLexer.INT_LITERAL, AxolotlLexer.FLOAT_LITERAL, AxolotlLexer.STRING_LITERAL, AxolotlLexer.CHAR_LITERAL,
            AxolotlLexer.TRUE, AxolotlLexer.FALSE, AxolotlLexer.NULL, AxolotlLexer.BANG, AxolotlLexer.MINUS);

    private static final Set<Integer> JUMP_ENDS = Set.of(Token.EOF, AxolotlLexer.RPAREN, AxolotlLexer.RBRACE,
            AxolotlLexer.COMMA, AxolotlLexer.SEMI, AxolotlLexer.ELSE);

    private static final String BIT_OPERATORS = "Axolotl has no bit operators such as `&`, `|`, `^`, `~`, `<<` and `>>`; "
            + "for flags, use a `Set` or `java.util.BitSet`, and for other bit arithmetic write a small Java class in "
            + "the project and call it";

    private static final String SHIFT_LEFT = BIT_OPERATORS + "; to double a value, multiply: `n * 2`, `Math.multiplyExact(n, 2)` "
            + "to catch an overflow, or `Math.round(Math.pow(2.0, n))` for `1L << n`";

    private static final Pattern CONSTANT = Pattern.compile("[A-Z][A-Z0-9_]*");

    static final String RANGES = "Axolotl has no ranges (`until`, `..`) outside the header of a `for`; count with "
            + "`for (i in 0 until n) { ... }`, or use `java.util.stream.IntStream.range(from, to)`";

    private static final String NO_TRY_CATCH = "Axolotl has no `try`-`catch`; turn the exception into a `Result` "
            + "with `attempt f() else e -> ...`";

    private static final String TEXT_BLOCKS = "Axolotl has no raw strings or text blocks (`\"\"\"`); write one string with "
            + "`\\n`, or join the lines with `+`";

    // The keywords that Java takes as names, such as Mockito's `when` and Hamcrest's `is`.
    static final Set<Integer> QUOTABLE_KEYWORDS = Set.of(AxolotlLexer.FN, AxolotlLexer.VAL, AxolotlLexer.VAR,
            AxolotlLexer.IS, AxolotlLexer.WHEN, AxolotlLexer.SEALED, AxolotlLexer.ATTEMPT);

    private static final Set<Integer> MEMBER_DOTS = Set.of(AxolotlLexer.DOT, AxolotlLexer.SAFE_DOT, AxolotlLexer.COLONCOLON);

    private Habits() {}

    /** `Mockito.when(x)`: a Java member named like an Axolotl keyword. */
    private static String keywordMember(List<Token> tokens, int i) {
        int dot = SourceParser.previousCode(tokens, i);
        int owner = SourceParser.previousCode(tokens, dot);
        String name = text(tokens, i);
        return "`" + name + "` is an Axolotl keyword; to name the Java member, put it in backticks: "
                + (type(tokens, owner) == AxolotlLexer.IDENTIFIER ? text(tokens, owner) : "") + text(tokens, dot) + "`" + name + "`";
    }

    /** The message for the token at index i, or null. */
    static String of(List<Token> tokens, int i) {
        Token t = tokens.get(i);
        int previous = SourceParser.previousCode(tokens, i);
        if (QUOTABLE_KEYWORDS.contains(t.getType()) && MEMBER_DOTS.contains(type(tokens, previous))
                && tokens.get(previous).getLine() == t.getLine()) {
            return keywordMember(tokens, i);
        }
        return switch (t.getType()) {
            case AxolotlLexer.IDENTIFIER -> word(tokens, i);
            case AxolotlLexer.FOR -> javaFor(tokens, i);
            case AxolotlLexer.IMPORT -> text(tokens, SourceParser.nextCode(tokens, i)).equals("static")
                    ? staticImport(tokens, i) : wildcardImport(tokens, i);
            case AxolotlLexer.QUESTION -> wildcard(tokens, i) != null ? wildcard(tokens, i)
                    : followedBy(tokens, i, AxolotlLexer.QUESTION) ? nullish(tokens, i) : ternary(tokens, i);
            case AxolotlLexer.CLASS -> kotlinClass(tokens, i);
            case AxolotlLexer.COLON -> label(tokens, i) != null ? label(tokens, i) : pythonBlock(tokens, i);
            case AxolotlLexer.ASSIGN -> followedBy(tokens, i, AxolotlLexer.GT) ? fatArrow(tokens, i) : null;
            case AxolotlLexer.UNKNOWN_CHAR -> unknownChar(tokens, i);
            case AxolotlLexer.AT -> i > 0 && type(tokens, i - 1) == AxolotlLexer.RETURN
                    ? "Axolotl has no labels; a `return` in a lambda ends only the lambda, so remove `@" + text(tokens, i + 1) + "`"
                    : loopLabel(tokens, i);
            default -> symbol(tokens, i);
        };
    }

    /** Operators of Java, TypeScript and Python that Axolotl writes otherwise or not at all. */
    private static String symbol(List<Token> tokens, int i) {
        int next = type(tokens, SourceParser.nextCode(tokens, i));
        return switch (tokens.get(i).getType()) {
            case AxolotlLexer.STAR -> followedBy(tokens, i, AxolotlLexer.STAR) && type(tokens, i - 1) != AxolotlLexer.DOT
                    ? "Axolotl has no `**`; use `Math.pow(a, b)`" : null;
            case AxolotlLexer.COMMA -> endsListOnItsLine(tokens, i) ? "a `,` after the last item is allowed only in a list written "
                    + "over several lines; remove it" : null;
            case AxolotlLexer.LT -> followedBy(tokens, i, AxolotlLexer.LT) ? SHIFT_LEFT : null;
            // A generic type ends in `>>` with no space before it.
            case AxolotlLexer.GT -> followedBy(tokens, i, AxolotlLexer.GT) && i > 0 && type(tokens, i - 1) == AxolotlLexer.WS
                    && VALUE_ENDS.contains(type(tokens, SourceParser.previousCode(tokens, i)))
                    && VALUE_STARTS.contains(type(tokens, SourceParser.nextCode(tokens, i + 1))) ? BIT_OPERATORS : null;
            case AxolotlLexer.BANG -> followedBy(tokens, i, AxolotlLexer.DOT)
                    ? "write `!!.` to state that the value is not null: `s!!.length()`"
                    : followedBy(tokens, i, AxolotlLexer.IDENTIFIER) && text(tokens, i + 1).equals("in") ? notIn(tokens, i) : null;
            case AxolotlLexer.IS -> next == AxolotlLexer.NULL
                    || text(tokens, SourceParser.nextCode(tokens, i)).equals("None") && !declaresType(tokens, "None")
                    ? "compare with `==` to test for null: `s == null`" : null;
            case AxolotlLexer.ELVIS -> next == AxolotlLexer.RETURN || next == AxolotlLexer.BREAK
                    || next == AxolotlLexer.CONTINUE ? elvisJump(tokens, i) : null;
            // `a..b`; after a number the dots are a problem of the number.
            case AxolotlLexer.DOT -> followedBy(tokens, i, AxolotlLexer.DOT) && i > 0
                    && (type(tokens, i - 1) == AxolotlLexer.IDENTIFIER || type(tokens, i - 1) == AxolotlLexer.RPAREN)
                    && !inForHeader(tokens, i) ? ranges(tokens, i)
                    : followedBy(tokens, i, AxolotlLexer.CLASS) && i > 0 && type(tokens, i - 1) == AxolotlLexer.GT
                    ? genericClassLiteral(tokens, i) : null;
            case AxolotlLexer.STRING_LITERAL -> tokens.get(i).getText().equals("\"\"")
                    && followedBy(tokens, i, AxolotlLexer.STRING_LITERAL) ? TEXT_BLOCKS : null;
            default -> null;
        };
    }

    /** Whether the file declares or imports a type of the name, such as {@code data class None<T>(...)} or {@code app.Options.None}. */
    private static boolean declaresType(List<Token> tokens, String name) {
        for (int i = 1; i < tokens.size(); i++) {
            if (!tokens.get(i).getText().equals(name)) {
                continue;
            }
            int previous = type(tokens, SourceParser.previousCode(tokens, i));
            if (previous == AxolotlLexer.CLASS || previous == AxolotlLexer.INTERFACE || previous == AxolotlLexer.ENUM
                    || previous == AxolotlLexer.DOT) {
                return true;
            }
        }
        return false;
    }

    /** `s ?: return 0`, `s ?: continue` and `s ?: break`, which Kotlin allows. */
    private static String elvisJump(List<Token> tokens, int i) {
        int previous = SourceParser.previousCode(tokens, i);
        int start = operandStart(tokens, previous);
        int fallback = SourceParser.nextCode(tokens, i);
        String problem = "`" + text(tokens, fallback) + "` cannot be the fallback of `?:`; ";
        String jump = jump(tokens, fallback);
        if (jump == null) {
            return problem + "keep the nullable value in a `val` and handle null with a separate `if` statement";
        }
        if (start == previous && type(tokens, previous) == AxolotlLexer.IDENTIFIER) {
            String value = text(tokens, previous);
            return problem + "check first: `if (" + value + " == null) { " + jump + " }`, and `" + value
                    + "` is not null after it";
        }
        // A null check of a call does not make the next call return non-null, so the value needs a name.
        String name = declaredName(tokens, start);
        return problem + "keep the value in a `val` and check that: `val " + name + " = " + source(tokens, start, previous)
                + "`, then `if (" + name + " == null) { " + jump + " }`";
    }

    /** A jump without the enclosing call's delimiters or the statements after it. */
    private static String jump(List<Token> tokens, int fallback) {
        int first = SourceParser.nextCode(tokens, fallback);
        int next = type(tokens, first);
        if (type(tokens, fallback) != AxolotlLexer.RETURN || JUMP_ENDS.contains(next)
                || tokens.get(first).getLine() != tokens.get(fallback).getLine()) {
            return text(tokens, fallback);
        }
        // Parse only the return value. Copy tokens lazily: CommonTokenStream assigns indices, and
        // changing the original indices would corrupt the surrounding source parser's diagnostics.
        var input = new CommonTokenStream(new ListTokenSource(tokens.subList(first, tokens.size())) {
            @Override
            public Token nextToken() {
                return new CommonToken(super.nextToken());
            }
        });
        var parser = new AxolotlParser(input);
        parser.removeErrorListeners();
        parser.setErrorHandler(new BailErrorStrategy());
        try {
            var value = parser.expression();
            Token after = parser.getCurrentToken();
            // With an unfinished suffix, prediction can accept only its name: `Err` of `Err(`.
            if (!JUMP_ENDS.contains(after.getType()) && after.getLine() == value.getStop().getLine()) {
                return null;
            }
            return source(tokens, fallback, first + value.getStop().getTokenIndex());
        } catch (ParseCancellationException e) {
            // An incomplete value has no trustworthy end from which to fabricate example code.
            return null;
        }
    }

    /** `v` of `val v = ` before the token at start, or `v` when there is none. */
    private static String declaredName(List<Token> tokens, int start) {
        int assign = SourceParser.previousCode(tokens, start);
        int name = SourceParser.previousCode(tokens, assign);
        int keyword = type(tokens, SourceParser.previousCode(tokens, name));
        boolean declared = type(tokens, assign) == AxolotlLexer.ASSIGN && type(tokens, name) == AxolotlLexer.IDENTIFIER
                && (keyword == AxolotlLexer.VAL || keyword == AxolotlLexer.VAR);
        return declared ? text(tokens, name) : "v";
    }

    /** The last code token on the line of the token at i. */
    private static int lineEnd(List<Token> tokens, int i) {
        int end = i;
        for (int j = SourceParser.nextCode(tokens, i); type(tokens, j) != Token.EOF
                && tokens.get(j).getLine() == tokens.get(i).getLine(); j = SourceParser.nextCode(tokens, j)) {
            end = j;
        }
        return end;
    }

    /** TypeScript's `a ?? b`, or `String??` in a type. */
    private static String nullish(List<Token> tokens, int i) {
        int previous = SourceParser.previousCode(tokens, i);
        int next = SourceParser.nextCode(tokens, i + 1);
        if (!VALUE_STARTS.contains(type(tokens, next))) {
            return type(tokens, previous) == AxolotlLexer.IDENTIFIER
                    ? "a type takes one `?`: `" + text(tokens, previous) + "?`" : "a type takes one `?`";
        }
        String right = type(tokens, next) == AxolotlLexer.IDENTIFIER ? source(tokens, next, operandEnd(tokens, next))
                : text(tokens, next);
        return "write `?:` for a default: `" + source(tokens, operandStart(tokens, previous), previous) + " ?: " + right + "`";
    }

    /** Java's `?`, `? extends Number` and `? super T` among type arguments, where nothing else starts with `?`. */
    private static String wildcard(List<Token> tokens, int i) {
        int previous = type(tokens, SourceParser.previousCode(tokens, i));
        if (previous != AxolotlLexer.LT && previous != AxolotlLexer.COMMA) {
            return null;
        }
        int next = SourceParser.nextCode(tokens, i);
        if (type(tokens, next) == AxolotlLexer.GT || type(tokens, next) == AxolotlLexer.COMMA) {
            return "Axolotl writes a type argument that is not known as `*`: `" + withArgument(tokens, i, i, "*") + "`";
        }
        String word = text(tokens, next);
        if (!word.equals("extends") && !word.equals("super")) {
            return null;
        }
        int boundStart = SourceParser.nextCode(tokens, next);
        int boundEnd = typeEnd(tokens, boundStart);
        String bound = source(tokens, boundStart, boundEnd);
        String problem = "Axolotl has no bounded wildcards such as `? " + word + " " + bound + "`; ";
        if (word.equals("super")) {
            return problem + "write `" + withArgument(tokens, i, boundEnd, bound) + "`, or `*` for any type";
        }
        int first = lineStart(tokens, i);
        boolean function = type(tokens, first) == AxolotlLexer.FN
                || (type(tokens, first) == AxolotlLexer.PRIVATE && type(tokens, SourceParser.nextCode(tokens, first)) == AxolotlLexer.FN);
        if (!function) {
            return problem + "write `" + withArgument(tokens, i, boundEnd, bound) + "`, or `*` for any type";
        }
        String variable = bound.equals("T") ? "E" : "T";
        return problem + "for a parameter write `" + withArgument(tokens, i, boundEnd, bound) + "`, or a type parameter `<"
                + variable + " : " + bound + ">` with `" + withArgument(tokens, i, boundEnd, variable) + "`; `*` stands for any type";
    }

    /** The last token of the type that starts at the token at start: {@code Map<String, Int>}, {@code java.util.List}. */
    private static int typeEnd(List<Token> tokens, int start) {
        int end = start;
        int depth = 0;
        for (int j = start; type(tokens, j) != Token.EOF; j = SourceParser.nextCode(tokens, j)) {
            int t = type(tokens, j);
            if (t == AxolotlLexer.LT) {
                depth++;
            } else if ((t == AxolotlLexer.GT && --depth < 0) || (t == AxolotlLexer.COMMA && depth == 0)) {
                break;
            } else if (t != AxolotlLexer.GT && t != AxolotlLexer.IDENTIFIER && t != AxolotlLexer.DOT && t != AxolotlLexer.COMMA
                    && t != AxolotlLexer.QUESTION && t != AxolotlLexer.STAR) {
                break;
            }
            end = j;
        }
        return end;
    }

    /** The generic type around the tokens from first to last, with the replacement in their place. */
    private static String withArgument(List<Token> tokens, int first, int last, String replacement) {
        int open = first;
        int depth = 0;
        for (int j = SourceParser.previousCode(tokens, first); j >= 0; j = SourceParser.previousCode(tokens, j)) {
            if (type(tokens, j) == AxolotlLexer.GT) {
                depth++;
            } else if (type(tokens, j) == AxolotlLexer.LT && depth-- == 0) {
                open = j;
                break;
            }
        }
        int close = last;
        depth = 0;
        for (int j = SourceParser.nextCode(tokens, last); type(tokens, j) != Token.EOF; j = SourceParser.nextCode(tokens, j)) {
            if (type(tokens, j) == AxolotlLexer.LT) {
                depth++;
            } else if (type(tokens, j) == AxolotlLexer.GT && depth-- == 0) {
                close = j;
                break;
            }
        }
        if (open == first || close == last) {
            return replacement;
        }
        return text(tokens, SourceParser.previousCode(tokens, open)) + source(tokens, open, first - 1) + replacement
                + source(tokens, last + 1, close);
    }

    /** `=>` of TypeScript lambdas, or a `when` branch written with the wrong arrow. */
    private static String fatArrow(List<Token> tokens, int i) {
        int previous = SourceParser.previousCode(tokens, i);
        if (type(tokens, previous) != AxolotlLexer.RPAREN) {
            return "write `->` after the condition of a `when` branch, and in a lambda";
        }
        List<String> names = new java.util.ArrayList<>();
        int depth = 0;
        for (int j = previous; j >= 0; j--) {
            depth += type(tokens, j) == AxolotlLexer.RPAREN ? 1 : type(tokens, j) == AxolotlLexer.LPAREN ? -1 : 0;
            int before = type(tokens, SourceParser.previousCode(tokens, j));
            int after = type(tokens, SourceParser.nextCode(tokens, j));
            boolean untyped = (before == AxolotlLexer.LPAREN || before == AxolotlLexer.COMMA)
                    && (after == AxolotlLexer.COMMA || after == AxolotlLexer.RPAREN);
            if (depth == 1 && type(tokens, j) == AxolotlLexer.IDENTIFIER && (after == AxolotlLexer.COLON || untyped)) {
                names.addFirst(text(tokens, j));
            }
            if (depth == 0) {
                break;
            }
        }
        return "lambdas are written in braces: `{ " + String.join(", ", names) + (names.isEmpty() ? "" : " ")
                + "-> ... }`";
    }

    /** `f(a, b,)`: a comma before the `)` of a list that starts and ends on one line. */
    private static boolean endsListOnItsLine(List<Token> tokens, int comma) {
        int close = SourceParser.nextCode(tokens, comma);
        if (type(tokens, close) != AxolotlLexer.RPAREN) {
            return false;
        }
        int depth = 0;
        for (int j = comma - 1; j >= 0; j--) {
            int type = tokens.get(j).getType();
            if (type == AxolotlLexer.RPAREN) {
                depth++;
            } else if (type == AxolotlLexer.LPAREN && depth-- == 0) {
                return tokens.get(j).getLine() == tokens.get(close).getLine();
            }
        }
        return false;
    }

    /** Characters that start no Axolotl token. */
    private static String unknownChar(List<Token> tokens, int i) {
        return switch (tokens.get(i).getText()) {
            case "[" -> bracket(tokens, i);
            // `"""` reads as the empty string `""` and an unclosed `"`.
            case "\"" -> i > 0 && type(tokens, i - 1) == AxolotlLexer.STRING_LITERAL && text(tokens, i - 1).equals("\"\"")
                    && adjacent(tokens, i - 1) ? TEXT_BLOCKS : null;
            // A name in backticks is a token of its own, so this is a JavaScript template string.
            case "`" -> "Axolotl has no template strings; join the parts with `+`: `\"n is \" + n`";
            case "#" -> !alone(tokens, i) && startsLine(tokens, i) ? "comments start with `//`" : null;
            case "|" -> unionType(tokens, i) ? handlerUnion(tokens, i) : BIT_OPERATORS;
            case "&", "^", "~" -> BIT_OPERATORS;
            default -> null;
        };
    }

    /** Java's `outer: while (...)`. */
    private static String label(List<Token> tokens, int i) {
        int previous = SourceParser.previousCode(tokens, i);
        int next = type(tokens, SourceParser.nextCode(tokens, i));
        boolean loop = next == AxolotlLexer.WHILE || next == AxolotlLexer.FOR;
        return loop && type(tokens, previous) == AxolotlLexer.IDENTIFIER && startsLine(tokens, previous)
                ? "Axolotl has no labels such as `" + text(tokens, previous) + ":`; end the loop with its condition, or move it "
                + "into a function and `return`" : null;
    }

    private static final String OUTER_LOOP = "to leave an outer loop, move the loops into a function and `return` from it";

    /** Kotlin's `outer@ for (...)` and `break@outer`, at the `@`. */
    private static String loopLabel(List<Token> tokens, int i) {
        int before = type(tokens, i - 1);
        int next = type(tokens, SourceParser.nextCode(tokens, i));
        if (before == AxolotlLexer.IDENTIFIER && (next == AxolotlLexer.FOR || next == AxolotlLexer.WHILE)) {
            return "Axolotl has no labels such as `" + text(tokens, i - 1) + "@`; `break` and `continue` work on the loop around "
                    + "them, and " + OUTER_LOOP;
        }
        if (before == AxolotlLexer.BREAK || before == AxolotlLexer.CONTINUE) {
            return "Axolotl has no labels; `" + text(tokens, i - 1) + "` works on the loop around it, so remove `@"
                    + text(tokens, i + 1) + "`; " + OUTER_LOOP;
        }
        return null;
    }

    /** `a: String | Int` in a parameter list. */
    private static boolean unionType(List<Token> tokens, int i) {
        return unionColon(tokens, i) >= 0;
    }

    /** The `:` before the `|` of a type, or -1. */
    private static int unionColon(List<Token> tokens, int i) {
        for (int j = i - 1; j >= 0 && type(tokens, j) != AxolotlLexer.LPAREN && type(tokens, j) != AxolotlLexer.COMMA; j--) {
            if (type(tokens, j) == AxolotlLexer.COLON) {
                return j;
            }
        }
        return -1;
    }

    /**
     * The union of a parameter, or of a handler, `else e: IOException | SignatureException ->`, where the classes of a
     * Java multi-catch go: the handler takes one class, so the message shows the common supertype and a test for each.
     */
    private static String handlerUnion(List<Token> tokens, int i) {
        int colon = unionColon(tokens, i);
        int name = SourceParser.previousCode(tokens, colon);
        if (type(tokens, name) != AxolotlLexer.IDENTIFIER || type(tokens, SourceParser.previousCode(tokens, name)) != AxolotlLexer.ELSE) {
            return "a parameter has one type; Axolotl has no union types, so take a common interface or `Object`";
        }
        List<String> classes = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int j = SourceParser.nextCode(tokens, colon); type(tokens, j) != Token.EOF && type(tokens, j) != AxolotlLexer.ARROW
                && tokens.get(j).getLine() == tokens.get(colon).getLine(); j = SourceParser.nextCode(tokens, j)) {
            if (text(tokens, j).equals("|")) {
                classes.add(current.toString());
                current.setLength(0);
            } else {
                current.append(text(tokens, j));
            }
        }
        classes.add(current.toString());
        String tests = classes.stream().map(c -> text(tokens, name) + " is " + c).collect(Collectors.joining(" || "));
        return "a handler takes one class, and Axolotl has no union types; catch their common supertype, `Exception` if there is "
                + "no closer one, and test the class with `is`: `else " + text(tokens, name) + ": Exception -> throw if (" + tests
                + ") IllegalStateException(" + text(tokens, name) + ") else IllegalArgumentException(" + text(tokens, name) + ")`";
    }

    private static boolean followedBy(List<Token> tokens, int i, int type) {
        return adjacent(tokens, i) && type(tokens, i + 1) == type;
    }

    private static String word(List<Token> tokens, int i) {
        String text = tokens.get(i).getText();
        int nextIndex = SourceParser.nextCode(tokens, i);
        int next = type(tokens, nextIndex);
        // `const x = 1` from JavaScript has a message of its own.
        boolean declares = !text.equals("const") || next == AxolotlLexer.VAL;
        if (MODIFIERS.contains(text)) {
            return declares && modifierPosition(tokens, i) ? modifier(tokens, i, text) : null;
        }
        return switch (text) {
            case "void" -> next == AxolotlLexer.IDENTIFIER && startsDeclaration(tokens, i)
                    && type(tokens, SourceParser.nextCode(tokens, nextIndex)) == AxolotlLexer.LPAREN
                    ? "functions are declared with `fn`: `fn " + text(tokens, nextIndex) + "(...)`" : null;
            case "synchronized" -> next == AxolotlLexer.LPAREN || modifierPosition(tokens, i)
                    ? "Axolotl has no `synchronized`; use a class of `java.util.concurrent`, such as `ConcurrentHashMap`, "
                    + "`AtomicInteger` or `ReentrantLock`" : null;
            case "volatile" -> modifierPosition(tokens, i)
                    ? "Axolotl has no `volatile`; use `AtomicBoolean`, `AtomicInteger` or `AtomicReference` from "
                    + "`java.util.concurrent.atomic`" : null;
            case "switch" -> next == AxolotlLexer.LPAREN
                    ? "Axolotl has `when` instead of `switch`: `when (n) { 1 -> ... else -> ... }`" : null;
            case "case" -> startsLine(tokens, i)
                    ? "Axolotl has `when` instead of `switch`: `when (n) { 1 -> ... else -> ... }`" : null;
            case "do" -> next == AxolotlLexer.LBRACE ? "Axolotl has no `do`-`while`; write a `while` loop" : null;
            case "catch" -> type(tokens, SourceParser.previousCode(tokens, i)) == AxolotlLexer.RBRACE ? NO_TRY_CATCH : null;
            case "finally" -> type(tokens, SourceParser.previousCode(tokens, i)) == AxolotlLexer.RBRACE ? tryFinally(tokens, i) : null;
            case "instanceof" -> "Axolotl tests types with `is`: `if (x is String) { ... }`";
            case "typeof" -> next == AxolotlLexer.IDENTIFIER ? "Axolotl tests types with `is`: `if ("
                    + text(tokens, nextIndex) + " is String) { ... }`" : null;
            case "as" -> cast(tokens, i, nextIndex);
            case "to" -> pair(tokens, i, nextIndex);
            case "vararg" -> next == AxolotlLexer.VAL || next == AxolotlLexer.VAR
                    ? "a class parameter or field cannot be `vararg`; declare it as a `List`, and to let a class take the values "
                    + "one by one, add `constructor(vararg " + text(tokens, SourceParser.nextCode(tokens, nextIndex)) + ": ...) = this("
                    + text(tokens, SourceParser.nextCode(tokens, nextIndex)) + ")`" : null;
            case "and", "or" -> VALUE_ENDS.contains(type(tokens, SourceParser.previousCode(tokens, i)))
                    && VALUE_STARTS.contains(next) ? andOr(tokens, i, next) : null;
            case "xor", "shl", "shr", "ushr" -> VALUE_ENDS.contains(type(tokens, SourceParser.previousCode(tokens, i)))
                    && VALUE_STARTS.contains(next) ? (text(tokens, i).equals("shl") ? SHIFT_LEFT : BIT_OPERATORS) : null;
            case "not" -> !VALUE_ENDS.contains(type(tokens, SourceParser.previousCode(tokens, i)))
                    && (next == AxolotlLexer.IDENTIFIER || next == AxolotlLexer.TRUE || next == AxolotlLexer.FALSE)
                    ? AND_OR_NOT : null;
            case "in" -> inOperator(tokens, i, nextIndex);
            case "until", "downTo", "step" -> VALUE_ENDS.contains(type(tokens, SourceParser.previousCode(tokens, i)))
                    && VALUE_STARTS.contains(next) && !inForHeader(tokens, i) ? ranges(tokens, i) : null;
            case "elif" -> next == AxolotlLexer.LPAREN && (startsLine(tokens, i)
                    || type(tokens, SourceParser.previousCode(tokens, i)) == AxolotlLexer.RBRACE) ? "write `else if`" : null;
            case "f" -> followedBy(tokens, i, AxolotlLexer.STRING_LITERAL)
                    ? "Axolotl has no f-strings; join the parts with `+`: `\"n=\" + n`" : null;
            case "companion" -> startsLine(tokens, i) && next == AxolotlLexer.IDENTIFIER && text(tokens, nextIndex).equals("object")
                    ? "Axolotl has no `companion object`; write its functions and values at the top of the file, outside the "
                    + "class: they are shared by the whole program, as in `fn create() -> ...`"
                    : startsLine(tokens, i) && (next == AxolotlLexer.IDENTIFIER || next == AxolotlLexer.LBRACE) ? OBJECT : null;
            case "object" -> startsLine(tokens, i) && (next == AxolotlLexer.IDENTIFIER || next == AxolotlLexer.LBRACE)
                    ? singleton(tokens, nextIndex, "`object`", OBJECT) : null;
            case "data" -> startsLine(tokens, i) && next == AxolotlLexer.IDENTIFIER && text(tokens, nextIndex).equals("object")
                    ? singleton(tokens, SourceParser.nextCode(tokens, nextIndex), "`data object`", null) : null;
            default -> foreignDeclaration(tokens, i, text, next);
        };
    }

    private static final String OBJECT = "Axolotl has no `object`; functions and values at the top of a file are already "
            + "shared by the whole program";

    /**
     * Kotlin's `object Done : Event` or `data object Done : Event`, a case without values of a sealed hierarchy, is an empty
     * data class or an enum; an `object` without supertypes holds what the top of a file holds. name is the token after
     * the word.
     */
    private static String singleton(List<Token> tokens, int name, String word, String otherwise) {
        int colon = SourceParser.nextCode(tokens, name);
        boolean named = type(tokens, name) == AxolotlLexer.IDENTIFIER;
        if (!named || type(tokens, colon) != AxolotlLexer.COLON) {
            return otherwise != null ? otherwise : "Axolotl has no " + word + "; " + OBJECT.substring(OBJECT.indexOf("; ") + 2);
        }
        int supertype = SourceParser.nextCode(tokens, colon);
        String header = text(tokens, name) + "() : " + (type(tokens, supertype) == AxolotlLexer.IDENTIFIER ? text(tokens, supertype) : "E");
        return "Axolotl has no " + word + "; for a case without values, as of a sealed interface, write an empty data class, `data class "
                + header + "`, or an enum that implements the interface";
    }
    private static final String AND_OR_NOT = "write `&&`, `||` and `!` instead of `and`, `or` and `not`";

    /**
     * Java's `try { ... } finally { lock.unlock() }`: `use` closes a resource also when its block throws. After a
     * `catch` the message about the `catch` says it all, so null.
     */
    private static String tryFinally(List<Token> tokens, int i) {
        for (int j = SourceParser.previousCode(tokens, i); j >= 0 && type(tokens, j) != AxolotlLexer.TRY; j = SourceParser.previousCode(tokens, j)) {
            if (text(tokens, j).equals("catch")) {
                return null;
            }
        }
        int open = SourceParser.nextCode(tokens, i);
        int close = type(tokens, open) == AxolotlLexer.LBRACE ? matchingBrace(tokens, open) : -1;
        int first = SourceParser.nextCode(tokens, open);
        int last = SourceParser.previousCode(tokens, close);
        boolean oneLine = close > 0 && first < close && tokens.get(first).getLine() == tokens.get(last).getLine();
        String cleanup = oneLine ? source(tokens, first, last) : "...";
        return "Axolotl has no `try`-`finally`; for cleanup, write a class whose `close()` does it, `class Cleanup(...) : "
                + "AutoCloseable { fn close() { " + cleanup + " } }`, and run the block in `use (Cleanup(...)) { ... }`, "
                + "which calls `close()` also when the block throws";
    }

    /** The `}` that closes the `{` at open, or -1. */
    private static int matchingBrace(List<Token> tokens, int open) {
        int depth = 0;
        for (int j = open; j < tokens.size(); j++) {
            depth += type(tokens, j) == AxolotlLexer.LBRACE ? 1 : type(tokens, j) == AxolotlLexer.RBRACE ? -1 : 0;
            if (depth == 0) {
                return j;
            }
        }
        return -1;
    }

    /** Kotlin's {@code a and b}: {@code &&} for booleans, but a bit operation when a side is a number. */
    private static String andOr(List<Token> tokens, int i, int next) {
        int previous = type(tokens, SourceParser.previousCode(tokens, i));
        boolean number = previous == AxolotlLexer.INT_LITERAL || next == AxolotlLexer.INT_LITERAL;
        return number ? BIT_OPERATORS : AND_OR_NOT;
    }

    /** Kotlin's `o as String` and `o as? String`, and `import java.util.List as JList`. */
    private static String cast(List<Token> tokens, int i, int nextIndex) {
        int previous = SourceParser.previousCode(tokens, i);
        boolean safe = type(tokens, nextIndex) == AxolotlLexer.QUESTION && adjacent(tokens, i);
        int typeName = safe ? SourceParser.nextCode(tokens, nextIndex) : nextIndex;
        if (!VALUE_ENDS.contains(type(tokens, previous)) || type(tokens, typeName) != AxolotlLexer.IDENTIFIER) {
            return null;
        }
        int first = lineStart(tokens, i);
        if (type(tokens, first) == AxolotlLexer.IMPORT) {
            return "an import has no alias in Axolotl; write `import " + source(tokens, SourceParser.nextCode(tokens, first), previous)
                    + "` and use `" + text(tokens, previous) + "`; a second type of that name is written with its full name";
        }
        String value = type(tokens, previous) == AxolotlLexer.IDENTIFIER && operandStart(tokens, previous) == previous
                ? text(tokens, previous) : "x";
        String conversion = numberConversion(text(tokens, typeName));
        if (conversion != null) {
            return conversion;
        }
        return "Axolotl has no casts; test the type with `is`: `if (" + value + " is " + text(tokens, typeName) + ") { ... }`";
    }

    /** A cast to a number type, `(Int) x` or `x as Int`, which converts: how Axolotl converts numbers, or null. */
    static String numberConversion(String type) {
        return switch (type) {
            case "Int", "Integer", "int" -> "Axolotl has no casts; a `Double` becomes an `Int` with `Double.valueOf(x).intValue()`, "
                    + "which drops the fraction as a cast does, or `Math.toIntExact(Math.round(x))`, which rounds; a `Long` with "
                    + "`Math.toIntExact(x)`";
            case "Long", "long" -> "Axolotl has no casts; an `Int` fits a `Long` as it is, as in `val l: Long = n`, and a `Double` "
                    + "becomes one with `Double.valueOf(x).longValue()`, which drops the fraction as a cast does, or `Math.round(x)`, "
                    + "which rounds";
            case "Double", "double" -> "Axolotl has no casts; an `Int` becomes a `Double` in arithmetic with a "
                    + "`Double`, as in `1.0 * n`, or with `Double.valueOf(n)`";
            case "Float", "float" -> "Axolotl has no casts; an `Int` fits a `Float` as it is, as in `val f: Float = n`, and a "
                    + "`Double` becomes one with `Double.valueOf(x).floatValue()`";
            case "Character", "char" -> "Axolotl has no casts; the code of a character, an `Int`, becomes a `Character` with "
                    + "`Character(n)`, and a `Character` is its code where an `Int` is expected, as in `val code: Int = c`";
            default -> null;
        };
    }

    /** Kotlin's `1 to 2` outside a call; in a call, the parser explains it as the arguments of `Map.of`. */
    private static String pair(List<Token> tokens, int i, int nextIndex) {
        int previous = SourceParser.previousCode(tokens, i);
        boolean value = VALUE_ENDS.contains(type(tokens, previous)) && type(tokens, nextIndex) != AxolotlLexer.LPAREN
                && VALUE_STARTS.contains(type(tokens, nextIndex)) && tokens.get(nextIndex).getLine() == tokens.get(i).getLine();
        if (!value || inParentheses(tokens, i) || Set.of(AxolotlLexer.BANG, AxolotlLexer.MINUS).contains(type(tokens, nextIndex))) {
            return null;
        }
        String arguments = type(tokens, previous) == AxolotlLexer.RPAREN ? "a, b"
                : text(tokens, previous) + ", " + text(tokens, nextIndex);
        return "Axolotl has no `to` or `Pair`; use a data class, or `Map.entry(" + arguments + ")`";
    }

    private static boolean inParentheses(List<Token> tokens, int i) {
        int depth = 0;
        for (int j = 0; j < i; j++) {
            depth += type(tokens, j) == AxolotlLexer.LPAREN ? 1 : type(tokens, j) == AxolotlLexer.RPAREN ? -1 : 0;
        }
        return depth > 0;
    }

    /** Python's `3 in xs`; `for (x in xs)` is Axolotl's own. */
    private static String inOperator(List<Token> tokens, int i, int nextIndex) {
        int previous = SourceParser.previousCode(tokens, i);
        int beforeName = SourceParser.previousCode(tokens, previous);
        boolean loop = type(tokens, beforeName) == AxolotlLexer.LPAREN
                && type(tokens, SourceParser.previousCode(tokens, beforeName)) == AxolotlLexer.FOR;
        if (loop || !VALUE_ENDS.contains(type(tokens, previous)) || type(tokens, nextIndex) != AxolotlLexer.IDENTIFIER) {
            return null;
        }
        String destructured = destructuringLoop(tokens, previous, nextIndex);
        if (destructured != null) {
            return destructured;
        }
        // Python's `3 not in xs`.
        boolean not = text(tokens, previous).equals("not")
                && VALUE_ENDS.contains(type(tokens, SourceParser.previousCode(tokens, previous)));
        int end = not ? SourceParser.previousCode(tokens, previous) : previous;
        return "Axolotl has no `in` operator; write `" + contains(tokens, operandStart(tokens, end), end, nextIndex, not) + "`";
    }

    /** Kotlin's `for ((k, v) in m.entrySet())`: close is the `)` of the pair, collection the first token after `in`. */
    private static String destructuringLoop(List<Token> tokens, int close, int collection) {
        if (type(tokens, close) != AxolotlLexer.RPAREN) {
            return null;
        }
        int open = matching(tokens, close, -1);
        int beforeOpen = SourceParser.previousCode(tokens, open);
        if (type(tokens, beforeOpen) != AxolotlLexer.LPAREN
                || type(tokens, SourceParser.previousCode(tokens, beforeOpen)) != AxolotlLexer.FOR) {
            return null;
        }
        List<String> names = new ArrayList<>();
        for (int j = SourceParser.nextCode(tokens, open); j < close; j = SourceParser.nextCode(tokens, j)) {
            if (type(tokens, j) == AxolotlLexer.IDENTIFIER) {
                names.add(text(tokens, j));
            }
        }
        String key = names.isEmpty() ? "k" : names.getFirst();
        String value = names.size() < 2 ? "v" : names.get(1);
        String written = source(tokens, collection, operandEnd(tokens, collection));
        if (written.endsWith(".withIndex()")) {
            String list = written.substring(0, written.length() - ".withIndex()".length());
            return "Axolotl has no destructuring; count with the index: `for (" + key + " in 0 until " + list + ".size()) { val "
                    + value + " = " + list + ".get(" + key + ") ... }`";
        }
        // Kotlin loops over a map itself, or its `entries`; Java over its `entrySet()`.
        String entries = written.endsWith(".entrySet()") ? written
                : written.endsWith(".entries") ? written.substring(0, written.length() - ".entries".length()) + ".entrySet()"
                : written + ".entrySet()";
        return "Axolotl has no destructuring; loop over the entries and read each one: `for (entry in "
                + entries + ") { val " + key + " = entry.getKey(); val " + value + " = entry.getValue() ... }`";
    }

    /** Kotlin's `x !in xs`. */
    private static String notIn(List<Token> tokens, int bang) {
        int previous = SourceParser.previousCode(tokens, bang);
        int collection = SourceParser.nextCode(tokens, bang + 1);
        if (!VALUE_ENDS.contains(type(tokens, previous)) || type(tokens, collection) != AxolotlLexer.IDENTIFIER) {
            return null;
        }
        return "Axolotl has no `!in`; write `" + contains(tokens, operandStart(tokens, previous), previous, collection, true) + "`";
    }

    /** `xs.contains(x)` for the element from first to last and the collection that starts at collection. */
    private static String contains(List<Token> tokens, int first, int last, int collection, boolean not) {
        return (not ? "!" : "") + source(tokens, collection, operandEnd(tokens, collection)) + ".contains("
                + source(tokens, first, last) + ")";
    }

    /** The first token of the operand that ends at end, such as `s` of `s.length()`. */
    private static int operandStart(List<Token> tokens, int end) {
        int start = end;
        while (true) {
            if (type(tokens, start) == AxolotlLexer.RPAREN) {
                start = matching(tokens, start, -1);
            }
            int before = SourceParser.previousCode(tokens, start);
            if (type(tokens, start) == AxolotlLexer.LPAREN && type(tokens, before) == AxolotlLexer.IDENTIFIER) {
                start = before;
                before = SourceParser.previousCode(tokens, start);
            }
            if (type(tokens, before) != AxolotlLexer.DOT) {
                return start;
            }
            start = SourceParser.previousCode(tokens, before);
        }
    }

    /** The last token of the operand that starts with the name at start, such as `)` of `b.items()`. */
    private static int operandEnd(List<Token> tokens, int start) {
        int end = start;
        while (true) {
            int next = SourceParser.nextCode(tokens, end);
            if (type(tokens, next) == AxolotlLexer.LPAREN) {
                end = matching(tokens, next, 1);
            } else if (type(tokens, next) == AxolotlLexer.DOT
                    && type(tokens, SourceParser.nextCode(tokens, next)) == AxolotlLexer.IDENTIFIER) {
                end = SourceParser.nextCode(tokens, next);
            } else {
                return end;
            }
        }
    }

    /** The parenthesis that matches the one at i, searching in direction step, or i when there is none. */
    private static int matching(List<Token> tokens, int i, int step) {
        int depth = 0;
        for (int j = i; j >= 0 && j < tokens.size(); j += step) {
            depth += type(tokens, j) == AxolotlLexer.LPAREN ? step : type(tokens, j) == AxolotlLexer.RPAREN ? -step : 0;
            if (depth == 0) {
                return j;
            }
        }
        return i;
    }

    /** Whether the token at i is in the braces of a data class, whose `init` block is Java's compact constructor. */
    private static boolean inDataClassBody(List<Token> tokens, int i) {
        int depth = 0;
        for (int j = i - 1; j >= 0; j--) {
            int t = type(tokens, j);
            if (t == AxolotlLexer.RBRACE) {
                depth++;
            } else if (t == AxolotlLexer.LBRACE && depth-- == 0) {
                return startsDataClass(tokens, j);
            }
        }
        return false;
    }

    /** Whether the brace at i opens the body of a data class: before it come `data class`, its name, fields and supertypes. */
    private static boolean startsDataClass(List<Token> tokens, int brace) {
        int parens = 0;
        for (int k = brace - 1; k >= 0; k--) {
            int t = type(tokens, k);
            if (t == AxolotlLexer.RPAREN) {
                parens++;
            } else if (t == AxolotlLexer.LPAREN) {
                parens--;
            } else if (parens == 0 && t == AxolotlLexer.CLASS) {
                int before = SourceParser.previousCode(tokens, k);
                return before >= 0 && text(tokens, before).equals("data");
            } else if (parens == 0 && (t == AxolotlLexer.LBRACE || t == AxolotlLexer.RBRACE || t == AxolotlLexer.FN
                    || t == AxolotlLexer.ASSIGN)) {
                return false;
            }
        }
        return false;
    }

    /** The code from first to last as written. */
    private static String source(List<Token> tokens, int first, int last) {
        StringBuilder text = new StringBuilder();
        for (int j = first; j <= last; j++) {
            text.append(text(tokens, j));
        }
        return text.toString();
    }

    /** Declarations and parts of them from Kotlin, TypeScript and Python. */
    private static String foreignDeclaration(List<Token> tokens, int i, String text, int next) {
        int previousIndex = SourceParser.previousCode(tokens, i);
        int previous = type(tokens, previousIndex);
        return switch (text) {
            case "export" -> startsLine(tokens, i) && DECLARATION_WORDS.contains(next)
                    ? "declarations are public by default; remove `export`" : null;
            case "async" -> startsLine(tokens, i) && next == AxolotlLexer.FN ? "Axolotl has no `async`; remove it" : null;
            case "throws" -> previous == AxolotlLexer.RPAREN && next == AxolotlLexer.IDENTIFIER
                    ? "Axolotl functions have no `throws`; remove it, and turn exceptions into a `Result` with `attempt`"
                    : null;
            case "typealias" -> startsLine(tokens, i) && next == AxolotlLexer.IDENTIFIER
                    ? "Axolotl has no `typealias`; write the type itself" : null;
            case "type" -> startsLine(tokens, i) && next == AxolotlLexer.IDENTIFIER
                    && type(tokens, SourceParser.nextCode(tokens, SourceParser.nextCode(tokens, i))) == AxolotlLexer.ASSIGN
                    ? "Axolotl has no type aliases; write the type itself" : null;
            case "implements" -> (previous == AxolotlLexer.IDENTIFIER || previous == AxolotlLexer.RPAREN)
                    && next == AxolotlLexer.IDENTIFIER && lineStartsType(tokens, i)
                    ? "a class names its interfaces after `:`: `class " + className(tokens, i) + "(...) : "
                    + source(tokens, SourceParser.nextCode(tokens, i), lineEnd(tokens, i)) + "`" : null;
            case "readonly" -> next == AxolotlLexer.IDENTIFIER ? "write `val` instead of `readonly`" : null;
            case "init" -> startsLine(tokens, i) && next == AxolotlLexer.LBRACE && !inDataClassBody(tokens, i)
                    ? "a class has no `init` block; give each property its value where it is declared" : null;
            // Kotlin's `class Opt constructor(...)`; in the body `constructor(...) = this(...)` is a constructor of Axolotl.
            case "constructor" -> previous == AxolotlLexer.IDENTIFIER && next == AxolotlLexer.LPAREN
                    && type(tokens, SourceParser.previousCode(tokens, previousIndex)) == AxolotlLexer.CLASS
                    ? "write the parameters right after the class name: `class " + text(tokens, previousIndex)
                    + source(tokens, SourceParser.nextCode(tokens, i), matching(tokens, SourceParser.nextCode(tokens, i), 1)) + "`"
                    : null;
            case "self" -> previous == AxolotlLexer.LPAREN && (next == AxolotlLexer.RPAREN || next == AxolotlLexer.COMMA)
                    && declaresFunction(tokens, previousIndex)
                    ? "a function of a class takes no `self`; use `this` inside the class" : null;
            case "lambda" -> (previous == AxolotlLexer.ASSIGN || previous == AxolotlLexer.LPAREN
                    || previous == AxolotlLexer.COMMA) && next == AxolotlLexer.IDENTIFIER
                    ? "lambdas are written in braces: `{ x -> x + 1 }`" : null;
            default -> null;
        };
    }

    /** Whether the `(` at open starts the parameters of `fn name(`. */
    private static boolean declaresFunction(List<Token> tokens, int open) {
        int name = SourceParser.previousCode(tokens, open);
        return type(tokens, SourceParser.previousCode(tokens, name)) == AxolotlLexer.FN;
    }

    private static String modifier(List<Token> tokens, int i, String word) {
        return switch (word) {
            case "public", "protected" -> "declarations are public by default; remove `" + word + "`";
            case "abstract" -> {
                // The class and its abstract method give the example, also for the `abstract fn` inside the class.
                int next = SourceParser.nextCode(tokens, i);
                int classToken = type(tokens, next) == AxolotlLexer.CLASS ? next : previousClass(tokens, i);
                String name = classToken < 0 ? "Shape" : text(tokens, SourceParser.nextCode(tokens, classToken));
                int method = abstractMethod(tokens, classToken < 0 ? i : classToken);
                String example = method < 0 ? "fn describe() -> String" : source(tokens, method, lineEnd(tokens, method));
                yield "Axolotl has no `abstract` classes, since a class cannot be extended; write an interface with the values and "
                        + "methods each class gives, `interface " + name + " { " + example + " }`; a method of the interface with a "
                        + "body is shared by the classes that implement it";
            }
            case "static" -> "Axolotl has no `static`; remove it: functions and values at the top of a file "
                    + "need no object";
            case "final" -> "a `val` cannot change already; remove `final`";
            case "const" -> "Axolotl has no `const`; a top-level `val` is already constant, so remove `const`";
            case "lateinit" -> {
                int next = SourceParser.nextCode(tokens, i);
                String declaration = type(tokens, next) == AxolotlLexer.VAR ? source(tokens, next, lineEnd(tokens, next)) : "var x: T";
                yield "Axolotl has no `lateinit`; write `late " + declaration + "` for a property that a framework or a setup "
                        + "method sets after the object is made, or give the `var` a value";
            }
            case "override" -> "Axolotl has no `override`; remove it";
            default -> "a class cannot be extended in Axolotl; remove `" + word + "`";
        };
    }

    /** The `class` of the class declared last before the token, or -1. */
    private static int previousClass(List<Token> tokens, int i) {
        for (int j = i - 1; j >= 0; j--) {
            if (type(tokens, j) == AxolotlLexer.CLASS) {
                return j;
            }
        }
        return -1;
    }

    /** The `fn` of the first `abstract fn` after the token, before the next class, or -1. */
    private static int abstractMethod(List<Token> tokens, int from) {
        for (int j = SourceParser.nextCode(tokens, from); j < tokens.size() && type(tokens, j) != Token.EOF
                && (j == SourceParser.nextCode(tokens, from) || type(tokens, j) != AxolotlLexer.CLASS); j = SourceParser.nextCode(tokens, j)) {
            if (type(tokens, j) == AxolotlLexer.FN && text(tokens, SourceParser.previousCode(tokens, j)).equals("abstract")) {
                return j;
            }
        }
        return -1;
    }

    /** Before a declaration: `public fn`, `static void main`, `override fun`. */
    private static boolean modifierPosition(List<Token> tokens, int i) {
        int next = SourceParser.nextCode(tokens, i);
        return startsDeclaration(tokens, i) && DECLARATION_WORDS.contains(type(tokens, next));
    }

    /** First on its line, or after another modifier. */
    private static boolean startsDeclaration(List<Token> tokens, int i) {
        int previous = SourceParser.previousCode(tokens, i);
        return startsLine(tokens, i) || MODIFIERS.contains(text(tokens, previous));
    }

    /** Whether the token at i stands in the header of `for (x in ...)`, where `until`, `..`, `downTo` and `step` count. */
    /**
     * RANGES, or for Kotlin's `in 1..5 ->` and `in 0 until n ->` in a `when`, the bounds as the condition of an `if`;
     * i is a token of the range.
     */
    static String ranges(List<Token> tokens, int i) {
        int line = tokens.get(i).getLine();
        int start = i;
        while (start > 0 && !text(tokens, start).equals("in")) {
            start = SourceParser.previousCode(tokens, start);
            if (start < 0 || tokens.get(start).getLine() != line) {
                return RANGES;
            }
        }
        int first = SourceParser.previousCode(tokens, start);
        if (first >= 0 && tokens.get(first).getLine() == line) {
            return RANGES;
        }
        int operator = -1;
        int arrow = SourceParser.nextCode(tokens, start);
        while (type(tokens, arrow) != Token.EOF && tokens.get(arrow).getLine() == line && type(tokens, arrow) != AxolotlLexer.ARROW) {
            boolean dots = type(tokens, arrow) == AxolotlLexer.DOT && followedBy(tokens, arrow, AxolotlLexer.DOT);
            if (operator < 0 && (dots || text(tokens, arrow).equals("until"))) {
                operator = arrow;
            }
            arrow = SourceParser.nextCode(tokens, arrow);
        }
        if (operator < 0 || type(tokens, arrow) != AxolotlLexer.ARROW) {
            return RANGES;
        }
        boolean inclusive = type(tokens, operator) == AxolotlLexer.DOT;
        int afterOperator = SourceParser.nextCode(tokens, inclusive ? operator + 1 : operator);
        String low = source(tokens, SourceParser.nextCode(tokens, start), SourceParser.previousCode(tokens, operator)).strip();
        String high = source(tokens, afterOperator, SourceParser.previousCode(tokens, arrow)).strip();
        String subject = whenSubject(tokens, start);
        return "Axolotl has no ranges; test the bounds with `if` and `else if`: `if (" + subject + " >= " + low + " && "
                + subject + (inclusive ? " <= " : " < ") + high + ") ...`";
    }

    /**
     * Kotlin's and Java's guard, `is A if a.n > 3 ->`, at the `if`: the test and the condition in an `if`;
     * null when the arm is not an `is` test.
     */
    static String guard(List<Token> tokens, int i) {
        int type = SourceParser.previousCode(tokens, i);
        int is = SourceParser.previousCode(tokens, type);
        int arrow = SourceParser.nextCode(tokens, i);
        while (type(tokens, arrow) != Token.EOF && tokens.get(arrow).getLine() == tokens.get(i).getLine()
                && type(tokens, arrow) != AxolotlLexer.ARROW) {
            arrow = SourceParser.nextCode(tokens, arrow);
        }
        if (type(tokens, is) != AxolotlLexer.IS || type(tokens, type) != AxolotlLexer.IDENTIFIER || type(tokens, arrow) != AxolotlLexer.ARROW) {
            return null;
        }
        String subject = whenSubject(tokens, is);
        String condition = source(tokens, SourceParser.nextCode(tokens, i), SourceParser.previousCode(tokens, arrow)).strip();
        return "a `when` arm has no guard; test both with `if`: `if (" + subject + " is " + text(tokens, type)
                + " && " + condition + ") ...`";
    }

    /** The name in `when (x) {` that the arm at i belongs to, or `x`. */
    static String whenSubject(List<Token> tokens, int i) {
        int depth = 0;
        for (int j = i - 1; j >= 0; j--) {
            int type = type(tokens, j);
            if (type == AxolotlLexer.RBRACE) {
                depth++;
            } else if (type == AxolotlLexer.LBRACE && depth-- == 0) {
                int close = SourceParser.previousCode(tokens, j);
                int name = SourceParser.previousCode(tokens, close);
                int open = SourceParser.previousCode(tokens, name);
                boolean header = type(tokens, close) == AxolotlLexer.RPAREN && type(tokens, name) == AxolotlLexer.IDENTIFIER
                        && type(tokens, open) == AxolotlLexer.LPAREN && type(tokens, SourceParser.previousCode(tokens, open)) == AxolotlLexer.WHEN;
                return header ? text(tokens, name) : "x";
            }
        }
        return "x";
    }

    static boolean inForHeader(List<Token> tokens, int i) {
        int depth = 0;
        for (int j = i - 1; j >= 0; j--) {
            switch (type(tokens, j)) {
                case AxolotlLexer.RPAREN -> depth++;
                case AxolotlLexer.LPAREN -> {
                    if (depth-- == 0) {
                        int name = SourceParser.nextCode(tokens, j);
                        return type(tokens, SourceParser.previousCode(tokens, j)) == AxolotlLexer.FOR
                                && type(tokens, name) == AxolotlLexer.IDENTIFIER
                                && text(tokens, SourceParser.nextCode(tokens, name)).equals("in");
                    }
                }
                case AxolotlLexer.LBRACE, AxolotlLexer.RBRACE, AxolotlLexer.SEMI -> {
                    return false;
                }
                default -> { }
            }
        }
        return false;
    }

    /** Java's {@code for (int i = 0; i < n; i++)} and {@code for (String s : xs)}. */
    private static String javaFor(List<Token> tokens, int i) {
        int open = SourceParser.nextCode(tokens, i);
        if (type(tokens, open) != AxolotlLexer.LPAREN) {
            return null;
        }
        if (text(tokens, SourceParser.nextCode(tokens, SourceParser.nextCode(tokens, open))).equals("of")) {
            return "Axolotl's `for` uses `in`: `for (x in xs) { ... }`";
        }
        int depth = 0;
        boolean colon = false;
        for (int j = open; j < tokens.size(); j++) {
            switch (tokens.get(j).getType()) {
                case AxolotlLexer.LPAREN -> depth++;
                case AxolotlLexer.RPAREN -> {
                    if (--depth == 0) {
                        return colon ? "Axolotl's `for` uses `in`: `for (x in xs) { ... }`" : null;
                    }
                }
                case AxolotlLexer.SEMI -> {
                    return "Axolotl's `for` goes over a collection, `for (x in xs) { ... }`, or counts: `for (i in 0 until n) { ... }`";
                }
                case AxolotlLexer.COLON -> colon |= depth == 1;
                case AxolotlLexer.LBRACE, Token.EOF -> {
                    return null;
                }
                default -> { }
            }
        }
        return null;
    }

    private static String wildcardImport(List<Token> tokens, int i) {
        int line = tokens.get(i).getLine();
        for (int j = i + 1; j < tokens.size() && tokens.get(j).getLine() == line; j++) {
            if (type(tokens, j) == AxolotlLexer.STAR && type(tokens, j - 1) == AxolotlLexer.DOT) {
                int kind = SourceParser.nextCode(tokens, i);
                String owner = source(tokens, SourceParser.nextCode(tokens, kind), j - 2);
                String simpleOwner = owner.substring(owner.lastIndexOf('.') + 1);
                if (text(tokens, kind).equals("val")) {
                    String value = usedConstant(tokens, j);
                    return "Axolotl imports one value at a time; write `import val " + owner + "." + value
                            + "` for each value, or qualify them as `" + simpleOwner + "." + value + "`";
                }
                if (text(tokens, kind).equals("fn")) {
                    return "Axolotl imports one function at a time; write `import fn " + owner + ".name` for each "
                            + "function, or qualify them as `" + simpleOwner + ".name`";
                }
                return "Axolotl imports one type at a time; write an import for each type you use: `import "
                        + source(tokens, kind, j - 1) + "Name`";
            }
        }
        return null;
    }

    /** The first unqualified constant after the token, `DIGIT`, which the wildcard import was meant to give, or `NAME`. */
    private static String usedConstant(List<Token> tokens, int i) {
        for (int j = SourceParser.nextCode(tokens, i); type(tokens, j) != Token.EOF; j = SourceParser.nextCode(tokens, j)) {
            int previous = SourceParser.previousCode(tokens, j);
            if (type(tokens, j) == AxolotlLexer.IDENTIFIER && CONSTANT.matcher(text(tokens, j)).matches()
                    && type(tokens, previous) != AxolotlLexer.DOT && !text(tokens, previous).equals("val")
                    && !text(tokens, previous).equals("var")) {
                return text(tokens, j);
            }
        }
        return "NAME";
    }

    /** `c ? a : b`; a `?` that makes a type nullable is written right after the type. */
    private static String ternary(List<Token> tokens, int i) {
        if (i == 0 || type(tokens, i - 1) != AxolotlLexer.WS) {
            return null;
        }
        int line = tokens.get(i).getLine();
        for (int j = i + 1; j < tokens.size() && tokens.get(j).getLine() == line; j++) {
            if (type(tokens, j) == AxolotlLexer.COLON) {
                return "Axolotl has no `? :`; write `if (c) a else b`";
            }
        }
        return null;
    }

    /**
     * {@code Item[].class} or {@code Array<Item>.class}: a class has the class of its arrays, {@code Item.class.arrayType()}. To read a JSON array
     * as Java does, the list that Axolotl has instead needs a type token.
     */
    private static String arrayClassLiteral(String written, String element) {
        String name = element.contains("<") ? element.substring(0, element.indexOf('<')) : element;
        String arrays = switch (name) {
            case "byte", "Byte" -> "`ByteArray.class`";
            case "char", "Character" -> "`CharArray.class`";
            case "Int", "Long", "Short", "Float", "Double", "Boolean", "int", "long", "short", "float", "double", "boolean" -> null;
            default -> "`" + name + ".class.arrayType()`";
        };
        return "Axolotl has no array types, so no `" + written + ".class`; " + (arrays == null ? "" : "the class of the arrays is "
                + arrays + "; ") + "to read a JSON array, ask for a list with a type token, such as Jackson's `TypeReference<List<"
                + element + ">>() {}`";
    }

    /** {@code List<Item>.class}, at its {@code .}: a class literal names a class, which has no type arguments. */
    private static String genericClassLiteral(List<Token> tokens, int dot) {
        int depth = 0;
        int open = dot - 1;
        for (; open >= 0; open--) {
            depth += type(tokens, open) == AxolotlLexer.GT ? 1 : type(tokens, open) == AxolotlLexer.LT ? -1 : 0;
            if (depth == 0) {
                break;
            }
        }
        int name = SourceParser.previousCode(tokens, open);
        if (open < 0 || type(tokens, name) != AxolotlLexer.IDENTIFIER) {
            return null;
        }
        StringBuilder arguments = new StringBuilder();
        for (int j = open + 1; j < dot - 1; j++) {
            if (type(tokens, j) != AxolotlLexer.WS) {
                arguments.append(text(tokens, j)).append(type(tokens, j) == AxolotlLexer.COMMA ? " " : "");
            }
        }
        String type = text(tokens, name);
        if (type.equals("Array")) {
            return arrayClassLiteral(type + "<" + arguments + ">", arguments.toString());
        }
        return "a class literal names a class, without type arguments: `" + type + ".class`; for a `" + type + "<" + arguments
                + ">` itself, ask for it with a type token, such as Jackson's `TypeReference<" + type + "<" + arguments + ">>() {}`";
    }

    /** Indexing, array types and list literals. */
    private static String bracket(List<Token> tokens, int i) {
        int previous = SourceParser.previousCode(tokens, i);
        String before = text(tokens, previous);
        boolean afterValue = previous == i - 1
                && (type(tokens, previous) == AxolotlLexer.IDENTIFIER || type(tokens, previous) == AxolotlLexer.RPAREN);
        if (afterValue && text(tokens, i + 1).equals("]") && inMainParameters(tokens, i)) {
            return "Axolotl has no arrays, and `fn main()` takes no parameters: it already has `args`, a Java array of `String`; "
                    + "read it as a list with `List.of(args)`";
        }
        if (afterValue && text(tokens, i + 1).equals("]") && text(tokens, i + 2).equals(".") && text(tokens, i + 3).equals("class")) {
            return arrayClassLiteral(before + "[]", typeName(before));
        }
        if (afterValue && (text(tokens, i + 1).equals("]") || text(tokens, SourceParser.previousCode(tokens, previous)).equals("new"))) {
            return "Axolotl has no arrays; use a list, such as `List<" + typeName(before) + ">` or `ArrayList<"
                    + typeName(before) + ">()`";
        }
        int indexToken = SourceParser.nextCode(tokens, i);
        String index = text(tokens, SourceParser.nextCode(tokens, indexToken)).equals("]")
                && (type(tokens, indexToken) == AxolotlLexer.INT_LITERAL || type(tokens, indexToken) == AxolotlLexer.IDENTIFIER)
                ? text(tokens, indexToken) : "0";
        // A text key is a map's: `m["a"]`.
        if (afterValue && type(tokens, previous) == AxolotlLexer.IDENTIFIER && type(tokens, indexToken) == AxolotlLexer.STRING_LITERAL
                && text(tokens, SourceParser.nextCode(tokens, indexToken)).equals("]")) {
            String put = elementAssignment(tokens, i);
            return put != null ? "Axolotl has no `[]` indexing; call `put` on a map: `" + before + ".put(" + put + ")`"
                    : "Axolotl has no `[]` indexing; call `get` on a map: `" + before + ".get(" + text(tokens, indexToken) + ")`";
        }
        String kind = afterValue && type(tokens, previous) == AxolotlLexer.IDENTIFIER ? arrayKind(tokens, i, before) : null;
        Boolean array = kind == null ? null : !kind.isEmpty();
        String buffer = kind != null && kind.endsWith("Array") ? kind.replace("Array", "Buffer") : null;
        String set = afterValue && type(tokens, previous) == AxolotlLexer.IDENTIFIER ? elementAssignment(tokens, i) : null;
        if ("String".equals(kind)) {
            return set != null
                    ? "Axolotl has no `[]` indexing, and `" + before + "` is a `String`, which cannot change; build the new text with a "
                    + "`StringBuilder` and its `setCharAt`"
                    : "Axolotl has no `[]` indexing, and `" + before + "` is a `String`; read a character with `charAt`: `" + before
                    + ".charAt(" + index + ")`";
        }
        if (set != null && buffer != null) {
            // `ByteBuffer.put(int, byte)` does not take an `Int`, which a literal such as `0x30` is.
            String[] parts = kind.equals("ByteArray") ? elementParts(tokens, i) : null;
            String put = parts == null ? set : parts[0] + ", Integer.valueOf(" + parts[1] + ").byteValue()";
            return "Axolotl has no `[]` indexing, and `" + before + "` is a `" + kind + "`; to change an element, write `" + buffer
                    + ".wrap(" + before + ").put(" + put + ")`, with `import java.nio." + buffer + "`, which writes through to the array";
        }
        if (afterValue && buffer != null) {
            return "Axolotl has no `[]` indexing, and `" + before + "` is a `" + kind + "`; read an element with `" + buffer + ".wrap("
                    + before + ").get(" + index + ")`, with `import java.nio." + buffer + "`";
        }
        if (set != null) {
            String list = before + ".set(" + set + ")";
            String asList = "Arrays.asList(" + before + ").set(" + set + ")";
            return before.equals("args") || Boolean.TRUE.equals(array)
                    ? "Axolotl has no `[]` indexing, and `" + before + "` is a Java array; to change an element, write `" + asList
                    + "`, with `import java.util.Arrays`, which writes through to the array"
                    : "Axolotl has no `[]` indexing; call `set`: `" + list + "`"
                    + (array == null ? " for a list, `" + asList + "` for a Java array" : "");
        }
        if (afterValue && (before.equals("args") || Boolean.TRUE.equals(array))) {
            return "Axolotl has no `[]` indexing, and `" + before + "` is a Java array; read it as a list: `List.of(" + before
                    + ").get(" + index + ")`";
        }
        if (afterValue && type(tokens, previous) == AxolotlLexer.IDENTIFIER && array == null) {
            return "Axolotl has no `[]` indexing; call `get`: `" + before + ".get(" + index + ")` for a list, `List.of(" + before
                    + ").get(" + index + ")` for a Java array";
        }
        int callee = afterValue && type(tokens, previous) == AxolotlLexer.RPAREN
                ? SourceParser.previousCode(tokens, matching(tokens, previous, -1)) : -1;
        if (callee >= 0 && type(tokens, callee) == AxolotlLexer.IDENTIFIER && text(tokens, callee).equals("toCharArray")) {
            int string = SourceParser.previousCode(tokens, SourceParser.previousCode(tokens, callee));
            return "Axolotl has no `[]` indexing; read a character of the string with `charAt`: `"
                    + source(tokens, operandStart(tokens, previous), string) + ".charAt(" + index + ")`";
        }
        if (callee >= 0 && type(tokens, callee) == AxolotlLexer.IDENTIFIER && text(tokens, callee).equals("getBytes")) {
            return "Axolotl has no `[]` indexing, and `getBytes` gives a `ByteArray`; read an element with `ByteBuffer.wrap("
                    + source(tokens, operandStart(tokens, previous), previous) + ").get(" + index + ")`, with `import java.nio.ByteBuffer`";
        }
        if (callee >= 0 && type(tokens, callee) == AxolotlLexer.IDENTIFIER && ARRAY_METHODS.contains(text(tokens, callee))) {
            return "Axolotl has no `[]` indexing, and `" + text(tokens, callee) + "` gives a Java array; read it as a list: `List.of("
                    + source(tokens, operandStart(tokens, previous), previous) + ").get(" + index + ")`";
        }
        if (afterValue) {
            String receiver = type(tokens, previous) == AxolotlLexer.IDENTIFIER ? before : "list";
            return "Axolotl has no `[]` indexing; call `get`: `" + receiver + ".get(" + index + ")`";
        }
        String source = comprehensionSource(tokens, i);
        return source != null ? "Axolotl has no list comprehensions; use a pipe: `" + source + " |> map { ... }`"
                : "Axolotl has no list literals; write `List.of(1, 2, 3)`";
    }

    /** `i, v` of `xs[i] = v`, where the `[` is at open, or null when the element is not assigned. */
    private static String elementAssignment(List<Token> tokens, int open) {
        String[] parts = elementParts(tokens, open);
        return parts == null ? null : parts[0] + ", " + parts[1];
    }

    /** The index and the value of the assignment to `xs[i]` that starts at the `[`, or null. */
    private static String[] elementParts(List<Token> tokens, int open) {
        int close = open;
        while (type(tokens, close) != Token.EOF && !text(tokens, close).equals("]")) {
            close++;
        }
        int assign = SourceParser.nextCode(tokens, close);
        int value = SourceParser.nextCode(tokens, assign);
        if (type(tokens, assign) != AxolotlLexer.ASSIGN || type(tokens, value) == Token.EOF
                || tokens.get(value).getLine() != tokens.get(assign).getLine()) {
            return null;
        }
        return new String[] {source(tokens, SourceParser.nextCode(tokens, open), SourceParser.previousCode(tokens, close)),
                source(tokens, value, lineEnd(tokens, value))};
    }

    /**
     * What the local named name, declared before the token at i, holds: `CharArray` or `ByteArray` for a
     * buffer (`CharArray(n)`, `toCharArray()`, `getBytes()`, or a parameter of that type), `array` for
     * another Java array (`split` or another array-giving method), `String` for a string (a string literal or
     * a declared `String`), an empty string for another value, null when no declaration is found, as for an
     * untyped parameter.
     */
    private static String arrayKind(List<Token> tokens, int i, String name) {
        for (int j = i - 1; j >= 0; j--) {
            boolean named = type(tokens, j) == AxolotlLexer.IDENTIFIER && text(tokens, j).equals(name);
            int next = SourceParser.nextCode(tokens, j);
            int typeName = SourceParser.nextCode(tokens, next);
            if (named && type(tokens, next) == AxolotlLexer.COLON && BUFFERS.contains(text(tokens, typeName))) {
                return text(tokens, typeName);
            }
            if (named && type(tokens, next) == AxolotlLexer.COLON && text(tokens, typeName).equals("String")) {
                return "String";
            }
            boolean declared = named && type(tokens, next) == AxolotlLexer.ASSIGN
                    && (type(tokens, SourceParser.previousCode(tokens, j)) == AxolotlLexer.VAL
                    || type(tokens, SourceParser.previousCode(tokens, j)) == AxolotlLexer.VAR);
            if (!declared) {
                continue;
            }
            int value = SourceParser.nextCode(tokens, next);
            if (type(tokens, value) == AxolotlLexer.STRING_LITERAL
                    && type(tokens, SourceParser.nextCode(tokens, value)) != AxolotlLexer.DOT) {
                return "String";
            }
            int line = tokens.get(j).getLine();
            for (int k = next; type(tokens, k) != Token.EOF && tokens.get(k).getLine() == line; k = SourceParser.nextCode(tokens, k)) {
                boolean call = type(tokens, k) == AxolotlLexer.IDENTIFIER && type(tokens, SourceParser.nextCode(tokens, k)) == AxolotlLexer.LPAREN;
                boolean method = call && type(tokens, SourceParser.previousCode(tokens, k)) == AxolotlLexer.DOT;
                if (call && !method && BUFFERS.contains(text(tokens, k))) {
                    return text(tokens, k);
                }
                if (method && ARRAY_METHODS.contains(text(tokens, k))) {
                    return switch (text(tokens, k)) {
                        case "toCharArray" -> "CharArray";
                        case "getBytes" -> "ByteArray";
                        default -> "array";
                    };
                }
            }
            return "";
        }
        return null;
    }

    /** Whether the token is in the parameter list of `fn main`, which takes none. */
    private static boolean inMainParameters(List<Token> tokens, int i) {
        int depth = 0;
        for (int j = i - 1; j >= 0; j--) {
            if (type(tokens, j) == AxolotlLexer.RPAREN) {
                depth++;
            } else if (type(tokens, j) == AxolotlLexer.LPAREN && depth-- == 0) {
                int name = SourceParser.previousCode(tokens, j);
                return text(tokens, name).equals("main") && type(tokens, SourceParser.previousCode(tokens, name)) == AxolotlLexer.FN;
            }
        }
        return false;
    }

    private static final Set<String> BUFFERS = Set.of("CharArray", "ByteArray");

    private static final Set<String> ARRAY_METHODS = Set.of("split", "toCharArray", "toArray", "getBytes",
            "getDeclaredConstructors", "getConstructors", "getDeclaredMethods", "getMethods", "getDeclaredFields", "getFields",
            "getRecordComponents", "getEnumConstants", "getStackTrace", "listFiles");

    /** `xs` of Python's `[x * 2 for x in xs]`, or null for a list literal. */
    private static String comprehensionSource(List<Token> tokens, int open) {
        boolean loop = false;
        for (int j = SourceParser.nextCode(tokens, open); type(tokens, j) != Token.EOF && !text(tokens, j).equals("]");
                j = SourceParser.nextCode(tokens, j)) {
            loop |= type(tokens, j) == AxolotlLexer.FOR;
            if (loop && text(tokens, j).equals("in") && type(tokens, SourceParser.nextCode(tokens, j)) == AxolotlLexer.IDENTIFIER) {
                return text(tokens, SourceParser.nextCode(tokens, j));
            }
        }
        return null;
    }

    private static String typeName(String javaName) {
        return switch (javaName) {
            case "int" -> "Int";
            case "char" -> "Character";
            case "long", "float", "double", "boolean", "byte", "short" -> Character.toUpperCase(javaName.charAt(0)) + javaName.substring(1);
            default -> javaName;
        };
    }

    /** Kotlin's `enum class Color` and `sealed class Shape`. */
    private static String kotlinClass(List<Token> tokens, int i) {
        int previous = type(tokens, SourceParser.previousCode(tokens, i));
        String name = text(tokens, SourceParser.nextCode(tokens, i));
        if (previous == AxolotlLexer.ENUM) {
            return "write `enum " + name + " { ... }` without `class`";
        }
        return previous == AxolotlLexer.SEALED ? "a sealed type is a `sealed interface " + name
                + "`; its data classes implement it: `: " + name + "`" : null;
    }

    /** Python's `class C:` with its body indented below; a type on the next line goes on with the header. */
    private static String pythonBlock(List<Token> tokens, int i) {
        int next = SourceParser.nextCode(tokens, i);
        boolean endsLine = type(tokens, next) == Token.EOF || tokens.get(next).getLine() > tokens.get(i).getLine();
        boolean typeBelow = type(tokens, next) == AxolotlLexer.IDENTIFIER && Character.isUpperCase(text(tokens, next).charAt(0));
        return endsLine && !typeBelow && lineStartsType(tokens, i) ? "a block goes in braces: `{ ... }`, not after `:`" : null;
    }

    /** Java's `import static java.lang.Math.max` and `import static java.lang.Math.*`. */
    private static String staticImport(List<Token> tokens, int i) {
        int first = SourceParser.nextCode(tokens, SourceParser.nextCode(tokens, i));
        String path = source(tokens, first, lineEnd(tokens, i));
        if (path.endsWith(".*")) {
            return "Axolotl has no `import static`; import each function with `import fn "
                    + path.substring(0, path.length() - 1) + "name`, and each constant with `import val`";
        }
        return "Axolotl has no `import static`; import a function with `import fn " + path
                + "`, and a constant with `import val`";
    }

    /** Whether the line of the token declares a type. */
    private static boolean lineStartsType(List<Token> tokens, int i) {
        int first = lineStart(tokens, i);
        if (type(tokens, first) == AxolotlLexer.PRIVATE) {
            first = SourceParser.nextCode(tokens, first);
        }
        return Set.of(AxolotlLexer.CLASS, AxolotlLexer.INTERFACE, AxolotlLexer.ENUM, AxolotlLexer.SEALED)
                .contains(type(tokens, first)) || text(tokens, first).equals("data");
    }

    /** The name after `class` on the line of the token, or `C`. */
    private static String className(List<Token> tokens, int i) {
        for (int j = lineStart(tokens, i); j < i; j = SourceParser.nextCode(tokens, j)) {
            if (type(tokens, j) == AxolotlLexer.CLASS) {
                return text(tokens, SourceParser.nextCode(tokens, j));
            }
        }
        return "C";
    }

    private static int lineStart(List<Token> tokens, int i) {
        int first = i;
        for (int j = SourceParser.previousCode(tokens, i); j >= 0 && tokens.get(j).getLine() == tokens.get(i).getLine();
                j = SourceParser.previousCode(tokens, j)) {
            first = j;
        }
        return first;
    }

    /** A statement of its own: `break` on its line, or in `if (c) { break }`. */
    private static boolean alone(List<Token> tokens, int i) {
        int next = SourceParser.nextCode(tokens, i);
        int previous = type(tokens, SourceParser.previousCode(tokens, i));
        // In `case 1: f(); break;` the `switch` is the habit to report.
        boolean afterStatement = previous == AxolotlLexer.SEMI && !Set.of("case", "default").contains(text(tokens, lineStart(tokens, i)));
        boolean starts = startsLine(tokens, i) || previous == AxolotlLexer.LBRACE || afterStatement;
        return starts && (next >= tokens.size() || tokens.get(next).getLine() > tokens.get(i).getLine()
                || type(tokens, next) == AxolotlLexer.SEMI || type(tokens, next) == AxolotlLexer.RBRACE);
    }

    private static boolean startsLine(List<Token> tokens, int i) {
        int previous = SourceParser.previousCode(tokens, i);
        return previous < 0 || tokens.get(previous).getLine() < tokens.get(i).getLine();
    }

    private static boolean adjacent(List<Token> tokens, int i) {
        return i + 1 < tokens.size() && tokens.get(i + 1).getStartIndex() == tokens.get(i).getStopIndex() + 1;
    }

    private static int type(List<Token> tokens, int i) {
        return i >= 0 && i < tokens.size() ? tokens.get(i).getType() : Token.EOF;
    }

    private static String text(List<Token> tokens, int i) {
        return i >= 0 && i < tokens.size() && tokens.get(i).getType() != Token.EOF ? tokens.get(i).getText() : "";
    }
}
