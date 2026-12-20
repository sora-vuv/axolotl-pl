package org.axl.bench;

import axl.lang.Nulls;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/** Single constructs of Axolotl (`generated.Idioms`) against the way a Java developer writes them (`handwritten.Idioms`). */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(3)
public class IdiomsBenchmark {

    private List<Integer> ints;
    private List<Double> doubles;
    private Map<String, Integer> counts;
    private List<String> keys;
    private List<String> numbers;
    private List<List<Integer>> rows;
    private final List<List<String>> stops = List.of(List.of("Erin"));
    private final Map<String, List<String>> zones = Map.of("south", List.of("Cork"));

    /** Same record and traversal, with the checks built in each constructor call as before. */
    private record InlineManifest(String route, List<List<String>> stops, Map<String, List<String>> zones,
                                  List<List<String>> notes) {
        InlineManifest {
            Nulls.param(route, "route");
            Nulls.nested(stops, "stops", Nulls.collectionOf(Nulls.collectionOf(Nulls.REQUIRED)));
            Nulls.nested(zones, "zones", Nulls.mapOf(Nulls.REQUIRED, Nulls.collectionOf(Nulls.REQUIRED)));
            if (notes != null) {
                Nulls.elements(notes, "notes");
            }
        }
    }

    @Benchmark
    public Object nestedChecksBefore() {
        return new InlineManifest("R1", stops, zones, null);
    }

    @Benchmark
    public Object nestedChecksAxolotl() {
        return new org.axl.bench.generated.Idioms.Manifest("R1", stops, zones, null);
    }

    @Setup
    public void setUp() {
        Random random = new Random(11);
        ints = new ArrayList<>();
        doubles = new ArrayList<>();
        keys = new ArrayList<>();
        counts = new HashMap<>();
        numbers = new ArrayList<>();
        rows = new ArrayList<>();
        for (int i = 0; i < 100_000; i++) {
            ints.add(1000 + random.nextInt(100_000));
            doubles.add(random.nextDouble());
            keys.add("key" + random.nextInt(1000));
        }
        for (int i = 0; i < 1000; i++) {
            numbers.add(Integer.toString(random.nextInt(100_000)));
            List<Integer> row = new ArrayList<>();
            for (int k = 0; k < 6; k++) {
                row.add(random.nextInt(10));
            }
            rows.add(row);
            counts.put("key" + i, random.nextInt(6));
        }
        if (org.axl.bench.handwritten.Idioms.sumDoubled(ints) != org.axl.bench.generated.Idioms.sumDoubled(ints)
                || org.axl.bench.handwritten.Idioms.sumDoubled(ints) != sumBoxedBefore()
                || chainJava() != chainAxolotl() || chainJava() != chainBoxedBefore()
                || org.axl.bench.handwritten.Idioms.sumDoubles(doubles) != org.axl.bench.generated.Idioms.sumDoubles(doubles)
                || !org.axl.bench.handwritten.Idioms.parseSum(numbers).equals(org.axl.bench.generated.Idioms.parseSum(numbers))
                || org.axl.bench.handwritten.Idioms.firstBig(rows) != org.axl.bench.generated.Idioms.firstBig(rows)
                || org.axl.bench.handwritten.Idioms.firstBig(rows) != firstBoxedTerminal()
                || org.axl.bench.handwritten.Idioms.countThrees(counts, keys) != org.axl.bench.generated.Idioms.countThrees(counts, keys)) {
            throw new IllegalStateException("the two sides disagree");
        }
    }

    @Benchmark
    public int sumJava() {
        return org.axl.bench.handwritten.Idioms.sumDoubled(ints);
    }

    @Benchmark
    public int sumAxolotl() {
        return org.axl.bench.generated.Idioms.sumDoubled(ints);
    }

    /** The previous generated form, kept to measure the cost of boxed map results. */
    @Benchmark
    public int sumBoxedBefore() {
        return ints.stream().map(axl.lang.Nulls.asGiven(x -> x * 2)).mapToInt(Integer::intValue).sum();
    }

    @Benchmark
    public int chainJava() {
        return ints.stream().mapToInt(x -> x * 2).map(x -> x + 1).sum();
    }

    @Benchmark
    public int chainAxolotl() {
        return org.axl.bench.generated.Idioms.sumChained(ints);
    }

    @Benchmark
    public int chainBoxedBefore() {
        return ints.stream().map(axl.lang.Nulls.asGiven(x -> x * 2)).mapToInt(x -> x + 1).sum();
    }

    @Benchmark
    public double sumDoublesJava() {
        return org.axl.bench.handwritten.Idioms.sumDoubles(doubles);
    }

    @Benchmark
    public double sumDoublesAxolotl() {
        return org.axl.bench.generated.Idioms.sumDoubles(doubles);
    }

    @Benchmark
    public int countJava() {
        return org.axl.bench.handwritten.Idioms.countThrees(counts, keys);
    }

    @Benchmark
    public int countAxolotl() {
        return org.axl.bench.generated.Idioms.countThrees(counts, keys);
    }

    @Benchmark
    public Object parseJava() {
        return org.axl.bench.handwritten.Idioms.parseSum(numbers);
    }

    @Benchmark
    public Object parseAxolotl() {
        return org.axl.bench.generated.Idioms.parseSum(numbers);
    }

    @Benchmark
    public int firstJava() {
        return org.axl.bench.handwritten.Idioms.firstBig(rows);
    }

    @Benchmark
    public int firstAxolotl() {
        return org.axl.bench.generated.Idioms.firstBig(rows);
    }

    /** An experimental null-preserving terminal; not emitted by the compiler. */
    @Benchmark
    public int firstBoxedTerminal() {
        int total = 0;
        for (List<Integer> row : rows) {
            total += row.stream().filter(it -> it > 3).map(axl.lang.Nulls::inferred)
                    .findFirst().map(axl.lang.Nulls.Inferred::value).orElse(0);
        }
        return total;
    }
}
