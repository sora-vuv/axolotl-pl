package org.axl.cli;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.axl.compiler.LineMap;
import org.axl.javac.AxlBuild;
import org.axl.javac.GeneratedSource;
import org.axl.smap.SmapInjector;

/**
 * Removes what `axl build` generated for .axl files that were deleted since the previous build. A
 * state file in the generated directory names the source roots and their .axl files. Remove only
 * outputs of that same set of roots whose .axlmap still names a deleted source.
 */
final class StaleOutputs {

    static final String STATE = ".axl-build";

    private final List<Path> roots;
    private final Path generatedDir;
    private final List<String> header;

    StaleOutputs(List<Path> roots, Path generatedDir) {
        this.roots = roots;
        this.generatedDir = generatedDir;
        header = header(roots);
    }

    /** Preserve the one-directory format. Root order and repeated arguments do not change ownership. */
    private static List<String> header(List<Path> roots) {
        List<String> names = roots.stream().map(StaleOutputs::absolute).map(Path::toString).distinct().sorted().toList();
        if (names.size() == 1) { return names; }
        List<String> header = new ArrayList<>();
        header.add("roots " + names.size());
        header.addAll(names);
        return header;
    }

    void remove(Path classesDir) throws IOException {
        Path state = generatedDir.resolve(STATE);
        if (!Files.isRegularFile(state)) {
            return;
        }
        List<String> lines = Files.readAllLines(state, StandardCharsets.UTF_8);
        if (lines.size() < header.size() || !lines.subList(0, header.size()).equals(header)) {
            return;
        }
        for (String base : lines.subList(header.size(), lines.size())) {
            if (!roots.stream().allMatch(root -> Files.notExists(root.resolve(base + ".axl")))) { continue; }
            Path mapFile = generatedDir.resolve(base + ".axlmap");
            if (!Files.isRegularFile(mapFile) || Files.isSymbolicLink(mapFile)) { continue; }
            LineMap map;
            try {
                map = LineMap.fromJson(Files.readString(mapFile, StandardCharsets.UTF_8));
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (!map.source().equals(base + ".axl")) { continue; }
            Path java = generatedDir.resolve(base + ".java");
            if (Files.isRegularFile(java) && !Files.isSymbolicLink(java)
                    && (map.hasJavaHash() ? map.matchesJava(Files.readAllBytes(java)) : outsideSources(java))) {
                Files.delete(java);
            }
            removeClasses(classesDir, base);
            Files.delete(mapFile);
        }
    }

    /** An older map without a hash cannot establish ownership of Java in a source tree. */
    private boolean outsideSources(Path java) throws IOException {
        Path real = java.toRealPath();
        for (Path root : roots) {
            if (real.startsWith(root.toRealPath()) || absolute(java).startsWith(absolute(root))) { return false; }
        }
        return true;
    }

    /** Use the compiler's source paths. On a failed build a source can still have its previous map. */
    void record(AxlBuild.Result result) throws IOException {
        if (!Files.isDirectory(generatedDir)) { return; }
        Set<String> entries = new TreeSet<>();
        for (GeneratedSource file : result.generated()) {
            String source = file.unit().sourcePath();
            String base = source.substring(0, source.length() - ".axl".length());
            entries.add(base);
        }
        if (!result.success()) {
            for (Path root : roots) {
                try (Stream<Path> files = Files.walk(root)) {
                    files.filter(p -> p.toString().endsWith(".axl") && Files.isRegularFile(p))
                            .map(p -> root.relativize(p).toString().replace('\\', '/'))
                            .map(path -> path.substring(0, path.length() - ".axl".length()))
                            .filter(base -> Files.isRegularFile(generatedDir.resolve(base + ".axlmap")))
                            .forEach(entries::add);
                }
            }
        }
        List<String> lines = new ArrayList<>(header);
        lines.addAll(entries);
        Files.write(generatedDir.resolve(STATE), lines, StandardCharsets.UTF_8);
    }

    private static void removeClasses(Path classesDir, String base) throws IOException {
        Path topLevel = classesDir.resolve(base + ".class");
        if (Files.isDirectory(topLevel.getParent())) {
            for (Path classFile : SmapInjector.classFilesOf(topLevel)) {
                Files.deleteIfExists(classFile);
            }
        }
    }

    private static Path absolute(Path path) {
        return path.toAbsolutePath().normalize();
    }
}
