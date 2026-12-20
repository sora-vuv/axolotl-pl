# Programs of a newcomer

Three small programs written from the documentation alone, as someone new to Axolotl would.

- `report`: a command-line report over `sales.csv`, written for `axl run src/report/Main.axl sales.csv [n]`. Gradle
  compiles the same directory and runs it twice (`runs/*.args`), comparing what it prints with `runs/*.out`.
- `shop`: a library with enums, data classes, a sealed type and `Result`, with a Java class that uses it
  (`Receipt.java`) and 6 JUnit tests, which pass.
- `client`: an HTTP client that reads users and posts from a JSON API and falls back to a local
  `com.sun.net.httpserver` server that serves `users.json`. It is compiled, not run, since it needs the network.
  Changed for the current compiler: `Main.axl` tests the result of Jackson's `readTree`, which may be null, with
  `root == null || ...` (strict null mode is the default).

Run them with `./gradlew :corpus:app-newcomer`.
