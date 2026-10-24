package org.axl.lsp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The Java sources of a module: the files in its Java source roots, and those next to its .axl
 * files, as `axl check` takes them. Next to .axl files only a file in the directory of its package
 * counts, since the other directories of a loose module's root may hold anything.
 */
final class JavaSources {

    private static final Pattern PACKAGE = Pattern.compile("^\\s*package\\s+([\\w.]+)\\s*;", Pattern.MULTILINE);

    private JavaSources() {}

    static List<Path> of(Module module) {
        List<Path> result = new ArrayList<>();
        for (Path root : module.javaRoots()) {
            result.addAll(javaFiles(root));
        }
        for (Path root : module.axlRoots()) {
            if (Stream.concat(module.javaRoots().stream(), module.javaSourcepath().stream()).noneMatch(root::startsWith)) {
                javaFiles(root).stream().filter(file -> inPackageDirectory(root, file) && !result.contains(file))
                        .forEach(result::add);
            }
        }
        return result;
    }

    // What a Javadoc names for the tool to link: `{@link Type#member}`, `@see Type`, `@throws Type`, `{@value Type#CONSTANT}`.
    private static final Pattern DOC_REFERENCE = Pattern.compile(
            "\\{@(?:link|linkplain|value)\\s+([^}]*)\\}|@(?:see|throws|exception)[ \\t]+([^\\n]*)");

    /**
     * A Java source without its comments, which are not uses of a name, except what a Javadoc comment links to, which a
     * rename would break; strings, text blocks and characters are kept.
     */
    static String codeAndLinks(String source) {
        StringBuilder code = new StringBuilder();
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (source.startsWith("//", i)) {
                int end = source.indexOf('\n', i);
                i = end < 0 ? source.length() : end;
            } else if (source.startsWith("/*", i)) {
                int end = source.indexOf("*/", i + 2);
                int stop = end < 0 ? source.length() : end + 2;
                code.append(' ');
                if (source.startsWith("/**", i)) {
                    Matcher references = DOC_REFERENCE.matcher(source.substring(i, stop));
                    while (references.find()) {
                        code.append(' ').append(references.group(1) != null ? references.group(1) : references.group(2));
                    }
                    code.append(' ');
                }
                i = stop;
            } else if (source.startsWith("\"\"\"", i)) {
                int end = source.indexOf("\"\"\"", i + 3);
                int stop = end < 0 ? source.length() : end + 3;
                code.append(source, i, stop);
                i = stop;
            } else if (c == '"' || c == '\'') {
                int end = i + 1;
                while (end < source.length() && source.charAt(end) != c && source.charAt(end) != '\n') {
                    end += source.charAt(end) == '\\' ? 2 : 1;
                }
                int stop = Math.min(source.length(), end + 1);
                code.append(source, i, stop);
                i = stop;
            } else {
                code.append(c);
                i++;
            }
        }
        return code.toString();
    }

    private static List<Path> javaFiles(Path root) {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean inPackageDirectory(Path root, Path file) {
        try {
            Matcher m = PACKAGE.matcher(Files.readString(file, StandardCharsets.UTF_8));
            Path directory = m.find() ? Path.of("", m.group(1).split("\\.")) : Path.of("");
            return directory.equals(root.relativize(file.getParent()));
        } catch (IOException e) {
            return false;
        }
    }
}
