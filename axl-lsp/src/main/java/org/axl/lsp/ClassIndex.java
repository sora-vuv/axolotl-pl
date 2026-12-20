package org.axl.lsp;

import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * The names of the classes of the JDK and of a classpath, not nested ones, found by listing the runtime image, the jars
 * and the directories, so that completing a class needs no question to javac. Built once for a classpath.
 */
final class ClassIndex {

    // Packages of the JDK and of libraries that are not an API to use.
    private static final List<String> INTERNAL_PACKAGES = List.of("sun.", "com.sun.", "jdk.internal.");

    // Qualified names by simple name in lower case.
    private final NavigableMap<String, List<String>> names = new TreeMap<>();

    private ClassIndex() {}

    static ClassIndex of(List<Path> classpath) {
        ClassIndex index = new ClassIndex();
        index.addRuntimeImage();
        for (Path entry : classpath) {
            if (Files.isDirectory(entry)) {
                index.addDirectory(entry);
            } else if (Files.isRegularFile(entry)) {
                index.addJar(entry);
            }
        }
        return index;
    }

    /** The qualified names of the classes whose simple name starts with a prefix, ignoring case, in the order of their names. */
    List<String> startingWith(String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return names.subMap(lower, lower + Character.MAX_VALUE).values().stream().flatMap(List::stream).toList();
    }

    private void addRuntimeImage() {
        try {
            FileSystem image = FileSystems.getFileSystem(URI.create("jrt:/"));
            try (Stream<Path> modules = Files.list(image.getPath("/modules"))) {
                for (Path module : modules.toList()) {
                    addTree(module);
                }
            }
        } catch (IOException | RuntimeException e) {
            // Without the image, the classes of the JDK are not offered.
        }
    }

    private void addDirectory(Path directory) {
        try {
            addTree(directory);
        } catch (IOException e) {
            // A directory that cannot be read has no classes to offer.
        }
    }

    private void addTree(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            walk.forEach(file -> add(root.relativize(file).toString().replace('\\', '/')));
        }
    }

    private void addJar(Path jar) {
        try (JarFile file = new JarFile(jar.toFile())) {
            file.stream().forEach(entry -> add(entry.getName()));
        } catch (IOException e) {
            // A jar that cannot be read has no classes to offer.
        }
    }

    /** A path in a jar or in a directory of classes. */
    private void add(String path) {
        if (!path.endsWith(".class") || path.contains("$") || path.startsWith("META-INF/") || path.endsWith("-info.class")) {
            return;
        }
        String name = path.substring(0, path.length() - ".class".length()).replace('/', '.');
        if (INTERNAL_PACKAGES.stream().anyMatch(name::startsWith)) {
            return;
        }
        names.computeIfAbsent(name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(name);
    }
}
