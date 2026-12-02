package antan.npceditor.data

import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtElement
import net.minecraft.nbt.NbtList
import net.minecraft.registry.RegistryWrapper
import net.minecraft.server.MinecraftServer
import net.minecraft.world.PersistentState
import java.util.UUID

class NpcProgress : PersistentState() {
    class Entry(var wins: Int = 0, var losses: Int = 0, var lastBattle: Long = 0L) {
        var lastWin = 0L
        var interactions = 0
        val claimed = HashSet<String>()
    }

    val entries = HashMap<String, HashMap<UUID, Entry>>()
    val badges = HashMap<UUID, MutableSet<String>>()

    class TourState(var registered: Boolean = false, var round: Int = 0, var victories: Int = 0)

    val tournaments = HashMap<String, HashMap<UUID, TourState>>()

    fun tour(organizer: String, player: UUID): TourState =
        tournaments.getOrPut(organizer) { HashMap() }.getOrPut(player) { TourState() }

    fun badgesOf(player: UUID): MutableSet<String> = badges.getOrPut(player) { HashSet() }

    fun entry(npcId: String, player: UUID): Entry =
        entries.getOrPut(npcId) { HashMap() }.getOrPut(player) { Entry() }

    fun peek(npcId: String, player: UUID): Entry? = entries[npcId]?.get(player)

    fun clear(npcId: String) {
        val removedA = entries.remove(npcId) != null
        val removedB = tournaments.remove(npcId) != null
        if (removedA || removedB) markDirty()
    }

    override fun writeNbt(nbt: NbtCompound, registryLookup: RegistryWrapper.WrapperLookup): NbtCompound {
        val list = NbtList()
        for ((npc, players) in entries) {
            for ((player, e) in players) {
                val c = NbtCompound()
                c.putString("npc", npc)
                c.putString("player", player.toString())
                c.putInt("wins", e.wins)
                c.putInt("losses", e.losses)
                c.putLong("last", e.lastBattle)
                c.putLong("lastWin", e.lastWin)
                c.putInt("interactions", e.interactions)
                val cl = NbtList()
                e.claimed.forEach { cl.add(net.minecraft.nbt.NbtString.of(it)) }
                c.put("claimed", cl)
                list.add(c)
            }
        }
        nbt.put("progress", list)
        val b = NbtList()
        for ((player, set) in badges) {
            val c = NbtCompound()
            c.putString("player", player.toString())
            val l = NbtList()
            set.forEach { l.add(net.minecraft.nbt.NbtString.of(it)) }
            c.put("badges", l)
            b.add(c)
        }
        nbt.put("badgeSets", b)
        val t = NbtList()
        for ((org, players) in tournaments) {
            for ((player, st) in players) {
                val c = NbtCompound()
                c.putString("org", org)
                c.putString("player", player.toString())
                c.putBoolean("registered", st.registered)
                c.putInt("round", st.round)
                c.putInt("victories", st.victories)
                t.add(c)
            }
        }
        nbt.put("tournaments", t)
        return nbt
    }

    companion object {
        private const val KEY = "npceditor_progress"

        private val TYPE = PersistentState.Type<NpcProgress>(
            { NpcProgress() },
            { nbt, _ -> read(nbt) },
            null
        )

        private fun read(nbt: NbtCompound): NpcProgress {
            val p = NpcProgress()
            val list = nbt.getList("progress", NbtElement.COMPOUND_TYPE.toInt())
            for (i in 0 until list.size) {
                val c = list.getCompound(i)
                val player = runCatching { UUID.fromString(c.getString("player")) }.getOrNull() ?: continue
                val e = p.entry(c.getString("npc"), player)
                e.wins = c.getInt("wins")
                e.losses = c.getInt("losses")
                e.lastBattle = c.getLong("last")
                e.lastWin = c.getLong("lastWin")
                e.interactions = c.getInt("interactions")
                val cl = c.getList("claimed", NbtElement.STRING_TYPE.toInt())
                for (k in 0 until cl.size) e.claimed.add(cl.getString(k))
            }
            val b = nbt.getList("badgeSets", NbtElement.COMPOUND_TYPE.toInt())
            for (i in 0 until b.size) {
                val c = b.getCompound(i)
                val player = runCatching { UUID.fromString(c.getString("player")) }.getOrNull() ?: continue
                val l = c.getList("badges", NbtElement.STRING_TYPE.toInt())
                for (k in 0 until l.size) p.badgesOf(player).add(l.getString(k))
            }
            val tl = nbt.getList("tournaments", NbtElement.COMPOUND_TYPE.toInt())
            for (i in 0 until tl.size) {
                val c = tl.getCompound(i)
                val player = runCatching { UUID.fromString(c.getString("player")) }.getOrNull() ?: continue
                val st = p.tour(c.getString("org"), player)
                st.registered = c.getBoolean("registered")
                st.round = c.getInt("round")
                st.victories = c.getInt("victories")
            }
            return p
        }

        fun get(server: MinecraftServer): NpcProgress =
            server.overworld.persistentStateManager.getOrCreate(TYPE, KEY)
    }
}
