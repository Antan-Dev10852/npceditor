package antan.npceditor.service

import antan.npceditor.config.ConfigManager
import antan.npceditor.data.NpcData
import net.minecraft.entity.Entity
import net.minecraft.entity.mob.MobEntity
import net.minecraft.particle.ParticleTypes
import net.minecraft.registry.Registries
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.server.world.ServerWorld
import net.minecraft.sound.SoundCategory
import net.minecraft.util.Identifier
import net.minecraft.util.math.BlockPos
import net.minecraft.util.math.MathHelper
import java.util.UUID

object InteractionFeel {
    private val last = HashMap<UUID, Int>()
    private val cfg get() = ConfigManager.config.advanced

    fun debounced(player: ServerPlayerEntity): Boolean {
        val tick = player.server.ticks
        val previous = last[player.uuid]
        if (previous != null && tick - previous < cfg.interactDebounceTicks) return true
        last[player.uuid] = tick
        return false
    }

    fun forget(player: ServerPlayerEntity) {
        last.remove(player.uuid)
    }

    fun playSound(world: ServerWorld, pos: BlockPos, id: String, volume: Float, pitch: Float) {
        if (id.isBlank()) return
        val identifier = Identifier.tryParse(id) ?: return
        val sound = Registries.SOUND_EVENT.get(identifier) ?: return
        world.playSound(null, pos, sound, SoundCategory.NEUTRAL, volume, pitch)
    }

    fun puff(world: ServerWorld, entity: Entity) {
        if (!cfg.spawnParticles) return
        world.spawnParticles(ParticleTypes.POOF, entity.x, entity.y + entity.height / 2.0, entity.z, 10, 0.3, 0.4, 0.3, 0.02)
    }

    fun onInteract(player: ServerPlayerEntity, entity: Entity, data: NpcData) {
        val server = player.server
        MovementService.hold(server, data.id, cfg.conversationHoldSeconds)
        if (cfg.faceNpcToPlayer) {
            val dx = player.x - entity.x
            val dz = player.z - entity.z
            val yaw = (MathHelper.atan2(dz, dx) * 57.29578).toFloat() - 90f
            entity.yaw = yaw
            entity.headYaw = yaw
            entity.bodyYaw = yaw
            if (entity is MobEntity) {
                entity.navigation.stop()
                entity.lookControl.lookAt(player, 30f, 30f)
            }
        }
        val world = entity.world as? ServerWorld ?: return
        playSound(world, entity.blockPos, cfg.interactSound, 0.6f, 1f)
    }
}
