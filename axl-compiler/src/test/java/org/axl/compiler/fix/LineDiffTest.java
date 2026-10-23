package org.axl.compiler.fix;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class LineDiffTest {

    private static String[] lines(String text) {
        return text.isEmpty() ? new String[0] : text.split(",", -1);
    }

    private static List<String> hunks(String a, String b) {
        List<int[]> hunks = LineDiff.hunks(lines(a), lines(b), 100);
        return hunks == null ? null : hunks.stream().map(h -> h[0] + "-" + h[1] + ">" + h[2] + "-" + h[3]).toList();
    }

    @Test
    void findsNoHunkInEqualTexts() {
        assertEquals(List.of(), hunks("a,b,c", "a,b,c"));
        assertEquals(List.of(), hunks("", ""));
    }

    @Test
    void findsRunsOfLinesThatChangeInPlace() {
        assertEquals(List.of("1-2>1-2"), hunks("a,b,c", "a,x,c"));
        assertEquals(List.of("0-1>0-1", "2-4>2-4"), hunks("a,b,c,d,e", "x,b,y,z,e"));
    }

    @Test
    void findsInsertedAndDeletedLines() {
        assertEquals(List.of("1-1>1-2"), hunks("a,c", "a,b,c"));
        assertEquals(List.of("1-2>1-1"), hunks("a,b,c", "a,c"));
        assertEquals(List.of("0-0>0-1", "3-3>4-5"), hunks("a,b,c", "x,a,b,c,y"));
        assertEquals(List.of("0-3>0-0"), hunks("a,b,c", ""));
        assertEquals(List.of("0-0>0-3"), hunks("", "a,b,c"));
    }

    @Test
    void findsAReplacementThatChangesTheNumberOfLines() {
        assertEquals(List.of("1-3>1-2"), hunks("a,b,c,d", "a,x,d"));
        assertEquals(List.of("1-2>1-4", "5-6>7-7"), hunks("a,b,c,d,e,f,g", "a,x,y,z,c,d,e,g"));
    }

    @Test
    void agreesWithTheLinesItKeeps() {
        String[] a = lines("a,b,c,d,e,f,g,h");
        String[] b = lines("a,c,d,x,e,f,y,z,g,h");
        StringBuilder rebuilt = new StringBuilder();
        int at = 0;
        for (int[] h : LineDiff.hunks(a, b, 100)) {
            for (int i = at; i < h[0]; i++) {
                rebuilt.append(a[i]).append(',');
            }
            for (int i = h[2]; i < h[3]; i++) {
                rebuilt.append(b[i]).append(',');
            }
            at = h[1];
        }
        for (int i = at; i < a.length; i++) {
            rebuilt.append(a[i]).append(',');
        }
        assertEquals(String.join(",", b) + ",", rebuilt.toString());
    }

    @Test
    void givesUpWhenTooManyLinesDiffer() {
        assertNull(LineDiff.hunks(lines("a,b,c,d,e,f"), lines("v,w,x,y"), 3));
        assertArrayEquals(new int[] {0, 6, 0, 4}, LineDiff.hunks(lines("a,b,c,d,e,f"), lines("v,w,x,y"), 100).getFirst());
    }
}
