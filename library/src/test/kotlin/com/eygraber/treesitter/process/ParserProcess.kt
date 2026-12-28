package com.eygraber.treesitter.process

import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.assertIs
import kotlin.test.assertNotNull

internal class ParserProcess(directory: Path) : AutoCloseable {
  private val process: Process = run {
    val executable = directory.resolve(TreeSitterProcess.executableName)
    val bytes = assertNotNull(TreeSitterProcess.open(), "The natives of this platform are not on the classpath")
    bytes.use { Files.copy(it, executable) }
    executable.toFile().setExecutable(true)
    ProcessBuilder(executable.toString()).redirectError(ProcessBuilder.Redirect.INHERIT).start()
  }

  val connection = TreeSitterConnection(input = process.inputStream, output = process.outputStream)

  val commands: OutputStream get() = process.outputStream

  fun parse(grammar: TreeSitterGrammar, source: String): ParsedSource {
    val bytes = source.encodeToByteArray()
    val answer = assertIs<TreeSitterAnswer.Parsed>(connection.parse(grammar, bytes))
    return ParsedSource(source = bytes, nodes = answer.nodes)
  }

  fun exitCode(): Int {
    check(process.waitFor(10, TimeUnit.SECONDS)) { "The process did not end" }
    return process.exitValue()
  }

  override fun close() {
    process.destroyForcibly().waitFor(10, TimeUnit.SECONDS)
  }
}

internal class ParsedSource(
  private val source: ByteArray,
  private val nodes: TreeSitterNodes,
) {
  val problems: List<String>
    get() = (0 until nodes.size)
      .filter { nodes.isError(it) || nodes.isMissing(it) }
      .map { "${nodes.kind(it)} at ${nodes.start(it)}: ${text(it)}" }

  val rootKind: String get() = nodes.kind(0)

  fun count(kind: String): Int = (0 until nodes.size).count { nodes.isNamed(it) && nodes.kind(it) == kind }

  fun textsOf(kind: String): List<String> =
    (0 until nodes.size).filter { nodes.isNamed(it) && nodes.kind(it) == kind }.map(::text)

  private fun text(index: Int): String =
    source.decodeToString(startIndex = nodes.start(index), endIndex = nodes.end(index))
}
