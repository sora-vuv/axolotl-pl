package org.axl.compiler.fix;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.axl.compiler.LargeStack;
import org.axl.compiler.parse.AxolotlParser;
import org.axl.compiler.parse.CountingRewrite;
import org.axl.compiler.parse.SourceParser;

/**
 * The places of a file that `axl fix` can rewrite, found from the syntax alone, and the edits that rewrite them. Which of the
 * places the compiler reads as the rewrite means is decided elsewhere, by translating the rewritten file ({@link Verification}).
 * The edits keep comments and layout: a place whose tokens are not written together, or on one line, is left out.
 */
public final class Rewrites {

    /** The kinds of rewrite, in the order a report shows them. */
    public enum Kind {
        EQUALS("`a.equals(b)` to `a == b`", "equals"),
        OBJECTS("`Objects.equals(a, b)` to `a == b`", "Objects.equals"),
        READ("`p.x()` to `p.x`", "field reads"),
        COUNT("a counting `for` with `downTo` or `step` to the loop the warning shows", "counting loops"),
        IDENTITY("`this == other` in `fn equals` to `this === other`", "identity comparisons"),
        DIAMOND("`Box<>(x)` to `Box(x)`", "diamonds");

        private final String shown;
        private final String label;

        Kind(String shown, String label) {
            this.shown = shown;
            this.label = label;
        }

        /** What the rewrite does, for a message. */
        public String shown() {
            return shown;
        }

        /** What is counted, for a summary: `12 field reads`. */
        public String label() {
            return label;
        }
    }

    /** Replaces the text from start up to end, which may be empty to insert. */
    public record Edit(int start, int end, String text) {}

    /**
     * One rewrite. name is the name of the field a read reads, else empty; line and column are where the rewritten code starts, from start to end in the text; firstLine to lastLine
     * are the lines of the code that its statement spans up to the rewrite, and outerLine the first line of the outermost
     * statement around it, where the generated Java may place it. insertedAfter is the line after which the rewrite adds a
     * line, or 0.
     */
    public record Site(Kind kind, String name, int line, int column, int start, int end, int firstLine, int lastLine,
                       int outerLine, int insertedAfter, List<Edit> edits) {}

    private static final Pattern BLANK = Pattern.compile("[ \\t]*");
    private static final Pattern OBJECTS_EQUALS = Pattern.compile("(java\\.util\\.)?Objects\\.equals\\(");
    private static final Pattern COMMA_GLUE = Pattern.compile("[ \\t]*,[ \\t]*");
    private static final List<String> COUNTERS = List.of("j", "k", "l", "m", "n", "p", "q");

    private final String text;
    private final List<Token> tokens;
    private final Set<String> readNames;
    private final Set<String> imports = new HashSet<>();
    private final boolean wide;
    private final List<Site> sites = new ArrayList<>();
    private final Set<ParserRuleContext> consumed = new HashSet<>();
    private Set<String> words;
    private int[] lineStarts;

    private Rewrites(String text, SourceParser.Syntax syntax, Set<String> readNames) {
        this.text = text;
        this.tokens = syntax.tokens();
        this.readNames = readNames;
        this.wide = text.codePointCount(0, text.length()) != text.length();
    }

    /**
     * The places in a text with `\n` line ends and no syntax errors, in the order they stand, without those whose edits
     * meet another's: they are found again by the next run.
     *
     * @param readNames the names of the data class fields and interface vals, the only names of `p.x()` that count
     */
    public static List<Site> find(String text, Set<String> readNames) {
        SourceParser.Syntax syntax = SourceParser.syntax(text);
        Rewrites finder = new Rewrites(text, syntax, readNames);
        LargeStack.call(() -> {
            finder.walk(syntax.tree());
            return null;
        }, () -> null);
        return withoutConflicts(finder.sites);
    }

    /**
     * The comparisons `this == x`, `x == this` and their `!=` in a function `equals` of one parameter, which the language reads
     * as identity only when written `===`. They are found from the syntax alone, and are always rewritten: the code did not
     * compile, or meant identity.
     */
    public static List<Site> findIdentity(String text) {
        SourceParser.Syntax syntax = SourceParser.syntax(text);
        Rewrites finder = new Rewrites(text, syntax, Set.of());
        LargeStack.call(() -> {
            finder.walkEquals(syntax.tree(), false);
            return null;
        }, () -> null);
        return finder.sites;
    }

    /** The text with the edits of the sites; the sites must not conflict, as those of {@link #find} do not. */
    public static String apply(String text, List<Site> sites) {
        List<Edit> edits = sites.stream().flatMap(s -> s.edits().stream())
                .sorted(Comparator.comparingInt(Edit::start).thenComparingInt(Edit::end)).toList();
        StringBuilder result = new StringBuilder();
        int at = 0;
        for (Edit edit : edits) {
            if (edit.start() < at) {
                throw new IllegalArgumentException("edits overlap at " + edit.start());
            }
            result.append(text, at, edit.start()).append(edit.text());
            at = edit.end();
        }
        return result.append(text, at, text.length()).toString();
    }

    /** Where an offset of the text stands in the text with the edits of the sites: the edits that end before it move it. */
    public static int moved(List<Site> applied, int offset) {
        int moved = offset;
        for (Site site : applied) {
            for (Edit edit : site.edits()) {
                if (edit.end() <= offset) {
                    moved += edit.text().length() - (edit.end() - edit.start());
                }
            }
        }
        return moved;
    }

    /** For a line of the rewritten text, the line of the original it came from; an added line is its predecessor's. */
    public static int original(List<Site> applied, int line) {
        int before = 0;
        for (int after : applied.stream().filter(s -> s.insertedAfter() > 0).map(Site::insertedAfter).sorted().toList()) {
            int added = after + before + 1;
            if (line == added) {
                return after;
            }
            if (line > added) {
                before++;
            }
        }
        return line - before;
    }

    private static List<Site> withoutConflicts(List<Site> found) {
        List<Site> kept = new ArrayList<>();
        List<Edit> edits = new ArrayList<>();
        for (Site site : found.stream().sorted(Comparator.comparingInt((Site s) -> s.edits().getFirst().start())).toList()) {
            boolean clash = site.edits().stream().anyMatch(e -> edits.stream().anyMatch(o -> meet(e, o)))
                    || kept.stream().anyMatch(other -> nested(site, other));
            if (!clash) {
                kept.add(site);
                edits.addAll(site.edits());
            }
        }
        return kept;
    }

    /**
     * Whether two rewrites of the same kind of code stand one in the other: the inner would be read in the context of the
     * outer's old code, as an argument of a call and not as an operand, or take the counter of the loop around it. It is
     * found by the next run, with the outer rewritten.
     */
    private static boolean nested(Site a, Site b) {
        return a.kind() != Kind.READ && b.kind() != Kind.READ && a.kind() != Kind.DIAMOND && b.kind() != Kind.DIAMOND
                && (a.kind() == Kind.COUNT) == (b.kind() == Kind.COUNT)
                && a.start() < b.end() && b.start() < a.end();
    }

    /** Whether the edits cannot both be made: they share text, or insert at the same place. */
    private static boolean meet(Edit a, Edit b) {
        if (a.start() == a.end() && b.start() == b.end()) {
            return a.start() == b.start();
        }
        return a.start() < b.end() && b.start() < a.end();
    }

    // ---- walking the tree

    private void walk(ParseTree node) {
        if (node instanceof AxolotlParser.ImportDeclContext imported && imported.qualifiedName() != null) {
            imports.add(imported.qualifiedName().getText());
        }
        if (node instanceof AxolotlParser.UnaryExpressionContext unary && unary.BANG() != null
                && unary.prefixExpression() instanceof AxolotlParser.PostfixAltContext alt) {
            // The call under a `!` is never rewritten as if it stood alone, whether or not this rewrite is made.
            consumed.add(alt.postfixExpression());
            equalsSite(unary, alt.postfixExpression(), true);
        } else if (node instanceof AxolotlParser.PostfixExpressionContext postfix) {
            if (!consumed.contains(postfix)) {
                equalsSite(postfix, postfix, false);
            }
            readSites(postfix);
        } else if (node instanceof AxolotlParser.CountStatementContext count) {
            countSite(count);
        } else if (node instanceof AxolotlParser.GenericConstructorContext creation) {
            diamondSite(creation);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            walk(node.getChild(i));
        }
    }

    // ---- Box<>(x) to Box(x)

    private void diamondSite(AxolotlParser.GenericConstructorContext creation) {
        AxolotlParser.TypeArgsContext arguments = creation.typeArgs();
        if (!arguments.type().isEmpty() || creation.LBRACE() != null || !source(arguments).equals("<>")) {
            return;
        }
        sites.add(site(Kind.DIAMOND, "", arguments.getStart(), creation, end(arguments.getStop()), 0,
                List.of(new Edit(start(arguments), end(arguments), ""))));
    }

    // ---- this == other to this === other

    private void walkEquals(ParseTree node, boolean inEquals) {
        boolean inside = inEquals || node instanceof AxolotlParser.FunctionDeclContext function
                && function.identifier().getText().equals("equals") && function.param().size() == 1;
        if (inside && node instanceof AxolotlParser.EqualityContext equality) {
            identitySites(equality);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            walkEquals(node.getChild(i), inside);
        }
    }

    private void identitySites(AxolotlParser.EqualityContext equality) {
        List<AxolotlParser.ComparisonContext> operands = equality.comparison();
        List<Token> operators = new ArrayList<>();
        for (int i = 1; i < equality.getChildCount(); i += 2) {
            operators.add(((TerminalNode) equality.getChild(i)).getSymbol());
        }
        for (int i = 0; i < operators.size(); i++) {
            Token operator = operators.get(i);
            boolean leftThis = i == 0 && isThis(operands.get(0));
            if ((operator.getType() == AxolotlParser.EQ || operator.getType() == AxolotlParser.NEQ)
                    && (leftThis || isThis(operands.get(i + 1)))) {
                sites.add(site(Kind.IDENTITY, "", operator, equality, end(operator), 0,
                        List.of(new Edit(end(operator) - 1, end(operator), operator.getText().substring(1) + "="))));
            }
        }
    }

    /** Follow only grammar wrappers and parentheses; member calls and operators are not `this`. */
    private static boolean isThis(ParseTree node) {
        while (true) {
            if (node instanceof AxolotlParser.NamePrimaryContext name) {
                return name.identifier().getText().equals("this");
            }
            if (node instanceof AxolotlParser.ParenPrimaryContext paren) {
                node = paren.expression();
            } else if (node.getChildCount() == 1) {
                node = node.getChild(0);
            } else {
                return false;
            }
        }
    }

    // ---- p.x() to p.x

    private void readSites(AxolotlParser.PostfixExpressionContext postfix) {
        List<AxolotlParser.PostfixSuffixContext> suffixes = postfix.postfixSuffix();
        for (int i = 0; i + 1 < suffixes.size(); i++) {
            if (suffixes.get(i) instanceof AxolotlParser.MemberSuffixContext member
                    && suffixes.get(i + 1) instanceof AxolotlParser.CallSuffixContext call
                    && call.arguments() == null && call.spread() == null && readNames.contains(member.identifier().getText())) {
                Token name = member.identifier().getStart();
                if (text.substring(end(name), end(call.RPAREN().getSymbol())).equals("()")) {
                    sites.add(site(Kind.READ, name.getText(), name, postfix, end(call.RPAREN().getSymbol()), 0,
                            List.of(new Edit(end(name), end(call.RPAREN().getSymbol()), ""))));
                }
            }
        }
    }

    // ---- a.equals(b) and Objects.equals(a, b) to a == b

    /** node is the call, or the `!` before it; the call must be the last thing its postfix expression does. */
    private void equalsSite(ParserRuleContext node, AxolotlParser.PostfixExpressionContext postfix, boolean negated) {
        List<AxolotlParser.PostfixSuffixContext> suffixes = postfix.postfixSuffix();
        int last = suffixes.size() - 2;
        if (last < 0 || !(suffixes.get(last) instanceof AxolotlParser.MemberSuffixContext member)
                || !(suffixes.get(last + 1) instanceof AxolotlParser.CallSuffixContext call)
                || !member.identifier().getText().equals("equals") || member.DOT() == null
                || call.arguments() == null || call.spread() != null || !call.COMMA().isEmpty()
                || !call.arguments().argumentLabel().isEmpty()) {
            return;
        }
        for (int i = 0; i < last; i++) {
            // `x?.y.equals(z)` ends at null when x is null; `x?.y == z` would not.
            if (suffixes.get(i) instanceof AxolotlParser.MemberSuffixContext before && before.SAFE_DOT() != null) {
                return;
            }
        }
        List<AxolotlParser.ExpressionContext> args = call.arguments().expression();
        Token lparen = call.LPAREN().getSymbol();
        Token rparen = call.RPAREN().getSymbol();
        boolean wrapNode = !standsAlone(node);
        boolean objects = objectsReceiver(postfix, last);
        Site made = args.size() == 1 && !objects
                ? receiverEquals(node, postfix, member, args.getFirst(), lparen, rparen, negated, wrapNode)
                : args.size() == 2 && objects ? objectsEquals(node, postfix, args.get(0), args.get(1), lparen, rparen, negated, wrapNode)
                : null;
        if (made != null) {
            sites.add(made);
        }
    }

    /** Whether the suffixes before the last member name `Objects` of java.util: `Objects` imported, or `java.util.Objects`. */
    private boolean objectsReceiver(AxolotlParser.PostfixExpressionContext postfix, int last) {
        if (!(postfix.primary() instanceof AxolotlParser.NamePrimaryContext name)) {
            return false;
        }
        String first = name.identifier().getText();
        List<AxolotlParser.PostfixSuffixContext> suffixes = postfix.postfixSuffix();
        if (last == 0) {
            return first.equals("Objects") && imports.contains("java.util.Objects");
        }
        return last == 2 && first.equals("java") && plainMember(suffixes.get(0), "util") && plainMember(suffixes.get(1), "Objects");
    }

    private static boolean plainMember(AxolotlParser.PostfixSuffixContext suffix, String name) {
        return suffix instanceof AxolotlParser.MemberSuffixContext member && member.DOT() != null
                && member.identifier().getText().equals(name);
    }

    private Site receiverEquals(ParserRuleContext node, AxolotlParser.PostfixExpressionContext postfix,
                                AxolotlParser.MemberSuffixContext member, AxolotlParser.ExpressionContext arg, Token lparen,
                                Token rparen, boolean negated, boolean wrapNode) {
        Token dot = member.DOT().getSymbol();
        if (!text.substring(start(dot), end(lparen)).equals(".equals(") || startsLine(start(dot))) {
            return null;
        }
        if (!blank(end(lparen), start(arg)) || !blank(end(arg), start(rparen))) {
            return null;
        }
        boolean wrapArg = !tight(arg);
        List<Edit> edits = new ArrayList<>();
        int nodeStart = start(node);
        String opening = wrapNode ? "(" : "";
        if (negated) {
            if (!blank(end(node.getStart()), start(postfix))) {
                return null;
            }
            edits.add(new Edit(nodeStart, start(postfix), opening));
        } else if (wrapNode) {
            edits.add(new Edit(nodeStart, nodeStart, opening));
        }
        int gap = start(dot);
        while (gap > 0 && (text.charAt(gap - 1) == ' ' || text.charAt(gap - 1) == '\t')) {
            gap--;
        }
        edits.add(new Edit(gap, start(arg), (negated ? " != " : " == ") + (wrapArg ? "(" : "")));
        edits.add(new Edit(end(arg), end(rparen), (wrapArg ? ")" : "") + (wrapNode ? ")" : "")));
        return site(Kind.EQUALS, "", node.getStart(), node, end(rparen), 0, edits);
    }

    private Site objectsEquals(ParserRuleContext node, AxolotlParser.PostfixExpressionContext postfix,
                               AxolotlParser.ExpressionContext a, AxolotlParser.ExpressionContext b, Token lparen, Token rparen,
                               boolean negated, boolean wrapNode) {
        if (!OBJECTS_EQUALS.matcher(text.substring(start(postfix), end(lparen))).matches() || !blank(end(lparen), start(a))
                || !COMMA_GLUE.matcher(text.substring(end(a), start(b))).matches() || !blank(end(b), start(rparen))
                || negated && !blank(end(node.getStart()), start(postfix))) {
            return null;
        }
        boolean wrapA = !tight(a);
        boolean wrapB = !tight(b);
        List<Edit> edits = new ArrayList<>();
        edits.add(new Edit(start(node), start(a), (wrapNode ? "(" : "") + (wrapA ? "(" : "")));
        edits.add(new Edit(end(a), start(b), (wrapA ? ")" : "") + (negated ? " != " : " == ") + (wrapB ? "(" : "")));
        edits.add(new Edit(end(b), end(rparen), (wrapB ? ")" : "") + (wrapNode ? ")" : "")));
        return site(Kind.OBJECTS, "", node.getStart(), node, end(rparen), 0, edits);
    }

    /**
     * Whether the expression can stand where an operand of {@code ==} is: not a pipe, {@code ?:}, {@code ||}, {@code &&}, comparison, {@code is}, or a
     * {@code try}, {@code attempt}, {@code throw}, lambda, {@code when} or {@code if}, which {@code ==} would read differently.
     */
    private static boolean tight(AxolotlParser.ExpressionContext e) {
        if (!e.PIPE().isEmpty() || e.ELVIS() != null || e.disjunction().conjunction().size() > 1) {
            return false;
        }
        var conjunction = e.disjunction().conjunction(0);
        if (conjunction.equality().size() > 1 || conjunction.equality(0).comparison().size() > 1) {
            return false;
        }
        var comparison = conjunction.equality(0).comparison(0);
        if (comparison.isCheck().size() > 1 || comparison.isCheck(0).IS() != null || comparison.isCheck(0).elvis().additive().size() > 1) {
            return false;
        }
        for (var multiplicative : comparison.isCheck(0).elvis().additive(0).multiplicative()) {
            for (var prefix : multiplicative.prefixExpression()) {
                if (!(prefix instanceof AxolotlParser.UnaryExpressionContext)
                        && !(prefix instanceof AxolotlParser.PostfixAltContext alt && plainPrimary(alt))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean plainPrimary(AxolotlParser.PostfixAltContext alt) {
        var primary = alt.postfixExpression().primary();
        return !(primary instanceof AxolotlParser.LambdaPrimaryContext || primary instanceof AxolotlParser.WhenPrimaryContext
                || primary instanceof AxolotlParser.IfPrimaryContext);
    }

    /** Whether `a == b` in place of the node needs no parentheses around it: it is no operand of anything tighter. */
    private static boolean standsAlone(ParserRuleContext node) {
        ParserRuleContext child = node;
        for (ParserRuleContext parent = node.getParent(); parent != null; child = parent, parent = parent.getParent()) {
            switch (parent) {
                case AxolotlParser.PostfixAltContext ignored -> { }
                case AxolotlParser.MultiplicativeContext m -> {
                    if (m.prefixExpression().size() > 1) {
                        return false;
                    }
                }
                case AxolotlParser.AdditiveContext a -> {
                    if (a.multiplicative().size() > 1) {
                        return false;
                    }
                }
                case AxolotlParser.ElvisContext e -> {
                    if (e.additive().size() > 1) {
                        return false;
                    }
                }
                case AxolotlParser.IsCheckContext c -> {
                    if (c.IS() != null) {
                        return false;
                    }
                }
                case AxolotlParser.ComparisonContext c -> {
                    if (c.isCheck().size() > 1) {
                        return false;
                    }
                }
                case AxolotlParser.EqualityContext q -> {
                    if (q.comparison().size() > 1) {
                        return false;
                    }
                }
                case AxolotlParser.ConjunctionContext ignored -> {
                    return true;
                }
                case AxolotlParser.DisjunctionContext ignored -> {
                    return true;
                }
                case AxolotlParser.ExpressionContext x -> {
                    return child != x.additive();
                }
                default -> {
                    return false;
                }
            }
        }
        return false;
    }

    // ---- for (i in a downTo b step s)

    private void countSite(AxolotlParser.CountStatementContext count) {
        String kind = count.countKind().getText();
        AxolotlParser.CountStepContext step = count.countStep();
        if (!kind.equals("downTo") && step == null) {
            return;
        }
        String variable = count.identifier().getText();
        String counter = COUNTERS.stream().filter(name -> !words().contains(name)).findFirst().orElse(null);
        if (counter == null) {
            return;
        }
        CountingRewrite.Plan plan = CountingRewrite.plan(variable, counter, source(count.expression(0)), kind,
                source(count.expression(1)), step == null ? null : source(step.expression()));
        Token open = count.block().getStart();
        List<AxolotlParser.StatementContext> body = count.block().statement();
        int afterOpen = end(open);
        int lineEnd = text.indexOf('\n', afterOpen);
        boolean newline = lineEnd >= 0 && blank(afterOpen, lineEnd);
        String declaration = "val " + variable + " = " + plan.value();
        Edit inserted;
        int insertedAfter = 0;
        if (newline) {
            String indent = body.isEmpty() ? lineIndent(start(count.getStart())) + "    " : lineIndent(start(body.getFirst().getStart()));
            if (!body.isEmpty() && body.getFirst().getStart().getLine() == open.getLine()) {
                return;
            }
            inserted = new Edit(lineEnd, lineEnd, "\n" + indent + declaration);
            insertedAfter = open.getLine();
        } else if (!body.isEmpty() && body.getFirst().getStart().getLine() == open.getLine()) {
            inserted = new Edit(afterOpen, afterOpen, " " + declaration + ";");
        } else {
            return;
        }
        Edit header = new Edit(start(count.identifier().getStart()), start(count.RPAREN().getSymbol()), plan.header());
        sites.add(site(Kind.COUNT, "", count.getStart(), count, afterOpen, insertedAfter,
                List.of(header, inserted)));
    }

    /** Every name written in the file, so that the new counter takes none that code could mean. */
    private Set<String> words() {
        if (words == null) {
            words = new HashSet<>();
            for (Token token : tokens) {
                if (token.getType() == AxolotlParser.IDENTIFIER) {
                    words.add(token.getText());
                }
            }
        }
        return words;
    }

    private String source(ParserRuleContext context) {
        return text.substring(start(context), end(context));
    }

    private String lineIndent(int offset) {
        int lineStart = text.lastIndexOf('\n', offset - 1) + 1;
        int i = lineStart;
        while (i < text.length() && (text.charAt(i) == ' ' || text.charAt(i) == '\t')) {
            i++;
        }
        return text.substring(lineStart, i);
    }

    // ---- positions

    private Site site(Kind kind, String name, Token at, ParserRuleContext node, int endOffset, int insertedAfter, List<Edit> edits) {
        int lastLine = Math.max(lineOf(endOffset), at.getLine());
        return new Site(kind, name, at.getLine(), at.getCharPositionInLine() + 1, start(node), end(node), statementStart(node), lastLine,
                outermostStatementStart(node), insertedAfter, edits);
    }

    /** The line of an offset, from 1. */
    private int lineOf(int offset) {
        if (lineStarts == null) {
            List<Integer> starts = new ArrayList<>(List.of(0));
            for (int i = text.indexOf('\n'); i >= 0; i = text.indexOf('\n', i + 1)) {
                starts.add(i + 1);
            }
            lineStarts = starts.stream().mapToInt(Integer::intValue).toArray();
        }
        int index = java.util.Arrays.binarySearch(lineStarts, offset);
        return index >= 0 ? index + 1 : -index - 1;
    }

    /** The first line of the nearest statement or declaration around the node. */
    private static int statementStart(ParserRuleContext node) {
        for (ParserRuleContext c = node; c != null; c = c.getParent()) {
            if (isStatement(c)) {
                return c.getStart().getLine();
            }
        }
        return node.getStart().getLine();
    }

    /** The first line of the outermost statement of the function around the node, or of the declaration without one. */
    private static int outermostStatementStart(ParserRuleContext node) {
        int line = -1;
        for (ParserRuleContext c = node; c != null; c = c.getParent()) {
            if (isStatement(c) && !(c instanceof AxolotlParser.FunctionBodyContext)) {
                line = c.getStart().getLine();
            }
            if (isDeclaration(c)) {
                return line > 0 ? line : c.getStart().getLine();
            }
        }
        return line > 0 ? line : node.getStart().getLine();
    }

    private static boolean isStatement(ParserRuleContext c) {
        return c instanceof AxolotlParser.StatementContext || c instanceof AxolotlParser.ValDeclContext
                || c instanceof AxolotlParser.VarDeclContext || c instanceof AxolotlParser.FunctionBodyContext
                || c instanceof AxolotlParser.WhenArmContext;
    }

    private static boolean isDeclaration(ParserRuleContext c) {
        return c instanceof AxolotlParser.FunctionDeclContext || c instanceof AxolotlParser.InterfaceMethodContext
                || c instanceof AxolotlParser.ConstructorDeclContext || c instanceof AxolotlParser.PropertyMemberContext
                || c instanceof AxolotlParser.LateMemberContext || c instanceof AxolotlParser.InitBlockContext
                || c instanceof AxolotlParser.TopLevelContext || c instanceof AxolotlParser.EnumConstantContext;
    }

    private boolean startsLine(int offset) {
        int i = offset - 1;
        while (i >= 0 && (text.charAt(i) == ' ' || text.charAt(i) == '\t')) {
            i--;
        }
        return i < 0 || text.charAt(i) == '\n';
    }

    /** Whether only spaces and tabs stand between the offsets. */
    private boolean blank(int from, int to) {
        return from <= to && BLANK.matcher(text.substring(from, to)).matches();
    }

    private int offset(int codePointIndex) {
        return wide ? text.offsetByCodePoints(0, codePointIndex) : codePointIndex;
    }

    private int start(Token token) {
        return offset(token.getStartIndex());
    }

    private int end(Token token) {
        return offset(token.getStopIndex() + 1);
    }

    private int start(ParserRuleContext context) {
        return start(context.getStart());
    }

    private int end(ParserRuleContext context) {
        return end(context.getStop());
    }
}
