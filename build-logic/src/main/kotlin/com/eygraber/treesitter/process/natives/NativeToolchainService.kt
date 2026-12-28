package com.eygraber.treesitter.process.natives

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.process.ExecOperations
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import javax.inject.Inject

/** Downloads Zig and the sources, and keeps them in the Gradle user home. */
abstract class NativeToolchainService @Inject constructor(
  private val exec: ExecOperations,
) : BuildService<NativeToolchainService.Parameters> {
  interface Parameters : BuildServiceParameters {
    val cacheDirectory: DirectoryProperty
    val operatingSystem: Property<String>
    val architecture: Property<String>
  }

  private val host: HostPlatform
    get() = HostPlatform.of(
      operatingSystemName = parameters.operatingSystem.get(),
      architectureName = parameters.architecture.get(),
    )

  @Synchronized
  internal fun zigExecutable(version: String): Path =
    installed(name = "zig-${host.zigArchiveName}-$version") { staging, target ->
      val download = SignedDownload.zig(version = version, host = host)
      val archive = staging.resolve(download.fileName)
      download.downloadTo(archive)
      Files.createDirectories(target)
      run("tar", "-xf", archive.toString(), "-C", target.toString(), "--strip-components", "1")
    }.resolve("zig${host.operatingSystem.executableSuffix}")

  @Synchronized
  internal fun source(source: GitSource): Path =
    installed(name = "${source.repository.replace('/', '-')}-${source.commit}") { _, target ->
      run("git", "init", "--quiet", target.toString())
      // A checkout on Windows must not change the line endings.
      git(target, "config", "core.autocrlf", "false")
      git(target, "fetch", "--quiet", "--depth", "1", source.url, source.commit)
      git(target, "-c", "advice.detachedHead=false", "checkout", "--quiet", source.commit)
    }

  private fun installed(name: String, install: (staging: Path, target: Path) -> Unit): Path {
    val cache = parameters.cacheDirectory.get().asFile.toPath()
    val target = cache.resolve(name)
    if(Files.isDirectory(target)) return target

    val staging = cache.resolve("$name.${UUID.randomUUID()}.tmp")
    try {
      Files.createDirectories(staging)
      val content = staging.resolve("content")
      install(staging, content)
      moveIntoPlace(source = content, target = target)
    }
    finally {
      staging.toFile().deleteRecursively()
    }
    return target
  }

  private fun git(directory: Path, vararg arguments: String) {
    run("git", "-C", directory.toString(), *arguments)
  }

  private fun run(vararg command: String) {
    exec.exec { commandLine(*command) }
  }

  private fun moveIntoPlace(source: Path, target: Path) {
    try {
      Files.move(source, target, StandardCopyOption.ATOMIC_MOVE)
    }
    catch(_: AtomicMoveNotSupportedException) {
      Files.move(source, target)
    }
    catch(failure: IOException) {
      if(!Files.isDirectory(target)) throw failure
    }
  }

  internal companion object {
    const val NAME = "treeSitterProcessToolchain"
  }
}
