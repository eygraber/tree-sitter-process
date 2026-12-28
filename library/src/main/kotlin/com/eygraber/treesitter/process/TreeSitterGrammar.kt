package com.eygraber.treesitter.process

public enum class TreeSitterGrammar(internal val wireId: Int) {
  Kotlin(wireId = 1),
  Java(wireId = 2),
}

internal class GrammarNames(
  val kinds: List<String>,
  val fields: List<String>,
)
