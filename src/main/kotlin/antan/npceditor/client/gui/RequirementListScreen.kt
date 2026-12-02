package antan.npceditor.client.gui

import antan.npceditor.client.ClientItems
import antan.npceditor.client.ClientState
import antan.npceditor.data.Requirement
import antan.npceditor.data.RequirementType
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.gui.screen.Screen
import net.minecraft.client.gui.widget.TextFieldWidget
import net.minecraft.text.Text
import net.minecraft.util.Formatting
import kotlin.math.min

class RequirementListScreen(
    private val parent: Screen,
    private val heading: String,
    private val list: MutableList<Requirement>,
    private val canEdit: Boolean
) : Screen(Text.literal(heading)) {
    private var index = 0
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0

    override fun shouldPause() = false

    override fun init() {
        pw = min(width - 16, 360)
        ph = min(height - 16, 240)
        px = (width - pw) / 2
        py = (height - ph) / 2
        if (index >= list.size) index = (list.size - 1).coerceAtLeast(0)
        val listW = 130
        val panel = ListPanel(px + 10, py + 28, listW, ph - 28 - 58) { key ->
            index = key.toInt()
            clearAndInit()
        }
        panel.entries = list.mapIndexed { i, r -> ListPanel.Entry(i.toString(), r.summary()) }
        panel.selectedKey = index.toString()
        addDrawableChild(panel)
        val half = listW / 2 - 2
        val by = py + ph - 52
        val add = FlatButton(px + 10, by, half, 18, "Add", accent = true) {
            list.add(Requirement())
            index = list.size - 1
            clearAndInit()
        }
        add.active = canEdit && list.size < 12
        addDrawableChild(add)
        val remove = FlatButton(px + 14 + half, by, half, 18, "Remove", danger = true) {
            list.removeAt(index)
            clearAndInit()
        }
        remove.active = canEdit && list.isNotEmpty()
        addDrawableChild(remove)
        addDrawableChild(FlatButton(px + pw - 70, py + ph - 26, 60, 18, "Done", accent = true) { close() })
        val r = list.getOrNull(index) ?: return
        val rx = px + listW + 20
        val rw = pw - listW - 30
        val type = FlatButton(rx, py + 28, rw, 18, "Type: " + r.type.label) {
            val all = RequirementType.entries
            r.type = all[(all.indexOf(r.type) + 1) % all.size]
            clearAndInit()
        }
        type.active = canEdit
        addDrawableChild(type)
        val pickerKind = when (r.type) {
            RequirementType.ITEM_INVENTORY, RequirementType.ITEM_HELD -> 1
            RequirementType.PARTY_SPECIES -> 2
            RequirementType.TRAINER_DEFEATED -> 3
            else -> 0
        }
        if (r.type.usesValue) {
            val f = TextFieldWidget(textRenderer, rx, py + 54, rw - (if (pickerKind != 0) 22 else 0), 16, Text.empty())
            f.setMaxLength(96)
            f.text = r.value
            f.setPlaceholder(Text.literal(r.type.valueHint).formatted(Formatting.DARK_GRAY))
            f.setEditable(canEdit)
            f.setChangedListener {
                r.value = it
                refreshEntries()
            }
            addDrawableChild(f)
        }
        if (r.type.usesValue && pickerKind != 0) {
            val pick = FlatButton(rx + rw - 20, py + 53, 20, 18, "…", tip = "Pick from the list") {
                when (pickerKind) {
                    1 -> client?.setScreen(PickerScreen(this, "Choose an item", false, ClientItems.ids()) { r.value = it })
                    2 -> client?.setScreen(PickerScreen(this, "Choose a Pokémon", true, emptyList()) { r.value = it })
                    else -> client?.setScreen(PickerScreen(this, "Choose an NPC", false, ClientState.npcs.map { it.id }) { r.value = it })
                }
            }
            pick.active = canEdit
            addDrawableChild(pick)
        }
        if (r.type.usesCount) {
            val f = TextFieldWidget(textRenderer, rx + 56, py + 76, 60, 16, Text.empty())
            f.setMaxLength(9)
            f.text = r.count.toString()
            f.setEditable(canEdit)
            f.setChangedListener { v ->
                v.toIntOrNull()?.let {
                    r.count = it
                    refreshEntries()
                }
            }
            addDrawableChild(f)
        }
        val neg = ToggleWidget(rx, py + 98, rw, 16, "Invert (must NOT be true)", r.negate, "Turns the requirement into its opposite") {
            r.negate = it
            refreshEntries()
        }
        neg.active = canEdit
        addDrawableChild(neg)
    }

    private fun refreshEntries() {
        children().filterIsInstance<ListPanel>().firstOrNull()?.entries =
            list.mapIndexed { i, r -> ListPanel.Entry(i.toString(), r.summary()) }
    }

    override fun close() {
        client?.setScreen(parent)
    }

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        context.fill(0, 0, width, height, p.background)
        Ui.rounded(context, px, py, pw, ph, p.panel)
        Ui.outline(context, px, py, pw, ph, Ui.withAlpha(p.accent, 0.55f))
        context.drawText(textRenderer, heading.uppercase(), px + 10, py + 10, p.accent, false)
        val r = list.getOrNull(index)
        val rx = px + 150
        if (r == null) {
            context.drawText(textRenderer, "No requirements. Click Add.", rx, py + 34, p.muted, false)
        } else {
            if (r.type.usesValue) context.drawText(textRenderer, "Value", rx, py + 44, p.muted, false)
            if (r.type.usesCount) context.drawText(textRenderer, "Amount", rx, py + 80, p.muted, false)
            val desc = textRenderer.trimToWidth(r.describe(), pw - 170)
            context.drawText(textRenderer, desc, rx, py + 124, p.muted, false)
        }
        context.drawText(textRenderer, "All requirements must be met.", px + 10, py + ph - 22, p.muted, false)
    }
}
