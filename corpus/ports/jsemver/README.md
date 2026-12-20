# jsemver, ported to Axolotl

A port of [jsemver](https://github.com/zafarkhaja/jsemver), the Semantic Versioning library, made from commit
`75b5abe97ca55c4569ea84e09330db22a0df2db7` (version 0.10.2, 2024-01-14). MIT License: see `LICENSE`, copied from that
commit. Every file here is a modified version of the upstream file of the same name or new, as listed below.

## Sources

- `src/main/axl` (22 files): `Version` (with its Builder and serialization proxy), `VersionParser` (with
  `CharType`), `Parser` and `UnexpectedCharacterException`; in `expr`, `Expression`, `CompositeExpression`, the nine
  expressions (`And`, `Or`, `Not`, `Equal`, `NotEqual`, `Greater`, `GreaterOrEqual`, `Less`, `LessOrEqual`),
  `ExpressionParser`, `Lexer`, `Token` (with `Token.Type`), `LexerException` and `UnexpectedTokenException`; in
  `util`, `Stream` and `UnexpectedElementException`.
- `src/main/java`: `ParseException`, which three exception classes extend, and the three `package-info.java` files,
  unchanged. New Java: `VersionArrays`, `BuilderArrays`, `StreamArrays`, `UnexpectedCharacterArrays`,
  `UnexpectedTokenArrays` and `VersionParserStatics` (arrays and varargs), `CompositeExpressionStrings`
  (`interpret(String)` next to `interpret(Version)`) and `Checked` (throws from `readObject` without declaring it).

## Tests

`src/test/java` is the upstream test tree (19 Java files), all included. Six files are adapted, `upstream-tests.diff`
shows how: static members of nested types are reached through their outer type (`VersionParser.forCharacter`, the
`CompositeExpression` helpers), `Lexer.Token.Type` is `Token.Type` (types nest one level only), and `Stream` takes a
`List` instead of an array.

Excluded in `build.gradle.kts`: ten test methods (eleven tests) that pass null for a parameter that the code ignores
(`parse(null)`, `interpret(null)`) or checks itself with an `IllegalArgumentException`. The parameter checks that the
compiler generates throw a `NullPointerException` first.

Result: 323 tests, all pass.
