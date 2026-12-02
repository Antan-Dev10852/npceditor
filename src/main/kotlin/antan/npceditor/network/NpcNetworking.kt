package antan.npceditor.network

import antan.npceditor.service.NpcService
import antan.npceditor.service.Safe
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking

object NpcNetworking {
    fun register() {
        PayloadTypeRegistry.playS2C().register(EditorStatePayload.TYPE, EditorStatePayload.CODEC)
        PayloadTypeRegistry.playS2C().register(CatalogPayload.TYPE, CatalogPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(ActionPayload.TYPE, ActionPayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE) { payload, context ->
            val player = context.player()
            Safe.run("action ${payload.action}", { NpcService.send(player, false, "Something went wrong on the server. Check the log.", true) }) {
                NpcService.handle(player, payload.action, payload.data)
            }
        }
    }
}
