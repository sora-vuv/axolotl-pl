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
    private static final String OUTPUT = "output ";

    private final List<Path> roots;
    private final Path generatedDir;
    private final List<String> header;
    private final Map<Path, List<Path>> generated = new HashMap<>();
    private final Map<String, String> previous = new TreeMap<>();
    private final Map<String, String> oldSources = new TreeMap<>();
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
                if (line.startsWith(OUTPUT)) {
                    int end = line.indexOf(' ', OUTPUT.length());
                    if (end > 0 && SourceVersion.isName(line.substring(OUTPUT.length(), end))) {
                        oldSources.put(line.substring(OUTPUT.length(), end).replace('.', '/'), line.substring(end + 1));
                    }
                    continue;
                }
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
        Set<String> sources = new HashSet<>(lines.subList(header.size(), marker >= 0 ? marker : lines.size()));
        oldSources.values().retainAll(sources);
        Set<String> names = new HashSet<>();
        Set<String> repeated = new HashSet<>();
        for (String source : sources) {
            if (!names.add(simple(source))) { repeated.add(simple(source)); }
        }
        // Earlier manifests listed the binary names but not the paths of misplaced sources.
        // Recover the association only from a tracked top-level class and its own map.
        for (String name : previous.keySet()) {
            String output = name.replace('.', '/');
            if (name.indexOf('$') >= 0 || oldSources.containsKey(output)
                    || sources.contains(output) && !repeated.contains(simple(output))) { continue; }
            LineMap map = readMap(generatedDir.resolve(output + ".axlmap"));
            if (map != null && map.source().endsWith(".axl")) {
                String source = map.source().substring(0, map.source().length() - 4);
                if (sources.contains(source) && simple(source).equals(simple(output))) { oldSources.put(output, source); }
            }
        }
        Set<String> explicit = new HashSet<>(oldSources.values());
        for (String source : sources) {
            if (!explicit.contains(source)) { oldSources.putIfAbsent(source, source); }
        }
        Set<String> deleted = new HashSet<>();
        for (var entry : oldSources.entrySet()) {
            String source = entry.getValue();
            sources.remove(source);
            if (missing(source) && removeOutput(entry.getKey(), source, marker < 0)) {
                deleted.add(source);
            }
        }
        // A failed translation can transfer a map to another source before javac has run.
        // The previous binary hashes still identify classes from a source left without a map.
        for (String source : sources) {
            if (missing(source)) { deleted.add(source); }
        }
        removeOldClasses(deleted);
    }

    private boolean missing(String source) {
        return roots.stream().allMatch(root -> Files.notExists(root.resolve(source + ".axl")));
    }

    private static String simple(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static LineMap readMap(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) { return null; }
        try {
            return LineMap.fromJson(Files.readString(path, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The package determines the output path. The map names the actual source path. */
    private boolean removeOutput(String output, String source, boolean legacy) throws IOException {
        Path mapFile = generatedDir.resolve(output + ".axlmap");
        if (!legacy && Files.notExists(mapFile, LinkOption.NOFOLLOW_LINKS)) { return true; }
        LineMap map = readMap(mapFile);
        if (map == null || !map.source().equals(source + ".axl")) { return false; }
        Path java = generatedDir.resolve(output + ".java");
        if (Files.isRegularFile(java) && !Files.isSymbolicLink(java)
                && (map.hasJavaHash() ? map.matchesJava(Files.readAllBytes(java)) : outsideSources(java))) {
            Files.delete(java);
        }
        if (legacy) {
            Path top = classesDir.resolve(output + ".class");
            if (Files.isDirectory(top.getParent())) {
                for (Path file : SmapInjector.classFilesOf(top)) { Files.deleteIfExists(file); }
            }
        }
        Files.delete(mapFile);
        return true;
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
        Map<String, String> sources = new TreeMap<>();
        if (!result.success() && sameRoots) { sources.putAll(oldSources); }
        for (GeneratedSource file : result.generated()) {
            String source = file.unit().sourcePath();
            String base = source.substring(0, source.length() - ".axl".length());
            entries.add(base);
            sources.put(file.unit().qualifiedName().replace('.', '/'), base);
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
            if (sameRoots) {
                // A change of package leaves the source in place. A different source can take
                // over its old output in this build, so wait until all new names are known.
                for (var old : oldSources.entrySet()) {
                    if (entries.contains(old.getValue()) && !sources.containsKey(old.getKey())) {
                        removeOutput(old.getKey(), old.getValue(), false);
                    }
                }
                removeOldClasses(entries);
            }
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
        // A failed build can leave more than one package's maps for the same source.
        Set<String> misplaced = new HashSet<>();
        sources.forEach((output, source) -> {
            if (!source.equals(output)) { misplaced.add(source); }
        });
        sources.forEach((output, source) -> {
            if (misplaced.contains(source) && entries.contains(source)) {
                lines.add(OUTPUT + output.replace('/', '.') + " " + source);
            }
        });
        Files.write(generatedDir.resolve(STATE), lines, StandardCharsets.UTF_8);
    }

    /** Never remove a current javac output, even if a different source now emits identical bytes. */
    private void removeOldClasses(Set<String> sources) throws IOException {
        if (sources.isEmpty() || previous.isEmpty()) { return; }
        Map<String, List<String>> byName = new HashMap<>();
        for (String source : sources) {
            byName.computeIfAbsent(simple(source), ignored -> new ArrayList<>()).add(source);
        }
        Set<Path> written = new HashSet<>();
        generated.values().forEach(written::addAll);
        for (var entry : previous.entrySet()) {
            String name = entry.getKey();
            int nested = name.indexOf('$', name.lastIndexOf('.') + 1);
            String base = (nested < 0 ? name : name.substring(0, nested)).replace('.', '/');
            List<String> candidates = byName.get(simple(base));
            if (candidates == null) { continue; }
            Path file = classesDir.resolve(name.replace('.', '/') + ".class");
            if (written.contains(file) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) { continue; }
            // A missing map cannot identify the package's source. The checksum includes
            // its full path and disambiguates identical filenames in different directories.
            search: for (String source : candidates) {
                for (Path root : roots) {
                    if (entry.getValue().equals(classHash(root.resolve(source + ".axl"), file))) {
                        Files.deleteIfExists(file);
                        break search;
                    }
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
