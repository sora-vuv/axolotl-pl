package org.axl.intellij.java;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** The jar of src/testLibrary, copied to a directory of this test JVM. */
final class TestLibrary {
    private TestLibrary() {}

    private static Path copy;

    /**
     * A path the sandbox has not seen: its persistent index is kept between builds and may hold an older jar of the
     * same path and size.
     */
    static synchronized Path jar() {
        if (copy == null) {
            Path built = Path.of(System.getProperty("axl.testLibrary"));
            try {
                Path dir = Files.createTempDirectory("axl-test-library");
                dir.toFile().deleteOnExit();
                copy = Files.copy(built, dir.resolve(built.getFileName()));
                copy.toFile().deleteOnExit();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return copy;
    }
}
