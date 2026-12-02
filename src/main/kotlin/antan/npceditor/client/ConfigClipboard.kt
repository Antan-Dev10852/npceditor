package antan.npceditor.client

import antan.npceditor.data.NpcData
import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement

enum class ClipSection(val label: String, val keys: List<String>) {
    APPEARANCE("Appearance", listOf("npcClass", "aspects", "scale", "glowing", "invisible", "nameVisible", "nameColor", "nameBold", "nameItalic")),
    BEHAVIOR("Behavior", listOf("movement", "movementSpeed", "pushable", "gravity", "invulnerable", "persistent")),
    DIALOGUE(
        "Dialogue",
        listOf(
            "interaction.enabled", "interaction.nodes", "trainer.greeting", "trainer.battleIntro", "trainer.playerWins",
            "trainer.playerLoses", "trainer.cooldownMessage", "trainer.lockedMessage", "trainer.completedMessage"
        )
    ),
    TEAM("Pokémon team", listOf("trainer.team", "trainer.stages")),
    BATTLE(
        "Battle settings",
        listOf(
            "trainer.enabled", "trainer.format", "trainer.levelMode", "trainer.levelOffset", "trainer.minLevel", "trainer.maxLevel",
            "trainer.healPlayerBefore", "trainer.healPlayerAfter", "trainer.cooldownSeconds", "trainer.rematchMode"
        )
    ),
    REWARDS("Rewards", listOf("interaction.rewards")),
    REQUIREMENTS("Requirements", listOf("trainer.requirements")),
    ENTIRE("Entire config", emptyList())
}

object ConfigClipboard {
    var section: ClipSection? = null
        private set
    private var data: NbtCompound? = null

    private val identityKeys = setOf(
        "id", "displayName", "owner", "ownerName", "createdAt", "entityUuid", "revision",
        "dimension", "x", "y", "z", "yaw", "pitch", "positionSaved", "template", "extra"
    )

    fun summary(): String = section?.let { "Clipboard: " + it.label } ?: "Clipboard is empty"

    fun copy(sec: ClipSection, source: NpcData) {
        val src = source.toNbt()
        val out = NbtCompound()
        if (sec == ClipSection.ENTIRE) {
            for (k in src.keys) if (k !in identityKeys) src.get(k)?.let { out.put(k, it.copy()) }
        } else {
            for (path in sec.keys) {
                val parts = path.split('.')
                if (parts.size == 1) {
                    src.get(parts[0])?.let { out.put(parts[0], it.copy()) }
                } else {
                    val from = src.getCompound(parts[0])
                    val to = if (out.contains(parts[0], NbtElement.COMPOUND_TYPE.toInt())) out.getCompound(parts[0]) else NbtCompound().also { out.put(parts[0], it) }
                    from.get(parts[1])?.let { to.put(parts[1], it.copy()) }
                }
            }
        }
        section = sec
        data = out
    }

    fun paste(target: NpcData): NpcData? {
        val clip = data ?: return null
        val base = target.toNbt()
        for (k in clip.keys) {
            val element = clip.get(k) ?: continue
            if (element is NbtCompound && base.contains(k, NbtElement.COMPOUND_TYPE.toInt()) && section != ClipSection.ENTIRE) {
                val into = base.getCompound(k)
                for (inner in element.keys) element.get(inner)?.let { into.put(inner, it.copy()) }
            } else {
                base.put(k, element.copy())
            }
        }
        return NpcData.fromNbt(base)
    }
}
