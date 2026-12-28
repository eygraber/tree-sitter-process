package com.eygraber.treesitter.process

import java.io.IOException

public sealed interface TreeSitterAnswer {
  public class Parsed internal constructor(public val nodes: TreeSitterNodes) : TreeSitterAnswer

  public class Refused internal constructor(public val refusal: TreeSitterRefusal) : TreeSitterAnswer
}

/** Why the process has no tree for a source. The process can parse the next source after each of them. */
public enum class TreeSitterRefusal(internal val wireId: Int) {
  UnknownGrammar(wireId = 1),
  ParseFailed(wireId = 2),
  TooManyNodes(wireId = 3),
}

/** The process sent something that is not in the protocol. The connection is of no more use. */
public class TreeSitterProtocolException internal constructor(message: String) : IOException(message)
