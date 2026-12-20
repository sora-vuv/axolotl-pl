package org.axl.javac;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The lambda that a place in a generated Java file is in, and the method of the interface it implements. */
final class EnclosingLambda {

    private static final Pattern LITERAL = Pattern.compile("\"(?:[^\"\\\\]|\\\\.)*\"|'(?:[^'\\\\]|\\\\.)*'");
    // `case A ->` and `default ->` of a switch, which are not lambdas.
    private static final Pattern CASE = Pattern.compile("(?:^|[\\s;{}])(?:case\\s[^;{}]*|default\\s*)$");
    private static final Pattern PARAMETERS = Pattern.compile("(?:\\([^()]*\\)|\\w+)$");
    private static final Pattern TYPED_LOCAL = Pattern.compile("\\b([A-Z]\\w*)(?:<.*>)?\\s+\\w+\\s*=\\s*$");
    // The blocks of statements inside a method or a lambda; any other block is a method's, a class's or an initializer's.
    private static final Pattern STATEMENT_BLOCK = Pattern.compile(
            "^\\s*(?:}\\s*)?(?:if|else|for|while|do|try|catch|finally|switch|synchronized)\\b|->\\s*$");
    private static final List<String> OBJECT_METHODS = List.of("equals", "hashCode", "toString");

    private EnclosingLambda() {}

    /**
     * The interface of the lambda that the code at the 1-based column of the Java line is in: its simple name when the
     * lambda initializes a typed local, `Runnable task = () -> ...`, an empty string when the interface is not written,
     * and null outside a lambda.
     */
    static String interfaceAt(String[] javaLines, int javaLine, long javaColumn) {
        int depth = 0;
        // After a `,` or `;` at this level the code before it is another argument or statement, not the enclosing code.
        boolean ended = false;
        for (int line = Math.min(javaLine, javaLines.length); line >= 1; line--) {
            String text = LITERAL.matcher(javaLines[line - 1]).replaceAll(m -> "\"" + " ".repeat(m.group().length() - 2) + "\"");
            int end = line == javaLine && javaColumn > 0 ? (int) Math.min(javaColumn - 1, text.length()) : text.length();
            for (int i = end - 1; i >= 0; i--) {
                char c = text.charAt(i);
                if (c == ')' || c == ']' || c == '}') {
                    depth++;
                } else if ((c == '(' || c == '[' || c == '{') && depth > 0) {
                    depth--;
                } else if (c == '(' || c == '[') {
                    ended = false;
                } else if (c == '{') {
                    String before = text.substring(0, i);
                    if (!STATEMENT_BLOCK.matcher(before).find()) {
                        return null;
                    }
                    if (before.stripTrailing().endsWith("->") && !CASE.matcher(arrowLeft(before)).find()) {
                        return lambdaInterface(arrowLeft(before));
                    }
                    ended = false;
                } else if ((c == ';' || c == ',') && depth == 0) {
                    ended = true;
                } else if (c == '>' && i > 0 && text.charAt(i - 1) == '-' && depth == 0 && !ended) {
                    String left = text.substring(0, i - 1).stripTrailing();
                    if (!CASE.matcher(left).find()) {
                        return lambdaInterface(left);
                    }
                    ended = true;
                }
            }
        }
        return null;
    }

    /** `Runnable.run`: the interface and its one abstract method, or the interface alone when its class is not at hand. */
    static String method(String simpleName, String[] javaLines) {
        Pattern imported = Pattern.compile("^import ([\\w.]+\\." + Pattern.quote(simpleName) + ");$");
        String qualified = Arrays.stream(javaLines).map(imported::matcher).filter(Matcher::find).map(m -> m.group(1))
                .findFirst().orElse("java.lang." + simpleName);
        try {
            Class<?> type = Class.forName(qualified, false, EnclosingLambda.class.getClassLoader());
            List<Method> abstractMethods = Arrays.stream(type.getMethods())
                    .filter(m -> Modifier.isAbstract(m.getModifiers()) && !OBJECT_METHODS.contains(m.getName())).toList();
            return abstractMethods.size() == 1 ? simpleName + "." + abstractMethods.getFirst().getName() : simpleName;
        } catch (ClassNotFoundException | LinkageError e) {
            return simpleName;
        }
    }

    /** The text before the `->` that ends before. */
    private static String arrowLeft(String before) {
        String trimmed = before.stripTrailing();
        return trimmed.substring(0, trimmed.length() - 2).stripTrailing();
    }

    /** The interface written before the parameters of a lambda that end left, or an empty string. */
    private static String lambdaInterface(String left) {
        Matcher parameters = PARAMETERS.matcher(left);
        if (!parameters.find()) {
            return "";
        }
        Matcher typed = TYPED_LOCAL.matcher(left.substring(0, parameters.start()));
        return typed.find() ? typed.group(1) : "";
    }
}
