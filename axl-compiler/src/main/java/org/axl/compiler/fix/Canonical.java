package org.axl.compiler.fix;

import java.util.ArrayList;
import java.util.List;

/**
 * Java code reduced to what it means when `Objects.equals(a, b)` and `a.equals(b)` are the same comparison: the tokens
 * without white space and comments, with the first spelled as the second.
 */
final class Canonical {

    private Canonical() {}

    /** parenthesized: the first argument of `Objects.equals` gets parentheses when it is more than one token. */
    static String of(String java, boolean parenthesized) {
        return String.join(" ", spelled(tokens(java), parenthesized));
    }

    static List<String> tokens(String java) {
        List<String> tokens = new ArrayList<>();
        int i = 0;
        while (i < java.length()) {
            char c = java.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '/' && java.startsWith("//", i)) {
                int end = java.indexOf('\n', i);
                i = end < 0 ? java.length() : end;
            } else if (c == '/' && java.startsWith("/*", i)) {
                int end = java.indexOf("*/", i + 2);
                i = end < 0 ? java.length() : end + 2;
            } else if (c == '"' || c == '\'') {
                int end = i + 1;
                while (end < java.length() && java.charAt(end) != c) {
                    end += java.charAt(end) == '\\' ? 2 : 1;
                }
                end = Math.min(end + 1, java.length());
                tokens.add(java.substring(i, end));
                i = end;
            } else if (Character.isJavaIdentifierPart(c)) {
                int end = i;
                while (end < java.length() && Character.isJavaIdentifierPart(java.charAt(end))) {
                    end++;
                }
                tokens.add(java.substring(i, end));
                i = end;
            } else {
                tokens.add(String.valueOf(c));
                i++;
            }
        }
        return tokens;
    }

    private static List<String> spelled(List<String> tokens, boolean parenthesized) {
        List<String> result = new ArrayList<>();
        int i = 0;
        while (i < tokens.size()) {
            int head = objectsEquals(tokens, i);
            int close = head < 0 ? -1 : closing(tokens, head - 1);
            int comma = close < 0 ? -1 : topLevelComma(tokens, head, close);
            if (comma < 0) {
                result.add(tokens.get(i++));
                continue;
            }
            List<String> first = spelled(tokens.subList(head, comma), parenthesized);
            boolean wrap = parenthesized && first.size() > 1;
            if (wrap) {
                result.add("(");
            }
            result.addAll(first);
            if (wrap) {
                result.add(")");
            }
            result.addAll(List.of(".", "equals", "("));
            result.addAll(spelled(tokens.subList(comma + 1, close), parenthesized));
            result.add(")");
            i = close + 1;
        }
        return result;
    }

    /** The index after `Objects.equals(` or `java.util.Objects.equals(` starting at i, or -1. */
    private static int objectsEquals(List<String> tokens, int i) {
        if (matches(tokens, i, "java", ".", "util", ".", "Objects", ".", "equals", "(")) {
            return i + 8;
        }
        boolean qualified = i > 0 && tokens.get(i - 1).equals(".");
        return !qualified && matches(tokens, i, "Objects", ".", "equals", "(") ? i + 4 : -1;
    }

    private static boolean matches(List<String> tokens, int at, String... words) {
        if (at + words.length > tokens.size()) {
            return false;
        }
        for (int k = 0; k < words.length; k++) {
            if (!tokens.get(at + k).equals(words[k])) {
                return false;
            }
        }
        return true;
    }

    /** The index of the `)` that closes the `(` at open, or -1. */
    private static int closing(List<String> tokens, int open) {
        int depth = 0;
        for (int i = open; i < tokens.size(); i++) {
            String t = tokens.get(i);
            depth += t.equals("(") ? 1 : t.equals(")") ? -1 : 0;
            if (depth == 0) {
                return i;
            }
        }
        return -1;
    }

    /** The first comma between from and to that is in no parentheses, brackets or braces, or -1. */
    private static int topLevelComma(List<String> tokens, int from, int to) {
        int depth = 0;
        for (int i = from; i < to; i++) {
            String t = tokens.get(i);
            if (t.equals("(") || t.equals("[") || t.equals("{")) {
                depth++;
            } else if (t.equals(")") || t.equals("]") || t.equals("}")) {
                depth--;
            } else if (t.equals(",") && depth == 0) {
                return i;
            }
        }
        return -1;
    }
}
