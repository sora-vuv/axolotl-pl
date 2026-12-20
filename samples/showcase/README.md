# A reader with three outcomes

Use JDK 21 and run these commands from the repository root.

```sh
./gradlew :axl-cli:installDist
export PATH="$PWD/axl-cli/build/install/axl/bin:$PATH"
axl --no-daemon check samples/showcase/src
axl --no-daemon run samples/showcase/src/app/Main.axl
axl --no-daemon build samples/showcase/src -s build/showcase/generated -d build/showcase/out
javap -classpath build/showcase/out app.Main
```

A successful check is silent. The program prints

```text
Ok[value=42]
Err[error=invalid: oops]
Err[error=missing]
```

In [Main.axl](src/app/Main.axl), each branch of the exhaustive `when` narrows
`input` to the matching data class. Only `Text` has a `raw()` accessor.
The reader doubles a valid integer in `Mode.DOUBLE`. The `attempt` expression
turns a Java parsing exception into an error value. On an error, `try` returns
that value from `parse` before the multiplication.

To reproduce the null diagnostic, temporarily replace `input.label()?.trim() ?: "missing"`
with `input.label().trim()` and repeat the check. Expect `AXL102` because `label`
can be null. Restore the safe call and fallback before building.

Inspect `build/showcase/generated/app/Main.java` for the generated records.
The class file shown by `javap` identifies its source as `Main.axl`.
