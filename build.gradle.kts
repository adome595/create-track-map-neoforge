import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar

plugins {
  kotlin("jvm") version "2.1.0"
  kotlin("plugin.serialization") version "2.1.0"
  java
  id("net.neoforged.moddev") version "2.0.78"
  id("com.gradleup.shadow") version "8.3.5"
  id("com.modrinth.minotaur") version "2.+"
}

val mod_id: String by project
val mod_version: String by project
val minecraft_version: String by project
val maven_group: String by project
val archives_base_name: String by project
val neo_version: String by project
val kotlin_for_forge_version: String by project
val create_version: String by project
val ponder_version: String by project
val flywheel_version: String by project
val ktor_version: String by project
val kotlin_css_version: String by project
val modrinth_id: String by project

version = mod_version
group = maven_group

val archives_version = "$mod_version+mc$minecraft_version-neoforge"

base {
  archivesName.set(archives_base_name)
}

repositories {
  mavenCentral()
  maven("https://maven.neoforged.net/releases")
  maven("https://thedarkcolour.github.io/KotlinForForge/")
  maven("https://maven.createmod.net")
}

java {
  toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

kotlin {
  jvmToolchain(21)
}

neoForge {
  version = neo_version

  runs {
    register("client") {
      client()
    }
    register("server") {
      server()
      programArguments.add("--nogui")
    }
  }

  mods {
    register(mod_id) {
      sourceSet(sourceSets.main.get())
    }
  }
}


val shadowDep: Configuration by configurations.creating
configurations.implementation.get().extendsFrom(shadowDep)

dependencies {
  implementation("thedarkcolour:kotlinforforge-neoforge:$kotlin_for_forge_version")

  implementation("com.simibubi.create:create-$minecraft_version:$create_version") {
    isTransitive = false
  }
  implementation("net.createmod.ponder:Ponder-NeoForge-$minecraft_version:$ponder_version")
  compileOnly("dev.engine-room.flywheel:flywheel-neoforge-api-$minecraft_version:$flywheel_version")
  runtimeOnly("dev.engine-room.flywheel:flywheel-neoforge-$minecraft_version:$flywheel_version")


  val kotlinxExcludes: ExternalModuleDependency.() -> Unit = {
    exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-serialization-core")
    exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-serialization-json")
  }
  shadowDep("io.ktor:ktor-server-core-jvm:$ktor_version", kotlinxExcludes)
  shadowDep("io.ktor:ktor-server-cio-jvm:$ktor_version", kotlinxExcludes)
  shadowDep("io.ktor:ktor-server-cors-jvm:$ktor_version", kotlinxExcludes)
  shadowDep("org.jetbrains.kotlin-wrappers:kotlin-css-jvm:$kotlin_css_version")
}

tasks {
  val templateProps = mapOf(
    "mod_id" to mod_id,
    "version" to mod_version,
    "minecraft_version" to minecraft_version,
    "neo_version" to neo_version,
    "kff_version" to kotlin_for_forge_version,
    "create_version" to create_version.substringBefore("+").trimEnd('.'),
  )

  processResources {
    inputs.properties(templateProps)
    filteringCharset = "UTF-8"
    filesMatching("META-INF/neoforge.mods.toml") {
      expand(templateProps)
    }
  }

  withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
  }

  jar {
    archiveBaseName.set(archives_base_name)
    archiveVersion.set(archives_version)
    archiveClassifier.set("slim")
  }

  shadowJar {
    archiveBaseName.set(archives_base_name)
    archiveVersion.set(archives_version)
    archiveClassifier.set("")

    dependencies {
      exclude(dependency("org.jetbrains.kotlin:.*"))
      exclude(dependency("org.jetbrains.kotlinx:kotlinx-coroutines-.*"))
      exclude(dependency("org.jetbrains.kotlinx:kotlinx-serialization-.*"))
      exclude(dependency("org.slf4j:.*"))
    }

    listOf(
      "com.typesafe.config",
      "org.fusesource.jansi",
      "kotlinx.css",
      "io.ktor",
      "org.intellij.lang.annotations",
      "org.jetbrains.annotations",
    ).forEach { pkg -> relocate(pkg, "littlechasiu.ctm.dependencies.$pkg") }

    configurations = listOf(shadowDep)
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
  }

  build {
    dependsOn(shadowJar)
  }
}

modrinth {
  token.set(System.getenv("MODRINTH_TOKEN"))
  projectId.set(modrinth_id)
  versionNumber.set(mod_version)
  versionName.set("CTM NeoForge $mod_version")
  gameVersions.add(minecraft_version)
  loaders.add("neoforge")
  dependencies {
    required.project("create")
    required.project("kotlin-for-forge")
  }

  uploadFile.set(tasks.named<ShadowJar>("shadowJar"))
  changelog.set(project.file("CHANGELOG.md").readText())
  syncBodyFrom.set(project.file("README.md").readText())
}

tasks.modrinth.get().dependsOn(tasks.modrinthSyncBody)
