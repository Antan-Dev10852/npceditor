package antan.npceditor.client.gui

import antan.npceditor.client.ClientState
import antan.npceditor.data.TeamStage
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.gui.screen.Screen
import net.minecraft.client.gui.widget.TextFieldWidget
import net.minecraft.text.Text
import net.minecraft.util.Formatting
import kotlin.math.min

class StageScreen(
    private val parent: Screen,
    private val stages: MutableList<TeamStage>,
    private val canEdit: Boolean
) : Screen(Text.literal("Stages")) {
    private var index = 0
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0

    override fun shouldPause() = false

    private fun addField(y: Int, value: String, hint: String, onChange: (String) -> Unit) {
        val f = TextFieldWidget(textRenderer, px + 80, y, pw - 90, 16, Text.empty())
        f.setMaxLength(ClientState.maxDialogue)
        f.text = value
        f.setPlaceholder(Text.literal(hint).formatted(Formatting.DARK_GRAY))
        f.setEditable(canEdit)
        f.setChangedListener(onChange)
        addDrawableChild(f)
    }

    override fun init() {
        pw = min(width - 16, 380)
        ph = 190
        px = (width - pw) / 2
        py = (height - ph) / 2
        if (stages.isEmpty()) {
            close()
            return
        }
        if (index >= stages.size) index = 0
        val st = stages[index]
        addDrawableChild(FlatButton(px + 10, py + 28, pw - 20, 18, "Stage ${index + 2}: ${st.minWins}+ wins or encounters (click to switch)") {
            index = (index + 1) % stages.size
            clearAndInit()
        })
        val appearance = FlatButton(px + 10, py + 52, pw - 70, 18, "Appearance: " + (if (st.npcClass.isBlank()) "default" else Ui.prettyClass(st.npcClass))) {
            client?.setScreen(PickerScreen(this, "Choose an NPC class", false, ClientState.classes) { st.npcClass = it })
        }
        appearance.active = canEdit && ClientState.classes.isNotEmpty()
        addDrawableChild(appearance)
        val reset = FlatButton(px + pw - 54, py + 52, 44, 18, "Reset") {
            st.npcClass = ""
            clearAndInit()
        }
        reset.active = canEdit && st.npcClass.isNotBlank()
        addDrawableChild(reset)
        addField(py + 78, st.greeting, "Blank uses the normal greeting") { st.greeting = it }
        addField(py + 100, st.playerWins, "Blank uses the normal line") { st.playerWins = it }
        addField(py + 122, st.playerLoses, "Blank uses the normal line") { st.playerLoses = it }
        addDrawableChild(FlatButton(px + pw - 70, py + ph - 26, 60, 18, "Done", accent = true) { close() })
    }

    override fun close() {
        client?.setScreen(parent)
    }

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        Ui.frame(context, width, height, px, py, pw, ph)
        context.drawText(textRenderer, "STAGE APPEARANCE AND DIALOGUE", px + 10, py + 10, p.accent, false)
        context.drawText(textRenderer, "Greeting", px + 10, py + 82, p.muted, false)
        context.drawText(textRenderer, "You win", px + 10, py + 104, p.muted, false)
        context.drawText(textRenderer, "You lose", px + 10, py + 126, p.muted, false)
        context.drawText(textRenderer, "The look changes when a player starts the battle.", px + 10, py + ph - 22, p.muted, false)
    }
}
