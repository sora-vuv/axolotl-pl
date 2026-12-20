package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.IOException;
import java.io.PrintStream;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static final class Log implements AutoCloseable {
        @Override public void close() {
            try {
                System.out.println("closed");
            } catch (Exception $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
    }
    public static Result<String, String> note(String text) {
        Nulls.param(text, "text");
        System.out.println("note " + text);
        return (text.equals("bad") ? new Err<>("cannot log") : new Ok<>(text));
    }
    public static Result<Integer, String> read(String text) {
        Nulls.param(text, "text");
        try (var $r1 = new Log()) {
            Attempts.mayThrow(IOException.class);
            if (text.equals("ok")) {
                return new Ok<>(1);
            }
            throw new IOException(text);
        } catch (IOException e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            final var $t1 = note(Nulls.or(e.getMessage(), () -> "io"));
            if ($t1.isErr()) return Attempts.propagate($t1);
            System.out.println(Attempts.unwrap($t1));
        }
        return new Ok<>(0);
    }
    public static Result<Integer, String> fail(String text) {
        Nulls.param(text, "text");
        try (var $r1 = new Log()) {
            throw new IOException(text);
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            final var $t1 = note(text);
            if ($t1.isErr()) return Attempts.propagate($t1);
            throw new IllegalStateException(Attempts.unwrap($t1));
        }
    }
    public static Result<Integer, String> records() {
        try (var $r1 = new Log()) {
            throw new IOException("bad log");
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            final java.util.List<String> $p1 = new java.util.ArrayList<>();
            for (final var it : List.of("first", "bad", "last")) {
                final var $t1 = note(it);
                if ($t1.isErr()) return Attempts.propagate($t1);
                $p1.add(Attempts.<String>mappedValue($t1));
            }
            final java.util.List<String> $p2 = java.util.Collections.unmodifiableList($p1);
            System.out.println($p2);
        }
        return new Ok<>(0);
    }
    public static void progress(@Nullable String text, @Nullable PrintStream out) {
        var count = 0;
        try (var $r1 = new Log()) {
            count += 1;
            throw new IOException("partial");
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            final var $c1 = count;
            System.out.println(Nulls.<String>or(text, () -> String.valueOf($c1)));
        }
        try (var $r2 = new Log()) {
            throw new IOException("retry");
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            final var $n1 = out;
            if ($n1 != null) {
                $n1.println("retry");
            }
        }
    }
    public static Result<String, String> parent(String text) {
        Nulls.param(text, "text");
        final var first = new char[1];
        try (var $r1 = new Log()) {
            throw new IOException("missing");
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            final var $t1 = note(text);
            if ($t1.isErr()) return Attempts.propagate($t1);
            final var $n1 = new java.io.File(Attempts.unwrap($t1)).getParent();
            if ($n1 != null) {
                $n1.getChars(0, 1, first, 0);
            }
        }
        return new Ok<>(new StringBuilder().append(first, 0, 1).toString());
    }
    public static void main(String[] args) {
        System.out.println(parent("input/test"));
        System.out.println(parent("bad"));
        System.out.println(read("ok"));
        System.out.println(read("empty"));
        System.out.println(read("bad"));
        System.out.println(fail("bad"));
        try {
            fail("boom");
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println(e.toString());
        }
        System.out.println(records());
        progress(null, System.out);
    }
}
