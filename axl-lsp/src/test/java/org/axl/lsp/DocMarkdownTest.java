package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DocMarkdownTest {
    @Test
    void keepsBalancedBlocksAndHtmlInsideInlineCode() {
        assertEquals("Use `if (ready) { run(); }` and `<p>`.",
                DocMarkdown.render("Use {@code if (ready) { run(); }} and {@code <p>}."));
    }

    @Test
    void quotesBacktickIdentifiersAndLiteralMarkdown() {
        assertEquals("Call `` `is`() ``; a \\* b &lt; c &amp; d.",
                DocMarkdown.render("Call {@code `is`()}; {@literal a * b < c & d}."));
    }

    @Test
    void keepsLabelsAndMethodReferencesWithSpaces() {
        assertEquals("Use the parser or `Parser#read(String, Int)`.", DocMarkdown.render(
                "Use {@link Parser#read(String, Int) the parser} or {@link Parser#read(String, Int)}."));
    }

    @Test
    void rendersTypeParametersAndContinuedBlockDescriptions() {
        assertEquals("Creates a value.\n\n**Parameter** `<T>` — its type\ncontinued\n\n**Returns** — the value",
                DocMarkdown.render("Creates a value.\n@param <T> its type\ncontinued\n@return the value"));
    }

    @Test
    void preservesUnsupportedAndUnfinishedTags() {
        assertEquals("{@inheritDoc} and {@code unfinished", DocMarkdown.render("{@inheritDoc} and {@code unfinished"));
        assertEquals("", DocMarkdown.render(null));
    }
}
