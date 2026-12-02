package antan.npceditor.client.gui

import antan.npceditor.client.ClientCatalog
import antan.npceditor.client.ClientState
import antan.npceditor.client.gui.NpcEditorScreen.Tab
import antan.npceditor.data.MovementType
import antan.npceditor.data.NpcData
import antan.npceditor.data.PokemonSlot
import antan.npceditor.data.Requirement
import antan.npceditor.data.RewardEntry
import antan.npceditor.data.RewardType
import antan.npceditor.data.ScheduleMode
import antan.npceditor.data.ShowdownFormat

data class Issue(val error: Boolean, val tab: NpcEditorScreen.Tab, val message: String)

object DraftValidator {
    private val idRegex = Regex("[a-z0-9_\\-]*")

    fun check(d: NpcData, isNew: Boolean): List<Issue> {
        val out = mutableListOf<Issue>()
        fun error(tab: NpcEditorScreen.Tab, text: String) = out.add(Issue(true, tab, text))
        fun warn(tab: NpcEditorScreen.Tab, text: String) = out.add(Issue(false, tab, text))
        if (d.displayName.isBlank()) error(Tab.OVERVIEW, "The NPC needs a name.")
        if (d.npcClass.isBlank() && ClientState.classes.isNotEmpty()) error(Tab.APPEARANCE, "Choose an NPC class on the Appearance tab.")
        if (d.npcClass.isNotBlank() && ClientState.classes.isNotEmpty() && d.npcClass !in ClientState.classes) error(Tab.APPEARANCE, "Unknown NPC class '${d.npcClass}'.")
        if (d.skin.enabled && d.skin.png.isEmpty()) error(Tab.APPEARANCE, "A player skin is enabled but none is loaded.")
        if (isNew && !idRegex.matches(d.id)) error(Tab.ADVANCED, "The identifier may only use a-z, 0-9, _ and -.")
        if (d.dimension.isBlank()) error(Tab.ADVANCED, "The dimension is empty.")
        if (d.movement == MovementType.PATH && d.waypoints.size < 2) warn(Tab.BEHAVIOR, "Follow path needs at least two waypoints.")
        if (d.schedule.enabled && d.schedule.mode == ScheduleMode.HIDE && d.schedule.fromTick == d.schedule.toTick) warn(Tab.SYSTEMS, "The schedule opens and closes at the same hour.")

        val t = d.trainer
        if (t.enabled) {
            if (t.team.isEmpty()) error(Tab.TEAM, "A trainer needs at least one Pokémon.")
            if ((t.format == "doubles" || t.format == "triples") && t.team.size == 1) warn(Tab.TEAM, "A ${t.format} battle works best with two or more Pokémon.")
        }
        checkTeam("Slot", t.team, out)
        for ((i, st) in t.stages.withIndex()) {
            if (st.team.isEmpty()) error(Tab.TEAM, "Stage ${i + 2} has no Pokémon.")
            checkTeam("Stage ${i + 2} slot", st.team, out)
        }
        if (t.stages.map { it.minWins }.let { it.size != it.distinct().size }) warn(Tab.TEAM, "Two stages unlock at the same count.")
        checkRequirements("Battle", t.requirements, Tab.REQUIREMENTS, out)

        val i = d.interaction
        if (i.enabled) {
            if (i.nodes.isEmpty()) error(Tab.DIALOGUE, "The conversation has no nodes.")
            val ids = i.nodes.map { it.id }
            if (ids.size != ids.distinct().size) error(Tab.DIALOGUE, "Two dialogue nodes share the same id.")
            if (i.nodes.isNotEmpty() && "start" !in ids && i.nodes.none { it.entry }) warn(Tab.DIALOGUE, "No 'start' node or entry node. The first node will be used.")
            for (n in i.nodes) {
                if (n.id.isBlank()) error(Tab.DIALOGUE, "A dialogue node has no id.")
                if (n.lines.isBlank()) warn(Tab.DIALOGUE, "Node '${n.id}' has no text.")
                checkRequirements("Node '${n.id}'", n.requirements, Tab.DIALOGUE, out)
                for (c in n.choices) {
                    if (c.text.isBlank()) error(Tab.DIALOGUE, "Node '${n.id}' has a choice without text.")
                    if (c.next.isNotBlank() && c.next !in ids) error(Tab.DIALOGUE, "Node '${n.id}' links to missing node '${c.next}'.")
                }
            }
        }
        checkRewards("Reward", i.rewards, out)

        val tour = d.tournament
        if (tour.enabled) {
            if (tour.opponents.isEmpty()) error(Tab.SYSTEMS, "The tournament needs at least one opponent.")
            val known = ClientState.npcs.map { it.id }.toSet()
            for (o in tour.opponents) if (o !in known) warn(Tab.SYSTEMS, "Opponent '$o' does not exist yet.")
            checkRequirements("Tournament entry", tour.entryRequirements, Tab.SYSTEMS, out)
            checkRewards("Prize", tour.prizes, out)
        }
        return out
    }

    private fun checkRequirements(where: String, list: List<Requirement>, tab: NpcEditorScreen.Tab, out: MutableList<Issue>) {
        for ((i, r) in list.withIndex()) {
            if (r.type.usesValue && r.value.isBlank()) out.add(Issue(true, tab, "$where requirement ${i + 1} (${r.type.label}) needs a value."))
        }
    }

    private fun checkRewards(label: String, list: List<RewardEntry>, out: MutableList<Issue>) {
        val tab = NpcEditorScreen.Tab.REWARDS
        for ((i, r) in list.withIndex()) {
            val n = "$label ${i + 1}"
            if (r.value.isBlank()) out.add(Issue(true, tab, "$n has no ${if (r.type == RewardType.ITEM) "item" else if (r.type == RewardType.BADGE) "badge id" else "command"}."))
            if (r.chance == 0) out.add(Issue(false, tab, "$n has a 0% chance and will never be given."))
        }
    }

    private fun checkTeam(prefix: String, team: List<PokemonSlot>, out: MutableList<Issue>) {
        val tab = NpcEditorScreen.Tab.TEAM
        val moves = ClientCatalog.moves.map { ShowdownFormat.id(it) }.toSet()
        val abilities = ClientCatalog.abilities.map { ShowdownFormat.id(it) }.toSet()
        val natures = ClientCatalog.natures.map { ShowdownFormat.id(it) }.toSet()
        for ((i, s) in team.withIndex()) {
            val n = "$prefix ${i + 1}"
            if (s.species.isBlank()) out.add(Issue(true, tab, "$n has no species."))
            else if (ClientCatalog.species.isNotEmpty() && ClientCatalog.find(s.species) == null) out.add(Issue(true, tab, "$n has an unknown species."))
            if (s.level !in 1..ClientState.maxPokemonLevel) out.add(Issue(true, tab, "$n level must be 1 to ${ClientState.maxPokemonLevel}."))
            if (s.evs.sum() > ClientState.maxEvTotal) out.add(Issue(true, tab, "$n EVs total ${s.evs.sum()}, the limit is ${ClientState.maxEvTotal}."))
            if (s.evs.any { it > ClientState.maxEvPerStat }) out.add(Issue(true, tab, "$n has an EV above ${ClientState.maxEvPerStat}."))
            if (s.ability.isNotBlank() && abilities.isNotEmpty() && ShowdownFormat.id(s.ability) !in abilities) out.add(Issue(true, tab, "$n has an unknown ability '${s.ability}'."))
            if (s.nature.isNotBlank() && natures.isNotEmpty() && ShowdownFormat.id(s.nature) !in natures) out.add(Issue(true, tab, "$n has an unknown nature '${s.nature}'."))
            for (m in s.moves.filter { it.isNotBlank() }) {
                if (moves.isNotEmpty() && ShowdownFormat.id(m) !in moves) out.add(Issue(true, tab, "$n has an unknown move '$m'."))
            }
            if (s.heldItem.isNotBlank() && !s.heldItem.contains(':')) out.add(Issue(false, tab, "$n held item should include a namespace, like cobblemon:light_ball."))
        }
    }
}
