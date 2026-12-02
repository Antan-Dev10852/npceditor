package antan.npceditor.service

import antan.npceditor.cobblemon.TrainerBridge
import antan.npceditor.data.NpcData
import antan.npceditor.data.NpcProgress
import antan.npceditor.data.Requirement
import antan.npceditor.data.RequirementType
import antan.npceditor.permission.NpcPermissions
import net.minecraft.registry.Registries
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.util.Identifier

object RequirementService {
    private fun passes(player: ServerPlayerEntity, r: Requirement, npc: NpcData): Boolean {
        val server = player.server
        val progress = NpcProgress.get(server)
        return when (r.type) {
            RequirementType.ADVANCEMENT -> {
                val id = Identifier.tryParse(r.value)
                val entry = id?.let { server.advancementLoader.get(it) }
                entry != null && player.advancementTracker.getProgress(entry).isDone
            }
            RequirementType.ITEM_INVENTORY -> {
                val item = Identifier.tryParse(r.value)?.let { Registries.ITEM.get(it) }
                item != null && player.inventory.count(item) >= r.count
            }
            RequirementType.ITEM_HELD -> {
                val id = Identifier.tryParse(r.value)
                id != null && (Registries.ITEM.getId(player.mainHandStack.item) == id || Registries.ITEM.getId(player.offHandStack.item) == id)
            }
            RequirementType.PARTY_SPECIES -> {
                val wanted = if (r.value.contains(':')) r.value else "cobblemon:${r.value}"
                TrainerBridge.partyInfo(player).any { it.first == wanted }
            }
            RequirementType.PARTY_LEVEL -> (TrainerBridge.partyInfo(player).maxOfOrNull { it.second } ?: 0) >= r.count
            RequirementType.PARTY_SIZE -> TrainerBridge.partyInfo(player).size >= r.count
            RequirementType.TRAINER_DEFEATED -> (progress.peek(r.value, player.uuid)?.wins ?: 0) >= r.count
            RequirementType.SELF_WINS -> (progress.peek(npc.id, player.uuid)?.wins ?: 0) >= r.count
            RequirementType.SELF_INTERACTIONS -> (progress.peek(npc.id, player.uuid)?.interactions ?: 0) >= r.count
            RequirementType.BADGE -> r.value in progress.badgesOf(player.uuid)
            RequirementType.BADGE_COUNT -> progress.badgesOf(player.uuid).size >= r.count
            RequirementType.PERMISSION -> NpcPermissions.hasNode(player, r.value)
        }
    }

    fun met(player: ServerPlayerEntity, r: Requirement, npc: NpcData): Boolean =
        passes(player, r, npc) != r.negate

    fun allMet(player: ServerPlayerEntity, list: List<Requirement>, npc: NpcData): Boolean =
        list.all { met(player, it, npc) }

    fun unmet(player: ServerPlayerEntity, list: List<Requirement>, npc: NpcData): List<Requirement> =
        list.filter { !met(player, it, npc) }
}
