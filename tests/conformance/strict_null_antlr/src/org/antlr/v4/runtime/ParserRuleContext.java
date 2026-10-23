package org.antlr.v4.runtime;

import java.util.ArrayList;
import java.util.List;
import org.antlr.v4.runtime.tree.TerminalNode;

public class ParserRuleContext extends RuleContext {

    public Token start;
    public Token stop;

    public Token getStart() {
        return start;
    }

    public Token getStop() {
        return stop;
    }

    public <T extends ParserRuleContext> List<T> getRuleContexts(Class<? extends T> ctxType) {
        return new ArrayList<>();
    }

    public List<TerminalNode> getTokens(int ttype) {
        return new ArrayList<>();
    }

    public <T extends ParserRuleContext> T getRuleContext(Class<? extends T> ctxType, int i) {
        return null;
    }

    public TerminalNode getToken(int ttype, int i) {
        return null;
    }
}
