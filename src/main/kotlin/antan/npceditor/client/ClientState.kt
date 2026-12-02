package antan.npceditor.client

import antan.npceditor.data.NpcData
import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement

data class NpcSummary(
    val id: String,
    val name: String,
    val npcClass: String,
    val dimension: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val disabled: Boolean,
    val loaded: Boolean,
    val trainer: Boolean,
    val template: String,
    val owner: String,
    val group: String
)

class SkinResult(val ok: Boolean, val png: ByteArray, val slim: Boolean, val source: String, val reference: String)

data class TemplateSummary(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val builtin: Boolean,
    val favorite: Boolean,
    val trainer: Boolean,
    val owner: String
)

class Palette {
    var accent = 0xFFFFCB05.toInt()
    var secondary = 0xFF3B5BA7.toInt()
    var background = 0xD0101018.toInt()
    var panel = 0xF01B1B26.toInt()
    var highlight = 0xFF2A2A3A.toInt()
    var text = 0xFFFFFFFF.toInt()
    var muted = 0xFFA0A0B0.toInt()
    var danger = 0xFFE04646.toInt()
    var success = 0xFF4CD964.toInt()
    var animation = 0.25f
    var tooltips = true
    var animations = true
    var sprites = true
    var sounds = true
    var highContrast = false
    var spriteNamespace = "xaerominimap"
    var spriteRoot = "entity/icon/sprite"
    var maxWidth = 440
    var maxHeight = 280
}

object ClientState {
    var perm = 0
    var mode = "CREATION"
    var selected = ""
    var npcs: List<NpcSummary> = emptyList()
    var selectedData: NpcData? = null
    var defaults = NpcData()
    var classes: List<String> = emptyList()
    var minScale = 0.1f
    var maxScale = 5.0f
    var maxSpeed = 1.0f
    var maxName = 48
    var maxTitle = 32
    var maxDescription = 256
    var maxId = 32
    var maxPokemonLevel = 100
    var maxTeam = 6
    var maxEvTotal = 510
    var maxEvPerStat = 252
    var maxDialogue = 480
    var palette = Palette()
    var startMode = "dashboard"
    var hint: NbtCompound? = null
    var message = ""
    var messageError = false
    var messageTime = 0L
    var saved = false
    var templates: List<TemplateSummary> = emptyList()
    var files: List<String> = emptyList()
    var templateDraft: NpcData? = null
    var skinResult: SkinResult? = null

    val canEdit get() = perm >= 2
    val canDelete get() = perm >= 2

    private fun color(value: String, fallback: Int): Int {
        val hex = value.trim().removePrefix("#")
        val parsed = hex.toLongOrNull(16) ?: return fallback
        return when (hex.length) {
            6 -> (parsed or 0xFF000000L).toInt()
            8 -> parsed.toInt()
            else -> fallback
        }
    }

    fun apply(nbt: NbtCompound) {
        perm = nbt.getInt("perm")
        mode = nbt.getString("mode")
        selected = nbt.getString("selected")
        val list = nbt.getList("npcs", NbtElement.COMPOUND_TYPE.toInt())
        npcs = (0 until list.size).map {
            val s = list.getCompound(it)
            NpcSummary(
                s.getString("id"), s.getString("name"), s.getString("npcClass"), s.getString("dimension"),
                s.getDouble("x"), s.getDouble("y"), s.getDouble("z"), s.getBoolean("disabled"), s.getBoolean("loaded"), s.getBoolean("trainer"), s.getString("template"), s.getString("owner"), s.getString("group")
            )
        }
        selectedData = if (nbt.contains("selectedData")) NpcData.fromNbt(nbt.getCompound("selectedData")) else null
        defaults = NpcData.fromNbt(nbt.getCompound("defaults"))
        val cl = nbt.getList("classes", NbtElement.STRING_TYPE.toInt())
        classes = (0 until cl.size).map { cl.getString(it) }
        val l = nbt.getCompound("limits")
        minScale = l.getFloat("minScale")
        maxScale = l.getFloat("maxScale")
        maxSpeed = l.getFloat("maxSpeed")
        maxName = l.getInt("maxName")
        maxTitle = l.getInt("maxTitle")
        maxDescription = l.getInt("maxDescription")
        maxId = l.getInt("maxId")
        maxPokemonLevel = l.getInt("maxPokemonLevel").coerceAtLeast(1)
        maxTeam = l.getInt("maxTeam").coerceAtLeast(1)
        maxEvTotal = l.getInt("maxEvTotal")
        maxEvPerStat = l.getInt("maxEvPerStat")
        maxDialogue = l.getInt("maxDialogue").coerceAtLeast(60)
        val u = nbt.getCompound("ui")
        val p = Palette()
        p.accent = color(u.getString("accent"), p.accent)
        p.secondary = color(u.getString("secondary"), p.secondary)
        p.background = color(u.getString("background"), p.background)
        p.panel = color(u.getString("panel"), p.panel)
        p.highlight = color(u.getString("highlight"), p.highlight)
        p.text = color(u.getString("text"), p.text)
        p.muted = color(u.getString("muted"), p.muted)
        p.danger = color(u.getString("danger"), p.danger)
        p.success = color(u.getString("success"), p.success)
        p.animation = u.getFloat("animation").coerceIn(0.02f, 1f)
        p.tooltips = u.getBoolean("tooltips")
        p.animations = u.getBoolean("animations")
        p.sprites = u.getBoolean("sprites")
        p.sounds = u.getBoolean("sounds")
        if (u.getString("spriteNamespace").isNotBlank()) p.spriteNamespace = u.getString("spriteNamespace")
        if (u.getString("spriteRoot").isNotBlank()) p.spriteRoot = u.getString("spriteRoot")
        p.maxWidth = u.getInt("maxWidth").coerceAtLeast(300)
        p.maxHeight = u.getInt("maxHeight").coerceAtLeast(220)
        p.highContrast = u.getBoolean("contrast")
        if (p.highContrast) {
            p.text = 0xFFFFFFFF.toInt()
            p.muted = 0xFFD8D8E4.toInt()
            p.highlight = 0xFF34344A.toInt()
            p.panel = 0xFF101018.toInt()
            p.success = 0xFF3DDCFF.toInt()
            p.danger = 0xFFFFA000.toInt()
        }
        palette = p
        startMode = nbt.getString("startMode")
        hint = if (nbt.contains("hint")) nbt.getCompound("hint") else null
        saved = nbt.getBoolean("saved")
        val tl = nbt.getList("templates", NbtElement.COMPOUND_TYPE.toInt())
        templates = (0 until tl.size).map {
            val c = tl.getCompound(it)
            TemplateSummary(
                c.getString("id"), c.getString("name"), c.getString("category"), c.getString("description"),
                c.getBoolean("builtin"), c.getBoolean("favorite"), c.getBoolean("trainer"), c.getString("owner")
            )
        }
        if (nbt.contains("files")) {
            val fl = nbt.getList("files", NbtElement.STRING_TYPE.toInt())
            files = (0 until fl.size).map { fl.getString(it) }
        }
        skinResult = if (nbt.contains("skinResult")) nbt.getCompound("skinResult").let {
            SkinResult(it.getBoolean("ok"), it.getByteArray("png"), it.getBoolean("slim"), it.getString("source"), it.getString("reference"))
        } else null
        templateDraft = if (nbt.contains("templateDraft")) NpcData.fromNbt(nbt.getCompound("templateDraft")) else null
        if (nbt.contains("message")) {
            message = nbt.getString("message")
            messageError = nbt.getBoolean("error")
            messageTime = System.currentTimeMillis()
            Feedback.play(messageError)
        }
    }
}
