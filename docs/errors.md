# Error codes

Every diagnostic is printed as `file.axl:line:column: error: message [AXL100]`; the `axl` command, Gradle and Maven
end it with the code, so that it can be looked up here. (Maven's compile output keeps its own `[line,column]` form.)

| Code   | Meaning |
|--------|---------|
| AXL001 | Syntax error, often a habit from Java or Kotlin that the message explains. Also a warning about `downTo` and `step` in a counting `for` (one warning when both are written), which are going away (it shows the counting loop that replaces them), about a Kotlin string template such as `"Hello, $name"`, which keeps the `$` as text, and about a method that overrides nothing although a Java supertype has one of its name with other parameters, or of a close name; an annotation on the method, such as `@SuppressWarnings("AXL001")`, turns it off. |
| AXL002 | The file has no `package` declaration. |
| AXL003 | `$` in a name; it is reserved for generated names. |
| AXL004 | A local variable or parameter shadows another one. |
| AXL005 | `return try e`; write `return e`. |
| AXL006 | `try` inside a lambda whose own non-null `Result` result is not established, `mapResult` inside a lambda, or either inside `attempt` or after `?.`. |
| AXL007 | `try` or `mapResult` outside a function that returns `Result`. |
| AXL008 | Assignment to a `val` or a parameter. |
| AXL009 | A missing type: a top-level `val` or a class property whose type cannot be inferred, also with the compiler, a local initialized with `null` or a lambda, or the element type of `mapResult`. |
| AXL010 | A name declared twice in the same scope. |
| AXL011 | A Java keyword used as a name. |
| AXL012 | The file name is not a valid class name. |
| AXL013 | An unknown pipe stage, wrong arguments of a stage, or an ending stage that is not last. |
| AXL014 | Warning: the package does not match the file's directory. |
| AXL015 | Two files declare the same class, or generating Java would overwrite a source, an edited output or a symbolic link. See [upgrading](upgrading.md#build-and-tools) for outputs from older builds. |
| AXL016 | A top-level value or a property of a class reads one declared after it, directly or through a function, lambda or value of the file or a function of another file, or values of two files read each other. |
| AXL017 | A data class or class does not give a value that an interface of the file requires, or gives it with a type that does not fit, such as `String?` for `String`; a data class field gives a method without parameters of its name. A method of the name with other parameter types is an overload when another method implements the interface's. |
| AXL018 | Warning: code that has no effect, such as `!!`, `?.`, `?:` or a comparison with `null` on a name whose written type is not nullable, `?:` after an operator's result or a literal, which is never null, `null!!`, or a `var` that is never assigned again; or a call on a line of its own whose `Result` is dropped (handle the `Err` with `try` or `if (r is Err)`, or keep it with `val unused = ...`). |
| AXL100 | Any other javac or Error Prone finding, moved to the `.axl` line. Unknown names, type mismatches, wrong arguments and missing returns are reworded in Axolotl terms (`Int`, not `int` or `java.lang.Integer`), and Error Prone findings are shown without their `[Tag]`; the first warning of each Error Prone check in a build names the check and the `@SuppressWarnings("Check")` that turns it off. An error that only follows from an earlier one, such as the uses of a name whose import failed, is left out, and an unknown type, or a type of another file used as a value such as `Level.LOW`, that is used several times in a file is reported once, at its first use, with the import to add, also when it is used both as a type and as a value, as `Map<K, V>` and `Map.of()`. |
| AXL101 | `try` on a `Result` whose error type differs from the function's. |
| AXL102 | A value that may be null is dereferenced, unboxed, stored, returned (also from a lambda), joined into a string with `+` or passed where null is not accepted; or an override changes the `?` of a Java method's parameter or result ("the parameter `ex` of `afterCompletion` may be null in `HandlerInterceptor`; declare it `ex: Exception?`"). |
| AXL103 | A member imported without `fn`/`val`. |
| AXL104 | Strict null mode: a value from Java code without nullness annotations is used without a check. |
| AXL105 | `try` on a value that is not a `Result`. |
