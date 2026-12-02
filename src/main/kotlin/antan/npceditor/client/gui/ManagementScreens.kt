package antan.npceditor.client.gui

import antan.npceditor.client.ClientState
import antan.npceditor.client.NpcSummary
import antan.npceditor.client.StateListener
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

class ManagementScreen(private val parent: Screen) : Screen(Text.literal("NPC Management")), StateListener {
    private val filters = listOf("All", "Trainers", "Disabled", "Not spawned")
    private var filterIndex = 0
    private var groupIndex = 0
    private var search = ""
    private var renameText = ""
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0

    override fun shouldPause() = false

    private fun send(action: String, vararg extra: Pair<String, String>) {
        val nbt = NbtCompound()
        nbt.putString("id", ClientState.selected)
        extra.forEach { nbt.putString(it.first, it.second) }
        ClientPlayNetworking.send(ActionPayload(action, nbt))
    }

    private fun current(): NpcSummary? = ClientState.npcs.firstOrNull { it.id == ClientState.selected }

    private fun groupNames(): List<String> = ClientState.npcs.map { it.group }.filter { it.isNotBlank() }.distinct().sorted()

    private fun selectedGroup(): String = groupNames().getOrNull(groupIndex - 1) ?: ""

    private fun visible(): List<NpcSummary> = ClientState.npcs.sortedWith(compareBy<NpcSummary>({ it.group.ifEmpty { "~" } }, { it.name.lowercase() })).filter {
        (selectedGroup().isEmpty() || it.group == selectedGroup()) && when (filters[filterIndex]) {
            "Trainers" -> it.trainer
            "Disabled" -> it.disabled
            "Not spawned" -> !it.loaded && !it.disabled
            else -> true
        }
    }

    override fun onState() {
        if (current()?.name != null && renameText.isBlank()) renameText = current()?.name ?: ""
        clearAndInit()
    }

    override fun init() {
        pw = min(width - 16, 440)
        ph = min(height - 16, 260)
        px = (width - pw) / 2
        py = (height - ph) / 2
        val listW = 170
        val searchField = TextFieldWidget(textRenderer, px + 10, py + 28, listW, 16, Text.empty())
        searchField.setPlaceholder(Text.literal("Search name, id or class").formatted(Formatting.DARK_GRAY))
        searchField.text = search
        val list = ListPanel(px + 10, py + 92, listW, ph - 92 - 34) { key ->
            ClientState.selected = key
            renameText = ClientState.npcs.firstOrNull { it.id == key }?.name ?: ""
            ClientPlayNetworking.send(ActionPayload("select", NbtCompound().also { it.putString("id", key) }))
            clearAndInit()
        }
        list.entries = visible().map {
            ListPanel.Entry(it.id, it.name, (if (it.trainer) "T " else "") + (if (it.disabled) "off" else if (it.loaded) "" else "…"), it.disabled)
        }
        list.filter = search
        list.selectedKey = ClientState.selected
        searchField.setChangedListener {
            search = it
            list.filter = it
        }
        addDrawableChild(searchField)
        addDrawableChild(FlatButton(px + 10, py + 48, listW, 18, "Filter: " + filters[filterIndex]) {
            filterIndex = (filterIndex + 1) % filters.size
            clearAndInit()
        })
        addDrawableChild(FlatButton(px + 10, py + 70, listW, 18, "Group: " + selectedGroup().ifEmpty { "All" }) {
            groupIndex = (groupIndex + 1) % (groupNames().size + 1)
            clearAndInit()
        })
        addDrawableChild(list)
        val rx = px + listW + 20
        val rw = pw - listW - 30
        val sel = current()
        val canEdit = ClientState.canEdit && sel != null
        val nameField = TextFieldWidget(textRenderer, rx, py + 128, rw - 58, 16, Text.empty())
        nameField.setMaxLength(ClientState.maxName)
        nameField.text = renameText
        nameField.setEditable(canEdit)
        nameField.setChangedListener { renameText = it }
        addDrawableChild(nameField)
        val rename = FlatButton(rx + rw - 54, py + 127, 54, 18, "Rename") { send("rename", "name" to renameText) }
        rename.active = canEdit
        addDrawableChild(rename)
        val half = rw / 2 - 2
        val by = py + 150
        fun button(col: Int, row: Int, label: String, enabled: Boolean, accent: Boolean = false, danger: Boolean = false, action: () -> Unit) {
            val b = FlatButton(rx + col * (half + 4), by + row * 21, half, 18, label, accent, danger) { action() }
            b.active = enabled
            addDrawableChild(b)
        }
        button(0, 0, "Edit", sel != null && ClientState.selectedData != null, true) {
            client?.setScreen(NpcEditorScreen("edit"))
        }
        button(1, 0, "Teleport", canEdit) {
            send("teleport")
            client?.setScreen(null)
        }
        button(0, 1, "Duplicate", canEdit) { send("duplicate") }
        button(1, 1, "Respawn", canEdit && sel?.disabled == false) { send("spawn") }
        button(0, 2, if (sel?.disabled == true) "Enable" else "Disable", canEdit) { send("toggle") }
        button(1, 2, "Reset config", canEdit, danger = true) {
            client?.setScreen(ConfirmScreen({ yes ->
                if (yes) send("resetconfig")
                client?.setScreen(this)
            }, Text.literal("Reset configuration?"), Text.literal("All settings except name, class and position return to defaults.")))
        }
        button(0, 3, "Save as template", canEdit && ClientState.selectedData?.id == ClientState.selected) {
            ClientState.selectedData?.let { client?.setScreen(TemplateSaveScreen(this, it.toNbt(), it.displayName)) }
        }
        button(1, 3, "Delete", ClientState.canDelete && sel != null, danger = true) {
            val name = sel?.name ?: ""
            client?.setScreen(ConfirmScreen({ yes ->
                if (yes) send("delete")
                client?.setScreen(this)
            }, Text.literal("Delete NPC?"), Text.literal("This permanently deletes \"$name\" and removes it from the world.")))
        }
        val thirdW = rw / 3 - 2
        val groupReady = ClientState.canEdit && selectedGroup().isNotEmpty()
        val groupLabels = listOf("Group on" to "enable", "Group off" to "disable", "Respawn all" to "respawn")
        for ((i, g) in groupLabels.withIndex()) {
            val b = FlatButton(rx + i * (thirdW + 3), by + 4 * 21, thirdW, 18, g.first, tip = "Applies to every NPC in the chosen group") {
                send("groupaction", "group" to selectedGroup(), "op" to g.second)
            }
            b.active = groupReady
            addDrawableChild(b)
        }
        addDrawableChild(FlatButton(px + 10, py + ph - 26, 60, 18, "Back") { close() })
    }

    override fun close() {
        client?.setScreen(parent)
    }

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        Ui.frame(context, width, height, px, py, pw, ph)
        context.drawText(textRenderer, "NPC MANAGEMENT", px + 10, py + 10, p.accent, false)
        val count = "${visible().size} / ${ClientState.npcs.size} NPCs"
        context.drawText(textRenderer, count, px + pw - 10 - textRenderer.getWidth(count), py + 10, p.muted, false)
        val rx = px + 190
        val s = current()
        if (s == null) {
            context.drawText(textRenderer, "Select an NPC.", rx, py + 32, p.muted, false)
        } else {
            val data = ClientState.selectedData?.takeIf { it.id == s.id }
            val rows = listOf(
                s.name to p.accent,
                "Id: ${s.id}" to p.text,
                "Class: ${Ui.prettyClass(s.npcClass)}" to p.text,
                "At: ${s.dimension.substringAfter(':')} ${s.x.toInt()}, ${s.y.toInt()}, ${s.z.toInt()}" to p.text,
                "Trainer: " + (if (s.trainer) "yes" + (data?.let { " (${it.trainer.team.size} Pokémon)" } ?: "") else "no") to p.text,
                "Template: " + s.template.ifBlank { "none" } to p.muted,
                "Owner: " + s.owner.ifBlank { "unknown" } + (data?.let { "  ·  rev ${it.revision}" } ?: "") to p.muted,
                "Status: " + (if (s.disabled) "disabled" else if (s.loaded) "spawned" else "not spawned") + (if (s.group.isNotBlank()) "  ·  group ${s.group}" else "") to p.muted
            )
            for ((i, r) in rows.withIndex()) {
                context.drawText(textRenderer, textRenderer.trimToWidth(r.first, pw - 200), rx, py + 30 + i * 11, r.second, false)
            }
        }
        Ui.toast(context, textRenderer, px + 190, py + 117, pw - 200)
    }
}

class TransferScreen(private val parent: Screen) : Screen(Text.literal("Import / Export")), StateListener {
    private var chosen = ""
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0

    override fun shouldPause() = false

    private fun send(action: String, key: String = "id", value: String = ClientState.selected) {
        val nbt = NbtCompound()
        nbt.putString(key, value)
        ClientPlayNetworking.send(ActionPayload(action, nbt))
    }

    override fun onState() {
        clearAndInit()
    }

    override fun init() {
        pw = min(width - 16, 420)
        ph = min(height - 16, 250)
        px = (width - pw) / 2
        py = (height - ph) / 2
        send("listfiles")
        val listW = 190
        val list = ListPanel(px + 10, py + 46, listW, ph - 46 - 34) { key ->
            chosen = key
            clearAndInit()
        }
        list.entries = ClientState.files.map { ListPanel.Entry(it, it.substringAfter('/'), it.substringBefore('/')) }
        list.selectedKey = chosen
        addDrawableChild(list)
        val rx = px + listW + 20
        val rw = pw - listW - 30
        val canEdit = ClientState.canEdit
        val admin = ClientState.perm >= 3
        val hasNpc = ClientState.selected.isNotBlank()
        fun button(row: Int, label: String, enabled: Boolean, accent: Boolean = false, action: () -> Unit) {
            val b = FlatButton(rx, py + 46 + row * 24, rw, 20, label, accent) { action() }
            b.active = enabled
            addDrawableChild(b)
        }
        button(0, "Export selected NPC", canEdit && hasNpc) { send("export") }
        button(1, "Export as datapack (trainer)", admin && hasNpc) { send("exportdatapack") }
        button(2, "Create backup now", admin) { ClientPlayNetworking.send(ActionPayload("backup", NbtCompound())) }
        button(3, "Import selected file", admin && chosen.isNotBlank(), true) { send("import", "path", chosen) }
        button(4, "Refresh file list", true) { send("listfiles") }
        addDrawableChild(FlatButton(px + pw - 70, py + ph - 26, 60, 18, "Back") { close() })
    }

    override fun close() {
        client?.setScreen(parent)
    }

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        Ui.frame(context, width, height, px, py, pw, ph)
        context.drawText(textRenderer, "IMPORT / EXPORT", px + 10, py + 10, p.accent, false)
        context.drawText(textRenderer, "Files in the server's config/npceditor folder", px + 10, py + 30, p.muted, false)
        val rx = px + 210
        val sel = ClientState.npcs.firstOrNull { it.id == ClientState.selected }
        context.drawText(textRenderer, "Selected NPC: " + (sel?.name ?: "none"), rx, py + 30, p.muted, false)
        Ui.toast(context, textRenderer, px + 10, py + ph - 22, pw - 100)
    }
}
