package com.eygraber.treesitter.process.natives

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.Property
import org.gradle.api.services.ServiceReference
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

/** Compiles the runtime, the grammars, and the program into one executable for a [NativeTarget]. */
@CacheableTask
abstract class LinkNativeTask @Inject constructor(
  private val exec: ExecOperations,
  private val fileSystem: FileSystemOperations,
) : DefaultTask() {
  @get:ServiceReference(NativeToolchainService.NAME)
  internal abstract val toolchain: Property<NativeToolchainService>

  @get:Input
  abstract val target: Property<NativeTarget>

  @get:Input
  abstract val sources: Property<NativeSources>

  @get:InputDirectory
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val programDirectory: DirectoryProperty

  @get:OutputDirectory
  abstract val outputDirectory: DirectoryProperty

  @TaskAction
  fun link() {
    val sources = sources.get()
    val output = outputDirectory.get().asFile
    fileSystem.delete { delete(temporaryDir, output) }
    temporaryDir.mkdirs()

    val runtime = checkout(sources.treeSitter).resolve("lib")
    val kotlin = checkout(sources.kotlinGrammar).resolve("src")
    val java = checkout(sources.javaGrammar).resolve("src")
    val include = "-I${runtime.resolve("include").absolutePath}"

    val program = temporaryDir.resolve("program.o")
    zigCc(
      programFlags +
        listOf(
          include,
          "-c",
          programDirectory.get().asFile.resolve("tree_sitter_process.c").absolutePath,
          "-o",
          program.absolutePath,
        ),
    )

    val kotlinParser = temporaryDir.resolve("kotlin_parser.c")
    KotlinGrammarPatch.patch(parser = kotlin.resolve("parser.c"), target = kotlinParser)
    val linked = temporaryDir.resolve(target.get().executableName)
    val inputs = listOf(
      program,
      runtime.resolve("src/lib.c"),
      kotlinParser,
      kotlin.resolve("scanner.c"),
      java.resolve("parser.c"),
    )
    zigCc(
      listOf("-w", include, "-I${runtime.resolve("src").absolutePath}", "-I${kotlin.absolutePath}") +
        inputs.map(File::getAbsolutePath) +
        stripFlags() +
        listOf("-o", linked.absolutePath),
    )

    // Zig puts debug files next to a Windows output, so the copy names the file.
    fileSystem.copy {
      from(linked)
      into(output)
    }
    fileSystem.delete { delete(temporaryDir) }
  }

  private fun checkout(source: GitSource): File = toolchain.get().source(source).toFile()

  private fun stripFlags(): List<String> = when(target.get().operatingSystem) {
    OperatingSystem.MacOs -> emptyList()
    OperatingSystem.Linux, OperatingSystem.Windows -> listOf("-s")
  }

  private fun zigCc(arguments: List<String>) {
    val zig = toolchain.get().zigExecutable(sources.get().zigVersion)
    exec.exec {
      environment("ZIG_GLOBAL_CACHE_DIR", temporaryDir.resolve("zig-global-cache").absolutePath)
      environment("ZIG_LOCAL_CACHE_DIR", temporaryDir.resolve("zig-local-cache").absolutePath)
      commandLine(listOf(zig.toString(), "cc", "-target", target.get().zigTarget) + commonFlags + arguments)
    }
  }

  private companion object {
    val commonFlags = listOf("-O2", "-fvisibility=hidden")
    val programFlags = listOf("-Wall", "-Wextra", "-Werror")
  }
}
