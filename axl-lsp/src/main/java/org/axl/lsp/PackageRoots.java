package org.axl.lsp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import org.axl.javac.RuntimeClasspath;

/**
 * The first segments of the packages a module can name: `java` and `org` of the JDK, those of the jars and class
 * directories of its classpath, and the directories of its source roots. A lowercase name that starts one of them may
 * be the start of a qualified name, `java.util.List.of()`, and not an unknown name.
 */
final class PackageRoots {

    private PackageRoots() {}

    static Set<String> of(Module module) {
        Set<String> roots = new HashSet<>();
        ModuleLayer.boot().modules().forEach(m -> m.getPackages().forEach(p -> roots.add(first(p))));
        Stream.of(RuntimeClasspath.entries().stream(), module.classpath().stream()).flatMap(s -> s).forEach(entry -> classpathEntry(entry, roots));
        Stream.of(module.axlRoots().stream(), module.javaRoots().stream(), module.javaSourcepath().stream())
                .flatMap(s -> s).forEach(root -> directories(root, roots));
        return roots;
    }

    private static void classpathEntry(Path entry, Set<String> roots) {
        if (Files.isDirectory(entry)) {
            directories(entry, roots);
        } else if (Files.isRegularFile(entry)) {
            try (ZipFile zip = new ZipFile(entry.toFile())) {
                zip.stream().map(e -> e.getName()).filter(name -> name.indexOf('/') > 0 && !name.startsWith("META-INF/"))
                        .map(name -> name.substring(0, name.indexOf('/'))).forEach(roots::add);
            } catch (IOException | RuntimeException e) {
                // A file that is no archive has no packages to name.
            }
        }
    }

    private static void directories(Path root, Set<String> roots) {
        if (!Files.isDirectory(root)) {
            return;
        }
        try (Stream<Path> children = Files.list(root)) {
            children.filter(Files::isDirectory).map(p -> p.getFileName().toString()).forEach(roots::add);
        } catch (IOException e) {
            // A directory that cannot be read has no packages to name.
        }
    }

    private static String first(String packageName) {
        int dot = packageName.indexOf('.');
        return dot < 0 ? packageName : packageName.substring(0, dot);
    }
}
