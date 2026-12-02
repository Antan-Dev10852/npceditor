package antan.npceditor.service

import antan.npceditor.data.NpcData
import antan.npceditor.data.NpcProgress
import net.minecraft.entity.Entity
import net.minecraft.server.MinecraftServer
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.text.Text
import net.minecraft.util.Formatting

object TournamentService {
    private fun organizerFor(server: MinecraftServer, npcId: String): NpcData? =
        NpcService.storage(server).npcs.values.firstOrNull { it.tournament.enabled && npcId in it.tournament.opponents }

    private fun nameOf(server: MinecraftServer, id: String): String =
        NpcService.storage(server).npcs[id]?.displayName ?: id

    fun gate(player: ServerPlayerEntity, data: NpcData): String? {
        val server = player.server
        val organizer = organizerFor(server, data.id) ?: return null
        val st = NpcProgress.get(server).tour(organizer.id, player.uuid)
        if (!st.registered) return "You are not registered for the ${organizer.tournament.title}."
        val expected = organizer.tournament.opponents.getOrNull(st.round)
        if (expected != data.id) return "That is not your next opponent. Ask the organizer."
        return null
    }

    fun onResult(player: ServerPlayerEntity, data: NpcData, won: Boolean) {
        val server = player.server
        val organizer = organizerFor(server, data.id) ?: return
        val progress = NpcProgress.get(server)
        val st = progress.tour(organizer.id, player.uuid)
        val t = organizer.tournament
        if (!st.registered || t.opponents.getOrNull(st.round) != data.id) return
        if (won) {
            st.round++
            if (st.round >= t.opponents.size) {
                st.victories++
                st.registered = false
                st.round = 0
                player.sendMessage(Text.literal("You won the ${t.title}!").formatted(Formatting.GOLD), false)
                val given = RewardService.grantPrizes(player, organizer, false)
                RewardService.announce(player, given, false)
            } else {
                player.sendMessage(
                    Text.literal("Round cleared! Next opponent: ${nameOf(server, t.opponents[st.round])}.").formatted(Formatting.GREEN),
                    false
                )
            }
        } else if (t.eliminateOnLoss) {
            st.registered = false
            st.round = 0
            player.sendMessage(Text.literal("You were eliminated from the ${t.title}.").formatted(Formatting.RED), false)
        }
        progress.markDirty()
    }

    fun interact(player: ServerPlayerEntity, entity: Entity, data: NpcData) {
        val server = player.server
        val progress = NpcProgress.get(server)
        val t = data.tournament
        val st = progress.tour(data.id, player.uuid)
        val rounds = t.opponents.size
        val text = if (st.registered && st.round < rounds) {
            "${t.title}: round ${st.round + 1} of $rounds. Your next opponent is ${nameOf(server, t.opponents[st.round])}. | Tournament wins: ${st.victories}."
        } else {
            "Welcome to the ${t.title}! $rounds rounds await. | Tournament wins: ${st.victories}."
        }
        val leave: Pair<String, () -> Unit> = "Leave" to {}
        val options: List<Pair<String, () -> Unit>> = if (st.registered) {
            listOf("Withdraw" to {
                st.registered = false
                st.round = 0
                progress.markDirty()
                player.sendMessage(Text.literal("You withdrew from the ${t.title}.").formatted(Formatting.GRAY), false)
            }, leave)
        } else {
            listOf("Register" to { register(player, data) }, leave)
        }
        DialogueService.offerActions(player, entity, data, text, options)
    }

    private fun register(player: ServerPlayerEntity, organizer: NpcData) {
        val t = organizer.tournament
        if (t.opponents.isEmpty()) {
            player.sendMessage(Text.literal("This tournament has no opponents yet.").formatted(Formatting.RED), false)
            return
        }
        val unmet = RequirementService.unmet(player, t.entryRequirements, organizer)
        if (unmet.isNotEmpty()) {
            player.sendMessage(Text.literal("You cannot enter yet:").formatted(Formatting.RED), false)
            for (r in unmet) player.sendMessage(Text.literal(" - " + r.describe()).formatted(Formatting.GRAY), false)
            return
        }
        val progress = NpcProgress.get(player.server)
        val st = progress.tour(organizer.id, player.uuid)
        st.registered = true
        st.round = 0
        progress.markDirty()
        player.sendMessage(
            Text.literal("Registered! First opponent: ${nameOf(player.server, t.opponents[0])}.").formatted(Formatting.GREEN),
            false
        )
    }
}
