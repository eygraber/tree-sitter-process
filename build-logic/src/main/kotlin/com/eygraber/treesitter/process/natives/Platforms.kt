package com.eygraber.treesitter.process.natives

enum class OperatingSystem(
  internal val zigName: String,
  internal val zigArchiveExtension: String,
  internal val executableSuffix: String,
) {
  Linux(zigName = "linux", zigArchiveExtension = "tar.xz", executableSuffix = ""),
  MacOs(zigName = "macos", zigArchiveExtension = "tar.xz", executableSuffix = ""),
  Windows(zigName = "windows", zigArchiveExtension = "zip", executableSuffix = ".exe"),
}

enum class Architecture(internal val zigName: String) {
  Arm64(zigName = "aarch64"),
  X64(zigName = "x86_64"),
}

/** The machine that runs the build. Zig cross-compiles, so any host can build any [NativeTarget]. */
data class HostPlatform(
  val operatingSystem: OperatingSystem,
  val architecture: Architecture,
) {
  internal val zigArchiveName: String
    get() = "${architecture.zigName}-${operatingSystem.zigName}"

  companion object {
    fun of(operatingSystemName: String, architectureName: String): HostPlatform {
      val osName = operatingSystemName.lowercase()
      return HostPlatform(
        operatingSystem = when {
          "mac" in osName -> OperatingSystem.MacOs
          "linux" in osName -> OperatingSystem.Linux
          "win" in osName -> OperatingSystem.Windows
          else -> error("The natives do not build on $operatingSystemName")
        },
        architecture = when(architectureName.lowercase()) {
          "aarch64", "arm64" -> Architecture.Arm64
          "amd64", "x86_64" -> Architecture.X64
          else -> error("The natives do not build on $architectureName")
        },
      )
    }
  }
}

/** The [id] is the project name, the suffix of the artifact id, and the resource directory. */
enum class NativeTarget(
  val id: String,
  val operatingSystem: OperatingSystem,
  val architecture: Architecture,
  internal val zigTarget: String,
) {
  LinuxArm64(
    id = "linux-arm64",
    operatingSystem = OperatingSystem.Linux,
    architecture = Architecture.Arm64,
    zigTarget = "aarch64-linux-gnu.$GLIBC_VERSION",
  ),
  LinuxX64(
    id = "linux-x64",
    operatingSystem = OperatingSystem.Linux,
    architecture = Architecture.X64,
    zigTarget = "x86_64-linux-gnu.$GLIBC_VERSION",
  ),
  MacOsArm64(
    id = "macos-arm64",
    operatingSystem = OperatingSystem.MacOs,
    architecture = Architecture.Arm64,
    zigTarget = "aarch64-macos",
  ),
  MacOsX64(
    id = "macos-x64",
    operatingSystem = OperatingSystem.MacOs,
    architecture = Architecture.X64,
    zigTarget = "x86_64-macos",
  ),
  WindowsArm64(
    id = "windows-arm64",
    operatingSystem = OperatingSystem.Windows,
    architecture = Architecture.Arm64,
    zigTarget = "aarch64-windows-gnu",
  ),
  WindowsX64(
    id = "windows-x64",
    operatingSystem = OperatingSystem.Windows,
    architecture = Architecture.X64,
    zigTarget = "x86_64-windows-gnu",
  ),
  ;

  internal val executableName: String
    get() = "tree-sitter-process${operatingSystem.executableSuffix}"

  companion object {
    fun of(id: String): NativeTarget = entries.firstOrNull { it.id == id } ?: error("There is no native target $id")

    fun of(host: HostPlatform): NativeTarget = entries.first {
      it.operatingSystem == host.operatingSystem && it.architecture == host.architecture
    }
  }
}

private const val GLIBC_VERSION = "2.17"
