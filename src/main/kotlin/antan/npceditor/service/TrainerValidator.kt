package antan.npceditor.service

import antan.npceditor.cobblemon.TrainerBridge
import antan.npceditor.config.ConfigManager
import antan.npceditor.data.PokemonSlot
import antan.npceditor.data.ShowdownFormat
import antan.npceditor.data.TrainerData
import net.minecraft.registry.Registries
import net.minecraft.util.Identifier

object TrainerValidator {
    private val cfg get() = ConfigManager.config.trainer
    private val genders = setOf("", "male", "female", "genderless")

    fun cleanDialogue(text: String): String {
        val lines = text.replace("§", "").split('|').map { it.trim() }.filter { it.isNotEmpty() }
        return lines.take(cfg.maxDialogueLines).joinToString(" | ") { it.take(cfg.maxDialogueLength) }
    }

    fun sanitize(t: TrainerData): String? {
        val c = cfg
        if (t.format !in c.allowedFormats) t.format = c.defaultFormat
        t.levelOffset = t.levelOffset.coerceIn(-100, 100)
        t.levelPerWin = t.levelPerWin.coerceIn(0, ConfigManager.config.advanced.maxLevelPerWin)
        t.maxLevel = t.maxLevel.coerceIn(1, c.maxLevel)
        t.minLevel = t.minLevel.coerceIn(1, t.maxLevel)
        t.cooldownSeconds = t.cooldownSeconds.coerceIn(0, c.maxCooldownSeconds)
        t.greeting = cleanDialogue(t.greeting)
        t.battleIntro = cleanDialogue(t.battleIntro)
        t.playerWins = cleanDialogue(t.playerWins)
        t.playerLoses = cleanDialogue(t.playerLoses)
        t.cooldownMessage = cleanDialogue(t.cooldownMessage)
        t.lockedMessage = cleanDialogue(t.lockedMessage)
        t.completedMessage = cleanDialogue(t.completedMessage)
        if (t.team.size > c.maxTeamSize) return "A trainer can have at most ${c.maxTeamSize} Pokémon."
        if (t.enabled && t.team.isEmpty()) return "A trainer needs at least one Pokémon."
        validateTeam("Slot", t.team)?.let { return it }
        val maxStages = ConfigManager.config.interaction.maxStages
        if (t.stages.size > maxStages) return "A trainer can have at most $maxStages extra stages."
        t.stages.forEach { it.minWins = it.minWins.coerceIn(1, 100000) }
        t.stages.sortBy { it.minWins }
        for ((i, stage) in t.stages.withIndex()) {
            if (stage.team.isEmpty()) return "Stage ${i + 2} needs at least one Pokémon."
            if (stage.team.size > c.maxTeamSize) return "Stage ${i + 2} has too many Pokémon."
            validateTeam("Stage ${i + 2} slot", stage.team)?.let { return it }
            stage.greeting = cleanDialogue(stage.greeting)
            stage.playerWins = cleanDialogue(stage.playerWins)
            stage.playerLoses = cleanDialogue(stage.playerLoses)
            stage.npcClass = stage.npcClass.trim().lowercase()
            val classes = antan.npceditor.cobblemon.CobblemonBridge.availableClasses()
            if (stage.npcClass.isNotEmpty() && classes.isNotEmpty() && stage.npcClass !in classes) return "Stage ${i + 2}: unknown NPC class '${stage.npcClass}'."
        }
        return null
    }

    private fun validateTeam(prefix: String, team: MutableList<PokemonSlot>): String? {
        val c = cfg
        val check = c.validateAgainstCobblemon
        val moveIds = if (check) NpcCatalog.moves().map { ShowdownFormat.id(it) }.toSet() else emptySet()
        val abilityIds = if (check) NpcCatalog.abilities().map { ShowdownFormat.id(it) }.toSet() else emptySet()
        val natureIds = if (check) NpcCatalog.natures().map { ShowdownFormat.id(it) }.toSet() else emptySet()
        val hasSpeciesCatalog = check && NpcCatalog.species().isNotEmpty()
        for ((i, s) in team.withIndex()) {
            val n = "$prefix ${i + 1}"
            var species = s.species.trim().lowercase()
            if (species.isEmpty()) return "$n: choose a species."
            if (!species.contains(':')) species = "cobblemon:$species"
            s.species = species
            if (hasSpeciesCatalog && !TrainerBridge.hasSpecies(species)) return "$n: unknown species '$species'."
            s.level = s.level.coerceIn(1, c.maxLevel)
            s.nickname = s.nickname.replace("§", "").trim().take(24)
            if (s.gender !in genders) s.gender = ""
            s.form = s.form.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(32)
            s.aspects = s.aspects.map { it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' } }
                .filter { it.isNotEmpty() }.distinct().take(8).toMutableList()
            s.ability = ShowdownFormat.id(s.ability)
            if (s.ability.isNotEmpty() && abilityIds.isNotEmpty() && s.ability !in abilityIds) return "$n: unknown ability '${s.ability}'."
            s.nature = ShowdownFormat.id(s.nature)
            if (s.nature.isNotEmpty() && natureIds.isNotEmpty() && s.nature !in natureIds) return "$n: unknown nature '${s.nature}'."
            s.heldItem = s.heldItem.trim().lowercase()
            if (s.heldItem.isNotEmpty()) {
                val id = Identifier.tryParse(s.heldItem)
                if (id == null || !Registries.ITEM.containsId(id)) return "$n: unknown item '${s.heldItem}'."
            }
            s.moves = s.moves.map { ShowdownFormat.id(it) }.filter { it.isNotEmpty() }.distinct().take(4).toMutableList()
            for (m in s.moves) if (moveIds.isNotEmpty() && m !in moveIds) return "$n: unknown move '$m'."
            for (k in 0 until 6) {
                s.evs[k] = s.evs[k].coerceIn(0, c.maxEvPerStat)
                s.ivs[k] = s.ivs[k].coerceIn(0, 31)
            }
            if (s.evs.sum() > c.maxEvTotal) return "$n: EVs total ${s.evs.sum()}, the limit is ${c.maxEvTotal}."
        }
        return null
    }
}
