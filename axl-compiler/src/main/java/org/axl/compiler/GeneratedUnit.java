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
 * @param kept          the comparisons with `==` and `!=` that stay Java's, with why
 */
public record GeneratedUnit(String sourcePath, String packageName, String className, String javaSource,
                            LineMap lineMap, Set<String> accessorReads, Map<String, List<String>> referred, List<Kept> kept) {

    /**
     * A comparison that is not made with `equals`: where the compiler reads it (the line and column of its left side in the
     * .axl file) and why, in Axolotl's terms, such as `an enum constant` or `the compiler does not know the type of `x``.
     */
    public record Kept(int line, int column, String reason) {}

    public GeneratedUnit(String sourcePath, String packageName, String className, String javaSource, LineMap lineMap) {
        this(sourcePath, packageName, className, javaSource, lineMap, Set.of(), Map.of(), List.of());
    }

    public GeneratedUnit(String sourcePath, String packageName, String className, String javaSource, LineMap lineMap,
                         Set<String> accessorReads, Map<String, List<String>> referred) {
        this(sourcePath, packageName, className, javaSource, lineMap, accessorReads, referred, List.of());
    }

    public GeneratedUnit {
        accessorReads = Set.copyOf(accessorReads);
        referred = Map.copyOf(referred);
        kept = List.copyOf(kept);
    }

    /** The same unit with other Java on the same lines. */
    public GeneratedUnit withJavaSource(String java) {
        return new GeneratedUnit(sourcePath, packageName, className, java, lineMap, accessorReads, referred, kept);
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
        byte[] bytes = javaSource.getBytes(StandardCharsets.UTF_8);
        Files.write(java, bytes);
        Files.writeString(outputRoot.resolve(mapPath()), lineMap.forJava(bytes), StandardCharsets.UTF_8);
        return java;
    }
}
