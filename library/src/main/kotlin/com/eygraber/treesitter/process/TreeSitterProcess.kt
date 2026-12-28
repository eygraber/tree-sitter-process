package com.eygraber.treesitter.process

import java.io.InputStream
import java.util.Properties

/**
 * An executable that parses source files in its own process, so a crash of the parser does not stop the JVM.
 *
 * It is in the `tree-sitter-process-natives-<platform>` artifact. Copy it to a file, start it, and give its streams to
 * a [TreeSitterConnection].
 */
public object TreeSitterProcess {
  private val isWindows: Boolean = System.getProperty("os.name").startsWith("Windows")

  public val executableName: String = if(isWindows) "tree-sitter-process.exe" else "tree-sitter-process"

  /**
   * The version of this library. The same source can give another tree in another version, because each version has its
   * own versions of the grammars.
   */
  public val version: String by lazy {
    val properties = Properties()
    checkNotNull(TreeSitterProcess::class.java.getResourceAsStream("version.properties")).use(properties::load)
    properties.getProperty("version")
  }

  private val platform: String
    get() {
      val name = System.getProperty("os.name")
      val os = when {
        isWindows -> "windows"
        name.startsWith("Mac") -> "macos"
        else -> name.lowercase()
      }
      val arch = when(val arch = System.getProperty("os.arch").lowercase()) {
        "aarch64", "arm64" -> "arm64"
        "amd64", "x86_64" -> "x64"
        else -> arch
      }
      return "$os-$arch"
    }

  /** Opens the bytes of the executable, or null when the artifact of this platform is not on the classpath. */
  public fun open(): InputStream? = TreeSitterProcess::class.java.classLoader
    .getResourceAsStream("com/eygraber/treesitter/process/natives/$platform/$executableName")
}
