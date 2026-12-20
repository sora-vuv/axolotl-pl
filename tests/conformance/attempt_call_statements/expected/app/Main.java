package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.IOException;
import java.io.PrintStream;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static final class Printer {
        @Throws(IOException.class) public void print(
                String text) throws IOException {
            Nulls.param(text, "text");
            if (text.isEmpty()) {
                throw new IOException("empty");
            }
            System.out.println(text);
        }
    }
    public static void render(@Nullable Printer printer, @Nullable PrintStream out) {
        try {
            final var $n1 = printer;
            if ($n1 != null) {
                $n1.print("hello");
            }
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("failed");
        }
        try {
            Attempts.mayThrow(IOException.class);
            final var $n2 = printer;
            if ($n2 != null) {
                $n2.print("");
            }
        } catch (IOException e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            final var $n3 = out;
            if ($n3 != null) {
                $n3.println(e.toString());
            }
        }
        try {
            new Printer().print("");
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("caught");
        }
    }
    public static Result<Integer, String> early(@Nullable Printer printer, String input) {
        Nulls.param(input, "input");
        try {
            final var $n1 = printer;
            if ($n1 != null) {
                $n1.print(input);
            }
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            return new Err<>(e.toString());
        }
        return new Ok<>(1);
    }
    public static void count(@Nullable String text) {
        var value = 1;
        value += 1;
        try {
            final var $c1 = value;
            new Printer().print(Nulls.<String>or(text, () -> String.valueOf($c1)));
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("failed");
        }
        value += 1;
        try {
            new Printer().print("");
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            final var $c2 = value;
            System.out.println(Nulls.<String>or(text, () -> String.valueOf($c2)));
        }
        value += 1;
        try {
            final var $c3 = value;
            new Printer().print(Nulls.<String>or(text, () -> String.valueOf($c3)));
        } catch (java.lang.Exception $ex1) {
            if ($ex1 instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            return;
        }
    }
    public static void write(@Nullable PrinterPort port, List<String> words) {
        Nulls.param(words, "words");
        try {
            final var $n1 = port;
            if ($n1 != null) {
                $n1.write(words.toArray(new String[0]));
            }
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println(e.toString());
        }
    }
    public static void main(String[] args) {
        final var first = new char[1];
        try {
            final var $n1 = new java.io.File("safe/input.txt").getParent();
            if ($n1 != null) {
                $n1.getChars(0, 1, first, 0);
            }
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println(e);
        }
        System.out.println(new StringBuilder().append(first, 0, 1).toString());
        write(new PrinterPort(), List.of("sent"));
        write(null, List.of("skipped"));
        write(new PrinterPort(), List.of());
        render(new Printer(), System.out);
        render(null, System.out);
        render(new Printer(), null);
        System.out.println(early(new Printer(), ""));
        System.out.println(early(null, ""));
        System.out.println(early(new Printer(), "ok"));
        count(null);
    }
}
