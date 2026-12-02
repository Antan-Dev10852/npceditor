package antan.npceditor.service

import antan.npceditor.config.ConfigManager
import antan.npceditor.data.NpcData
import antan.npceditor.data.ScheduleMode
import antan.npceditor.data.ScheduleSlot
import antan.npceditor.data.WeatherCondition
import net.minecraft.server.MinecraftServer
import net.minecraft.server.world.ServerWorld

object ScheduleService {
    fun isActive(world: ServerWorld?, data: NpcData): Boolean {
        val s = data.schedule
        if (!s.enabled) return true
        val w = world ?: return true
        val time = (w.timeOfDay % 24000L).toInt()
        val inWindow = if (s.fromTick <= s.toTick) time in s.fromTick..s.toTick else time >= s.fromTick || time <= s.toTick
        val weatherOk = when (s.weather) {
            WeatherCondition.ANY -> true
            WeatherCondition.CLEAR -> !w.isRaining
            WeatherCondition.RAIN -> w.isRaining && !w.isThundering
            WeatherCondition.THUNDER -> w.isThundering
        }
        return inWindow && weatherOk
    }

    fun blocked(world: ServerWorld?, data: NpcData): Boolean =
        data.schedule.enabled && data.schedule.mode == ScheduleMode.BUSY && !isActive(world, data)

    fun currentSlot(world: ServerWorld, data: NpcData): ScheduleSlot? {
        val slots = data.schedule.slots
        if (slots.isEmpty()) return null
        val time = (world.timeOfDay % 24000L).toInt()
        return slots.lastOrNull { it.fromTick <= time } ?: slots.last()
    }

    fun tick(server: MinecraftServer) {
        val interval = ConfigManager.config.advanced.scheduleCheckTicks.coerceAtLeast(10)
        if (server.ticks % interval != 0) return
        val storage = NpcService.storage(server)
        for (data in storage.npcs.values.toList()) {
            if (!data.schedule.enabled || data.disabled) continue
            val world = NpcService.worldOf(server, data.dimension) ?: continue
            val active = isActive(world, data)
            val entity = NpcService.findEntity(server, data)
            if (data.schedule.mode == ScheduleMode.HIDE && !active) {
                if (entity != null) {
                    (entity.world as? ServerWorld)?.let { InteractionFeel.puff(it, entity) }
                    entity.discard()
                    data.entityUuid = null
                    storage.markDirty()
                }
                continue
            }
            if (entity == null && data.positionSaved) {
                val chunkX = Math.floorDiv(data.x.toInt(), 16)
                val chunkZ = Math.floorDiv(data.z.toInt(), 16)
                if (world.chunkManager.isChunkLoaded(chunkX, chunkZ)) NpcService.spawn(server, data)
            }
        }
    }
}
