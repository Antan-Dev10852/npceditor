package antan.npceditor.service

import antan.npceditor.NpcEditorMod

object Safe {
    fun run(name: String, onError: (Exception) -> Unit = {}, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            NpcEditorMod.LOGGER.error("NPC Editor: $name failed", e)
            try {
                onError(e)
            } catch (inner: Exception) {
                NpcEditorMod.LOGGER.error("NPC Editor: error handler for $name failed", inner)
            }
        }
    }
}
