package antan.npceditor.data

import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement
import net.minecraft.nbt.NbtList
import net.minecraft.nbt.NbtString
import net.minecraft.registry.RegistryWrapper
import net.minecraft.server.MinecraftServer
import net.minecraft.world.PersistentState
import java.util.UUID

class SavedTemplate(
    var id: String,
    var name: String,
    var category: String,
    var description: String,
    var owner: UUID?,
    var ownerName: String,
    var createdAt: Long,
    var npc: NbtCompound
)

class TemplateStore : PersistentState() {
    val templates = LinkedHashMap<String, SavedTemplate>()
    val favorites = HashMap<UUID, MutableSet<String>>()

    fun favoritesOf(player: UUID): MutableSet<String> = favorites.getOrPut(player) { HashSet() }

    override fun writeNbt(nbt: NbtCompound, registryLookup: RegistryWrapper.WrapperLookup): NbtCompound {
        val list = NbtList()
        for (t in templates.values) {
            val c = NbtCompound()
            c.putString("id", t.id)
            c.putString("name", t.name)
            c.putString("category", t.category)
            c.putString("description", t.description)
            t.owner?.let { c.putString("owner", it.toString()) }
            c.putString("ownerName", t.ownerName)
            c.putLong("createdAt", t.createdAt)
            c.put("npc", t.npc.copy())
            list.add(c)
        }
        nbt.put("templates", list)
        val fav = NbtList()
        for ((player, ids) in favorites) {
            val c = NbtCompound()
            c.putString("player", player.toString())
            val l = NbtList()
            ids.forEach { l.add(NbtString.of(it)) }
            c.put("ids", l)
            fav.add(c)
        }
        nbt.put("favorites", fav)
        return nbt
    }

    companion object {
        private const val KEY = "npceditor_templates"

        private val TYPE = PersistentState.Type<TemplateStore>(
            { TemplateStore() },
            { nbt, _ -> read(nbt) },
            null
        )

        private fun read(nbt: NbtCompound): TemplateStore {
            val store = TemplateStore()
            val list = nbt.getList("templates", NbtElement.COMPOUND_TYPE.toInt())
            for (i in 0 until list.size) {
                val c = list.getCompound(i)
                val id = c.getString("id")
                if (id.isBlank()) continue
                val owner = runCatching { UUID.fromString(c.getString("owner")) }.getOrNull()
                store.templates[id] = SavedTemplate(
                    id, c.getString("name"), c.getString("category"), c.getString("description"),
                    owner, c.getString("ownerName"), c.getLong("createdAt"), c.getCompound("npc")
                )
            }
            val fav = nbt.getList("favorites", NbtElement.COMPOUND_TYPE.toInt())
            for (i in 0 until fav.size) {
                val c = fav.getCompound(i)
                val player = runCatching { UUID.fromString(c.getString("player")) }.getOrNull() ?: continue
                val l = c.getList("ids", NbtElement.STRING_TYPE.toInt())
                for (k in 0 until l.size) store.favoritesOf(player).add(l.getString(k))
            }
            return store
        }

        fun get(server: MinecraftServer): TemplateStore =
            server.overworld.persistentStateManager.getOrCreate(TYPE, KEY)
    }
}
