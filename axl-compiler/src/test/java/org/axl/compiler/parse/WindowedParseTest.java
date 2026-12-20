package org.axl.compiler.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;
import org.junit.jupiter.api.Test;

/** The parse of broken text with LL prediction only around its errors reports what LL prediction throughout does. */
class WindowedParseTest {

    private static final Path OVERRIDES = Path.of("src/main/axl/org/axl/compiler/check/Overrides.axl");

    private static final List<String> TYPED = List.of("        val zz = x.", "        if (zz) {", "        foo(a, ", "        zz = ",
            "        val q = when (x) {", "        p.withX(x = ");

    /** Asserts that both parses give the same errors, and that there are some. */
    private static void agrees(String text) {
        SourceParser.Result windowed = SourceParser.parse("Main.axl", "Main", text);
        assertFalse(windowed.diagnostics().isEmpty(), text);
        assertEquals(SourceParser.parseWithLl("Main.axl", "Main", text).diagnostics(), windowed.diagnostics());
    }

    /** The lines of a file with lines inserted before the given ones, the later insertions first. */
    private static String inserted(List<String> lines, List<Integer> at, List<String> added) {
        List<String> copy = new ArrayList<>(lines);
        for (int i = at.size() - 1; i >= 0; i--) {
            copy.add(at.get(i), added.get(i));
        }
        return String.join("\n", copy) + "\n";
    }

    @Test
    void agreesOnLinesBeingTypedAcrossAFile() throws IOException {
        List<String> lines = Files.readAllLines(OVERRIDES);
        for (int step = 1; step < 6; step++) {
            int at = lines.size() * step / 6;
            while (!lines.get(at).strip().startsWith("val ")) {
                at++;
            }
            for (String typed : TYPED) {
                agrees(inserted(lines, List.of(at), List.of(typed)));
            }
        }
    }

    @Test
    void agreesOnErrorsInSeveralDeclarations() throws IOException {
        List<String> lines = Files.readAllLines(OVERRIDES);
        List<Integer> starts = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).strip().startsWith("val ")) {
                starts.add(i);
            }
        }
        int last = starts.size() - 1;
        for (int i = 0; i < TYPED.size(); i++) {
            List<String> typed = List.of(TYPED.get(i), TYPED.get((i + 2) % TYPED.size()), TYPED.get((i + 4) % TYPED.size()));
            agrees(inserted(lines, List.of(starts.get(1), starts.get(last / 2), starts.get(last)), typed));
            agrees(inserted(lines, List.of(starts.get(last / 2), starts.get(last / 2 + 1)), typed.subList(0, 2)));
        }
    }

    @Test
    void agreesOnTokensRemovedAndAddedInTheConformanceCases() throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(Path.of("..", "tests", "conformance"))) {
            files = walk.filter(p -> p.toString().endsWith(".axl")).sorted().toList();
        }
        String[] inserts = {".", "(", ")", "{", "}", "=", ",", "x", "val", "->", "when", "else", "|>", "fn", "+", "init", "::"};
        Random random = new Random(7);
        for (int i = 0; i < files.size(); i += 4) {
            String text = Files.readString(files.get(i));
            List<? extends Token> tokens = new AxolotlLexer(CharStreams.fromString(text)).getAllTokens().stream()
                    .filter(t -> t.getChannel() == Token.DEFAULT_CHANNEL).toList();
            if (tokens.isEmpty()) {
                continue;
            }
            Token token = tokens.get(random.nextInt(tokens.size()));
            String insert = inserts[random.nextInt(inserts.length)];
            String broken = random.nextBoolean() ? text.substring(0, token.getStartIndex()) + text.substring(token.getStopIndex() + 1)
                    : text.substring(0, token.getStartIndex()) + insert + " " + text.substring(token.getStartIndex());
            SourceParser.Result windowed = SourceParser.parse("Main.axl", "Main", broken);
            assertEquals(SourceParser.parseWithLl("Main.axl", "Main", broken).diagnostics(), windowed.diagnostics(), files.get(i).toString());
        }
    }
}
