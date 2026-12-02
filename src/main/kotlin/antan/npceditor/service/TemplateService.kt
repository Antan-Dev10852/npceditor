package antan.npceditor.service

import antan.npceditor.config.ConfigManager
import antan.npceditor.data.NpcData
import antan.npceditor.data.SavedTemplate
import antan.npceditor.data.TemplateStore
import antan.npceditor.permission.PermissionLevel
import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtList
import net.minecraft.server.MinecraftServer
import net.minecraft.server.network.ServerPlayerEntity

object TemplateService {
    private val cfg get() = ConfigManager.config.transfer

    fun all(server: MinecraftServer): List<TemplateEntry> {
        val saved = TemplateStore.get(server).templates.values.map {
            TemplateEntry(it.id, it.name, it.category, it.description, false, it.ownerName, it.npc)
        }
        return BuiltinTemplates.all() + saved
    }

    fun find(server: MinecraftServer, id: String): TemplateEntry? = all(server).firstOrNull { it.id == id }

    fun summaries(player: ServerPlayerEntity): NbtList {
        val favorites = TemplateStore.get(player.server).favoritesOf(player.uuid)
        val list = NbtList()
        for (e in all(player.server)) {
            val c = NbtCompound()
            c.putString("id", e.id)
            c.putString("name", e.name)
            c.putString("category", e.category)
            c.putString("description", e.description)
            c.putBoolean("builtin", e.builtin)
            c.putBoolean("favorite", e.id in favorites)
            c.putBoolean("trainer", e.npc.getCompound("trainer").getBoolean("enabled"))
            c.putString("owner", e.ownerName)
            list.add(c)
        }
        return list
    }

    private fun clean(npc: NpcData): NpcData {
        npc.id = ""
        npc.owner = null
        npc.ownerName = ""
        npc.entityUuid = null
        npc.createdAt = 0L
        npc.revision = 0
        npc.template = ""
        npc.positionSaved = true
        npc.x = 0.0
        npc.y = 0.0
        npc.z = 0.0
        return npc
    }

    private fun slug(text: String): String {
        val s = text.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        return if (s.isEmpty()) "template" else s.take(32)
    }

    private fun uniqueId(store: TemplateStore, base: String): String {
        if (!store.templates.containsKey(base)) return base
        var n = 2
        while (store.templates.containsKey("${base}_$n")) n++
        return "${base}_$n"
    }

    fun saveFrom(player: ServerPlayerEntity, level: PermissionLevel, name: String, category: String, description: String, npcNbt: NbtCompound): String? {
        if (!level.atLeast(PermissionLevel.BUILDER)) return "You do not have permission to do that."
        if (level != PermissionLevel.ADMIN && !cfg.allowBuilderTemplates) return "Only administrators can create templates."
        val store = TemplateStore.get(player.server)
        if (store.templates.size >= cfg.maxTemplates) return "The template limit has been reached."
        val cleanName = name.replace("§", "").trim().take(cfg.maxTemplateNameLength)
        if (cleanName.isEmpty()) return "The template needs a name."
        val npc = NpcData.fromNbt(npcNbt)
        InteractionValidator.sanitize(npc, level, null)?.let { return it }
        clean(npc)
        npc.template = cleanName
        val id = uniqueId(store, slug(cleanName))
        store.templates[id] = SavedTemplate(
            id, cleanName,
            if (category in BuiltinTemplates.categories) category else "Custom",
            description.replace("§", "").trim().take(cfg.maxTemplateDescriptionLength),
            player.uuid, player.gameProfile.name, System.currentTimeMillis(), npc.toNbt()
        )
        store.markDirty()
        NpcService.log("${player.gameProfile.name} saved template $id")
        return null
    }

    fun save(player: ServerPlayerEntity, level: PermissionLevel, data: NbtCompound): String? =
        saveFrom(player, level, data.getString("name"), data.getString("category"), data.getString("description"), data.getCompound("npc"))

    fun delete(player: ServerPlayerEntity, level: PermissionLevel, id: String): String? {
        val store = TemplateStore.get(player.server)
        val t = store.templates[id] ?: return "Built-in templates cannot be deleted."
        if (level != PermissionLevel.ADMIN && t.owner != player.uuid) return "You can only delete your own templates."
        store.templates.remove(id)
        store.favorites.values.forEach { it.remove(id) }
        store.markDirty()
        NpcService.log("${player.gameProfile.name} deleted template $id")
        return null
    }

    fun duplicate(player: ServerPlayerEntity, level: PermissionLevel, id: String): String? {
        val source = find(player.server, id) ?: return "Unknown template."
        return saveFrom(player, level, source.name + " (Copy)", source.category, source.description, source.npc)
    }

    fun favorite(player: ServerPlayerEntity, id: String) {
        if (find(player.server, id) == null) return
        val store = TemplateStore.get(player.server)
        val set = store.favoritesOf(player.uuid)
        if (!set.add(id)) set.remove(id)
        store.markDirty()
    }

    fun draftFor(server: MinecraftServer, id: String): NbtCompound? {
        val t = find(server, id) ?: return null
        val npc = clean(NpcData.fromNbt(t.npc))
        npc.template = t.name
        return npc.toNbt()
    }
}
