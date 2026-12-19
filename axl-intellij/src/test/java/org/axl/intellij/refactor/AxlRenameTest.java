package org.axl.intellij.refactor;

import com.intellij.psi.PsiFile;
import com.intellij.refactoring.BaseRefactoringProcessor;
import com.intellij.refactoring.rename.RenamePsiElementProcessor;
import com.intellij.refactoring.util.CommonRefactoringUtil;
import com.intellij.testFramework.LightProjectDescriptor;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;
import org.axl.intellij.psi.AxlFile;
import org.axl.intellij.psi.AxlNamedElement;
import org.axl.intellij.psi.AxlTypeDeclaration;
import org.jetbrains.annotations.NotNull;

/** Rename and find usages with the language server's rules. */
public class AxlRenameTest extends LightJavaCodeInsightFixtureTestCase {

    private static final String NAMED = """
            package app

            interface Named {
                val name: String
                fn greet(other: String) -> String
            }

            data class Person(val name: String, val age: Int) : Named {
                fn greet(other: String) -> String = "hi " + other
            }

            data class Pet(val name: String) : Named {
                fn greet(other: String) -> String = "woof"
            }

            data class Place(val name: String)

            fn show(n: Named, p: Person, q: Place) -> String = n.name() + p.name() + q.name() + n.greet("a") + p.greet("b")
            """;

    @Override
    protected @NotNull LightProjectDescriptor getProjectDescriptor() {
        return JAVA_21;
    }

    private AxlTypeDeclaration type(int index) {
        return ((AxlFile) myFixture.getFile()).typeDeclarations().get(index);
    }

    private static final String LABELS = """
            package app

            fn label(text: String) -> String = "<" + text + ">"

            fn main() {
                val label = "top"
                println(label(label))
            }
            """;

    public void testRenamesTheLocalArgumentWithoutRenamingTheFunctionItCalls() {
        PsiFile file = myFixture.configureByText("Main.axl", LABELS);
        myFixture.renameElement(file.findReferenceAt(LABELS.indexOf("label))")).resolve(), "caption");
        myFixture.checkResult(LABELS.replace("val label", "val caption").replace("label(label)", "label(caption)"));
    }

    public void testRenamesTheFunctionAndItsParameterLabelDespiteTheLocalOfTheSameName() {
        String source = LABELS.replace("label(label)", "label(text = label)");
        AxlFile file = (AxlFile) myFixture.configureByText("Main.axl", source);
        myFixture.renameElement(file.functions().getFirst().parameters().getFirst(), "value");
        myFixture.renameElement(file.functions().getFirst(), "wrap");
        myFixture.checkResult(source.replace("text", "value").replace("label(", "wrap("));
    }

    public void testFindsAndRenamesTheMembersOfANameInTypesConnectedThroughSupertypes() {
        myFixture.configureByText("Named.axl", NAMED);
        assertEquals(2, myFixture.findUsages(type(1).fields().getFirst()).size());
        assertEquals(2, myFixture.findUsages(type(0).methods().getFirst()).size());
        assertEquals(1, myFixture.findUsages(type(3).fields().getFirst()).size());

        myFixture.renameElement(type(1).fields().getFirst(), "title");
        String text = myFixture.getFile().getText();
        assertTrue(text, text.contains("    val title: String\n"));
        assertTrue(text, text.contains("data class Person(val title: String, val age: Int)"));
        assertTrue(text, text.contains("data class Pet(val title: String)"));
        assertTrue(text, text.contains("data class Place(val name: String)"));
        assertTrue(text, text.contains("n.title() + p.title() + q.name()"));
    }

    private static final String PLAYERS = """
            package app

            data class Player(val room: String, val hp: Int)

            private data class Pair(val left: Int, val right: Int)

            fn heal(p: Player, amount: Int) -> Player = p.withHp(hp = p.hp + amount)

            fn main() {
                val p = Player(room = "hall", hp = 3)
                val q = heal(p, amount = 2).withRoom("cellar")
                println(q.room + Pair(1, 2).withRight(right = 3).right)
            }
            """;

    public void testFindsAndRenamesTheWithersAndLabelsOfAFieldAndTheLabelsOfAParameter() {
        myFixture.configureByText("Players.axl", PLAYERS);
        assertEquals(3, myFixture.findUsages(type(0).fields().getFirst()).size());
        assertEquals(2, myFixture.findUsages(((AxlFile) myFixture.getFile()).functions().getFirst().parameters().get(1)).size());

        myFixture.renameElement(type(0).fields().getFirst(), "place");
        myFixture.renameElement(type(0).fields().get(1), "health");
        myFixture.renameElement(((AxlFile) myFixture.getFile()).functions().getFirst().parameters().get(1), "bonus");
        myFixture.renameElement(type(1).fields().get(1), "side");
        String text = myFixture.getFile().getText();
        assertTrue(text, text.contains("data class Player(val place: String, val health: Int)"));
        assertTrue(text, text.contains("fn heal(p: Player, bonus: Int) -> Player = p.withHealth(health = p.health + bonus)"));
        assertTrue(text, text.contains("val p = Player(place = \"hall\", health = 3)"));
        assertTrue(text, text.contains("val q = heal(p, bonus = 2).withPlace(\"cellar\")"));
        assertTrue(text, text.contains("println(q.place + Pair(1, 2).withSide(side = 3).side)"));
    }

    public void testRenamesTheWithersJavaCodeCalls() {
        PsiFile caller = myFixture.addFileToProject("app/Caller.java", """
                package app;

                class Caller {
                    Players.Player moved(Players.Player p) {
                        return p.withRoom("cellar").withHp(p.hp());
                    }
                }
                """);
        myFixture.configureFromExistingVirtualFile(myFixture.addFileToProject("app/Players.axl", PLAYERS).getVirtualFile());
        myFixture.renameElement(type(0).fields().getFirst(), "place");
        myFixture.renameElement(type(0).fields().get(1), "health");
        assertTrue(caller.getText(), caller.getText().contains("return p.withPlace(\"cellar\").withHealth(p.health());"));
    }

    public void testRefusesAMemberThatOverridesAJavaMethod() {
        myFixture.configureByText("Job.axl", """
                package app

                class Job : Runnable {
                    fn run() {
                        println(1)
                    }
                }

                data class Point(val x: Int) {
                    fn toString() -> String = "p"
                }
                """);
        for (AxlNamedElement method : java.util.List.of(type(0).methods().getFirst(), type(1).methods().getFirst())) {
            try {
                RenamePsiElementProcessor.forElement(method).substituteElementToRename(method, myFixture.getEditor());
                fail(method.getName());
            } catch (CommonRefactoringUtil.RefactoringErrorHintException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("which renaming it would stop overriding"));
            }
        }
        AxlNamedElement x = type(1).fields().getFirst();
        assertSame(x, RenamePsiElementProcessor.forElement(x).substituteElementToRename(x, myFixture.getEditor()));
    }

    public void testRenamesTheFileOfATypeNamedLikeIt() {
        PsiFile point = myFixture.addFileToProject("app/Point.axl", "package app\n\ndata class Point(val x: Int)\n");
        PsiFile main = myFixture.addFileToProject("app/Main.axl", "package app\n\nfn main() {\n    println(Point(1))\n}\n");
        myFixture.configureFromExistingVirtualFile(point.getVirtualFile());
        myFixture.renameElement(type(0), "Spot");
        assertEquals("Spot.axl", point.getName());
        assertTrue(main.getText(), main.getText().contains("println(Spot(1))"));
    }

    public void testReportsANewNameThatIsTakenAlready() {
        myFixture.addFileToProject("app/Spot.axl", "package app\n\nfn spot() = 1\n");
        PsiFile file = myFixture.addFileToProject("app/Shapes.axl", """
                package app

                data class Point(val x: Int, val y: Int)

                fn f(a: Int) -> Int {
                    val b = 2
                    return a + b
                }

                fn g() -> Int = f(1)

                fn h() -> Int = 2
                """);
        myFixture.configureFromExistingVirtualFile(file.getVirtualFile());
        AxlFile axl = (AxlFile) myFixture.getFile();
        assertConflict(() -> myFixture.renameElement(axl.functions().getFirst().parameters().getFirst(), "b"),
                "`b` is used already where the name is, at Shapes.axl:6");
        assertConflict(() -> myFixture.renameElement(type(0).fields().getFirst(), "y"), "`Point` has a member named `y` already");
        assertConflict(() -> myFixture.renameElement(type(0).fields().getFirst(), "hashCode"),
                "`hashCode` is a member of `java.lang.Object`, which `Point` would then override");
        assertConflict(() -> myFixture.renameElement(type(0), "Spot"), "the package `app` has a file Spot.axl, whose class is named `Spot`");
        assertConflict(() -> myFixture.renameElement(axl.functions().getFirst(), "h"), "`h` is used already where the name is, at Shapes.axl:10");
    }

    public void testWritesANewNameThatIsAWordOfAxolotlInBackticks() {
        myFixture.configureByText("Main.axl", "package app\n\nfn check(x: Int) -> Int = x\n\nfn main() {\n    println(check(1))\n}\n");
        myFixture.renameElement(((AxlFile) myFixture.getFile()).functions().getFirst(), "when");
        myFixture.checkResult("package app\n\nfn `when`(x: Int) -> Int = x\n\nfn main() {\n    println(`when`(1))\n}\n");
    }

    private static void assertConflict(Runnable rename, String message) {
        try {
            rename.run();
            fail(message);
        } catch (BaseRefactoringProcessor.ConflictsInTestsException e) {
            assertTrue(e.getMessages().toString(), e.getMessages().stream().anyMatch(m -> m.contains(message)));
        }
    }
}
