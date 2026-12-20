package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.io.BufferedReader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;

@NullMarked public final class ReaderTest {
    @SuppressWarnings("NullAway.Init") public BufferedReader reader;
    @BeforeEach public void open() throws Exception {
        reader = new BufferedReader(new StringReader("first\nsecond"));
        Nulls.late(reader, "reader", "ReaderTest").mark(100);
    }
    @AfterEach public void close() throws Exception {
        Nulls.late(reader, "reader", "ReaderTest").close();
    }
    @Test public void readsFirstLine() throws Exception {
        System.out.println("read " + Nulls.or(Nulls.late(reader, "reader", "ReaderTest").readLine(), () -> ""));
    }
    @Test public void failsWhenClosed() throws Exception {
        Nulls.late(reader, "reader", "ReaderTest").close();
        System.out.println("read " + Nulls.or(Nulls.late(reader, "reader", "ReaderTest").readLine(), () -> ""));
    }
    @Test public void usesResource() throws Exception {
        try (var r = new BufferedReader(new StringReader("abc"))) {
            r.skip(1L);
            System.out.println("after skip " + Nulls.or(r.readLine(), () -> ""));
        }
    }
    @Test public void catchesMissingFile() throws Exception {
        try {
            Attempts.mayThrow(NoSuchFileException.class);
            Files.readString(Path.of("/no/such/file"));
        } catch (NoSuchFileException e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("missing");
        }
        Nulls.late(reader, "reader", "ReaderTest").close();
        try {
            Attempts.mayThrow(NoSuchFileException.class);
            Nulls.late(reader, "reader", "ReaderTest").readLine();
        } catch (NoSuchFileException e) {
            if ((java.lang.Object) e instanceof java.lang.InterruptedException) java.lang.Thread.currentThread().interrupt();
            System.out.println("missing");
        }
    }
    @ParameterizedTest public void skips(
            long count) throws Exception {
        Nulls.late(reader, "reader", "ReaderTest").skip(count);
    }
    @BeforeAll public static void start() throws Exception {
        Thread.sleep(1L);
        System.out.println("started");
    }
}
