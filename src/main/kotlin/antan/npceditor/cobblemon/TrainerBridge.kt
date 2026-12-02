package antan.npceditor.cobblemon

import antan.npceditor.data.PokemonSlot
import antan.npceditor.data.TrainerData
import com.cobblemon.mod.common.Cobblemon
import com.cobblemon.mod.common.api.Priority
import com.cobblemon.mod.common.api.abilities.Abilities
import com.cobblemon.mod.common.api.events.CobblemonEvents
import com.cobblemon.mod.common.api.moves.Moves
import com.cobblemon.mod.common.api.pokemon.Natures
import com.cobblemon.mod.common.api.pokemon.PokemonProperties
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies
import com.cobblemon.mod.common.api.pokemon.stats.Stats
import com.cobblemon.mod.common.api.storage.party.NPCPartyStore
import com.cobblemon.mod.common.battles.BattleBuilder
import com.cobblemon.mod.common.battles.BattleFormat
import com.cobblemon.mod.common.battles.BattleRegistry
import com.cobblemon.mod.common.battles.SuccessfulBattleStart
import com.cobblemon.mod.common.battles.actor.PlayerBattleActor
import com.cobblemon.mod.common.entity.npc.NPCBattleActor
import com.cobblemon.mod.common.entity.npc.NPCEntity
import com.cobblemon.mod.common.pokemon.Pokemon
import net.minecraft.entity.Entity
import net.minecraft.item.ItemStack
import net.minecraft.registry.Registries
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.text.Text
import net.minecraft.util.Identifier

data class SpeciesInfo(val id: String, val name: String, val dex: Int, val types: List<String>, val generation: Int)

object TrainerBridge {
    private val genRanges = listOf(151, 251, 386, 493, 649, 721, 809, 905, 1025)

    fun generationOf(dex: Int): Int {
        val index = genRanges.indexOfFirst { dex <= it }
        return if (index < 0) genRanges.size else index + 1
    }

    fun species(): List<SpeciesInfo> = runCatching {
        PokemonSpecies.species.map {
            val types = listOfNotNull(it.primaryType.name, it.secondaryType?.name).map { n -> n.lowercase() }
            SpeciesInfo(it.resourceIdentifier.toString(), it.name, it.nationalPokedexNumber, types, generationOf(it.nationalPokedexNumber))
        }.sortedBy { it.dex }
    }.getOrDefault(emptyList())

    fun moves(): List<String> = runCatching { Moves.all().map { it.name }.sorted() }.getOrDefault(emptyList())

    fun abilities(): List<String> = runCatching { Abilities.all().map { it.name }.sorted() }.getOrDefault(emptyList())

    fun natures(): List<String> = runCatching {
        Natures.all().map { it.name.path }.sorted()
    }.getOrDefault(emptyList())

    fun speciesId(raw: String): Identifier? =
        Identifier.tryParse(if (raw.contains(':')) raw else "cobblemon:$raw")

    fun hasSpecies(raw: String): Boolean = runCatching {
        speciesId(raw)?.let { PokemonSpecies.getByIdentifier(it) != null } ?: false
    }.getOrDefault(false)

    fun buildPokemon(slot: PokemonSlot, level: Int, log: (String) -> Unit): Pokemon? {
        val id = speciesId(slot.species) ?: return null
        val species = PokemonSpecies.getByIdentifier(id) ?: return null
        val parts = mutableListOf(id.path, "level=$level")
        if (slot.shiny) parts.add("shiny=yes")
        if (slot.gender.isNotBlank()) parts.add("gender=${slot.gender}")
        if (slot.form.isNotBlank()) parts.add("form=${slot.form}")
        if (slot.aspects.isNotEmpty()) parts.add("aspects=${slot.aspects.joinToString(",")}")
        if (slot.nature.isNotBlank()) parts.add("nature=${slot.nature}")
        if (slot.ability.isNotBlank()) parts.add("ability=${slot.ability}")
        val pokemon = runCatching { PokemonProperties.parse(parts.joinToString(" ")).create() }.getOrNull() ?: return null
        if (pokemon.species != species) runCatching { pokemon.species = species }
        if (slot.nickname.isNotBlank()) runCatching { pokemon.nickname = Text.literal(slot.nickname) }
            .onFailure { log("nickname for ${slot.species}: ${it.message}") }
        val stats = listOf(Stats.HP, Stats.ATTACK, Stats.DEFENCE, Stats.SPECIAL_ATTACK, Stats.SPECIAL_DEFENCE, Stats.SPEED)
        runCatching {
            for (i in 0 until 6) {
                pokemon.setIV(stats[i], slot.ivs[i])
                pokemon.setEV(stats[i], slot.evs[i])
            }
        }.onFailure { log("stats for ${slot.species}: ${it.message}") }
        if (slot.moves.isNotEmpty()) runCatching {
            for (i in 0 until 4) pokemon.moveSet.setMove(i, null)
            slot.moves.take(4).forEachIndexed { i, name ->
                Moves.getByName(name)?.let { pokemon.moveSet.setMove(i, it.create()) }
            }
        }.onFailure { log("moves for ${slot.species}: ${it.message}") }
        if (slot.heldItem.isNotBlank()) runCatching {
            val itemId = Identifier.tryParse(slot.heldItem)
            val item = itemId?.let { Registries.ITEM.get(it) }
            if (item != null) pokemon.swapHeldItem(ItemStack(item), false)
        }.onFailure { log("held item for ${slot.species}: ${it.message}") }
        return pokemon
    }

    fun partyLevels(player: ServerPlayerEntity): List<Int> = runCatching {
        Cobblemon.storage.getParty(player).toGappyList().filterNotNull().map { it.level }
    }.getOrDefault(emptyList())

    fun partyInfo(player: ServerPlayerEntity): List<Pair<String, Int>> = runCatching {
        Cobblemon.storage.getParty(player).toGappyList().filterNotNull().map { it.species.resourceIdentifier.toString() to it.level }
    }.getOrDefault(emptyList())

    fun healParty(player: ServerPlayerEntity) {
        runCatching { Cobblemon.storage.getParty(player).heal() }
    }

    fun isInBattle(player: ServerPlayerEntity): Boolean =
        runCatching { BattleRegistry.getBattleByParticipatingPlayer(player) != null }.getOrDefault(false)

    fun startBattle(player: ServerPlayerEntity, entity: Entity, trainer: TrainerData, team: List<Pokemon>): Boolean {
        val npc = entity as? NPCEntity ?: return false
        val store = NPCPartyStore(npc)
        team.forEach { store.add(it) }
        npc.party = store
        val format = when (trainer.format) {
            "doubles" -> BattleFormat.GEN_9_DOUBLES
            "triples" -> BattleFormat.GEN_9_TRIPLES
            else -> BattleFormat.GEN_9_SINGLES
        }
        return BattleBuilder.pvn(player, npc, null, format, false) is SuccessfulBattleStart
    }

    fun registerBattleEnd(listener: (ServerPlayerEntity, Entity?, Boolean) -> Unit) {
        CobblemonEvents.BATTLE_VICTORY.subscribe(Priority.NORMAL) { event ->
            val npc: Entity? = (event.winners + event.losers).filterIsInstance<NPCBattleActor>().firstOrNull()?.npc
            event.winners.filterIsInstance<PlayerBattleActor>().forEach { a -> a.entity?.let { listener(it, npc, true) } }
            event.losers.filterIsInstance<PlayerBattleActor>().forEach { a -> a.entity?.let { listener(it, npc, false) } }
        }
    }
}
