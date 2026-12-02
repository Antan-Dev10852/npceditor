package antan.npceditor.client.gui

import antan.npceditor.client.ClientCatalog
import antan.npceditor.client.ClientState
import antan.npceditor.client.ClientItems
import antan.npceditor.client.DraftRecovery
import antan.npceditor.client.Lang
import antan.npceditor.client.SkinPreview
import antan.npceditor.client.Sprites
import antan.npceditor.data.SkinData
import net.minecraft.entity.attribute.EntityAttributes
import org.joml.Quaternionf
import org.joml.Vector3f
import org.lwjgl.glfw.GLFW
import antan.npceditor.client.ClipSection
import antan.npceditor.client.ConfigClipboard
import antan.npceditor.client.StateListener
import antan.npceditor.cobblemon.CobblemonBridge
import antan.npceditor.data.MovementType
import antan.npceditor.data.ChoiceAction
import antan.npceditor.data.DialogueChoice
import antan.npceditor.data.DialogueNode
import antan.npceditor.data.LevelMode
import antan.npceditor.data.RematchMode
import antan.npceditor.data.Requirement
import antan.npceditor.data.RewardEntry
import antan.npceditor.data.RewardTrigger
import antan.npceditor.data.RewardType
import antan.npceditor.data.ScheduleMode
import antan.npceditor.data.ScheduleSlot
import antan.npceditor.data.Waypoint
import antan.npceditor.data.WeatherCondition
import antan.npceditor.data.TeamStage
import antan.npceditor.data.NpcData
import antan.npceditor.data.PokemonSlot
import antan.npceditor.data.ShowdownFormat
import antan.npceditor.network.ActionPayload
import antan.npceditor.service.NpcApplier
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.gui.DrawContext
import net.minecraft.client.gui.screen.ConfirmScreen
import net.minecraft.client.gui.screen.Screen
import net.minecraft.client.gui.screen.ingame.InventoryScreen
import net.minecraft.client.gui.widget.ClickableWidget
import net.minecraft.client.gui.widget.TextFieldWidget
import net.minecraft.entity.LivingEntity
import net.minecraft.nbt.NbtCompound
import net.minecraft.text.Text
import net.minecraft.util.Formatting
import kotlin.math.max
import kotlin.math.min

class NpcEditorScreen(private val startMode: String) : Screen(Text.literal("NPC Editor")), StateListener {
    enum class Tab(val label: String, val locked: String? = null) {
        DASHBOARD("Dashboard"),
        OVERVIEW("Overview"),
        APPEARANCE("Appearance"),
        BEHAVIOR("Behavior"),
        ADVANCED("Advanced"),
        DIALOGUE("Dialogue"),
        TRAINER("Trainer Settings"),
        TEAM("Pokémon Team"),
        REWARDS("Rewards"),
        REQUIREMENTS("Requirements"),
        PROGRESSION("Progression"),
        SYSTEMS("Systems")
    }

    private data class Label(val x: Int, val y: Int, val text: String)

    private var tab = Tab.DASHBOARD
    private var draft = NpcData()
    private var isNew = false
    private var moveNow = false
    private var started = false
    private var indicatorY = -1f
    private var px = 0
    private var py = 0
    private var pw = 0
    private var ph = 0
    private var sideW = 100
    private var footerH = 24
    private var cx = 0
    private var cy = 0
    private var cw = 0
    private var ch = 0
    private val labels = mutableListOf<Label>()
    private val lines = mutableListOf<Label>()
    private var previewRect: IntArray? = null
    private var previewEntity: LivingEntity? = null
    private var previewKey = ""
    private var classPanel: ListPanel? = null
    private var dashPanel: ListPanel? = null
    private var slotIndex = 0
    private var teamPage = 0
    private var chipRect: IntArray? = null
    private var dialoguePage = 0
    private var nodeIndex = 0
    private var rewardIndex = 0
    private var stageIndex = 0
    private var clipSection = ClipSection.APPEARANCE
    private var systemsPage = 0
    private var rewardTarget = 0
    private var slotHour = 12
    private var appearancePage = 0
    private var skinSource = "player"
    private var skinInput = ""
    private var previewYaw = 25f
    private var previewZoom = 1f
    private var dragging = false
    private var previewIsLive = false
    private var slotSpriteRect: IntArray? = null
    private var issueCache: List<Issue> = emptyList()
    private var issueStamp = 0L
    private var dirtyNow = false
    private var advancedPage = 0
    private var classBeforeSkin = ""
    private var skinFlatPos: IntArray? = null
    private var evPreset = 0
    private var baseline: NbtCompound? = null
    private val undoStack = ArrayDeque<NbtCompound>()
    private val redoStack = ArrayDeque<NbtCompound>()
    private var lastSnapshot: NbtCompound? = null
    private var openAnim = 0f
    private var tabAnim = 1f
    private var lastFrame = 0L
    private var builtTab: Tab? = null

    override fun shouldPause() = false

    private fun layout() {
        val p = Ui.p
        pw = min(width - 16, p.maxWidth)
        ph = min(height - 16, p.maxHeight)
        px = (width - pw) / 2
        py = (height - ph) / 2
        cx = px + sideW + 8
        cy = py + 28
        cw = pw - sideW - 16
        ch = ph - 28 - footerH - 6
    }

    override fun init() {
        DraftRecovery.clear()
        layout()
        if (!started) {
            started = true
            Sprites.reset()
            Lang.clear()
            when (startMode) {
                "new" -> beginNew(ClientState.hint)
                "edit" -> beginEdit()
                "template" -> beginFromTemplate()
                else -> tab = Tab.DASHBOARD
            }
        }
        rebuild()
    }

    override fun onState() {
        ClientState.skinResult?.let { r ->
            if (r.ok) {
                draft.skin.png = r.png
                draft.skin.slim = r.slim
                draft.skin.source = r.source
                draft.skin.reference = r.reference
                draft.skin.enabled = true
                useSkinClass()
                previewKey = ""
            }
            ClientState.skinResult = null
        }
        if (ClientState.saved) {
            ClientState.selectedData?.let {
                draft = it.copy()
                isNew = false
                moveNow = false
                markClean()
            }
        }
        rebuild()
    }

    private fun beginNew(hint: NbtCompound?) {
        draft = ClientState.defaults.copy()
        if (hint != null) {
            draft.dimension = hint.getString("dimension")
            draft.x = hint.getDouble("x")
            draft.y = hint.getDouble("y")
            draft.z = hint.getDouble("z")
            draft.yaw = hint.getFloat("yaw")
        }
        isNew = true
        moveNow = false
        tab = Tab.OVERVIEW
        markClean()
    }

    private fun beginFromTemplate() {
        val t = ClientState.templateDraft
        if (t == null) {
            tab = Tab.DASHBOARD
            return
        }
        draft = t.copy()
        val d = ClientState.defaults
        draft.dimension = d.dimension
        draft.x = d.x
        draft.y = d.y
        draft.z = d.z
        draft.yaw = d.yaw
        draft.pitch = 0f
        draft.id = ""
        isNew = true
        moveNow = false
        tab = if (draft.trainer.enabled && draft.trainer.team.isEmpty()) Tab.TEAM else Tab.OVERVIEW
        ClientState.templateDraft = null
        markClean()
    }

    private fun beginEdit() {
        val data = ClientState.selectedData ?: return
        draft = data.copy()
        isNew = false
        moveNow = false
        tab = Tab.OVERVIEW
        markClean()
    }

    private fun send(action: String, nbt: NbtCompound = NbtCompound()) {
        ClientPlayNetworking.send(ActionPayload(action, nbt))
    }

    private fun sendId(action: String, id: String) {
        val nbt = NbtCompound()
        nbt.putString("id", id)
        send(action, nbt)
    }

    private fun toast(text: String, error: Boolean) {
        ClientState.message = text
        ClientState.messageError = error
        ClientState.messageTime = System.currentTimeMillis()
    }

    private fun save(spawn: Boolean) {
        if (!ClientState.canEdit) return
        val issues = DraftValidator.check(draft, isNew)
        if (issues.any { it.error }) {
            client?.setScreen(ValidationScreen(this, issues, ::jumpTo) { doSave(spawn) })
            return
        }
        doSave(spawn)
    }

    private fun doSave(spawn: Boolean) {
        if (!ClientState.canEdit) return
        if (draft.displayName.isBlank()) {
            toast("The NPC needs a name.", true)
            return
        }
        val nbt = draft.toNbt()
        nbt.putBoolean("moveNow", moveNow)
        nbt.putBoolean("spawnNow", spawn)
        send("save", nbt)
    }

    fun jumpTo(target: Tab) {
        tab = target
    }

    override fun removed() {
        if (tab != Tab.DASHBOARD && dirty()) DraftRecovery.store(draft.toNbt(), isNew)
        super.removed()
    }

    private fun markClean() {
        DraftRecovery.clear()
        baseline = draft.toNbt()
        lastSnapshot = baseline
        undoStack.clear()
        redoStack.clear()
    }

    private fun dirty(): Boolean {
        val b = baseline ?: return false
        return ClientState.canEdit && draft.toNbt() != b
    }

    private fun snapshot() {
        val now = draft.toNbt()
        val last = lastSnapshot
        if (last != null && last != now) {
            undoStack.addLast(last)
            if (undoStack.size > 60) undoStack.removeFirst()
            redoStack.clear()
        }
        lastSnapshot = now
    }

    private fun undo() {
        snapshot()
        if (undoStack.isEmpty()) return
        redoStack.addLast(draft.toNbt())
        draft = NpcData.fromNbt(undoStack.removeLast())
        lastSnapshot = draft.toNbt()
        rebuild()
    }

    private fun redo() {
        snapshot()
        if (redoStack.isEmpty()) return
        undoStack.addLast(draft.toNbt())
        draft = NpcData.fromNbt(redoStack.removeLast())
        lastSnapshot = draft.toNbt()
        rebuild()
    }

    private fun ease(t: Float): Float {
        val k = 1f - t.coerceIn(0f, 1f)
        return 1f - k * k * k
    }

    private fun switchTab(delta: Int) {
        val all = Tab.entries
        tab = all[(all.indexOf(tab) + delta).mod(all.size)]
        rebuild()
    }

    private fun openItemPicker(onPick: (String) -> Unit) {
        client?.setScreen(PickerScreen(this, "Choose an item", false, ClientItems.ids()) { onPick(it) })
    }

    private fun tabHint(t: Tab): String = when (t) {
        Tab.DASHBOARD -> "Your NPCs, templates and tools"
        Tab.OVERVIEW -> "Name, title and nameplate"
        Tab.APPEARANCE -> "Model, player skin, size and effects"
        Tab.BEHAVIOR -> "Movement, paths and physics"
        Tab.ADVANCED -> "Identifier, flags, position and clipboard"
        Tab.DIALOGUE -> "Battle lines and branching conversations"
        Tab.TRAINER -> "Battle format, levels and scaling"
        Tab.TEAM -> "Pokémon team, stages and Showdown import"
        Tab.REWARDS -> "Items, badges and commands"
        Tab.REQUIREMENTS -> "Conditions to battle this trainer"
        Tab.PROGRESSION -> "Rematches, cooldowns and rival stages"
        Tab.SYSTEMS -> "Tournaments, schedules and groups"
    }

    private fun tabColor(t: Tab): Int = when (t) {
        Tab.DASHBOARD, Tab.OVERVIEW, Tab.APPEARANCE, Tab.BEHAVIOR, Tab.ADVANCED -> Ui.p.secondary
        Tab.SYSTEMS -> Ui.blend(Ui.p.secondary, Ui.p.accent, 0.5f)
        else -> Ui.p.accent
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (hasControlDown()) {
            when (keyCode) {
                GLFW.GLFW_KEY_PAGE_DOWN -> {
                    switchTab(1)
                    return true
                }
                GLFW.GLFW_KEY_PAGE_UP -> {
                    switchTab(-1)
                    return true
                }
                GLFW.GLFW_KEY_S -> if (tab != Tab.DASHBOARD && ClientState.canEdit) {
                    save(hasShiftDown())
                    return true
                }
            }
        }
        if (hasControlDown() && tab != Tab.DASHBOARD) {
            when (keyCode) {
                GLFW.GLFW_KEY_Z -> {
                    if (hasShiftDown()) redo() else undo()
                    return true
                }
                GLFW.GLFW_KEY_Y -> {
                    redo()
                    return true
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun close() {
        if (tab != Tab.DASHBOARD && dirty()) {
            client?.setScreen(ConfirmScreen({ yes ->
                if (yes) {
                    DraftRecovery.clear()
                    client?.setScreen(null)
                } else {
                    client?.setScreen(this)
                }
            }, Text.literal("Discard changes?"), Text.literal("This NPC has unsaved changes.")))
        } else {
            client?.setScreen(null)
        }
    }

    private fun rebuild() {
        snapshot()
        if (builtTab != tab) {
            builtTab = tab
            if (Ui.p.animations) tabAnim = 0f
        }
        clearChildren()
        labels.clear()
        lines.clear()
        previewRect = null
        classPanel = null
        dashPanel = null
        chipRect = null
        slotSpriteRect = null
        skinFlatPos = null
        if (!ClientCatalog.requested) {
            ClientCatalog.requested = true
            send("catalog")
        }
        when (tab) {
            Tab.DASHBOARD -> buildDashboard()
            Tab.OVERVIEW -> buildOverview()
            Tab.APPEARANCE -> buildAppearance()
            Tab.BEHAVIOR -> buildBehavior()
            Tab.ADVANCED -> buildAdvanced()
            Tab.DIALOGUE -> buildDialogue()
            Tab.TRAINER -> buildTrainer()
            Tab.TEAM -> buildTeam()
            Tab.REWARDS -> buildRewards()
            Tab.REQUIREMENTS -> buildRequirements()
            Tab.PROGRESSION -> buildProgression()
            Tab.SYSTEMS -> buildSystems()
            else -> Unit
        }
        buildFooter()
    }

    private fun buildFooter() {
        val fy = py + ph - footerH
        var right = px + pw - 8
        val bh = 18
        fun place(label: String, w: Int, accent: Boolean, action: () -> Unit, active: Boolean = true) {
            right -= w
            val b = addDrawableChild(FlatButton(right, fy, w, bh, label, accent) { action() })
            b.active = active
            right -= 6
        }
        place("Close", 50, false, { close() })
        if (tab != Tab.DASHBOARD && tab.locked == null) {
            val undoBtn = FlatButton(px + 6, py + ph - footerH - 24, 42, 16, "Undo", tip = "Ctrl+Z") { undo() }
            undoBtn.active = ClientState.canEdit && (undoStack.isNotEmpty() || (lastSnapshot != null && lastSnapshot != draft.toNbt()))
            addDrawableChild(undoBtn)
            val redoBtn = FlatButton(px + 52, py + ph - footerH - 24, 42, 16, "Redo", tip = "Ctrl+Y") { redo() }
            redoBtn.active = ClientState.canEdit && redoStack.isNotEmpty()
            addDrawableChild(redoBtn)
        }
        if (tab != Tab.DASHBOARD && tab.locked == null) {
            place("Dashboard", 64, false, {
                tab = Tab.DASHBOARD
                rebuild()
            })
            place("Save & Spawn", 80, false, { save(true) }, ClientState.canEdit)
            place("Check", 46, false, { client?.setScreen(ValidationScreen(this, DraftValidator.check(draft, isNew), ::jumpTo, null)) })
            place("Save", 44, true, { save(false) }, ClientState.canEdit)
        }
    }

    private fun label(x: Int, y: Int, text: String) {
        labels.add(Label(x, y, text))
    }

    private fun field(
        x: Int,
        y: Int,
        w: Int,
        value: String,
        max: Int,
        hint: String = "",
        editable: Boolean = true,
        onChange: (String) -> Unit
    ): TextFieldWidget {
        val f = TextFieldWidget(textRenderer, x, y, w, 16, Text.empty())
        f.setMaxLength(max)
        f.text = value
        f.setPlaceholder(Text.literal(hint).formatted(Formatting.DARK_GRAY))
        f.setEditable(editable && ClientState.canEdit)
        f.setChangedListener(onChange)
        return addDrawableChild(f)
    }

    private fun toggle(x: Int, y: Int, w: Int, text: String, value: Boolean, tip: String? = null, onChange: (Boolean) -> Unit): ToggleWidget {
        val t = ToggleWidget(x, y, w, 16, text, value, tip, onChange)
        t.active = ClientState.canEdit
        return addDrawableChild(t)
    }

    private fun formRow(i: Int) = cy + i * 22

    private fun buildOverview() {
        val fw = cw - 128
        val lw = 62
        val limits = ClientState
        label(cx, formRow(0) + 4, "Name")
        field(cx + lw, formRow(0), fw - lw, draft.displayName, limits.maxName, "Display name") { draft.displayName = it }
        label(cx, formRow(1) + 4, "Title")
        field(cx + lw, formRow(1), fw - lw, draft.title, limits.maxTitle, "Optional subtitle") { draft.title = it }
        label(cx, formRow(2) + 4, "Description")
        field(cx + lw, formRow(2), fw - lw, draft.description, limits.maxDescription, "Optional notes") { draft.description = it }
        toggle(cx, formRow(3), fw, "Show nameplate", draft.nameVisible, "Show the name above the NPC") { draft.nameVisible = it }
        label(cx, formRow(4) + 4, "Name color")
        field(cx + lw, formRow(4), fw - lw, draft.nameColor, 16, "white or #RRGGBB") { draft.nameColor = it }
        toggle(cx, formRow(5), fw / 2 - 2, "Bold", draft.nameBold) { draft.nameBold = it }
        toggle(cx + fw / 2 + 2, formRow(5), fw / 2 - 2, "Italic", draft.nameItalic) { draft.nameItalic = it }
        previewRect = intArrayOf(cx + fw + 8, cy, 120, ch - 6)
    }

    private fun buildAppearance() {
        val halfW = cw / 2 - 2
        addDrawableChild(FlatButton(cx, cy, halfW, 16, "Model", accent = appearancePage == 0) {
            appearancePage = 0
            rebuild()
        })
        addDrawableChild(FlatButton(cx + halfW + 4, cy, halfW, 16, "Player skin", accent = appearancePage == 1) {
            appearancePage = 1
            rebuild()
        })
        if (appearancePage == 1) {
            buildSkinPage()
            return
        }
        val top = cy + 20
        val listW = 118
        val search = TextFieldWidget(textRenderer, cx, top, listW, 16, Text.empty())
        search.setPlaceholder(Text.literal("Search classes").formatted(Formatting.DARK_GRAY))
        val panel = ListPanel(cx, top + 20, listW, ch - 44) { key ->
            if (ClientState.canEdit) {
                draft.npcClass = key
            }
        }
        panel.entries = ClientState.classes.map {
            ListPanel.Entry(it, Ui.prettyClass(it), if (it.startsWith("cobblemon:")) "" else it.substringBefore(':'))
        }
        panel.selectedKey = draft.npcClass
        search.setChangedListener { panel.filter = it }
        addDrawableChild(search)
        addDrawableChild(panel)
        classPanel = panel
        val rx = cx + listW + 8
        val rw = cw - listW - 8
        val base = cy + ch - 72
        previewRect = intArrayOf(rx, top, rw, base - top - 4)
        label(rx, base + 4, "Aspects")
        field(rx + 48, base, rw - 48, draft.aspects.joinToString(","), 256, "comma separated") { value ->
            draft.aspects = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        }
        val slider = ValueSlider(
            rx, base + 22, rw, 16, "Scale", ClientState.minScale.toDouble(), ClientState.maxScale.toDouble(),
            draft.scale.toDouble(), 2, "Size multiplier of the NPC"
        ) { draft.scale = it.toFloat() }
        slider.active = ClientState.canEdit
        addDrawableChild(slider)
        toggle(rx, base + 42, rw / 2 - 2, "Glowing", draft.glowing, "Adds a glowing outline") { draft.glowing = it }
        toggle(rx + rw / 2 + 2, base + 42, rw / 2 - 2, "Invisible", draft.invisible, "Hides the NPC model") { draft.invisible = it }
    }

    private fun skinPresetClass(): String {
        val classes = ClientState.classes
        return classes.firstOrNull { it == "cobblemon:standard" }
            ?: classes.firstOrNull { it.substringAfter(':').contains("standard", true) }
            ?: classes.firstOrNull { it.substringAfter(':').contains("player", true) }
            ?: ""
    }

    private fun useSkinClass() {
        val preset = skinPresetClass()
        if (preset.isNotBlank() && draft.npcClass != preset) {
            classBeforeSkin = draft.npcClass
            draft.npcClass = preset
            draft.aspects = mutableListOf()
            previewKey = ""
            toast("Switched to the player-model class " + Ui.prettyClass(preset) + ".", false)
        }
    }

    private fun restoreSkinClass() {
        if (classBeforeSkin.isNotBlank() && draft.npcClass == skinPresetClass()) {
            draft.npcClass = classBeforeSkin
            draft.aspects = mutableListOf()
            previewKey = ""
        }
        classBeforeSkin = ""
    }

    private fun drawSkinFlat(context: DrawContext) {
        val pos = skinFlatPos ?: return
        val s = draft.skin
        if (!s.enabled || s.png.isEmpty()) return
        SkinPreview.drawFront(context, s.png, pos[0], pos[1], 2, s.slim)
    }

    private fun buildSkinPage() {
        val s = draft.skin
        val edit = ClientState.canEdit
        val lw = cw - 130
        previewRect = intArrayOf(cx + lw + 8, cy + 22, 122, ch - 26)
        val top = cy + 22
        toggle(cx, top, lw, "Use a player skin", s.enabled, "Renders the NPC with a standard player model") {
            s.enabled = it
            if (it) useSkinClass() else restoreSkinClass()
            previewKey = ""
            rebuild()
        }
        val sources = listOf("player" to "Player name", "skindex" to "Skindex link or id", "url" to "Image link")
        val index = sources.indexOfFirst { it.first == skinSource }.coerceAtLeast(0)
        cycleButton(cx, top + 22, lw, "Source: " + sources[index].second, "Where the skin comes from") {
            skinSource = sources[(index + 1) % sources.size].first
            rebuild()
        }
        val hint = when (skinSource) {
            "player" -> "Minecraft username"
            "skindex" -> "minecraftskins.com link or skin id"
            else -> "https link to a 64x64 PNG"
        }
        var fetchButton: FlatButton? = null
        field(cx, top + 44, lw - 54, skinInput, 300, hint) {
            skinInput = it
            fetchButton?.active = edit && it.isNotBlank()
        }
        fetchButton = smallButton(cx + lw - 50, top + 43, 50, "Fetch", edit && skinInput.isNotBlank(), "Download and store the skin on the server", true) {
            val nbt = NbtCompound()
            nbt.putString("source", skinSource)
            nbt.putString("value", skinInput.trim())
            send("fetchskin", nbt)
            toast("Fetching the skin…", false)
        }
        toggle(cx, top + 66, lw, "Slim arms (Alex model)", s.slim, "Use the slim player model") { s.slim = it }
        smallButton(cx, top + 88, lw / 2 - 2, "Clear skin", edit && s.png.isNotEmpty(), "Remove the loaded skin", false, true) {
            draft.skin = SkinData()
            restoreSkinClass()
            previewKey = ""
            rebuild()
        }
        skinFlatPos = intArrayOf(cx + lw - 22, top + 84)
        val status = if (s.png.isEmpty()) "No skin loaded." else "Loaded " + (if (s.reference.isBlank()) "skin" else s.reference.take(28)) + " (" + (s.png.size / 1024 + 1) + " KB)"
        lines.add(Label(cx + 2, top + 152, status))
        lines.add(Label(cx + 2, top + 164, "The class switches to a player-model preset."))
        lines.add(Label(cx + 2, top + 176, "Save the NPC to apply the skin in the world."))
    }

    private fun buildBehavior() {
        val w = min(cw, 280)
        val edit = ClientState.canEdit
        val moveButton = FlatButton(cx, formRow(0), w, 18, "Movement: ${draft.movement.label}", tip = "Click to cycle movement types") {
            val all = MovementType.entries
            draft.movement = all[(all.indexOf(draft.movement) + 1) % all.size]
            rebuild()
        }
        moveButton.active = edit
        addDrawableChild(moveButton)
        lines.add(Label(cx + 2, formRow(0) + 22, draft.movement.description))
        val moving = draft.movement != MovementType.STATIONARY && draft.movement != MovementType.LOOK_AT_PLAYERS
        val speed = ValueSlider(
            cx, formRow(2), w, 16, "Walking speed", 0.0, ClientState.maxSpeed.toDouble(),
            draft.movementSpeed.toDouble(), 2, "Used by every walking movement type"
        ) { draft.movementSpeed = it.toFloat() }
        speed.active = edit && moving
        addDrawableChild(speed)
        when (draft.movement) {
            MovementType.LEASHED_WANDER -> {
                val radius = ValueSlider(cx, formRow(3), w, 16, "Radius", 1.0, 64.0, draft.wanderRadius.toDouble().coerceIn(1.0, 64.0), 0, "Blocks around the saved position") {
                    draft.wanderRadius = it.toInt()
                }
                radius.active = edit
                addDrawableChild(radius)
            }
            MovementType.PATH -> {
                val third = w / 3 - 2
                smallButton(cx, formRow(3), third, "Add point", edit && draft.waypoints.size < 16, "Add your current position as a waypoint", true) {
                    val player = client?.player
                    if (player != null) {
                        draft.waypoints.add(Waypoint(player.x, player.y, player.z))
                        rebuild()
                    }
                }
                smallButton(cx + third + 3, formRow(3), third, "Undo", edit && draft.waypoints.isNotEmpty(), "Remove the last waypoint") {
                    draft.waypoints.removeAt(draft.waypoints.size - 1)
                    rebuild()
                }
                smallButton(cx + (third + 3) * 2, formRow(3), third, "Clear", edit && draft.waypoints.isNotEmpty(), "Remove all waypoints", false, true) {
                    draft.waypoints.clear()
                    rebuild()
                }
                lines.add(Label(cx + 2, formRow(4) + 2, "Waypoints: ${draft.waypoints.size} / 16"))
                toggle(cx, formRow(4) + 12, w, "Loop path (off = back and forth)", draft.pathLoop) { draft.pathLoop = it }
                val pause = ValueSlider(cx, formRow(5) + 12, w, 16, "Pause (s)", 0.0, 60.0, draft.pathPauseSeconds.toDouble().coerceIn(0.0, 60.0), 0, "Wait time at each waypoint") {
                    draft.pathPauseSeconds = it.toInt()
                }
                pause.active = edit
                addDrawableChild(pause)
            }
            else -> Unit
        }
        val half = w / 2 - 2
        toggle(cx, formRow(7), half, "Pushable", draft.pushable, "Disables entity collision when off") { draft.pushable = it }
        toggle(cx + half + 4, formRow(7), half, "Gravity", draft.gravity) { draft.gravity = it }
    }

    private fun buildAdvanced() {
        val pages = listOf("General", "Position", "Tools")
        val pw3 = cw / 3 - 2
        for ((i, name) in pages.withIndex()) {
            addDrawableChild(FlatButton(cx + i * (pw3 + 3), cy, pw3, 16, name, accent = i == advancedPage) {
                advancedPage = i
                rebuild()
            })
        }
        when (advancedPage) {
            0 -> buildAdvancedGeneral()
            1 -> buildAdvancedPosition()
            else -> buildAdvancedTools()
        }
    }

    private fun advRow(i: Int) = cy + 24 + i * 22

    private fun buildAdvancedGeneral() {
        val lw = 70
        val half = cw / 2 - 2
        label(cx, advRow(0) + 4, "Identifier")
        field(cx + lw, advRow(0), min(cw - lw, 180), draft.id, ClientState.maxId, "auto-generated", isNew) { draft.id = it.lowercase() }
        toggle(cx, advRow(1), half, "Invulnerable", draft.invulnerable) { draft.invulnerable = it }
        toggle(cx + half + 4, advRow(1), half, "Persistent", draft.persistent, "Never despawns naturally") { draft.persistent = it }
        toggle(cx, advRow(2), half, "Auto respawn", draft.autoRespawn, "Respawn at the saved position if removed") { draft.autoRespawn = it }
        toggle(cx + half + 4, advRow(2), half, "Disabled", draft.disabled, "Removes the NPC from the world without deleting it") { draft.disabled = it }
        if (!isNew) {
            lines.add(Label(cx + 2, advRow(3) + 8, "Owner: " + draft.ownerName.ifBlank { "unknown" } + "   Revision: " + draft.revision))
            if (draft.template.isNotBlank()) lines.add(Label(cx + 2, advRow(3) + 20, "Created from template: " + draft.template))
        }
    }

    private fun buildAdvancedPosition() {
        val lw = 70
        val third = (cw - 8) / 3
        label(cx, advRow(0) + 4, "Dimension")
        field(cx + lw, advRow(0), min(cw - lw, 180), draft.dimension, 64, "minecraft:overworld") { draft.dimension = it }
        label(cx, advRow(1) + 2, "X / Y / Z")
        field(cx, advRow(1) + 12, third, fmt(draft.x), 16, "x") { v -> v.toDoubleOrNull()?.let { draft.x = it } }
        field(cx + third + 4, advRow(1) + 12, third, fmt(draft.y), 16, "y") { v -> v.toDoubleOrNull()?.let { draft.y = it } }
        field(cx + (third + 4) * 2, advRow(1) + 12, third, fmt(draft.z), 16, "z") { v -> v.toDoubleOrNull()?.let { draft.z = it } }
        label(cx, advRow(3) + 4, "Yaw / Pitch")
        field(cx + 66, advRow(3), third, fmt(draft.yaw.toDouble()), 12, "yaw") { v -> v.toFloatOrNull()?.let { draft.yaw = it } }
        field(cx + 66 + third + 4, advRow(3), third, fmt(draft.pitch.toDouble()), 12, "pitch") { v -> v.toFloatOrNull()?.let { draft.pitch = it } }
        smallButton(cx, advRow(4) + 4, third + 20, "Use my position", ClientState.canEdit, "Copy your current location and rotation", true) {
            val player = client?.player ?: return@smallButton
            draft.dimension = player.world.registryKey.value.toString()
            draft.x = player.x
            draft.y = player.y
            draft.z = player.z
            draft.yaw = player.yaw
            draft.pitch = 0f
            rebuild()
        }
        if (!isNew) {
            toggle(cx + third + 26, advRow(4) + 4, cw - third - 26, "Move NPC on save", moveNow, "Respawn the NPC at the position above") { moveNow = it }
        }
    }

    private fun buildAdvancedTools() {
        val avail = cw - 62
        val secW = avail / 2
        val btnW = (avail - secW - 8) / 2
        label(cx, advRow(0) + 4, "Clipboard")
        cycleButton(cx + 62, advRow(0), secW, "Section: " + clipSection.label, "Part of the configuration to copy or paste") {
            clipSection = ClipSection.entries[(clipSection.ordinal + 1) % ClipSection.entries.size]
            rebuild()
        }.active = true
        smallButton(cx + 62 + secW + 4, advRow(0), btnW, "Copy", true, ConfigClipboard.summary()) {
            ConfigClipboard.copy(clipSection, draft)
            toast("Copied " + clipSection.label + ".", false)
            rebuild()
        }
        smallButton(cx + 62 + secW + 8 + btnW, advRow(0), btnW, "Paste", ClientState.canEdit && ConfigClipboard.section != null, ConfigClipboard.summary()) {
            ConfigClipboard.paste(draft)?.let {
                draft = it
                toast("Pasted " + (ConfigClipboard.section?.label ?: "") + ". Save to apply.", false)
                rebuild()
            }
        }
        lines.add(Label(cx + 2, advRow(1) + 6, ConfigClipboard.summary()))
        smallButton(cx, advRow(2) + 4, min(cw, 260), "Save as template…", ClientState.canEdit, "Store this configuration in the template library") {
            client?.setScreen(TemplateSaveScreen(this, draft.toNbt(), draft.displayName))
        }
        lines.add(Label(cx + 2, advRow(3) + 10, "Shortcuts: Ctrl+S save, Ctrl+Z undo, Ctrl+Y redo,"))
        lines.add(Label(cx + 2, advRow(3) + 22, "Ctrl+PageUp / PageDown switch tabs."))
    }

    private fun cycleButton(x: Int, y: Int, w: Int, text: String, tip: String? = null, action: () -> Unit): FlatButton {
        val b = FlatButton(x, y, w, 18, text, tip = tip) { action() }
        b.active = ClientState.canEdit
        return addDrawableChild(b)
    }

    private fun smallButton(x: Int, y: Int, w: Int, text: String, enabled: Boolean, tip: String? = null, accent: Boolean = false, danger: Boolean = false, action: () -> Unit): FlatButton {
        val b = FlatButton(x, y, w, 18, text, accent, danger, tip) { action() }
        b.active = enabled
        return addDrawableChild(b)
    }

    private fun intField(x: Int, y: Int, w: Int, value: Int, hint: String, onChange: (Int) -> Unit): TextFieldWidget =
        field(x, y, w, value.toString(), 9, hint) { v -> v.toIntOrNull()?.let(onChange) }

    private fun buildTrainer() {
        val t = draft.trainer
        val w = min(cw, 300)
        toggle(cx, formRow(0), w, "Enable Trainer Functionality", t.enabled, "Unlocks the team builder and battles") {
            t.enabled = it
            rebuild()
        }
        if (!t.enabled) {
            lines.add(Label(cx + 2, formRow(1) + 4, "Turn this on to configure battles and the Pokémon team."))
            return
        }
        val formats = listOf("singles", "doubles", "triples")
        cycleButton(cx, formRow(1), w, "Format: " + t.format.replaceFirstChar { it.uppercase() }, "Battle format") {
            t.format = formats[(formats.indexOf(t.format) + 1).mod(formats.size)]
            rebuild()
        }
        cycleButton(cx, formRow(2), w, "Levels: " + t.levelMode.label, t.levelMode.description) {
            val all = LevelMode.entries
            t.levelMode = all[(all.indexOf(t.levelMode) + 1) % all.size]
            rebuild()
        }
        val offset = ValueSlider(cx, formRow(3), w, 16, "Level offset", -30.0, 30.0, t.levelOffset.toDouble().coerceIn(-30.0, 30.0), 0, "Added to the player's level when scaling") {
            t.levelOffset = it.toInt()
        }
        offset.active = ClientState.canEdit && t.levelMode != LevelMode.FIXED
        addDrawableChild(offset)
        label(cx, formRow(4) + 4, "Level range")
        val scaled = t.levelMode != LevelMode.FIXED
        intField(cx + 70, formRow(4), 50, t.minLevel, "min") { t.minLevel = it }.setEditable(scaled && ClientState.canEdit)
        intField(cx + 126, formRow(4), 50, t.maxLevel, "max") { t.maxLevel = it }.setEditable(scaled && ClientState.canEdit)
        toggle(cx, formRow(5), w / 2 - 2, "Heal me before", t.healPlayerBefore, "Heal the player's party before the battle") { t.healPlayerBefore = it }
        toggle(cx + w / 2 + 2, formRow(5), w / 2 - 2, "Heal me after", t.healPlayerAfter, "Heal the player's party after the battle") { t.healPlayerAfter = it }
        val perWin = ValueSlider(cx, formRow(6), w, 16, "Level per win", 0.0, 20.0, t.levelPerWin.toDouble().coerceIn(0.0, 20.0), 0, "Extra levels for each win this player already has") {
            t.levelPerWin = it.toInt()
        }
        perWin.active = ClientState.canEdit
        addDrawableChild(perWin)
        toggle(cx, formRow(7), w, "Match party size", t.matchPartySize, "Use as many team slots as the player has Pokémon") { t.matchPartySize = it }
        smallButton(cx, formRow(8) + 4, w, "Test Battle (no progress recorded)", ClientState.canEdit && !isNew, "Save first, then fight this NPC as a test", true) {
            val nbt = NbtCompound()
            nbt.putString("id", draft.id)
            send("testbattle", nbt)
            client?.setScreen(null)
        }
    }

    private fun buildDialogue() {
        val half = cw / 2 - 2
        addDrawableChild(FlatButton(cx, cy, half, 16, "Battle lines", accent = dialoguePage == 0) {
            dialoguePage = 0
            rebuild()
        })
        addDrawableChild(FlatButton(cx + half + 4, cy, half, 16, "Conversation", accent = dialoguePage == 1) {
            dialoguePage = 1
            rebuild()
        })
        if (dialoguePage == 0) buildBattleLines() else buildConversation()
    }

    private fun buildBattleLines() {
        val t = draft.trainer
        val lw = 70
        val fw = cw - lw
        val rows = listOf(
            Triple("Greeting", t.greeting, { v: String -> t.greeting = v }),
            Triple("Battle intro", t.battleIntro, { v: String -> t.battleIntro = v }),
            Triple("You win", t.playerWins, { v: String -> t.playerWins = v }),
            Triple("You lose", t.playerLoses, { v: String -> t.playerLoses = v }),
            Triple("Cooldown", t.cooldownMessage, { v: String -> t.cooldownMessage = v })
        )
        for ((i, r) in rows.withIndex()) {
            val y = cy + 24 + i * 22
            label(cx, y + 4, r.first)
            field(cx + lw, y, fw, r.second, ClientState.maxDialogue, "Lines separated by |", true, r.third)
        }
        lines.add(Label(cx, cy + 24 + 5 * 22 + 4, "Separate lines with |"))
        lines.add(Label(cx, cy + 24 + 5 * 22 + 16, "Placeholders: {player} {npc} {wins} {losses}"))
        lines.add(Label(cx, cy + 24 + 5 * 22 + 28, "{pokemon_count} {time}"))
    }

    private fun nodes(): MutableList<DialogueNode> = draft.interaction.nodes

    private fun openRequirementEditor(title: String, list: MutableList<Requirement>) {
        client?.setScreen(RequirementListScreen(this, title, list, ClientState.canEdit))
    }

    private fun buildConversation() {
        val i = draft.interaction
        val edit = ClientState.canEdit
        toggle(cx, cy + 20, cw, "Use branching conversation", i.enabled, "Players get dialogue choices instead of an instant battle") {
            i.enabled = it
            rebuild()
        }
        if (!i.enabled) {
            lines.add(Label(cx + 2, cy + 46, "Nodes hold NPC lines and choices. Choices can open another node,"))
            lines.add(Label(cx + 2, cy + 58, "start a battle, give rewards or end the conversation."))
            return
        }
        val top = cy + 42
        val listW = 110
        val panel = ListPanel(cx, top, listW, 6 * 15 + 4) { key ->
            nodeIndex = key.toInt()
            rebuild()
        }
        panel.entries = nodes().mapIndexed { idx, n -> ListPanel.Entry(idx.toString(), n.id, if (n.entry) "E" else "") }
        if (nodeIndex >= nodes().size) nodeIndex = (nodes().size - 1).coerceAtLeast(0)
        panel.selectedKey = nodeIndex.toString()
        addDrawableChild(panel)
        val half = listW / 2 - 2
        smallButton(cx, top + 98, half, "Add", edit && nodes().size < 30, "Add a dialogue node", true) {
            var n = nodes().size + 1
            while (nodes().any { it.id == "node$n" }) n++
            val node = DialogueNode(if (nodes().isEmpty()) "start" else "node$n")
            node.lines = "Hello, {player}!"
            nodes().add(node)
            nodeIndex = nodes().size - 1
            rebuild()
        }
        smallButton(cx + half + 4, top + 98, half, "Remove", edit && nodes().isNotEmpty(), "Remove the selected node", false, true) {
            val removed = nodes().removeAt(nodeIndex)
            nodes().forEach { n -> n.choices.forEach { c -> if (c.next == removed.id) c.next = "" } }
            nodeIndex = (nodeIndex - 1).coerceAtLeast(0)
            rebuild()
        }
        val third = listW / 3 - 2
        smallButton(cx, top + 120, third, "Copy", edit && nodes().isNotEmpty() && nodes().size < 30, "Duplicate the selected node") {
            val source = nodes().getOrNull(nodeIndex) ?: return@smallButton
            val copy = DialogueNode(source.id + "_copy")
            copy.lines = source.lines
            copy.requirements = source.requirements.map { it.copy() }.toMutableList()
            copy.choices = source.choices.map { DialogueChoice(it.text, it.next, it.action) }.toMutableList()
            nodes().add(nodeIndex + 1, copy)
            nodeIndex++
            rebuild()
        }
        smallButton(cx + third + 3, top + 120, third, "Up", edit && nodeIndex > 0, "Move the node up") {
            java.util.Collections.swap(nodes(), nodeIndex, nodeIndex - 1)
            nodeIndex--
            rebuild()
        }
        smallButton(cx + (third + 3) * 2, top + 120, third, "Down", edit && nodeIndex < nodes().size - 1, "Move the node down") {
            java.util.Collections.swap(nodes(), nodeIndex, nodeIndex + 1)
            nodeIndex++
            rebuild()
        }
        smallButton(cx, top + 142, listW, "Preview", nodes().isNotEmpty(), "Try the conversation without leaving the editor", true) {
            client?.setScreen(DialoguePreviewScreen(this, nodes(), draft.displayName))
        }
        val node = nodes().getOrNull(nodeIndex) ?: return
        val rx = cx + listW + 8
        val rw = cw - listW - 8
        label(rx, top + 4, "Id")
        field(rx + 40, top, rw - 40, node.id, 24, "node id") { v ->
            val before = node.id
            node.id = v.lowercase()
            if (before.isNotBlank() && node.id.isNotBlank()) {
                nodes().forEach { n -> n.choices.forEach { c -> if (c.next == before) c.next = node.id } }
            }
        }
        label(rx, top + 24, "Text")
        field(rx + 40, top + 20, rw - 40, node.lines, ClientState.maxDialogue, "Lines separated by |") { node.lines = it }
        toggle(rx, top + 40, rw / 2 - 2, "Entry node", node.entry, "Starts the conversation when its conditions are met") { node.entry = it }
        smallButton(rx + rw / 2 + 2, top + 40, rw / 2 - 2, "Conditions (${node.requirements.size})", edit, "Requirements to use this entry node") {
            openRequirementEditor("Node ${node.id} conditions", node.requirements)
        }
        label(rx, top + 66, "Choices")
        smallButton(rx + rw - 40, top + 62, 40, "+", edit && node.choices.size < 4, "Add a choice", true) {
            node.choices.add(DialogueChoice())
            rebuild()
        }
        val options = listOf("") + nodes().map { it.id }
        val actions = ChoiceAction.entries
        val tw = (rw - 20) * 40 / 100
        val nw = (rw - 20) * 32 / 100
        val aw = rw - 20 - tw - nw - 4
        for ((k, choice) in node.choices.withIndex()) {
            val y = top + 80 + k * 20
            field(rx, y + 1, tw, choice.text, 48, "choice text") { choice.text = it }
            cycleButton(rx + tw + 2, y, nw, "→ " + (choice.next.ifBlank { "end" }), "Node opened after this choice") {
                choice.next = options[(options.indexOf(choice.next).coerceAtLeast(0) + 1) % options.size]
                rebuild()
            }
            cycleButton(rx + tw + nw + 4, y, aw, choice.action.label, "Action performed by this choice") {
                choice.action = actions[(actions.indexOf(choice.action) + 1) % actions.size]
                rebuild()
            }
            smallButton(rx + rw - 18, y, 18, "x", edit, "Remove this choice", false, true) {
                node.choices.remove(choice)
                rebuild()
            }
        }
    }

    private fun buildRewards() {
        val rewards = if (rewardTarget == 1 && draft.tournament.enabled) draft.tournament.prizes else draft.interaction.rewards
        val edit = ClientState.canEdit
        val listW = 140
        if (rewardIndex >= rewards.size) rewardIndex = (rewards.size - 1).coerceAtLeast(0)
        val panel = ListPanel(cx, cy, listW, ch - 30) { key ->
            rewardIndex = key.toInt()
            rebuild()
        }
        panel.entries = rewards.mapIndexed { i, r -> ListPanel.Entry(i.toString(), r.label(), if (r.trigger == RewardTrigger.VICTORY) "W" else "I") }
        panel.selectedKey = rewardIndex.toString()
        addDrawableChild(panel)
        val third = listW / 3 - 2
        val by = cy + ch - 24
        smallButton(cx, by, third, "Add", edit && rewards.size < 20, "Add a reward", true) {
            val r = RewardEntry()
            r.uid = java.util.UUID.randomUUID().toString().substring(0, 8)
            r.value = "minecraft:diamond"
            rewards.add(r)
            rewardIndex = rewards.size - 1
            rebuild()
        }
        smallButton(cx + third + 3, by, third, "Copy", edit && rewards.isNotEmpty() && rewards.size < 20, "Duplicate the selected reward") {
            val c = rewards[rewardIndex].copy()
            c.uid = java.util.UUID.randomUUID().toString().substring(0, 8)
            rewards.add(c)
            rewardIndex = rewards.size - 1
            rebuild()
        }
        smallButton(cx + (third + 3) * 2, by, third, "Del", edit && rewards.isNotEmpty(), "Remove the selected reward", false, true) {
            rewards.removeAt(rewardIndex)
            rewardIndex = (rewardIndex - 1).coerceAtLeast(0)
            rebuild()
        }
        val r = rewards.getOrNull(rewardIndex)
        val rx = cx + listW + 8
        val rw = cw - listW - 8
        if (r == null) {
            lines.add(Label(rx, cy + 4, "No rewards yet. Click Add."))
            if (draft.tournament.enabled) {
                cycleButton(rx, formRow(8), rw, if (rewardTarget == 1) "Editing: tournament prizes" else "Editing: interaction rewards", "Switch the list being edited") {
                    rewardTarget = 1 - rewardTarget
                    rewardIndex = 0
                    rebuild()
                }
            }
            return
        }
        val types = RewardType.entries.filter { it != RewardType.COMMAND || ClientState.perm >= 3 || r.type == RewardType.COMMAND }
        cycleButton(rx, formRow(0), rw, "Type: " + r.type.label, "Item, badge or server command") {
            r.type = types[(types.indexOf(r.type) + 1) % types.size]
            rebuild()
        }
        val hint = when (r.type) {
            RewardType.ITEM -> "minecraft:diamond"
            RewardType.BADGE -> "boulder_badge"
            RewardType.COMMAND -> "give {player} minecraft:apple 3"
        }
        val valueLabel = when (r.type) {
            RewardType.ITEM -> "Item id"
            RewardType.BADGE -> "Badge id"
            RewardType.COMMAND -> "Command"
        }
        label(rx, formRow(1) + 4, valueLabel)
        val pickItem = r.type == RewardType.ITEM
        field(rx + 54, formRow(1), rw - 54 - (if (pickItem) 22 else 0), r.value, 200, hint, ClientState.perm >= 3 || r.type != RewardType.COMMAND) { r.value = it }
        if (pickItem) smallButton(rx + rw - 20, formRow(1), 20, "…", edit, "Pick an item from the game") { openItemPicker { r.value = it } }
        label(rx, formRow(2) + 4, "Amount")
        intField(rx + 54, formRow(2), 60, r.count, "1") { r.count = it }.setEditable(edit && r.type == RewardType.ITEM)
        val chance = ValueSlider(rx, formRow(3), rw, 16, if (r.inPool) "Weight" else "Chance %", 0.0, 100.0, r.chance.toDouble(), 0,
            "Chance to receive it (or weight inside the random pool)") { r.chance = it.toInt() }
        chance.active = edit
        addDrawableChild(chance)
        cycleButton(rx, formRow(4), rw, "When: " + r.trigger.label, "Victory rewards need a battle, interaction rewards come from a conversation choice") {
            r.trigger = RewardTrigger.entries[(r.trigger.ordinal + 1) % RewardTrigger.entries.size]
            rebuild()
        }
        val half = rw / 2 - 2
        toggle(rx, formRow(5), half, "First win only", r.firstOnly, "Given once per player") { r.firstOnly = it }
        toggle(rx + half + 4, formRow(5), half, "Random pool", r.inPool, "One reward is picked from all pool entries") {
            r.inPool = it
            rebuild()
        }
        toggle(rx, formRow(6), half, "Hidden", r.hidden, "Not announced to the player") { r.hidden = it }
        toggle(rx + half + 4, formRow(6), half, "Drop excess", r.dropExcess, "Drop items that do not fit in the inventory") { r.dropExcess = it }
        if (r.type == RewardType.COMMAND) {
            lines.add(Label(rx, formRow(7) + 4, "Commands run as the server. Admin only, whitelist enforced."))
        }
        if (draft.tournament.enabled) {
            cycleButton(rx, formRow(8), rw, if (rewardTarget == 1) "Editing: tournament prizes" else "Editing: interaction rewards", "Switch the list being edited") {
                rewardTarget = 1 - rewardTarget
                rewardIndex = 0
                rebuild()
            }
        }
    }

    private fun buildRequirements() {
        val t = draft.trainer
        val w = min(cw, 300)
        smallButton(cx, formRow(0), w, "Edit battle requirements (${t.requirements.size})", true, "Conditions players must meet before a battle", true) {
            openRequirementEditor("Battle requirements", t.requirements)
        }
        label(cx, formRow(1) + 4, "Locked msg")
        field(cx + 62, formRow(1), cw - 62, t.lockedMessage, ClientState.maxDialogue, "Shown when requirements are missing") { t.lockedMessage = it }
        if (t.requirements.isEmpty()) {
            lines.add(Label(cx + 2, formRow(2) + 6, "Anyone can battle this trainer."))
        } else {
            for ((i, r) in t.requirements.take(7).withIndex()) {
                lines.add(Label(cx + 2, formRow(2) + 6 + i * 12, "- " + r.describe()))
            }
        }
        lines.add(Label(cx + 2, cy + ch - 26, "Missing requirements are listed to players. Conversation node"))
        lines.add(Label(cx + 2, cy + ch - 14, "conditions are edited on the Dialogue tab."))
    }

    private fun buildProgression() {
        val t = draft.trainer
        val w = min(cw, 300)
        cycleButton(cx, formRow(0), w, "Rematches: " + t.rematchMode.label, "How often a player can win against this trainer") {
            t.rematchMode = RematchMode.entries[(t.rematchMode.ordinal + 1) % RematchMode.entries.size]
            rebuild()
        }
        label(cx, formRow(1) + 4, "Cooldown (s)")
        intField(cx + 76, formRow(1), 80, t.cooldownSeconds, "0 = none") { t.cooldownSeconds = it }
        label(cx, formRow(2) + 4, "Done msg")
        field(cx + 76, formRow(2), cw - 76, t.completedMessage, ClientState.maxDialogue, "Shown when only-once battles are finished") { t.completedMessage = it }
        toggle(cx, formRow(3), w, "Rival mode (stages by encounters)", t.rivalMode, "Stages unlock after wins plus losses instead of wins only") { t.rivalMode = it }
        val stageText = if (t.stages.isEmpty()) "Stages: base team only (add them on the Pokémon Team tab)" else "Stages: base + " + t.stages.joinToString(", ") { "${it.minWins}+" }
        lines.add(Label(cx + 2, formRow(4) + 2, stageText))
        smallButton(cx, formRow(5), w, "Stage appearance and dialogue…", ClientState.canEdit && t.stages.isNotEmpty(), "Change the look and lines used by each stage", true) {
            client?.setScreen(StageScreen(this, t.stages, ClientState.canEdit))
        }
        smallButton(cx, formRow(6) + 4, w, "Reset all player progress", ClientState.perm >= 3 && !isNew, "Clears wins, losses and cooldowns of every player", false, true) {
            val id = draft.id
            client?.setScreen(ConfirmScreen({ yes ->
                if (yes) {
                    val nbt = NbtCompound()
                    nbt.putString("id", id)
                    send("resetprogress", nbt)
                }
                client?.setScreen(this)
            }, Text.literal("Reset progress?"), Text.literal("This clears all player wins, losses and cooldowns for this NPC.")))
        }
    }

    private fun hourOf(tick: Int): Int = ((tick / 1000) + 6) % 24

    private fun tickOf(hour: Int): Int = (((hour - 6) % 24 + 24) % 24) * 1000

    private fun sysRow(i: Int) = cy + 22 + i * 22

    private fun buildSystems() {
        val pages = listOf("Tournament", "Schedule", "Group")
        val pw3 = cw / 3 - 2
        for ((i, name) in pages.withIndex()) {
            addDrawableChild(FlatButton(cx + i * (pw3 + 3), cy, pw3, 16, name, accent = i == systemsPage) {
                systemsPage = i
                rebuild()
            })
        }
        when (systemsPage) {
            0 -> buildTournament()
            1 -> buildSchedule()
            else -> buildGroup()
        }
    }

    private fun buildTournament() {
        val t = draft.tournament
        val edit = ClientState.canEdit
        toggle(cx, sysRow(0), cw, "This NPC organizes a tournament", t.enabled, "Players register here and fight the opponents in order") {
            t.enabled = it
            rebuild()
        }
        if (!t.enabled) {
            lines.add(Label(cx + 2, sysRow(1) + 4, "Opponents are other trainer NPCs. Players must register first."))
            return
        }
        label(cx, sysRow(1) + 4, "Title")
        field(cx + 60, sysRow(1), cw - 60, t.title, 40, "Tournament") { t.title = it }
        label(cx, sysRow(2) + 4, "Opponents")
        field(cx + 60, sysRow(2), cw - 60 - 22, t.opponents.joinToString(","), 400, "npc ids in battle order") { v ->
            t.opponents = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        }
        smallButton(cx + cw - 20, sysRow(2), 20, "+", edit && t.opponents.size < 16, "Add an NPC from the world") {
            val choices = ClientState.npcs.map { it.id }.filter { it != draft.id && it !in t.opponents }
            client?.setScreen(PickerScreen(this, "Choose an opponent", false, choices) { t.opponents.add(it) })
        }
        toggle(cx, sysRow(3), cw, "Eliminate players when they lose", t.eliminateOnLoss) { t.eliminateOnLoss = it }
        val half = cw / 2 - 2
        smallButton(cx, sysRow(4), half, "Entry requirements (${t.entryRequirements.size})", true, "Conditions to register", true) {
            openRequirementEditor("Tournament entry", t.entryRequirements)
        }
        smallButton(cx + half + 4, sysRow(4), half, "Prizes (${t.prizes.size})", edit, "Rewards for winning every round", true) {
            rewardTarget = 1
            rewardIndex = 0
            tab = Tab.REWARDS
            rebuild()
        }
        lines.add(Label(cx + 2, sysRow(5) + 4, "Opponents only fight registered players in the listed order."))
        lines.add(Label(cx + 2, sysRow(5) + 16, "Tournament wins are tracked per player."))
    }

    private fun buildSchedule() {
        val s = draft.schedule
        val edit = ClientState.canEdit
        toggle(cx, sysRow(0), cw, "Use an activity schedule", s.enabled, "Limit when the NPC is around or available") {
            s.enabled = it
            rebuild()
        }
        if (!s.enabled) {
            lines.add(Label(cx + 2, sysRow(1) + 4, "Hide the NPC at night, restrict it to weather, or move it between spots."))
            return
        }
        label(cx, sysRow(1) + 4, "Open from")
        intField(cx + 58, sysRow(1), 36, hourOf(s.fromTick), "h") { s.fromTick = tickOf(it) }
        label(cx + 100, sysRow(1) + 4, "to")
        intField(cx + 114, sysRow(1), 36, hourOf(s.toTick), "h") { s.toTick = tickOf(it) }
        label(cx + 158, sysRow(1) + 4, "(0-23 h)")
        cycleButton(cx, sysRow(2), cw, "When closed: " + s.mode.label, "Hide removes the NPC, Busy keeps it but blocks interaction") {
            s.mode = ScheduleMode.entries[(s.mode.ordinal + 1) % ScheduleMode.entries.size]
            rebuild()
        }
        cycleButton(cx, sysRow(3), cw, "Weather: " + s.weather.label, "Only open during this weather") {
            s.weather = WeatherCondition.entries[(s.weather.ordinal + 1) % WeatherCondition.entries.size]
            rebuild()
        }
        label(cx, sysRow(4) + 4, "Busy msg")
        field(cx + 58, sysRow(4), cw - 58, s.busyMessage, 240, "I am not available right now.") { s.busyMessage = it }
        label(cx, sysRow(5) + 4, "Spot at")
        intField(cx + 58, sysRow(5), 36, slotHour, "h") { slotHour = it.coerceIn(0, 23) }
        smallButton(cx + 100, sysRow(5), 100, "Add my position", edit && s.slots.size < 8, "The NPC walks to this spot from that hour", true) {
            val player = client?.player
            if (player != null) {
                s.slots.add(ScheduleSlot(tickOf(slotHour), player.x, player.y, player.z))
                s.slots.sortBy { it.fromTick }
                rebuild()
            }
        }
        smallButton(cx + 204, sysRow(5), 60, "Clear", edit && s.slots.isNotEmpty(), "Remove all spots", false, true) {
            s.slots.clear()
            rebuild()
        }
        for ((i, slot) in s.slots.take(4).withIndex()) {
            lines.add(Label(cx + 2, sysRow(6) + 4 + i * 12, "%02d:00  %d, %d, %d".format(hourOf(slot.fromTick), slot.x.toInt(), slot.y.toInt(), slot.z.toInt())))
        }
    }

    private fun buildGroup() {
        val groups = ClientState.npcs.map { it.group }.filter { it.isNotBlank() }.distinct().sorted()
        label(cx, sysRow(0) + 4, "Group")
        field(cx + 50, sysRow(0), min(cw - 50, 200), draft.group, 24, "e.g. pewter_gym") { draft.group = it.lowercase() }
        cycleButton(cx, sysRow(1), min(cw, 250), if (groups.isEmpty()) "No groups yet" else "Pick an existing group", "Cycle through groups already in use") {
            if (groups.isNotEmpty()) {
                draft.group = groups[(groups.indexOf(draft.group) + 1).mod(groups.size)]
                rebuild()
            }
        }.active = groups.isNotEmpty() && ClientState.canEdit
        val members = ClientState.npcs.count { it.group == draft.group && draft.group.isNotBlank() && it.id != draft.id }
        lines.add(Label(cx + 2, sysRow(2) + 6, if (draft.group.isBlank()) "Not in a group." else "Other NPCs in this group: $members"))
        lines.add(Label(cx + 2, sysRow(3) + 4, "Use NPC Management to enable, disable or respawn a whole group."))
    }

    private fun team(): MutableList<PokemonSlot> =
        if (stageIndex == 0) draft.trainer.team else draft.trainer.stages.getOrNull(stageIndex - 1)?.team ?: draft.trainer.team

    private fun cur(): PokemonSlot? = team().getOrNull(slotIndex)

    private fun speciesName(id: String): String = ClientCatalog.find(id)?.name ?: Ui.prettyClass(id)

    private fun openSpeciesPicker(onPick: (String) -> Unit) {
        client?.setScreen(PickerScreen(this, "Choose a Pokémon", true, emptyList(), onPick))
    }

    private fun openValuePicker(title: String, values: List<String>, onPick: (String) -> Unit) {
        client?.setScreen(PickerScreen(this, title, false, values, onPick))
    }

    private fun buildTeam() {
        val t = draft.trainer
        if (!t.enabled) {
            lines.add(Label(cx, cy + 4, "Enable trainer functionality in Trainer Settings first."))
            return
        }
        val listW = 130
        val edit = ClientState.canEdit
        val panel = ListPanel(cx, cy, listW, 6 * 15 + 4) { key ->
            slotIndex = key.toInt()
            rebuild()
        }
        panel.entries = team().mapIndexed { i, s ->
            ListPanel.Entry(i.toString(), "${i + 1}. ${speciesName(s.species)}", "Lv${s.level}")
        }
        panel.selectedKey = slotIndex.toString()
        panel.icons = { e -> team().getOrNull(e.key.toInt())?.let { Sprites.forSlot(it) } }
        addDrawableChild(panel)
        if (slotIndex >= team().size) slotIndex = (team().size - 1).coerceAtLeast(0)
        val by = cy + 6 * 15 + 8
        val half = listW / 2 - 2
        val third = listW / 3 - 2
        smallButton(cx, by, half, "Add", edit && team().size < ClientState.maxTeam, "Add a Pokémon", true) {
            openSpeciesPicker { id ->
                val slot = PokemonSlot()
                slot.species = id
                slot.level = 50
                team().add(slot)
                slotIndex = team().size - 1
                teamPage = 0
            }
        }
        smallButton(cx + half + 4, by, half, "Remove", edit && cur() != null, "Remove the selected Pokémon", false, true) {
            team().removeAt(slotIndex)
            slotIndex = (slotIndex - 1).coerceAtLeast(0)
            rebuild()
        }
        smallButton(cx, by + 22, third, "Copy", edit && cur() != null && team().size < ClientState.maxTeam, "Duplicate the selected Pokémon") {
            cur()?.let {
                team().add(slotIndex + 1, it.copy())
                slotIndex++
                rebuild()
            }
        }
        smallButton(cx + third + 3, by + 22, third, "Up", edit && slotIndex > 0, "Move up") {
            java.util.Collections.swap(team(), slotIndex, slotIndex - 1)
            slotIndex--
            rebuild()
        }
        smallButton(cx + (third + 3) * 2, by + 22, third, "Down", edit && slotIndex < team().size - 1, "Move down") {
            java.util.Collections.swap(team(), slotIndex, slotIndex + 1)
            slotIndex++
            rebuild()
        }
        smallButton(cx, by + 44, half, "Import", edit, "Replace the team with a Showdown team from the clipboard") {
            val text = client?.keyboard?.clipboard ?: ""
            val parsed = ShowdownFormat.parse(text) { ClientCatalog.isSpecies(it) }
            if (parsed.isEmpty()) {
                toast("No Pokémon found in the clipboard.", true)
            } else {
                parsed.forEach { it.species = ClientCatalog.resolveSpeciesId(it.species) }
                team().clear()
                team().addAll(parsed.take(ClientState.maxTeam))
                slotIndex = 0
                toast("Imported ${team().size} Pokémon.", false)
                rebuild()
            }
        }
        smallButton(cx + half + 4, by + 44, half, "Export", team().isNotEmpty(), "Copy the team to the clipboard in Showdown format") {
            client?.keyboard?.clipboard = ShowdownFormat.export(team())
            toast("Team copied to the clipboard.", false)
        }
        if (stageIndex > draft.trainer.stages.size) stageIndex = 0
        val stageLabel = if (stageIndex == 0) "Stage: Base team" else "Stage ${stageIndex + 1}: ${draft.trainer.stages[stageIndex - 1].minWins}+ wins"
        smallButton(cx, by + 66, listW, stageLabel, true, "Switch between the base team and later stages") {
            stageIndex = (stageIndex + 1) % (draft.trainer.stages.size + 1)
            slotIndex = 0
            rebuild()
        }
        if (stageIndex == 0) {
            smallButton(cx, by + 88, listW, "+ Stage", edit && draft.trainer.stages.size < 5, "Add a stronger team used after more wins", true) {
                val st = TeamStage((draft.trainer.stages.lastOrNull()?.minWins ?: 0) + 1)
                st.team = draft.trainer.team.map { it.copy() }.toMutableList()
                draft.trainer.stages.add(st)
                stageIndex = draft.trainer.stages.size
                slotIndex = 0
                rebuild()
            }
        } else {
            val st = draft.trainer.stages[stageIndex - 1]
            label(cx, by + 92, "Wins")
            intField(cx + 30, by + 88, 40, st.minWins, "1") { st.minWins = it.coerceAtLeast(1) }
            smallButton(cx + 74, by + 88, listW - 74, "Delete", edit, "Delete this stage", false, true) {
                draft.trainer.stages.removeAt(stageIndex - 1)
                stageIndex = 0
                slotIndex = 0
                rebuild()
            }
        }
        val slot = cur()
        val rx = cx + listW + 8
        val rw = cw - listW - 8
        if (slot == null) {
            lines.add(Label(rx, cy + 4, "No Pokémon yet. Click Add."))
            return
        }
        val pages = listOf("Basic", "Battle", "Stats", "Overview")
        val pw3 = rw / 4 - 2
        for ((i, name) in pages.withIndex()) {
            val b = FlatButton(rx + i * (pw3 + 3), cy, pw3, 16, name, accent = i == teamPage && i < 3) {
                if (i == 3) {
                    client?.setScreen(TeamOverviewScreen(this, team()))
                } else {
                    teamPage = i
                    rebuild()
                }
            }
            addDrawableChild(b)
        }
        when (teamPage) {
            0 -> buildSlotBasic(slot, rx, rw)
            1 -> buildSlotBattle(slot, rx, rw)
            else -> buildSlotStats(slot, rx, rw)
        }
    }

    private fun slotRow(i: Int) = cy + 22 + i * 22

    private fun buildSlotBasic(slot: PokemonSlot, rx: Int, rw: Int) {
        slotSpriteRect = intArrayOf(rx + rw - 50, slotRow(0), 48, 48)
        cycleButton(rx, slotRow(0), rw - 54, "Species: " + speciesName(slot.species), "Click to choose a species") {
            openSpeciesPicker { id ->
                slot.species = id
                slot.form = ""
                slot.aspects.clear()
            }
        }
        val entry = ClientCatalog.find(slot.species)
        if (entry != null) chipRect = intArrayOf(rx, slotRow(0) + 20, rw - 54, 10)
        label(rx, slotRow(1) + 8, "Nickname")
        field(rx + 56, slotRow(1) + 4, rw - 56 - 54, slot.nickname, 24, "Optional") { slot.nickname = it }
        val level = ValueSlider(rx, slotRow(2) + 4, rw, 16, "Level", 1.0, ClientState.maxPokemonLevel.toDouble(), slot.level.toDouble(), 0) { slot.level = it.toInt() }
        level.active = ClientState.canEdit
        addDrawableChild(level)
        val genders = listOf("", "male", "female", "genderless")
        cycleButton(rx, slotRow(3) + 4, rw, "Gender: " + (slot.gender.ifBlank { "random" }), "Click to cycle") {
            slot.gender = genders[(genders.indexOf(slot.gender) + 1).mod(genders.size)]
            rebuild()
        }
        label(rx, slotRow(4) + 12, "Form")
        field(rx + 56, slotRow(4) + 8, rw - 56, slot.form, 32, "e.g. alolan") { slot.form = it }
        label(rx, slotRow(5) + 12, "Aspects")
        field(rx + 56, slotRow(5) + 8, rw - 56, slot.aspects.joinToString(","), 128, "comma separated") { v ->
            slot.aspects = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        }
        toggle(rx, slotRow(6) + 8, rw, "Shiny", slot.shiny) { slot.shiny = it }
    }

    private fun valueRow(rx: Int, rw: Int, row: Int, label: String, value: String, hint: String, catalog: List<String>, title: String, onChange: (String) -> Unit) {
        label(rx, slotRow(row) + 4, label)
        val fw = rw - 54 - 22
        field(rx + 54, slotRow(row), fw, value, 48, hint) { onChange(it) }
        smallButton(rx + 54 + fw + 3, slotRow(row), 19, "…", ClientState.canEdit && catalog.isNotEmpty(), "Pick from the list") {
            openValuePicker(title, catalog) { onChange(it); }
        }
    }

    private fun buildSlotBattle(slot: PokemonSlot, rx: Int, rw: Int) {
        valueRow(rx, rw, 0, "Ability", slot.ability, "default", ClientCatalog.abilities, "Choose an ability") { slot.ability = it }
        valueRow(rx, rw, 1, "Nature", slot.nature, "default", ClientCatalog.natures, "Choose a nature") { slot.nature = it }
        label(rx, slotRow(2) + 4, "Held item")
        field(rx + 54, slotRow(2), rw - 54 - 22, slot.heldItem, 64, "cobblemon:light_ball") { slot.heldItem = it }
        smallButton(rx + rw - 20, slotRow(2), 20, "…", ClientState.canEdit, "Pick an item from the game") { openItemPicker { slot.heldItem = it } }
        for (m in 0 until 4) {
            val value = slot.moves.getOrNull(m) ?: ""
            valueRow(rx, rw, 3 + m, "Move ${m + 1}", value, "none", ClientCatalog.moves, "Choose a move") { v ->
                while (slot.moves.size <= m) slot.moves.add("")
                slot.moves[m] = v.trim()
            }
        }
    }

    private fun buildSlotStats(slot: PokemonSlot, rx: Int, rw: Int) {
        label(rx + 40, slotRow(0) + 4, "EVs")
        label(rx + 100, slotRow(0) + 4, "IVs")
        for (i in 0 until 6) {
            val y = slotRow(i + 1) - 6
            label(rx, y + 4, PokemonSlot.STAT_NAMES[i])
            intField(rx + 36, y, 50, slot.evs[i], "0") { slot.evs[i] = it.coerceIn(0, ClientState.maxEvPerStat) }
            intField(rx + 96, y, 50, slot.ivs[i], "31") { slot.ivs[i] = it.coerceIn(0, 31) }
        }
        lines.add(Label(rx, slotRow(7) - 2, "EV total: ${slot.evs.sum()} / ${ClientState.maxEvTotal}   (max ${ClientState.maxEvPerStat} per stat)"))
        val edit = ClientState.canEdit
        val bw = rw / 3 - 2
        val by = slotRow(8) - 6
        smallButton(rx, by, bw, "31 IVs", edit, "Set every IV to 31") {
            for (i in 0 until 6) slot.ivs[i] = 31
            rebuild()
        }
        smallButton(rx + bw + 3, by, bw, "Clear EVs", edit, "Set every EV to 0") {
            for (i in 0 until 6) slot.evs[i] = 0
            rebuild()
        }
        val presets = listOf(
            "Physical" to intArrayOf(4, 252, 0, 0, 0, 252),
            "Special" to intArrayOf(4, 0, 0, 252, 0, 252),
            "Bulky" to intArrayOf(252, 0, 252, 0, 4, 0)
        )
        smallButton(rx + (bw + 3) * 2, by, bw, "EV preset", edit, "Cycle: Physical, Special, Bulky") {
            val preset = presets[evPreset % presets.size]
            evPreset++
            for (i in 0 until 6) slot.evs[i] = preset.second[i].coerceAtMost(ClientState.maxEvPerStat)
            toast("EV preset: " + preset.first, false)
            rebuild()
        }
    }

    private val typeColors = mapOf(
        "normal" to 0xFFA8A878, "fire" to 0xFFF08030, "water" to 0xFF6890F0, "electric" to 0xFFF8D030,
        "grass" to 0xFF78C850, "ice" to 0xFF98D8D8, "fighting" to 0xFFC03028, "poison" to 0xFFA040A0,
        "ground" to 0xFFE0C068, "flying" to 0xFFA890F0, "psychic" to 0xFFF85888, "bug" to 0xFFA8B820,
        "rock" to 0xFFB8A038, "ghost" to 0xFF705898, "dragon" to 0xFF7038F8, "dark" to 0xFF705848,
        "steel" to 0xFFB8B8D0, "fairy" to 0xFFEE99AC
    )

    private fun drawSlotSprite(context: DrawContext) {
        val r = slotSpriteRect ?: return
        val slot = cur() ?: return
        val p = Ui.p
        Ui.rounded(context, r[0], r[1], r[2], r[3], Ui.blend(p.panel, 0xFF000000.toInt(), 0.25f))
        Ui.outline(context, r[0], r[1], r[2], r[3], Ui.withAlpha(p.muted, 0.3f))
        val sprite = Sprites.forSlot(slot)
        if (sprite != null) {
            Sprites.draw(context, sprite, r[0] + 2, r[1] + 2, r[2] - 4)
        } else {
            context.drawText(textRenderer, "No sprite", r[0] + 5, r[1] + r[3] / 2 - 4, p.muted, false)
        }
    }

    private fun drawTypeChips(context: DrawContext) {
        val r = chipRect ?: return
        val entry = cur()?.let { ClientCatalog.find(it.species) } ?: return
        var x = r[0]
        for (type in entry.types) {
            val color = (typeColors[type] ?: 0xFF888888).toInt()
            val label = type.uppercase()
            val w = textRenderer.getWidth(label) + 8
            Ui.rounded(context, x, r[1], w, 10, color)
            context.drawText(textRenderer, label, x + 4, r[1] + 1, 0xFFFFFFFF.toInt(), true)
            x += w + 4
        }
        context.drawText(textRenderer, "Gen ${entry.generation}  #${entry.dex}", x + 2, r[1] + 1, Ui.p.muted, false)
    }

    private fun fmt(v: Double): String = if (v == v.toLong().toDouble()) v.toLong().toString() else "%.2f".format(v)

    private fun buildDashboard() {
        val listW = min(150, cw / 2 - 4)
        val search = TextFieldWidget(textRenderer, cx, cy, listW, 16, Text.empty())
        search.setPlaceholder(Text.literal("Search NPCs").formatted(Formatting.DARK_GRAY))
        val recover = DraftRecovery.draft != null && ClientState.canEdit
        val panel = ListPanel(cx, cy + 20, listW, ch - 24 - (if (recover) 22 else 0)) { key ->
            ClientState.selected = key
            sendId("select", key)
        }
        panel.onDoubleClick = { key ->
            if (ClientState.selectedData?.id == key) {
                beginEdit()
                rebuild()
            } else {
                toast("Loading that NPC, try again.", false)
            }
        }
        panel.entries = ClientState.npcs.map {
            ListPanel.Entry(it.id, it.name, if (it.disabled) "off" else if (it.trainer) "T" else if (it.loaded) "" else "…", it.disabled)
        }
        panel.selectedKey = ClientState.selected
        search.setChangedListener { panel.filter = it }
        addDrawableChild(search)
        addDrawableChild(panel)
        dashPanel = panel
        if (recover) {
            addDrawableChild(FlatButton(cx, cy + ch - 20, listW, 18, "Restore unsaved draft", accent = true, tip = "Bring back the NPC you were editing") {
                val saved = DraftRecovery.draft
                if (saved != null) {
                    draft = NpcData.fromNbt(saved)
                    isNew = DraftRecovery.isNew
                    moveNow = false
                    baseline = NpcData().toNbt()
                    lastSnapshot = draft.toNbt()
                    undoStack.clear()
                    redoStack.clear()
                    DraftRecovery.clear()
                    tab = Tab.OVERVIEW
                    rebuild()
                }
            })
        }
        val rx = cx + listW + 8
        val rw = cw - listW - 8
        val sel = ClientState.selectedData
        val hasSel = sel != null
        val bh = 18
        val rows = 5
        val buttonsTop = cy + ch - rows * (bh + 4)
        previewRect = intArrayOf(rx, cy, rw, buttonsTop - cy - 36)
        if (sel != null) {
            val pos = "${sel.x.toInt()}, ${sel.y.toInt()}, ${sel.z.toInt()}"
            lines.add(Label(rx, buttonsTop - 32, Ui.prettyClass(sel.npcClass) + "  ·  " + sel.id))
            lines.add(Label(rx, buttonsTop - 20, sel.dimension.substringAfter(':') + "  " + pos))
        } else {
            lines.add(Label(rx, buttonsTop - 26, "No NPC selected"))
        }
        val half = rw / 2 - 2
        val canEdit = ClientState.canEdit
        var row = 0
        fun button(col: Int, text: String, accent: Boolean, danger: Boolean, enabled: Boolean, tip: String?, action: () -> Unit) {
            val bx = rx + col * (half + 4)
            val by = buttonsTop + row * (bh + 4)
            val b = FlatButton(bx, by, half, bh, text, accent, danger, tip) { action() }
            b.active = enabled
            addDrawableChild(b)
        }
        button(0, "Create New", true, false, canEdit, "Start a brand new NPC") {
            beginNew(null)
            rebuild()
        }
        button(1, "Edit Selected", false, false, hasSel, "Edit the selected NPC") {
            beginEdit()
            rebuild()
        }
        row = 1
        button(0, "Duplicate", false, false, hasSel && canEdit, "Copy the NPC to your position") { sendId("duplicate", ClientState.selected) }
        button(1, "Teleport", false, false, hasSel && canEdit, "Teleport to the NPC") {
            sendId("teleport", ClientState.selected)
            client?.setScreen(null)
        }
        row = 2
        button(0, "Respawn", false, false, hasSel && canEdit, "Respawn the NPC at its saved position") { sendId("spawn", ClientState.selected) }
        button(1, "Delete", false, true, hasSel && ClientState.canDelete, "Permanently delete the NPC") {
            val id = ClientState.selected
            val name = sel?.displayName ?: id
            client?.setScreen(ConfirmScreen({ yes ->
                if (yes) sendId("delete", id)
                client?.setScreen(this)
            }, Text.literal("Delete NPC?"), Text.literal("This permanently deletes \"$name\" and removes it from the world.")))
        }
        row = 3
        val third = (rw - 8) / 3
        val libraryY = buttonsTop + row * (bh + 4)
        addDrawableChild(FlatButton(rx, libraryY, third, bh, "Templates", tip = "Built-in and saved NPC templates") {
            client?.setScreen(TemplateScreen(this))
        })
        addDrawableChild(FlatButton(rx + third + 4, libraryY, third, bh, "Manage", tip = "Manage every NPC in the world") {
            client?.setScreen(ManagementScreen(this))
        })
        addDrawableChild(FlatButton(rx + (third + 4) * 2, libraryY, third, bh, "Files", tip = "Files, datapack export and backups") {
            client?.setScreen(TransferScreen(this))
        })
        row = 4
        val modeLabel = "Wand mode: " + ClientState.mode.lowercase().replaceFirstChar { it.uppercase() }
        val modeButton = FlatButton(rx, buttonsTop + row * (bh + 4), rw, bh, modeLabel, tip = "Click to cycle the wand mode") {
            val nbt = NbtCompound()
            nbt.putBoolean("cycle", true)
            send("setmode", nbt)
        }
        addDrawableChild(modeButton)
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val rowH = rowHeight()
        val top = py + 26
        if (mouseX >= px + 4 && mouseX < px + sideW && mouseY >= top) {
            val index = ((mouseY - top) / rowH).toInt()
            val tabs = Tab.entries
            if (index in tabs.indices) {
                val t = tabs[index]
                if (t.locked == null && t != tab) {
                    tab = t
                    rebuild()
                }
                return true
            }
        }
        if (button == 0 && overPreview(mouseX, mouseY)) dragging = true
        return super.mouseClicked(mouseX, mouseY, button)
    }

    private fun rowHeight(): Int = ((ph - 34 - footerH - 26) / Tab.entries.size).coerceIn(11, 16)

    private fun resolvePreview(data: NpcData): LivingEntity? {
        val world = client?.world ?: return null
        val uuid = data.entityUuid
        if (tab == Tab.DASHBOARD && uuid != null) {
            for (e in world.entities) if (e.uuid == uuid && e is LivingEntity) {
                previewIsLive = true
                return e
            }
        }
        previewIsLive = false
        val key = data.npcClass + "|" + data.aspects.joinToString(",") + "|" + (if (data.skin.enabled) data.skin.png.contentHashCode() else 0) + data.skin.slim
        if (key != previewKey || previewEntity == null) {
            previewKey = key
            previewEntity = runCatching { CobblemonBridge.previewEntity(world, data) }.getOrNull()
        }
        return previewEntity
    }

    override fun renderBackground(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val p = Ui.p
        context.fill(0, 0, width, height, Ui.withAlpha(p.background, ease(openAnim)))
        Ui.rounded(context, px, py, pw, ph, p.panel)
        Ui.outline(context, px, py, pw, ph, Ui.withAlpha(p.accent, 0.55f))
        context.fill(px + 1, py + 20, px + pw - 1, py + 21, Ui.withAlpha(p.accent, 0.35f))
        val titleName = if (tab != Tab.DASHBOARD && draft.displayName.isNotBlank()) " · " + draft.displayName.take(24) else ""
        val crumb = if (tab != Tab.DASHBOARD) " > " + Lang.t(tab.label) else ""
        context.drawText(textRenderer, textRenderer.trimToWidth(Lang.t("NPC EDITOR") + titleName + crumb + (if (dirtyNow) " *" else ""), pw - 150), px + 10, py + 7, p.accent, false)
        if (tab == Tab.DASHBOARD) {
            val stats = "${ClientState.npcs.size} NPCs, ${ClientState.npcs.count { it.trainer }} trainers"
            context.drawText(textRenderer, stats, px + 90, py + 7, p.muted, false)
        }
        val permName = when {
            ClientState.perm >= 3 -> "Administrator"
            ClientState.perm == 2 -> "NPC Builder"
            else -> "Viewer · read-only"
        }
        context.drawText(textRenderer, permName, px + pw - 10 - textRenderer.getWidth(permName), py + 7, p.muted, false)
        val rowH = rowHeight()
        val top = py + 26
        val tabs = Tab.entries
        Ui.rounded(context, px + 4, py + 24, sideW - 4, ph - 28 - footerH + 2, Ui.withAlpha(p.highlight, 0.45f))
        val targetY = (top + tabs.indexOf(tab) * rowH).toFloat()
        if (indicatorY < 0) indicatorY = targetY
        indicatorY += (targetY - indicatorY) * p.animation
        Ui.rounded(context, px + 6, indicatorY.toInt(), sideW - 8, rowH, Ui.withAlpha(p.accent, 0.2f))
        context.fill(px + 6, indicatorY.toInt() + 1, px + 8, indicatorY.toInt() + rowH - 1, p.accent)
        for ((i, t) in tabs.withIndex()) {
            val ry = top + i * rowH
            val hovered = mouseX >= px + 4 && mouseX < px + sideW && mouseY >= ry && mouseY < ry + rowH
            val color = when {
                t.locked != null -> Ui.withAlpha(p.muted, 0.55f)
                t == tab -> p.accent
                hovered -> p.text
                else -> p.muted
            }
            context.fill(px + 10, ry + 3, px + 12, ry + rowH - 3, Ui.withAlpha(tabColor(t), if (t == tab) 1f else 0.55f))
            context.drawText(textRenderer, Lang.t(t.label), px + 15, ry + (rowH - 8) / 2, color, false)
            val tabIssues = issueCache.filter { it.tab == t }
            if (tabIssues.isNotEmpty()) {
                Ui.rounded(context, px + sideW - 12, ry + rowH / 2 - 2, 4, 4, if (tabIssues.any { it.error }) p.danger else p.accent)
            }
            if (t.locked != null && rowH >= 14) {
                val tag = t.locked
                context.drawText(textRenderer, tag.removePrefix("Phase "), px + sideW - 12, ry + (rowH - 8) / 2, Ui.withAlpha(p.muted, 0.45f), false)
            }
        }
        for (l in labels) context.drawText(textRenderer, Lang.t(l.text), l.x, l.y, p.muted, false)
        for (l in lines) context.drawText(textRenderer, trim(Lang.t(l.text), cw), l.x, l.y, p.muted, false)
        if (tab.locked != null) {
            val msg = "${tab.label} arrives in ${tab.locked}."
            context.drawText(textRenderer, msg, cx, cy + 4, p.muted, false)
        }
        drawPreview(context, mouseX, mouseY)
        drawTypeChips(context)
        drawSlotSprite(context)
        drawSkinFlat(context)
    }

    private fun trim(text: String, max: Int): String = textRenderer.trimToWidth(text, max)

    private fun drawModel(context: DrawContext, r: IntArray, nameH: Int, entity: LivingEntity, data: NpcData) {
        val oldBody = entity.bodyYaw
        val oldYaw = entity.yaw
        val oldHead = entity.headYaw
        val oldPitch = entity.pitch
        val oldAge = entity.age
        val yaw = 180f + previewYaw
        entity.bodyYaw = yaw
        entity.yaw = yaw
        entity.headYaw = yaw
        entity.pitch = 0f
        if (!previewIsLive) {
            entity.age = (System.currentTimeMillis() / 50L).toInt()
            entity.getAttributeInstance(EntityAttributes.GENERIC_SCALE)?.baseValue = data.scale.toDouble()
        }
        val scaleNow = entity.scale.coerceAtLeast(0.1f)
        val baseHeight = (entity.height / scaleNow).coerceAtLeast(0.8f)
        val areaH = r[3] - nameH - 26
        val size = (areaH / baseHeight * 0.9f * previewZoom).coerceAtLeast(8f)
        val centerX = r[0] + r[2] / 2f
        val feetY = r[1] + r[3] - 16f
        val centerY = feetY - (entity.height / 2f + 0.0625f) * size
        context.enableScissor(r[0] + 1, r[1] + 1, r[0] + r[2] - 1, r[1] + r[3] - 1)
        try {
            InventoryScreen.drawEntity(
                context, centerX, centerY, size, Vector3f(0f, entity.height / 2f + 0.0625f, 0f),
                Quaternionf().rotateZ(Math.PI.toFloat()), null, entity
            )
        } finally {
            context.disableScissor()
            entity.bodyYaw = oldBody
            entity.yaw = oldYaw
            entity.headYaw = oldHead
            entity.pitch = oldPitch
            if (!previewIsLive) entity.age = oldAge
        }
    }

    private fun overPreview(mouseX: Double, mouseY: Double): Boolean {
        val r = previewRect ?: return false
        return mouseX >= r[0] && mouseX < r[0] + r[2] && mouseY >= r[1] && mouseY < r[1] + r[3]
    }

    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, deltaX: Double, deltaY: Double): Boolean {
        if (dragging) {
            previewYaw = (previewYaw + deltaX.toFloat() * 1.4f) % 360f
            return true
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY)
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        dragging = false
        return super.mouseReleased(mouseX, mouseY, button)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontalAmount: Double, verticalAmount: Double): Boolean {
        if (overPreview(mouseX, mouseY)) {
            previewZoom = (previewZoom + verticalAmount.toFloat() * 0.1f).coerceIn(0.5f, 2.5f)
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount)
    }

    private fun drawPreview(context: DrawContext, mouseX: Int, mouseY: Int) {
        val r = previewRect ?: return
        val p = Ui.p
        val data = (if (tab == Tab.DASHBOARD) ClientState.selectedData else draft) ?: run {
            Ui.rounded(context, r[0], r[1], r[2], r[3], Ui.blend(p.panel, 0xFF000000.toInt(), 0.25f))
            Ui.outline(context, r[0], r[1], r[2], r[3], Ui.withAlpha(p.muted, 0.3f))
            return
        }
        Ui.rounded(context, r[0], r[1], r[2], r[3], Ui.blend(p.panel, 0xFF000000.toInt(), 0.25f))
        Ui.outline(context, r[0], r[1], r[2], r[3], Ui.withAlpha(p.muted, 0.3f))
        context.fill(r[0] + 1, r[1] + r[3] - 1, r[0] + r[2] - 1, r[1] + r[3], Ui.withAlpha(p.accent, 0.4f))
        val entity = resolvePreview(data)
        val nameH = if (data.nameVisible) 12 else 0
        val drawn = entity != null && !data.invisible && runCatching { drawModel(context, r, nameH, entity, data) }.isSuccess
        if (!drawn) {
            if (data.invisible) {
                context.drawText(textRenderer, "Invisible", r[0] + 6, r[1] + 16, p.muted, false)
            } else if (data.skin.enabled && data.skin.png.isNotEmpty()) {
                val s = max(1, min((r[3] - nameH - 10) / 32, (r[2] - 8) / 16))
                SkinPreview.drawFront(context, data.skin.png, r[0] + r[2] / 2, r[1] + nameH + 6, s, data.skin.slim)
            } else {
                context.drawText(textRenderer, "Preview unavailable", r[0] + 6, r[1] + 16, p.muted, false)
            }
        }
        if (r[3] > 50) {
            val hint = if (textRenderer.getWidth("drag: rotate   scroll: zoom") <= r[2] - 8) "drag: rotate   scroll: zoom" else "drag / scroll"
            context.drawText(textRenderer, hint, r[0] + 4, r[1] + r[3] - 11, Ui.withAlpha(p.muted, 0.7f), false)
        }
        if (data.nameVisible) {
            val name = NpcApplier.buildName(data)
            context.drawCenteredTextWithShadow(textRenderer, name, r[0] + r[2] / 2, r[1] + 4, 0xFFFFFFFF.toInt())
        }
    }

    override fun render(context: DrawContext, mouseX: Int, mouseY: Int, delta: Float) {
        val wall = System.currentTimeMillis()
        if (wall - issueStamp > 400) {
            issueStamp = wall
            if (tab != Tab.DASHBOARD) {
                issueCache = DraftValidator.check(draft, isNew)
                dirtyNow = dirty()
            } else {
                issueCache = emptyList()
                dirtyNow = false
            }
        }
        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.1f)
        lastFrame = now
        val speed = (Ui.p.animation * 4f).coerceIn(0.3f, 3f)
        if (!Ui.p.animations) {
            openAnim = 1f
            tabAnim = 1f
        } else {
            openAnim = min(1f, openAnim + dt * 6f * speed)
            tabAnim = min(1f, tabAnim + dt * 9f * speed)
        }
        super.render(context, mouseX, mouseY, delta)
        val p = Ui.p
        if (width < 330 || height < 240) {
            context.drawCenteredTextWithShadow(textRenderer, Text.literal("The window is small. Lower the GUI scale for the best layout."), width / 2, 4, p.accent)
        }
        if (openAnim < 1f) context.fill(px, py, px + pw, py + ph, Ui.withAlpha(p.panel, 1f - ease(openAnim)))
        if (tabAnim < 1f) context.fill(cx - 4, cy - 2, px + pw - 6, py + ph - footerH - 4, Ui.withAlpha(p.panel, 1f - ease(tabAnim)))
        val fy = py + ph - footerH
        Ui.toast(context, textRenderer, px + 10, fy + 5, (pw - 340).coerceAtLeast(40))
        if (p.tooltips) {
            val tipped = children().firstOrNull {
                it is TipProvider && it is ClickableWidget && it.isHovered && (it as TipProvider).tip != null
            }
            if (tipped is TipProvider) {
                context.drawTooltip(textRenderer, Text.literal(Lang.t(tipped.tip ?: "")), mouseX, mouseY)
            } else {
                val rowH = rowHeight()
                val top = py + 26
                if (mouseX >= px + 4 && mouseX < px + sideW && mouseY >= top) {
                    val index = ((mouseY - top) / rowH).toInt()
                    val t = Tab.entries.getOrNull(index)
                    if (t != null) {
                        context.drawTooltip(textRenderer, Text.literal(Lang.t(tabHint(t))), mouseX, mouseY)
                    }
                }
            }
        }
    }
}