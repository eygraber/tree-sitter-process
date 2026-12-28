package com.eygraber.treesitter.process.natives

import java.io.Serializable
import java.io.StringReader
import java.util.Properties

/**
 * A Git repository at one commit. The name of a commit is a hash of its content, so the commit is also the check of the
 * download.
 */
data class GitSource(
  val repository: String,
  val commit: String,
) : Serializable {
  internal val url: String get() = "https://github.com/$repository.git"

  private companion object {
    const val serialVersionUID = 1L
  }
}

/** The content of `native/sources.properties`. */
data class NativeSources(
  val treeSitter: GitSource,
  val javaGrammar: GitSource,
  val kotlinGrammar: GitSource,
  val zigVersion: String,
) : Serializable {
  companion object {
    private const val serialVersionUID = 1L

    private val commitPattern = Regex("[0-9a-f]{40}")

    internal fun parse(text: String): NativeSources {
      val properties = Properties().apply { load(StringReader(text)) }

      fun value(name: String): String =
        requireNotNull(properties.getProperty(name)) { "native/sources.properties has no $name" }

      fun source(name: String, repository: String): GitSource {
        val commit = value("$name.commit")
        require(commitPattern.matches(commit)) { "The $name.commit in native/sources.properties is not a full commit" }
        return GitSource(repository = repository, commit = commit)
      }

      return NativeSources(
        treeSitter = source(name = "tree-sitter", repository = "tree-sitter/tree-sitter"),
        javaGrammar = source(name = "tree-sitter-java", repository = "tree-sitter/tree-sitter-java"),
        kotlinGrammar = source(name = "tree-sitter-kotlin", repository = "fwcd/tree-sitter-kotlin"),
        zigVersion = value("zig.version"),
      )
    }
  }
}
