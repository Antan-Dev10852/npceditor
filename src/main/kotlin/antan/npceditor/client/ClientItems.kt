package antan.npceditor.client

import net.minecraft.registry.Registries

object ClientItems {
    private var cache: List<String>? = null

    fun ids(): List<String> {
        cache?.let { return it }
        val list = Registries.ITEM.ids.map { it.toString() }.filter { it != "minecraft:air" }.sorted()
        cache = list
        return list
    }
}
