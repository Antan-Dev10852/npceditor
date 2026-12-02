package antan.npceditor

import antan.npceditor.command.NpcCommands
import antan.npceditor.config.ConfigManager
import antan.npceditor.item.ModItems
import antan.npceditor.network.NpcNetworking
import antan.npceditor.service.ExportService
import antan.npceditor.service.NpcService
import antan.npceditor.service.Safe
import antan.npceditor.service.TrainerService
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
import org.slf4j.LoggerFactory

object NpcEditorMod : ModInitializer {
    const val MOD_ID = "npceditor"
    val LOGGER = LoggerFactory.getLogger(MOD_ID)

    override fun onInitialize() {
        ConfigManager.load()
        ModItems.register()
        NpcNetworking.register()
        TrainerService.register()
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ -> NpcCommands.register(dispatcher) }
        ServerEntityEvents.ENTITY_LOAD.register { entity, world ->
            if (!world.isClient) Safe.run("entity load") { NpcService.onEntityLoad(world.server, entity) }
        }
        ServerLifecycleEvents.SERVER_STARTED.register { server -> Safe.run("self test") { NpcService.selfTest(server) } }
        ServerLifecycleEvents.SERVER_STOPPING.register { server -> Safe.run("auto backup") { ExportService.autoBackup(server) } }
        ServerTickEvents.END_SERVER_TICK.register { server -> NpcService.tick(server) }
        ServerPlayConnectionEvents.DISCONNECT.register { handler, _ -> NpcService.forget(handler.player) }
    }
}
