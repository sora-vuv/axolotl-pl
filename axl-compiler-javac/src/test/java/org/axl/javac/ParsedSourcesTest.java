package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class ParsedSourcesTest {

    @Test
    void parsesAFileAgainOnlyWhenItsTextChanged() {
        var input = new Translation.Input("app/Kept.axl", "/work/app/Kept.axl", "package app\n\nfn one() -> Int = 1\n");
        var first = ParsedSources.parse(input);
        assertNotNull(first.file());
        assertSame(first, ParsedSources.parse(new Translation.Input(input.sourcePath(), input.displayPath(), input.text())));

        var changed = ParsedSources.parse(new Translation.Input(input.sourcePath(), input.displayPath(), "package app\n\nfn one() -> Int = 2\n"));
        assertNotSame(first, changed);
        assertNotSame(first, ParsedSources.parse(input));
    }
}
