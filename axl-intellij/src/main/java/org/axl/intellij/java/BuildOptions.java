package org.axl.intellij.java;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.axl.intellij.psi.AxlFile;
import org.jetbrains.annotations.Nullable;

/**
 * The options the build gives the .axl files of a module: strict null mode, the packages it trusts and the annotations
 * that leave a class open, whether Error Prone and NullAway run and on the hand-written Java too, whether the code is
 * test code, the release it is compiled for and the translator's `inlineElvis`. The Gradle and Maven plugins write them to `build/axl/axl.json` and `target/axl/axl.json` for
 * the language server, one entry per source set; the nearest such file above a file whose entry lists the file's source
 * root counts, and without one a build that sets nothing does. A file is read again when it changes.
 */
public record BuildOptions(boolean strictNull, List<String> trustedPackages, List<String> allOpen, boolean nullAway,
                           boolean checkJava, @Nullable Boolean testCode, @Nullable Integer javaRelease, boolean inlineElvis) {

    public static final BuildOptions DEFAULT = new BuildOptions(true, List.of(), List.of());

    /** testCode and javaRelease are null when the build does not say. */
    public BuildOptions(boolean strictNull, List<String> trustedPackages, List<String> allOpen) {
        this(strictNull, trustedPackages, allOpen, true, false, null, null, false);
    }

    private static final List<String> DESCRIPTIONS = List.of("build/axl/axl.json", "target/axl/axl.json");

    // By the URL of the file, with its modification stamp: the IDE reads a file many times between two builds.
    private static final Map<String, Description> READ = new ConcurrentHashMap<>();

    private record Description(long stamp, List<Module> modules) {}

    private record Module(List<Path> sourceRoots, BuildOptions options) {}

    /** The shape of an entry of `axl.json`, of which only these fields matter here. */
    private static final class Config {
        List<String> sourceRoots;
        boolean strictNull = true;
        List<String> trustedPackages;
        List<String> allOpen;
        boolean nullAway = true;
        boolean checkJava;
        Boolean testCode;
        Integer javaRelease;
        boolean inlineElvis;
        List<Config> modules;
    }

    public static BuildOptions of(AxlFile file) {
        VirtualFile own = file.getOriginalFile().getVirtualFile();
        return own == null ? DEFAULT : of(own);
    }

    public static BuildOptions of(VirtualFile file) {
        BuildOptions found = find(file);
        return found == null ? DEFAULT : found;
    }

    /** The options of the file or source root from the nearest `axl.json` that lists it, or null without one. */
    public static @Nullable BuildOptions find(VirtualFile file) {
        Path path = path(file);
        for (VirtualFile dir = file.isDirectory() ? file : file.getParent(); dir != null && path != null; dir = dir.getParent()) {
            for (String name : DESCRIPTIONS) {
                VirtualFile description = dir.findFileByRelativePath(name);
                BuildOptions found = description == null ? null : optionsFor(path, modules(description, dir));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** The options of the entry whose own source root holds the file, or else of one that only sees it. */
    private static @Nullable BuildOptions optionsFor(Path file, List<Module> modules) {
        for (Module module : modules) {
            if (!module.sourceRoots().isEmpty() && file.startsWith(module.sourceRoots().getFirst())) {
                return module.options();
            }
        }
        for (Module module : modules) {
            if (module.sourceRoots().stream().anyMatch(file::startsWith)) {
                return module.options();
            }
        }
        return null;
    }

    /** The entries of `axl.json`, whose relative paths are relative to the project directory. */
    private static List<Module> modules(VirtualFile description, VirtualFile project) {
        Description known = READ.get(description.getUrl());
        if (known != null && known.stamp() == description.getModificationStamp()) {
            return known.modules();
        }
        List<Module> modules;
        try {
            modules = parse(VfsUtilCore.loadText(description), path(project));
        } catch (IOException | JsonParseException | InvalidPathException e) {
            // A file the build is still writing, or one written by another version: the defaults hold until it is read.
            modules = List.of();
        }
        READ.put(description.getUrl(), new Description(description.getModificationStamp(), modules));
        return modules;
    }

    private static List<Module> parse(String json, @Nullable Path project) {
        Config config = new Gson().fromJson(json, Config.class);
        if (config == null || project == null) {
            return List.of();
        }
        List<Config> entries = config.modules == null ? List.of(config) : config.modules;
        return entries.stream().filter(Objects::nonNull).map(entry -> new Module(
                entry.sourceRoots == null ? List.of() : entry.sourceRoots.stream().filter(Objects::nonNull)
                        .map(root -> project.resolve(root).normalize()).toList(),
                new BuildOptions(entry.strictNull, names(entry.trustedPackages), names(entry.allOpen), entry.nullAway,
                        entry.checkJava, entry.testCode, entry.javaRelease, entry.inlineElvis))).toList();
    }

    private static List<String> names(@Nullable List<String> names) {
        return names == null ? List.of() : names.stream().filter(Objects::nonNull).toList();
    }

    private static @Nullable Path path(@Nullable VirtualFile file) {
        try {
            return file == null ? null : Path.of(file.getPath());
        } catch (InvalidPathException e) {
            return null;
        }
    }
}
