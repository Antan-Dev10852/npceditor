package antan.npceditor.data

import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement
import net.minecraft.nbt.NbtList
import net.minecraft.registry.RegistryWrapper
import net.minecraft.server.MinecraftServer
import net.minecraft.world.PersistentState

class NpcStorage : PersistentState() {
    val npcs = LinkedHashMap<String, NpcData>()

    override fun writeNbt(nbt: NbtCompound, registryLookup: RegistryWrapper.WrapperLookup): NbtCompound {
        val list = NbtList()
        npcs.values.forEach { list.add(it.toNbt()) }
        nbt.put("npcs", list)
        return nbt
    }

    companion object {
        private const val KEY = "npceditor_npcs"

        private val TYPE = PersistentState.Type<NpcStorage>(
            { NpcStorage() },
            { nbt, _ -> read(nbt) },
            null
        )

        private fun read(nbt: NbtCompound): NpcStorage {
            val storage = NpcStorage()
            val list = nbt.getList("npcs", NbtElement.COMPOUND_TYPE.toInt())
            for (i in 0 until list.size) {
                try {
                    val data = NpcData.fromNbt(list.getCompound(i))
                    if (data.id.isNotBlank()) storage.npcs[data.id] = data
                } catch (e: Exception) {
                    antan.npceditor.NpcEditorMod.LOGGER.error("Skipped a corrupt NPC entry in world data", e)
                }
            }
            return storage
        }

        fun get(server: MinecraftServer): NpcStorage =
            server.overworld.persistentStateManager.getOrCreate(TYPE, KEY)
    }
}
