package org.axl.cli;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import org.antlr.v4.runtime.UnbufferedCharStream;
import org.axl.compiler.parse.PackageHeader;

final class Paths {

    static final Path TEMP = Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();

    private Paths() {}

    /** Reports a source directory that is missing or a file. */
    static boolean isDirectory(Path dir) {
        if (Files.isDirectory(dir)) {
            return true;
        }
        String problem = Files.exists(dir) ? "not a directory: " : "no such directory: ";
        String hint = dir.toString().endsWith(".axl") && Files.exists(dir)
                ? "; give the source directory that holds the package directories, such as src" : "";
        System.err.println(Main.withEncodingHint("axl: " + problem + dir + hint, dir.toString()));
        return false;
    }

    /** Reports source directories that hold no .axl or .java file at all, which is most likely the wrong directory. */
    static boolean haveSources(List<Path> dirs) throws IOException {
        for (Path dir : dirs) {
            try (Stream<Path> walk = Files.walk(dir)) {
                if (walk.anyMatch(p -> (p.toString().endsWith(".axl") || p.toString().endsWith(".java"))
                        && Files.isRegularFile(p))) {
                    return true;
                }
            }
        }
        System.err.println("axl: no .axl or .java files in " + String.join(", ", dirs.stream().map(Path::toString).toList()));
        return false;
    }

    /**
     * `axl check src/app` with `package app` in the files: the source directory is one level too deep,
     * which gives no error but other files would not find these classes where Java looks for them.
     */
    static void warnAboutTooDeep(List<Path> dirs) throws IOException {
        for (Path dir : dirs) {
            Path name = dir.toAbsolutePath().normalize().getFileName();
            try (Stream<Path> files = Files.list(dir)) {
                for (Path file : files.filter(p -> p.toString().endsWith(".axl") && Files.isRegularFile(p)).toList()) {
                    String declared = declaredPackage(file);
                    if (declared != null && name != null && (declared.equals(name.toString()) || declared.endsWith("." + name))) {
                        System.err.println("axl: warning: " + file + " is in package `" + declared + "`; give the source "
                                + "directory that holds its package directories, such as " + dir.toAbsolutePath().normalize().getParent());
                        return;
                    }
                }
            }
        }
    }

    /**
     * The .axl files under the root of `axl run`, other than the file it runs, whose package is not their
     * directory: the sources of another tree, such as a vendored library, whose classes would shadow
     * those of the classpath. Absolute and normalized.
     */
    static Set<Path> otherSourceTrees(Path root, Path runFile, List<Path> extra) throws IOException {
        Path start = root.toAbsolutePath().normalize();
        Path run = runFile.toAbsolutePath().normalize();
        List<Path> nested = extra.stream().map(Path::normalize).filter(p -> p.startsWith(start) && !p.equals(start)).toList();
        Set<Path> others = new TreeSet<>();
        try (Stream<Path> walk = Files.walk(start)) {
            for (Path file : walk.filter(p -> p.toString().endsWith(".axl") && Files.isRegularFile(p) && !p.equals(run)).toList()) {
                if (nested.stream().anyMatch(file::startsWith)) { continue; }
                Path dir = start.relativize(file).getParent();
                String declared = declaredPackage(file);
                if (declared != null && !declared.equals(dir == null ? "" : dir.toString().replace(File.separatorChar, '.'))) {
                    others.add(file);
                }
            }
        }
        return others;
    }

    static String declaredPackage(Path file) throws IOException {
        if (file.toString().endsWith(".axl")) {
            return axlPackage(file);
        }
        // The note about errors in unrelated files also looks at Java sources.
        try (Stream<String> lines = Files.lines(file)) {
            return lines.map(String::strip).filter(l -> l.startsWith("package ")).findFirst()
                    .map(l -> l.substring("package ".length()).strip()).orElse(null);
        } catch (UncheckedIOException e) {
            return null;
        }
    }

    /** Read only the package header. A missing or incomplete name leaves the file for the compiler to check. */
    private static String axlPackage(Path file) throws IOException {
        try (var reader = Files.newBufferedReader(file)) {
            String name = PackageHeader.name(new UnbufferedCharStream(reader));
            return name.isEmpty() ? null : name;
        } catch (RuntimeException e) {
            // UnbufferedCharStream wraps read errors. Let the compiler report malformed UTF-8 with the file name.
            if (e.getCause() instanceof CharacterCodingException) {
                return null;
            }
            if (e.getCause() instanceof IOException io) {
                throw io;
            }
            throw e;
        }
    }

    /** Missing entries are not an error, as for javac, but are most likely a typo. */
    static void warnAboutMissingEntries(List<Path> classpath) {
        for (Path entry : classpath) {
            if (!Files.exists(entry)) {
                System.err.println("axl: warning: classpath entry not found: " + entry);
            }
        }
    }

    /**
     * javac runs the annotation processors of its classpath when it has no processor path, but `axl` compiles with Error
     * Prone's processor path, and runs none unless `--processor-path` names them: a Micronaut application would have no
     * beans without a word.
     */
    static void warnAboutProcessors(List<Path> classpath, List<Path> processorPath) {
        List<String> found = classpath.stream().filter(e -> !processorPath.contains(e) && hasProcessors(e)).map(Path::toString).toList();
        if (!found.isEmpty()) {
            System.err.println("axl: warning: annotation processors on the classpath do not run: " + String.join(", ", found)
                    + "; put them on --processor-path");
        }
    }

    private static boolean hasProcessors(Path entry) {
        String service = "META-INF/services/javax.annotation.processing.Processor";
        if (Files.isDirectory(entry)) {
            return Files.isRegularFile(entry.resolve(service));
        }
        if (!Files.isRegularFile(entry)) {
            return false;
        }
        try (JarFile jar = new JarFile(entry.toFile())) {
            return jar.getEntry(service) != null;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Deletes a temporary directory and everything in it. Several axl processes may delete the same
     * finished work directory at once, so the walk can meet files that are already gone.
     */
    static void deleteRecursively(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        } catch (IOException | UncheckedIOException e) {
            // Leftovers in the temporary directory do no harm.
        }
    }

    static Path workingDirectory() {
        return Path.of("").toAbsolutePath();
    }

    /** As the command line wrote it: absolute when it was written absolute, else as {@link #display(Path, Path)}. */
    static String display(Path workingDirectory, Path path, boolean writtenAbsolute) {
        return writtenAbsolute ? workingDirectory.resolve(path).normalize().toString() : display(workingDirectory, path);
    }

    /** Paths under the working directory are shown relative to it, like javac does. */
    static String display(Path workingDirectory, Path path) {
        Path absolute = workingDirectory.resolve(path).normalize();
        return absolute.startsWith(workingDirectory) ? workingDirectory.relativize(absolute).toString() : absolute.toString();
    }

    /** Files of the temporary directories of `axl run` and `axl check`, which may lie under a source directory. */
    static boolean isInWorkDirectory(Path file) {
        Path absolute = file.toAbsolutePath().normalize();
        if (!absolute.startsWith(TEMP) || absolute.equals(TEMP)) {
            return false;
        }
        return WorkDirectories.isWorkDirectory(TEMP.resolve(TEMP.relativize(absolute).getName(0)));
    }
}
