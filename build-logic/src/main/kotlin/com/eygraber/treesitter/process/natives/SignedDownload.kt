package com.eygraber.treesitter.process.natives

import java.net.URI
import java.net.URLConnection
import java.nio.file.Files
import java.nio.file.Path

/** A release file that its publisher signs. No checksum is in this repository, so an update changes only a version. */
internal class SignedDownload(
  private val url: String,
  private val publicKey: MinisignPublicKey,
) {
  val fileName: String get() = url.substringAfterLast('/')

  fun downloadTo(destination: Path) {
    Files.createDirectories(destination.parent)
    open(url).getInputStream().use { input ->
      Files.newOutputStream(destination).use(input::copyTo)
    }
    val signature = open("$url.minisig").getInputStream().use { it.readBytes().decodeToString() }
    publicKey.verify(file = destination, signature = signature, expectedName = fileName)
  }

  private fun open(url: String): URLConnection = URI(url).toURL().openConnection().apply {
    connectTimeout = CONNECT_TIMEOUT_MILLIS
    readTimeout = READ_TIMEOUT_MILLIS
  }

  companion object {
    private const val CONNECT_TIMEOUT_MILLIS = 15_000
    private const val READ_TIMEOUT_MILLIS = 60_000

    // https://ziglang.org/download/
    private val zigKey = MinisignPublicKey("RWSGOq2NVecA2UPNdBUZykf1CCb147pkmdtYxgb3Ti+JO/wCYvhbAb/U")

    fun zig(version: String, host: HostPlatform): SignedDownload {
      val fileName = "zig-${host.zigArchiveName}-$version.${host.operatingSystem.zigArchiveExtension}"
      return SignedDownload(url = "https://ziglang.org/download/$version/$fileName", publicKey = zigKey)
    }
  }
}
