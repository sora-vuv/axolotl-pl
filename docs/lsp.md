# Language server

`axl-lsp` is a Language Server Protocol server over standard input and output, used by the
VS Code extension in `editors/vscode` and by the IntelliJ plugin (Ultimate) through the
platform's LSP support. Start it with the Error Prone JVM options (`axl-lsp` from
`./gradlew :axl-lsp:installDist` already has them).

| Feature | Details |
|---------|---------|
| Diagnostics while typing | Syntax and the translator's rules (`try` placement, shadowing, `$` in names, missing `package`, ...). Text that does not parse is parsed again with ANTLR's full prediction only around its errors, so a long file shows its syntax errors about as fast as it parses. The first document of a module is published as soon as it is read, before the module is: its syntax errors and the translator's checks, which translate it without the Java of the other files. The scan of the module and the compilation after a save are shown as progress (`window/workDoneProgress`) to clients that support it. A name used as a value that no parameter, local, property, function or import of the file declares is reported with the words javac uses (`unknown name `jdbk`; did you mean `jdbc`?`), on the lines changed since the last compilation. Types whose supertypes are Java classes or interfaces are left to the save, since their members may be the name, and so is a name that starts a package, such as `java`. |
| Diagnostics on save | The whole module is translated as the build translates it, with the types javac finds for values and the reads of data class fields, and compiled with javac, Error Prone and NullAway as the build does: Error Prone and NullAway check the code translated from `.axl` files, and the hand-written Java too only with `checkJava`; the messages are those `axl build` prints, sorted by position. The modules that include the file, such as its tests, are compiled too; errors appear on the `.axl` lines, also of files that are not open, and errors in Java sources on their own lines. A Java source or a file that is not open changed on disk is compiled the same way; changes in `build`, `target` and `out` are ignored. A later save translates the changed files, those of their package, those whose value types javac told and, when an edited file's declarations changed, all files; javac reads every source, but Error Prone and NullAway check only the files whose Java changed when no declaration changed, and the other files keep their last messages. A save that changes no Java does not run javac again. |
| Highlighting | TextMate grammar `editors/vscode/syntaxes/axl.tmLanguage.json` plus semantic tokens. An annotation, `@Test` or `@Marker(x = 1)`, is a `decorator` token (`storage.type.annotation` in the grammar) up to its name; its arguments are colored as the expressions they are. `.class` after a type is a keyword, and so are `break`, `continue` and the `use` of `use (val r = ...)`, a name elsewhere, also as the arm of a `when` statement, `2 -> continue`; an assignment arm, `else -> n += x`, is colored as the assignment it is, and hover and go to definition work inside it. The names of the methods an interface requires are `method` tokens, type parameters are `typeParameter` tokens where they are declared and used in their declaration, and the error name of an `attempt` or `use` handler (`else e -> f(e)`) is a `parameter` token where it is declared and used. |
| Formatting | `textDocument/formatting` replaces the lines the formatter of `axl fmt` ([formatter](fmt.md)) changes, as separate edits; a document with syntax errors, or one already formatted, gets no edits. The editor's tab size is ignored. |
| Completion | Keywords that fit the place (`use`, `break` and `continue` where a statement starts), names visible at the cursor (inside a `use` block its resource, in the handler the error name, in the methods of a data class its fields), `println`/`print`/`readLine`/`Ok`/`Err`, where a type is written also the type parameters in scope, the built-in types and the classes of `java.lang`, after `@` the annotation types among the imports, the file's package and `java.lang`, and after a dot the members of a type: static members of a class, instance members of a declared, inferred or narrowed type, of a constructor call and of `this` (for an interface the methods it requires, with their result types as Axolotl writes them); in imports the packages, classes and static members. A generic function is listed with its signature, `fn largest<T : Comparable<T>>(xs: List<T>) -> T?`, and a value of a type parameter type has the members of its bound. The fields of an enum complete on its constants (`Planet.EARTH.`), the inherited members of a class that extends a Java class on its instances. After a dot on a data class value also its withers (`withRoom(room: String)`), also those a private data class has not generated yet; at the start of an argument of a call of an Axolotl declaration the labels of the parameters (`name = `), the one of that argument first. Where a name or a type is written, the classes of the file's package are offered, and for a word that starts with a capital letter the public classes of the JDK, the classpath and the module that start with it, each with the import it needs as an additional text edit. After a dot the members of the type come before the inherited ones and those of `Object`. |
| Go to definition | Locals, parameters, type parameters and functions in the file; functions of other `.axl` files through `import fn` or `Class.fn`; fields and methods of data classes, fields and constants of enums, members of classes and interfaces, types nested in other files and types written `Outer.Member` and their members; the resource and the error name of a `use` statement; Java classes and members in Java source roots. A wither leads to the field it changes, a label (`Order(id = "1")`) to the parameter or field it names. |
| Hover | Declared, inferred or narrowed type of a name in Axolotl's names, members of Axolotl types (an interface lists the values and methods it requires, a data class the methods of its body), declarations with their type parameters (`data class Pair<A, B>(...)`, `fn largest<T : Comparable<T>>(xs: List<T>) -> T?`; a `T` shows the declaration that takes it), an enum with its fields (`enum Planet(val mass: Double, val radius: Double)`), a class with the Java class it extends (`class Worker : Thread(...)`), and the Java generated from the line. A wither shows as `fn withRoom(room: String) -> Player`, a label as the parameter it names. Members of Java classes show as Axolotl writes them, Java classes by kind and qualified name, the segments of an import as the package or class they name, and the stages of a pipe with their meaning and the type of `it`. |
| Find references | The uses of the declaration under the cursor in the `.axl` files of the modules that see it, the tests too: top-level functions and values, types, members, parameters and locals. An interface method or value counts together with its implementations in `.axl` files. Overloads count separately. A field of a data class includes its withers and the labels that name it; a parameter includes the labels that name it, in all files, and an annotated property of a data class counts as any other. A type named in `{@link Type}` or `{@link Type#member}` of a doc comment is a use; other words of comments are not. |
| Rename | `textDocument/rename` with `prepareRename`, for the names that find references finds. It refuses with a reason: a name declared in Java code, a name a Java source of the module may use (its name and its owner's name appear in the file), a member that overrides a method of a Java supertype or of `Object`, a member whose name is written after a value of unknown type, an overloaded method when unknown argument types prevent choosing the overload, and a new name that is already visible where the name is used or declared in the same function. Words of comments are not renamed, `{@link}` references are. A new name that is an Axolotl keyword is written in backticks. A type named like its file renames the file as well, when the editor supports renaming files in an edit. A field renames its withers too (`withRoom` becomes `withPlace`) and its labels, a parameter its labels; a rename started on a wither takes a `with...` name and renames the field. |
| Quick fixes | For diagnostics whose message shows the rewrite: add the import the message names; `did you mean X`; `listOf(...)` to `List.of(...)` and the like; remove `new`; `xs.size` to `xs.size()`; move a lambda written after a call into its parentheses; add `!!` after a value or call that may be null; add `?` to a result type; copy a `var` a lambda uses to a `val` before the statement; change a misspelled method to the one the message names (`lenght()` to `length()`). A new import goes after the last import written in the file, or after `package` if there are none. |
| Signature help | After `(` and `,` of a call: the functions, methods and constructors it may call, the one that fits the number and the types of the arguments marked, also when the arguments are calls or chains. Axolotl declarations show as written. Java methods show with Axolotl type names and the parameter names javac knows, from Java sources and from classes compiled with `-parameters`; other parameters show their type only. Withers show as functions, `fn withRoom(room: String) -> Player`; a labeled argument marks its parameter as any other. |
| Outline | The functions, values and types of a file; below a type its fields (an enum's too), enum constants, properties and methods (a data class body's too), each with the range of its text. |
| Command `axl.showGeneratedJava` | Returns the Java translation of a document. |

The server can combine consecutive edits to the same document while
they wait to be processed. A request or save sees the text that preceded
it. Closing and reopening a document starts a new sequence of edits.

When a declaration changes, the server retries failed translations
that could now succeed. For example, saving a function with corrected
parameter names can clear an argument label error in a caller in
another package. Open files keep their unsaved text. If the caller
still has an error elsewhere, the server uses the declarations it can
translate to infer types in other files.

## Method references

In `val read: IntSupplier = invoice::total`, navigating from `total` opens the
declaration on the invoice type. Renaming a local variable called `total`
leaves this reference alone. Renaming the field changes the reference too,
including a reference to its wither such as `invoice::withTotal`.

For overloads the server uses the method selected by javac for the expected
functional interface. A reference like `Invoice::total` has no argument list
of its own. If the server cannot resolve a reference that might use the
declaration, it can refuse the rename. Resolve errors in the expression and
give the callback an explicit interface type. If two declarations contain
references with the same name on one line, move them to separate lines.
The generated Java can put the declarations in a different order.

## Source documentation in hovers

Hover shows the resolved Axolotl declaration's doc comment between its signature
and generated Java, including declarations imported from another source file.
Function parameters and class/data-class fields can show their owner's `@param`
description; a field's own doc comment takes precedence. Unsaved comment edits
are reflected in the hover.

Inline `{@code ...}`, `{@literal ...}`, `{@link ...}` and `{@linkplain ...}` are
formatted for Markdown, including braces and backtick identifiers in code.
References show their label or member name. Common block tags such as `@param`,
`@return`, `@throws` and `@deprecated` show their descriptions. Documentation is
read from Axolotl sources; this does not load documentation from Java dependency
jars or expand `{@inheritDoc}`.
Unicode escape examples and backslash runs are preserved as authored, including
inside inline code; an explicitly written HTML entity remains distinct.

## Modules and classpath

The server looks for module descriptions in the workspace:

- `axl.json` in a module directory, written by hand;
- `build/axl/axl.json`, written by the Gradle task `axlLspConfig`;
- `target/axl/axl.json`, written by the Maven goal `axl:lsp-config`.

```json
{
  "sourceRoots": ["src/main/axl"],
  "javaSourceRoots": ["src/main/java"],
  "classpath": ["/home/me/.m2/repository/com/example/lib/1.0/lib-1.0.jar"],
  "strictNull": true,
  "allOpen": ["com.example.Proxied"],
  "trustedPackages": ["picocli"],
  "javaRelease": 21,
  "inlineElvis": false
}
```

`allOpen` lists the build's own annotations that leave a class open to the subclasses frameworks make, and classes of the build to leave open, as `--all-open`
and the plugins' `allOpen` do. `trustedPackages` lists what strict null mode trusts, as `--trust` does. `strictNull` is true when left out, as in the
builds; `false` trusts Java code without nullness annotations. `axlLspConfig` and `axl:lsp-config` write it from the build's setting.

`nullAway` is false when the build does not run Error Prone and NullAway (`axl { nullAway = false }`), `checkJava` is true when it runs them on the
hand-written Java too, and `testCode` is true for a test source set, whose code Error Prone is told is test code. All three are written by
`axlLspConfig` (and `nullAway` and `checkJava` by `axl:lsp-config`); left out they are true, false and false, and a `src/test/axl` module found
without a description has `testCode` true. `javaRelease` and `inlineElvis` are the build's settings of the same name; the
Maven goal takes `maven.compiler.release` when the project sets it. The server does not run annotation processors (`-proc:none`), so the errors of a module that uses
Lombok, MapStruct or Micronaut's processors may differ from the build's.

A description of several modules lists them under `"modules"`, each with the fields above. A
module lists its own source roots first, then the ones it only sees, so that the tests use the
main sources while the main sources do not see the tests or their libraries:

```json
{
  "modules": [
    {"sourceRoots": ["src/main/axl"], "javaSourceRoots": ["src/main/java"], "classpath": ["lib/a.jar"]},
    {"sourceRoots": ["src/test/axl", "src/main/axl"], "javaSourceRoots": ["src/test/java", "src/main/java"],
     "classpath": ["lib/a.jar", "lib/junit.jar"]}
  ]
}
```

Once the server checks the main module, it keeps that module's diagnostics for its Java
sources. A test module may see more libraries or use a different Java release. Its check
can report on shared files until the first check of the main module.

`"javaSourcepath"` lists Java source roots that a module reads but does not compile, such as those
of the projects it depends on, whose class files are on its classpath: javac takes a class from
there when its source is newer than its class file, and errors in those sources are not shown.

Relative paths are relative to the module directory. A description that is not valid JSON of this
shape is skipped with a warning. The search skips `build`, `target` and `out` directories, apart
from the descriptions the plugins write there, and hidden directories such as `.git`. When a
description changes or a `src/NAME/axl` directory appears, the server finds the modules again, so
running `axlLspConfig` or `axl:lsp-config` needs no restart of the editor.

Without a description, every `src/NAME/axl` directory is a module with `src/NAME/java` as its
Java sources and only the Axolotl runtime on the classpath. Every source set other than `main`, such as `src/test/axl`, also sees `src/main/axl`
and `src/main/java`, as in Gradle and Maven. A file outside every module belongs to a module of
its own source root, found from its package. In every module, `.java` files next to `.axl` files in
the directory of their package are Java sources too, as `axl check` takes them.

A client that knows the modules can pass them as the initialization option `modules`, a list of
module entries as in a description, with absolute paths and the module directory as `"root"`.
The server then takes those modules and looks for no descriptions. The IntelliJ plugin does this
with the source roots and libraries of the IntelliJ modules.

### Multi-project builds

In a build of several projects, such as `samples/multi-module-gradle` where `app` depends on
`core`, the directory layout does not tell which project uses which, so without descriptions
`app` gets false errors for everything it takes from `core`. Run `axlLspConfig`: the description
of `app` then lists the `.axl` source roots of `core` after its own, so edits to them are seen in
`app` before a build, and `core`'s Java source roots as its `javaSourcepath`. `core`'s Java is not
compiled with `app`'s classpath: its classes come from `core`'s build output, or from its sources
where they are newer. The libraries stay those `app` compiles against: one that `core` takes with
`implementation` is not offered in `app`, since `compileJava` would not find it there either.
`axl:lsp-config` writes the classpath as Maven resolves it, so a sibling Maven module is seen
through its compiled classes or its installed jar, which only a build updates.

## VS Code

`./gradlew :axl-lsp:vsix` (needs Node.js) copies the server into the extension and packages
`editors/vscode/axolotl-0.4.0.vsix`. Install it with `code --install-extension axolotl-0.4.0.vsix`.
