package org.axl.compiler.parse;

import java.util.StringJoiner;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CommonTokenFactory;
import org.antlr.v4.runtime.CommonTokenStream;

/** Read just enough of an Axolotl file to locate it in a source tree. */
public final class PackageHeader {
    private PackageHeader() {}

    /** The package name without backticks, or the empty string for a missing or incomplete declaration. */
    public static String name(CharStream input) {
        if (input.LA(1) == '\uFEFF') {
            input.consume();
        }
        var lexer = new AxolotlLexer(input);
        lexer.removeErrorListeners();
        // A streaming reader may release a token's text as soon as the lexer moves past it.
        lexer.setTokenFactory(new CommonTokenFactory(true));
        var tokens = new CommonTokenStream(lexer);
        if (tokens.LA(1) != AxolotlLexer.PACKAGE) {
            return "";
        }
        var name = new StringJoiner(".");
        do {
            tokens.consume(); // package or dot
            if (tokens.LA(1) != AxolotlLexer.IDENTIFIER) {
                return "";
            }
            name.add(tokens.LT(1).getText().replace("`", ""));
            tokens.consume();
        } while (tokens.LA(1) == AxolotlLexer.DOT);
        return name.toString();
    }
}
