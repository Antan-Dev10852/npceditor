package antan.npceditor.service

import antan.npceditor.config.ConfigManager
import antan.npceditor.data.ChoiceAction
import antan.npceditor.data.DialogueChoice
import antan.npceditor.data.DialogueNode
import antan.npceditor.data.LevelMode
import antan.npceditor.data.MovementType
import antan.npceditor.data.NpcData
import antan.npceditor.data.RematchMode
import antan.npceditor.data.Requirement
import antan.npceditor.data.RequirementType
import antan.npceditor.data.RewardEntry
import antan.npceditor.data.RewardTrigger
import antan.npceditor.data.RewardType
import net.minecraft.nbt.NbtCompound

class TemplateEntry(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val builtin: Boolean,
    val ownerName: String,
    val npc: NbtCompound
)

object BuiltinTemplates {
    val categories = listOf("General", "Trainers", "Story", "Custom")

    private fun base(name: String, title: String): NpcData {
        val d = NpcData.fromConfig(ConfigManager.config)
        d.displayName = name
        d.title = title
        d.movement = MovementType.LOOK_AT_PLAYERS
        return d
    }

    private fun node(id: String, lines: String, vararg choices: DialogueChoice): DialogueNode {
        val n = DialogueNode(id)
        n.lines = lines
        n.choices = choices.toMutableList()
        return n
    }

    private fun reward(uid: String, type: RewardType, value: String, count: Int, trigger: RewardTrigger, firstOnly: Boolean): RewardEntry {
        val r = RewardEntry()
        r.uid = uid
        r.type = type
        r.value = value
        r.count = count
        r.trigger = trigger
        r.firstOnly = firstOnly
        return r
    }

    private fun trainer(d: NpcData, intro: String, win: String, lose: String) {
        d.trainer.enabled = true
        d.trainer.greeting = "Hey {player}!"
        d.trainer.battleIntro = intro
        d.trainer.playerWins = win
        d.trainer.playerLoses = lose
        d.trainer.cooldownMessage = "Come back in {time}."
        d.trainer.lockedMessage = "You are not ready for this battle yet."
        d.trainer.completedMessage = "We have already battled."
    }

    private fun conversation(d: NpcData, vararg nodes: DialogueNode) {
        d.interaction.enabled = true
        d.interaction.nodes = nodes.toMutableList()
    }

    private fun entry(id: String, name: String, category: String, description: String, d: NpcData) =
        TemplateEntry("builtin:$id", name, category, description, true, "Built-in", d.toNbt())

    private var cache: List<TemplateEntry>? = null

    fun invalidate() {
        cache = null
    }

    fun all(): List<TemplateEntry> {
        cache?.let { return it }
        val built = build()
        cache = built
        return built
    }

    private fun build(): List<TemplateEntry> {
        val out = mutableListOf<TemplateEntry>()

        val basic = base("Villager", "")
        conversation(basic, node("start", "Hello, {player}!"))
        out.add(entry("basic", "Basic NPC", "General", "A simple NPC that greets players.", basic))

        val trainer = base("Trainer", "")
        trainer(trainer, "Let's battle!", "You beat me!", "I win this time!")
        trainer.trainer.cooldownSeconds = 300
        out.add(entry("trainer", "Pokémon Trainer", "Trainers", "A wild-route trainer with a short cooldown. Add a team to finish it.", trainer))

        val gym = base("Gym Leader", "Gym Leader")
        trainer(gym, "I am the leader of this gym. Show me your strength!", "Impressive! Take this badge.", "Train harder and return!")
        gym.trainer.rematchMode = RematchMode.DAILY
        gym.trainer.healPlayerBefore = false
        gym.trainer.lockedMessage = "Challenge the trainers here first."
        gym.interaction.rewards = mutableListOf(
            reward("gymbdg1", RewardType.BADGE, "gym_badge", 1, RewardTrigger.VICTORY, true),
            reward("gymcand1", RewardType.ITEM, "cobblemon:rare_candy", 3, RewardTrigger.VICTORY, false)
        )
        out.add(entry("gym_leader", "Gym Leader", "Trainers", "Awards a badge on the first win and offers daily rematches.", gym))

        val elite = base("Elite Four", "Elite Four")
        trainer(elite, "Few reach this far. Let's see what you can do.", "Well fought. Continue on.", "You are not ready yet.")
        elite.trainer.levelMode = LevelMode.SCALE_MAX
        elite.trainer.levelOffset = 5
        elite.trainer.cooldownSeconds = 600
        elite.trainer.requirements = mutableListOf(Requirement(RequirementType.BADGE_COUNT, "", 8, false))
        elite.trainer.lockedMessage = "Come back when you have collected 8 badges."
        elite.interaction.rewards = mutableListOf(reward("e4cand1", RewardType.ITEM, "cobblemon:rare_candy", 5, RewardTrigger.VICTORY, false))
        out.add(entry("elite_four", "Elite Four Member", "Trainers", "Requires 8 badges and scales to the player's strongest Pokémon.", elite))

        val champ = base("Champion", "Champion")
        trainer(champ, "I have waited for a worthy challenger.", "You are the new champion!", "The title stays with me.")
        champ.trainer.levelMode = LevelMode.SCALE_MAX
        champ.trainer.levelOffset = 8
        champ.trainer.rematchMode = RematchMode.DAILY
        champ.trainer.requirements = mutableListOf(Requirement(RequirementType.BADGE_COUNT, "", 9, false))
        champ.trainer.lockedMessage = "Defeat the Elite Four first."
        champ.interaction.rewards = mutableListOf(
            reward("chmpbdg1", RewardType.BADGE, "champion_badge", 1, RewardTrigger.VICTORY, true),
            reward("chmpcand", RewardType.ITEM, "cobblemon:rare_candy", 10, RewardTrigger.VICTORY, true)
        )
        out.add(entry("champion", "Champion", "Trainers", "The final challenge with strong scaling and one-time rewards.", champ))

        val shop = base("Shopkeeper", "Shop")
        conversation(
            shop,
            node("start", "Welcome to my shop, {player}!", DialogueChoice("What do you sell?", "wares", ChoiceAction.NONE), DialogueChoice("Goodbye", "", ChoiceAction.CLOSE)),
            node("wares", "Take a look around. Configure rewards or commands to sell things.", DialogueChoice("Back", "start", ChoiceAction.NONE))
        )
        out.add(entry("shopkeeper", "Shopkeeper", "General", "A shop dialogue with a menu. Hook up rewards to sell goods.", shop))

        val prof = base("Professor", "Professor")
        conversation(
            prof,
            node("start", "Hello {player}, I study Pokémon here.", DialogueChoice("Tell me about Pokémon", "info", ChoiceAction.NONE), DialogueChoice("Goodbye", "", ChoiceAction.CLOSE)),
            node("info", "Pokémon live all around us. You have caught {pokemon_count} so far.", DialogueChoice("Back", "start", ChoiceAction.NONE))
        )
        out.add(entry("professor", "Professor", "Story", "Introduces the world and tracks the player's party size.", prof))

        val res = base("Researcher", "Researcher")
        conversation(
            res,
            node("start", "I am cataloguing the local wildlife.", DialogueChoice("Any news?", "news", ChoiceAction.NONE), DialogueChoice("Goodbye", "", ChoiceAction.CLOSE)),
            node("news", "Nothing new today, {player}. Check back later.", DialogueChoice("Back", "start", ChoiceAction.NONE))
        )
        out.add(entry("researcher", "Researcher", "Story", "A talkative NPC for lore and hints.", res))

        val quest = base("Quest Giver", "Quest")
        val turnIn = node("turnin", "You brought them! Thank you, {player}.", DialogueChoice("Take reward", "", ChoiceAction.REWARD))
        turnIn.entry = true
        turnIn.requirements = mutableListOf(Requirement(RequirementType.ITEM_INVENTORY, "minecraft:emerald", 5, false))
        conversation(
            quest,
            node("start", "I need help, {player}!", DialogueChoice("Tell me more", "more", ChoiceAction.NONE), DialogueChoice("Not now", "", ChoiceAction.CLOSE)),
            node("more", "Bring me 5 emeralds and I will reward you.", DialogueChoice("I will", "", ChoiceAction.CLOSE)),
            turnIn
        )
        quest.interaction.rewards = mutableListOf(reward("questcnd", RewardType.ITEM, "cobblemon:rare_candy", 2, RewardTrigger.INTERACTION, true))
        out.add(entry("quest", "Quest NPC", "Story", "Asks for 5 emeralds and rewards a Rare Candy once.", quest))

        val tour = base("Tournament Opponent", "Tournament")
        trainer(tour, "May the best trainer win!", "Well played!", "Better luck next round!")
        tour.trainer.levelMode = LevelMode.SCALE_AVERAGE
        tour.trainer.healPlayerBefore = true
        tour.trainer.healPlayerAfter = true
        out.add(entry("tournament", "Tournament Opponent", "Trainers", "Heals your party around the battle and matches your average level.", tour))
        return out
    }
}
