package antan.npceditor.data

import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement
import net.minecraft.nbt.NbtList
import net.minecraft.nbt.NbtString

enum class LevelMode(val label: String, val description: String) {
    FIXED("Fixed levels", "Every Pokémon uses the level set in its slot."),
    SCALE_MAX("Match strongest", "Levels follow the player's highest-level Pokémon plus the offset."),
    SCALE_AVERAGE("Match average", "Levels follow the average level of the player's party plus the offset.");

    companion object {
        fun parse(value: String?): LevelMode = entries.firstOrNull { it.name.equals(value, true) } ?: FIXED
    }
}

class PokemonSlot {
    var species = ""
    var nickname = ""
    var level = 50
    var gender = ""
    var form = ""
    var aspects: MutableList<String> = mutableListOf()
    var ability = ""
    var nature = ""
    var heldItem = ""
    var moves: MutableList<String> = mutableListOf()
    var evs = IntArray(6)
    var ivs = IntArray(6) { 31 }
    var shiny = false

    fun copy(): PokemonSlot = fromNbt(toNbt())

    fun propertiesString(levelOverride: Int? = null): String {
        val parts = mutableListOf(species.substringAfter(':'), "level=${levelOverride ?: level}")
        if (shiny) parts.add("shiny=yes")
        if (gender.isNotBlank()) parts.add("gender=$gender")
        if (form.isNotBlank()) parts.add("form=$form")
        if (aspects.isNotEmpty()) parts.add("aspects=${aspects.joinToString(",")}")
        if (nature.isNotBlank()) parts.add("nature=$nature")
        if (ability.isNotBlank()) parts.add("ability=$ability")
        if (moves.isNotEmpty()) parts.add("moves=${moves.joinToString(",")}")
        if (heldItem.isNotBlank()) parts.add("held_item=$heldItem")
        return parts.joinToString(" ")
    }

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putString("species", species)
        nbt.putString("nickname", nickname)
        nbt.putInt("level", level)
        nbt.putString("gender", gender)
        nbt.putString("form", form)
        nbt.put("aspects", stringList(aspects))
        nbt.putString("ability", ability)
        nbt.putString("nature", nature)
        nbt.putString("heldItem", heldItem)
        nbt.put("moves", stringList(moves))
        nbt.putIntArray("evs", evs)
        nbt.putIntArray("ivs", ivs)
        nbt.putBoolean("shiny", shiny)
        return nbt
    }

    companion object {
        val STAT_NAMES = listOf("HP", "Atk", "Def", "SpA", "SpD", "Spe")

        fun stringList(values: List<String>): NbtList {
            val list = NbtList()
            values.forEach { list.add(NbtString.of(it)) }
            return list
        }

        fun readStrings(nbt: NbtCompound, key: String): MutableList<String> {
            val list = nbt.getList(key, NbtElement.STRING_TYPE.toInt())
            return (0 until list.size).map { list.getString(it) }.toMutableList()
        }

        fun fromNbt(nbt: NbtCompound): PokemonSlot {
            val s = PokemonSlot()
            s.species = nbt.getString("species")
            s.nickname = nbt.getString("nickname")
            s.level = if (nbt.contains("level")) nbt.getInt("level") else 50
            s.gender = nbt.getString("gender")
            s.form = nbt.getString("form")
            s.aspects = readStrings(nbt, "aspects")
            s.ability = nbt.getString("ability")
            s.nature = nbt.getString("nature")
            s.heldItem = nbt.getString("heldItem")
            s.moves = readStrings(nbt, "moves")
            val evs = nbt.getIntArray("evs")
            if (evs.size == 6) s.evs = evs
            val ivs = nbt.getIntArray("ivs")
            if (ivs.size == 6) s.ivs = ivs
            s.shiny = nbt.getBoolean("shiny")
            return s
        }
    }
}

enum class RematchMode(val label: String) {
    ALWAYS("Always available"),
    ONCE("Only once"),
    DAILY("Once per day"),
    WEEKLY("Once per week");

    companion object {
        fun parse(value: String?): RematchMode = entries.firstOrNull { it.name.equals(value, true) } ?: ALWAYS
    }
}

class TeamStage(var minWins: Int = 1) {
    var team: MutableList<PokemonSlot> = mutableListOf()
    var npcClass = ""
    var greeting = ""
    var playerWins = ""
    var playerLoses = ""

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putInt("minWins", minWins)
        nbt.putString("npcClass", npcClass)
        nbt.putString("greeting", greeting)
        nbt.putString("playerWins", playerWins)
        nbt.putString("playerLoses", playerLoses)
        val list = NbtList()
        team.forEach { list.add(it.toNbt()) }
        nbt.put("team", list)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound): TeamStage {
            val st = TeamStage(if (nbt.contains("minWins")) nbt.getInt("minWins") else 1)
            st.npcClass = nbt.getString("npcClass")
            st.greeting = nbt.getString("greeting")
            st.playerWins = nbt.getString("playerWins")
            st.playerLoses = nbt.getString("playerLoses")
            val list = nbt.getList("team", NbtElement.COMPOUND_TYPE.toInt())
            st.team = (0 until list.size).map { PokemonSlot.fromNbt(list.getCompound(it)) }.toMutableList()
            return st
        }
    }
}

class TrainerData {
    var enabled = false
    var format = "singles"
    var levelMode = LevelMode.FIXED
    var levelOffset = 0
    var minLevel = 1
    var maxLevel = 100
    var healPlayerBefore = false
    var healPlayerAfter = false
    var cooldownSeconds = 0
    var team: MutableList<PokemonSlot> = mutableListOf()
    var greeting = ""
    var battleIntro = ""
    var playerWins = ""
    var playerLoses = ""
    var cooldownMessage = ""
    var requirements: MutableList<Requirement> = mutableListOf()
    var lockedMessage = ""
    var rematchMode = RematchMode.ALWAYS
    var completedMessage = ""
    var stages: MutableList<TeamStage> = mutableListOf()
    var levelPerWin = 0
    var matchPartySize = false
    var rivalMode = false

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putBoolean("enabled", enabled)
        nbt.putString("format", format)
        nbt.putString("levelMode", levelMode.name)
        nbt.putInt("levelOffset", levelOffset)
        nbt.putInt("minLevel", minLevel)
        nbt.putInt("maxLevel", maxLevel)
        nbt.putBoolean("healPlayerBefore", healPlayerBefore)
        nbt.putBoolean("healPlayerAfter", healPlayerAfter)
        nbt.putInt("cooldownSeconds", cooldownSeconds)
        val list = NbtList()
        team.forEach { list.add(it.toNbt()) }
        nbt.put("team", list)
        nbt.putString("greeting", greeting)
        nbt.putString("battleIntro", battleIntro)
        nbt.putString("playerWins", playerWins)
        nbt.putString("playerLoses", playerLoses)
        nbt.putString("cooldownMessage", cooldownMessage)
        nbt.put("requirements", Requirement.writeList(requirements))
        nbt.putString("lockedMessage", lockedMessage)
        nbt.putString("rematchMode", rematchMode.name)
        nbt.putString("completedMessage", completedMessage)
        val st = NbtList()
        stages.forEach { st.add(it.toNbt()) }
        nbt.put("stages", st)
        nbt.putInt("levelPerWin", levelPerWin)
        nbt.putBoolean("matchPartySize", matchPartySize)
        nbt.putBoolean("rivalMode", rivalMode)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound): TrainerData {
            val t = TrainerData()
            t.enabled = nbt.getBoolean("enabled")
            t.format = if (nbt.contains("format")) nbt.getString("format") else "singles"
            t.levelMode = LevelMode.parse(nbt.getString("levelMode"))
            t.levelOffset = nbt.getInt("levelOffset")
            t.minLevel = if (nbt.contains("minLevel")) nbt.getInt("minLevel") else 1
            t.maxLevel = if (nbt.contains("maxLevel")) nbt.getInt("maxLevel") else 100
            t.healPlayerBefore = nbt.getBoolean("healPlayerBefore")
            t.healPlayerAfter = nbt.getBoolean("healPlayerAfter")
            t.cooldownSeconds = nbt.getInt("cooldownSeconds")
            val list = nbt.getList("team", NbtElement.COMPOUND_TYPE.toInt())
            t.team = (0 until list.size).map { PokemonSlot.fromNbt(list.getCompound(it)) }.toMutableList()
            t.greeting = nbt.getString("greeting")
            t.battleIntro = nbt.getString("battleIntro")
            t.playerWins = nbt.getString("playerWins")
            t.playerLoses = nbt.getString("playerLoses")
            t.cooldownMessage = nbt.getString("cooldownMessage")
            t.requirements = Requirement.readList(nbt, "requirements")
            t.lockedMessage = nbt.getString("lockedMessage")
            t.rematchMode = RematchMode.parse(nbt.getString("rematchMode"))
            t.completedMessage = nbt.getString("completedMessage")
            val st = nbt.getList("stages", NbtElement.COMPOUND_TYPE.toInt())
            t.stages = (0 until st.size).map { TeamStage.fromNbt(st.getCompound(it)) }.toMutableList()
            t.levelPerWin = nbt.getInt("levelPerWin")
            t.matchPartySize = nbt.getBoolean("matchPartySize")
            t.rivalMode = nbt.getBoolean("rivalMode")
            return t
        }
    }
}
