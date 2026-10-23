package org.axl.compiler.parse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.antlr.v4.runtime.ANTLRErrorListener;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.NoViableAltException;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.RuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.atn.ParserATNSimulator;
import org.antlr.v4.runtime.atn.PredictionMode;
import org.antlr.v4.runtime.tree.ParseTree;

/**
 * The parse of text that SLL prediction alone cannot parse, such as text with syntax errors, with the errors that full
 * LL prediction finds, at a fraction of its cost: LL spends about a second on the 6000 lines of the compiler's
 * Generator.axl, SLL about 40 ms.
 * <p>
 * Where the parse that follows SLL's choice goes on without an error, LL makes the same choice. So prediction is LL
 * only in windows around the errors: from the declaration or member before the one with the error to the first
 * declaration or member after the error that the parser starts out of its recovery. An error outside the windows
 * opens another one and the parse starts again, taking the choices of the run before as long as it follows the same
 * path, so that no stretch is predicted with LL twice; only the run without such an error reaches the listener.
 */
final class WindowedParse {

    // After as many runs, the last one predicts with LL from the first window to the end.
    private static final int MAX_RUNS = 4;

    /** From start, prediction is LL up to the first declaration or member after the token at error. */
    private record Window(int start, int error) {}

    private WindowedParse() {}

    /** failure: what stopped the SLL parse; its context places the first window. */
    static AxolotlParser.CompilationUnitContext parse(CommonTokenStream tokens, ANTLRErrorListener errors, RecognitionException failure) {
        Token offending = failure == null ? null : failure.getOffendingToken();
        if (offending == null || failure.getCtx() == null) {
            return fullParse(tokens, errors);
        }
        List<Window> windows = new ArrayList<>(List.of(new Window(windowStart(failure.getCtx()), offending.getTokenIndex())));
        Choices before = new Choices();
        for (int run = 1; run <= MAX_RUNS; run++) {
            if (run == MAX_RUNS) {
                windows.add(new Window(windows.getFirst().start(), Integer.MAX_VALUE));
            }
            tokens.seek(0);
            var parser = new AxolotlParser(tokens);
            var prediction = new Prediction(parser, windows, before);
            var heard = new Heard(prediction);
            parser.setInterpreter(prediction);
            parser.removeErrorListeners();
            parser.addErrorListener(heard);
            try {
                var tree = parser.compilationUnit();
                heard.replay(errors);
                return tree;
            } catch (OutsideWindows e) {
                windows.add(e.window);
                windows.sort(Comparator.comparingInt(Window::start));
                before = prediction.made;
            }
        }
        return fullParse(tokens, errors);
    }

    private static AxolotlParser.CompilationUnitContext fullParse(CommonTokenStream tokens, ANTLRErrorListener errors) {
        tokens.seek(0);
        var full = new AxolotlParser(tokens);
        full.removeErrorListeners();
        full.addErrorListener(errors);
        return full.compilationUnit();
    }

    /**
     * The first token of the declaration or member before the one at a context, or of the last one of a context between
     * them, in the innermost file, class, data class, enum or interface that has one before it; 0 when none has.
     */
    private static int windowStart(RuleContext at) {
        ParseTree child = null;
        for (RuleContext context = at; context != null; child = context, context = context.getParent()) {
            boolean between = child == null && listsMembers(context);
            if ((between || child != null && isMember(context, child)) && context instanceof ParserRuleContext container
                    && container.children != null) {
                for (int i = between ? container.children.size() - 1 : container.children.indexOf(child) - 1; i >= 0; i--) {
                    if (isMember(container, container.children.get(i))) {
                        return ((ParserRuleContext) container.children.get(i)).getStart().getTokenIndex();
                    }
                }
            }
        }
        return 0;
    }

    /** Whether a child of a context is a declaration of a file or a member of a type. */
    private static boolean isMember(RuleContext context, ParseTree child) {
        return switch (context) {
            case AxolotlParser.CompilationUnitContext ignored -> child instanceof AxolotlParser.TopLevelContext;
            case AxolotlParser.ClassDeclContext ignored -> child instanceof AxolotlParser.ClassMemberContext;
            case AxolotlParser.DataClassDeclContext ignored ->
                    child instanceof AxolotlParser.FunctionDeclContext || child instanceof AxolotlParser.InitBlockContext;
            case AxolotlParser.EnumDeclContext ignored ->
                    child instanceof AxolotlParser.FunctionDeclContext || child instanceof AxolotlParser.EnumConstantContext;
            case AxolotlParser.InterfaceDeclContext ignored ->
                    child instanceof AxolotlParser.FieldContext || child instanceof AxolotlParser.InterfaceMethodContext;
            default -> false;
        };
    }

    /** Whether the rule of a context lists declarations or members, where a prediction is between two of them. */
    private static boolean listsMembers(RuleContext context) {
        return context instanceof AxolotlParser.CompilationUnitContext || context instanceof AxolotlParser.ClassDeclContext
                || context instanceof AxolotlParser.DataClassDeclContext || context instanceof AxolotlParser.EnumDeclContext
                || context instanceof AxolotlParser.InterfaceDeclContext;
    }

    /**
     * The decisions of a run in order: the decision, the alternative predicted or NONE, whether with LL, and for NONE the
     * token where no alternative was left.
     */
    private static final class Choices {

        static final int NONE = -1;

        private final List<int[]> made = new ArrayList<>();

        void add(int decision, int alternative, boolean full, int offending) {
            made.add(new int[] {decision, alternative, full ? 1 : 0, offending});
        }
    }

    /**
     * SLL prediction, and LL in the windows. While a run takes the path of the run before, a decision predicted the same
     * way as there is not predicted again: the same state gives the same choice.
     */
    private static final class Prediction extends ParserATNSimulator {

        private final AxolotlParser parser;
        private final List<Window> windows;
        private final Choices before;
        private final Choices made = new Choices();
        private boolean samePath = true;
        private int next;
        private boolean full;
        // The last token of the windows entered so far, and the last error of this run.
        private int until = -1;
        private int lastError = -1;

        Prediction(AxolotlParser parser, List<Window> windows, Choices before) {
            super(parser, parser.getATN(), AxolotlParser._decisionToDFA, AxolotlParser._sharedContextCache);
            this.parser = parser;
            this.windows = windows;
            this.before = before;
        }

        @Override
        public int adaptivePredict(TokenStream input, int decision, ParserRuleContext outerContext) {
            int index = input.index();
            enter(index);
            if (full && index > until && index > lastError && listsMembers(outerContext)
                    && !parser.getErrorHandler().inErrorRecoveryMode(parser)) {
                full = false;
            }
            int done = made.made.size();
            int[] earlier = samePath && done < before.made.size() ? before.made.get(done) : null;
            samePath = earlier != null && earlier[0] == decision;
            if (samePath && earlier[2] == (full ? 1 : 0)) {
                made.add(decision, earlier[1], full, earlier[3]);
                if (earlier[1] == Choices.NONE) {
                    throw new NoViableAltException(parser, input, input.get(index), input.get(earlier[3]), null, outerContext);
                }
                return earlier[1];
            }
            setPredictionMode(full ? PredictionMode.LL : PredictionMode.SLL);
            try {
                int alternative = super.adaptivePredict(input, decision, outerContext);
                samePath = samePath && earlier[1] == alternative;
                made.add(decision, alternative, full, -1);
                return alternative;
            } catch (NoViableAltException e) {
                int offending = e.getOffendingToken().getTokenIndex();
                samePath = samePath && earlier[1] == Choices.NONE && earlier[3] == offending;
                made.add(decision, Choices.NONE, full, offending);
                throw e;
            }
        }

        /** Predicts with LL from the start of each window up to a position. */
        private void enter(int index) {
            while (next < windows.size() && windows.get(next).start() <= index) {
                full = true;
                until = Math.max(until, windows.get(next).error());
                next++;
            }
        }
    }

    /** An error where prediction was SLL, with the window it needs. */
    private static final class OutsideWindows extends RuntimeException {

        final transient Window window;

        OutsideWindows(Window window) {
            super(null, null, false, false);
            this.window = window;
        }
    }

    /** Keeps the errors of a run until it ends without an error outside the windows. */
    private static final class Heard extends BaseErrorListener {

        private record Error(Recognizer<?, ?> recognizer, Object offendingSymbol, int line, int charPositionInLine, String msg,
                             RecognitionException e) {}

        private final Prediction prediction;
        private final List<Error> errors = new ArrayList<>();

        Heard(Prediction prediction) {
            this.prediction = prediction;
        }

        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line, int charPositionInLine,
                                String msg, RecognitionException e) {
            AxolotlParser parser = prediction.parser;
            int index = offendingSymbol instanceof Token token ? token.getTokenIndex() : parser.getInputStream().index();
            prediction.enter(parser.getInputStream().index());
            if (!prediction.full) {
                throw new OutsideWindows(new Window(windowStart(parser.getContext()), index));
            }
            prediction.lastError = Math.max(prediction.lastError, index);
            errors.add(new Error(recognizer, offendingSymbol, line, charPositionInLine, msg, e));
        }

        void replay(ANTLRErrorListener listener) {
            for (Error error : errors) {
                listener.syntaxError(error.recognizer(), error.offendingSymbol(), error.line(), error.charPositionInLine(), error.msg(),
                        error.e());
            }
        }
    }
}
