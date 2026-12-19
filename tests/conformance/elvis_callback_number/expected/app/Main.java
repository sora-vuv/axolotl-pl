package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import lib.Box;

@NullMarked public final class Main {
    private Main() {}
    public static int length(boolean present) {
        return Nulls.or(switch (0) { default -> { final var $t1 = Box.read(present, it -> it.length()); yield $t1; } }, -1);
    }
    public static long count(boolean present) {
        return Nulls.or(switch (0) { default -> { final var $t1 = Box.read(present, s -> Long.parseLong(s)); yield $t1; } }, -1);
    }
    public static float part(boolean present) {
        return Nulls.or(switch (0) { default -> { final var $t1 = Box.read(present, s -> 0.5f); yield $t1; } }, 0);
    }
    public static double rate(boolean present) {
        return Nulls.or(switch (0) { default -> { final var $t1 = Box.read(present, s -> 1.25); yield $t1; } }, -1);
    }
    public static int parse(boolean present) {
        return Nulls.or(switch (0) { default -> { final var $t1 = (Box.read(present, Integer::parseInt)); yield $t1; } }, 0);
    }
    public static int size(String text) {
        Nulls.param(text, "text");
        return 7 + Nulls.or(switch (0) { default -> { final var $t1 = text.transform(it -> it.length()); yield $t1; } }, 0);
    }
    public static long missing() {
        return Nulls.or(Box.missing(s -> s.trim()), () -> -1L);
    }
    public static int branch(boolean p) {
        return (p ? Nulls.or(switch (0) { default -> { final var $t1 = Box.read(p, it -> it.length()); yield $t1; } }, -1) : Integer.valueOf(0));
    }
    public static void main(String[] args) {
        System.out.println(length(true));
        System.out.println(length(false));
        System.out.println(count(true));
        System.out.println(count(false));
        System.out.println(part(true));
        System.out.println(part(false));
        System.out.println(rate(true));
        System.out.println(rate(false));
        System.out.println(parse(true));
        System.out.println(parse(false));
        System.out.println(size("four"));
        System.out.println(missing());
        System.out.println(branch(true));
        System.out.println(branch(false));
        System.out.println(Box.combine(Box.provide(), Nulls.or(Box.missing(s -> s.trim()), () -> -1L)));
        System.out.println(Nulls.or(switch (0) { default -> { final var $t1 = Box.small(s -> s.trim()); yield $t1; } }, 0));
        System.out.println(Nulls.or(switch (0) { default -> { final var $t2 = Box.medium(s -> s.trim()); yield $t2; } }, 0));
        System.out.println(Box.use(Box.current::length, Nulls.or(switch (0) { default -> { final var $t3 = Box.change(s -> s.trim()); yield $t3; } }, 0)));
    }
}
