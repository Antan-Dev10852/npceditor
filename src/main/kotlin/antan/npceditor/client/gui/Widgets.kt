package antan.npceditor.client.gui

import net.minecraft.client.MinecraftClient
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder
import net.minecraft.client.gui.screen.narration.NarrationPart
import antan.npceditor.client.Lang
import net.minecraft.client.gui.widget.ClickableWidget
import net.minecraft.client.gui.widget.SliderWidget
import net.minecraft.text.Text
import kotlin.math.roundToInt

interface TipProvider {
    val tip: String?
}

class FlatButton(
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    var label: String,
    private val accent: Boolean = false,
    private val danger: Boolean = false,
    override val tip: String? = null,
    private val onPress: () -> Unit
) : ClickableWidget(x, y, w, h, Text.literal(label)), TipProvider {
    private var hover = 0f

    override fun renderWidget(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        val target = if (active && isHovered) 1f else 0f
        hover += (target - hover) * p.animation
        val base = when {
            !active -> Ui.blend(p.panel, 0xFF000000.toInt(), 0.25f)
            accent -> Ui.blend(Ui.blend(p.panel, p.accent, 0.18f), p.accent, hover * 0.35f)
            danger -> Ui.blend(Ui.blend(p.panel, p.danger, 0.18f), p.danger, hover * 0.35f)
            else -> Ui.blend(p.highlight, p.secondary, hover * 0.45f)
        }
        Ui.rounded(context, x, y, width, height, base)
        val border = when {
            !active -> Ui.withAlpha(p.muted, 0.25f)
            accent -> p.accent
            danger -> p.danger
            else -> Ui.blend(Ui.withAlpha(p.muted, 0.4f), p.secondary, hover)
        }
        Ui.outline(context, x, y, width, height, border)
        val tr = MinecraftClient.getInstance().textRenderer
        val color = if (active) p.text else Ui.withAlpha(p.muted, 0.7f)
        val text = Lang.t(label)
        if (active) context.fill(x + 1, y + height, x + width - 1, y + height + 1, Ui.withAlpha(0xFF000000.toInt(), 0.35f))
        if (p.highContrast) Ui.outline(context, x + 1, y + 1, width - 2, height - 2, border)
        if (isFocused) Ui.outline(context, x - 1, y - 1, width + 2, height + 2, p.accent)
        context.drawText(tr, text, x + (width - tr.getWidth(text)) / 2, y + (height - 8) / 2, color, false)
    }

    override fun onClick(mouseX: Double, mouseY: Double) {
        if (active) onPress()
    }

    override fun appendClickableNarrations(builder: NarrationMessageBuilder) {
        builder.put(NarrationPart.TITLE, Text.literal(label))
    }
}

class ToggleWidget(
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    private val label: String,
    var value: Boolean,
    override val tip: String? = null,
    private val onChange: (Boolean) -> Unit
) : ClickableWidget(x, y, w, h, Text.literal(label)), TipProvider {
    private var anim = if (value) 1f else 0f

    override fun renderWidget(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        anim += ((if (value) 1f else 0f) - anim) * p.animation
        val tr = MinecraftClient.getInstance().textRenderer
        val hoverBg = if (isHovered && active) Ui.withAlpha(p.highlight, 0.6f) else 0
        if (hoverBg != 0) Ui.rounded(context, x, y, width, height, hoverBg)
        val color = if (active) p.text else Ui.withAlpha(p.muted, 0.7f)
        if (isFocused) Ui.outline(context, x - 1, y - 1, width + 2, height + 2, p.accent)
        context.drawText(tr, Lang.t(label), x + 4, y + (height - 8) / 2, color, false)
        val tw = 22
        val th = 10
        val tx = x + width - tw - 4
        val ty = y + (height - th) / 2
        val track = Ui.blend(Ui.blend(p.highlight, 0xFF000000.toInt(), 0.3f), p.accent, anim)
        Ui.rounded(context, tx, ty, tw, th, if (active) track else Ui.withAlpha(track, 0.5f))
        val kx = tx + 1 + ((tw - th) * anim).roundToInt()
        Ui.rounded(context, kx, ty + 1, th - 2, th - 2, if (active) 0xFFFFFFFF.toInt() else 0xFFAAAAAA.toInt())
    }

    override fun onClick(mouseX: Double, mouseY: Double) {
        if (!active) return
        value = !value
        onChange(value)
    }

    override fun appendClickableNarrations(builder: NarrationMessageBuilder) {
        builder.put(NarrationPart.TITLE, Text.literal(label + if (value) ": on" else ": off"))
    }
}

class ValueSlider(
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    private val label: String,
    private val min: Double,
    private val max: Double,
    initial: Double,
    private val decimals: Int,
    override val tip: String? = null,
    private val onChange: (Double) -> Unit
) : SliderWidget(x, y, w, h, Text.empty(), ((initial - min) / (max - min)).coerceIn(0.0, 1.0)), TipProvider {
    init {
        updateMessage()
    }

    private fun current(): Double = min + (max - min) * value

    override fun updateMessage() {
        val v = current()
        val shown = if (decimals <= 0) v.roundToInt().toString() else "%.${decimals}f".format(v)
        message = Text.literal("${Lang.t(label)}: $shown")
    }

    override fun applyValue() {
        onChange(current())
    }
}

class ListPanel(
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    private val rowHeight: Int = 15,
    private val onSelect: (String) -> Unit
) : ClickableWidget(x, y, w, h, Text.empty()) {
    data class Entry(val key: String, val label: String, val sub: String = "", val dim: Boolean = false)

    var entries: List<Entry> = emptyList()
    var icons: ((Entry) -> antan.npceditor.client.Sprites.Sprite?)? = null
    var selectedKey = ""
    var filter = ""
    private var scroll = 0
    private var shown = 0f
    private var draggingBar = false
    private var lastClickKey = ""
    private var lastClickTime = 0L
    var onDoubleClick: ((String) -> Unit)? = null
    private var hoverRow = -1

    private var cachedSource: List<Entry>? = null
    private var cachedFilter = ""
    private var cachedResult: List<Entry> = emptyList()

    private fun visible(): List<Entry> {
        if (cachedSource !== entries || cachedFilter != filter) {
            cachedSource = entries
            cachedFilter = filter
            cachedResult = if (filter.isBlank()) entries
            else entries.filter { it.label.contains(filter, true) || it.key.contains(filter, true) || it.sub.contains(filter, true) }
        }
        return cachedResult
    }

    private fun maxScroll(): Int = (visible().size * rowHeight - height).coerceAtLeast(0)

    override fun renderWidget(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        val tr = MinecraftClient.getInstance().textRenderer
        Ui.rounded(context, x, y, width, height, Ui.blend(p.panel, 0xFF000000.toInt(), 0.25f))
        Ui.outline(context, x, y, width, height, Ui.withAlpha(p.muted, 0.3f))
        scroll = scroll.coerceIn(0, maxScroll())
        if (!p.animations) shown = scroll.toFloat() else shown += (scroll - shown) * 0.35f
        if (kotlin.math.abs(scroll - shown) < 0.5f) shown = scroll.toFloat()
        val offset = shown.toInt()
        val list = visible()
        context.enableScissor(x + 1, y + 1, x + width - 1, y + height - 1)
        hoverRow = -1
        for ((i, e) in list.withIndex()) {
            val ry = y + i * rowHeight - offset
            if (ry + rowHeight < y || ry > y + height) continue
            val hovered = isHovered && mouseY >= ry && mouseY < ry + rowHeight && mouseY >= y && mouseY < y + height
            if (hovered) hoverRow = i
            val selected = e.key == selectedKey
            if (selected) {
                context.fill(x + 1, ry, x + width - 1, ry + rowHeight, Ui.withAlpha(p.accent, 0.18f))
                context.fill(x + 1, ry, x + 3, ry + rowHeight, p.accent)
            } else if (hovered) {
                context.fill(x + 1, ry, x + width - 1, ry + rowHeight, Ui.withAlpha(p.secondary, 0.35f))
            }
            val color = if (e.dim) Ui.withAlpha(p.muted, 0.7f) else if (selected) p.accent else p.text
            val sprite = icons?.invoke(e)
            val iconSpace = if (icons != null) rowHeight else 0
            if (sprite != null) antan.npceditor.client.Sprites.draw(context, sprite, x + 4, ry + 1, rowHeight - 2)
            val label = tr.trimToWidth(e.label, width - 10 - iconSpace - (if (e.sub.isNotEmpty()) tr.getWidth(e.sub) + 6 else 0))
            context.drawText(tr, label, x + 6 + iconSpace, ry + (rowHeight - 8) / 2, color, false)
            if (e.sub.isNotEmpty()) {
                context.drawText(tr, e.sub, x + width - 6 - tr.getWidth(e.sub), ry + (rowHeight - 8) / 2, p.muted, false)
            }
        }
        context.disableScissor()
        if (list.isEmpty()) {
            context.drawText(tr, "Nothing here", x + 6, y + 6, p.muted, false)
        }
        val ms = maxScroll()
        if (ms > 0) {
            val barH = (height * height / (height + ms).toFloat()).toInt().coerceAtLeast(10)
            val barY = y + ((height - barH) * (shown / ms.toFloat())).toInt()
            context.fill(x + width - 3, barY, x + width - 1, barY + barH, Ui.withAlpha(p.accent, 0.6f))
        }
    }

    private fun scrollTo(mouseY: Double) {
        val ms = maxScroll()
        if (ms <= 0) return
        val fraction = ((mouseY - y) / height).coerceIn(0.0, 1.0)
        scroll = (fraction * ms).toInt()
    }

    override fun onClick(mouseX: Double, mouseY: Double) {
        if (mouseX >= x + width - 8 && maxScroll() > 0) {
            draggingBar = true
            scrollTo(mouseY)
            return
        }
        val list = visible()
        val index = ((mouseY - y + shown.toInt()) / rowHeight).toInt()
        if (index in list.indices) {
            val key = list[index].key
            selectedKey = key
            val now = System.currentTimeMillis()
            if (key == lastClickKey && now - lastClickTime < 350) {
                lastClickTime = 0L
                onDoubleClick?.invoke(key)
            } else {
                lastClickKey = key
                lastClickTime = now
                onSelect(key)
            }
        }
    }

    override fun onDrag(mouseX: Double, mouseY: Double, deltaX: Double, deltaY: Double) {
        if (draggingBar) scrollTo(mouseY)
    }

    override fun onRelease(mouseX: Double, mouseY: Double) {
        draggingBar = false
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontalAmount: Double, verticalAmount: Double): Boolean {
        if (!isMouseOver(mouseX, mouseY)) return false
        scroll = (scroll - (verticalAmount * rowHeight * 2).toInt()).coerceIn(0, maxScroll())
        return true
    }

    override fun appendClickableNarrations(builder: NarrationMessageBuilder) {}
}
