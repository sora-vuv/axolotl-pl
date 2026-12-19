package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static final class Broken extends Reader {
        @Override public int read(char[] buffer, int offset, int length) {
            Nulls.param(buffer, "buffer");
            try {
                Attempts.mayThrow(java.io.IOException.class);
                throw new IOException("broken");
            } catch (java.io.IOException $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
        @Override public void close() {
        }
    }
    public static Result<String, String> firstLine(Reader reader) {
        Nulls.param(reader, "reader");
        try (var r = new BufferedReader(reader)) {
            return new Ok<>(Nulls.or(r.readLine(), () -> ""));
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            return new Err<>("io: " + e.toString());
        }
    }
    public static int lengths(List<Reader> readers) {
        Nulls.param(readers, "readers");
        var total = 0;
        for (final var reader : readers) {
            try (var r = new BufferedReader(reader)) {
                Attempts.mayThrow(IOException.class);
                total += Nulls.or(r.readLine(), () -> "").length();
            } catch (IOException e) {
                if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
                continue;
            }
            total += 100;
        }
        return total;
    }
    public static int untilBroken(List<Reader> readers) {
        Nulls.param(readers, "readers");
        var count = 0;
        while (count < readers.size()) {
            try (var $r1 = readers.get(count)) {
                readers.get(count).read();
            } catch (java.lang.Exception $ex2) {
                if ($ex2 instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
                break;
            }
            count += 1;
        }
        return count;
    }
    public static void main(String[] args) {
        System.out.println(firstLine(new StringReader("one\ntwo")));
        System.out.println(firstLine(new Broken()));
        System.out.println(lengths(List.of(new StringReader("ab"), new Broken(), new StringReader("cde"))));
        System.out.println(untilBroken(List.of(new StringReader("x"), new Broken(), new StringReader("y"))));
    }
}
