package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

@NullMarked public final class Main {
    private Main() {}
    public enum Level { LOW, HIGH }
    public sealed interface Shape {}
    public record Circle(double r) implements Shape {
        /**
         * Returns a copy with {@code r} set to the given value.
         *
         * @param r the new value
         * @return the copy
         */
        public Circle withR(double r) {
            return new Circle(r);
        }
    }
    public record Square(double side) implements Shape {
        /**
         * Returns a copy with {@code side} set to the given value.
         *
         * @param side the new value
         * @return the copy
         */
        public Square withSide(double side) {
            return new Square(side);
        }
    }
    public static final class Alarm {
        public final Level level;
        public final String label;
        public Alarm(Level level) {
            Nulls.param(level, "level");
            this.level = level;
            final var $t1 = switch (level) {
                case Level.LOW -> "low";
                case Level.HIGH -> "high";
            };
            this.label = $t1;
        }
    }
    public static final String top = switch (2) {
        case 1 -> "one";
        default -> "many";
    };
    public static long twice(long n) {
        return n * 2L;
    }
    public static String describe(@Nullable Shape s, long n) {
        final var pre = (s == null ? "none" : switch (s) {
            case Circle s$1 -> "circle " + s$1.r();
            case Square s$2 -> "square";
        });
        final var size = (n > 10L ? "big" : (n > 0L ? "small" : "none"));
        final var $t1 = pre + " " + size + " ";
        final var $e3 = n;
        final var $t2 = switch ($e3 == 0L ? 0 : -1) {
            case 0 -> "zero";
            default -> "some";
        };
        return $t1 + $t2;
    }
    public static void main(String[] args) {
        final var xs = List.of(Level.LOW, Level.HIGH);
        final var names = Nulls.stream(xs).map(Nulls.asGiven(it -> switch (Nulls.box(it)) {
            case Level.LOW -> "low";
            case Level.HIGH -> "high";
        })).toList();
        System.out.println(names);
        Nulls.stream(xs).forEach(it -> {
            switch (Nulls.box(it)) {
                case Level.LOW -> {
                    System.out.println("is low");
                }
                case Level.HIGH -> {
                    System.out.println("is high");
                }
            }
        });
        final var sorted = new ArrayList<Level>(xs);
        sorted.sort((a, b) -> switch (Nulls.box(a)) {
            case Level.LOW -> Integer.valueOf(-1);
            case null, default -> b.compareTo(a);
        });
        System.out.println(sorted);
        final Function<Level, String> code = l -> "level " + switch (Nulls.box(l)) {
            case Level.LOW -> 1;
            case null, default -> 2;
        };
        System.out.println(code.apply(Level.HIGH));
        final var signs = List.of(-1, 0, 1).stream().map(Nulls.nonNull(it -> {
            if (it > 0) {
                return "+";
            } else if (it < 0) {
                return "-";
            } else {
                return "0";
            }
        })).toList();
        System.out.println(signs);
        final var doubled = List.of(1L, 2L, 3L).stream().map(Nulls.asGiven(it -> switch (0) {
            default -> {
                final var $e1 = twice(it);
                yield switch ($e1 == 2L ? 0 : $e1 == 4L ? 1 : -1) {
                    case 0 -> "two";
                    case 1 -> "four";
                    default -> "more";
                };
            }
        })).toList();
        System.out.println(doubled);
        System.out.println(new Alarm(Level.HIGH).label);
        System.out.println(top);
        System.out.println(describe(new Circle(1.0), 12L));
        System.out.println(describe(null, 0L));
        final @Nullable StringBuilder sb = new StringBuilder();
        var count = 2;
        count += 1;
        final var $n1 = sb;
        if ($n1 != null) {
            $n1.append(switch (count) {
                case 3 -> "three";
                default -> "other";
            });
        }
        System.out.println(sb);
        final var $c1 = count;
        final var r = Attempts.attempt(() -> switch ($c1) {
            case 3 -> Integer.parseInt("x");
            default -> 1;
        }, e -> "bad");
        System.out.println(r);
        final var c = count > 2;
        final var bound = (c ? switch (0) {
            default -> {
                final var v$e2 = twice(3L);
                yield switch (v$e2 == 6L ? 0 : -1) {
                    case 0 -> "six " + v$e2;
                    default -> "other";
                };
            }
        } : "none");
        System.out.println(bound);
        System.out.println((count > 2 ? "yes" : "no"));
    }
}
