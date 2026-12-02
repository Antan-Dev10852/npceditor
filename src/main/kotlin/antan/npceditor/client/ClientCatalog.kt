package antan.npceditor.client

import antan.npceditor.data.ShowdownFormat
import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement

data class SpeciesEntry(val id: String, val name: String, val dex: Int, val generation: Int, val types: List<String>)

object ClientCatalog {
    var species: List<SpeciesEntry> = emptyList()
    var moves: List<String> = emptyList()
    var abilities: List<String> = emptyList()
    var natures: List<String> = emptyList()
    var requested = false

    private fun strings(nbt: NbtCompound, key: String): List<String> {
        val list = nbt.getList(key, NbtElement.STRING_TYPE.toInt())
        return (0 until list.size).map { list.getString(it) }
    }

    fun apply(nbt: NbtCompound) {
        val list = nbt.getList("species", NbtElement.COMPOUND_TYPE.toInt())
        species = (0 until list.size).map {
            val c = list.getCompound(it)
            SpeciesEntry(c.getString("id"), c.getString("name"), c.getInt("dex"), c.getInt("gen"), strings(c, "types"))
        }
        moves = strings(nbt, "moves")
        abilities = strings(nbt, "abilities")
        natures = strings(nbt, "natures")
    }

    fun find(id: String): SpeciesEntry? = species.firstOrNull { it.id == id }

    fun isSpecies(simpleId: String): Boolean = resolve(simpleId) != null

    private fun resolve(simpleId: String): SpeciesEntry? =
        species.firstOrNull { ShowdownFormat.id(it.name) == simpleId || ShowdownFormat.id(it.id.substringAfter(':')) == simpleId }

    fun resolveSpeciesId(simpleId: String): String = resolve(simpleId)?.id ?: "cobblemon:$simpleId"
}
