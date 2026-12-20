package org.axl.cli;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;

@Command(name = "build", description = "Translate and compile source directories with .axl and .java files.")
final class BuildCommand implements Callable<Integer> {

    @ParentCommand
    Main main;

    @Parameters(arity = "1..*", description = "Source directories.")
    List<Path> sourceDirs = new ArrayList<>();

    @Option(names = "-d", required = true, description = "Output directory for classes.")
    Path classesDir;

    @Option(names = "-s", description = "Output directory for generated .java and .axlmap files (default: the -d directory).")
    Path generatedDir;

    @Option(names = {"-cp", "--classpath"}, split = "${sys:path.separator}",
            description = "Jars and class directories the code uses, separated by `${sys:path.separator}`; repeatable.")
    List<Path> classpath = new ArrayList<>();

    @Option(names = "--processor-path", split = "${sys:path.separator}", paramLabel = "<path>", description = {
            "Jars and class directories of the annotation processors to run, such as Micronaut's, separated by",
            "`${sys:path.separator}`; repeatable. Processors on -cp do not run."})
    List<Path> processorPath = new ArrayList<>();

    @Option(names = "--no-null-checks", description = "Skip Error Prone and NullAway.")
    boolean noNullChecks;

    @Option(names = "--check-java", description = {
            "Run Error Prone and NullAway on the .java files of the source directory too.",
            "By default they check only the Java translated from Axolotl."})
    boolean checkJava;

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

    @Option(names = "--no-smap", description = {
            "Keep the line numbers of the generated .java files in the classes.",
            "By default the classes name the .axl file and its lines in stack traces and debuggers."})
    boolean noSmap;

    @Override
    public Integer call() throws Exception {
        if (!sourceDirs.stream().allMatch(Paths::isDirectory) || !Paths.haveSources(sourceDirs)) {
            return 2;
        }
        Paths.warnAboutMissingEntries(classpath);
        Paths.warnAboutMissingEntries(processorPath);
        Paths.warnAboutProcessors(classpath, processorPath);
        Paths.warnAboutTooDeep(sourceDirs);
        Path generated = generatedDir != null ? generatedDir : classesDir;
        var job = new CompileJob(CompileJob.Kind.BUILD, sourceDirs, null, generated, classesDir, classpath, processorPath,
                !noNullChecks, checkJava, strictNull, inlineElvis, !noParamChecks, allOpen, trusted, !noSmap,
                Paths.workingDirectory());
        return main.compiler().compile(job).success() ? 0 : 1;
    }
}
