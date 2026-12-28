import org.gradle.language.jvm.tasks.ProcessResources

plugins {
  kotlin("jvm")
  id("com.eygraber.conventions-kotlin-library")
  id("com.eygraber.conventions-detekt2")
  id("com.eygraber.conventions-publish-maven-central")
  id("tree-sitter-process.host-natives")
}

dependencies {
  testImplementation(libs.test.kotlin.junit)
}

tasks.named<ProcessResources>("processResources") {
  val libraryVersion = version.toString()
  inputs.property("libraryVersion", libraryVersion)
  filesMatching("**/version.properties") {
    expand("version" to libraryVersion)
  }
}
