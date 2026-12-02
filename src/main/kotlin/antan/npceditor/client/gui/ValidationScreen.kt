package antan.npceditor.client.gui

import net.minecraft.client.gui.DrawContext
import net.minecraft.client.gui.screen.Screen
import net.minecraft.text.Text
import kotlin.math.min

class ValidationScreen(
    private val parent: Screen,
    private val issues: List<Issue>,
    private val jump: (NpcEditorScreen.Tab) -> Unit,
    private val saveAnyway: (() -> Unit)?
) : Screen(Text.literal("Check")) {
    private var selected = -1
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0

    override fun shouldPause() = false

    override fun init() {
        pw = min(width - 16, 440)
        ph = min(height - 16, 240)
        px = (width - pw) / 2
        py = (height - ph) / 2
        val list = ListPanel(px + 10, py + 30, pw - 20, ph - 30 - 72) { key ->
            selected = key.toInt()
            clearAndInit()
        }
        list.entries = issues.mapIndexed { i, issue ->
            ListPanel.Entry(i.toString(), (if (issue.error) "! " else "? ") + issue.message, issue.tab.label, !issue.error)
        }
        list.selectedKey = if (selected >= 0) selected.toString() else ""
        addDrawableChild(list)
        val by = py + ph - 62
        val go = FlatButton(px + 10, by + 40, 90, 18, "Go to tab", accent = true) {
            issues.getOrNull(selected)?.let {
                jump(it.tab)
                client?.setScreen(parent)
            }
        }
        go.active = selected in issues.indices
        addDrawableChild(go)
        if (saveAnyway != null) {
            addDrawableChild(FlatButton(px + 106, by + 40, 90, 18, "Save anyway") {
                client?.setScreen(parent)
                saveAnyway.invoke()
            })
        }
        addDrawableChild(FlatButton(px + pw - 70, by + 40, 60, 18, "Back") { close() })
    }

    override fun close() {
        client?.setScreen(parent)
    }

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        Ui.frame(context, width, height, px, py, pw, ph)
        val errors = issues.count { it.error }
        val warnings = issues.size - errors
        context.drawText(textRenderer, "CHECK", px + 10, py + 10, p.accent, false)
        val summary = if (issues.isEmpty()) "No problems found." else "$errors error(s), $warnings warning(s)"
        context.drawText(textRenderer, summary, px + pw - 10 - textRenderer.getWidth(summary), py + 10, if (errors > 0) p.danger else p.muted, false)
        val text = issues.getOrNull(selected)?.message ?: if (issues.isEmpty()) "" else "Select an entry to read it in full."
        var y = py + ph - 62 + 2
        for (line in textRenderer.wrapLines(Text.literal(text), pw - 20).take(2)) {
            context.drawText(textRenderer, line, px + 10, y, p.text, false)
            y += 11
        }
    }
}
