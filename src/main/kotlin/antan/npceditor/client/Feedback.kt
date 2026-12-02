package antan.npceditor.client

import net.minecraft.client.MinecraftClient
import net.minecraft.client.sound.PositionedSoundInstance
import net.minecraft.sound.SoundEvents

object Feedback {
    fun play(error: Boolean) {
        if (!ClientState.palette.sounds) return
        val sound = if (error) SoundEvents.ENTITY_VILLAGER_NO else SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP
        MinecraftClient.getInstance().soundManager.play(PositionedSoundInstance.master(sound, if (error) 1f else 1.4f, 0.5f))
    }
}
