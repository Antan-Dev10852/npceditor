package antan.npceditor.client

import antan.npceditor.client.gui.NpcEditorScreen
import antan.npceditor.network.CatalogPayload
import antan.npceditor.network.EditorStatePayload
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.minecraft.client.option.KeyBinding
import net.minecraft.client.util.InputUtil
import org.lwjgl.glfw.GLFW
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking

object NpcEditorClient : ClientModInitializer {
    override fun onInitializeClient() {
        val openKey = KeyBindingHelper.registerKeyBinding(
            KeyBinding("key.npceditor.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "key.categories.npceditor")
        )
        ClientTickEvents.END_CLIENT_TICK.register { client ->
            while (openKey.wasPressed()) client.player?.networkHandler?.sendChatCommand("npceditor open")
        }
        ClientPlayNetworking.registerGlobalReceiver(EditorStatePayload.TYPE) { payload, context ->
            val client = context.client()
            ClientState.apply(payload.data)
            val current = client.currentScreen
            if (payload.open) {
                client.setScreen(NpcEditorScreen(ClientState.startMode))
            } else if (current is StateListener) {
                current.onState()
            }
        }
        ClientPlayNetworking.registerGlobalReceiver(CatalogPayload.TYPE) { payload, context ->
            ClientCatalog.apply(payload.data)
            val current = context.client().currentScreen
            if (current is NpcEditorScreen) current.onState()
        }
    }
}
