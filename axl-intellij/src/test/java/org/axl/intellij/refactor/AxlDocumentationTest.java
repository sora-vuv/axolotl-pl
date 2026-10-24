package org.axl.intellij.refactor;

import com.intellij.codeInsight.documentation.DocumentationManager;
import com.intellij.lang.documentation.DocumentationMarkup;
import com.intellij.lang.documentation.DocumentationProvider;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.psi.PsiElement;
import com.intellij.testFramework.LightProjectDescriptor;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;
import java.util.regex.Pattern;
import org.axl.intellij.annotate.AxlServer;
import org.jetbrains.annotations.NotNull;

/** Hover and quick documentation: the declared, inferred or narrowed type of a name, as the language server's hover shows it. */
public class AxlDocumentationTest extends LightJavaCodeInsightFixtureTestCase {

    private static final String SOURCE = """
            package app

            import java.util.ArrayList
            import java.util.List

            sealed interface Shape {
                val name: String
                fn describe() -> String
            }

            data class Circle(val name: String, val radius: Double) : Shape

            data class Square(val name: String, val side: Double, val label: String?) : Shape {
                fn area() -> Double = side * side
            }

            enum Color { RED, GREEN }

            class Counter(val name: String, var step: Int) {
                var count: Int = 0

                fn next() -> Int {
                    count += step
                    return count
                }
            }

            fn largest<T : Comparable<T>>(xs: List<T>) -> T? = null

            fn join(separator: String, vararg parts: String) -> String = String.join(separator, parts)

            private fn twice(n: Int) -> Int = n * 2

            fn run(shape: Shape, text: String?) -> String {
                val label = "shape"
                var total = 0
                val items = ArrayList<String>()
                val c = Counter("c", 1)
                if (shape is Circle) {
                    return shape.name + shape.radius
                }
                for (i in 0 until 3) {
                    total += i
                }
                println(join("-", "a"))
                println(largest(items))
                println(twice(total))
                return when (shape) {
                    is Square -> shape.name + shape.label
                    else -> label + items + total + c.next() + text
                }
            }
            """;

    @Override
    protected @NotNull LightProjectDescriptor getProjectDescriptor() {
        return JAVA_21;
    }

    public void testShowsTheDeclaredTypeOfValuesAndParameters() {
        assertEquals("shape: Shape", docAt("fn run(sh<caret>ape: Shape, text: String?)"));
        assertEquals("text: String?", docAt("label + items + total + c.next() + te<caret>xt"));
        assertEquals("var count: Int", docAt("count += step\n        return co<caret>unt"));
        assertEquals("var step: Int", docAt("count += st<caret>ep"));
        assertEquals("val name: String", docAt("data class Circle(val na<caret>me: String"));
        assertEquals("val label: String?", docAt("val side: Double, val la<caret>bel: String?"));
    }

    public void testShowsTheTypeAValueTells() {
        assertEquals("val label: String", docAt("val la<caret>bel = \"shape\""));
        assertEquals("var total: Int", docAt("var to<caret>tal = 0"));
        assertEquals("val items: ArrayList<String>", docAt("val it<caret>ems = ArrayList<String>()"));
        assertEquals("val c: Counter", docAt("val <caret>c = Counter(\"c\", 1)"));
        assertEquals("val i: Int", docAt("total += <caret>i"));
        assertEquals("var total: Int", docAt("println(twice(to<caret>tal))"));
    }

    public void testShowsTheTypeATestNarrowsAValueTo() {
        assertEquals("shape: Circle", docAt("return sh<caret>ape.name + shape.radius"));
        assertEquals("shape: Square", docAt("is Square -> sh<caret>ape.name"));
        // outside the arm and the test it is the declared type
        assertEquals("shape: Shape", docAt("return when (sh<caret>ape)"));
    }

    public void testShowsFunctionsWithTheirSignatures() {
        assertEquals("fn largest<T : Comparable<T>>(xs: List<T>) -> T?", docAt("println(larg<caret>est(items))"));
        assertEquals("fn largest<T : Comparable<T>>(xs: List<T>) -> T?", docAt("fn larg<caret>est<T : Comparable<T>>"));
        assertEquals("fn join(separator: String, vararg parts: String) -> String", docAt("println(jo<caret>in(\"-\", \"a\"))"));
        assertEquals("private fn twice(n: Int) -> Int", docAt("println(tw<caret>ice(total))"));
        assertEquals("fn next() -> Int", docAt("c.ne<caret>xt()"));
        assertEquals("vararg parts: String", docAt("vararg par<caret>ts: String"));
    }

    public void testShowsTypesWithTheirMembers() {
        assertEquals("sealed interface Shape {\n    val name: String\n    fn describe() -> String\n}", docAt("shape: Sh<caret>ape, text"));
        assertEquals("data class Circle(val name: String, val radius: Double) : Shape", docAt("shape is Cir<caret>cle"));
        assertEquals("data class Square(val name: String, val side: Double, val label: String?) : Shape {\n    fn area() -> Double\n}",
                docAt("is Squ<caret>are ->"));
        assertEquals("class Counter(val name: String, var step: Int)", docAt("val c = Coun<caret>ter(\"c\", 1)"));
        assertEquals("enum Color", docAt("enum Co<caret>lor { RED"));
    }

    public void testShowsTheDeclarationThatTakesATypeParameter() {
        assertEquals("fn largest<T : Comparable<T>>(xs: List<T>) -> T?", docAt("xs: List<<caret>T>) -> T?"));
    }

    public void testLeavesTheHoverToTheLanguageServerWhileItRuns() {
        try {
            AxlServer.useLanguageServer(getProject(), () -> true);
            assertNull(docAt("fn run(sh<caret>ape: Shape, text: String?)"));
        } finally {
            AxlServer.useLanguageServer(getProject(), null);
        }
    }

    /** The documentation of the name at the caret, which the source has where the marked text, with its `<caret>`, stands. */
    private String docAt(String marked) {
        String plain = marked.replace("<caret>", "");
        assertEquals(marked, 1, SOURCE.split(Pattern.quote(plain), -1).length - 1);
        myFixture.configureByText("Main.axl", SOURCE.replace(plain, marked));
        PsiElement element = myFixture.getElementAtCaret();
        PsiElement original = myFixture.getFile().findElementAt(myFixture.getCaretOffset());
        DocumentationProvider provider = DocumentationManager.getProviderFromElement(element, original);
        String html = provider.generateDoc(element, original);
        return html == null ? null : StringUtil.unescapeXmlEntities(html.replace(DocumentationMarkup.DEFINITION_START, "")
                .replace(DocumentationMarkup.DEFINITION_END, ""));
    }
}
