package com.eygraber.treesitter.process

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The nodes of one syntax tree, in the order of a depth-first walk. The root has the index 0, and the first child of a
 * node has the next index. The next sibling of a node is [subtreeSize] nodes after it, if the parent has one.
 *
 * The offsets are in bytes of the source. Each range and each subtree is inside its bounds, so a reader needs no check.
 */
public class TreeSitterNodes private constructor(
  private val names: GrammarNames,
  private val records: ByteBuffer,
) {
  public val size: Int = records.capacity() / NODE_SIZE

  /** The name of the rule or the text of the token. It is `ERROR` for source that the parser could not read. */
  public fun kind(index: Int): String =
    names.kinds.getOrElse(records.getShort(index * NODE_SIZE).toInt() and U16_MASK) { ERROR_KIND }

  /** The field of the parent that has this node, or null. */
  public fun field(index: Int): String? {
    val field = records.get(index * NODE_SIZE + FIELD_AT).toInt() and U8_MASK
    return names.fields.getOrNull(field - 1)
  }

  /** If the node is of a rule with a name, and not a token such as a keyword. */
  public fun isNamed(index: Int): Boolean = hasFlag(index, NAMED)

  public fun isError(index: Int): Boolean = hasFlag(index, ERROR)

  /** If the parser added the node to recover from an error. Its range is empty. */
  public fun isMissing(index: Int): Boolean = hasFlag(index, MISSING)

  public fun start(index: Int): Int = records.getInt(index * NODE_SIZE + START_AT)

  public fun end(index: Int): Int = records.getInt(index * NODE_SIZE + END_AT)

  /** The count of the nodes in the subtree, with the node itself. */
  public fun subtreeSize(index: Int): Int = records.getInt(index * NODE_SIZE + SUBTREE_AT)

  private fun hasFlag(index: Int, flag: Int): Boolean =
    records.get(index * NODE_SIZE + FLAGS_AT).toInt() and flag != 0

  private fun isValid(sourceSize: Int): Boolean =
    size > 0 &&
      records.capacity() % NODE_SIZE == 0 &&
      subtreeSize(0) == size &&
      (0 until size).all { index ->
        start(index) in 0..end(index) && end(index) <= sourceSize && subtreeSize(index) in 1..size - index
      }

  internal companion object {
    private const val NODE_SIZE = 16
    private const val FIELD_AT = 2
    private const val FLAGS_AT = 3
    private const val START_AT = 4
    private const val END_AT = 8
    private const val SUBTREE_AT = 12
    private const val U16_MASK = 0xFFFF
    private const val U8_MASK = 0xFF
    private const val ERROR_KIND = "ERROR"

    private const val NAMED = 1
    private const val ERROR = 2
    private const val MISSING = 4

    fun of(sourceSize: Int, names: GrammarNames, records: ByteBuffer): TreeSitterNodes? =
      TreeSitterNodes(names = names, records = records.slice().order(ByteOrder.LITTLE_ENDIAN))
        .takeIf { it.isValid(sourceSize) }
  }
}
