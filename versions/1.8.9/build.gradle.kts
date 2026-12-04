// ClientM for Minecraft 1.8.9 (Forge 11.15.1.2318), proof of concept.
//
// Version-neutral code (the module and setting classes) is compiled straight from the 1.7.10 project's sources, so
// both versions share one copy. Only game glue that differs between versions lives in this folder.
plugins {
    java
    id("gg.essential.loom") version "1.15.53"
    id("dev.architectury.architectury-pack200") version "0.1.3"
}

group = "com.clientm"
version = "0.1.0-1.8.9"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(8))
}

loom {
    forge {
        pack200Provider.set(dev.architectury.pack200.java.Pack200Adapter())
    }
    runConfigs {
        remove(getByName("server"))
        // Debug: ./gradlew runClient -Pclientm.smoke opens a test world, screenshots the HUD and quits.
        if (project.hasProperty("clientm.smoke")) getByName("client").property("clientm.smoke", "true")
    }
}

// Shared with 1.7.10: these files only use names that are the same in both versions' MCP mappings.
val shared = file("../../src/main/java")
sourceSets.main {
    java {
        srcDir(shared)
        // Everything under the shared root is excluded except the listed files.
        val keep = setOf(
            "com/clientm/module/Category.java",
            "com/clientm/module/Module.java",
            "com/clientm/module/HudModule.java",
            "com/clientm/setting/Setting.java",
            "com/clientm/setting/BoolSetting.java",
            "com/clientm/setting/IntSetting.java",
            "com/clientm/setting/ChoiceSetting.java",
            "com/clientm/setting/ActionSetting.java",
        )
        exclude { el ->
            val f = el.file
            f.isFile && f.toPath().startsWith(shared.toPath()) && el.relativePath.pathString !in keep
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:1.8.9")
    mappings("de.oceanlabs.mcp:mcp_stable:22-1.8.9")
    forge("net.minecraftforge:forge:1.8.9-11.15.1.2318-1.8.9")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("mcmod.info") {
        expand("version" to project.version)
    }
}
