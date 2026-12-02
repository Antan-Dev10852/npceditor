package antan.npceditor.client.gui

import antan.npceditor.client.ClientCatalog
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.gui.screen.Screen
import net.minecraft.client.gui.widget.TextFieldWidget
import net.minecraft.text.Text
import net.minecraft.util.Formatting
import kotlin.math.min

class PickerScreen(
    private val parent: Screen,
    private val heading: String,
    private val speciesMode: Boolean,
    private val values: List<String>,
    private val onPick: (String) -> Unit
) : Screen(Text.literal(heading)) {
    private val types = listOf(
        "any", "normal", "fire", "water", "electric", "grass", "ice", "fighting", "poison", "ground",
        "flying", "psychic", "bug", "rock", "ghost", "dragon", "dark", "steel", "fairy"
    )
    private var typeIndex = 0
    private var generation = 0
    private var filter = ""
    private var panel: ListPanel? = null
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0

    override fun shouldPause() = false

    private fun entries(): List<ListPanel.Entry> {
        if (!speciesMode) return values.map { ListPanel.Entry(it, Ui.prettyClass(it), it.substringBefore(':', "")) }
        val type = types[typeIndex]
        return ClientCatalog.species
            .filter { (type == "any" || type in it.types) && (generation == 0 || it.generation == generation) }
            .map { ListPanel.Entry(it.id, it.name, "#" + it.dex.toString().padStart(4, '0')) }
    }

    override fun init() {
        pw = min(width - 16, 300)
        ph = min(height - 16, 260)
        px = (width - pw) / 2
        py = (height - ph) / 2
        val search = TextFieldWidget(textRenderer, px + 10, py + 28, pw - 20, 16, Text.empty())
        search.setMaxLength(32)
        search.text = filter
        search.setPlaceholder(Text.literal(if (speciesMode) "Name or Pokédex number" else "Search").formatted(Formatting.DARK_GRAY))
        val list = ListPanel(px + 10, py + (if (speciesMode) 70 else 50), pw - 20, ph - (if (speciesMode) 70 else 50) - 34) { key ->
            onPick(key)
            client?.setScreen(parent)
        }
        list.entries = entries()
        if (speciesMode) list.icons = { e -> antan.npceditor.client.Sprites.resolve(e.key, "", emptyList(), "", false) }
        list.filter = filter
        search.setChangedListener {
            filter = it
            list.filter = it
        }
        addDrawableChild(search)
        if (speciesMode) {
            addDrawableChild(FlatButton(px + 10, py + 48, (pw - 24) / 2, 18, "Type: " + types[typeIndex].replaceFirstChar { it.uppercase() }) {
                typeIndex = (typeIndex + 1) % types.size
                clearAndInit()
            })
            addDrawableChild(FlatButton(px + 14 + (pw - 24) / 2, py + 48, (pw - 24) / 2, 18, if (generation == 0) "Generation: any" else "Generation: $generation") {
                generation = (generation + 1) % 10
                clearAndInit()
            })
        }
        addDrawableChild(list)
        panel = list
        addDrawableChild(FlatButton(px + pw - 70, py + ph - 26, 60, 18, "Cancel") { client?.setScreen(parent) })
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
        if (speciesMode && ClientCatalog.species.isEmpty()) {
            context.drawText(textRenderer, "Loading Pokémon list…", px + 10, py + 80, p.muted, false)
        }
    }
}
