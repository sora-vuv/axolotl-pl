package org.axl.lsp;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.axl.compiler.Options;

/**
 * A unit that is translated and compiled together: .axl source roots, Java source roots and the
 * classpath, as described by an `axl.json` file or guessed from the directory layout. The Java
 * sourcepath holds the Java sources of the modules it depends on, which it reads but does not compile. allOpen
 * names the build's own annotations that leave a class open to frameworks, as `--all-open` does, and trustedPackages
 * what strict null mode trusts, as `--trust` does. nullAway is false when the build does not run Error Prone and
 * NullAway, checkJava is true when it runs them on the hand-written Java too, and testCode when it tells Error Prone
 * that the code is test code. javaRelease is the `--release` of the build's javac, and inlineElvis the translator's
 * option of that name.
 */
record Module(Path root, List<Path> axlRoots, List<Path> javaRoots, List<Path> javaSourcepath, List<Path> classpath,
              boolean strictNull, List<String> trustedPackages, List<String> allOpen, boolean nullAway, boolean checkJava,
              boolean testCode, int javaRelease, boolean inlineElvis) {

    /** The release javac compiles for unless the build says another. */
    static final int DEFAULT_RELEASE = 21;

    Module(Path root, List<Path> axlRoots, List<Path> javaRoots, List<Path> javaSourcepath, List<Path> classpath,
           boolean strictNull, List<String> trustedPackages, List<String> allOpen, boolean nullAway, boolean checkJava,
           boolean testCode) {
        this(root, axlRoots, javaRoots, javaSourcepath, classpath, strictNull, trustedPackages, allOpen, nullAway, checkJava,
                testCode, DEFAULT_RELEASE, false);
    }

    Module(Path root, List<Path> axlRoots, List<Path> javaRoots, List<Path> javaSourcepath, List<Path> classpath,
           boolean strictNull, List<String> trustedPackages, List<String> allOpen) {
        this(root, axlRoots, javaRoots, javaSourcepath, classpath, strictNull, trustedPackages, allOpen, true, false, false);
    }

    /**
     * Where javac looks for Java sources: the Java source roots, then the .axl ones, which may hold
     * Java files too, then the Java sourcepath.
     */
    List<Path> sourcepath() {
        List<Path> result = new ArrayList<>(javaRoots);
        axlRoots.stream().filter(root -> !result.contains(root)).forEach(result::add);
        javaSourcepath.stream().filter(root -> !result.contains(root)).forEach(result::add);
        return result;
    }

    /** The options of the translator, as the build gives them. */
    Options options() {
        return new Options(inlineElvis).withAllOpen(allOpen);
    }

    /** The javac options of the build that the server follows: the release, and the Java sourcepath. */
    List<String> javacOptions() {
        List<String> result = new ArrayList<>(javaSourcepathOptions());
        if (javaRelease != DEFAULT_RELEASE) {
            // Later than the release the compilation sets itself, which it replaces.
            result.addAll(List.of("--release", Integer.toString(javaRelease)));
        }
        return result;
    }

    /**
     * The javac options for the Java sourcepath: the classes it needs come from there when the
     * sources are newer than the class files, and are not compiled on their own.
     */
    List<String> javaSourcepathOptions() {
        if (javaSourcepath.isEmpty()) {
            return List.of();
        }
        String path = javaSourcepath.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator));
        return List.of("-sourcepath", path, "-implicit:none");
    }

    /** The source root that contains file, or null. */
    Path axlRootOf(Path file) {
        return axlRoots.stream().filter(file::startsWith).findFirst().orElse(null);
    }
}
