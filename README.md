# tree-sitter-process

[![Maven Central](https://img.shields.io/maven-central/v/com.eygraber/tree-sitter-process)](https://central.sonatype.com/artifact/com.eygraber/tree-sitter-process)

Parses Kotlin and Java source with [tree-sitter] on the JVM. The parser runs in its own process, so it needs no JNI and
no native access flag. A crash in a grammar ends that process and not the JVM.

The artifacts have the compiled parser in them, so a build needs no C compiler. This project is not affiliated with
tree-sitter.

| Grammar | Source                    |
|---------|---------------------------|
| Kotlin  | [fwcd/tree-sitter-kotlin] |
| Java    | [tree-sitter-java]        |

## Setup

An app needs the library, and the natives of each platform that it runs on:

```kotlin
dependencies {
  implementation("com.eygraber:tree-sitter-process:0.1.0")

  runtimeOnly("com.eygraber:tree-sitter-process-natives-linux-arm64:0.1.0")
  runtimeOnly("com.eygraber:tree-sitter-process-natives-linux-x64:0.1.0")
  runtimeOnly("com.eygraber:tree-sitter-process-natives-macos-arm64:0.1.0")
  runtimeOnly("com.eygraber:tree-sitter-process-natives-macos-x64:0.1.0")
  runtimeOnly("com.eygraber:tree-sitter-process-natives-windows-arm64:0.1.0")
  runtimeOnly("com.eygraber:tree-sitter-process-natives-windows-x64:0.1.0")
}
```

The library needs Java 11 or newer. The Linux natives need glibc 2.17 or newer.

## Usage

```kotlin
val executable = directory.resolve(TreeSitterProcess.executableName)
checkNotNull(TreeSitterProcess.open()).use { Files.copy(it, executable) }
executable.toFile().setExecutable(true)

val process = ProcessBuilder(executable.toString()).redirectError(ProcessBuilder.Redirect.DISCARD).start()
val connection = TreeSitterConnection(input = process.inputStream, output = process.outputStream)

when(val answer = connection.parse(TreeSitterGrammar.Kotlin, "class A".encodeToByteArray())) {
  is TreeSitterAnswer.Parsed -> println(answer.nodes.kind(0))
  is TreeSitterAnswer.Refused -> println(answer.refusal)
}
process.destroy()
```

- One process parses one source at a time. Start more of them to parse in parallel.
- A call has no timeout. Stop the process to stop a call.
- A program in another language can use the executable through the [protocol].

## The Kotlin grammar

The build raises the dynamic precedence of three rules in the Kotlin grammar. Without it, the parser can read these
declarations as expressions:

- An annotated type that has a `public companion object`.
- An annotated extension property that has a getter on the next line and no type.
- An extension property that has its delegate on the line after `by`.

The build fails when a new version of the grammar no longer needs the change.

## Releases

[Renovate] updates tree-sitter and the grammars. A merged update of one of them starts a release. [sources.properties]
has the commits. The build checks the signature of the Zig compiler that it downloads.

## Development

The build downloads Zig and the sources with Git, so it needs no C compiler on the machine.

| Command                                                   | What it checks                              |
|-----------------------------------------------------------|---------------------------------------------|
| `./gradlew :library:test`                                 | The library with the natives of the machine |
| `./gradlew assemble`                                      | The natives of each platform compile        |
| `./gradlew -p build-logic test`                           | The build logic                             |
| `./gradlew detektMain detektTest && ./format --no-format` | The style                                   |

The checks of a pull request run the tests with the natives on Linux, macOS, and Windows, on arm64 and x64.

## License

This project has the MIT license. The compiled parser contains code with other licenses, which are in [licenses]. An
app that ships it must include their notices.

[fwcd/tree-sitter-kotlin]: https://github.com/fwcd/tree-sitter-kotlin
[licenses]: licenses
[protocol]: docs/protocol.md
[Renovate]: https://docs.renovatebot.com
[sources.properties]: native/sources.properties
[tree-sitter]: https://tree-sitter.github.io
[tree-sitter-java]: https://github.com/tree-sitter/tree-sitter-java
