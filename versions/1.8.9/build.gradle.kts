// ClientM for Minecraft 1.8.9 (Forge 11.15.1.2318).
//
// The 1.7.10 project's sources and resources (../../src/main) are shared: everything there is compiled here too,
// except
//   - files this folder overrides (a file at the same relative path under src/main replaces the shared one), and
//   - the paths in `notShared` below (1.7.10-only code: its mixins, Angelica/Vulkan glue, dev tools).
// So a shared class only needs a 1.8.9 copy when the two versions' APIs really differ; small differences go through
// the per-version compat classes (com.clientm.compat.Mc, com.kangetsulyrics.port.*).
plugins {
    java
    id("gg.essential.loom") version "1.15.53"
    id("dev.architectury.architectury-pack200") version "0.1.3"
    id("com.gradleup.shadow") version "9.6.1"
}

group = "com.clientm"
// Same release number as the launcher (launcher/package.json), so both versions' mods carry the release they ship in.
val releaseVersion: String = Regex("\"version\"\\s*:\\s*\"([^\"]+)\"")
    .find(file("../../launcher/package.json").readText())!!.groupValues[1]
version = "$releaseVersion-1.8.9"

/** com.clientm.Tags (the 1.7.10 build generates it from the git tag): here from the release number. */
val generateTags = tasks.register("generateTags") {
    val out = layout.buildDirectory.dir("generated/tags").get().asFile
    val v = version.toString()
    inputs.property("version", v)
    outputs.dir(out)
    doLast {
        val f = File(out, "com/clientm/Tags.java")
        f.parentFile.mkdirs()
        f.writeText(
            "package com.clientm;\n\npublic final class Tags {\n\n    public static final String VERSION = \"$v\";\n\n" +
                "    private Tags() {}\n}\n",
        )
    }
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(8))
}

loom {
    runConfigs {
        remove(getByName("server"))
        getByName("client").programArgs("--tweakClass", "org.spongepowered.asm.launch.MixinTweaker")
        // Debug: ./gradlew runClient -Pclientm.smoke opens a test world, screenshots the HUD and quits.
        if (project.hasProperty("clientm.smoke")) getByName("client").property("clientm.smoke", "true")
        if (project.hasProperty("clientm.bench")) getByName("client").property("clientm.bench", "true")
    }
    forge {
        pack200Provider.set(dev.architectury.pack200.java.Pack200Adapter())
        mixinConfig("mixins.clientm.json")
    }
    mixin {
        useLegacyMixinAp.set(true) // Loom feeds the annotation processor the dev -> runtime name mappings
        defaultRefmapName.set("mixins.clientm.refmap.json")
    }
}

repositories {
    maven("https://repo.spongepowered.org/maven/")
}

val sharedRoot = file("../../src/main")
val localRoot = file("src/main")

/** Shared paths (relative to src/main/java or src/main/resources) that 1.7.10 keeps to itself. */
val notShared = listOf(
    "com/clientm/mixins/",                    // 1.7.10 mixins; 1.8.9 has its own in this folder
    "com/clientm/debug/ScreenshotTour.java",  // 1.7.10 screenshot tour / benchmark tool
    "com/clientm/debug/TeamTest.java",        // 1.7.10 pretend teammates for trying Team View
    // 1.7-only fixes and switches for Angelica, lwjgl3ify and MCPatcher, none of which exist on 1.8.9:
    "com/clientm/input/FloatMouse.java",
    "com/clientm/input/PlayerMoves.java",     // Hit Fix K3 Network Thread
    "com/clientm/module/impl/HudCachingModule.java",
    "com/clientm/module/impl/LazyChunksModule.java",
    "com/clientm/module/impl/ChunkLoadingModule.java",
    "com/clientm/module/impl/FrameSubmitModule.java",
    "com/clientm/module/impl/CustomSkiesModule.java",
    "com/clientm/render/ChunkSafetyNet.java",
    "com/clientm/render/GlFastFrame.java",    // Angelica on OpenGL
    "com/clientm/render/GlHudPaste.java",
    "com/clientm/render/LightBudget.java",
    "com/clientm/render/GlShaderWarmup.java",
    "com/clientm/render/ThreadSwap.java",
    "com/clientm/render/FramePace.java",
    "com/clientm/render/ObsWatch.java",       // for Fast Frame Submit's "Make room for OBS"
    "com/clientm/render/ClassWarmup.java",
    "com/clientm/debug/GlFrameTimer.java",
    "com/clientm/render/players/",            // native player renderer (Angelica / GL 3.3 path)
    "com/clientm/module/impl/NativePlayersModule.java",
    "mixins.clientm.json",                    // replaced by this folder's
    "mcmod.info",                             // replaced by this folder's
)

fun isNotShared(kind: String, rel: String) =
    notShared.any { rel == it || (it.endsWith("/") && rel.startsWith(it)) } || file("$localRoot/$kind/$rel").exists()

fun sharedFilter(kind: String) = Spec<FileTreeElement> { el ->
    val f = el.file
    if (!f.isFile || !f.toPath().startsWith(sharedRoot.toPath())) return@Spec false
    isNotShared(kind, el.relativePath.pathString)
}

/**
 * Names that only changed between 1.7.10 and 1.8.9 (same meaning, new name). Applied to the shared sources, so these
 * need no version blocks. Keep each one unambiguous.
 */
val renames = listOf(
    Regex("""\bcpw\.mods\.fml\.""") to "net.minecraftforge.fml.",
    Regex("""\.fontRenderer\b""") to ".fontRendererObj",
    Regex("""\.getIsKeyPressed\(\)""") to ".isKeyDown()",
    Regex("""\.boundingBox\b""") to ".getEntityBoundingBox()",
    Regex("""\.getCommandSenderName\(\)""") to ".getName()",
    Regex("""\bVec3\.createVectorHelper\(""") to "new Vec3(",
    Regex("""\.renderViewEntity\b""") to ".getRenderViewEntity()",
    Regex("""\.skylightSubtracted\b""") to ".getSkylightSubtracted()",
    Regex("""\.(enable|disable)Lightmap\([^)]*\)""") to ".$1Lightmap()",
    Regex("""\bRenderManager\.instance\b""") to "net.minecraft.client.Minecraft.getMinecraft().getRenderManager()",
    Regex("""\.func_147674_a\(""") to ".create(", // PositionedSoundRecord
    Regex("""\.func_96539_a\(""") to ".getObjectiveInDisplaySlot(",
    Regex("""\.func_96534_i\(""") to ".getSortedScores(",
    Regex("""\.func_150905_g\(""") to ".getHealAmount(", // ItemFood
    Regex("""\.func_150906_h\(""") to ".getSaturationModifier(",
    Regex("""\.func_147447_a\(""") to ".rayTraceBlocks(",
    Regex("""\bmouseMovedOrUp\b""") to "mouseReleased",
    // Interface the session mixin implements; Mixin forbids loading anything from the mixin package itself.
    Regex("""\bcom\.clientm\.mixins\.AccessorMinecraft_Session\b""") to "com.clientm.compat.AccessorMinecraft_Session",
    // GuiScreen's input methods throw IOException on 1.8.9; screens calling up to them pass it on unchecked.
    Regex("""\bsuper\.(mouseClicked|keyTyped|handleMouseInput|handleKeyboardInput|handleInput)\(([^;]*)\);""") to
        "try { super.$1($2); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }",
    Regex("""\bnew ScaledResolution\(""") to "com.clientm.compat.Res.of(",
    // The 1.7 Tessellator API goes to a 1.8.9 stand-in (com.clientm.compat.LegacyTessellator).
    Regex("""\bTessellator(\s+\w+\s*=\s*)Tessellator\.instance\b""") to
        "com.clientm.compat.LegacyTessellator$1com.clientm.compat.LegacyTessellator.instance",
    Regex("""\bTessellator\.instance\b""") to "com.clientm.compat.LegacyTessellator.instance",
)

/**
 * 1.8.9's GlStateManager remembers the GL state it last set and skips calls it thinks change nothing. ClientM's own
 * code was written for 1.7.10, which has no such memory, and calls OpenGL directly. Those calls go to
 * com.clientm.compat.GlSync instead, which sets the state both ways so the memory and OpenGL always agree. Files that
 * save and restore the GL state themselves around their drawing (glPushAttrib/glPopAttrib) stay raw: the restore puts
 * back the real state, and the memory never saw the change. The lyrics code (com.kangetsulyrics) does that throughout.
 */
val glSync = "com.clientm.compat.GlSync"
val glStateRenames = listOf(
    Regex("""\bGL11\.glEnable\(""") to "$glSync.enable(",
    Regex("""\bGL11\.glDisable\(""") to "$glSync.disable(",
    Regex("""\bGL11\.glColor4f\(""") to "$glSync.color(",
    Regex("""\bGL11\.glDepthMask\(""") to "$glSync.depthMask(",
    Regex("""\bGL11\.glBindTexture\(""") to "$glSync.bindTexture(",
    Regex("""\bOpenGlHelper\.glBlendFunc\(""") to "$glSync.blendFuncSeparate(",
    Regex("""\bGL11\.glBlendFunc\(""") to "$glSync.blendFunc(",
    Regex("""\bGL11\.glAlphaFunc\(""") to "$glSync.alphaFunc(",
)

/**
 * Copies the shared Java sources into build/preprocessed for this version:
 *  - the renames above (for example Forge's packages: cpw.mods.fml.* is net.minecraftforge.fml.* here);
 *  - Version blocks. In a shared file, 1.7.10 compiles the else branch and sees the 1.8.9 lines as comments:
 *        //#if MC189
 *        //$$ code for 1.8.9
 *        //#else
 *        code for 1.7.10
 *        //#endif
 *    Here the //$$ lines are switched on and the else branch is commented out.
 */
val preprocessShared = tasks.register("preprocessShared") {
    val src = file("$sharedRoot/java")
    val out = layout.buildDirectory.dir("preprocessed/java").get().asFile
    inputs.dir(src)
    inputs.files(fileTree("$localRoot/java"))
    outputs.dir(out)
    doLast {
        out.deleteRecursively()
        src.walkTopDown().filter { it.isFile && it.name.endsWith(".java") }.forEach { f ->
            val rel = f.relativeTo(src).invariantSeparatorsPath
            if (isNotShared("java", rel)) return@forEach
            var state = 0 // 0: outside a block, 1: in the MC189 branch, 2: in the else branch
            // The 1.7.10 formatter may put a space after the comment slashes ("// #if", "// $$"); both forms count.
            val directive = Regex("""^//\s*#(if MC189|else|endif)$""")
            val enabledLine = Regex("""^(\s*)//\s*[$][$] ?""")
            val lines = f.readLines().mapIndexed { i, line ->
                val t = line.trim()
                when (directive.find(t)?.groupValues?.get(1)) {
                    "if MC189" -> { check(state == 0) { "$rel:${i + 1}: nested //#if" }; state = 1; line }
                    "else" -> { check(state == 1) { "$rel:${i + 1}: //#else without //#if" }; state = 2; line }
                    "endif" -> { check(state != 0) { "$rel:${i + 1}: //#endif without //#if" }; state = 0; line }
                    else -> when (state) {
                        1 -> enabledLine.replaceFirst(line, "$1")
                        2 -> if (t.isEmpty()) line else "//$$ $line"
                        else -> line
                    }
                }
            }
            check(state == 0) { "$rel: //#if not closed" }
            var text = lines.joinToString("\n", postfix = "\n")
            // A file drawing with the 1.7 Tessellator API gets the 1.8.9 stand-in for the whole type.
            val vanillaTess = "import net.minecraft.client.renderer.Tessellator;"
            if (text.contains(vanillaTess)) {
                text = text.replace(vanillaTess, "import com.clientm.compat.LegacyTessellator;")
                text = Regex("""\bTessellator\b""").replace(text, "LegacyTessellator")
            }
            for ((from, to) in renames) text = from.replace(text, to)
            if (rel.startsWith("com/clientm/") && !text.contains("glPushAttrib")) {
                for ((from, to) in glStateRenames) text = from.replace(text, to)
            }
            val dest = File(out, rel)
            dest.parentFile.mkdirs()
            dest.writeText(text)
        }
    }
}

sourceSets.main {
    java {
        srcDir(files(layout.buildDirectory.dir("preprocessed/java")).builtBy(preprocessShared))
        srcDir(files(layout.buildDirectory.dir("generated/tags")).builtBy(generateTags))
    }
    resources {
        srcDir("$sharedRoot/resources")
        exclude(sharedFilter("resources"))
    }
    // Lets the dev client find mixins.clientm.json next to the classes.
    output.setResourcesDir(java.classesDirectory)
}

val shadowImpl: Configuration = configurations.create("shadowImpl")
configurations.implementation.get().extendsFrom(shadowImpl)

dependencies {
    minecraft("com.mojang:minecraft:1.8.9")
    mappings("de.oceanlabs.mcp:mcp_stable:22-1.8.9")
    forge("net.minecraftforge:forge:1.8.9-11.15.1.2318-1.8.9")

    // 1.8.9 Forge has no Mixin of its own: the mod carries Mixin 0.7.11 and starts it through its tweaker.
    shadowImpl("org.spongepowered:mixin:0.7.11-SNAPSHOT") { isTransitive = false }
    // The "processor" jar carries the annotation processor's own libraries (ASM, Gson, Guava).
    annotationProcessor("org.spongepowered:mixin:0.8.5-SNAPSHOT:processor")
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

tasks.withType<Jar>().configureEach {
    manifest.attributes(
        "FMLCorePluginContainsFMLMod" to "true",
        "ForceLoadAsMod" to "true",
        "TweakClass" to "org.spongepowered.asm.launch.MixinTweaker",
        "MixinConfigs" to "mixins.clientm.json",
    )
}

tasks.shadowJar {
    destinationDirectory.set(layout.buildDirectory.dir("intermediates"))
    archiveClassifier.set("non-obfuscated-with-deps")
    configurations = listOf(shadowImpl)
    exclude("META-INF/versions/**", "module-info.class")
}

tasks.remapJar {
    archiveClassifier.set("")
    inputFile.set(tasks.shadowJar.flatMap { it.archiveFile })
}
