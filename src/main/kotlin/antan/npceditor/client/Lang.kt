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
            if (!I18n.hasTranslation(k)) return@getOrPut text
            val translated = I18n.translate(k)
            when {
                translated.equals(text, ignoreCase = true) -> text
                text.length > 3 && text == text.uppercase() && text.any { it.isLetter() } -> translated.uppercase()
                else -> translated
            }
        }
    }

    fun clear() {
        cache.clear()
    }
}