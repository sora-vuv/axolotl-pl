package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.axl.compiler.JavaTypes;
import org.junit.jupiter.api.Test;

class JavacTypesTest {

    // The probe reads the declarations of the other methods but not their bodies, which javac leaves out.
    private static final String SOURCE = """
            package p;
            public final class Probe {
                static java.util.List<String> names() {
                    class Local {}
                    return java.util.List.of(new Local().toString());
                }
                static int broken() {
                    return "not an int";
                }
                static void $infer() {
                    var names = names();
                    var count = broken();
                    var wrong = names.size() + undefined;
                }
            }
            """;

    @Test
    void typesTheProbeLocalsFromTheDeclarationsOfTheOtherMethods() {
        Map<String, String> types = new JavacTypes(List.of(), List.of()).localTypes("p.Probe", SOURCE);

        assertEquals("java.util.List<String>", types.get("names"), types.toString());
        assertEquals("int", types.get("count"), types.toString());
        // The line of an error in a probe initializer is that of the source as given.
        assertTrue(types.get("wrong").startsWith(JavaTypes.ERROR + "13:undefined:"), types.toString());
    }
}
