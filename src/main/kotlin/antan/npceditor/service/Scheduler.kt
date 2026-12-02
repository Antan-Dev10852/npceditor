package antan.npceditor.service

import net.minecraft.server.MinecraftServer

object Scheduler {
    private class Task(val dueTick: Int, val action: () -> Unit)

    private val tasks = ArrayList<Task>()

    fun after(server: MinecraftServer, delayTicks: Int, action: () -> Unit) {
        tasks.add(Task(server.ticks + delayTicks.coerceAtLeast(0), action))
    }

    fun tick(server: MinecraftServer) {
        if (tasks.isEmpty()) return
        val now = server.ticks
        val due = tasks.filter { it.dueTick <= now }
        if (due.isEmpty()) return
        tasks.removeAll(due.toSet())
        for (task in due) {
            try {
                task.action()
            } catch (e: Exception) {
                antan.npceditor.NpcEditorMod.LOGGER.error("Scheduled task failed", e)
            }
        }
    }
}
