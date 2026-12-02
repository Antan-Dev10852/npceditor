package antan.npceditor.data

object ShowdownFormat {
    private val statKeys = listOf("hp", "atk", "def", "spa", "spd", "spe")

    fun id(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

    private fun pretty(id: String): String =
        id.substringAfter(':').split('_', '-').filter { it.isNotEmpty() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }

    private fun itemId(name: String): String {
        val t = name.trim().lowercase()
        if (t.contains(':')) return t
        return "cobblemon:" + t.replace(Regex("[^a-z0-9]+"), "_").trim('_')
    }

    private fun statIndex(label: String): Int = when (id(label)) {
        "hp" -> 0
        "atk", "attack" -> 1
        "def", "defense" -> 2
        "spa", "spatk", "specialattack" -> 3
        "spd", "spdef", "specialdefense" -> 4
        "spe", "speed" -> 5
        else -> -1
    }

    fun parse(text: String, isSpecies: (String) -> Boolean): List<PokemonSlot> {
        val slots = mutableListOf<PokemonSlot>()
        val blocks = text.replace("\r", "").split(Regex("\n\\s*\n"))
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            val slot = PokemonSlot()
            var head = lines[0]
            val at = head.indexOf(" @ ")
            if (at >= 0) {
                slot.heldItem = itemId(head.substring(at + 3))
                head = head.substring(0, at)
            }
            head = head.trim()
            Regex("\\s\\((M|F)\\)$").find(head)?.let {
                slot.gender = if (it.groupValues[1] == "M") "male" else "female"
                head = head.substring(0, it.range.first).trim()
            }
            val nick = Regex("^(.*)\\s\\((.+)\\)$").find(head)
            var speciesName = head
            if (nick != null) {
                slot.nickname = nick.groupValues[1].trim()
                speciesName = nick.groupValues[2].trim()
            }
            val whole = id(speciesName)
            if (isSpecies(whole) || !speciesName.contains('-')) {
                slot.species = whole
            } else {
                slot.species = id(speciesName.substringBefore('-'))
                slot.form = id(speciesName.substringAfter('-'))
            }
            for (line in lines.drop(1)) {
                when {
                    line.startsWith("- ") -> if (slot.moves.size < 4) slot.moves.add(id(line.substring(2)))
                    line.startsWith("Ability:", true) -> slot.ability = id(line.substringAfter(':'))
                    line.startsWith("Level:", true) -> slot.level = line.substringAfter(':').trim().toIntOrNull() ?: slot.level
                    line.startsWith("Shiny:", true) -> slot.shiny = line.substringAfter(':').trim().equals("yes", true)
                    line.startsWith("EVs:", true) -> parseStats(line.substringAfter(':'), slot.evs)
                    line.startsWith("IVs:", true) -> parseStats(line.substringAfter(':'), slot.ivs)
                    line.endsWith(" Nature", true) -> slot.nature = id(line.removeSuffix(" Nature").removeSuffix(" nature"))
                }
            }
            if (slot.species.isNotEmpty()) slots.add(slot)
        }
        return slots
    }

    private fun parseStats(text: String, target: IntArray) {
        for (part in text.split('/')) {
            val bits = part.trim().split(Regex("\\s+"))
            if (bits.size < 2) continue
            val value = bits[0].toIntOrNull() ?: continue
            val index = statIndex(bits[1])
            if (index >= 0) target[index] = value
        }
    }

    fun export(slots: List<PokemonSlot>): String {
        val out = StringBuilder()
        for (s in slots) {
            val species = pretty(s.species)
            val head = StringBuilder()
            if (s.nickname.isNotBlank()) head.append(s.nickname).append(" (").append(species).append(')') else head.append(species)
            when (s.gender) {
                "male" -> head.append(" (M)")
                "female" -> head.append(" (F)")
            }
            if (s.heldItem.isNotBlank()) head.append(" @ ").append(pretty(s.heldItem))
            out.append(head).append('\n')
            if (s.ability.isNotBlank()) out.append("Ability: ").append(pretty(s.ability)).append('\n')
            if (s.level != 100) out.append("Level: ").append(s.level).append('\n')
            if (s.shiny) out.append("Shiny: Yes\n")
            val evs = statLine(s.evs, 0)
            if (evs.isNotEmpty()) out.append("EVs: ").append(evs).append('\n')
            if (s.nature.isNotBlank()) out.append(pretty(s.nature)).append(" Nature\n")
            val ivs = statLine(s.ivs, 31)
            if (ivs.isNotEmpty()) out.append("IVs: ").append(ivs).append('\n')
            for (m in s.moves) out.append("- ").append(pretty(m)).append('\n')
            out.append('\n')
        }
        return out.toString().trim()
    }

    private fun statLine(values: IntArray, default: Int): String =
        values.indices.filter { values[it] != default }
            .joinToString(" / ") { "${values[it]} ${PokemonSlot.STAT_NAMES[it]}" }
}
