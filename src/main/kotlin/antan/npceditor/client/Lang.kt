package antan.npceditor.client

import net.minecraft.client.resource.language.I18n

object Lang {
    private val cache = HashMap<String, String>()

    fun key(text: String): String =
        "npceditor.gui." + text.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(60)

    fun t(text: String): String {
        if (text.isEmpty()) return text
        return cache.getOrPut(text) {
            val k = key(text)
            if (I18n.hasTranslation(k)) I18n.translate(k) else text
        }
    }

    fun clear() {
        cache.clear()
    }
}
