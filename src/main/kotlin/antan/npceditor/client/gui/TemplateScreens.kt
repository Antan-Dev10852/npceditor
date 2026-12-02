package antan.npceditor.client.gui

import antan.npceditor.client.ClientState
import antan.npceditor.client.StateListener
import antan.npceditor.client.TemplateSummary
import antan.npceditor.network.ActionPayload
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.gui.screen.ConfirmScreen
import net.minecraft.client.gui.screen.Screen
import net.minecraft.client.gui.widget.TextFieldWidget
import net.minecraft.nbt.NbtCompound
import net.minecraft.text.Text
import net.minecraft.util.Formatting
import kotlin.math.min

class TemplateScreen(private val parent: Screen) : Screen(Text.literal("Templates")), StateListener {
    private val categories = listOf("All", "Favorites", "General", "Trainers", "Story", "Custom")
    private var selected = ""
    private var filter = ""
    private var category = 0
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0

    override fun shouldPause() = false

    private fun send(action: String, id: String) {
        val nbt = NbtCompound()
        nbt.putString("id", id)
        ClientPlayNetworking.send(ActionPayload(action, nbt))
    }

    private fun visible(): List<TemplateSummary> =
        ClientState.templates
            .filter {
                when (categories[category]) {
                    "All" -> true
                    "Favorites" -> it.favorite
                    else -> it.category == categories[category]
                }
            }
            .sortedWith(compareByDescending<TemplateSummary> { it.favorite }.thenBy { it.name.lowercase() })

    private fun current(): TemplateSummary? = ClientState.templates.firstOrNull { it.id == selected }

    override fun onState() {
        if (ClientState.templateDraft != null) {
            client?.setScreen(NpcEditorScreen("template"))
        } else {
            clearAndInit()
        }
    }

    override fun init() {
        pw = min(width - 16, 400)
        ph = min(height - 16, 250)
        px = (width - pw) / 2
        py = (height - ph) / 2
        val listW = 150
        val search = TextFieldWidget(textRenderer, px + 10, py + 28, listW, 16, Text.empty())
        search.setPlaceholder(Text.literal("Search templates").formatted(Formatting.DARK_GRAY))
        search.text = filter
        val list = ListPanel(px + 10, py + 70, listW, ph - 70 - 34) { key ->
            selected = key
            clearAndInit()
        }
        list.entries = visible().map { ListPanel.Entry(it.id, it.name, if (it.favorite) "★" else "") }
        list.filter = filter
        list.selectedKey = selected
        list.onDoubleClick = { key -> if (ClientState.canEdit) send("template_use", key) }
        search.setChangedListener {
            filter = it
            list.filter = it
        }
        addDrawableChild(search)
        addDrawableChild(FlatButton(px + 10, py + 48, listW, 18, "Category: " + categories[category]) {
            category = (category + 1) % categories.size
            clearAndInit()
        })
        addDrawableChild(list)
        val rx = px + listW + 20
        val rw = pw - listW - 30
        val t = current()
        val canEdit = ClientState.canEdit
        val by = py + ph - 100
        val use = FlatButton(rx, by, rw, 18, "Use as new NPC", accent = true) { t?.let { send("template_use", it.id) } }
        use.active = t != null && canEdit
        addDrawableChild(use)
        val half = rw / 2 - 2
        val fav = FlatButton(rx, by + 22, half, 18, if (t?.favorite == true) "Unfavorite" else "Favorite") { t?.let { send("template_favorite", it.id) } }
        fav.active = t != null
        addDrawableChild(fav)
        val dup = FlatButton(rx + half + 4, by + 22, half, 18, "Duplicate") { t?.let { send("template_duplicate", it.id) } }
        dup.active = t != null && canEdit
        addDrawableChild(dup)
        val exp = FlatButton(rx, by + 44, half, 18, "Export") { t?.let { send("template_export", it.id) } }
        exp.active = t != null && canEdit
        addDrawableChild(exp)
        val del = FlatButton(rx + half + 4, by + 44, half, 18, "Delete", danger = true) {
            val id = t?.id ?: return@FlatButton
            client?.setScreen(ConfirmScreen({ yes ->
                if (yes) send("template_delete", id)
                client?.setScreen(this)
            }, Text.literal("Delete template?"), Text.literal("This permanently deletes \"${t.name}\".")))
        }
        del.active = t != null && !t.builtin && canEdit
        addDrawableChild(del)
        addDrawableChild(FlatButton(px + pw - 70, py + ph - 26, 60, 18, "Back") { close() })
    }

    override fun close() {
        client?.setScreen(parent)
    }

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        Ui.frame(context, width, height, px, py, pw, ph)
        context.drawText(textRenderer, "TEMPLATE LIBRARY", px + 10, py + 10, p.accent, false)
        val rx = px + 170
        val rw = pw - 190
        val t = current()
        if (t == null) {
            context.drawText(textRenderer, "Select a template.", rx, py + 32, p.muted, false)
        } else {
            context.drawText(textRenderer, (if (t.favorite) "★ " else "") + t.name, rx, py + 30, p.accent, false)
            val kind = if (t.builtin) "Built-in" else "By " + t.owner
            context.drawText(textRenderer, t.category + "  ·  " + kind + if (t.trainer) "  ·  Trainer" else "", rx, py + 44, p.muted, false)
            var y = py + 62
            for (line in textRenderer.wrapLines(Text.literal(t.description.ifBlank { "No description." }), rw).take(6)) {
                context.drawText(textRenderer, line, rx, y, p.text, false)
                y += 11
            }
        }
        Ui.toast(context, textRenderer, px + 10, py + ph - 22, pw - 100)
    }
}

class TemplateSaveScreen(
    private val parent: Screen,
    private val npc: NbtCompound,
    defaultName: String
) : Screen(Text.literal("Save as template")) {
    private val categories = listOf("General", "Trainers", "Story", "Custom")
    private var name = defaultName
    private var description = ""
    private var category = 3
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0

    override fun shouldPause() = false

    override fun init() {
        pw = min(width - 16, 320)
        ph = 150
        px = (width - pw) / 2
        py = (height - ph) / 2
        val nameField = TextFieldWidget(textRenderer, px + 70, py + 30, pw - 80, 16, Text.empty())
        nameField.setMaxLength(40)
        nameField.text = name
        nameField.setChangedListener { name = it }
        addDrawableChild(nameField)
        val desc = TextFieldWidget(textRenderer, px + 70, py + 54, pw - 80, 16, Text.empty())
        desc.setMaxLength(160)
        desc.text = description
        desc.setPlaceholder(Text.literal("Optional").formatted(Formatting.DARK_GRAY))
        desc.setChangedListener { description = it }
        addDrawableChild(desc)
        addDrawableChild(FlatButton(px + 70, py + 78, pw - 80, 18, "Category: " + categories[category]) {
            category = (category + 1) % categories.size
            clearAndInit()
        })
        addDrawableChild(FlatButton(px + pw - 150, py + ph - 28, 66, 18, "Save", accent = true) {
            val nbt = NbtCompound()
            nbt.putString("name", name)
            nbt.putString("category", categories[category])
            nbt.putString("description", description)
            nbt.put("npc", npc.copy())
            ClientPlayNetworking.send(ActionPayload("template_save", nbt))
            close()
        })
        addDrawableChild(FlatButton(px + pw - 76, py + ph - 28, 66, 18, "Cancel") { close() })
    }

    override fun close() {
        client?.setScreen(parent)
    }

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        Ui.frame(context, width, height, px, py, pw, ph)
        context.drawText(textRenderer, "SAVE AS TEMPLATE", px + 10, py + 10, p.accent, false)
        context.drawText(textRenderer, "Name", px + 10, py + 34, p.muted, false)
        context.drawText(textRenderer, "Description", px + 10, py + 58, p.muted, false)
    }
}
