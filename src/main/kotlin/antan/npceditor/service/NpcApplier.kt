package antan.npceditor.service

import antan.npceditor.cobblemon.CobblemonBridge
import antan.npceditor.data.MovementType
import antan.npceditor.data.NpcData
import net.minecraft.entity.Entity
import net.minecraft.entity.LivingEntity
import net.minecraft.entity.attribute.EntityAttributes
import net.minecraft.entity.mob.MobEntity
import net.minecraft.scoreboard.AbstractTeam
import net.minecraft.text.MutableText
import net.minecraft.text.Style
import net.minecraft.text.Text
import net.minecraft.text.TextColor
import net.minecraft.util.Formatting

object NpcApplier {
    private const val STILL_TEAM = "npceditor_still"
    private val hexColor = Regex("#[0-9a-fA-F]{6}")

    fun sanitizeColor(value: String): String {
        val v = value.trim()
        if (hexColor.matches(v)) return v
        val f = Formatting.byName(v.lowercase())
        return if (f != null && f.isColor) f.getName() else "white"
    }

    fun buildName(data: NpcData): Text {
        var style = Style.EMPTY
        val color = sanitizeColor(data.nameColor)
        style = if (color.startsWith("#")) {
            style.withColor(TextColor.fromRgb(color.substring(1).toInt(16)))
        } else {
            style.withColor(Formatting.byName(color))
        }
        style = style.withBold(data.nameBold).withItalic(data.nameItalic)
        val name: MutableText = Text.literal(data.displayName).setStyle(style)
        if (data.title.isNotBlank()) {
            name.append(
                Text.literal(" ").append(
                    Text.literal(data.title).setStyle(Style.EMPTY.withColor(Formatting.GRAY).withBold(false).withItalic(false))
                )
            )
        }
        return name
    }

    fun apply(entity: Entity, data: NpcData) {
        CobblemonBridge.applyAppearance(entity, data)
        entity.customName = buildName(data)
        entity.isCustomNameVisible = data.nameVisible
        entity.isInvulnerable = data.invulnerable
        entity.setNoGravity(!data.gravity)
        entity.isGlowing = data.glowing
        entity.isInvisible = data.invisible
        entity.addCommandTag(NpcService.tagOf(data.id))
        if (entity is LivingEntity) {
            entity.getAttributeInstance(EntityAttributes.GENERIC_SCALE)?.baseValue = data.scale.toDouble()
            val moving = data.movement == MovementType.WANDER || data.movement == MovementType.LEASHED_WANDER ||
                data.movement == MovementType.PATH || data.movement == MovementType.FOLLOW_PLAYER || data.schedule.slots.isNotEmpty()
            val speed = if (moving) data.movementSpeed.toDouble() else 0.0
            entity.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED)?.baseValue = speed
        }
        if (entity is MobEntity) {
            if (data.persistent) entity.setPersistent()
            entity.isAiDisabled = data.movement == MovementType.STATIONARY && data.schedule.slots.isEmpty()
        }
        applyCollision(entity, data)
    }

    private fun applyCollision(entity: Entity, data: NpcData) {
        val server = entity.server ?: return
        val scoreboard = server.scoreboard
        val team = scoreboard.getTeam(STILL_TEAM) ?: scoreboard.addTeam(STILL_TEAM).also {
            it.collisionRule = AbstractTeam.CollisionRule.NEVER
        }
        val holder = entity.nameForScoreboard
        val current = scoreboard.getScoreHolderTeam(holder)
        if (!data.pushable) {
            if (current != team) scoreboard.addScoreHolderToTeam(holder, team)
        } else if (current == team) {
            scoreboard.removeScoreHolderFromTeam(holder, team)
        }
    }
}
