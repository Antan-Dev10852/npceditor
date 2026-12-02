package antan.npceditor.service

import antan.npceditor.config.ConfigManager
import antan.npceditor.data.NpcData
import antan.npceditor.data.RewardType
import antan.npceditor.permission.PermissionLevel

object AdvancedValidator {
    private val cfg get() = ConfigManager.config.advanced
    private val slug = Regex("[a-z0-9_\\-]*")
    private val idPattern = Regex("[a-z0-9_\\-]+")

    fun sanitize(d: NpcData, level: PermissionLevel, existing: NpcData?): String? {
        val c = cfg
        d.group = d.group.trim().lowercase()
        if (d.group.length > c.maxGroupNameLength || !slug.matches(d.group)) {
            return "Group names use a-z, 0-9, _ or - (max ${c.maxGroupNameLength} characters)."
        }
        if (d.waypoints.size > c.maxWaypoints) return "At most ${c.maxWaypoints} waypoints."
        for (w in d.waypoints) {
            if (!w.x.isFinite() || !w.y.isFinite() || !w.z.isFinite()) return "Invalid waypoint position."
            w.x = w.x.coerceIn(-29_999_000.0, 29_999_000.0)
            w.z = w.z.coerceIn(-29_999_000.0, 29_999_000.0)
            w.y = w.y.coerceIn(-2048.0, 4096.0)
        }
        d.pathPauseSeconds = d.pathPauseSeconds.coerceIn(0, c.maxPathPauseSeconds)
        d.wanderRadius = d.wanderRadius.coerceIn(1, c.maxWanderRadius)
        val s = d.schedule
        s.fromTick = s.fromTick.coerceIn(0, 23999)
        s.toTick = s.toTick.coerceIn(0, 23999)
        s.busyMessage = TrainerValidator.cleanDialogue(s.busyMessage)
        if (s.slots.size > c.maxScheduleSlots) return "At most ${c.maxScheduleSlots} schedule positions."
        for (slot in s.slots) {
            slot.fromTick = slot.fromTick.coerceIn(0, 23999)
            if (!slot.x.isFinite() || !slot.y.isFinite() || !slot.z.isFinite()) return "Invalid schedule position."
            slot.y = slot.y.coerceIn(-2048.0, 4096.0)
        }
        s.slots.sortBy { it.fromTick }
        val skin = d.skin
        if (skin.enabled) {
            if (!ConfigManager.config.skin.enabled) return "Player skins are disabled on this server."
            if (skin.png.isEmpty()) return "Fetch or import a skin first."
            val normalized = SkinService.normalize(skin.png) ?: return "The skin must be a valid 64x64 or 64x32 PNG."
            skin.png = normalized
            skin.reference = skin.reference.take(128)
            if (skin.source !in setOf("player", "skindex", "url", "")) skin.source = ""
        } else {
            skin.png = ByteArray(0)
            skin.reference = ""
            skin.source = ""
        }
        val t = d.tournament
        t.title = t.title.replace("§", "").trim().take(40).ifBlank { "Tournament" }
        if (t.opponents.size > c.maxTournamentOpponents) return "At most ${c.maxTournamentOpponents} tournament opponents."
        t.opponents = t.opponents.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toMutableList()
        for (o in t.opponents) {
            if (!idPattern.matches(o)) return "Invalid tournament opponent id '$o'."
            if (o == d.id) return "An NPC cannot be its own tournament opponent."
        }
        InteractionValidator.sanitizeRequirements(t.entryRequirements, "Tournament entry")?.let { return it }
        val known = existing?.tournament?.prizes?.filter { it.type == RewardType.COMMAND }?.map { it.value }?.toSet() ?: emptySet()
        InteractionValidator.sanitizeRewards(t.prizes, level, known, "Prize")?.let { return it }
        return null
    }
}
