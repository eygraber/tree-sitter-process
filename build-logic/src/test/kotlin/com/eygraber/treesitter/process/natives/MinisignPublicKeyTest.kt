package com.eygraber.treesitter.process.natives

import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.nio.file.Files
import java.nio.file.Path
import java.security.SecureRandom
import java.util.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MinisignPublicKeyTest {
  private val file: Path = Files.createTempFile("minisign", ".txt").also { Files.writeString(it, "content") }
  private val secret = Ed25519PrivateKeyParameters(SecureRandom())
  private val publicKey = MinisignPublicKey(encode("Ed", secret.generatePublicKey().encoded))

  @AfterTest
  fun deleteFile() {
    Files.delete(file)
  }

  @Test
  fun `a signature of the file passes`() {
    publicKey.verify(file = file, signature = signature(), expectedName = "a.txt")
  }

  @Test
  fun `a file with other content fails`() {
    val signature = signature()
    Files.writeString(file, "other")

    assertFails("does not match its content") { publicKey.verify(file, signature, "a.txt") }
  }

  @Test
  fun `a signature of another file name fails`() {
    assertFails("not of b.txt") { publicKey.verify(file, signature(), "b.txt") }
  }

  @Test
  fun `a changed trusted comment fails`() {
    assertFails("trusted comment") { publicKey.verify(file, signature().replace("a.txt", "b.txt"), "b.txt") }
  }

  @Test
  fun `a signature of another key fails`() {
    val other = Ed25519PrivateKeyParameters(SecureRandom())

    assertFails("does not match its content") { publicKey.verify(file, signature(key = other), "a.txt") }
  }

  private fun assertFails(message: String, block: () -> Unit) {
    val failure = assertFailsWith<IllegalStateException>(block = block)
    assertEquals(true, message in failure.message.orEmpty(), failure.message)
  }

  private fun signature(key: Ed25519PrivateKeyParameters = secret): String {
    val content = Files.readAllBytes(file)
    val digest = ByteArray(64)
    Blake2bDigest(512).run {
      update(content, 0, content.size)
      doFinal(digest, 0)
    }
    val signed = key.sign(digest)
    val comment = "timestamp:1\tfile:a.txt\thashed"
    val global = Base64.getEncoder().encodeToString(key.sign(signed + comment.encodeToByteArray()))
    return "untrusted comment: test\n${encode("ED", signed)}\ntrusted comment: $comment\n$global\n"
  }

  private fun Ed25519PrivateKeyParameters.sign(message: ByteArray): ByteArray = Ed25519Signer().run {
    init(true, this@sign)
    update(message, 0, message.size)
    generateSignature()
  }

  private fun encode(algorithm: String, bytes: ByteArray): String =
    Base64.getEncoder().encodeToString(algorithm.encodeToByteArray() + ByteArray(8) { 1 } + bytes)
}
