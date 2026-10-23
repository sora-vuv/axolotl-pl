package grammar;

import java.util.List;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.TerminalNode;

// What ANTLR generates for `expr : term (PLUS term)* NUMBER* ;`.
public class CalcParser extends Parser {

    public static final int PLUS = 1, NUMBER = 2;

    public static class ExprContext extends ParserRuleContext {
        public List<TermContext> term() { return getRuleContexts(TermContext.class); }
        public TermContext term(int i) { return getRuleContext(TermContext.class, i); }
        public List<TerminalNode> NUMBER() { return getTokens(CalcParser.NUMBER); }
        public TerminalNode NUMBER(int i) { return getToken(CalcParser.NUMBER, i); }
        public TerminalNode PLUS() { return getToken(CalcParser.PLUS, 0); }
    }

    public static class TermContext extends ParserRuleContext {}
}
