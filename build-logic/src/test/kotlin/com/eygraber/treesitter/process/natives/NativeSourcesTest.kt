package com.eygraber.treesitter.process.natives

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NativeSourcesTest {
  @Test
  fun `the commits and the zig version come from the properties`() {
    val sources = NativeSources.parse(properties())

    assertEquals(GitSource(repository = "tree-sitter/tree-sitter", commit = "a".repeat(40)), sources.treeSitter)
    assertEquals(GitSource(repository = "tree-sitter/tree-sitter-java", commit = "b".repeat(40)), sources.javaGrammar)
    assertEquals(GitSource(repository = "fwcd/tree-sitter-kotlin", commit = "c".repeat(40)), sources.kotlinGrammar)
    assertEquals("0.17.1", sources.zigVersion)
  }

  @Test
  fun `a branch name instead of a commit fails`() {
    val failure = assertFailsWith<IllegalArgumentException> { NativeSources.parse(properties(kotlin = "main")) }

    assertContains(failure.message.orEmpty(), "tree-sitter-kotlin.commit")
  }

  private fun properties(kotlin: String = "c".repeat(40)): String = """
    |tree-sitter.version=v1.0.0
    |tree-sitter.commit=${"a".repeat(40)}
    |tree-sitter-java.commit=${"b".repeat(40)}
    |tree-sitter-kotlin.commit=$kotlin
    |zig.version=0.17.1
  """.trimMargin()
}
