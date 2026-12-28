package com.eygraber.treesitter.process.natives

import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64

/**
 * Checks a [minisign](https://jedisct1.github.io/minisign/) signature.
 *
 * The trusted comment of a signature names the file that it signs. The check compares that name, so a valid signature
 * of another release cannot stand in for the expected one.
 */
internal class MinisignPublicKey(encoded: String) {
  private val keyId: ByteArray
  private val key: Ed25519PublicKeyParameters

  init {
    val bytes = Base64.getDecoder().decode(encoded)
    require(bytes.size == KEY_SIZE) { "The minisign public key has ${bytes.size} bytes, not $KEY_SIZE" }
    keyId = bytes.copyOfRange(ALGORITHM_SIZE, HEADER_SIZE)
    key = Ed25519PublicKeyParameters(bytes, HEADER_SIZE)
  }

  fun verify(file: Path, signature: String, expectedName: String) {
    val lines = signature.lines()
    check(lines.size >= SIGNATURE_LINES) { "The signature of $expectedName is not a minisign signature" }
    val signed = Base64.getDecoder().decode(lines[1])
    check(signed.size == SIGNATURE_SIZE) { "The signature of $expectedName has ${signed.size} bytes" }
    check(signed.copyOfRange(0, ALGORITHM_SIZE).contentEquals(PREHASHED)) {
      "The signature of $expectedName does not use the prehashed algorithm"
    }
    check(signed.copyOfRange(ALGORITHM_SIZE, HEADER_SIZE).contentEquals(keyId)) {
      "Another key signed $expectedName"
    }
    val fileSignature = signed.copyOfRange(HEADER_SIZE, SIGNATURE_SIZE)
    check(isSigned(message = file.blake2b(), signature = fileSignature)) {
      "The signature of $expectedName does not match its content"
    }

    val trustedComment = lines[2].removePrefix(TRUSTED_COMMENT_PREFIX)
    check(
      isSigned(
        message = fileSignature + trustedComment.encodeToByteArray(),
        signature = Base64.getDecoder().decode(lines[3]),
      ),
    ) { "The trusted comment of the signature of $expectedName is not valid" }
    val signedName = trustedComment.split('\t').firstOrNull { it.startsWith(FILE_FIELD) }?.removePrefix(FILE_FIELD)
    check(signedName == expectedName) { "The signature is of $signedName, not of $expectedName" }
  }

  private fun isSigned(message: ByteArray, signature: ByteArray): Boolean = Ed25519Signer().run {
    init(false, key)
    update(message, 0, message.size)
    verifySignature(signature)
  }

  private fun Path.blake2b(): ByteArray {
    val digest = Blake2bDigest(DIGEST_BITS)
    Files.newInputStream(this).use { input ->
      val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
      while(true) {
        val count = input.read(buffer)
        if(count < 0) break
        digest.update(buffer, 0, count)
      }
    }
    return ByteArray(digest.digestSize).also { digest.doFinal(it, 0) }
  }

  private companion object {
    const val ALGORITHM_SIZE = 2
    const val HEADER_SIZE = 10
    const val KEY_SIZE = 42
    const val SIGNATURE_SIZE = 74
    const val SIGNATURE_LINES = 4
    const val DIGEST_BITS = 512
    const val TRUSTED_COMMENT_PREFIX = "trusted comment: "
    const val FILE_FIELD = "file:"
    val PREHASHED = "ED".encodeToByteArray()
  }
}
