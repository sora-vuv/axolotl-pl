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

    private static final String FORMATTER = """
            package app

            interface Formatter {
                fn render(n: Int) -> String
                fn render(text: String) -> String
            }

            class Labels : Formatter {
                fn render(text: String) -> String = "text " + text
                fn render(n: Int) -> String = "number " + n
            }

            fn main() {
                val labels = Labels()
                val f: Formatter = labels
                println(f.render(1))
                println(f.render("a"))
                println(labels.render(2))
                println(labels.render("b"))
            }
            """;

    public void testOverloadedInterfaceMethodRenamesOnlyItsImplementation() {
        myFixture.configureByText("Main.axl", FORMATTER);
        myFixture.renameElement(type(0).methods().getFirst(), "number");
        myFixture.checkResult(FORMATTER.replace("render(n:", "number(n:")
                .replace("render(1)", "number(1)").replace("render(2)", "number(2)"));
    }

    public void testOverloadedImplementationRenamesOnlyItsInterfaceMethod() {
        myFixture.configureByText("Main.axl", FORMATTER);
        myFixture.renameElement(type(1).methods().getFirst(), "describe");
        myFixture.checkResult(FORMATTER.replace("render(text:", "describe(text:").replace("render(\"", "describe(\""));
    }

    public void testOverloadedInterfaceMethodFindsUsagesOfItsImplementation() {
        myFixture.configureByText("Main.axl", FORMATTER);
        assertEquals(java.util.List.of("f.render(1)", "labels.render(2)"), myFixture.findUsages(type(0).methods().getFirst())
                .stream().map(usage -> usage.getElement().getParent().getText()).sorted().toList());
    }

    public void testOverloadedMethodOfAnotherInterfaceKeepsItsName() {
        String source = """
                package app

                interface Numeric {
                    fn render(n: Int) -> String
                }

                interface Textual {
                    fn render(text: String) -> String
                }

                class Labels : Numeric, Textual {
                    fn render(text: String) -> String = text
                    fn render(n: Int) -> String = "number " + n
                }
                """;
        myFixture.configureByText("Main.axl", source);
        myFixture.renameElement(type(0).methods().getFirst(), "number");
        myFixture.checkResult(source.replace("render(n:", "number(n:"));
    }

    public void testOverloadedMethodOfGenericInterfaceUsesTheTypeArgument() {
        String source = """
                package app

                interface Formatter<T> {
                    fn render(value: T) -> String
                }

                class Labels : Formatter<String> {
                    fn render(n: Int) -> String = "number " + n
                    fn render(value: String) -> String = value
                }
                """;
        myFixture.configureByText("Main.axl", source);
        myFixture.renameElement(type(0).methods().getFirst(), "describe");
        myFixture.checkResult(source.replace("render(value:", "describe(value:"));
    }

    public void testOverloadedMethodWithoutArgumentsIsImplementedByADataClassField() {
        String source = """
                package app

                interface Named {
                    fn name(prefix: String) -> String = prefix + name()
                    fn name() -> String
                }

                data class Item(val name: String) : Named
                """;
        myFixture.configureByText("Main.axl", source);
        myFixture.renameElement(type(1).fields().getFirst(), "title");
        myFixture.checkResult(source.replace("name()", "title()").replace("val name", "val title"));
    }

    private static final String BOXED_STORE = """
            package app

            interface Store<T> {
                fn put(value: T) -> String
            }

            class Ints : Store<Int> {
                fn put(value: Long) -> String = "long " + value
                fn put(value: Int) -> String = "int " + value
            }

            class Mirror(val target: Ints) : Store<Int> {
                fn put(value: Int) -> String = target.put(value)
            }

            interface Source<T> {
                fn next() -> T
            }

            class Numbers : Source<Int> {
                fn next() -> Int = 5
            }

            data class Entry(val next: Int) : Source<Int> {
                fn forward(target: Ints) -> String = target.put(next)
            }

            interface HasNext<T> {
                val next: T
            }

            class Plain(val next: Int) : HasNext<Int>

            fn main() {
                val ints = Ints()
                val store: Store<Int> = ints
                println(store.put(1))
                println(ints.put(2L))
                println(ints.put(3))
                println(Mirror(ints).put(4))
                println(ints.put(Numbers().next()))
                val entry = Entry(6)
                println(entry.forward(ints))
                println(ints.put(entry.next()))
                println(ints.put(entry.next))
                val source: Source<Int> = entry
                println(ints.put(source.next()))
                val saved = source.next()
                println(ints.put(saved))
                val plain = Plain(7)
                println(ints.put(plain.next))
                println(ints.put(plain.next()))
            }
            """;

    public void testInheritedMethodWithBoxedParameterKeepsTheOtherOverload() {
        myFixture.configureByText("Main.axl", BOXED_STORE);
        myFixture.renameElement(type(0).methods().getFirst(), "storeNumber");
        // The literals and the plain field widen to long. The generic parameters, results and accessors are boxed.
        myFixture.checkResult(BOXED_STORE.replace("put(", "storeNumber(")
                .replace("storeNumber(value: Long)", "put(value: Long)")
                .replace("storeNumber(2L)", "put(2L)").replace("storeNumber(3)", "put(3)")
                .replace("storeNumber(plain.next)", "put(plain.next)"));
    }

    private static final String INHERITED_KEY = """
            package app

            interface Keyed<K> {
                fn key() -> K
            }

            interface IntKeyed : Keyed<Int>

            data class Slot(val key: Int) : IntKeyed

            fn main() {
                val slot = Slot(3)
                val keyed: Keyed<Int> = slot
                println(keyed.key())
                println(slot.key())
            }
            """;

    private static final String OVERLOADED_KEY = INHERITED_KEY
            .replace("interface IntKeyed : Keyed<Int>", """
                    interface IntKeyed : Keyed<Int> {
                        fn key(prefix: String) -> String = prefix
                    }""")
            .replace("println(slot.key())", "println(slot.key())\n    println(slot.key(\"prefix\"))");

    public void testInheritedMethodRenamesTheFieldThroughAnIntermediateInterface() {
        myFixture.configureByText("Main.axl", INHERITED_KEY);
        myFixture.renameElement(type(0).methods().getFirst(), "id");
        myFixture.checkResult(INHERITED_KEY.replace("key()", "id()").replace("val key:", "val id:"));
    }

    public void testInheritedMethodRenamedFromFieldSkipsTheIntermediateOverload() {
        myFixture.configureByText("Main.axl", OVERLOADED_KEY);
        myFixture.renameElement(type(2).fields().getFirst(), "id");
        myFixture.checkResult(OVERLOADED_KEY.replace("key()", "id()").replace("val key:", "val id:"));
    }

    public void testInheritedOverloadLeavesTheNoArgumentAccessorResolvable() {
        PsiFile file = myFixture.configureByText("Main.axl", OVERLOADED_KEY);
        assertSame(type(2).fields().getFirst(), file.findReferenceAt(OVERLOADED_KEY.indexOf("slot.key()") + "slot.".length()).resolve());
    }

    public void testInheritedMembersStopAtACycleWhileEditing() {
        myFixture.configureByText("Cycle.axl", """
                package app

                interface First : Second {
                    val key: Int
                }

                interface Second : First
                """);
        AxlNamedElement key = type(0).fields().getFirst();
        assertEquals(java.util.List.of(key), AxlMembers.related(key));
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
