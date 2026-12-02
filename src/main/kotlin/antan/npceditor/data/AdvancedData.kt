package antan.npceditor.data

import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement
import net.minecraft.nbt.NbtList
import net.minecraft.nbt.NbtString

class Waypoint(var x: Double = 0.0, var y: Double = 0.0, var z: Double = 0.0) {
    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putDouble("x", x)
        nbt.putDouble("y", y)
        nbt.putDouble("z", z)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound) = Waypoint(nbt.getDouble("x"), nbt.getDouble("y"), nbt.getDouble("z"))
    }
}

enum class ScheduleMode(val label: String) {
    HIDE("Hide when closed"),
    BUSY("Stay, but unavailable");

    companion object {
        fun parse(value: String?): ScheduleMode = entries.firstOrNull { it.name.equals(value, true) } ?: HIDE
    }
}

enum class WeatherCondition(val label: String) {
    ANY("Any weather"),
    CLEAR("Clear only"),
    RAIN("Rain only"),
    THUNDER("Thunder only");

    companion object {
        fun parse(value: String?): WeatherCondition = entries.firstOrNull { it.name.equals(value, true) } ?: ANY
    }
}

class ScheduleSlot(var fromTick: Int = 0, var x: Double = 0.0, var y: Double = 0.0, var z: Double = 0.0) {
    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putInt("from", fromTick)
        nbt.putDouble("x", x)
        nbt.putDouble("y", y)
        nbt.putDouble("z", z)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound) = ScheduleSlot(nbt.getInt("from"), nbt.getDouble("x"), nbt.getDouble("y"), nbt.getDouble("z"))
    }
}

class ScheduleData {
    var enabled = false
    var fromTick = 0
    var toTick = 12000
    var mode = ScheduleMode.HIDE
    var weather = WeatherCondition.ANY
    var busyMessage = ""
    var slots: MutableList<ScheduleSlot> = mutableListOf()

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putBoolean("enabled", enabled)
        nbt.putInt("from", fromTick)
        nbt.putInt("to", toTick)
        nbt.putString("mode", mode.name)
        nbt.putString("weather", weather.name)
        nbt.putString("busyMessage", busyMessage)
        val list = NbtList()
        slots.forEach { list.add(it.toNbt()) }
        nbt.put("slots", list)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound): ScheduleData {
            val s = ScheduleData()
            s.enabled = nbt.getBoolean("enabled")
            s.fromTick = nbt.getInt("from")
            s.toTick = if (nbt.contains("to")) nbt.getInt("to") else 12000
            s.mode = ScheduleMode.parse(nbt.getString("mode"))
            s.weather = WeatherCondition.parse(nbt.getString("weather"))
            s.busyMessage = nbt.getString("busyMessage")
            val list = nbt.getList("slots", NbtElement.COMPOUND_TYPE.toInt())
            s.slots = (0 until list.size).map { ScheduleSlot.fromNbt(list.getCompound(it)) }.toMutableList()
            return s
        }
    }
}

class TournamentData {
    var enabled = false
    var title = "Tournament"
    var opponents: MutableList<String> = mutableListOf()
    var entryRequirements: MutableList<Requirement> = mutableListOf()
    var prizes: MutableList<RewardEntry> = mutableListOf()
    var eliminateOnLoss = true

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putBoolean("enabled", enabled)
        nbt.putString("title", title)
        val o = NbtList()
        opponents.forEach { o.add(NbtString.of(it)) }
        nbt.put("opponents", o)
        nbt.put("entryRequirements", Requirement.writeList(entryRequirements))
        val p = NbtList()
        prizes.forEach { p.add(it.toNbt()) }
        nbt.put("prizes", p)
        nbt.putBoolean("eliminateOnLoss", eliminateOnLoss)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound): TournamentData {
            val t = TournamentData()
            t.enabled = nbt.getBoolean("enabled")
            t.title = if (nbt.contains("title")) nbt.getString("title") else "Tournament"
            val o = nbt.getList("opponents", NbtElement.STRING_TYPE.toInt())
            t.opponents = (0 until o.size).map { o.getString(it) }.toMutableList()
            t.entryRequirements = Requirement.readList(nbt, "entryRequirements")
            val p = nbt.getList("prizes", NbtElement.COMPOUND_TYPE.toInt())
            t.prizes = (0 until p.size).map { RewardEntry.fromNbt(p.getCompound(it)) }.toMutableList()
            t.eliminateOnLoss = if (nbt.contains("eliminateOnLoss")) nbt.getBoolean("eliminateOnLoss") else true
            return t
        }
    }
}
