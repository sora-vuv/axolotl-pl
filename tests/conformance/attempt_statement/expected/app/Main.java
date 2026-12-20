package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public static final class Connection {
        public final List<String> log = new ArrayList<String>();
        public boolean open = true;
        public void commit() {
            if (!open) {
                throw new IllegalStateException("closed");
            }
            log.add("commit");
        }
        public void close() {
            open = false;
            log.add("close");
        }
    }
    public static void finish(Connection c) {
        Nulls.param(c, "c");
        try {
            c.commit();
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("commit failed: " + Nulls.or(e.getMessage(), () -> ""));
        }
        try {
            c.close();
        } catch (java.lang.Exception $ex1) {
            if ($ex1 instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("close failed");
        }
    }
    public static void mustCommit(Connection c) {
        Nulls.param(c, "c");
        try {
            c.commit();
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException("cannot commit", e);
        }
    }
    public static void pause() {
        try {
            Thread.sleep(1L);
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        System.out.println("rested");
    }
    public static void main(String[] args) {
        final var c = new Connection();
        finish(c);
        finish(c);
        System.out.println(c.log);
        pause();
        final var broken = new Connection();
        broken.close();
        try {
            mustCommit(broken);
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("main: " + Nulls.or(e.getMessage(), () -> ""));
        }
    }
}
