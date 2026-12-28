package com.eygraber.treesitter.process.natives

import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.registerIfAbsent
import org.gradle.language.jvm.tasks.ProcessResources

/** Builds the [NativeTarget] whose id is the name of the project, and puts the executable in the jar. */
class NativesPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    with(target) {
      pluginManager.apply("java-library")
      // The jar has no classes, but its metadata names the Java version, which must not come from the JDK of the build.
      extensions.configure<JavaPluginExtension> {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
      }
      gradle.sharedServices.registerIfAbsent(NativeToolchainService.NAME, NativeToolchainService::class) {
        // The compiler uses about 1 GB of memory for the parser of the Kotlin grammar.
        maxParallelUsages.set(2)
        parameters.cacheDirectory.set(gradle.gradleUserHomeDir.resolve("caches/tree-sitter-process-toolchain"))
        parameters.operatingSystem.set(providers.systemProperty("os.name"))
        parameters.architecture.set(providers.systemProperty("os.arch"))
      }

      val root = isolated.rootProject.projectDirectory
      val nativeTarget = NativeTarget.of(name)
      val executable = tasks.register<LinkNativeTask>("linkNative") {
        this.target.set(nativeTarget)
        sources.set(
          providers.fileContents(root.file("native/sources.properties")).asText.map { NativeSources.parse(it) },
        )
        programDirectory.set(root.dir("native/program"))
        outputDirectory.set(layout.buildDirectory.dir("native"))
      }
      tasks.named("processResources", ProcessResources::class.java) {
        from(executable) {
          into("com/eygraber/treesitter/process/natives/${nativeTarget.id}")
        }
        from(root.dir("licenses")) {
          into("META-INF/licenses/tree-sitter-process")
        }
      }
    }
  }
}

/**
 * Gives the tests of the library the natives of the host.
 *
 * CI builds the natives of each platform on one runner, and tests them on a runner of that platform. The
 * `prebuiltNatives` property names a directory with those natives, in the layout of the `natives` directory.
 */
class HostNativesPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    with(target) {
      val host = HostPlatform.of(
        operatingSystemName = providers.systemProperty("os.name").get(),
        architectureName = providers.systemProperty("os.arch").get(),
      )
      val id = NativeTarget.of(host).id
      val natives: Any = when(val prebuilt = providers.gradleProperty("prebuiltNatives").orNull) {
        null -> dependencies.project(mapOf("path" to ":natives:$id"))
        else -> isolated.rootProject.projectDirectory.dir("$prebuilt/$id/build/libs").asFileTree.matching {
          include("*.jar")
          exclude("*-javadoc.jar", "*-sources.jar")
        }
      }
      pluginManager.withPlugin("java") {
        dependencies.add("testRuntimeOnly", natives)
      }
    }
  }
}
