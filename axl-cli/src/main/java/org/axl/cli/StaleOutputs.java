package org.axl.cli;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import javax.lang.model.SourceVersion;
import org.axl.compiler.LineMap;
import org.axl.javac.AxlBuild;
import org.axl.javac.GeneratedSource;
import org.axl.smap.SmapInjector;

/**
 * Removes what `axl build` generated for .axl files that were deleted since the previous build. A
 * state file in the generated directory names the source roots and their .axl files. Remove only
 * Java when the map still identifies its source. Class files have separate ownership records:
 * a failed translation can discard the map and leave the previous classes in place.
 */
final class StaleOutputs {

    static final String STATE = ".axl-build";
    private static final String CLASSES = "classes sha256";

    private final List<Path> roots;
    private final Path generatedDir;
    private final List<String> header;
    private final Map<Path, List<Path>> generated = new HashMap<>();
    private final Map<String, String> previous = new TreeMap<>();
    private final Path classesDir;
    private boolean sameRoots;

    StaleOutputs(List<Path> roots, Path generatedDir, Path classesDir) {
        this.roots = roots;
        this.generatedDir = generatedDir;
        this.classesDir = classesDir;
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

    void remove() throws IOException {
        Path state = generatedDir.resolve(STATE);
        if (!Files.isRegularFile(state)) {
            return;
        }
        List<String> lines = Files.readAllLines(state, StandardCharsets.UTF_8);
        int marker = lines.indexOf(CLASSES);
        if (marker >= 0) {
            // A failed build may add a source directory. Preserve fingerprints of the original
            // sources, but only clean up on a subsequent build with the same set of roots.
            for (String line : lines.subList(marker + 1, lines.size())) {
                int separator = line.indexOf(' ');
                if (separator == 64 && SourceVersion.isName(line.substring(separator + 1))) {
                    previous.put(line.substring(separator + 1), line.substring(0, separator));
                }
            }
        }
        if (lines.size() < header.size() || !lines.subList(0, header.size()).equals(header)) {
            return;
        }
        sameRoots = true;
        Set<String> deleted = new HashSet<>();
        for (String base : lines.subList(header.size(), marker >= 0 ? marker : lines.size())) {
            if (!roots.stream().allMatch(root -> Files.notExists(root.resolve(base + ".axl")))) { continue; }
            Path mapFile = generatedDir.resolve(base + ".axlmap");
            if (marker >= 0 && Files.notExists(mapFile, LinkOption.NOFOLLOW_LINKS)) {
                deleted.add(base);
                continue;
            }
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
            // Older manifests identified generated classes only by the matching map.
            if (marker < 0) {
                Path top = classesDir.resolve(base + ".class");
                if (Files.isDirectory(top.getParent())) {
                    for (Path file : SmapInjector.classFilesOf(top)) { Files.deleteIfExists(file); }
                }
            } else {
                deleted.add(base);
            }
            Files.delete(mapFile);
        }
        removeOldClasses(deleted);
    }

    /** An older map without a hash cannot establish ownership of Java in a source tree. */
    private boolean outsideSources(Path java) throws IOException {
        Path real = java.toRealPath();
        for (Path root : roots) {
            if (real.startsWith(root.toRealPath()) || absolute(java).startsWith(absolute(root))) { return false; }
        }
        return true;
    }

    void generated(Path java, Path file) {
        generated.computeIfAbsent(absolute(java), ignored -> new ArrayList<>()).add(file);
    }

    /** Only outputs of this javac invocation get new line numbers or a new ownership record. */
    void record(AxlBuild.Result result, boolean smap) throws IOException {
        if (!Files.isDirectory(generatedDir)) { return; }
        Set<String> entries = new TreeSet<>();
        Map<String, String> classes = new TreeMap<>();
        for (GeneratedSource file : result.generated()) {
            String source = file.unit().sourcePath();
            String base = source.substring(0, source.length() - ".axl".length());
            entries.add(base);
            if (!result.success()) { continue; }
            List<Path> binaries = generated.getOrDefault(absolute(file.javaFile()), List.of());
            if (smap) { SmapInjector.injectGenerated(generatedDir.resolve(file.unit().mapPath()), binaries); }
            for (Path root : roots) {
                Path axl = root.resolve(source);
                if (Files.isRegularFile(axl)) {
                    for (Path binary : binaries) {
                        String relative = classesDir.relativize(binary).toString().replace(File.separatorChar, '.');
                        String name = relative.substring(0, relative.length() - ".class".length());
                        classes.put(name, classHash(axl, binary));
                    }
                    break;
                }
            }
        }
        if (result.success()) {
            // A source may still exist but no longer declare one of its nested classes.
            if (sameRoots) { removeOldClasses(entries); }
        } else {
            // Unresolved drafts and duplicate classes lose their maps. Keep the last successful
            // build's fingerprints without claiming any new or replaced files on a failed build.
            classes.putAll(previous);
            for (Path root : roots) {
                try (Stream<Path> files = Files.walk(root)) {
                    files.filter(p -> p.toString().endsWith(".axl") && Files.isRegularFile(p))
                            .map(p -> root.relativize(p).toString().replace('\\', '/'))
                            .map(path -> path.substring(0, path.length() - ".axl".length()))
                            .forEach(entries::add);
                }
            }
        }
        List<String> lines = new ArrayList<>(header);
        lines.addAll(entries);
        lines.add(CLASSES);
        classes.forEach((name, hash) -> lines.add(hash + " " + name));
        Files.write(generatedDir.resolve(STATE), lines, StandardCharsets.UTF_8);
    }

    /** Never remove a current javac output, even if a different source now emits identical bytes. */
    private void removeOldClasses(Set<String> sources) throws IOException {
        if (sources.isEmpty() || previous.isEmpty()) { return; }
        Set<Path> written = new HashSet<>();
        generated.values().forEach(written::addAll);
        for (var entry : previous.entrySet()) {
            String name = entry.getKey();
            int nested = name.indexOf('$', name.lastIndexOf('.') + 1);
            String base = (nested < 0 ? name : name.substring(0, nested)).replace('.', '/');
            if (!sources.contains(base)) { continue; }
            Path file = classesDir.resolve(name.replace('.', '/') + ".class");
            if (written.contains(file) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) { continue; }
            for (Path root : roots) {
                if (entry.getValue().equals(classHash(root.resolve(base + ".axl"), file))) {
                    Files.deleteIfExists(file);
                    break;
                }
            }
        }
    }

    /** Changing -d or recompiling a class outside axl invalidates ownership, even with --no-smap. */
    private static String classHash(Path source, Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(absolute(source).toString().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(absolute(file).toString().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            return HexFormat.of().formatHex(digest.digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static Path absolute(Path path) {
        return path.toAbsolutePath().normalize();
    }
}
