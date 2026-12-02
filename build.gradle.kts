plugins {
    id("fabric-loom") version "1.9-SNAPSHOT"
    kotlin("jvm") version "2.1.0"
}

base {
    archivesName.set(property("archives_base_name") as String)
}

group = property("maven_group") as String
version = property("mod_version") as String

repositories {
    maven("https://maven.impactdev.net/repository/development/")
    maven("https://maven.terraformersmc.com/")
    mavenCentral()
}

dependencies {
    minecraft("com.mojang:minecraft:${property("minecraft_version")}")
    mappings("net.fabricmc:yarn:${property("yarn_mappings")}:v2")
    modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_version")}")
    modImplementation("net.fabricmc:fabric-language-kotlin:${property("kotlin_loader_version")}")
    modImplementation("com.cobblemon:fabric:${property("cobblemon_version")}")
}

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("fabric.mod.json") {
        expand("version" to project.version)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}

kotlin {
    jvmToolchain(21)
}

java {
    withSourcesJar()
}
