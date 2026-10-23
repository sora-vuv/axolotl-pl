package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Before;
import org.junit.Test;

@NullMarked public final class LegacyTest {
    @Before public void setUp() throws Exception {
        Thread.sleep(1L);
    }
    @Test public void readsMissingFile() throws Exception {
        System.out.println(Files.readString(Path.of("/no/such/file")));
    }
}
