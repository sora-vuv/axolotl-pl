package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static void main(String[] args) {
        try {
            ReaderTest.start();
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        final var test = new ReaderTest();
        try {
            test.open();
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        try {
            test.skips(6L);
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        try {
            test.close();
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        try {
            test.skips(1L);
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("skips failed: " + Nulls.or(e.getMessage(), () -> ""));
        }
        try {
            Engine.run(ReaderTest.class);
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        try {
            Engine.run(LegacyTest.class);
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
