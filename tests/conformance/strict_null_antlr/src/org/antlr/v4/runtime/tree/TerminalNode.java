package org.antlr.v4.runtime.tree;

import org.antlr.v4.runtime.Token;

public interface TerminalNode {

    Token getSymbol();

    String getText();
}
