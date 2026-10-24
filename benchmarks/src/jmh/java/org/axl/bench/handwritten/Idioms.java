package org.axl.bench.handwritten;

import axl.lang.Err;
import axl.lang.Ok;
import axl.lang.Result;
import java.util.List;
import java.util.Map;

public final class Idioms {

    private Idioms() {}

    public static int sumDoubled(List<Integer> xs) {
        return xs.stream().mapToInt(x -> x * 2).sum();
    }

    public static double sumDoubles(List<Double> xs) {
        return xs.stream().mapToDouble(Double::doubleValue).reduce(0.0, Double::sum);
    }

    public static int countThrees(Map<String, Integer> counts, List<String> keys) {
        int n = 0;
        for (String key : keys) {
            Integer count = counts.get(key);
            if (count != null && count == 3) {
                n += 1;
            }
        }
        return n;
    }

    public static Result<Integer, String> parseSum(List<String> texts) {
        int total = 0;
        for (String text : texts) {
            Result<Integer, String> parsed = parse(text);
            if (parsed instanceof Err<Integer, String>(var error)) {
                return new Err<>(error);
            }
            total += ((Ok<Integer, String>) parsed).value();
        }
        return new Ok<>(total);
    }

    private static Result<Integer, String> parse(String text) {
        try {
            return new Ok<>(Integer.parseInt(text));
        } catch (NumberFormatException e) {
            return new Err<>("not a number: " + text);
        }
    }

    public static int firstBig(List<List<Integer>> rows) {
        int total = 0;
        for (List<Integer> row : rows) {
            total += row.stream().filter(x -> x > 3).findFirst().orElse(0);
        }
        return total;
    }
}
