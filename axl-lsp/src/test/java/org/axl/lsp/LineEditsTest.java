package org.axl.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;
import org.junit.jupiter.api.Test;

class LineEditsTest {

    @Test
    void givesNoEditForEqualTexts() {
        assertEquals(List.of(), LineEdits.between("a\nb\n", "a\nb\n"));
    }

    @Test
    void replacesOnlyTheChangedLine() {
        assertEquals(List.of(new TextEdit(new Range(new Position(1, 0), new Position(2, 0)), "B\n")),
                LineEdits.between("a\nb\nc\n", "a\nB\nc\n"));
    }

    @Test
    void insertsAndDeletesLines() {
        assertEquals(List.of(new TextEdit(new Range(new Position(1, 0), new Position(1, 0)), "x\ny\n")),
                LineEdits.between("a\nb\n", "a\nx\ny\nb\n"));
        assertEquals(List.of(new TextEdit(new Range(new Position(1, 0), new Position(3, 0)), "")),
                LineEdits.between("a\nx\ny\nb\n", "a\nb\n"));
    }

    @Test
    void keepsTheLinesBetweenTwoDistantChanges() {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < 3000; i++) {
            lines.add("line " + i);
        }
        String before = String.join("\n", lines) + "\n";
        lines.set(10, "changed");
        lines.set(2990, "changed too");
        String after = String.join("\n", lines) + "\n";

        List<TextEdit> edits = LineEdits.between(before, after);

        assertEquals(List.of(new Range(new Position(10, 0), new Position(11, 0)), new Range(new Position(2990, 0), new Position(2991, 0))),
                edits.stream().map(TextEdit::getRange).toList());
    }

    @Test
    void endsAtTheEndOfATextWithoutAFinalNewline() {
        assertEquals(List.of(new TextEdit(new Range(new Position(1, 0), new Position(1, 1)), "c\n")),
                LineEdits.between("a\nb", "a\nc\n"));
        assertEquals(List.of(new TextEdit(new Range(new Position(1, 0), new Position(2, 0)), "b")),
                LineEdits.between("a\nb\n", "a\nb"));
    }

    @Test
    void countsCarriageReturnsAsLineEnds() {
        assertEquals(List.of(new TextEdit(new Range(new Position(1, 0), new Position(2, 0)), "X\r\n")),
                LineEdits.between("a\r\nb\r\nc", "a\r\nX\r\nc"));
    }

    @Test
    void replacesTheMiddleInOneEditWhenTheTextsDifferInTooManyLines() {
        List<String> before = new ArrayList<>();
        List<String> after = new ArrayList<>();
        for (int i = 0; i < 3000; i++) {
            before.add("old " + i);
            after.add("new " + i);
        }
        before.addFirst("same");
        after.addFirst("same");

        List<TextEdit> edits = LineEdits.between(String.join("\n", before) + "\n", String.join("\n", after) + "\n");

        assertEquals(1, edits.size());
        assertEquals(new Range(new Position(1, 0), new Position(3001, 0)), edits.getFirst().getRange());
    }

    @Test
    void editsAddUpToTheNewTextOfRandomTexts() {
        Random random = new Random(7);
        for (int round = 0; round < 500; round++) {
            String before = randomText(random);
            String after = randomText(random);
            assertEquals(after, apply(before, LineEdits.between(before, after)), "from " + before.replace("\n", "|") + " to "
                    + after.replace("\n", "|"));
        }
    }

    private static String randomText(Random random) {
        StringBuilder text = new StringBuilder();
        int lines = random.nextInt(8);
        for (int i = 0; i < lines; i++) {
            text.append((char) ('a' + random.nextInt(3)));
            text.append(random.nextInt(5) == 0 ? "\r\n" : "\n");
        }
        if (random.nextBoolean() && lines > 0) {
            text.append('z');
        }
        return text.toString();
    }

    /** Applies the edits, last first so that the positions stay valid. */
    private static String apply(String text, List<TextEdit> edits) {
        String result = text;
        for (TextEdit edit : edits.stream().sorted(Comparator.comparing((TextEdit e) -> e.getRange().getStart().getLine())
                .thenComparing(e -> e.getRange().getStart().getCharacter()).reversed()).toList()) {
            int start = offset(result, edit.getRange().getStart());
            int end = offset(result, edit.getRange().getEnd());
            result = result.substring(0, start) + edit.getNewText() + result.substring(end);
        }
        return result;
    }

    private static int offset(String text, Position position) {
        int line = 0;
        int i = 0;
        while (line < position.getLine()) {
            char c = text.charAt(i++);
            if (c == '\n' || c == '\r' && (i >= text.length() || text.charAt(i) != '\n')) {
                line++;
            }
        }
        return i + position.getCharacter();
    }
}
