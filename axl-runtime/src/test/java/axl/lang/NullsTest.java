package axl.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class NullsTest {

    @Test
    void orEvaluatesFallbackLazily() {
        var calls = new AtomicInteger();
        assertEquals("a", Nulls.or("a", () -> {
            calls.incrementAndGet();
            return "b";
        }));
        assertEquals(0, calls.get());
        assertEquals("b", Nulls.or(null, () -> {
            calls.incrementAndGet();
            return "b";
        }));
        assertEquals(1, calls.get());
    }

    @Test
    void toCharTakesOnlyCharacterCodes() {
        assertEquals('x', Nulls.toChar(120));
        assertEquals(65535, Nulls.toChar(65535));
        assertThrows(IllegalArgumentException.class, () -> Nulls.toChar(-1));
        assertThrows(IllegalArgumentException.class, () -> Nulls.toChar(65536));
    }

    @Test
    void mapSkipsFunctionOnNull() {
        var calls = new AtomicInteger();
        String result = Nulls.<String, String>map(null, s -> {
            calls.incrementAndGet();
            return s.trim();
        });
        assertNull(result);
        assertEquals(0, calls.get());
    }

    @Test
    void mapAppliesFunctionOnValue() {
        assertEquals(3, Nulls.map("abc", String::length));
    }

    @Test
    void nonNullsDropsNulls() {
        assertEquals(List.of("a", "b"), Nulls.nonNulls(Stream.of("a", null, "b")).toList());
    }

    @Test
    void streamTakesCollectionsAndStreams() {
        assertEquals(List.of("a", "b"), Nulls.stream(List.of("a", "b")).toList());
        assertEquals(List.of("a", "b"), Nulls.stream(Stream.of("a", "b")).toList());
    }

    @Test
    void oncePullsOnlyRequestedElementsAndLeavesClosingToTheCaller() {
        var reads = new AtomicInteger();
        var closes = new AtomicInteger();
        try (var rows = Stream.of("a", null, "b").peek(row -> reads.incrementAndGet()).onClose(closes::incrementAndGet)) {
            var items = Nulls.once(rows);
            var it = items.iterator();
            assertEquals(0, reads.get());
            assertEquals("a", it.next());
            assertNull(it.next());
            assertEquals(2, reads.get());
            assertThrows(IllegalStateException.class, items::iterator);
            assertEquals(0, closes.get());
        }
        assertEquals(1, closes.get());
    }

    @Test
    void arrayOfKeepsTheElementClass() {
        Map.Entry<String, Integer>[] entries = Nulls.arrayOf(List.of(Map.entry("a", 1)), Map.Entry.class);
        assertEquals(Map.Entry.class, entries.getClass().getComponentType());
        assertEquals(Map.of("a", 1), Map.ofEntries(entries));
    }

    @Test
    void varargsCopiesTheArray() {
        String[] values = {"a", null};
        List<String> list = Nulls.varargs(values);
        values[0] = "b";
        assertEquals(Arrays.asList("a", null), list);
        assertThrows(UnsupportedOperationException.class, () -> list.add("c"));
        assertEquals(List.of(1, 2), Nulls.varargs(new int[] {1, 2}));
        assertEquals(List.of(true), Nulls.varargs(new boolean[] {true}));
    }

    @Test
    void aNullArrayIsNoValues() {
        assertEquals(List.of(), Nulls.varargs((String[]) null));
        assertEquals(List.of(), Nulls.varargs((int[]) null));
        assertEquals(List.of(), Nulls.varargs((String[]) null, "ids"));
    }

    @Test
    void checkedVarargsNameTheNull() {
        assertEquals(List.of("a"), Nulls.varargs(new String[] {"a"}, "ids"));
        var element = assertThrows(NullPointerException.class, () -> Nulls.varargs(new String[] {"a", null}, "ids"));
        assertTrue(element.getMessage().startsWith("parameter ids[1] of "), element.getMessage());
    }

    @Test
    void lambdaParametersNameTheLambda() {
        java.util.function.Function<String, String> f = s -> Nulls.param(s, "s");
        var failure = assertThrows(NullPointerException.class, () -> f.apply(null));
        assertEquals("parameter s of a lambda in NullsTest.lambdaParametersNameTheLambda must not be null", failure.getMessage());
    }

    @Test
    void elementChecksNameTheNull() {
        Nulls.elements(List.of("a"), "tags");
        var list = assertThrows(NullPointerException.class, () -> Nulls.elements(null, "tags"));
        assertTrue(list.getMessage().startsWith("parameter tags of "), list.getMessage());
        var element = assertThrows(NullPointerException.class, () -> Nulls.elements(Arrays.asList("a", null), "tags"));
        assertTrue(element.getMessage().startsWith("parameter tags[1] of "), element.getMessage());
        Map<String, String> nullValue = new HashMap<>();
        nullValue.put("a", null);
        Nulls.entries(nullValue, "scores", true, false);
        var value = assertThrows(NullPointerException.class, () -> Nulls.entries(nullValue, "scores", false, true));
        assertTrue(value.getMessage().startsWith("parameter scores[a] of "), value.getMessage());
        Map<String, String> nullKey = new HashMap<>();
        nullKey.put(null, "a");
        var key = assertThrows(NullPointerException.class, () -> Nulls.entries(nullKey, "scores", true, true));
        assertTrue(key.getMessage().startsWith("parameter scores of ") && key.getMessage().endsWith(" must not have a null key"),
                key.getMessage());
    }

    @Test
    void spreadMakesAnArrayOfTheInferredClass() {
        String[] strings = Nulls.spread(List.of("a", "b"));
        assertEquals(String.class, strings.getClass().getComponentType());
        assertEquals(List.of("a", "b"), List.of(strings));
        assertEquals(3, Nulls.intArray(List.of(1, 2))[1] + 1);
        assertEquals(2, Nulls.doubleArray(List.of(1.0, 2.0)).length);
    }
}
