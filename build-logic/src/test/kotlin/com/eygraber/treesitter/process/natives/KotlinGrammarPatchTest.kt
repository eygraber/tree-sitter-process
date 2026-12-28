package com.eygraber.treesitter.process.natives

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KotlinGrammarPatchTest {
  private val directory: File = createTempDirectory("grammar-patch").toFile()

  @AfterTest
  fun deleteDirectory() {
    directory.deleteRecursively()
  }

  @Test
  fun `the rules get a precedence and the rest stays the same`() {
    val patched = patch(
      "REDUCE(sym_companion_object, 4, 0, 0)",
      "REDUCE(sym_property_declaration, 3, 0, 1), SHIFT(2)",
      "REDUCE(sym_property_delegate, 2, 0, 0)",
      "REDUCE(sym_class_declaration, 2, 0, 0)",
    )

    assertEquals(
      listOf(
        "REDUCE(sym_companion_object, 4, 1, 0)",
        "REDUCE(sym_property_declaration, 3, 1, 1), SHIFT(2)",
        "REDUCE(sym_property_delegate, 2, 1, 0)",
        "REDUCE(sym_class_declaration, 2, 0, 0)",
      ),
      patched,
    )
  }

  @Test
  fun `a rule that already has a precedence fails`() {
    val failure = assertFailsWith<IllegalStateException> { patch("REDUCE(sym_companion_object, 4, 2, 0)") }

    assertContains(failure.message.orEmpty(), "companion_object the dynamic precedence 2")
  }

  @Test
  fun `a rule without a reduction fails`() {
    val failure = assertFailsWith<IllegalStateException> {
      patch("REDUCE(sym_companion_object, 4, 0, 0)", "REDUCE(sym_property_delegate, 2, 0, 0)")
    }

    assertContains(failure.message.orEmpty(), "[property_declaration]")
  }

  private fun patch(vararg lines: String): List<String> {
    val parser = directory.resolve("parser.c").apply { writeText(lines.joinToString("\n")) }
    val target = directory.resolve("patched.c")
    KotlinGrammarPatch.patch(parser = parser, target = target)
    return target.readLines()
  }
}
