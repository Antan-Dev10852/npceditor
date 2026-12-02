package antan.npceditor.data

import antan.npceditor.config.NpcEditorConfig
import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement
import net.minecraft.nbt.NbtList
import net.minecraft.nbt.NbtString
import java.util.UUID

class NpcData(var id: String = "") {
    var displayName = "NPC"
    var description = ""
    var title = ""
    var nameVisible = true
    var nameColor = "white"
    var nameBold = false
    var nameItalic = false
    var npcClass = ""
    var aspects: MutableList<String> = mutableListOf()
    var scale = 1.0f
    var invulnerable = true
    var persistent = true
    var gravity = true
    var pushable = false
    var glowing = false
    var invisible = false
    var autoRespawn = true
    var disabled = false
    var movement = MovementType.LOOK_AT_PLAYERS
    var movementSpeed = 0.25f
    var dimension = "minecraft:overworld"
    var x = 0.0
    var y = 0.0
    var z = 0.0
    var yaw = 0f
    var pitch = 0f
    var positionSaved = true
    var entityUuid: UUID? = null
    var owner: UUID? = null
    var ownerName = ""
    var createdAt = 0L
    var template = ""
    var revision = 0
    var extra = NbtCompound()
    var trainer = TrainerData()
    var interaction = InteractionData()
    var group = ""
    var waypoints: MutableList<Waypoint> = mutableListOf()
    var pathLoop = true
    var pathPauseSeconds = 3
    var wanderRadius = 8
    var schedule = ScheduleData()
    var tournament = TournamentData()
    var skin = SkinData()

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putString("id", id)
        nbt.putString("displayName", displayName)
        nbt.putString("description", description)
        nbt.putString("title", title)
        nbt.putBoolean("nameVisible", nameVisible)
        nbt.putString("nameColor", nameColor)
        nbt.putBoolean("nameBold", nameBold)
        nbt.putBoolean("nameItalic", nameItalic)
        nbt.putString("npcClass", npcClass)
        val list = NbtList()
        aspects.forEach { list.add(NbtString.of(it)) }
        nbt.put("aspects", list)
        nbt.putFloat("scale", scale)
        nbt.putBoolean("invulnerable", invulnerable)
        nbt.putBoolean("persistent", persistent)
        nbt.putBoolean("gravity", gravity)
        nbt.putBoolean("pushable", pushable)
        nbt.putBoolean("glowing", glowing)
        nbt.putBoolean("invisible", invisible)
        nbt.putBoolean("autoRespawn", autoRespawn)
        nbt.putBoolean("disabled", disabled)
        nbt.putString("movement", movement.name)
        nbt.putFloat("movementSpeed", movementSpeed)
        nbt.putString("dimension", dimension)
        nbt.putDouble("x", x)
        nbt.putDouble("y", y)
        nbt.putDouble("z", z)
        nbt.putFloat("yaw", yaw)
        nbt.putFloat("pitch", pitch)
        nbt.putBoolean("positionSaved", positionSaved)
        entityUuid?.let { nbt.putString("entityUuid", it.toString()) }
        owner?.let { nbt.putString("owner", it.toString()) }
        nbt.putString("ownerName", ownerName)
        nbt.putLong("createdAt", createdAt)
        nbt.putString("template", template)
        nbt.putInt("revision", revision)
        nbt.put("extra", extra.copy())
        nbt.put("trainer", trainer.toNbt())
        nbt.put("interaction", interaction.toNbt())
        nbt.putString("group", group)
        val wp = NbtList()
        waypoints.forEach { wp.add(it.toNbt()) }
        nbt.put("waypoints", wp)
        nbt.putBoolean("pathLoop", pathLoop)
        nbt.putInt("pathPause", pathPauseSeconds)
        nbt.putInt("wanderRadius", wanderRadius)
        nbt.put("schedule", schedule.toNbt())
        nbt.put("tournament", tournament.toNbt())
        nbt.put("skin", skin.toNbt())
        return nbt
    }

    fun copy(): NpcData = fromNbt(toNbt())

    companion object {
        private fun NbtCompound.bool(key: String, default: Boolean) = if (contains(key)) getBoolean(key) else default
        private fun NbtCompound.float(key: String, default: Float) = if (contains(key)) getFloat(key) else default
        private fun NbtCompound.double(key: String, default: Double) = if (contains(key)) getDouble(key) else default
        private fun NbtCompound.str(key: String, default: String) = if (contains(key)) getString(key) else default
        private fun uuidOf(value: String): UUID? = if (value.isBlank()) null else runCatching { UUID.fromString(value) }.getOrNull()

        fun fromNbt(nbt: NbtCompound): NpcData {
            val d = NpcData(nbt.getString("id"))
            d.displayName = nbt.str("displayName", d.displayName)
            d.description = nbt.getString("description")
            d.title = nbt.getString("title")
            d.nameVisible = nbt.bool("nameVisible", true)
            d.nameColor = nbt.str("nameColor", "white")
            d.nameBold = nbt.getBoolean("nameBold")
            d.nameItalic = nbt.getBoolean("nameItalic")
            d.npcClass = nbt.getString("npcClass")
            val list = nbt.getList("aspects", NbtElement.STRING_TYPE.toInt())
            for (i in 0 until list.size) d.aspects.add(list.getString(i))
            d.scale = nbt.float("scale", 1.0f)
            d.invulnerable = nbt.bool("invulnerable", true)
            d.persistent = nbt.bool("persistent", true)
            d.gravity = nbt.bool("gravity", true)
            d.pushable = nbt.bool("pushable", false)
            d.glowing = nbt.getBoolean("glowing")
            d.invisible = nbt.getBoolean("invisible")
            d.autoRespawn = nbt.bool("autoRespawn", true)
            d.disabled = nbt.getBoolean("disabled")
            d.movement = MovementType.parse(nbt.getString("movement"))
            d.movementSpeed = nbt.float("movementSpeed", 0.25f)
            d.dimension = nbt.str("dimension", "minecraft:overworld")
            d.x = nbt.double("x", 0.0)
            d.y = nbt.double("y", 0.0)
            d.z = nbt.double("z", 0.0)
            d.yaw = nbt.getFloat("yaw")
            d.pitch = nbt.getFloat("pitch")
            d.positionSaved = nbt.bool("positionSaved", true)
            d.entityUuid = uuidOf(nbt.getString("entityUuid"))
            d.owner = uuidOf(nbt.getString("owner"))
            d.ownerName = nbt.getString("ownerName")
            d.createdAt = nbt.getLong("createdAt")
            d.template = nbt.getString("template")
            d.revision = nbt.getInt("revision")
            d.extra = nbt.getCompound("extra")
            d.trainer = TrainerData.fromNbt(nbt.getCompound("trainer"))
            d.interaction = InteractionData.fromNbt(nbt.getCompound("interaction"))
            d.group = nbt.getString("group")
            val wp = nbt.getList("waypoints", NbtElement.COMPOUND_TYPE.toInt())
            d.waypoints = (0 until wp.size).map { Waypoint.fromNbt(wp.getCompound(it)) }.toMutableList()
            d.pathLoop = nbt.bool("pathLoop", true)
            d.pathPauseSeconds = if (nbt.contains("pathPause")) nbt.getInt("pathPause") else 3
            d.wanderRadius = if (nbt.contains("wanderRadius")) nbt.getInt("wanderRadius") else 8
            d.schedule = ScheduleData.fromNbt(nbt.getCompound("schedule"))
            d.tournament = TournamentData.fromNbt(nbt.getCompound("tournament"))
            d.skin = SkinData.fromNbt(nbt.getCompound("skin"))
            return d
        }

        fun fromConfig(config: NpcEditorConfig): NpcData {
            val d = NpcData("")
            val c = config.defaults
            d.nameVisible = c.nameVisible
            d.nameColor = c.nameColor
            d.invulnerable = c.invulnerable
            d.persistent = c.persistent
            d.gravity = c.gravity
            d.pushable = c.pushable
            d.glowing = c.glowing
            d.invisible = c.invisible
            d.autoRespawn = c.autoRespawn
            d.movement = MovementType.parse(c.movement)
            d.movementSpeed = c.movementSpeed
            d.scale = c.scale
            d.npcClass = config.defaultNpcClass
            d.trainer.format = config.trainer.defaultFormat
            d.trainer.cooldownSeconds = config.trainer.defaultCooldownSeconds
            return d
        }
    }
}
