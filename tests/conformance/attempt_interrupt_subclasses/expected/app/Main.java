package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.StringReader;

@NullMarked public final class Main {
    private Main() {}
    public static final class Cancelled extends java.lang.InterruptedException {
        public Cancelled() {
            super("cancelled");
        }
    }
    @Throws(Cancelled.class) public static int work() throws Cancelled {
        if (Thread.interrupted()) {
            throw new Cancelled();
        }
        return 1;
    }
    public static void unrelated(boolean fail) {
        if (fail) {
            throw new InterruptedException();
        }
    }
    public static boolean interrupted() {
        return Thread.interrupted();
    }
    public static boolean exit() {
        try {
            Attempts.mayThrow(Cancelled.class);
            work();
        } catch (Cancelled e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            return interrupted();
        }
        return false;
    }
    public static boolean resource() {
        try (var $r1 = new StringReader("")) {
            Attempts.mayThrow(Cancelled.class);
            work();
        } catch (Cancelled e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            return interrupted();
        }
        return false;
    }
    public static int rethrow() {
        try {
            Attempts.mayThrow(Cancelled.class);
            return work();
        } catch (Cancelled e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
    public static void main(String[] args) {
        Thread.currentThread().interrupt();
        System.out.println("exit " + exit());
        Thread.currentThread().interrupt();
        System.out.println("resource " + resource());
        Thread.currentThread().interrupt();
        System.out.println(Attempts.attempt(() -> work(), e -> interrupted(), Cancelled.class));
        Thread.currentThread().interrupt();
        try {
            Attempts.mayThrow(Cancelled.class);
            work();
        } catch (Cancelled e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("statement " + interrupted());
        }
        Thread.currentThread().interrupt();
        try {
            work();
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("broad " + interrupted());
        }
        Thread.currentThread().interrupt();
        try {
            rethrow();
        } catch (IllegalStateException e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("rethrown " + interrupted());
        }
        try {
            Attempts.mayThrow(InterruptedException.class);
            unrelated(true);
        } catch (InterruptedException e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("unrelated " + interrupted());
        }
        try {
            unrelated(true);
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("other " + interrupted());
        }
        System.out.println("success " + rethrow());
    }
}
