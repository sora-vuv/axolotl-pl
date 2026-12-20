package org.axl.gradle;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.axl.javac.JavacClasses;

/**
 * The classes of the classpath and the Java sources that a translation read, with the answers they gave, which the
 * Gradle daemon keeps for the next build of the same output directory. Starting javac and reading the classes again
 * took more than half of generateAxl for a one-file change in a Spring module. The answers are used again only while
 * every jar and Java source stays the same file with the same size and time and every class of a class directory keeps
 * its declarations (see {@link ClassApi}); the compiler and its jars are released after each translation, as before.
 */
final class KeptClasses {

    private static final int KEPT = 16;
    private static final Map<Path, Kept> KEPT_CLASSES = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Path, Kept> eldest) {
            return size() > KEPT;
        }
    };

    private record Kept(List<Object> files, JavacClasses classes) {}

    private KeptClasses() {}

    static JavacClasses of(Path outputDir, List<Path> classpath, List<Path> javaRoots) {
        List<Object> files = new ArrayList<>();
        try {
            for (Path entry : classpath) {
                addFiles(entry, files);
            }
            files.add("sources");
            for (Path root : javaRoots) {
                addFiles(root, files);
            }
        } catch (IOException | UncheckedIOException e) {
            // A file that went away while it was listed; the next build reads the classes again.
            return new JavacClasses(classpath, javaRoots);
        }
        synchronized (KEPT_CLASSES) {
            Kept kept = KEPT_CLASSES.get(outputDir);
            if (kept == null || !kept.files().equals(files)) {
                kept = new Kept(files, new JavacClasses(classpath, javaRoots));
                KEPT_CLASSES.put(outputDir, kept);
            }
            return kept.classes();
        }
    }

    /**
     * A jar with its size and time, or every file of a directory with theirs, but a class with what its declarations say;
     * nothing for a path that does not exist.
     */
    private static void addFiles(Path entry, List<Object> files) throws IOException {
        files.add(entry.toString());
        if (Files.isDirectory(entry)) {
            try (Stream<Path> walk = Files.walk(entry)) {
                for (Path file : walk.sorted().toList()) {
                    addFile(file, true, files);
                }
            }
        } else if (Files.exists(entry)) {
            addFile(entry, false, files);
        }
    }

    private static void addFile(Path file, boolean inDirectory, List<Object> files) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
        if (attributes.isRegularFile()) {
            String name = file.getFileName().toString();
            if (inDirectory && ClassApi.isNamedClass(name)) {
                // What the answers are about, not the code of the class.
                files.add(List.of(file.toString(), ClassApi.digest(file, attributes)));
            } else if (!inDirectory || !name.endsWith(".class")) {
                files.add(List.of(file.toString(), attributes.size(), attributes.lastModifiedTime(),
                        String.valueOf(attributes.fileKey())));
            }
        }
    }
}
