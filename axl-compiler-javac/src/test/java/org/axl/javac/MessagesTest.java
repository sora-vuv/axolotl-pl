package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MessagesTest {

    @Test
    void showsBothTypesOfABranchWithDifferentNullability() {
        String message = Messages.translate("[NullAway] Conditional expression must have type List<@Nullable Object>"
                        + " but the sub-expression has type List<Object>, which has mismatched nullability of type parameters",
                new String[]{"return new Bag<@Nullable Object>(flag ? left : right);"}, 1, -1,
                "return Bag(if (flag) left else right)").message();
        assertEquals("this branch gives `List<Object>`, but the expression needs `List<Object?>`. "
                + "Keep the same nullability in the type arguments of both branches", message);
    }

    @Test
    void asksForTheTypeOfALocalWhoseFilterDoesNotNarrow() {
        String[] javaLines = {
                "package app;",
                "public final class Main {",
                "    public static void main(String[] args) {",
                "        System.out.println(d.stream().filter(it -> it instanceof Err(var it$2)).map(Nulls.nonNull(it -> it.error())).toList());",
                "    }",
                "}"};
        String message = Messages.translate("cannot find symbol; symbol: method error(); location: variable it of type "
                        + "axl.lang.Result<java.lang.Integer,java.lang.String>", javaLines, 4, -1,
                "    println(d |> filter { it is Err } |> map { it.error() })").message();
        assertEquals("`it` of type `Result<Int, String>` may be an `Ok`, so it has no `error()` yet; `filter { it is Err }` "
                + "narrows the elements only when the type of `d` is known: write it, `val d: List<Result<Int, String>> = ...`", message);
    }
}
