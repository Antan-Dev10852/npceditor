package antan.npceditor.service

import antan.npceditor.cobblemon.SpeciesInfo
import antan.npceditor.cobblemon.TrainerBridge
import antan.npceditor.data.PokemonSlot
import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtList

object NpcCatalog {
    private var speciesCache: List<SpeciesInfo> = emptyList()
    private var moveCache: List<String> = emptyList()
    private var abilityCache: List<String> = emptyList()
    private var natureCache: List<String> = emptyList()

    fun species(): List<SpeciesInfo> {
        if (speciesCache.isEmpty()) speciesCache = TrainerBridge.species()
        return speciesCache
    }

    fun moves(): List<String> {
        if (moveCache.isEmpty()) moveCache = TrainerBridge.moves()
        return moveCache
    }

    fun abilities(): List<String> {
        if (abilityCache.isEmpty()) abilityCache = TrainerBridge.abilities()
        return abilityCache
    }

    fun natures(): List<String> {
        if (natureCache.isEmpty()) natureCache = TrainerBridge.natures()
        return natureCache
    }

    private var nbtCache: NbtCompound? = null

    fun toNbt(): NbtCompound {
        nbtCache?.let { return it }
        val nbt = NbtCompound()
        val sp = NbtList()
        for (s in species()) {
            val c = NbtCompound()
            c.putString("id", s.id)
            c.putString("name", s.name)
            c.putInt("dex", s.dex)
            c.putInt("gen", s.generation)
            c.put("types", PokemonSlot.stringList(s.types))
            sp.add(c)
        }
        nbt.put("species", sp)
        nbt.put("moves", PokemonSlot.stringList(moves()))
        nbt.put("abilities", PokemonSlot.stringList(abilities()))
        nbt.put("natures", PokemonSlot.stringList(natures()))
        if (speciesCache.isNotEmpty()) nbtCache = nbt
        return nbt
    }
}
