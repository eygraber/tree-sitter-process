plugins {
  `kotlin-dsl`
}

dependencies {
  implementation(libs.buildscript.bouncycastle)

  testImplementation(kotlin("test"))
}

tasks.test {
  useJUnitPlatform()
}

gradlePlugin {
  plugins {
    register("natives") {
      id = "tree-sitter-process.natives"
      implementationClass = "com.eygraber.treesitter.process.natives.NativesPlugin"
    }
    register("hostNatives") {
      id = "tree-sitter-process.host-natives"
      implementationClass = "com.eygraber.treesitter.process.natives.HostNativesPlugin"
    }
  }
}
