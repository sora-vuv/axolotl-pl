package org.axl.intellij.annotate;

import com.intellij.modcommand.ModCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.testFramework.LightProjectDescriptor;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jetbrains.annotations.NotNull;

/** Quick fixes for the messages of the translator and of `axl check` that show the rewrite, as the language server offers them. */
public class MessageFixesTest extends LightJavaCodeInsightFixtureTestCase {

    private static final Pattern PROBLEM = Pattern.compile("^.*:(\\d+):(\\d+): error: (.*)$");

    @Override
    protected @NotNull LightProjectDescriptor getProjectDescriptor() {
        return JAVA_21;
    }

    /**
     * The titles of the fixes for the lines `axl check` printed for a file, and the text with all of them applied; of the
     * fixes with the same title on a line the first, which also fixes the others.
     */
    private List<String> fix(String text, String output, String expected) {
        myFixture.configureByText("Main.axl", text);
        Document document = myFixture.getEditor().getDocument();
        List<ModCommandAction> fixes = new ArrayList<>();
        Set<String> lines = new HashSet<>();
        for (String line : output.lines().toList()) {
            Matcher m = PROBLEM.matcher(line);
            assertTrue(line, m.matches());
            int offset = AxlAnnotator.offsetOf(document, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
            ModCommandAction fix = MessageFixes.fixFor(myFixture.getFile(), offset, m.group(3));
            if (fix != null && lines.add(fix.getFamilyName() + ":" + m.group(1))) {
                fixes.add(fix);
            }
        }
        fixes.forEach(f -> myFixture.launchAction(f.asIntention()));
        myFixture.checkResult(expected);
        return fixes.stream().map(ModCommandAction::getFamilyName).distinct().toList();
    }

    public void testAddsImportsAndWritesJavaAndKotlinHabitsTheAxolotlWay() {
        List<String> titles = fix("""
                package app

                fn main() {
                    val xs = listOf(1, 2)
                    val m: ArrayList<String> = ArrayList()
                    val s: Strin = "a"
                    printn("x")
                    println(java.util.List.of(1).size)
                    val e: java.util.List<String> = emptyList()
                }
                """, """
                app/Main.axl:4:14: error: unknown function `listOf(Int, Int)`; write `List.of(...)` [AXL100]
                app/Main.axl:5:12: error: unknown type `ArrayList` (and 1 more use in this file); add `import java.util.ArrayList` [AXL100]
                app/Main.axl:6:12: error: unknown type `Strin`; did you mean `String`? [AXL100]
                app/Main.axl:7:5: error: unknown function `printn(String)`; did you mean `println`? [AXL100]
                app/Main.axl:8:34: error: `List<Int>` has no field `size`; `size` is a method: `size()` [AXL100]
                app/Main.axl:9:37: error: unknown function `emptyList()`; write `List.of()` [AXL100]
                """, """
                package app

                import java.util.ArrayList

                fn main() {
                    val xs = List.of(1, 2)
                    val m: ArrayList<String> = ArrayList()
                    val s: String = "a"
                    println("x")
                    println(java.util.List.of(1).size())
                    val e: java.util.List<String> = List.of()
                }
                """);
        assertEquals(List.of("Change to `List.of`", "Add `import java.util.ArrayList`", "Change to `String`", "Change to `println`",
                "Call `size()`"), titles);
    }

    public void testAddsNotNullAndQuestionMarks() {
        List<String> titles = fix("""
                package app

                fn first() -> String {
                    val n: String? = System.getenv("X")
                    println(n.length())
                    return System.getenv("Y")
                }

                fn name(m: java.util.Map<String, String>) -> String {
                    val v: String? = m.get("k")
                    return v
                }
                """, """
                app/Main.axl:5:15: error: `n` may be null: it holds the result of a JDK method that returns null when there is no value; use `?.`, `?:`, a null check or `!!` [AXL102]
                app/Main.axl:6:19: error: the result of `getenv("Y")` may be null: the JDK method returns null when there is no value, but the function does not return null; use `?.`, `?:`, a null check or `!!` [AXL102]
                app/Main.axl:11:5: error: `v` may be null, but the result type has no `?`; add `?` to the result type or return a value that is not null [AXL102]
                """, """
                package app

                fn first() -> String {
                    val n: String? = System.getenv("X")
                    println(n!!.length())
                    return System.getenv("Y")!!
                }

                fn name(m: java.util.Map<String, String>) -> String? {
                    val v: String? = m.get("k")
                    return v
                }
                """);
        assertEquals(List.of("Add `!!` after `n`", "Add `!!` after the call of `getenv`", "Make the result type `String?`"), titles);
    }

    public void testCopiesAVarThatALambdaUsesToAVal() {
        assertEquals(List.of("Copy `v` to a `val` before the statement"), fix("""
                package app

                fn main() {
                    var v = "x"
                    if (v.isEmpty()) {
                        println(v)
                    }
                    val r = java.util.List.of("a")
                        |> map { it + v + v.length() }
                    v = "y"
                    println(r)
                }
                """, """
                app/Main.axl:9:23: error: a lambda uses a `var` that changes; copy it to a `val` first [AXL100]
                app/Main.axl:9:27: error: a lambda uses a `var` that changes; copy it to a `val` first [AXL100]
                """, """
                package app

                fn main() {
                    var v = "x"
                    if (v.isEmpty()) {
                        println(v)
                    }
                    val vCopy = v
                    val r = java.util.List.of("a")
                        |> map { it + vCopy + vCopy.length() }
                    v = "y"
                    println(r)
                }
                """));
    }

    public void testOffersNoFixWhereTheCodeIsNotWhatTheMessageNames() {
        myFixture.configureByText("Main.axl", "package app\n\nfn main() {\n    println(m.size)\n}\n");
        int offset = myFixture.getFile().getText().indexOf("size");
        assertNull(MessageFixes.fixFor(myFixture.getFile(), offset, "`List<Int>` has no field `length`; `length` is a method: `length()`"));
        assertNull(MessageFixes.fixFor(myFixture.getFile(), offset, "`n` may be null: use `?.`, `?:`, a null check or `!!`"));
    }

    /** The translator's messages while typing get the fixes too, also a syntax error the PSI parser reports differently. */
    public void testFixesTheTranslatorsHabitMessages() {
        myFixture.configureByText("Main.axl", "package app\n\nfn make() {\n    val b = n<caret>ew StringBuilder()\n}\n");
        myFixture.launchAction(myFixture.findSingleIntention("Remove `new`"));
        myFixture.checkResult("package app\n\nfn make() {\n    val b = StringBuilder()\n}\n");

        myFixture.configureByText("Main.axl", "package app\n\nfu<caret>n helper() {\n}\n");
        myFixture.launchAction(myFixture.findSingleIntention("Change to `fn`"));
        myFixture.checkResult("package app\n\nfn helper() {\n}\n");

        myFixture.configureByText("Main.axl", """
                package app

                fn main() {
                    val xs = java.util.List.of(1)
                    xs.forEach <caret>{ println(it) }
                    xs.subList(0, 1).forEach() { println(it) }
                }
                """);
        myFixture.launchAction(myFixture.findSingleIntention("Put the lambda inside the parentheses"));
        myFixture.checkResult("""
                package app

                fn main() {
                    val xs = java.util.List.of(1)
                    xs.forEach({ println(it) })
                    xs.subList(0, 1).forEach() { println(it) }
                }
                """);
    }
}
