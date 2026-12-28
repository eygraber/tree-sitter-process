package com.eygraber.treesitter.process

import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Sends sources to a [TreeSitterProcess] and reads its answers. `docs/protocol.md` describes the protocol.
 *
 * It blocks the thread, has no timeout, and is for one thread at a time. To stop a call, stop the process.
 *
 * @param input The output of the process.
 * @param output The input of the process.
 */
public class TreeSitterConnection(
  input: InputStream,
  private val output: OutputStream,
) {
  private val input = DataInputStream(input.buffered())
  private var lastRequest = 0
  private val grammars: Map<Int, GrammarNames> by lazy(LazyThreadSafetyMode.NONE) { readHello() }

  /**
   * Parses UTF-8 text of at most [MAX_SOURCE_SIZE] bytes. A source with syntax errors also has a tree, with nodes that
   * [TreeSitterNodes.isError] and [TreeSitterNodes.isMissing] find.
   *
   * After an exception the connection is of no more use.
   */
  @Throws(IOException::class)
  public fun parse(grammar: TreeSitterGrammar, source: ByteArray): TreeSitterAnswer {
    require(source.size <= MAX_SOURCE_SIZE) { "The source has ${source.size} bytes, more than $MAX_SOURCE_SIZE" }
    val names = grammars[grammar.wireId] ?: return TreeSitterAnswer.Refused(TreeSitterRefusal.UnknownGrammar)
    val request = ++lastRequest
    val head = ByteBuffer.allocate(HEADER_SIZE + PARSE_HEAD_SIZE).order(ByteOrder.LITTLE_ENDIAN)
      .put(PARSE)
      .putInt(PARSE_HEAD_SIZE + source.size)
      .putInt(request)
      .put(grammar.wireId.toByte())
    output.write(head.array())
    output.write(source)
    output.flush()

    val answer = readFrame()
    if(answer.payload.remaining() < Int.SIZE_BYTES || answer.payload.getInt() != request) {
      fail("an answer to another request")
    }
    return when(answer.type) {
      NODES -> TreeSitterAnswer.Parsed(
        TreeSitterNodes.of(sourceSize = source.size, names = names, records = answer.payload)
          ?: fail("nodes that are not a tree"),
      )

      ERROR -> refused(answer.payload)

      else -> fail("an answer of type ${answer.type}")
    }
  }

  private fun refused(payload: ByteBuffer): TreeSitterAnswer {
    if(payload.capacity() != ERROR_SIZE) fail("an error of ${payload.capacity()} bytes")
    val reason = payload.get().toInt()
    return TreeSitterAnswer.Refused(
      TreeSitterRefusal.entries.firstOrNull { it.wireId == reason } ?: fail("an error with the reason $reason"),
    )
  }

  private fun readHello(): Map<Int, GrammarNames> {
    val hello = readFrame()
    if(hello.type != HELLO) fail("no hello")
    val version = hello.payload.u16()
    if(version != PROTOCOL_VERSION) fail("protocol version $version")
    return List(hello.payload.u8()) {
      hello.payload.u8() to GrammarNames(kinds = hello.payload.names(), fields = hello.payload.names())
    }.toMap()
  }

  private fun readFrame(): Frame {
    val header = ByteArray(HEADER_SIZE)
    input.readFully(header)
    val length = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt(1)
    if(length !in 0..MAX_ANSWER_SIZE) fail("an answer of $length bytes")
    val payload = ByteArray(length)
    input.readFully(payload)
    return Frame(
      type = header.first().toInt() and U8_MASK,
      payload = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN),
    )
  }

  private class Frame(
    val type: Int,
    val payload: ByteBuffer,
  )

  public companion object {
    private const val PROTOCOL_VERSION = 1
    private const val HEADER_SIZE = 5
    private const val PARSE_HEAD_SIZE = 5
    private const val ERROR_SIZE = 5
    private const val MAX_COMMAND_SIZE = 16 * 1_024 * 1_024
    private const val MAX_ANSWER_SIZE = 80 * 1_024 * 1_024
    private const val U16_MASK = 0xFFFF
    private const val U8_MASK = 0xFF

    private const val PARSE: Byte = 0x01
    private const val HELLO = 0x81
    private const val NODES = 0x82
    private const val ERROR = 0x83

    public const val MAX_SOURCE_SIZE: Int = MAX_COMMAND_SIZE - PARSE_HEAD_SIZE

    private fun fail(what: String): Nothing = throw TreeSitterProtocolException("The process sent $what")

    private fun ByteBuffer.u8(): Int = get().toInt() and U8_MASK

    private fun ByteBuffer.u16(): Int = getShort().toInt() and U16_MASK

    private fun ByteBuffer.names(): List<String> = List(u16()) {
      val bytes = ByteArray(u16())
      get(bytes)
      bytes.decodeToString()
    }
  }
}
