package org.axl.intellij.refactor;

import com.intellij.psi.PsiElement;
import com.intellij.testFramework.LightProjectDescriptor;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;
import com.intellij.testFramework.utils.parameterInfo.MockCreateParameterInfoContext;
import com.intellij.testFramework.utils.parameterInfo.MockParameterInfoUIContext;
import com.intellij.testFramework.utils.parameterInfo.MockUpdateParameterInfoContext;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.NotNull;

/** The parameters of Axolotl functions, Java methods and constructors at a call, as the language server's signature help shows them. */
public class AxlParameterInfoTest extends LightJavaCodeInsightFixtureTestCase {

    private static final String MAIN = """
            package app

            data class Point(val x: Int, val y: Int) {
                fn moved(dx: Int, dy: Int) -> Point = Point(x + dx, y + dy)
            }

            class Counter(val name: String) {
                constructor(name: String, vararg steps: Int) = this(name)
            }

            fn pad(s: String) -> String = pad(s, 1)

            fn pad(s: String, width: Int) -> String = s + " ".repeat(width)

            fn main() {
                val p = Point(1, 2)
                println(pad("a", Tools.scale(p.moved(1, 2).x(), 3)))
                val b = StringBuilder("x").append("y", 0, 1)
                val c = Counter("c", 1, 2)
                java.util.List.of(1).forEach({ println(it) })
                val q = p.withX(x = 3).moved(dx = 1, dy = 2)
            }
            """;

    @Override
    protected @NotNull LightProjectDescriptor getProjectDescriptor() {
        return JAVA_21;
    }

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        myFixture.addFileToProject("app/Tools.java", """
                package app;

                public final class Tools {
                    public static int scale(int value, int factor) { return value * factor; }
                }
                """);
        myFixture.configureFromExistingVirtualFile(myFixture.addFileToProject("app/Main.axl", MAIN).getVirtualFile());
    }

    /** The signatures, the highlighted one, and its current parameter; null where there is no parameter info. */
    private List<String> info(String before) {
        myFixture.getEditor().getCaretModel().moveToOffset(MAIN.indexOf(before) + before.length());
        AxlParameterInfoHandler handler = new AxlParameterInfoHandler();
        MockCreateParameterInfoContext create = new MockCreateParameterInfoContext(myFixture.getEditor(), myFixture.getFile());
        PsiElement arguments = handler.findElementForParameterInfo(create);
        if (arguments == null) {
            return null;
        }
        Object[] items = create.getItemsToShow();
        MockUpdateParameterInfoContext update = new MockUpdateParameterInfoContext(myFixture.getEditor(), myFixture.getFile(), items);
        update.setParameterOwner(arguments);
        assertEquals(arguments, handler.findElementForUpdatingParameterInfo(update));
        handler.updateParameterInfo(arguments, update);
        MockParameterInfoUIContext<PsiElement> ui = new MockParameterInfoUIContext<>(arguments);
        ui.setCurrentParameterIndex(update.getCurrentParameter());
        handler.updateUI((AxlParameterInfoHandler.Signature) update.getHighlightedParameter(), ui);
        String text = ui.getText();
        return List.of(Arrays.stream(items).map(i -> ((AxlParameterInfoHandler.Signature) i).text()).toList().toString(), text,
                ui.getHighlightStart() < 0 ? "" : text.substring(ui.getHighlightStart(), ui.getHighlightEnd()));
    }

    public void testShowsAxolotlFunctionsAndConstructorsAsWritten() {
        assertEquals(List.of("[Point(x: Int, y: Int)]", "Point(x: Int, y: Int)", "y: Int"), info("Point(1, "));
        assertEquals(List.of("[fn pad(s: String) -> String, fn pad(s: String, width: Int) -> String]",
                "fn pad(s: String, width: Int) -> String", "width: Int"), info("pad(\"a\", "));
        assertEquals(List.of("[fn pad(s: String) -> String, fn pad(s: String, width: Int) -> String]",
                "fn pad(s: String) -> String", "s: String"), info("println(pad("));
        assertEquals(List.of("[fn moved(dx: Int, dy: Int) -> Point]", "fn moved(dx: Int, dy: Int) -> Point", "dx: Int"),
                info("p.moved("));
        assertEquals(List.of("[Counter(name: String), Counter(name: String, vararg steps: Int)]",
                "Counter(name: String, vararg steps: Int)", "vararg steps: Int"), info("Counter(\"c\", 1, "));
    }

    public void testShowsWithersAsFunctionsAndTheParameterOfALabeledArgument() {
        assertEquals(List.of("[fn withX(x: Int) -> Point]", "fn withX(x: Int) -> Point", "x: Int"), info("p.withX("));
        assertEquals(List.of("[fn moved(dx: Int, dy: Int) -> Point]", "fn moved(dx: Int, dy: Int) -> Point", "dy: Int"),
                info("dx = 1, dy = "));
    }

    public void testShowsJavaMethodsWithAxolotlTypeNames() {
        assertEquals(List.of("[scale(value: Int, factor: Int) -> Int]", "scale(value: Int, factor: Int) -> Int", "factor: Int"),
                info("x(), "));
        List<String> append = info(".append(\"y\", 0, ");
        assertTrue(append.toString(), append.get(1).matches("append\\((\\w+: )?CharSequence\\??, (\\w+: )?Int, (\\w+: )?Int\\) -> StringBuilder"));
        assertTrue(append.toString(), append.get(2).endsWith("Int"));
        assertTrue(info("StringBuilder(").getFirst(), info("StringBuilder(").getFirst().matches(".*StringBuilder\\((\\w+: )?String\\??\\).*"));
    }

    public void testShowsNothingOutsideTheParenthesesOfACall() {
        assertNull(info("fn main("));
        assertNull(info("forEach({ "));
        assertTrue(info(".forEach(").get(1).startsWith("forEach("));
    }
}
