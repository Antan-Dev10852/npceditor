package antan.npceditor.config

import antan.npceditor.NpcEditorMod
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files

object ConfigManager {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val path = FabricLoader.getInstance().configDir.resolve("npceditor.json")

    @Volatile
    var config = NpcEditorConfig()
        private set

    fun load() {
        config = try {
            if (Files.exists(path)) {
                Files.newBufferedReader(path).use { gson.fromJson(it, NpcEditorConfig::class.java) } ?: NpcEditorConfig()
            } else {
                NpcEditorConfig()
            }
        } catch (e: Exception) {
            NpcEditorMod.LOGGER.error("Failed to read npceditor.json, using defaults", e)
            NpcEditorConfig()
        }
        sanitize(config)
        antan.npceditor.service.BuiltinTemplates.invalidate()
        save()
    }

    private fun clampInt(name: String, value: Int, min: Int, max: Int): Int {
        val result = value.coerceIn(min, max)
        if (result != value) NpcEditorMod.LOGGER.warn("Config value $name=$value is outside $min..$max, using $result")
        return result
    }

    private fun clampFloat(name: String, value: Float, min: Float, max: Float): Float {
        val result = value.coerceIn(min, max)
        if (result != value) NpcEditorMod.LOGGER.warn("Config value $name=$value is outside $min..$max, using $result")
        return result
    }

    private fun sanitize(c: NpcEditorConfig) {
        c.maxNpcsTotal = clampInt("maxNpcsTotal", c.maxNpcsTotal, 1, 100000)
        c.maxNpcsPerBuilder = clampInt("maxNpcsPerBuilder", c.maxNpcsPerBuilder, 1, c.maxNpcsTotal)
        c.maxNameLength = clampInt("maxNameLength", c.maxNameLength, 4, 128)
        c.maxIdLength = clampInt("maxIdLength", c.maxIdLength, 4, 64)
        c.minScale = clampFloat("minScale", c.minScale, 0.05f, 1f)
        c.maxScale = clampFloat("maxScale", c.maxScale, 1f, 16f)
        c.respawnCheckIntervalTicks = clampInt("respawnCheckIntervalTicks", c.respawnCheckIntervalTicks, 20, 24000)
        c.respawnConfirmChecks = clampInt("respawnConfirmChecks", c.respawnConfirmChecks, 1, 20)
        c.actionCooldownTicks = clampInt("actionCooldownTicks", c.actionCooldownTicks, 0, 100)
        c.ui.maxPanelWidth = clampInt("ui.maxPanelWidth", c.ui.maxPanelWidth, 300, 900)
        c.ui.maxPanelHeight = clampInt("ui.maxPanelHeight", c.ui.maxPanelHeight, 220, 600)
        c.ui.animationSpeed = clampFloat("ui.animationSpeed", c.ui.animationSpeed, 0.02f, 1f)
        c.trainer.maxTeamSize = clampInt("trainer.maxTeamSize", c.trainer.maxTeamSize, 1, 6)
        c.trainer.maxLevel = clampInt("trainer.maxLevel", c.trainer.maxLevel, 1, 100)
        c.trainer.dialogueLineDelayTicks = clampInt("trainer.dialogueLineDelayTicks", c.trainer.dialogueLineDelayTicks, 0, 400)
        c.trainer.battleStartDelayTicks = clampInt("trainer.battleStartDelayTicks", c.trainer.battleStartDelayTicks, 0, 400)
        c.interaction.maxChoices = clampInt("interaction.maxChoices", c.interaction.maxChoices, 1, 10)
        c.interaction.maxDialogueNodes = clampInt("interaction.maxDialogueNodes", c.interaction.maxDialogueNodes, 1, 200)
        c.interaction.commandPermissionLevel = clampInt("interaction.commandPermissionLevel", c.interaction.commandPermissionLevel, 0, 4)
        c.transfer.maxBackups = clampInt("transfer.maxBackups", c.transfer.maxBackups, 1, 200)
        c.transfer.maxFileSizeKb = clampInt("transfer.maxFileSizeKb", c.transfer.maxFileSizeKb, 16, 16384)
        c.advanced.movementTickInterval = clampInt("advanced.movementTickInterval", c.advanced.movementTickInterval, 2, 200)
        c.advanced.scheduleCheckTicks = clampInt("advanced.scheduleCheckTicks", c.advanced.scheduleCheckTicks, 10, 2400)
        c.skin.fetchTimeoutSeconds = clampInt("skin.fetchTimeoutSeconds", c.skin.fetchTimeoutSeconds, 2, 60)
        c.skin.maxDownloadKb = clampInt("skin.maxDownloadKb", c.skin.maxDownloadKb, 16, 2048)
    }

    fun save() {
        try {
            Files.createDirectories(path.parent)
            Files.newBufferedWriter(path).use { gson.toJson(config, it) }
        } catch (e: Exception) {
            NpcEditorMod.LOGGER.error("Failed to write npceditor.json", e)
        }
    }
}
