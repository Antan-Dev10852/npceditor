package antan.npceditor.client.gui

import antan.npceditor.client.ClientState
import net.minecraft.client.font.TextRenderer
import net.minecraft.client.gui.DrawContext

object Ui {
    val p get() = ClientState.palette

    fun withAlpha(color: Int, alpha: Float): Int {
        val a = ((color ushr 24) * alpha.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return (a shl 24) or (color and 0xFFFFFF)
    }

    fun blend(from: Int, to: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val a = (from ushr shift) and 0xFF
            val b = (to ushr shift) and 0xFF
            return (a + (b - a) * k).toInt().coerceIn(0, 255)
        }
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    fun rounded(context: DrawContext, x: Int, y: Int, w: Int, h: Int, color: Int) {
        if (w <= 2 || h <= 2) {
            context.fill(x, y, x + w, y + h, color)
            return
        }
        context.fill(x + 1, y, x + w - 1, y + h, color)
        context.fill(x, y + 1, x + 1, y + h - 1, color)
        context.fill(x + w - 1, y + 1, x + w, y + h - 1, color)
    }

    fun outline(context: DrawContext, x: Int, y: Int, w: Int, h: Int, color: Int) {
        context.fill(x + 1, y, x + w - 1, y + 1, color)
        context.fill(x + 1, y + h - 1, x + w - 1, y + h, color)
        context.fill(x, y + 1, x + 1, y + h - 1, color)
        context.fill(x + w - 1, y + 1, x + w, y + h - 1, color)
    }

    fun prettyClass(id: String): String {
        val path = id.substringAfter(':')
        return path.split('_', '-', '/').filter { it.isNotEmpty() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
    }

    fun toast(context: DrawContext, tr: TextRenderer, x: Int, y: Int, maxWidth: Int) {
        if (ClientState.message.isEmpty()) return
        val age = System.currentTimeMillis() - ClientState.messageTime
        if (age > 4500) return
        val fade = ((4500 - age) / 700f).coerceIn(0f, 1f)
        if (fade < 0.05f) return
        val base = if (ClientState.messageError) p.danger else p.success
        val prefix = if (p.highContrast) (if (ClientState.messageError) "Error: " else "OK: ") else ""
        context.drawText(tr, tr.trimToWidth(prefix + ClientState.message, maxWidth), x, y, withAlpha(base, fade), false)
    }

    fun frame(context: DrawContext, width: Int, height: Int, x: Int, y: Int, w: Int, h: Int) {
        context.fill(0, 0, width, height, p.background)
        rounded(context, x, y, w, h, p.panel)
        outline(context, x, y, w, h, withAlpha(p.accent, 0.55f))
    }
}
