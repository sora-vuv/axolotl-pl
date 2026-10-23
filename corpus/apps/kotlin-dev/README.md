# Programs of a Kotlin developer

Three small programs written by someone who knows Kotlin, to see which Kotlin habits carry over.

- `adventure`: a text adventure as a state machine of sealed types, written for `axl run game/Main.axl`. Gradle
  compiles the same directory and plays three games from `runs/*.in` (a win, a death and a quit), comparing what it
  prints with `runs/*.out`.
- `money`: a money library with a sealed error type, 8 tests in Axolotl and a Java caller test, which pass.
- `order-service`: an Axolotl port of a small Kotlin order service, written for `axl run shop/Demo.axl`. Gradle runs
  the demo and compares what it prints with `runs/demo.out`, which is also what the Kotlin original printed. The
  Kotlin original is not kept.

Run them with `./gradlew :corpus:app-kotlin-dev`.
