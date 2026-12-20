package org.axl.bench;

import axl.lang.Result;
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

/**
 * Five CPU-bound programs, each written twice with the same algorithm and input: by hand in Java (package
 * `handwritten`) and in Axolotl (`src/jmh/axl`, package `generated`, translated by the `translateBenchmarks` task).
 * Both sides must give the same result, which `setUp` checks. Axolotl has no arrays, so the Java side that uses
 * arrays (n-body, fannkuch-redux) also has a variant over the same `List` and `IntBuffer` as the Axolotl side.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(3)
public class ProgramsBenchmark {

    private static final int NBODY_STEPS = 20_000;
    private static final int TREE_DEPTH = 14;
    private static final int FANNKUCH_N = 9;

    private String words;
    private String statements;

    @Setup
    public void setUp() {
        words = generateWords(100_000);
        statements = generateStatements(20_000);
        same(org.axl.bench.handwritten.NBody.run(1000), org.axl.bench.generated.NBody.run(1000), "n-body");
        same(org.axl.bench.handwritten.NBody.runList(1000), org.axl.bench.generated.NBody.run(1000), "n-body list");
        same(org.axl.bench.handwritten.BinaryTrees.run(10), org.axl.bench.generated.BinaryTrees.run(10), "binary-trees");
        same(org.axl.bench.handwritten.Fannkuch.run(8), org.axl.bench.generated.Fannkuch.run(8), "fannkuch-redux");
        same(org.axl.bench.handwritten.Fannkuch.runBuffer(8), org.axl.bench.generated.Fannkuch.run(8), "fannkuch-redux buffer");
        same(org.axl.bench.handwritten.WordFrequency.run(words), org.axl.bench.generated.WordFrequency.run(words), "word-frequency");
        same(org.axl.bench.handwritten.WordFrequency.runLoop(words), org.axl.bench.generated.WordFrequency.run(words), "word-frequency loop");
        Result<Long, String> scanned = org.axl.bench.handwritten.Scanner.run(statements);
        if (!scanned.isOk()) {
            throw new IllegalStateException("scanner: " + scanned);
        }
        same(scanned, org.axl.bench.generated.Scanner.run(statements), "scanner");
    }

    private static void same(Object java, Object axolotl, String program) {
        if (!java.equals(axolotl)) {
            throw new IllegalStateException(program + ": Java gives " + java + ", Axolotl " + axolotl);
        }
    }

    /** Words of 1 to 8 letters from a vocabulary of 2000, some capitalized, separated by one space. */
    private static String generateWords(int count) {
        Random random = new Random(42);
        String[] vocabulary = new String[2000];
        for (int i = 0; i < vocabulary.length; i++) {
            StringBuilder word = new StringBuilder();
            int length = 1 + random.nextInt(8);
            for (int k = 0; k < length; k++) {
                word.append((char) ('a' + random.nextInt(26)));
            }
            vocabulary[i] = random.nextInt(4) == 0 ? word.substring(0, 1).toUpperCase() + word.substring(1) : word.toString();
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                text.append(' ');
            }
            text.append(vocabulary[(int) Math.abs(random.nextGaussian() * 400) % vocabulary.length]);
        }
        return text.toString();
    }

    /** Statements such as `12 + 3 * 45 - 6;`. */
    private static String generateStatements(int count) {
        Random random = new Random(7);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            int terms = 2 + random.nextInt(4);
            for (int t = 0; t < terms; t++) {
                if (t > 0) {
                    text.append(random.nextBoolean() ? " + " : " - ");
                }
                int factors = 1 + random.nextInt(3);
                for (int f = 0; f < factors; f++) {
                    if (f > 0) {
                        text.append(" * ");
                    }
                    text.append(random.nextInt(10_000));
                }
            }
            text.append("; ");
        }
        return text.toString();
    }

    @Benchmark
    public double nbodyJava() {
        return org.axl.bench.handwritten.NBody.run(NBODY_STEPS);
    }

    @Benchmark
    public double nbodyAxolotl() {
        return org.axl.bench.generated.NBody.run(NBODY_STEPS);
    }

    @Benchmark
    public double nbodyJavaList() {
        return org.axl.bench.handwritten.NBody.runList(NBODY_STEPS);
    }

    @Benchmark
    public long binaryTreesJava() {
        return org.axl.bench.handwritten.BinaryTrees.run(TREE_DEPTH);
    }

    @Benchmark
    public long binaryTreesAxolotl() {
        return org.axl.bench.generated.BinaryTrees.run(TREE_DEPTH);
    }

    @Benchmark
    public long fannkuchJava() {
        return org.axl.bench.handwritten.Fannkuch.run(FANNKUCH_N);
    }

    @Benchmark
    public long fannkuchJavaBuffer() {
        return org.axl.bench.handwritten.Fannkuch.runBuffer(FANNKUCH_N);
    }

    @Benchmark
    public long fannkuchAxolotl() {
        return org.axl.bench.generated.Fannkuch.run(FANNKUCH_N);
    }

    @Benchmark
    public long wordFrequencyJava() {
        return org.axl.bench.handwritten.WordFrequency.run(words);
    }

    @Benchmark
    public long wordFrequencyJavaLoop() {
        return org.axl.bench.handwritten.WordFrequency.runLoop(words);
    }

    @Benchmark
    public long wordFrequencyAxolotl() {
        return org.axl.bench.generated.WordFrequency.run(words);
    }

    @Benchmark
    public Result<Long, String> scannerJava() {
        return org.axl.bench.handwritten.Scanner.run(statements);
    }

    @Benchmark
    public Result<Long, String> scannerAxolotl() {
        return org.axl.bench.generated.Scanner.run(statements);
    }
}
