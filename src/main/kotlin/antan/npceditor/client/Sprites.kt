package antan.npceditor.client

import net.minecraft.client.MinecraftClient
import net.minecraft.client.gui.DrawContext
import net.minecraft.util.Identifier

object Sprites {
    class Sprite(val id: Identifier, val size: Int)

    private var index: Map<Int, List<String>>? = null
    private val shinyNames = HashSet<String>()
    private val cache = HashMap<String, Sprite?>()

    fun reset() {
        index = null
        shinyNames.clear()
        cache.clear()
    }

    private fun build(): Map<Int, List<String>> {
        val result = HashMap<Int, MutableList<String>>()
        val p = ClientState.palette
        val manager = MinecraftClient.getInstance().resourceManager
        runCatching {
            for (id in manager.findResources(p.spriteRoot + "/regular") { it.namespace == p.spriteNamespace && it.path.endsWith(".png") }.keys) {
                val name = id.path.substringAfterLast('/').removeSuffix(".png")
                val dex = name.substringBefore('_').toIntOrNull() ?: continue
                result.getOrPut(dex) { mutableListOf() }.add(name)
            }
            for (id in manager.findResources(p.spriteRoot + "/shiny") { it.namespace == p.spriteNamespace && it.path.endsWith(".png") }.keys) {
                shinyNames.add(id.path.substringAfterLast('/').removeSuffix(".png"))
            }
        }
        result.values.forEach { list -> list.sortBy { it.length } }
        return result
    }

    private fun sizeOf(id: Identifier): Int {
        return try {
            val resource = MinecraftClient.getInstance().resourceManager.getResource(id).orElse(null) ?: return 64
            resource.inputStream.use { stream ->
                val header = ByteArray(24)
                var read = 0
                while (read < 24) {
                    val n = stream.read(header, read, 24 - read)
                    if (n < 0) break
                    read += n
                }
                if (read < 24) 64
                else ((header[16].toInt() and 0xFF) shl 24) or ((header[17].toInt() and 0xFF) shl 16) or ((header[18].toInt() and 0xFF) shl 8) or (header[19].toInt() and 0xFF)
            }.coerceIn(16, 512)
        } catch (e: Exception) {
            64
        }
    }

    fun resolve(speciesId: String, form: String, aspects: List<String>, gender: String, shiny: Boolean): Sprite? {
        val p = ClientState.palette
        if (!p.sprites) return null
        val key = "$speciesId|$form|${aspects.joinToString(",")}|$gender|$shiny"
        if (cache.containsKey(key)) return cache[key]
        if (index == null) index = build()
        val dex = ClientCatalog.find(speciesId)?.dex
        val names = if (dex != null) index?.get(dex) else null
        var found: Sprite? = null
        if (!names.isNullOrEmpty()) {
            val base = names.first()
            val extra = (listOf(form) + aspects).map { it.trim().lowercase() }.filter { it.isNotEmpty() }.joinToString("_")
            val tries = mutableListOf<String>()
            if (extra.isNotEmpty() && gender == "female") tries.add("${base}_${extra}_female")
            if (extra.isNotEmpty()) tries.add("${base}_$extra")
            if (gender == "female") tries.add("${base}_female")
            tries.add(base)
            val name = tries.firstOrNull { it in names }
            if (name != null) {
                val folder = if (shiny && "${name}_shiny" in shinyNames) "shiny" else "regular"
                val file = if (folder == "shiny") "${name}_shiny" else name
                val id = Identifier.of(p.spriteNamespace, "${p.spriteRoot}/$folder/$file.png")
                found = Sprite(id, sizeOf(id))
            }
        }
        cache[key] = found
        return found
    }

    fun forSlot(slot: antan.npceditor.data.PokemonSlot): Sprite? =
        resolve(slot.species, slot.form, slot.aspects, slot.gender, slot.shiny)

    fun draw(context: DrawContext, sprite: Sprite, x: Int, y: Int, size: Int) {
        context.drawTexture(sprite.id, x, y, size, size, 0f, 0f, sprite.size, sprite.size, sprite.size, sprite.size)
    }
}