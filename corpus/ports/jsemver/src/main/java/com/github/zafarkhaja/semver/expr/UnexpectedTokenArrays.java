/*
 * The MIT License. Copyright 2012-2024 Zafar Khaja <zafarkhaja@gmail.com>.
 */
package com.github.zafarkhaja.semver.expr;

import java.util.List;

/** Java support for the Axolotl port: the array form of {@link UnexpectedTokenException#expectedTokenTypes()}. */
public interface UnexpectedTokenArrays {

    List<Token.Type> expectedTokenTypes();

    default Token.Type[] getExpectedTokenTypes() {
        return expectedTokenTypes().toArray(new Token.Type[0]);
    }
}
