package org.axl.gradle;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import net.ltgt.gradle.errorprone.CheckSeverity;
import net.ltgt.gradle.errorprone.ErrorProneOptions;
import net.ltgt.gradle.errorprone.ErrorPronePlugin;
import org.axl.javac.DiagnosticsPlugin;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.file.FileCollection;
import org.gradle.api.file.SourceDirectorySet;
import org.gradle.api.plugins.ExtensionAware;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.api.tasks.testing.Test;

/** Plugin `org.axl.lang`: .axl sources next to Java in every source set. */
public class AxlPlugin implements Plugin<Project> {

    /** Error Prone runs inside the forked javac and needs the compiler internals; so does AxlDiagnostics. */
    static final List<String> COMPILER_JVM_ARGS = List.of("api", "code", "comp", "file", "main", "model", "parser",
                    "processing", "tree", "util").stream()
            .flatMap(p -> java.util.stream.Stream.of("--add-exports=jdk.compiler/com.sun.tools.javac." + p + "=ALL-UNNAMED",
                    "--add-opens=jdk.compiler/com.sun.tools.javac." + p + "=ALL-UNNAMED"))
            .toList();

    @Override
    public void apply(Project project) {
        project.getPluginManager().apply(JavaPlugin.class);
        project.getPluginManager().apply(ErrorPronePlugin.class);

        AxlExtension axl = project.getExtensions().create("axl", AxlExtension.class);
        axl.getAddRuntime().convention(true);
        axl.getNullAway().convention(true);
        axl.getCheckJava().convention(false);
        axl.getJavaRelease().convention(21);
        axl.getInlineElvis().convention(false);
        axl.getParamChecks().convention(true);
        axl.getAllOpen().convention(List.of());
        axl.getSmap().convention(true);
        axl.getStrictNull().convention(true);
        axl.getTrustedPackages().convention(List.of());

        // Public .axl functions use axl.lang types, so consumers of a library need the runtime to compile.
        project.getPluginManager().withPlugin("java-library", plugin ->
                project.getConfigurations().named(JavaPlugin.API_CONFIGURATION_NAME).configure(c ->
                        c.withDependencies(deps -> {
                            if (axl.getAddRuntime().get()) {
                                deps.add(project.getDependencies().create("org.axl:axl-runtime:" + Versions.AXL));
                            }
                        })));
        project.getConfigurations().named(ErrorPronePlugin.CONFIGURATION_NAME).configure(c ->
                c.withDependencies(deps -> {
                    deps.add(project.getDependencies().create("com.google.errorprone:error_prone_core:" + Versions.ERROR_PRONE));
                    deps.add(project.getDependencies().create("com.uber.nullaway:nullaway:" + Versions.NULLAWAY));
                }));

        project.getTasks().withType(Test.class).configureEach(test ->
                test.getJvmArgumentProviders().add(new RetraceTestsArgument(axl.getSmap())));

        SourceSetContainer sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
        sourceSets.all(sourceSet -> configure(project, axl, sourceSet));

        project.getPluginManager().withPlugin("io.quarkus", plugin -> project.getTasks().named("quarkusDev").configure(task ->
                task.doFirst(new QuarkusDevOptions(project.getTasks().named(
                        generateTaskName(sourceSets.getByName(SourceSet.MAIN_SOURCE_SET_NAME)), GenerateAxlTask.class).get()))));

        project.getTasks().register("axlLspConfig", LspConfigTask.class, task -> {
            task.setDescription("Writes build/axl/axl.json, the modules of the Axolotl language server.");
            for (SourceSet sourceSet : sourceSets) {
                LspConfigTask.Module module = project.getObjects().newInstance(LspConfigTask.Module.class);
                // Only the paths are written; depending on the classpath would compile code that may not compile while it is edited.
                Provider<LspSources> sources = project.provider(() -> LspSources.of(project, sourceSet));
                module.getSourceRoots().from(sources.map(s -> s.axl));
                module.getJavaSourceRoots().from(sources.map(s -> s.java));
                module.getJavaSourcepath().from(sources.map(s -> s.javaSourcepath));
                module.getClasspath().from(sources.map(s -> s.classpath));
                TaskProvider<GenerateAxlTask> generate = project.getTasks().named(generateTaskName(sourceSet), GenerateAxlTask.class);
                module.getStrictNull().set(generate.flatMap(GenerateAxlTask::getStrictNull));
                module.getTrustedPackages().set(generate.flatMap(GenerateAxlTask::getTrustedPackages));
                module.getNullAway().set(axl.getNullAway());
                module.getCheckJava().set(axl.getCheckJava());
                module.getTestCode().set(project.getTasks().named(sourceSet.getCompileJavaTaskName(), JavaCompile.class).flatMap(
                        compile -> ((ExtensionAware) compile.getOptions()).getExtensions().getByType(ErrorProneOptions.class)
                                .getCompilingTestOnlyCode()));
                // The release of the source set's own compilation, which a task may set apart from the extension.
                module.getJavaRelease().set(project.getTasks().named(sourceSet.getCompileJavaTaskName(), JavaCompile.class)
                        .flatMap(compile -> compile.getOptions().getRelease()).orElse(axl.getJavaRelease()));
                module.getInlineElvis().set(generate.flatMap(GenerateAxlTask::getInlineElvis));
                task.getModules().add(module);
            }
            task.getAllOpen().set(axl.getAllOpen());
            task.getOutputFile().set(project.getLayout().getBuildDirectory().file("axl/axl.json"));
        });
    }

    /** `generateAxl` for main, `generateTestAxl` for test. */
    static String generateTaskName(SourceSet sourceSet) {
        return sourceSet.getTaskName("generate", "Axl");
    }

    private static void configure(Project project, AxlExtension axl, SourceSet sourceSet) {
        String name = sourceSet.getName();
        SourceDirectorySet sources = project.getObjects().sourceDirectorySet("axl", name + " Axolotl source");
        sources.srcDir("src/" + name + "/axl");
        sources.getFilter().include("**/*.axl");
        sourceSet.getExtensions().add(SourceDirectorySet.class, "axl", sources);
        sourceSet.getAllSource().source(sources);

        TaskProvider<GenerateAxlTask> generate = project.getTasks().register(
                generateTaskName(sourceSet), GenerateAxlTask.class, task -> {
                    task.setDescription("Translates the " + name + " .axl sources to Java.");
                    task.getSources().from(sources);
                    // The declarations of the source sets this one compiles against, such as main for test.
                    // Only .axl files, as of the sources: a backup such as `Shapes.axl.orig` is no source.
                    task.getContextSources().from(project.provider(() -> project.files(LspSources.of(project, sourceSet).dependencyAxl)
                            .getAsFileTree().matching(files -> files.include("**/*.axl"))));
                    // The compile classpath already builds these dependencies. Their Java and maps tell
                    // javac which parameter names belong to the selected Axolotl overload.
                    task.getContextJavaDirs().from(project.provider(() ->
                            LspSources.of(project, sourceSet).dependencyGenerated.values().stream().distinct().toList()));
                    task.getContextJava().from(task.getContextJavaDirs().getAsFileTree()
                            .matching(files -> files.include("**/*.java", "**/*.axlmap")));
                    task.getInlineElvis().set(axl.getInlineElvis());
                    task.getParamChecks().set(axl.getParamChecks());
                    task.getAllOpen().set(axl.getAllOpen());
                    // A source set may differ, such as tests that use libraries without nullness annotations.
                    task.getStrictNull().convention(axl.getStrictNull());
                    task.getTrustedPackages().convention(axl.getTrustedPackages());
                    task.getOutputDir().set(project.getLayout().getBuildDirectory().dir("generated/axl/" + name));
                    task.getClasspath().from(sourceSet.getCompileClasspath());
                    java.io.File generatedRoot = project.getLayout().getBuildDirectory().dir("generated/axl").get().getAsFile();
                    FileCollection javaDirs = sourceSet.getJava().getSourceDirectories();
                    task.getJavaSourceDirs().from(project.provider(() -> javaDirs.getFiles().stream()
                            .filter(dir -> !dir.toPath().startsWith(generatedRoot.toPath()))
                            .collect(Collectors.toCollection(ArrayList::new))));
                    // The Java sources include the output of this task; the tasks that produce the others stay dependencies.
                    task.getJavaSourceDirs().builtBy((Callable<List<? extends Task>>) () -> javaDirs.getBuildDependencies()
                            .getDependencies(task).stream().filter(t -> t != task).toList());
                });
        sourceSet.getJava().srcDir(generate.flatMap(GenerateAxlTask::getOutputDir));

        project.getConfigurations().named(sourceSet.getImplementationConfigurationName()).configure(c ->
                c.withDependencies(deps -> {
                    if (axl.getAddRuntime().get()) {
                        deps.add(project.getDependencies().create("org.axl:axl-runtime:" + Versions.AXL));
                    }
                }));
        // Rewrites stack traces of failed tests to .axl lines, using the SMAPs; not a dependency of the main code.
        if (!SourceSet.MAIN_SOURCE_SET_NAME.equals(name)) {
            project.getConfigurations().named(sourceSet.getRuntimeOnlyConfigurationName()).configure(c ->
                    c.withDependencies(deps -> {
                        if (axl.getSmap().get()) {
                            deps.add(project.getDependencies().create("org.axl:axl-smap:" + Versions.AXL));
                        }
                    }));
        }

        project.getDependencies().add(sourceSet.getAnnotationProcessorConfigurationName(),
                "org.axl:axl-compiler-javac:" + Versions.AXL);

        project.getTasks().named(sourceSet.getCompileJavaTaskName(), JavaCompile.class).configure(compile -> {
            compile.getOptions().getRelease().convention(axl.getJavaRelease());
            compile.getOptions().getCompilerArgs().add("-XDaddTypeAnnotationsToSymbol=true");
            // As `axl build`: frameworks such as Jackson's ParameterNamesModule read the parameter names of constructors.
            compile.getOptions().getCompilerArgs().add("-parameters");
            compile.getOptions().setFork(true);
            compile.getOptions().getForkOptions().getJvmArgs().addAll(COMPILER_JVM_ARGS);

            DiagnosticsArguments diagnostics = project.getObjects().newInstance(DiagnosticsArguments.class);
            diagnostics.getGeneratedDir().set(generate.flatMap(GenerateAxlTask::getOutputDir));
            diagnostics.getSourceDirs().from(sources.getSourceDirectories());
            diagnostics.getContext().set(project.provider(() -> LspSources.of(project, sourceSet).dependencyGenerated.entrySet()
                    .stream().map(e -> new DiagnosticsPlugin.Root(e.getValue().toPath(), e.getKey().toPath()).contextArgument())
                    .toList()));
            diagnostics.getStrictNull().set(generate.flatMap(GenerateAxlTask::getStrictNull));
            diagnostics.getTrustedPackages().set(generate.flatMap(GenerateAxlTask::getTrustedPackages));
            diagnostics.getAllOpen().set(generate.flatMap(GenerateAxlTask::getAllOpen));
            diagnostics.getFork().set(project.provider(() -> compile.getOptions().isFork()));
            compile.getOptions().getCompilerArgumentProviders().add(diagnostics);

            compile.getInputs().property("axlSmap", axl.getSmap());
            compile.doLast(new InjectSmap(generate.flatMap(GenerateAxlTask::getOutputDir), axl.getSmap()));

            ErrorProneOptions errorprone = ((ExtensionAware) compile.getOptions()).getExtensions()
                    .getByType(ErrorProneOptions.class);
            errorprone.getEnabled().set(axl.getNullAway());
            GeneratedOnlyArguments generatedOnly = project.getObjects().newInstance(GeneratedOnlyArguments.class);
            generatedOnly.getGeneratedDir().set(generate.flatMap(GenerateAxlTask::getOutputDir));
            generatedOnly.getCheckJava().set(axl.getCheckJava());
            generatedOnly.getExcludedPaths().set(errorprone.getExcludedPaths());
            errorprone.getErrorproneArgumentProviders().add(generatedOnly);
            errorprone.check("NullAway", CheckSeverity.ERROR);
            errorprone.check("NarrowingCompoundAssignment", CheckSeverity.ERROR);
            errorprone.check("ReferenceEquality", CheckSeverity.ERROR);
            errorprone.check("IdentityBinaryExpression", CheckSeverity.WARN);
            errorprone.check("AlwaysThrows", CheckSeverity.WARN);
            // Crashes on the `var` of a record pattern inside an `if`.
            errorprone.check("AlreadyChecked", CheckSeverity.OFF);
            errorprone.check("BadImport", CheckSeverity.OFF);
            errorprone.check("InlineMeSuggester", CheckSeverity.OFF);
            // Asks for `charAt` in place of `for (c in s.toCharArray())`, the only loop over the characters of a string.
            errorprone.check("LoopOverCharArray", CheckSeverity.OFF);
            // Takes Bean Validation's `@NotNull` on a nullable field for a nullness annotation (see JavaCompilation).
            errorprone.check("MultipleNullnessAnnotations", CheckSeverity.OFF);
            // Misread the Javadoc that doc comments become, see JavaCompilation.JAVADOC_OFF.
            errorprone.check("InvalidBlockTag", CheckSeverity.OFF);
            errorprone.check("InvalidInlineTag", CheckSeverity.OFF);
            errorprone.check("InvalidParam", CheckSeverity.OFF);
            errorprone.check("MissingSummary", CheckSeverity.OFF);
            errorprone.option("NullAway:JSpecifyMode", "true");
            errorprone.option("NullAway:OnlyNullMarked", "true");
        });
    }
}
