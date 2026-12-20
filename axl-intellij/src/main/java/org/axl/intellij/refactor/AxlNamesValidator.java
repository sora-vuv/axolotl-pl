package org.axl.intellij.refactor;

import com.intellij.lang.refactoring.NamesValidator;
import com.intellij.openapi.project.Project;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;
import org.axl.compiler.parse.AxolotlLexer;
import org.jetbrains.annotations.NotNull;

/**
 * Names Axolotl accepts: one identifier token of the Axolotl lexer without `$`, or a word of Axolotl
 * that Java does not reserve, such as `when`, which is written in backticks; no Java keyword,
 * including the restricted identifiers the translator rejects.
 */
public final class AxlNamesValidator implements NamesValidator {

    /** Java's restricted identifiers, which the generated code cannot use as names; the keywords come from SourceVersion. */
    private static final Set<String> KEYWORDS = Set.of("var", "yield", "record", "sealed", "permits", "_");

    /** The words the lexer takes as keywords; a name like one, such as Mockito's `when`, is written in backticks. */
    private static final Set<String> LEXER_KEYWORDS = IntStream.rangeClosed(1, AxolotlLexer.VOCABULARY.getMaxTokenType())
            .mapToObj(AxolotlLexer.VOCABULARY::getLiteralName)
            .filter(literal -> literal != null && literal.matches("'[a-z]+'"))
            .map(literal -> literal.substring(1, literal.length() - 1))
            .collect(Collectors.toUnmodifiableSet());

    /** A name as it is written: `` `when` `` for `when`. */
    public static String quoted(String name) {
        return LEXER_KEYWORDS.contains(name) ? "`" + name + "`" : name;
    }

    @Override
    public boolean isKeyword(@NotNull String name, Project project) {
        return KEYWORDS.contains(name) || javax.lang.model.SourceVersion.isKeyword(name);
    }

    @Override
    public boolean isIdentifier(@NotNull String name, Project project) {
        if (LEXER_KEYWORDS.contains(name)) {
            return !isKeyword(name, project);
        }
        AxolotlLexer lexer = new AxolotlLexer(CharStreams.fromString(name));
        lexer.removeErrorListeners();
        List<? extends Token> tokens = lexer.getAllTokens();
        return tokens.size() == 1 && tokens.getFirst().getType() == AxolotlLexer.IDENTIFIER
                && tokens.getFirst().getText().equals(name) && name.indexOf('$') < 0 && !isKeyword(name, project);
    }
}
