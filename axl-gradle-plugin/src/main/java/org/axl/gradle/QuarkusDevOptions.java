package org.axl.gradle;

import java.lang.reflect.InvocationTargetException;
import java.util.List;
import org.gradle.api.Action;
import org.gradle.api.GradleException;
import org.gradle.api.Task;
import org.gradle.api.provider.Provider;

/**
 * Hands the options of the main sources to Quarkus dev mode, where the axl-quarkus extension compiles changed .axl
 * files and reads them as the compiler options named `axl`. Through reflection, since this plugin does not depend on
 * Quarkus's: `quarkusDev { compilerOptions { compiler("axl").args(...) } }`.
 */
final class QuarkusDevOptions implements Action<Task> {

    private final Provider<Boolean> strictNull;
    private final Provider<List<String>> trustedPackages;
    private final Provider<List<String>> allOpen;
    private final Provider<Boolean> inlineElvis;
    private final Provider<Boolean> paramChecks;

    QuarkusDevOptions(GenerateAxlTask generate) {
        this.strictNull = generate.getStrictNull();
        this.trustedPackages = generate.getTrustedPackages();
        this.allOpen = generate.getAllOpen();
        this.inlineElvis = generate.getInlineElvis();
        this.paramChecks = generate.getParamChecks();
    }

    @Override
    public void execute(Task task) {
        List<String> args = List.of("strictNull=" + strictNull.get(), "trustedPackages=" + String.join(",", trustedPackages.get()),
                "allOpen=" + String.join(",", allOpen.get()), "inlineElvis=" + inlineElvis.get(), "paramChecks=" + paramChecks.get());
        try {
            Object options = task.getClass().getMethod("getCompilerOptions").invoke(task);
            Object axl = options.getClass().getMethod("compiler", String.class).invoke(options, "axl");
            axl.getClass().getMethod("args", List.class).invoke(axl, args);
        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException e) {
            throw new GradleException("Cannot pass the Axolotl options to " + task.getName(), e);
        }
    }
}
