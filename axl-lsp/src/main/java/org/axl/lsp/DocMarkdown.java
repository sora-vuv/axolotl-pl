package org.axl.lsp;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The source prose and common Javadoc tags as hover Markdown, without resolving external links. */
final class DocMarkdown {
    private static final Pattern BLOCK = Pattern.compile("^@(param|return|throws|exception|since|deprecated|see|author|version)(?:\\s+(.*))?$");

    private DocMarkdown() {}

    static String render(String comment) {
        if (comment == null || comment.isBlank()) {
            return "";
        }
        String text = inline(comment);
        StringBuilder result = new StringBuilder();
        for (String line : text.lines().toList()) {
            Matcher tag = BLOCK.matcher(line.stripLeading());
            if (!tag.matches()) {
                result.append(line).append('\n');
                continue;
            }
            String body = tag.group(2) == null ? "" : tag.group(2);
            String kind = tag.group(1);
            result.append("\n");
            if (kind.equals("param") || kind.equals("throws") || kind.equals("exception")) {
                String[] parts = body.split("\\s+", 2);
                result.append(kind.equals("param") ? "**Parameter** " : "**Throws** ")
                        .append(code(parts[0])).append(" — ").append(parts.length > 1 ? parts[1] : "");
            } else {
                String title = switch (kind) {
                    case "return" -> "Returns";
                    case "see" -> "See";
                    default -> Character.toUpperCase(kind.charAt(0)) + kind.substring(1);
                };
                result.append("**").append(title).append("** — ").append(body);
            }
            result.append('\n');
        }
        return result.toString().strip().replaceAll("\\n{3,}", "\n\n");
    }

    /** Inline tags may contain balanced braces, including Java blocks inside code examples. */
    private static String inline(String text) {
        StringBuilder result = new StringBuilder();
        int next = 0;
        while (next < text.length()) {
            int start = text.indexOf("{@", next);
            if (start < 0) {
                result.append(text, next, text.length());
                break;
            }
            result.append(text, next, start);
            int end = start + 2;
            int depth = 1;
            while (end < text.length() && depth > 0) {
                char ch = text.charAt(end++);
                if (ch == '{') { depth++; }
                if (ch == '}') { depth--; }
            }
            if (depth != 0) {
                result.append(text, start, text.length());
                break;
            }
            String tag = text.substring(start + 2, end - 1);
            String[] parts = tag.split("\\s+", 2);
            String body = parts.length > 1 ? parts[1].strip().replaceAll("\\s*\\R\\s*", " ") : "";
            result.append(switch (parts[0]) {
                case "code" -> code(body);
                case "literal" -> literal(body);
                case "link", "linkplain" -> link(body, parts[0].equals("link"));
                default -> text.substring(start, end);
            });
            next = end;
        }
        return result.toString();
    }

    private static String link(String body, boolean monospace) {
        int depth = 0;
        for (int i = 0; i < body.length(); i++) {
            char ch = body.charAt(i);
            if (ch == '(') { depth++; }
            if (ch == ')') { depth--; }
            if (depth == 0 && Character.isWhitespace(ch)) {
                return body.substring(i).strip();
            }
        }
        return monospace ? code(body) : literal(body);
    }

    private static String code(String text) {
        int longest = 0;
        int run = 0;
        for (int i = 0; i < text.length(); i++) {
            run = text.charAt(i) == '`' ? run + 1 : 0;
            longest = Math.max(longest, run);
        }
        String fence = "`".repeat(longest + 1);
        String padding = text.startsWith("`") || text.endsWith("`") ? " " : "";
        return fence + padding + text + padding + fence;
    }

    private static String literal(String text) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '<') { result.append("&lt;"); }
            else if (ch == '>') { result.append("&gt;"); }
            else if (ch == '&') { result.append("&amp;"); }
            else {
                if ("\\`*_{}[]()#+-.!|".indexOf(ch) >= 0) { result.append('\\'); }
                result.append(ch);
            }
        }
        return result.toString();
    }
}
