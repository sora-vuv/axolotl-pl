package org.axl.lsp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;

/**
 * The edits that turn one text into another: the lines that differ, found with Myers' algorithm, so that an editor
 * keeps its cursor, folds and undo stops in the lines that stay. A text that differs in more lines than {@link #MAX_DIFFERENCES}
 * is replaced in one edit from its first changed line to its last.
 */
final class LineEdits {

    private static final int MAX_DIFFERENCES = 2000;

    private LineEdits() {}

    static List<TextEdit> between(String before, String after) {
        if (before.equals(after)) {
            return List.of();
        }
        List<String> a = lines(before);
        List<String> b = lines(after);
        int prefix = 0;
        while (prefix < a.size() && prefix < b.size() && a.get(prefix).equals(b.get(prefix))) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < a.size() - prefix && suffix < b.size() - prefix
                && a.get(a.size() - 1 - suffix).equals(b.get(b.size() - 1 - suffix))) {
            suffix++;
        }
        List<String> oldMiddle = a.subList(prefix, a.size() - suffix);
        List<String> newMiddle = b.subList(prefix, b.size() - suffix);
        List<int[]> matches = matches(oldMiddle, newMiddle);
        List<TextEdit> edits = new ArrayList<>();
        int oldFrom = 0;
        int newFrom = 0;
        for (int[] match : matches) {
            addEdit(edits, before, a.size(), prefix + oldFrom, prefix + match[0], String.join("", newMiddle.subList(newFrom, match[1])));
            oldFrom = match[0] + 1;
            newFrom = match[1] + 1;
        }
        addEdit(edits, before, a.size(), prefix + oldFrom, prefix + oldMiddle.size(), String.join("", newMiddle.subList(newFrom, newMiddle.size())));
        return edits;
    }

    /** The edit that replaces the lines from to to (exclusive) with text, if they or the text are not empty. */
    private static void addEdit(List<TextEdit> edits, String before, int lines, int from, int to, String text) {
        if (from < to || !text.isEmpty()) {
            edits.add(new TextEdit(new Range(startOf(before, lines, from), startOf(before, lines, to)), text));
        }
    }

    /** The position where a line starts; after the last line, the end of the text. */
    private static Position startOf(String text, int lines, int line) {
        return line < lines ? new Position(line, 0) : AxlTextDocumentService.end(text);
    }

    /** The lines of a text with their terminators, `\r\n`, `\n` or `\r`; the last one has none when the text does not end with one. */
    private static List<String> lines(String text) {
        List<String> result = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                result.add(text.substring(start, i + 1));
                start = i + 1;
            }
        }
        if (start < text.length()) {
            result.add(text.substring(start));
        }
        return result;
    }

    /**
     * The pairs of indexes of equal lines, in order, of a longest common subsequence; none when the texts differ in more
     * lines than allowed, which makes the whole middle one edit.
     */
    private static List<int[]> matches(List<String> a, List<String> b) {
        int n = a.size();
        int m = b.size();
        if (n == 0 || m == 0) {
            return List.of();
        }
        int max = Math.min(n + m, MAX_DIFFERENCES);
        int offset = max + 1;
        int[] furthest = new int[2 * max + 3];
        // The furthest points reached before each round, to walk the way back.
        List<int[]> trace = new ArrayList<>();
        int rounds = -1;
        for (int d = 0; d <= max && rounds < 0; d++) {
            trace.add(furthest.clone());
            for (int k = -d; k <= d && rounds < 0; k += 2) {
                int x = down(k, d, furthest, offset) ? furthest[offset + k + 1] : furthest[offset + k - 1] + 1;
                int y = x - k;
                while (x < n && y < m && a.get(x).equals(b.get(y))) {
                    x++;
                    y++;
                }
                furthest[offset + k] = x;
                if (x >= n && y >= m) {
                    rounds = d;
                }
            }
        }
        if (rounds < 0) {
            return List.of();
        }
        List<int[]> result = new ArrayList<>();
        int x = n;
        int y = m;
        for (int d = rounds; d > 0; d--) {
            int k = x - y;
            int[] before = trace.get(d);
            boolean down = down(k, d, before, offset);
            int previousX = before[offset + (down ? k + 1 : k - 1)];
            int previousY = previousX - (down ? k + 1 : k - 1);
            // After the edit, a diagonal of equal lines leads to where this round ended.
            int startX = down ? previousX : previousX + 1;
            int startY = down ? previousY + 1 : previousY;
            for (int i = x - 1, j = y - 1; i >= startX; i--, j--) {
                result.add(new int[] {i, j});
            }
            x = previousX;
            y = previousY;
        }
        for (int i = x - 1; i >= 0; i--) {
            result.add(new int[] {i, i});
        }
        Collections.reverse(result);
        return result;
    }

    /** Whether the path to diagonal k in round d comes from the diagonal above it, by taking a line of the new text. */
    private static boolean down(int k, int d, int[] furthest, int offset) {
        return k == -d || k != d && furthest[offset + k - 1] < furthest[offset + k + 1];
    }
}
