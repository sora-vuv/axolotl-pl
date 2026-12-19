package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.nio.file.Files;
import java.nio.file.Path;

@NullMarked public final class Main {
    private Main() {}
    public static long size(String path) {
        Nulls.param(path, "path");
        try {
            return Files.size(Path.of(path));
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException("no " + path, e);
        }
    }
    public static long safeSize(String path) {
        Nulls.param(path, "path");
        final var caught = Attempts.attempt(() -> size(path), e -> "failed: " + Nulls.or(e.getMessage(), () -> ""));
        switch (caught) {
            case Ok(var caught$1) -> {
                return caught$1;
            }
            case Err(var caught$2) -> {
                return -1L;
            }
        }
    }
    public static void main(String[] args) {
        final int n;
        try {
            n = Integer.parseInt("7");
        } catch (java.lang.Exception e) {
            if (e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
        System.out.println(n + 1);
        final int parsed;
        try {
            parsed = Integer.parseInt("8");
        } catch (java.lang.Exception $ex1) {
            if ($ex1 instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            throw new IllegalStateException("unparsable");
        }
        System.out.println(parsed * 2);
        System.out.println(safeSize("/nowhere"));
    }
}
