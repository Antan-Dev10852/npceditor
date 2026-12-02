package antan.npceditor.service

import antan.npceditor.NpcEditorMod
import antan.npceditor.config.ConfigManager
import antan.npceditor.data.NpcData
import antan.npceditor.data.NpcProgress
import antan.npceditor.data.RewardEntry
import antan.npceditor.data.RewardTrigger
import antan.npceditor.data.RewardType
import net.minecraft.item.ItemStack
import net.minecraft.registry.Registries
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.text.Text
import net.minecraft.util.Formatting
import net.minecraft.util.Identifier
import kotlin.random.Random

object RewardService {
    private val cfg get() = ConfigManager.config.interaction
    private val playerName = Regex("[A-Za-z0-9_]{1,16}")

    fun grant(player: ServerPlayerEntity, data: NpcData, trigger: RewardTrigger, firstWin: Boolean, dryRun: Boolean): List<String> =
        grantFrom(player, data, data.interaction.rewards.filter { it.trigger == trigger }, trigger, firstWin, dryRun)

    fun grantPrizes(player: ServerPlayerEntity, organizer: NpcData, dryRun: Boolean): List<String> =
        grantFrom(player, organizer, organizer.tournament.prizes, RewardTrigger.VICTORY, true, dryRun)

    private fun grantFrom(
        player: ServerPlayerEntity,
        data: NpcData,
        candidates: List<RewardEntry>,
        trigger: RewardTrigger,
        firstWin: Boolean,
        dryRun: Boolean
    ): List<String> {
        val progress = NpcProgress.get(player.server)
        val entry = progress.entry(data.id, player.uuid)
        val chosen = mutableListOf<RewardEntry>()
        val pool = mutableListOf<RewardEntry>()
        for (r in candidates) {
            if (r.firstOnly) {
                val eligible = if (trigger == RewardTrigger.VICTORY) firstWin && r.uid !in entry.claimed else r.uid !in entry.claimed
                if (!eligible) continue
            }
            if (r.inPool) {
                pool.add(r)
                continue
            }
            if (Random.nextInt(100) < r.chance) chosen.add(r)
        }
        if (pool.isNotEmpty()) {
            val total = pool.sumOf { it.chance.coerceAtLeast(0) }
            if (total > 0) {
                var roll = Random.nextInt(total)
                for (r in pool) {
                    roll -= r.chance.coerceAtLeast(0)
                    if (roll < 0) {
                        chosen.add(r)
                        break
                    }
                }
            }
        }
        val announced = mutableListOf<String>()
        for (r in chosen) {
            val text = describe(r)
            if (!dryRun) {
                if (!apply(player, data, r)) continue
                if (r.firstOnly) entry.claimed.add(r.uid)
            }
            if (!r.hidden) announced.add(text)
        }
        if (!dryRun) progress.markDirty()
        return announced
    }

    fun describe(r: RewardEntry): String = when (r.type) {
        RewardType.ITEM -> {
            val item = Identifier.tryParse(r.value)?.let { Registries.ITEM.get(it) }
            "${r.count}x " + (item?.name?.string ?: r.value)
        }
        RewardType.BADGE -> "the ${r.value.replace('_', ' ')} badge"
        RewardType.COMMAND -> "a special reward"
    }

    fun announce(player: ServerPlayerEntity, lines: List<String>, dryRun: Boolean) {
        if (lines.isEmpty() || !cfg.announceRewards) return
        val prefix = if (dryRun) "Test mode, would receive: " else "You received: "
        player.sendMessage(Text.literal(prefix + lines.joinToString(", ")).formatted(Formatting.GOLD), false)
        if (!dryRun) InteractionFeel.playSound(player.serverWorld, player.blockPos, ConfigManager.config.advanced.rewardSound, 0.5f, 1.2f)
    }

    private fun apply(player: ServerPlayerEntity, data: NpcData, r: RewardEntry): Boolean {
        when (r.type) {
            RewardType.ITEM -> {
                val item = Identifier.tryParse(r.value)?.let { Registries.ITEM.get(it) } ?: return false
                var left = r.count
                val max = item.maxCount.coerceAtLeast(1)
                while (left > 0) {
                    val n = left.coerceAtMost(max)
                    left -= n
                    val stack = ItemStack(item, n)
                    player.giveItemStack(stack)
                    if (!stack.isEmpty && r.dropExcess) player.dropItem(stack, false)
                }
            }
            RewardType.BADGE -> {
                val progress = NpcProgress.get(player.server)
                progress.badgesOf(player.uuid).add(r.value)
                progress.markDirty()
            }
            RewardType.COMMAND -> {
                if (!cfg.allowCommandRewards) return false
                if (InteractionValidator.isCommandAllowed(r.value) != null) return false
                val name = player.gameProfile.name
                if (!playerName.matches(name)) return false
                val command = r.value.trim().removePrefix("/").replace("{player}", name)
                    .replace("{npc}", data.id).replace("{amount}", r.count.toString())
                val server = player.server
                val source = server.commandSource.withSilent().withLevel(cfg.commandPermissionLevel.coerceIn(0, 4))
                runCatching { server.commandManager.executeWithPrefix(source, command) }
                    .onFailure { NpcEditorMod.LOGGER.warn("Reward command failed for ${data.id}: ${it.message}") }
            }
        }
        return true
    }
}
