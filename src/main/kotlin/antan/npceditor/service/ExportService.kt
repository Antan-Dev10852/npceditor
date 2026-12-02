package antan.npceditor.service

import antan.npceditor.NpcEditorMod
import antan.npceditor.config.ConfigManager
import antan.npceditor.data.NpcData
import antan.npceditor.data.TemplateStore
import antan.npceditor.permission.PermissionLevel
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement
import net.minecraft.nbt.NbtList
import net.minecraft.nbt.StringNbtReader
import net.minecraft.server.MinecraftServer
import net.minecraft.server.network.ServerPlayerEntity
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class Outcome(val ok: Boolean, val message: String)

object ExportService {
    private val cfg get() = ConfigManager.config.transfer
    private val fileRegex = Regex("[A-Za-z0-9_.\\-]{1,64}\\.snbt")
    private val dirs = setOf("imports", "backups", "exports")
    private val gson = GsonBuilder().setPrettyPrinting().create()

    private fun root(): Path = FabricLoader.getInstance().configDir.resolve(cfg.folderName.ifBlank { "npceditor" })

    private fun dir(name: String): Path = root().resolve(name).also { Files.createDirectories(it) }

    private fun safeName(text: String): String = text.lowercase().replace(Regex("[^a-z0-9_\\-]+"), "_").trim('_').ifEmpty { "file" }.take(48)

    private fun write(path: Path, nbt: NbtCompound) {
        Files.createDirectories(path.parent)
        Files.writeString(path, nbt.asString())
    }

    private fun read(path: Path): NbtCompound? {
        if (!Files.isRegularFile(path)) return null
        if (Files.size(path) > cfg.maxFileSizeKb * 1024L) return null
        return runCatching { StringNbtReader.parse(Files.readString(path)) }.getOrNull()
    }

    fun exportNpc(data: NpcData): Outcome {
        val out = NbtCompound()
        out.putInt("format", 1)
        out.putString("type", "npc")
        val npc = data.copy()
        npc.entityUuid = null
        out.put("npc", npc.toNbt())
        val path = dir("exports").resolve(safeName(data.id) + ".snbt")
        return runCatching { write(path, out) }.fold(
            { Outcome(true, "Exported to ${cfg.folderName}/exports/${path.fileName}") },
            { Outcome(false, "Export failed: ${it.message}") }
        )
    }

    fun exportTemplate(entry: TemplateEntry): Outcome {
        val out = NbtCompound()
        out.putInt("format", 1)
        out.putString("type", "template")
        val t = NbtCompound()
        t.putString("name", entry.name)
        t.putString("category", entry.category)
        t.putString("description", entry.description)
        t.put("npc", entry.npc.copy())
        out.put("template", t)
        val path = dir("exports").resolve("template_" + safeName(entry.id) + ".snbt")
        return runCatching { write(path, out) }.fold(
            { Outcome(true, "Exported to ${cfg.folderName}/exports/${path.fileName}") },
            { Outcome(false, "Export failed: ${it.message}") }
        )
    }

    fun exportDatapack(data: NpcData): Outcome {
        if (data.trainer.team.isEmpty()) return Outcome(false, "This NPC has no trainer team to export.")
        val obj = JsonObject()
        val names = JsonArray()
        names.add(data.displayName)
        obj.add("names", names)
        obj.addProperty("resourceIdentifier", data.npcClass)
        val party = JsonObject()
        party.addProperty("type", "simple")
        val pokemon = JsonArray()
        data.trainer.team.forEach { pokemon.add(it.propertiesString()) }
        party.add("pokemon", pokemon)
        obj.add("party", party)
        val base = dir("exports").resolve("datapack")
        val ns = cfg.datapackNamespace.ifBlank { "npceditor_export" }
        return runCatching {
            val file = base.resolve("data").resolve(ns).resolve("npcs").resolve(safeName(data.id) + ".json")
            Files.createDirectories(file.parent)
            Files.writeString(file, gson.toJson(obj))
            val meta = JsonObject()
            val pack = JsonObject()
            pack.addProperty("pack_format", cfg.datapackPackFormat)
            pack.addProperty("description", "Exported by NPC Editor")
            meta.add("pack", pack)
            Files.writeString(base.resolve("pack.mcmeta"), gson.toJson(meta))
        }.fold(
            { Outcome(true, "Datapack written to ${cfg.folderName}/exports/datapack") },
            { Outcome(false, "Export failed: ${it.message}") }
        )
    }

    fun backup(server: MinecraftServer, reason: String): Outcome {
        val out = NbtCompound()
        out.putInt("format", 1)
        out.putString("type", "backup")
        out.putString("reason", reason)
        val npcs = NbtList()
        NpcService.storage(server).npcs.values.forEach { npcs.add(it.toNbt()) }
        out.put("npcs", npcs)
        val templates = NbtList()
        for (t in TemplateStore.get(server).templates.values) {
            val c = NbtCompound()
            c.putString("name", t.name)
            c.putString("category", t.category)
            c.putString("description", t.description)
            c.put("npc", t.npc.copy())
            templates.add(c)
        }
        out.put("templates", templates)
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val path = dir("backups").resolve("backup-$stamp.snbt")
        return runCatching {
            write(path, out)
            val files = Files.list(dir("backups")).use { s -> s.filter { it.fileName.toString().startsWith("backup-") }.sorted().toList() }
            val extra = files.size - cfg.maxBackups.coerceAtLeast(1)
            if (extra > 0) files.take(extra).forEach { Files.deleteIfExists(it) }
        }.fold(
            { Outcome(true, "Backup saved: ${path.fileName} (${npcs.size} NPCs)") },
            { Outcome(false, "Backup failed: ${it.message}") }
        )
    }

    fun autoBackup(server: MinecraftServer) {
        if (!cfg.autoBackupOnStop) return
        val outcome = backup(server, "auto")
        NpcEditorMod.LOGGER.info(outcome.message)
    }

    fun listFiles(): List<String> {
        val result = mutableListOf<String>()
        for (d in listOf("imports", "backups", "exports")) {
            val path = root().resolve(d)
            if (!Files.isDirectory(path)) continue
            runCatching {
                Files.list(path).use { s ->
                    s.map { it.fileName.toString() }.filter { fileRegex.matches(it) }.sorted().forEach { result.add("$d/$it") }
                }
            }
        }
        return result
    }

    fun import(player: ServerPlayerEntity, level: PermissionLevel, relative: String): Outcome {
        val allowed = level == PermissionLevel.ADMIN || (level == PermissionLevel.BUILDER && cfg.allowBuilderImport)
        if (!allowed) return Outcome(false, "You do not have permission to import files.")
        val parts = relative.split('/')
        if (parts.size != 2 || parts[0] !in dirs || !fileRegex.matches(parts[1])) return Outcome(false, "Invalid file.")
        val base = root().normalize()
        val path = base.resolve(parts[0]).resolve(parts[1]).normalize()
        if (!path.startsWith(base)) return Outcome(false, "Invalid file.")
        val nbt = read(path) ?: return Outcome(false, "Could not read ${parts[1]} (missing, too large or invalid).")
        return when (nbt.getString("type")) {
            "npc" -> {
                val error = NpcService.addImported(player, level, NpcData.fromNbt(nbt.getCompound("npc")), false)
                if (error != null) Outcome(false, error) else Outcome(true, "Imported the NPC at your position.")
            }
            "template" -> {
                val t = nbt.getCompound("template")
                val error = TemplateService.saveFrom(player, level, t.getString("name"), t.getString("category"), t.getString("description"), t.getCompound("npc"))
                if (error != null) Outcome(false, error) else Outcome(true, "Imported the template.")
            }
            "backup" -> restore(player, level, nbt)
            else -> Outcome(false, "Unknown file type.")
        }
    }

    private fun restore(player: ServerPlayerEntity, level: PermissionLevel, nbt: NbtCompound): Outcome {
        var restored = 0
        var skipped = 0
        val storage = NpcService.storage(player.server)
        val npcs = nbt.getList("npcs", NbtElement.COMPOUND_TYPE.toInt())
        for (i in 0 until npcs.size) {
            val data = NpcData.fromNbt(npcs.getCompound(i))
            if (data.id.isBlank() || storage.npcs.containsKey(data.id)) {
                skipped++
                continue
            }
            if (NpcService.addImported(player, level, data, true) == null) restored++ else skipped++
        }
        var templates = 0
        val tl = nbt.getList("templates", NbtElement.COMPOUND_TYPE.toInt())
        val known = TemplateStore.get(player.server).templates.values.map { it.name }.toSet()
        for (i in 0 until tl.size) {
            val t = tl.getCompound(i)
            if (t.getString("name") in known) continue
            if (TemplateService.saveFrom(player, level, t.getString("name"), t.getString("category"), t.getString("description"), t.getCompound("npc")) == null) templates++
        }
        return Outcome(true, "Restored $restored NPCs and $templates templates, skipped $skipped existing or invalid.")
    }
}
