package org.axl.compiler.fix;

import java.util.ArrayList;
import java.util.List;

/** The lines that differ between two texts, as runs. */
final class LineDiff {

    private LineDiff() {}

    /**
     * The runs of lines of b that replace runs of a: {aStart, aEnd, bStart, bEnd}, ends exclusive, from 0; null when
     * more than maxEdits lines differ.
     */
    static List<int[]> hunks(String[] a, String[] b, int maxEdits) {
        int prefix = 0;
        while (prefix < a.length && prefix < b.length && a[prefix].equals(b[prefix])) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < a.length - prefix && suffix < b.length - prefix && a[a.length - 1 - suffix].equals(b[b.length - 1 - suffix])) {
            suffix++;
        }
        int n = a.length - prefix - suffix;
        int m = b.length - prefix - suffix;
        List<int[]> hunks = new ArrayList<>();
        if (n == 0 && m == 0) {
            return hunks;
        }
        if (n == m) {
            // The same number of lines in between: runs of lines that differ in place.
            int run = -1;
            for (int i = 0; i <= n; i++) {
                boolean differs = i < n && !a[prefix + i].equals(b[prefix + i]);
                if (differs && run < 0) {
                    run = i;
                } else if (!differs && run >= 0) {
                    hunks.add(new int[] {prefix + run, prefix + i, prefix + run, prefix + i});
                    run = -1;
                }
            }
            return hunks;
        }
        return myers(a, b, prefix, n, m, maxEdits);
    }

    /** The shortest edit script of the n lines of a and the m lines of b from prefix on (Myers, 1986), as runs. */
    private static List<int[]> myers(String[] a, String[] b, int prefix, int n, int m, int maxEdits) {
        int max = Math.min(n + m, maxEdits);
        int middle = max + 1;
        int[] v = new int[2 * max + 3];
        List<int[]> trace = new ArrayList<>();
        int found = -1;
        for (int d = 0; d <= max && found < 0; d++) {
            trace.add(v.clone());
            for (int k = -d; k <= d; k += 2) {
                boolean down = k == -d || (k != d && v[middle + k - 1] < v[middle + k + 1]);
                int x = down ? v[middle + k + 1] : v[middle + k - 1] + 1;
                int y = x - k;
                while (x < n && y < m && a[prefix + x].equals(b[prefix + y])) {
                    x++;
                    y++;
                }
                v[middle + k] = x;
                if (x >= n && y >= m) {
                    found = d;
                    break;
                }
            }
        }
        if (found < 0) {
            return null;
        }
        // The edits from the end back: {kind, line of a, line of b}, a deletion or an insertion at that place.
        List<int[]> edits = new ArrayList<>();
        int x = n;
        int y = m;
        for (int d = found; d > 0; d--) {
            int[] before = trace.get(d);
            int k = x - y;
            int previousK = k == -d || (k != d && before[middle + k - 1] < before[middle + k + 1]) ? k + 1 : k - 1;
            int previousX = before[middle + previousK];
            int previousY = previousX - previousK;
            edits.add(previousK == k + 1 ? new int[] {1, previousX, previousY} : new int[] {0, previousX, previousY});
            x = previousX;
            y = previousY;
        }
        java.util.Collections.reverse(edits);
        List<int[]> hunks = new ArrayList<>();
        int[] open = null;
        for (int[] edit : edits) {
            boolean insertion = edit[0] == 1;
            int aLine = edit[1];
            int bLine = edit[2];
            if (open != null && open[1] == aLine && open[3] == bLine) {
                open[1] += insertion ? 0 : 1;
                open[3] += insertion ? 1 : 0;
            } else {
                open = new int[] {aLine, aLine + (insertion ? 0 : 1), bLine, bLine + (insertion ? 1 : 0)};
                hunks.add(open);
            }
        }
        for (int[] hunk : hunks) {
            hunk[0] += prefix;
            hunk[1] += prefix;
            hunk[2] += prefix;
            hunk[3] += prefix;
        }
        return hunks;
    }
}
