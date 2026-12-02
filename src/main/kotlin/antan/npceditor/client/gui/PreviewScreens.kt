package antan.npceditor.client.gui

import antan.npceditor.client.Sprites
import antan.npceditor.data.ChoiceAction
import antan.npceditor.data.DialogueNode
import antan.npceditor.data.PokemonSlot
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.gui.screen.Screen
import net.minecraft.text.Text
import kotlin.math.min

class DialoguePreviewScreen(
    private val parent: Screen,
    private val nodes: List<DialogueNode>,
    private val npcName: String
) : Screen(Text.literal("Conversation preview")) {
    private class Line(val text: String, val kind: Int)

    private val transcript = mutableListOf<Line>()
    private var current: DialogueNode? = null
    private var ended = false
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0

    override fun shouldPause() = false

    private fun format(text: String): String =
        text.replace("{player}", client?.player?.name?.string ?: "Player").replace("{npc}", npcName)
            .replace("{wins}", "0").replace("{losses}", "0").replace("{pokemon_count}", "0").replace("{time}", "0s")

    private fun enter(node: DialogueNode) {
        current = node
        node.lines.split('|').map { it.trim() }.filter { it.isNotEmpty() }.forEach { transcript.add(Line("$npcName: " + format(it), 0)) }
        if (node.choices.isEmpty()) finish()
    }

    private fun finish() {
        transcript.add(Line("[The conversation ends]", 2))
        ended = true
    }

    private fun restart() {
        transcript.clear()
        ended = false
        val start = nodes.firstOrNull { it.id == "start" } ?: nodes.firstOrNull()
        if (start == null) finish() else enter(start)
    }

    override fun init() {
        pw = min(width - 16, 400)
        ph = min(height - 16, 250)
        px = (width - pw) / 2
        py = (height - ph) / 2
        if (transcript.isEmpty()) restart()
        val node = current
        var y = py + ph - 28
        addDrawableChild(FlatButton(px + pw - 130, y, 56, 18, "Restart") {
            restart()
            clearAndInit()
        })
        addDrawableChild(FlatButton(px + pw - 70, y, 60, 18, "Close", accent = true) { close() })
        if (!ended && node != null) {
            y -= 8
            for (choice in node.choices.reversed()) {
                y -= 22
                addDrawableChild(FlatButton(px + 10, y, pw - 20, 18, choice.text.ifBlank { "(empty choice)" } + "  [" + choice.action.label + "]") {
                    transcript.add(Line("> " + format(choice.text), 1))
                    when (choice.action) {
                        ChoiceAction.BATTLE -> {
                            transcript.add(Line("[A battle would start here]", 2))
                            ended = true
                        }
                        ChoiceAction.REWARD -> transcript.add(Line("[Rewards would be given]", 2))
                        ChoiceAction.CLOSE -> finish()
                        ChoiceAction.NONE -> Unit
                    }
                    if (!ended) {
                        val next = nodes.firstOrNull { it.id == choice.next }
                        if (next != null) enter(next) else finish()
                    }
                    clearAndInit()
                })
            }
        }
    }

    override fun close() {
        client?.setScreen(parent)
    }

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        Ui.frame(context, width, height, px, py, pw, ph)
        context.drawText(textRenderer, "CONVERSATION PREVIEW", px + 10, py + 10, p.accent, false)
        val boxTop = py + 26
        val choices = if (ended) 0 else (current?.choices?.size ?: 0)
        val boxBottom = py + ph - 36 - choices * 22 - (if (choices > 0) 8 else 0)
        Ui.rounded(context, px + 10, boxTop, pw - 20, boxBottom - boxTop, Ui.blend(p.panel, 0xFF000000.toInt(), 0.25f))
        val rendered = transcript.flatMap { line ->
            val color = when (line.kind) {
                0 -> p.text
                1 -> p.accent
                else -> p.muted
            }
            textRenderer.wrapLines(Text.literal(line.text), pw - 36).map { it to color }
        }
        val fit = ((boxBottom - boxTop - 8) / 11).coerceAtLeast(1)
        var y = boxTop + 5
        for ((line, color) in rendered.takeLast(fit)) {
            context.drawText(textRenderer, line, px + 16, y, color, false)
            y += 11
        }
    }
}

class TeamOverviewScreen(private val parent: Screen, private val team: List<PokemonSlot>) : Screen(Text.literal("Team overview")) {
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0

    override fun shouldPause() = false

    override fun init() {
        pw = min(width - 16, 420)
        ph = min(height - 16, 260)
        px = (width - pw) / 2
        py = (height - ph) / 2
        addDrawableChild(FlatButton(px + pw - 70, py + ph - 26, 60, 18, "Close", accent = true) { close() })
    }

    override fun close() {
        client?.setScreen(parent)
    }

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        Ui.frame(context, width, height, px, py, pw, ph)
        context.drawText(textRenderer, "TEAM OVERVIEW", px + 10, py + 10, p.accent, false)
        if (team.isEmpty()) {
            context.drawText(textRenderer, "This team has no Pokémon yet.", px + 10, py + 32, p.muted, false)
            return
        }
        val cardW = (pw - 20 - 2 * 6) / 3
        val cardH = (ph - 36 - 34) / 2
        for ((i, s) in team.take(6).withIndex()) {
            val x = px + 10 + (i % 3) * (cardW + 6)
            val y = py + 28 + (i / 3) * (cardH + 6)
            Ui.rounded(context, x, y, cardW, cardH, Ui.blend(p.panel, 0xFF000000.toInt(), 0.25f))
            Ui.outline(context, x, y, cardW, cardH, Ui.withAlpha(p.muted, 0.3f))
            val sprite = Sprites.forSlot(s)
            val iconSize = 36
            if (sprite != null) Sprites.draw(context, sprite, x + 4, y + 4, iconSize)
            val name = s.nickname.ifBlank { Ui.prettyClass(s.species) }
            context.drawText(textRenderer, textRenderer.trimToWidth(name, cardW - iconSize - 12), x + iconSize + 8, y + 6, p.accent, false)
            context.drawText(textRenderer, "Lv ${s.level}" + if (s.shiny) "  shiny" else "", x + iconSize + 8, y + 18, p.text, false)
            context.drawText(textRenderer, textRenderer.trimToWidth(s.ability.ifBlank { "default ability" }, cardW - iconSize - 12), x + iconSize + 8, y + 30, p.muted, false)
            var ty = y + iconSize + 8
            if (s.heldItem.isNotBlank() && ty + 10 < y + cardH) {
                context.drawText(textRenderer, textRenderer.trimToWidth("@ " + s.heldItem.substringAfter(':'), cardW - 8), x + 4, ty, p.muted, false)
                ty += 11
            }
            for (m in s.moves.filter { it.isNotBlank() }.take(4)) {
                if (ty + 9 > y + cardH) break
                context.drawText(textRenderer, "- " + Ui.prettyClass(m), x + 4, ty, p.text, false)
                ty += 11
            }
        }
    }
}
