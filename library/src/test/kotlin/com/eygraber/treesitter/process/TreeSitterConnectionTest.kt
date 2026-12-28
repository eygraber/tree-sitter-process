package com.eygraber.treesitter.process

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TreeSitterConnectionTest {
  @get:Rule
  val directory = TemporaryFolder()

  @Test
  fun `one process parses sources of each grammar`() {
    process().use { process ->
      val kotlin = process.parse(TreeSitterGrammar.Kotlin, "class Größe(val x: Int)")
      val java = process.parse(TreeSitterGrammar.Java, "class A { int x; }")

      assertEquals("source_file", kotlin.rootKind)
      assertEquals(listOf("Größe"), kotlin.textsOf("type_identifier").take(1))
      assertEquals("program", java.rootKind)
      assertEquals(listOf("int x;"), java.textsOf("field_declaration"))
      assertEquals(emptyList(), kotlin.problems + java.problems)

      process.commands.close()
      assertEquals(0, process.exitCode())
    }
  }

  @Test
  fun `a source with an error still has a tree`() {
    process().use { process ->
      val parsed = process.parse(TreeSitterGrammar.Java, "class A { int = ; } class B {}")

      assertEquals("program", parsed.rootKind)
      assertTrue(parsed.problems.isNotEmpty())
    }
  }

  @Test
  fun `an empty source has only the root`() {
    process().use { process ->
      assertEquals("source_file", process.parse(TreeSitterGrammar.Kotlin, "").rootKind)
    }
  }

  @Test
  fun `a source that is too large fails before the process gets it`() {
    process().use { process ->
      assertFailsWith<IllegalArgumentException> {
        process.connection.parse(TreeSitterGrammar.Java, ByteArray(TreeSitterConnection.MAX_SOURCE_SIZE + 1))
      }
      assertEquals("program", process.parse(TreeSitterGrammar.Java, "class A {}").rootKind)
    }
  }

  @Test
  fun `the process ends after a command that it does not know`() {
    process().use { process ->
      // This reads the hello. On Windows, the process cannot end before that, because the pipe is too small for it.
      process.parse(TreeSitterGrammar.Java, "class A {}")

      process.commands.write(byteArrayOf(0x42, 0, 0, 0, 0))
      process.commands.flush()

      assertNotEquals(illegal = 0, actual = process.exitCode())
    }
  }

  @Test
  fun `the library knows its version`() {
    assertTrue(Regex("""\d+\.\d+\.\d+(-SNAPSHOT)?""").matches(TreeSitterProcess.version), TreeSitterProcess.version)
  }

  private fun process() = ParserProcess(directory.root.toPath())
}
