package org.axl.compiler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Java translation of one .axl file.
 *
 * @param sourcePath    path of the .axl file relative to its source root, with `/` separators
 * @param accessorReads the names the Java reads as fields, `x.name`, of values whose types the translator does not
 *                      know, where they may be components of a record, which Java reads as `x.name()`
 * @param referred      the methods, by name, that the code of their package only refers to, with the checked exceptions
 *                      that the Java interfaces they are referred to as allow, which their Java may declare
 */
public record GeneratedUnit(String sourcePath, String packageName, String className, String javaSource,
                            LineMap lineMap, Set<String> accessorReads, Map<String, List<String>> referred) {

    public GeneratedUnit(String sourcePath, String packageName, String className, String javaSource, LineMap lineMap) {
        this(sourcePath, packageName, className, javaSource, lineMap, Set.of(), Map.of());
    }

    public GeneratedUnit {
        accessorReads = Set.copyOf(accessorReads);
        referred = Map.copyOf(referred);
    }

    /** The same unit with other Java on the same lines. */
    public GeneratedUnit withJavaSource(String java) {
        return new GeneratedUnit(sourcePath, packageName, className, java, lineMap, accessorReads, referred);
    }

    public String qualifiedName() {
        return packageName.isEmpty() ? className : packageName + "." + className;
    }

    /** Path of the .java file relative to the output root. */
    public String javaPath() {
        return qualifiedName().replace('.', '/') + ".java";
    }

    public String mapPath() {
        return qualifiedName().replace('.', '/') + ".axlmap";
    }

    /** Writes the .java file and its line map under outputRoot and returns the .java path. */
    public Path writeTo(Path outputRoot) throws IOException {
        Path java = outputRoot.resolve(javaPath());
        Files.createDirectories(java.getParent());
        Files.writeString(java, javaSource, StandardCharsets.UTF_8);
        Files.writeString(outputRoot.resolve(mapPath()), lineMap.toJson(), StandardCharsets.UTF_8);
        return java;
    }
}
