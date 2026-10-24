package org.axl.compiler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.axl.compiler.MessageFix.Kind;
import org.junit.jupiter.api.Test;

/** The fixes that the messages of the translator and of the javac checks show. */
class MessageFixTest {

    @Test
    void readsTheRewriteAMessageShows() {
        assertEquals(new MessageFix(Kind.ADD_IMPORT, null, "java.util.ArrayList"),
                MessageFix.of("unknown type `ArrayList` (and 1 more use in this file); add `import java.util.ArrayList`"));
        assertEquals(new MessageFix(Kind.REPLACE_NAME, "Strin", "String"), MessageFix.of("unknown type `Strin`; did you mean `String`?"));
        assertEquals(new MessageFix(Kind.REPLACE_NAME, "printn", "println"),
                MessageFix.of("unknown function `printn(String)`; did you mean `println`?"));
        assertEquals(new MessageFix(Kind.REPLACE_NAME, "fun", "fn"), MessageFix.of("unknown word `fun`; did you mean `fn`?"));
        assertEquals(new MessageFix(Kind.REPLACE_NAME, "listOf", "List.of"),
                MessageFix.of("unknown function `listOf(Int, Int)`; write `List.of(...)`"));
        assertEquals(new MessageFix(Kind.REPLACE_NAME, "emptyList", "List.of"), MessageFix.of("unknown function `emptyList()`; write `List.of()`"));
        assertEquals(new MessageFix(Kind.REPLACE_NAME, "lenght", "length"),
                MessageFix.of("`s` of type `String` has no method `lenght()`; did you mean `length`?"));
        assertEquals(new MessageFix(Kind.REPLACE_NAME, "compil", "compile"),
                MessageFix.of("`Pattern` has no method `compil(String)`; did you mean `compile`?"));
        assertEquals(new MessageFix(Kind.REPLACE_NAME, "mapp", "map"),
                MessageFix.of("`Stream<String>` has no method `mapp({ ... })`; did you mean `map`?"));
        assertEquals(Kind.REMOVE_NEW, MessageFix.of("Axolotl creates objects without `new`: `StringBuilder(...)`").kind());
        assertEquals(new MessageFix(Kind.CALL_METHOD, "size", null),
                MessageFix.of("`List<Int>` has no field `size`; `size` is a method: `size()`"));
        assertEquals(Kind.LAMBDA_IN_PARENTHESES, MessageFix.of("a lambda argument goes inside the parentheses: `xs.forEach({ ... })`; "
                + "for a collection, use a pipe: `xs |> forEach { ... }`").kind());
        assertEquals(new MessageFix(Kind.NOT_NULL_VALUE, "n", null), MessageFix.of("`n` may be null: it holds the result of a JDK method "
                + "that returns null when there is no value; use `?.`, `?:`, a null check or `!!`"));
        assertEquals(new MessageFix(Kind.NOT_NULL_RESULT, "getenv", null), MessageFix.of("the result of `getenv(\"Y\")` may be null: the JDK "
                + "method returns null when there is no value, but the function does not return null; use `?.`, `?:`, a null check or `!!`"));
        assertEquals(Kind.NULLABLE_RESULT, MessageFix.of("`v` may be null, but the result type has no `?`; add `?` to the result type or "
                + "return a value that is not null").kind());
        assertEquals(Kind.COPY_VAR, MessageFix.of("a lambda uses a `var` that changes; copy it to a `val` first").kind());
        assertNull(MessageFix.of("`y` shadows the `y` declared at line 10; choose another name"));
    }
}
