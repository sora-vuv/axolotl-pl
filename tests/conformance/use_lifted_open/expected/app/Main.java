package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.IOException;

@NullMarked public final class Main {
    private Main() {}
    public static final class Ticket implements AutoCloseable {
        public final String text;
        public Ticket(String text) {
            Nulls.param(text, "text");
            this.text = text;
        }
        @Override public void close() {
            try {
                System.out.println("close " + text);
            } catch (Exception $ex1) {
                throw Attempts.passOn($ex1);
            }
        }
    }
    public static String mark() {
        System.out.println("first");
        return "ticket";
    }
    @Throws(IOException.class) public static Result<String, String> data(
            int mode) throws IOException {
        System.out.println("data " + mode);
        if (mode == 1) {
            throw new IOException("offline");
        }
        if (mode == 2) {
            return new Err<>("not found");
        }
        if (mode == 3) {
            throw new IllegalArgumentException("bad input");
        }
        return new Ok<>("ready");
    }
    public static Ticket open(String label, String value) {
        Nulls.param(label, "label");
        Nulls.param(value, "value");
        System.out.println("open " + label);
        return new Ticket(value);
    }
    public static Result<String, String> read(int mode) {
        try {
            final var $t1 = mark();
            final var $t2 = data(mode);
            if ($t2.isErr()) return Attempts.propagate($t2);
            try (var ticket = open($t1, Attempts.unwrap($t2))) {
                Attempts.mayThrow(IOException.class);
                System.out.println("read " + ticket.text);
                return new Ok<>(ticket.text);
            }
        } catch (IOException e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            return new Err<>(e.toString());
        }
    }
    public static Result<String, String> unnamed(int mode) {
        try {
            final var $t1 = data(mode);
            if ($t1.isErr()) return Attempts.propagate($t1);
            try (var $r1 = new Ticket(Attempts.unwrap($t1))) {
                System.out.println("body");
            }
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            return new Err<>("caught");
        }
        return new Ok<>("done");
    }
    public static Result<String, String> early() {
        try (var $r1 = new Ticket("outer")) {
            try {
                final var $t1 = data(2);
                if ($t1.isErr()) return Attempts.propagate($t1);
                try (var $r2 = new Ticket(Attempts.unwrap($t1))) {
                    System.out.println("unreachable");
                }
            } catch (java.lang.Exception e) {
                if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
                return new Err<>("inner");
            }
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            return new Err<>("outer");
        }
        return new Ok<>("done");
    }
    public static void main(String[] args) {
        System.out.println(read(0));
        System.out.println(read(1));
        System.out.println(read(2));
        System.out.println(unnamed(1));
        System.out.println(unnamed(3));
        System.out.println(early());
    }
}
