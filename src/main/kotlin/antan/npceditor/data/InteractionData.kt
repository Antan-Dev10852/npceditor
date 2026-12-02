package antan.npceditor.data

import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement
import net.minecraft.nbt.NbtList

enum class RequirementType(val label: String, val usesValue: Boolean, val usesCount: Boolean, val valueHint: String) {
    ADVANCEMENT("Advancement", true, false, "minecraft:story/mine_stone"),
    ITEM_INVENTORY("Has item", true, true, "minecraft:diamond"),
    ITEM_HELD("Holding item", true, false, "minecraft:stick"),
    PARTY_SPECIES("Party has Pokémon", true, false, "cobblemon:pikachu"),
    PARTY_LEVEL("Party level at least", false, true, ""),
    PARTY_SIZE("Party size at least", false, true, ""),
    TRAINER_DEFEATED("Defeated NPC", true, true, "npc id"),
    SELF_WINS("Wins against this NPC", false, true, ""),
    SELF_INTERACTIONS("Talked to this NPC", false, true, ""),
    BADGE("Has badge", true, false, "badge id"),
    BADGE_COUNT("Badges collected", false, true, ""),
    PERMISSION("Permission node", true, false, "node");

    companion object {
        fun parse(value: String?): RequirementType = entries.firstOrNull { it.name.equals(value, true) } ?: ADVANCEMENT
    }
}

class Requirement(
    var type: RequirementType = RequirementType.ADVANCEMENT,
    var value: String = "",
    var count: Int = 1,
    var negate: Boolean = false
) {
    fun describe(): String {
        val base = when (type) {
            RequirementType.ADVANCEMENT -> "Earn the advancement $value"
            RequirementType.ITEM_INVENTORY -> "Have $count x $value in your inventory"
            RequirementType.ITEM_HELD -> "Hold $value"
            RequirementType.PARTY_SPECIES -> "Have $value in your party"
            RequirementType.PARTY_LEVEL -> "Have a party Pokémon of level $count or higher"
            RequirementType.PARTY_SIZE -> "Have at least $count Pokémon in your party"
            RequirementType.TRAINER_DEFEATED -> "Defeat $value" + if (count > 1) " $count times" else ""
            RequirementType.SELF_WINS -> "Win against this trainer $count time(s)"
            RequirementType.SELF_INTERACTIONS -> "Talk to this NPC $count time(s)"
            RequirementType.BADGE -> "Own the $value badge"
            RequirementType.BADGE_COUNT -> "Own at least $count badges"
            RequirementType.PERMISSION -> "Have permission $value"
        }
        return if (negate) "Must NOT: $base" else base
    }

    fun summary(): String {
        val core = if (type.usesValue) type.label + ": " + value else type.label + ": " + count
        return if (negate) "NOT $core" else core
    }

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putString("type", type.name)
        nbt.putString("value", value)
        nbt.putInt("count", count)
        nbt.putBoolean("negate", negate)
        return nbt
    }

    fun copy(): Requirement = Requirement(type, value, count, negate)

    companion object {
        fun fromNbt(nbt: NbtCompound) = Requirement(
            RequirementType.parse(nbt.getString("type")),
            nbt.getString("value"),
            if (nbt.contains("count")) nbt.getInt("count") else 1,
            nbt.getBoolean("negate")
        )

        fun writeList(list: List<Requirement>): NbtList {
            val out = NbtList()
            list.forEach { out.add(it.toNbt()) }
            return out
        }

        fun readList(nbt: NbtCompound, key: String): MutableList<Requirement> {
            val list = nbt.getList(key, NbtElement.COMPOUND_TYPE.toInt())
            return (0 until list.size).map { fromNbt(list.getCompound(it)) }.toMutableList()
        }
    }
}

enum class ChoiceAction(val label: String) {
    NONE("Continue"),
    BATTLE("Battle"),
    REWARD("Reward"),
    CLOSE("Close");

    companion object {
        fun parse(value: String?): ChoiceAction = entries.firstOrNull { it.name.equals(value, true) } ?: NONE
    }
}

class DialogueChoice(var text: String = "Choice", var next: String = "", var action: ChoiceAction = ChoiceAction.NONE) {
    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putString("text", text)
        nbt.putString("next", next)
        nbt.putString("action", action.name)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound) = DialogueChoice(nbt.getString("text"), nbt.getString("next"), ChoiceAction.parse(nbt.getString("action")))
    }
}

class DialogueNode(var id: String = "start") {
    var lines = ""
    var entry = false
    var requirements: MutableList<Requirement> = mutableListOf()
    var choices: MutableList<DialogueChoice> = mutableListOf()

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putString("id", id)
        nbt.putString("lines", lines)
        nbt.putBoolean("entry", entry)
        nbt.put("requirements", Requirement.writeList(requirements))
        val list = NbtList()
        choices.forEach { list.add(it.toNbt()) }
        nbt.put("choices", list)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound): DialogueNode {
            val n = DialogueNode(nbt.getString("id"))
            n.lines = nbt.getString("lines")
            n.entry = nbt.getBoolean("entry")
            n.requirements = Requirement.readList(nbt, "requirements")
            val list = nbt.getList("choices", NbtElement.COMPOUND_TYPE.toInt())
            n.choices = (0 until list.size).map { DialogueChoice.fromNbt(list.getCompound(it)) }.toMutableList()
            return n
        }
    }
}

enum class RewardType(val label: String) {
    ITEM("Item"),
    COMMAND("Command"),
    BADGE("Badge");

    companion object {
        fun parse(value: String?): RewardType = entries.firstOrNull { it.name.equals(value, true) } ?: ITEM
    }
}

enum class RewardTrigger(val label: String) {
    VICTORY("On victory"),
    INTERACTION("On interaction");

    companion object {
        fun parse(value: String?): RewardTrigger = entries.firstOrNull { it.name.equals(value, true) } ?: VICTORY
    }
}

class RewardEntry {
    var uid = ""
    var type = RewardType.ITEM
    var value = ""
    var count = 1
    var chance = 100
    var trigger = RewardTrigger.VICTORY
    var firstOnly = false
    var inPool = false
    var hidden = false
    var dropExcess = true

    fun label(): String = when (type) {
        RewardType.ITEM -> "${count}x " + value.substringAfter(':')
        RewardType.COMMAND -> "/" + value.take(18)
        RewardType.BADGE -> "Badge: $value"
    }

    fun copy(): RewardEntry = fromNbt(toNbt())

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putString("uid", uid)
        nbt.putString("type", type.name)
        nbt.putString("value", value)
        nbt.putInt("count", count)
        nbt.putInt("chance", chance)
        nbt.putString("trigger", trigger.name)
        nbt.putBoolean("firstOnly", firstOnly)
        nbt.putBoolean("inPool", inPool)
        nbt.putBoolean("hidden", hidden)
        nbt.putBoolean("dropExcess", dropExcess)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound): RewardEntry {
            val r = RewardEntry()
            r.uid = nbt.getString("uid")
            r.type = RewardType.parse(nbt.getString("type"))
            r.value = nbt.getString("value")
            r.count = if (nbt.contains("count")) nbt.getInt("count") else 1
            r.chance = if (nbt.contains("chance")) nbt.getInt("chance") else 100
            r.trigger = RewardTrigger.parse(nbt.getString("trigger"))
            r.firstOnly = nbt.getBoolean("firstOnly")
            r.inPool = nbt.getBoolean("inPool")
            r.hidden = nbt.getBoolean("hidden")
            r.dropExcess = if (nbt.contains("dropExcess")) nbt.getBoolean("dropExcess") else true
            return r
        }
    }
}

class InteractionData {
    var enabled = false
    var nodes: MutableList<DialogueNode> = mutableListOf()
    var rewards: MutableList<RewardEntry> = mutableListOf()

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putBoolean("enabled", enabled)
        val n = NbtList()
        nodes.forEach { n.add(it.toNbt()) }
        nbt.put("nodes", n)
        val r = NbtList()
        rewards.forEach { r.add(it.toNbt()) }
        nbt.put("rewards", r)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound): InteractionData {
            val d = InteractionData()
            d.enabled = nbt.getBoolean("enabled")
            val n = nbt.getList("nodes", NbtElement.COMPOUND_TYPE.toInt())
            d.nodes = (0 until n.size).map { DialogueNode.fromNbt(n.getCompound(it)) }.toMutableList()
            val r = nbt.getList("rewards", NbtElement.COMPOUND_TYPE.toInt())
            d.rewards = (0 until r.size).map { RewardEntry.fromNbt(r.getCompound(it)) }.toMutableList()
            return d
        }
    }
}
