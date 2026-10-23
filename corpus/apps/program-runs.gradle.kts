// Runs the program of a project once for each runs/<name>.out and compares what it prints with that file.
// runs/<name>.args holds the arguments, one per line, and runs/<name>.in the standard input.

val runtimeClasspath = the<SourceSetContainer>()["main"].runtimeClasspath
val mainClassName = the<JavaApplication>().mainClass

val runs = fileTree("runs") { include("*.out") }.files.sortedBy { it.name }.map { expected ->
    val name = expected.name.removeSuffix(".out")
    val arguments = file("runs/$name.args")
    val input = file("runs/$name.in")
    val actual = layout.buildDirectory.file("runs/$name.out")
    tasks.register<JavaExec>("run" + name.replaceFirstChar { it.uppercase() }) {
        description = "Runs the program with runs/$name.* and compares what it prints with runs/$name.out."
        group = "verification"
        classpath = runtimeClasspath
        mainClass = mainClassName
        workingDir = projectDir
        if (arguments.exists()) {
            args(arguments.readLines().filter { it.isNotEmpty() })
        }
        inputs.files(expected, arguments, input).withPropertyName("runFiles")
        outputs.file(actual)
        doFirst {
            val task = this as JavaExec
            if (input.exists()) {
                task.standardInput = input.inputStream()
            }
            val out = actual.get().asFile
            out.parentFile.mkdirs()
            task.standardOutput = out.outputStream()
        }
        doLast {
            val task = this as JavaExec
            task.standardOutput.close()
            if (input.exists()) {
                task.standardInput.close()
            }
            val printed = actual.get().asFile.readText().replace("\r\n", "\n")
            check(printed == expected.readText().replace("\r\n", "\n")) {
                "the program printed ${actual.get().asFile}, which differs from $expected"
            }
        }
    }
}

tasks.named("check") {
    dependsOn(runs)
}
