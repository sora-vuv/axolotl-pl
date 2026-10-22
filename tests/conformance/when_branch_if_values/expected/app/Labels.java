package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.Map;
import app.Main.Known;
import app.Main.Named;
import static app.Main.look;

@NullMarked public final class Labels {
    private Labels() {}
    public static String label(int n) {
        switch (n) {
            case 0 -> {
                return "zero";
            }
            default -> {
                if (n < 0) {
                    return "negative";
                } else if (n > 100) {
                    throw new IllegalArgumentException("too big");
                } else {
                    final var half = n / 2;
                    return "positive, half " + half;
                }
            }
        }
    }
    public static String size(int n) {
        switch (n) {
            case 0 -> {
                return "none";
            }
            default -> {
                if (n < 10) {
                    return "few";
                } else {
                    return "many";
                }
            }
        }
    }
    public static void main(String[] args) {
        final var n = 3;
        final var label = switch (n) {
            case 0 -> "zero";
            default -> {
                if (n < 0) {
                    yield "negative";
                } else {
                    yield "positive";
                }
            }
        };
        System.out.println(label);
        System.out.println(label(-2));
        System.out.println(label(8));
        System.out.println(size(0) + " " + size(4) + " " + size(40));
        final var m = Map.of("a", 1);
        System.out.println(look(m, new Known(5)));
        System.out.println(look(m, new Named("a")));
        System.out.println(look(m, new Named("b")));
        for (int i = 0; i < 3; i++) {
            switch (i) {
                case 0 -> {
                    if (i == 0) {
                        System.out.println("first");
                    }
                }
                default -> {
                    if (i == 1) {
                        System.out.println("second");
                    } else {
                        System.out.println("other");
                    }
                }
            }
        }
    }
}
