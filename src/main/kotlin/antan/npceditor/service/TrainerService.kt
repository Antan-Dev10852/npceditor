package antan.npceditor.service

import antan.npceditor.NpcEditorMod
import antan.npceditor.cobblemon.TrainerBridge
import antan.npceditor.config.ConfigManager
import antan.npceditor.data.LevelMode
import antan.npceditor.data.NpcData
import antan.npceditor.data.NpcProgress
import antan.npceditor.data.RematchMode
import antan.npceditor.data.RewardTrigger
import antan.npceditor.item.NpcEditorWandItem
import net.fabricmc.fabric.api.event.player.UseEntityCallback
import net.minecraft.entity.Entity
import net.minecraft.server.MinecraftServer
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.text.Text
import net.minecraft.util.ActionResult
import net.minecraft.util.Formatting
import net.minecraft.util.Hand
import java.util.UUID

object TrainerService {
    private class Active(val npcId: String, val test: Boolean, val startedAt: Long, val stage: antan.npceditor.data.TeamStage?)

    private val active = HashMap<UUID, Active>()
    private val pending = HashSet<UUID>()
    private val cfg get() = ConfigManager.config.trainer

    fun register() {
        UseEntityCallback.EVENT.register { player, world, hand, entity, _ ->
            if (world.isClient || hand != Hand.MAIN_HAND || player !is ServerPlayerEntity || player.isSpectator) {
                return@register ActionResult.PASS
            }
            if (player.getStackInHand(hand).item is NpcEditorWandItem) return@register ActionResult.PASS
            val id = NpcService.idOf(entity) ?: return@register ActionResult.PASS
            val data = NpcService.storage(player.server).npcs[id] ?: return@register ActionResult.PASS
            if ((!data.trainer.enabled && !data.interaction.enabled && !data.tournament.enabled) || data.disabled) return@register ActionResult.PASS
            if (InteractionFeel.debounced(player)) return@register ActionResult.SUCCESS
            Safe.run("npc interact") { interact(player, entity, data, false) }
            ActionResult.SUCCESS
        }
        runCatching { TrainerBridge.registerBattleEnd { player, npc, won -> onBattleEnd(player, npc, won) } }
            .onFailure { NpcEditorMod.LOGGER.error("Could not hook Cobblemon battle events", it) }
    }

    fun forget(player: ServerPlayerEntity) {
        DialogueService.forget(player)
        InteractionFeel.forget(player)
        active.remove(player.uuid)
        pending.remove(player.uuid)
    }

    fun tick(server: MinecraftServer) {
        if (server.ticks % 200 != 0 || active.isEmpty()) return
        val limit = cfg.activeBattleTimeoutSeconds * 1000L
        val now = System.currentTimeMillis()
        active.entries.removeIf { now - it.value.startedAt > limit }
    }

    fun lines(text: String): List<String> = text.split('|').map { it.trim() }.filter { it.isNotEmpty() }

    private fun duration(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }

    fun format(text: String, player: ServerPlayerEntity, data: NpcData, extra: Map<String, String> = emptyMap()): String {
        val progress = NpcProgress.get(player.server).peek(data.id, player.uuid)
        var out = text
            .replace("{player}", player.gameProfile.name)
            .replace("{npc}", data.displayName)
            .replace("{wins}", (progress?.wins ?: 0).toString())
            .replace("{losses}", (progress?.losses ?: 0).toString())
            .replace("{pokemon_count}", TrainerBridge.partyLevels(player).size.toString())
        for ((k, v) in extra) out = out.replace("{$k}", v)
        return out
    }

    fun sendLines(player: ServerPlayerEntity, data: NpcData, text: String, extra: Map<String, String> = emptyMap(), startDelay: Int = 0): Int {
        val server = player.server
        var delay = startDelay
        for (line in lines(text)) {
            val rendered = format(line, player, data, extra)
            Scheduler.after(server, delay) {
                if (!player.isRemoved) {
                    val msg = Text.literal("[").append(NpcApplier.buildName(data)).append(Text.literal("] ").formatted(Formatting.WHITE))
                        .append(Text.literal(rendered).formatted(Formatting.WHITE))
                    player.sendMessage(msg, false)
                }
            }
            delay += cfg.dialogueLineDelayTicks
        }
        return delay
    }

    fun activeStage(t: antan.npceditor.data.TrainerData, entry: NpcProgress.Entry?): antan.npceditor.data.TeamStage? {
        val count = if (t.rivalMode) (entry?.wins ?: 0) + (entry?.losses ?: 0) else entry?.wins ?: 0
        return t.stages.lastOrNull { count >= it.minWins }
    }

    fun interact(player: ServerPlayerEntity, entity: Entity, data: NpcData, test: Boolean) {
        InteractionFeel.onInteract(player, entity, data)
        if (!test && ScheduleService.blocked(player.serverWorld, data)) {
            sendLines(player, data, data.schedule.busyMessage.ifBlank { "I am not available right now." })
            return
        }
        if (data.tournament.enabled) {
            TournamentService.interact(player, entity, data)
            return
        }
        if (DialogueService.start(player, entity, data, test)) return
        if (data.trainer.enabled) startBattleFlow(player, entity, data, test)
    }

    fun startBattleFlow(player: ServerPlayerEntity, entity: Entity, data: NpcData, test: Boolean) {
        val server = player.server
        val t = data.trainer
        if (pending.contains(player.uuid)) return
        if (TrainerBridge.isInBattle(player)) {
            player.sendMessage(Text.literal("You are already in a battle.").formatted(Formatting.RED), true)
            return
        }
        if (!test) {
            val blocked = TournamentService.gate(player, data)
            if (blocked != null) {
                sendLines(player, data, blocked)
                return
            }
        }
        val unmet = RequirementService.unmet(player, t.requirements, data)
        if (unmet.isNotEmpty()) {
            if (!test) {
                sendLines(player, data, t.lockedMessage.ifBlank { "You are not ready for this battle yet." })
                for (r in unmet) player.sendMessage(Text.literal(" - " + r.describe()).formatted(Formatting.GRAY), false)
                return
            }
            player.sendMessage(Text.literal("Test mode ignores unmet requirements:").formatted(Formatting.YELLOW), false)
            for (r in unmet) player.sendMessage(Text.literal(" - " + r.describe()).formatted(Formatting.GRAY), false)
        }
        if (!test) {
            val e = NpcProgress.get(server).peek(data.id, player.uuid)
            val now = System.currentTimeMillis()
            if (t.rematchMode == RematchMode.ONCE && (e?.wins ?: 0) > 0) {
                sendLines(player, data, t.completedMessage.ifBlank { "We have already battled." })
                return
            }
            val period = when (t.rematchMode) {
                RematchMode.DAILY -> 86_400_000L
                RematchMode.WEEKLY -> 604_800_000L
                else -> 0L
            }
            if (period > 0 && e != null && e.lastWin > 0L && now - e.lastWin < period) {
                val remaining = (e.lastWin + period - now) / 1000
                sendLines(player, data, t.cooldownMessage.ifBlank { "Come back in {time}." }, mapOf("time" to duration(remaining)))
                return
            }
            if (t.cooldownSeconds > 0) {
                val last = e?.lastBattle ?: 0L
                val remaining = (last + t.cooldownSeconds * 1000L - now) / 1000
                if (last > 0L && remaining > 0) {
                    sendLines(player, data, t.cooldownMessage.ifBlank { "Come back in {time}." }, mapOf("time" to duration(remaining)))
                    return
                }
            }
        }
        pending.add(player.uuid)
        val stage = activeStage(t, NpcProgress.get(server).peek(data.id, player.uuid))
        val wantedClass = stage?.npcClass?.ifBlank { data.npcClass } ?: data.npcClass
        val shownClass = runCatching { antan.npceditor.cobblemon.CobblemonBridge.currentClass(entity) }.getOrNull()
        if (shownClass != null && shownClass != wantedClass) {
            val look = data.copy()
            look.npcClass = wantedClass
            runCatching { antan.npceditor.cobblemon.CobblemonBridge.applyAppearance(entity, look) }
            entity.customName = NpcApplier.buildName(data)
        }
        val greeting = stage?.greeting?.ifBlank { t.greeting } ?: t.greeting
        val delay = sendLines(player, data, greeting + (if (greeting.isNotBlank() && t.battleIntro.isNotBlank()) " | " else "") + t.battleIntro)
        val npcUuid = entity.uuid
        Scheduler.after(server, delay + cfg.battleStartDelayTicks) {
            pending.remove(player.uuid)
            begin(player, npcUuid, data.id, test)
        }
    }

    private fun levelFor(t: antan.npceditor.data.TrainerData, base: Int, partyLevels: List<Int>, wins: Int): Int {
        val bonus = t.levelPerWin * wins
        val raw = when (t.levelMode) {
            LevelMode.FIXED -> base + bonus
            LevelMode.SCALE_MAX -> (partyLevels.maxOrNull() ?: base) + t.levelOffset + bonus
            LevelMode.SCALE_AVERAGE -> (if (partyLevels.isEmpty()) base else partyLevels.average().toInt()) + t.levelOffset + bonus
        }
        if (t.levelMode == LevelMode.FIXED) return raw.coerceIn(1, cfg.maxLevel)
        return raw.coerceIn(t.minLevel, t.maxLevel).coerceIn(1, cfg.maxLevel)
    }

    private fun begin(player: ServerPlayerEntity, npcUuid: UUID, npcId: String, test: Boolean) {
        if (player.isRemoved) return
        val server = player.server
        val data = NpcService.storage(server).npcs[npcId] ?: return
        val entity = player.serverWorld.getEntity(npcUuid)
        if (entity == null || entity.isRemoved || !data.trainer.enabled) {
            player.sendMessage(Text.literal("The trainer is no longer available.").formatted(Formatting.RED), true)
            return
        }
        if (TrainerBridge.isInBattle(player)) return
        val t = data.trainer
        val levels = TrainerBridge.partyLevels(player)
        val entryProgress = NpcProgress.get(server).peek(npcId, player.uuid)
        val wins = entryProgress?.wins ?: 0
        val stage = activeStage(t, entryProgress)
        val baseTeam: List<antan.npceditor.data.PokemonSlot> = stage?.team?.takeIf { it.isNotEmpty() } ?: t.team
        val source = if (t.matchPartySize && levels.isNotEmpty()) baseTeam.take(levels.size.coerceIn(1, baseTeam.size)) else baseTeam
        val team = source.mapNotNull { slot ->
            TrainerBridge.buildPokemon(slot, levelFor(t, slot.level, levels, wins)) { NpcService.log("[${data.id}] $it") }
        }
        if (team.isEmpty()) {
            player.sendMessage(Text.literal("This trainer has no valid Pokémon.").formatted(Formatting.RED), true)
            NpcService.log("Trainer ${data.id} has no buildable Pokémon")
            return
        }
        if (t.healPlayerBefore) TrainerBridge.healParty(player)
        val started = runCatching { TrainerBridge.startBattle(player, entity, t, team) }.getOrElse {
            NpcEditorMod.LOGGER.error("Battle start failed", it)
            false
        }
        if (!started) {
            player.sendMessage(Text.literal("The battle could not be started.").formatted(Formatting.RED), true)
            return
        }
        active[player.uuid] = Active(npcId, test, System.currentTimeMillis(), stage)
    }

    private fun onBattleEnd(player: ServerPlayerEntity, npc: Entity?, won: Boolean) {
        val act = active.remove(player.uuid) ?: return
        val server = player.server
        val data = NpcService.storage(server).npcs[act.npcId] ?: return
        val t = data.trainer
        if (!act.test) {
            val progress = NpcProgress.get(server)
            val e = progress.entry(data.id, player.uuid)
            if (won) e.wins++ else e.losses++
            e.lastBattle = System.currentTimeMillis()
            if (won) e.lastWin = e.lastBattle
            progress.markDirty()
        }
        if (t.healPlayerAfter) TrainerBridge.healParty(player)
        if (!act.test) TournamentService.onResult(player, data, won)
        val winLines = act.stage?.playerWins?.ifBlank { t.playerWins } ?: t.playerWins
        val loseLines = act.stage?.playerLoses?.ifBlank { t.playerLoses } ?: t.playerLoses
        val textDelay = sendLines(player, data, if (won) winLines else loseLines, startDelay = 10)
        if (won) {
            val firstWin = (NpcProgress.get(server).peek(data.id, player.uuid)?.wins ?: 0) == 1 && !act.test
            Scheduler.after(server, textDelay + 5) {
                if (!player.isRemoved) {
                    val given = RewardService.grant(player, data, RewardTrigger.VICTORY, firstWin, act.test)
                    RewardService.announce(player, given, act.test)
                }
            }
        }
        if (act.test) {
            player.sendMessage(Text.literal("Test battle finished. No progress or rewards were recorded.").formatted(Formatting.GRAY), false)
        }
    }

    fun startTest(player: ServerPlayerEntity, id: String): String? {
        if (!cfg.allowTestBattles) return "Test battles are disabled on this server."
        val server = player.server
        val data = NpcService.storage(server).npcs[id] ?: return "Unknown NPC."
        if (!data.trainer.enabled && !data.interaction.enabled) return "Enable trainer functionality or a conversation, then save first."
        val entity = NpcService.findEntity(server, data) ?: return "Spawn the NPC first, then test it."
        if (entity.world != player.world) return "You must be in the same dimension as the NPC."
        interact(player, entity, data, true)
        return null
    }
}