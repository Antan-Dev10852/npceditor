package antan.npceditor.service

import antan.npceditor.config.ConfigManager
import antan.npceditor.data.ChoiceAction
import antan.npceditor.data.DialogueChoice
import antan.npceditor.data.DialogueNode
import antan.npceditor.data.NpcData
import antan.npceditor.data.NpcProgress
import antan.npceditor.data.RewardTrigger
import net.minecraft.entity.Entity
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.text.ClickEvent
import net.minecraft.text.HoverEvent
import net.minecraft.text.Style
import net.minecraft.text.Text
import net.minecraft.util.Formatting
import java.util.UUID
import kotlin.random.Random

object DialogueService {
    private class Session(
        val npcId: String,
        val npcUuid: UUID,
        val token: Int,
        val expires: Long,
        val choices: List<DialogueChoice>,
        val test: Boolean,
        val actions: List<() -> Unit>? = null
    )

    private val sessions = HashMap<UUID, Session>()
    private val cfg get() = ConfigManager.config.interaction

    fun forget(player: ServerPlayerEntity) {
        sessions.remove(player.uuid)
    }

    fun start(player: ServerPlayerEntity, entity: Entity, data: NpcData, test: Boolean): Boolean {
        val i = data.interaction
        if (!i.enabled || i.nodes.isEmpty()) return false
        if (!test) {
            val progress = NpcProgress.get(player.server)
            progress.entry(data.id, player.uuid).interactions++
            progress.markDirty()
        }
        val node = entryNode(player, data) ?: return false
        show(player, entity, data, node, test)
        return true
    }

    private fun entryNode(player: ServerPlayerEntity, data: NpcData): DialogueNode? {
        val nodes = data.interaction.nodes
        for (n in nodes) {
            if (n.entry && RequirementService.allMet(player, n.requirements, data)) return n
        }
        return nodes.firstOrNull { it.id == "start" } ?: nodes.firstOrNull()
    }

    private fun show(player: ServerPlayerEntity, entity: Entity, data: NpcData, node: DialogueNode, test: Boolean) {
        sessions.remove(player.uuid)
        val delay = TrainerService.sendLines(player, data, node.lines)
        if (node.choices.isEmpty()) return
        val choices = node.choices.toList()
        Scheduler.after(player.server, delay) {
            if (player.isRemoved) return@after
            val token = Random.nextInt()
            sessions[player.uuid] = Session(
                data.id, entity.uuid, token, System.currentTimeMillis() + cfg.sessionTimeoutSeconds * 1000L, choices, test
            )
            for ((index, choice) in choices.withIndex()) {
                val style = Style.EMPTY
                    .withColor(Formatting.AQUA)
                    .withClickEvent(ClickEvent(ClickEvent.Action.RUN_COMMAND, "/npcdialogue $token $index"))
                    .withHoverEvent(HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Click to choose")))
                val line = Text.literal("  ▶ ").formatted(Formatting.GRAY)
                    .append(Text.literal("[" + TrainerService.format(choice.text, player, data) + "]").setStyle(style))
                player.sendMessage(line, false)
            }
        }
    }

    fun offerActions(player: ServerPlayerEntity, entity: Entity, data: NpcData, text: String, options: List<Pair<String, () -> Unit>>) {
        sessions.remove(player.uuid)
        val delay = TrainerService.sendLines(player, data, text)
        Scheduler.after(player.server, delay) {
            if (player.isRemoved) return@after
            val token = Random.nextInt()
            sessions[player.uuid] = Session(
                data.id, entity.uuid, token, System.currentTimeMillis() + cfg.sessionTimeoutSeconds * 1000L,
                emptyList(), false, options.map { it.second }
            )
            for ((index, option) in options.withIndex()) {
                val style = Style.EMPTY
                    .withColor(Formatting.AQUA)
                    .withClickEvent(ClickEvent(ClickEvent.Action.RUN_COMMAND, "/npcdialogue $token $index"))
                    .withHoverEvent(HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Click to choose")))
                player.sendMessage(Text.literal("  ▶ ").formatted(Formatting.GRAY).append(Text.literal("[" + option.first + "]").setStyle(style)), false)
            }
        }
    }

    fun choose(player: ServerPlayerEntity, token: Int, index: Int) {
        val session = sessions[player.uuid]
        if (session == null || session.token != token || System.currentTimeMillis() > session.expires) {
            sessions.remove(player.uuid)
            player.sendMessage(Text.literal("That conversation has ended.").formatted(Formatting.GRAY), true)
            return
        }
        val actions = session.actions
        if (actions != null) {
            sessions.remove(player.uuid)
            val npc = player.serverWorld.getEntity(session.npcUuid)
            if (npc == null || npc.isRemoved || npc.squaredDistanceTo(player) > cfg.dialogueRange * cfg.dialogueRange) {
                player.sendMessage(Text.literal("You are too far away to continue.").formatted(Formatting.GRAY), true)
                return
            }
            actions.getOrNull(index)?.invoke()
            return
        }
        val choice = session.choices.getOrNull(index) ?: return
        sessions.remove(player.uuid)
        val server = player.server
        val data = NpcService.storage(server).npcs[session.npcId] ?: return
        val entity = player.serverWorld.getEntity(session.npcUuid)
        if (entity == null || entity.isRemoved || entity.squaredDistanceTo(player) > cfg.dialogueRange * cfg.dialogueRange) {
            player.sendMessage(Text.literal("You are too far away to continue.").formatted(Formatting.GRAY), true)
            return
        }
        player.sendMessage(Text.literal("> " + TrainerService.format(choice.text, player, data)).formatted(Formatting.GRAY), false)
        when (choice.action) {
            ChoiceAction.CLOSE -> return
            ChoiceAction.BATTLE -> {
                if (data.trainer.enabled) TrainerService.startBattleFlow(player, entity, data, session.test)
                return
            }
            ChoiceAction.REWARD -> {
                val given = RewardService.grant(player, data, RewardTrigger.INTERACTION, false, session.test)
                RewardService.announce(player, given, session.test)
            }
            ChoiceAction.NONE -> Unit
        }
        if (choice.next.isNotBlank()) {
            val next = data.interaction.nodes.firstOrNull { it.id == choice.next } ?: return
            show(player, entity, data, next, session.test)
        }
    }
}
