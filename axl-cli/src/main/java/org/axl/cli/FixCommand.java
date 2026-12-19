package org.axl.cli;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.Options;
import org.axl.compiler.fix.Rewrites;
import org.axl.javac.Fix;
import org.axl.javac.Translation;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

@Command(name = "fix", description = {
        "Rewrite .axl files where the language has moved on: `a.equals(b)` and `Objects.equals(a, b)` to `a == b`, `p.x()` to "
                + "`p.x` for a data class field or an interface val, a counting `for` with literal bounds and step to the loop its "
                + "warning shows, and `this == other` in `fn equals` to `this === other`.",
        "A rewrite is made only where the compiler generates the same Java for it, or the comparison it means; a file where "
                + "that check fails is left unchanged.",
        "The source directories are compiled together, as `axl check` does, and the classes of -cp are what the code uses."})
final class FixCommand implements Callable<Integer> {

    @Parameters(arity = "1..*", paramLabel = "<path>", description = "Source directories, whose .axl files are all fixed, and "
            + ".axl files, fixed with the other .axl files of their source directory (found from the package of the file) as "
            + "the code around them.")
    List<Path> paths = new ArrayList<>();

    @Option(names = "--check", description = "Change no file: list the files that would change and exit with 1 if there are any.")
    boolean check;

    @Option(names = "--explain", description = "Also list the calls of the name of a data class field or an interface val that stay as they are.")
    boolean explain;

    @Option(names = {"-cp", "--classpath"}, split = "${sys:path.separator}",
            description = "Jars and class directories the code uses, separated by `${sys:path.separator}`; repeatable.")
    List<Path> classpath = new ArrayList<>();

    @Option(names = "--no-strict-null", negatable = true, description = {
            "Strict null mode, the default: values from Java code without nullness annotations may be null until checked.",
            "--no-strict-null takes them as non-null, as NullAway does."})
    boolean strictNull = true;

    @Option(names = "--inline-elvis", description = "Expand `?:` at statement level without a lambda.")
    boolean inlineElvis;

    @Option(names = "--no-param-checks", description = {
            "Leave out the checks that Java callers pass no null for a non-null parameter.",
            "By default public functions and constructors check them on entry."})
    boolean noParamChecks;

    @Option(names = "--trust", split = ",", paramLabel = "<package>", description = {
            "In strict null mode, trust the methods of this package, class or member as if they were annotated non-null,",
            "except where they say @Nullable; repeatable or separated by commas."})
    List<String> trusted = new ArrayList<>();

    @Option(names = "--all-open", split = ",", paramLabel = "<annotation>", description = {
            "Leave classes with this annotation, or with one it carries, open to the subclasses frameworks make, and",
            "the class of this name, such as one that tests mock; a canonical name, repeatable or separated by commas.",
            "Spring's proxied annotations and Micronaut's advice always do."})
    List<String> allOpen = new ArrayList<>();

    @Override
    public Integer call() throws IOException {
        Path workingDirectory = Paths.workingDirectory();
        Set<Path> roots = new LinkedHashSet<>();
        Set<Path> targets = new LinkedHashSet<>();
        for (Path path : paths) {
            Path absolute = workingDirectory.resolve(path).normalize();
            if (Files.isDirectory(path)) {
                roots.add(absolute);
                try (Stream<Path> walk = Files.walk(absolute)) {
                    walk.filter(p -> p.toString().endsWith(".axl") && Files.isRegularFile(p) && !Paths.isInWorkDirectory(p))
                            .sorted().forEach(targets::add);
                }
            } else if (Files.isRegularFile(path)) {
                String declared = Paths.declaredPackage(absolute);
                roots.add(RunCommand.sourceRoot(absolute, declared == null ? "" : declared));
                targets.add(absolute);
            } else {
                System.err.println(Main.withEncodingHint("axl: no such file or directory: " + path, path.toString()));
                return 2;
            }
        }
        Paths.warnAboutMissingEntries(classpath);
        List<Path> files = new ArrayList<>();
        for (Path root : roots) {
            try (Stream<Path> walk = Files.walk(root)) {
                walk.filter(p -> p.toString().endsWith(".axl") && Files.isRegularFile(p) && !Paths.isInWorkDirectory(p))
                        .sorted().filter(p -> !files.contains(p)).forEach(files::add);
            }
        }
        boolean absoluteRoots = paths.stream().anyMatch(Path::isAbsolute);
        List<Translation.Input> inputs = new ArrayList<>();
        List<Path> inputFiles = new ArrayList<>();
        Set<Integer> targetIndexes = new LinkedHashSet<>();
        boolean failed = false;
        for (Path file : files) {
            Path root = roots.stream().filter(file::startsWith).findFirst().orElseThrow();
            String shown = Paths.display(workingDirectory, file, absoluteRoots);
            try {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                if (targets.contains(file)) {
                    targetIndexes.add(inputs.size());
                }
                inputFiles.add(file);
                inputs.add(new Translation.Input(root.relativize(file).toString().replace('\\', '/'), shown, text));
            } catch (CharacterCodingException e) {
                System.err.println("axl: " + shown + " is not UTF-8 text; it is left unchanged");
                failed = true;
            }
        }
        Path work = WorkDirectories.create(WorkDirectories.CHECK);
        List<Fix.FileResult> results;
        try {
            var settings = new Fix.Settings(classpath.stream().map(workingDirectory::resolve).toList(), List.copyOf(roots),
                    new Options(inlineElvis, !noParamChecks).withAllOpen(allOpen), strictNull, trusted);
            results = Fix.run(inputs, targetIndexes, settings, work);
        } finally {
            WorkDirectories.delete(work);
        }
        Map<Rewrites.Kind, Integer> total = new LinkedHashMap<>();
        int changedFiles = 0;
        int stayed = 0;
        for (int index : targetIndexes) {
            Fix.FileResult result = results.get(index);
            Path file = inputFiles.get(index);
            for (AxlDiagnostic error : result.errors()) {
                System.err.println(error.formatWithCode());
            }
            if (!result.errors().isEmpty()) {
                System.err.println("axl: " + result.displayPath() + " has errors; it is left unchanged");
                failed = true;
            }
            if (result.failure() != null) {
                System.err.println("axl: " + result.displayPath() + " is left unchanged: " + result.failure());
                failed = true;
            }
            for (Fix.Refusal refusal : result.refused()) {
                if (refusal.kind() != Rewrites.Kind.READ || explain) {
                    System.err.println(result.displayPath() + ":" + refusal.line() + ":" + refusal.column() + ": not rewritten: "
                            + refusal.reason());
                } else {
                    stayed++;
                }
            }
            if (result.count() > 0) {
                changedFiles++;
                result.applied().forEach((kind, count) -> total.merge(kind, count, Integer::sum));
                System.out.println(result.displayPath() + ": " + summary(result.applied()));
                if (!check) {
                    Files.writeString(file, result.text(), StandardCharsets.UTF_8);
                }
            }
        }
        if (stayed > 0) {
            System.err.println("axl: " + stayed + " calls of the name of a field or val are not reads of it there and stay; "
                    + "--explain lists them");
        }
        if (changedFiles > 0) {
            System.out.println("axl fix: " + (check ? "would rewrite " : "rewrote ") + summary(total) + " in " + changedFiles
                    + (changedFiles == 1 ? " file" : " files"));
        }
        return failed || check && changedFiles > 0 ? 1 : 0;
    }

    private static String summary(Map<Rewrites.Kind, Integer> counts) {
        return counts.entrySet().stream().map(e -> e.getValue() + " " + e.getKey().label()).collect(Collectors.joining(", "));
    }
}
