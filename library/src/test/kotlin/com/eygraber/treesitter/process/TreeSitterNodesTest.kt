package com.eygraber.treesitter.process

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TreeSitterNodesTest {
  private val names = GrammarNames(kinds = listOf("file", "name"), fields = listOf("title"))

  @Test
  fun `a node gives its kind and field and range`() {
    val nodes = assertNotNull(nodes(subtreeSize = 2, end = 2))

    assertEquals(2, nodes.size)
    assertEquals("file", nodes.kind(0))
    assertNull(nodes.field(0))
    assertEquals(2, nodes.subtreeSize(0))
    assertEquals("name", nodes.kind(1))
    assertEquals("title", nodes.field(1))
    assertEquals(0, nodes.start(1))
    assertEquals(2, nodes.end(1))
    assertTrue(nodes.isNamed(1))
    assertFalse(nodes.isError(1))
    assertFalse(nodes.isMissing(1))
  }

  @Test
  fun `a kind without a name is an error`() {
    assertEquals("ERROR", assertNotNull(nodes(subtreeSize = 2, end = 2, kind = -1)).kind(1))
  }

  @Test
  fun `a root that does not have each node is refused`() {
    assertNull(nodes(subtreeSize = 1, end = 2))
  }

  @Test
  fun `a subtree that is larger than the tree is refused`() {
    assertNull(nodes(subtreeSize = 3, end = 2))
  }

  @Test
  fun `a range outside the source is refused`() {
    assertNull(nodes(subtreeSize = 2, end = 3))
  }

  @Test
  fun `an empty answer is refused`() {
    assertNull(TreeSitterNodes.of(sourceSize = 2, names = names, records = ByteBuffer.allocate(0)))
  }

  private fun nodes(subtreeSize: Int, end: Int, kind: Int = 1): TreeSitterNodes? {
    val records = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
      .putNode(kind = 0, field = 0, end = end, subtreeSize = subtreeSize)
      .putNode(kind = kind, field = 1, end = end, subtreeSize = 1)
    records.rewind()
    return TreeSitterNodes.of(sourceSize = 2, names = names, records = records)
  }

  private fun ByteBuffer.putNode(
    kind: Int,
    field: Int,
    end: Int,
    subtreeSize: Int,
  ): ByteBuffer = putShort(kind.toShort())
    .put(field.toByte())
    .put(1)
    .putInt(0)
    .putInt(end)
    .putInt(subtreeSize)
}
