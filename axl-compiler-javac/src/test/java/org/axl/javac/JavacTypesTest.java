package org.axl.javac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.axl.compiler.JavaTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
    void analysisDoesNotLoadPluginsFromDependencies(@TempDir Path tmp) throws Exception {
        Path dependency = tmp.resolve("library.jar");
        try (var jar = new JarOutputStream(Files.newOutputStream(dependency))) {
            jar.putNextEntry(new JarEntry("META-INF/services/com.sun.source.util.Plugin"));
            jar.write("example.AbsentPlugin".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            jar.closeEntry();
        }
        var types = new JavacTypes(List.of(dependency), List.of()).localTypes("p.Probe", SOURCE);
        assertEquals("int", types.get("count"), types.toString());
        Files.delete(dependency);
    }

    @Test
    void distinguishesCurrencyByLocaleFromCurrencyByCode() {
        String probe = """
                package p;
                import java.text.DecimalFormat;
                import java.util.Currency;
                import java.util.Locale;
                public class Probe {
                    static void $infer() {
                        var code = Currency.getInstance("USD");
                        var country = Currency.getInstance(Locale.US);
                        var formatted = new DecimalFormat().getCurrency();
                    }
                }
                """;
        Map<String, String> types = new JavacTypes(List.of(), List.of(), true).localTypes("p.Probe", probe);
        assertEquals("java.util.Currency", types.get("code"), types.toString());
        assertEquals(JavaTypes.NULLABLE + "java.util.Currency", types.get("country"), types.toString());
        assertEquals(JavaTypes.NULLABLE + "java.util.Currency", types.get("formatted"), types.toString());
    }

    @Test
    void distinguishesDateTimeFormatterParseOverloads() {
        String probe = """
                package p;
                import java.text.ParsePosition;
                import java.time.format.DateTimeFormatter;
                import java.time.temporal.TemporalQueries;
                public class Probe {
                    static void $infer() {
                        var fmt = DateTimeFormatter.ISO_DATE_TIME;
                        var value = fmt.parse("2025-03-30T09:15", new ParsePosition(0));
                        var zone = fmt.parse("2025-03-30T09:15", TemporalQueries.zoneId());
                        var id = TemporalQueries.zoneId().queryFrom(value);
                    }
                }
                """;
        Map<String, String> types = new JavacTypes(List.of(), List.of(), true).localTypes("p.Probe", probe);
        assertEquals("java.time.temporal.TemporalAccessor", types.get("value"), types.toString());
        assertTrue(types.get("zone").startsWith(JavaTypes.UNANNOTATED + "parse:"), types.toString());
        assertEquals(JavaTypes.NULLABLE + "java.time.ZoneId", types.get("id"), types.toString());
    }

    @Test
    void typesTheProbeLocalsFromTheDeclarationsOfTheOtherMethods() {
        Map<String, String> types = new JavacTypes(List.of(), List.of()).localTypes("p.Probe", SOURCE);

        assertEquals("java.util.List<String>", types.get("names"), types.toString());
        assertEquals("int", types.get("count"), types.toString());
        // The line of an error in a probe initializer is that of the source as given.
        assertTrue(types.get("wrong").startsWith(JavaTypes.ERROR + "13:undefined:"), types.toString());
    }
}
