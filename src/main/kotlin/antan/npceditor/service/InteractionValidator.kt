package antan.npceditor.service

import antan.npceditor.config.ConfigManager
import antan.npceditor.data.NpcData
import antan.npceditor.data.Requirement
import antan.npceditor.data.RequirementType
import antan.npceditor.data.RewardEntry
import antan.npceditor.data.RewardType
import antan.npceditor.permission.PermissionLevel
import net.minecraft.registry.Registries
import net.minecraft.util.Identifier
import java.util.UUID

object InteractionValidator {
    private val cfg get() = ConfigManager.config.interaction
    private val simpleId = Regex("[a-z0-9_\\-]+")
    private val nodeId = Regex("[a-z0-9_\\-]+")
    private val nodeIdLimit get() = cfg.maxNodeIdLength

    fun sanitizeRequirements(list: MutableList<Requirement>, where: String): String? {
        if (list.size > cfg.maxRequirements) return "$where: at most ${cfg.maxRequirements} requirements."
        for (r in list) {
            r.value = r.value.trim().lowercase()
            r.count = r.count.coerceIn(1, 1_000_000)
            if (r.type.usesValue && r.value.isEmpty()) return "$where: '${r.type.label}' needs a value."
            when (r.type) {
                RequirementType.ADVANCEMENT -> if (Identifier.tryParse(r.value) == null) return "$where: invalid advancement id '${r.value}'."
                RequirementType.ITEM_INVENTORY, RequirementType.ITEM_HELD -> {
                    val id = Identifier.tryParse(r.value)
                    if (id == null || !Registries.ITEM.containsId(id)) return "$where: unknown item '${r.value}'."
                }
                RequirementType.PARTY_SPECIES -> if (Identifier.tryParse(if (r.value.contains(':')) r.value else "cobblemon:${r.value}") == null) return "$where: invalid species '${r.value}'."
                RequirementType.TRAINER_DEFEATED, RequirementType.BADGE -> if (!simpleId.matches(r.value)) return "$where: '${r.value}' may only use a-z, 0-9, _ and -."
                RequirementType.PERMISSION -> if (r.value.length > 64 || r.value.any { it.isWhitespace() }) return "$where: invalid permission node."
                else -> Unit
            }
        }
        return null
    }

    fun isCommandAllowed(command: String): String? {
        val c = cfg
        val text = command.trim().removePrefix("/")
        if (text.isEmpty()) return "Command rewards cannot be empty."
        if (text.length > c.maxCommandLength) return "Command rewards are limited to ${c.maxCommandLength} characters."
        if (text.any { it == '\n' || it == '\r' || it == '§' || it == ';' }) return "Command contains forbidden characters."
        val tokens = text.lowercase().split(Regex("\\s+"))
        val head = tokens.first().substringAfter(':')
        if (c.commandWhitelist.isNotEmpty() && head !in c.commandWhitelist.map { it.lowercase() }) {
            return "The command '$head' is not on the server's command reward whitelist."
        }
        val black = c.commandBlacklist.map { it.lowercase() }.toSet()
        for (t in tokens) {
            if (t.substringAfter(':') in black) return "The word '$t' is blocked in command rewards."
        }
        return null
    }

    fun sanitize(d: NpcData, level: PermissionLevel, existing: NpcData?): String? {
        val c = cfg
        val i = d.interaction
        sanitizeRequirements(d.trainer.requirements, "Battle requirements")?.let { return it }
        if (i.nodes.size > c.maxDialogueNodes) return "At most ${c.maxDialogueNodes} dialogue nodes."
        val ids = HashSet<String>()
        for (n in i.nodes) {
            n.id = n.id.trim().lowercase()
            if (n.id.isEmpty() || n.id.length > nodeIdLimit || !nodeId.matches(n.id)) return "Dialogue node ids must be 1-$nodeIdLimit characters of a-z, 0-9, _ or -."
            if (!ids.add(n.id)) return "Duplicate dialogue node '${n.id}'."
        }
        for (n in i.nodes) {
            n.lines = TrainerValidator.cleanDialogue(n.lines)
            sanitizeRequirements(n.requirements, "Node '${n.id}'")?.let { return it }
            if (n.choices.size > c.maxChoices) return "Node '${n.id}' has too many choices (max ${c.maxChoices})."
            for (ch in n.choices) {
                ch.text = ch.text.replace("§", "").trim().take(c.maxChoiceLength)
                if (ch.text.isEmpty()) return "Node '${n.id}' has a choice without text."
                ch.next = ch.next.trim().lowercase()
                if (ch.next.isNotEmpty() && ch.next !in ids) return "Node '${n.id}': a choice leads to unknown node '${ch.next}'."
            }
        }
        val knownCommands = existing?.interaction?.rewards?.filter { it.type == RewardType.COMMAND }?.map { it.value }?.toSet() ?: emptySet()
        sanitizeRewards(i.rewards, level, knownCommands, "Reward")?.let { return it }
        return AdvancedValidator.sanitize(d, level, existing)
    }

    fun sanitizeRewards(rewards: MutableList<RewardEntry>, level: PermissionLevel, knownCommands: Set<String>, label: String): String? {
        val c = cfg
        if (rewards.size > c.maxRewards) return "At most ${c.maxRewards} rewards."
        for ((index, r) in rewards.withIndex()) {
            val n = "$label ${index + 1}"
            if (r.uid.isBlank() || r.uid.length > 16) r.uid = UUID.randomUUID().toString().substring(0, 8)
            r.value = r.value.trim()
            r.chance = r.chance.coerceIn(0, 100)
            r.count = r.count.coerceIn(1, c.maxRewardCount)
            when (r.type) {
                RewardType.ITEM -> {
                    r.value = r.value.lowercase()
                    val id = Identifier.tryParse(r.value)
                    if (id == null || !Registries.ITEM.containsId(id)) return "$n: unknown item '${r.value}'."
                }
                RewardType.BADGE -> {
                    r.value = r.value.lowercase()
                    if (!simpleId.matches(r.value)) return "$n: badge ids may only use a-z, 0-9, _ and -."
                }
                RewardType.COMMAND -> {
                    if (!c.allowCommandRewards) return "$n: command rewards are disabled on this server."
                    if (r.value !in knownCommands && level != PermissionLevel.ADMIN) return "$n: only administrators can add or change command rewards."
                    isCommandAllowed(r.value)?.let { return "$n: $it" }
                }
            }
        }
        return null
    }
}