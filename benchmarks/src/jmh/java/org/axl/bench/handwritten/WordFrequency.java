package org.axl.bench.handwritten;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class WordFrequency {

    private WordFrequency() {}

    /** The sum over the words of more than two letters, in lower case, of their count times their length. */
    public static long run(String text) {
        List<String> words = java.util.Arrays.asList(text.split(" ")).stream()
            .map(String::toLowerCase)
            .filter(w -> w.length() > 2)
            .toList();
        Map<String, Integer> counts = new HashMap<>();
        for (String word : words) {
            counts.put(word, counts.getOrDefault(word, 0) + 1);
        }
        long total = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            total += entry.getValue() * entry.getKey().length();
        }
        return total;
    }

    /** The same with a loop in place of the stream, as a hand-written count usually is. */
    public static long runLoop(String text) {
        Map<String, Integer> counts = new HashMap<>();
        for (String raw : text.split(" ")) {
            String word = raw.toLowerCase();
            if (word.length() > 2) {
                counts.put(word, counts.getOrDefault(word, 0) + 1);
            }
        }
        long total = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            total += entry.getValue() * entry.getKey().length();
        }
        return total;
    }
}
