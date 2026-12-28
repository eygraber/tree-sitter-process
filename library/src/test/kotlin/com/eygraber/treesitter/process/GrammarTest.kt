package com.eygraber.treesitter.process

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals

/** Finds an update of a grammar that reads common source in another way. */
class GrammarTest {
  @get:Rule
  val directory = TemporaryFolder()

  @Test
  fun `common kotlin source parses without an error`() {
    val parsed = parse(TreeSitterGrammar.Kotlin, sample("Common.kt"))

    assertEquals(emptyList(), parsed.problems)
    assertEquals(2, parsed.count("import_header"))
    assertEquals(6, parsed.count("class_declaration"))
    assertEquals(1, parsed.count("object_declaration"))
    assertEquals(1, parsed.count("type_alias"))
    assertEquals(7, parsed.count("function_declaration"))
    assertEquals(1, parsed.count("when_expression"))
  }

  @Test
  fun `common java source parses without an error`() {
    val parsed = parse(TreeSitterGrammar.Java, sample("Common.java"))

    assertEquals(emptyList(), parsed.problems)
    assertEquals(2, parsed.count("import_declaration"))
    assertEquals(1, parsed.count("class_declaration"))
    assertEquals(1, parsed.count("interface_declaration"))
    assertEquals(1, parsed.count("record_declaration"))
    assertEquals(1, parsed.count("enum_declaration"))
    assertEquals(4, parsed.count("method_declaration"))
    assertEquals(1, parsed.count("lambda_expression"))
  }

  @Test
  fun `an annotated type with a public companion is not an expression`() {
    val parsed = parse(
      TreeSitterGrammar.Kotlin,
      """
        |@Stable
        |public fun interface Alignment {
        |  public fun align(size: Int): Int
        |
        |  public companion object {
        |    public val Start: Alignment = BiasAlignment(-1f)
        |  }
        |}
      """.trimMargin(),
    )

    assertEquals(emptyList(), parsed.problems)
    assertEquals(1, parsed.count("class_declaration"))
    assertEquals(1, parsed.count("companion_object"))
    assertEquals(0, parsed.count("infix_expression"))
  }

  @Test
  fun `an annotated extension property with a getter on the next line is not an expression`() {
    val parsed = parse(
      TreeSitterGrammar.Kotlin,
      """
        |@OptIn(ExperimentalApi::class)
        |private val Alignment.isStart
        |  get() = this == Alignment.Start
        |
        |private val Long.firstBit
        |  inline get() = countTrailingZeroBits()
      """.trimMargin(),
    )

    assertEquals(emptyList(), parsed.problems)
    assertEquals(2, parsed.count("property_declaration"))
    assertEquals(2, parsed.count("getter"))
    assertEquals(0, parsed.count("infix_expression"))
  }

  @Test
  fun `a delegate on the line after by belongs to its property`() {
    val parsed = parse(
      TreeSitterGrammar.Kotlin,
      """
        |/** The state of the node. */
        |var PropertyReceiver.stateDescription by
        |  Properties.StateDescription
        |
        |/** The items of the list. */
        |val <T> List<T>.selected by
        |  SelectedItems(1)
      """.trimMargin(),
    )

    assertEquals(emptyList(), parsed.problems)
    assertEquals(2, parsed.count("property_declaration"))
    assertEquals(
      listOf("by\n  Properties.StateDescription", "by\n  SelectedItems(1)"),
      parsed.textsOf("property_delegate"),
    )
  }

  private fun parse(grammar: TreeSitterGrammar, source: String): ParsedSource =
    ParserProcess(directory.root.toPath()).use { it.parse(grammar, source) }

  private fun sample(name: String): String =
    checkNotNull(GrammarTest::class.java.getResourceAsStream("/samples/$name.txt")).use {
      it.readBytes().decodeToString()
    }
}
