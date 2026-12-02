package antan.npceditor.service

import antan.npceditor.config.ConfigManager
import antan.npceditor.data.MovementType
import antan.npceditor.data.NpcData
import net.minecraft.entity.mob.MobEntity
import net.minecraft.server.MinecraftServer

object MovementService {
    private class PathState(var index: Int = 0, var direction: Int = 1, var waitUntil: Int = -1)

    private val states = HashMap<String, PathState>()
    private val holds = HashMap<String, Int>()

    fun hold(server: MinecraftServer, npcId: String, seconds: Int) {
        holds[npcId] = server.ticks + seconds * 20
    }

    private fun goTo(entity: MobEntity, x: Double, y: Double, z: Double) {
        val dist2 = entity.squaredDistanceTo(x, y, z)
        if (dist2 > 576.0) {
            entity.refreshPositionAndAngles(x, y, z, entity.yaw, entity.pitch)
            entity.navigation.stop()
        } else if (dist2 > 2.25 && entity.navigation.isIdle) {
            entity.navigation.startMovingTo(x, y, z, 1.0)
        }
    }

    private fun path(server: MinecraftServer, entity: MobEntity, data: NpcData) {
        if (data.waypoints.isEmpty()) return
        val st = states.getOrPut(data.id) { PathState() }
        if (st.index >= data.waypoints.size) st.index = 0
        val target = data.waypoints[st.index]
        if (entity.squaredDistanceTo(target.x, target.y, target.z) < 2.25) {
            if (st.waitUntil < 0) st.waitUntil = server.ticks + data.pathPauseSeconds * 20
            if (server.ticks >= st.waitUntil) {
                st.waitUntil = -1
                val n = data.waypoints.size
                if (data.pathLoop) {
                    st.index = (st.index + 1) % n
                } else {
                    if (st.index + st.direction !in 0 until n) st.direction = -st.direction
                    st.index = (st.index + st.direction).coerceIn(0, n - 1)
                }
            }
        } else {
            st.waitUntil = -1
            goTo(entity, target.x, target.y, target.z)
        }
    }

    private fun follow(entity: MobEntity) {
        val c = ConfigManager.config.advanced
        val player = entity.world.getClosestPlayer(entity, c.followRange) ?: return
        if (entity.squaredDistanceTo(player) > c.followStopDistance * c.followStopDistance) {
            if (entity.navigation.isIdle) entity.navigation.startMovingTo(player, 1.0)
        } else {
            entity.navigation.stop()
        }
    }

    private fun leash(entity: MobEntity, data: NpcData) {
        val r = data.wanderRadius.toDouble()
        val dx = entity.x - data.x
        val dz = entity.z - data.z
        if (dx * dx + dz * dz > r * r) goTo(entity, data.x, data.y, data.z)
    }

    fun tick(server: MinecraftServer) {
        val interval = ConfigManager.config.advanced.movementTickInterval.coerceAtLeast(2)
        if (server.ticks % interval != 0) return
        for (data in NpcService.storage(server).npcs.values) {
            if (data.disabled) continue
            val until = holds[data.id]
            if (until != null) {
                if (until > server.ticks) continue
                holds.remove(data.id)
            }
            val usesSlots = data.schedule.enabled && data.schedule.slots.isNotEmpty()
            val special = data.movement == MovementType.PATH || data.movement == MovementType.FOLLOW_PLAYER || data.movement == MovementType.LEASHED_WANDER
            if (!usesSlots && !special) continue
            val entity = NpcService.findEntity(server, data) as? MobEntity ?: continue
            val world = entity.world as? net.minecraft.server.world.ServerWorld ?: continue
            if (usesSlots) {
                val slot = ScheduleService.currentSlot(world, data)
                if (slot != null && ScheduleService.isActive(world, data)) {
                    goTo(entity, slot.x, slot.y, slot.z)
                    continue
                }
            }
            when (data.movement) {
                MovementType.PATH -> path(server, entity, data)
                MovementType.FOLLOW_PLAYER -> follow(entity)
                MovementType.LEASHED_WANDER -> leash(entity, data)
                else -> Unit
            }
        }
    }
}
