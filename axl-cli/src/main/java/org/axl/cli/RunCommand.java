package org.axl.cli;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import org.axl.javac.RuntimeClasspath;
import org.axl.smap.Retracer;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;

@Command(name = "run", description = "Compile the source tree of an .axl file and run its main function.")
final class RunCommand implements Callable<Integer> {

    @ParentCommand
    Main main;

    /** Set once the program's main has run, whose threads may outlive it. */
    static volatile boolean programRan;

    @Parameters(index = "0", description = "The .axl file with `fn main()`.")
    Path file;

    @Parameters(index = "1..*", description = "Arguments for the program, passed unchanged, options included.")
    List<String> args = new ArrayList<>();

    @Option(names = "--source-dir", paramLabel = "<dir>",
            description = "Compile an additional directory of .axl and .java sources with the program. Repeatable.")
    List<Path> sourceDirs = new ArrayList<>();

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
            "Run Error Prone and NullAway on the .java files of the source tree too.",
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

    @Override
    public Integer call() throws Exception {
        if (!Files.isRegularFile(file)) {
            System.err.println(Main.withEncodingHint("axl: no such file: " + file, file.toString()));
            return 2;
        }
        if (!file.getFileName().toString().endsWith(".axl")) {
            System.err.println("axl: not an .axl file: " + file);
            return 2;
        }
        try {
            Files.readString(file, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            throw new IOException(file + " is not UTF-8 text", e);
        }
        if (!sourceDirs.stream().allMatch(Paths::isDirectory)) {
            return 2;
        }
        Paths.warnAboutTooDeep(sourceDirs);
        Paths.warnAboutMissingEntries(classpath);
        Paths.warnAboutMissingEntries(processorPath);
        Paths.warnAboutProcessors(classpath, processorPath);
        if (main.verbose) {
            noteOtherSourceTrees();
        }
        Path work = WorkDirectories.create(WorkDirectories.RUN);
        var job = new CompileJob(CompileJob.Kind.RUN, sourceDirs, file, work.resolve("generated"), work.resolve("classes"),
                classpath, processorPath, !noNullChecks, checkJava, strictNull, inlineElvis, !noParamChecks, allOpen, trusted, false,
                Paths.workingDirectory());
        CompileJob.Result result = main.compiler().compile(job);
        if (!result.success()) {
            return 1;
        }
        // Here and not in the compiler daemon: the program has the terminal, System.exit and its threads to itself.
        return runMain(work.resolve("classes"), work.resolve("generated"), result.mainClass());
    }

    /** The files under the source root that the compiler leaves out, as {@link Paths#otherSourceTrees} finds them. */
    private void noteOtherSourceTrees() throws IOException {
        Path cwd = Paths.workingDirectory();
        Path absolute = cwd.resolve(file).normalize();
        String declared = Paths.declaredPackage(absolute);
        Path root = sourceRoot(absolute, declared == null ? "" : declared);
        boolean writtenAbsolute = file.isAbsolute() || sourceDirs.stream().anyMatch(Path::isAbsolute);
        String shownRoot = Paths.display(cwd, root, writtenAbsolute).isEmpty() ? "." : Paths.display(cwd, root, writtenAbsolute);
        for (Path other : Paths.otherSourceTrees(root, absolute, sourceDirs.stream().map(cwd::resolve).toList())) {
            System.err.println("axl: not compiled: " + Paths.display(cwd, other, writtenAbsolute) + " is in package `" + Paths.declaredPackage(other)
                    + "`, which is not its directory under " + shownRoot + ", so it belongs to another source tree");
        }
    }

    /** The directory the package path starts from; the file's own directory if they do not match. */
    static Path sourceRoot(Path file, String packageName) {
        Path dir = file.getParent();
        if (packageName.isEmpty()) {
            return dir;
        }
        Path expected = Path.of("", packageName.split("\\."));
        return dir.endsWith(expected) ? dir.getRoot().resolve(dir.subpath(0, dir.getNameCount() - expected.getNameCount())) : dir;
    }

    private int runMain(Path classes, Path generated, String mainClass) throws IOException {
        // The program sees the JDK, the Axolotl runtime and -cp, not the compiler's own libraries: this tool's
        // protobuf-java or Guava ahead of -cp would replace the versions the program was built for.
        List<URL> urls = new ArrayList<>();
        urls.add(classes.toUri().toURL());
        for (Path entry : RuntimeClasspath.entries()) {
            urls.add(entry.toUri().toURL());
        }
        for (Path entry : classpath) {
            urls.add(entry.toUri().toURL());
        }
        // Not closed: threads the program starts may still load classes after main returns.
        var loader = new URLClassLoader(urls.toArray(URL[]::new), ClassLoader.getPlatformClassLoader());
        Method main;
        try {
            main = loader.loadClass(mainClass).getMethod("main", String[].class);
        } catch (ClassNotFoundException e) {
            System.err.println("axl: " + file + " has no `fn main()`");
            return 1;
        } catch (NoSuchMethodException e) {
            System.err.println("axl: " + file + noMainReason(loader, mainClass));
            return 1;
        }
        Thread.currentThread().setContextClassLoader(loader);
        try {
            main.invoke(null, (Object) args.toArray(String[]::new));
            programRan = true;
            return 0;
        } catch (InvocationTargetException e) {
            report(e.getCause(), generated);
            return 1;
        } catch (ExceptionInInitializerError e) {
            report(e, generated);
            return 1;
        } catch (IllegalAccessException e) {
            System.err.println("axl: " + file + " has no `fn main()`");
            return 1;
        }
    }

    /** `fn main(args: List<String>)` and `fn main() -> Int` compile to ordinary functions that Java cannot start. */
    private static String noMainReason(ClassLoader loader, String mainClass) {
        try {
            Method[] methods = loader.loadClass(mainClass).getMethods();
            if (Arrays.stream(methods).anyMatch(m -> m.getName().equals("main") && m.getParameterCount() > 0)) {
                return ": `fn main` must have no parameters; the program's arguments are in `args`, a String[]";
            }
            if (Arrays.stream(methods).anyMatch(m -> m.getName().equals("main"))) {
                return ": `fn main` must have no result type; remove `->` and the type, and end the program with `System.exit(code)`";
            }
        } catch (ClassNotFoundException e) {
            // Reported as a missing main below.
        }
        return " has no `fn main()`";
    }

    /** The program's stack trace at .axl lines, without the frames of this tool below its main. */
    private static void report(Throwable failure, Path generated) {
        Retracer.of(List.of(generated), List.of()).retrace(failure, RunCommand::withoutLauncher);
        failure.printStackTrace();
    }

    /** Remove only the reflection used to invoke main. The program may use reflection itself. */
    private static StackTraceElement[] withoutLauncher(StackTraceElement[] frames) {
        for (int end = frames.length - 1; end >= 0; end--) {
            if (!frames[end].getClassName().equals(RunCommand.class.getName()) || !frames[end].getMethodName().equals("runMain")) {
                continue;
            }
            while (end > 0 && (frames[end - 1].getClassName().startsWith("jdk.internal.reflect.")
                    || frames[end - 1].getClassName().equals("java.lang.reflect.Method"))) {
                end--;
            }
            return Arrays.copyOf(frames, end);
        }
        return frames;
    }
}
