package org.axl.compiler;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The rewrite that a diagnostic's message shows, for the quick fixes of the language server and the IntelliJ plugin:
 * the import to add, the Axolotl word or call for a Java or Kotlin habit, the `!!` or `?` a value that may be null
 * needs, and the `val` a lambda reads instead of a `var`. The editors check that the code at the diagnostic is what
 * the message names before they offer the fix.
 *
 * @param name the name the message is about, such as the word to replace or the value that may be null
 * @param replacement what replaces the name, or the class to import
 */
public record MessageFix(Kind kind, String name, String replacement) {

    public enum Kind {
        /** `import replacement` after the imports. */
        ADD_IMPORT,
        /** The word `name` at the diagnostic becomes `replacement`: "did you mean", `listOf` to `List.of`. */
        REPLACE_NAME,
        /** `new` at the diagnostic goes. */
        REMOVE_NEW,
        /** `()` after the name at the diagnostic. */
        CALL_METHOD,
        /** The lambda whose `{` is at the diagnostic moves into the parentheses of the call before it. */
        LAMBDA_IN_PARENTHESES,
        /** `!!` after the value `name` before the dot at the diagnostic. */
        NOT_NULL_VALUE,
        /** `!!` after the call of `name` at the diagnostic. */
        NOT_NULL_RESULT,
        /** `?` after the result type of the function around the diagnostic. */
        NULLABLE_RESULT,
        /** The `var` at the diagnostic, which a lambda reads, is copied to a `val` before the statement. */
        COPY_VAR
    }

    private static final Pattern ADD_IMPORT = Pattern.compile("add `import ([\\w.]+)`");
    private static final Pattern DID_YOU_MEAN = Pattern.compile("^unknown (?:word|type|function|name|value)? ?`(\\w+)[^`]*`.*?; did you mean `(\\w+)`\\?");
    private static final Pattern NO_METHOD = Pattern.compile("^`[^`]*`(?: of type `[^`]*`)? has no method `(\\w+)\\([^`]*\\)`; did you mean `(\\w+)`\\?");
    private static final Pattern WRITE_CALL = Pattern.compile("^unknown function `(\\w+)\\([^`]*\\)`; write `([\\w.]+)\\((?:\\.\\.\\.)?\\)`$");
    private static final Pattern NEW = Pattern.compile("^Axolotl creates objects without `new`");
    private static final Pattern METHOD = Pattern.compile("`(\\w+)` is a method: `\\1\\(\\)`");
    private static final Pattern LAMBDA_ARGUMENT = Pattern.compile("^a lambda argument goes inside the parentheses");
    private static final Pattern MAY_BE_NULL = Pattern.compile("^`(\\w+)` may be null\\b.*`!!`");
    private static final Pattern RESULT_MAY_BE_NULL = Pattern.compile("^the result of `(\\w+)\\(.*`!!`");
    private static final Pattern RESULT_TYPE = Pattern.compile("may be null, but the result type has no `\\?`; add `\\?` to the result type");
    private static final Pattern CHANGING_VAR = Pattern.compile("^a lambda uses a `var` that changes; copy it to a `val` first");

    /** The fix a message shows, or null when it shows none. */
    public static MessageFix of(String message) {
        Matcher m;
        if ((m = ADD_IMPORT.matcher(message)).find()) {
            return new MessageFix(Kind.ADD_IMPORT, null, m.group(1));
        }
        if ((m = DID_YOU_MEAN.matcher(message)).find() || (m = NO_METHOD.matcher(message)).find()
                || (m = WRITE_CALL.matcher(message)).find()) {
            return new MessageFix(Kind.REPLACE_NAME, m.group(1), m.group(2));
        }
        if (NEW.matcher(message).find()) {
            return new MessageFix(Kind.REMOVE_NEW, "new", null);
        }
        if ((m = METHOD.matcher(message)).find()) {
            return new MessageFix(Kind.CALL_METHOD, m.group(1), null);
        }
        if (LAMBDA_ARGUMENT.matcher(message).find()) {
            return new MessageFix(Kind.LAMBDA_IN_PARENTHESES, null, null);
        }
        if ((m = MAY_BE_NULL.matcher(message)).find()) {
            return new MessageFix(Kind.NOT_NULL_VALUE, m.group(1), null);
        }
        if ((m = RESULT_MAY_BE_NULL.matcher(message)).find()) {
            return new MessageFix(Kind.NOT_NULL_RESULT, m.group(1), null);
        }
        if (RESULT_TYPE.matcher(message).find()) {
            return new MessageFix(Kind.NULLABLE_RESULT, null, null);
        }
        return CHANGING_VAR.matcher(message).find() ? new MessageFix(Kind.COPY_VAR, null, null) : null;
    }
}
