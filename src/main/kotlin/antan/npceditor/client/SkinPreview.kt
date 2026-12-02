package antan.npceditor.client

import net.minecraft.client.MinecraftClient
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.texture.NativeImage
import net.minecraft.client.texture.NativeImageBackedTexture
import net.minecraft.util.Identifier
import java.io.ByteArrayInputStream

object SkinPreview {
    private var hash = 0
    private var id: Identifier? = null

    private fun ensure(png: ByteArray): Identifier? {
        val h = png.contentHashCode()
        if (h == hash && id != null) return id
        release()
        return runCatching {
            val image = NativeImage.read(ByteArrayInputStream(png))
            val identifier = Identifier.of("npceditor", "skin_preview/" + h.toUInt().toString())
            MinecraftClient.getInstance().textureManager.registerTexture(identifier, NativeImageBackedTexture(image))
            id = identifier
            hash = h
            identifier
        }.getOrNull()
    }

    fun release() {
        id?.let { MinecraftClient.getInstance().textureManager.destroyTexture(it) }
        id = null
        hash = 0
    }

    fun drawFront(context: DrawContext, png: ByteArray, centerX: Int, top: Int, s: Int, slim: Boolean) {
        val tex = ensure(png) ?: return
        val armW = if (slim) 3 else 4
        val x0 = centerX - 8 * s
        fun part(x: Int, y: Int, w: Int, h: Int, u: Int, v: Int) {
            context.drawTexture(tex, x, y, w * s, h * s, u.toFloat(), v.toFloat(), w, h, 64, 64)
        }
        part(x0 + 4 * s, top + 20 * s, 4, 12, 4, 20)
        part(x0 + 4 * s, top + 20 * s, 4, 12, 4, 36)
        part(x0 + 8 * s, top + 20 * s, 4, 12, 20, 52)
        part(x0 + 8 * s, top + 20 * s, 4, 12, 4, 52)
        part(x0 + 4 * s, top + 8 * s, 8, 12, 20, 20)
        part(x0 + 4 * s, top + 8 * s, 8, 12, 20, 36)
        part(x0 + (4 - armW) * s, top + 8 * s, armW, 12, 44, 20)
        part(x0 + (4 - armW) * s, top + 8 * s, armW, 12, 44, 36)
        part(x0 + 12 * s, top + 8 * s, armW, 12, 36, 52)
        part(x0 + 12 * s, top + 8 * s, armW, 12, 52, 52)
        part(x0 + 4 * s, top, 8, 8, 8, 8)
        part(x0 + 4 * s, top, 8, 8, 40, 8)
    }
}
