package org.axl.cli;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.axl.compiler.AxlDiagnostic;
import org.axl.compiler.Options;
import org.axl.compiler.Translator;
import org.axl.compiler.ast.SourceFile;
import org.axl.compiler.parse.SourceParser;
import org.axl.javac.AxlBuild;
import org.axl.smap.SmapInjector;

/**
 * Compiles in this JVM. The only class of the CLI that uses the compiler, so that a command that hands
 * its job to the daemon loads neither the compiler nor javac.
 */
final class LocalCompiler implements Compiler {

    static final LocalCompiler INSTANCE = new LocalCompiler();

    private LocalCompiler() {}

    @Override
    public CompileJob.Result compile(CompileJob job) throws IOException {
        return switch (job.kind()) {
            case CHECK -> check(job);
            case BUILD -> build(job);
            case RUN -> run(job);
        };
    }

    private static CompileJob.Result check(CompileJob job) throws IOException {
        AxlBuild.Result result = configure(new AxlBuild(job.resolve(job.sourceDirs()), job.generatedDir(), job.classesDir()), job)
                .display(job::display)
                .skip(Paths::isInWorkDirectory)
                .run();
        result.diagnostics().forEach(d -> System.out.println(format(d)));
        return new CompileJob.Result(result.success(), null);
    }

    private static CompileJob.Result build(CompileJob job) throws IOException {
        List<Path> roots = sourceRoots(job.resolve(job.sourceDirs()).stream());
        var outputs = new StaleOutputs(roots, job.generatedDir());
        outputs.remove(job.classesDir());
        AxlBuild.Result result = configure(new AxlBuild(roots, job.generatedDir(), job.classesDir()), job)
                .display(job::display)
                .run();
        report(result.diagnostics());
        outputs.record(result);
        if (result.success() && job.smap()) {
            SmapInjector.inject(job.classesDir(), job.generatedDir());
        }
        return new CompileJob.Result(result.success(), null);
    }

    /** AxlBuild takes relative source paths from the first matching root. Prefer the most specific one. */
    private static List<Path> sourceRoots(Stream<Path> roots) {
        return roots.map(Path::normalize).distinct().sorted(Comparator.comparingInt(Path::getNameCount).reversed()).toList();
    }

    /** The command has checked that the file is UTF-8 text with the .axl extension. */
    private static CompileJob.Result run(CompileJob job) throws IOException {
        Path file = job.workingDirectory().resolve(job.file()).normalize();
        String text = Files.readString(file, StandardCharsets.UTF_8);
        String className = Translator.className(file.getFileName().toString());
        SourceFile parsed = SourceParser.parse(file.toString(), className, text).file();
        String packageName = parsed != null && parsed.packageName() != null ? parsed.packageName() : "";
        Path root = RunCommand.sourceRoot(file, packageName);
        List<Path> extra = job.resolve(job.sourceDirs());
        List<Path> roots = sourceRoots(Stream.concat(Stream.of(root), extra.stream()));
        Set<Path> otherTrees = Paths.otherSourceTrees(root, file, extra);
        AxlBuild.Result result = configure(new AxlBuild(roots, job.generatedDir(), job.classesDir()), job)
                .display(job::display)
                .skip(p -> Paths.isInWorkDirectory(p) || otherTrees.contains(p.toAbsolutePath().normalize()))
                .run();
        report(result.diagnostics());
        if (!result.success() && parsed != null && roots.size() == 1) {
            noteUnusedFiles(result.diagnostics(), job, file, root, parsed);
        }
        return new CompileJob.Result(result.success(), packageName.isEmpty() ? className : packageName + "." + className);
    }

    /**
     * When every error is in a file of another package that the program does not import, such as a broken probe next to
     * it, says why that file was compiled at all.
     */
    private static void noteUnusedFiles(List<AxlDiagnostic> diagnostics, CompileJob job, Path file, Path root, SourceFile program)
            throws IOException {
        String own = program.packageName() == null ? "" : program.packageName();
        List<AxlDiagnostic> errors = diagnostics.stream().filter(AxlDiagnostic::isError).toList();
        if (errors.isEmpty()) {
            return;
        }
        for (AxlDiagnostic error : errors) {
            Path errorFile = job.workingDirectory().resolve(error.file()).normalize();
            String pkg = Files.isRegularFile(errorFile) ? Paths.declaredPackage(errorFile) : own;
            String other = pkg == null ? "" : pkg;
            boolean imported = program.imports().stream().anyMatch(i -> i.name().startsWith(other + "."));
            if (errorFile.equals(file) || other.equals(own) || imported) {
                return;
            }
        }
        String shownRoot = job.display(root);
        System.err.println("axl: note: the errors are in files that " + file.getFileName() + " does not import: `axl run` "
                + "compiles the whole source tree at `" + (shownRoot.isEmpty() ? "." : shownRoot) + "`; move the program into a "
                + "directory of its own, or fix those files");
    }

    private static AxlBuild configure(AxlBuild build, CompileJob job) {
        return build.classpath(job.classpath())
                .processorPath(job.processorPath())
                // Spring reads the names of constructor and method parameters from the classes.
                .javacOptions(List.of("-parameters"))
                .nullChecks(job.nullChecks())
                .checkJava(job.checkJava())
                .strictNull(job.strictNull())
                .trust(job.trusted())
                .options(new Options(job.inlineElvis(), job.paramChecks()).withAllOpen(job.allOpen()));
    }

    private static void report(List<AxlDiagnostic> diagnostics) {
        diagnostics.forEach(d -> System.err.println(format(d)));
    }

    /** A diagnostic as printed, with the code of an .axl diagnostic to look up in the documentation. */
    private static String format(AxlDiagnostic diagnostic) {
        return diagnostic.file().endsWith(".axl") ? diagnostic.format() + " [" + diagnostic.code().id() + "]" : diagnostic.format();
    }
}
