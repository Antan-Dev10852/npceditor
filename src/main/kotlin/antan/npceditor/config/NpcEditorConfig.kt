package antan.npceditor.config

class NpcDefaults {
    var nameVisible = true
    var nameColor = "white"
    var invulnerable = true
    var persistent = true
    var gravity = true
    var pushable = false
    var glowing = false
    var invisible = false
    var autoRespawn = true
    var movement = "LOOK_AT_PLAYERS"
    var movementSpeed = 0.25f
    var scale = 1.0f
}

class UiSettings {
    var accentColor = "#FFCB05"
    var secondaryAccentColor = "#3B5BA7"
    var backgroundColor = "#D0101018"
    var panelColor = "#F01B1B26"
    var panelHighlightColor = "#FF2A2A3A"
    var textColor = "#FFFFFF"
    var mutedTextColor = "#A0A0B0"
    var dangerColor = "#E04646"
    var successColor = "#4CD964"
    var animationSpeed = 0.25f
    var showTooltips = true
    var maxPanelWidth = 440
    var maxPanelHeight = 280
    var enableAnimations = true
    var enableSounds = true
    var highContrast = false
    var showSprites = true
    var spriteNamespace = "xaerominimap"
    var spriteRoot = "entity/icon/sprite"
}

class TrainerSettings {
    var maxTeamSize = 6
    var maxLevel = 100
    var maxEvTotal = 510
    var maxEvPerStat = 252
    var maxDialogueLines = 10
    var maxDialogueLength = 240
    var dialogueLineDelayTicks = 30
    var battleStartDelayTicks = 20
    var activeBattleTimeoutSeconds = 1800
    var allowTestBattles = true
    var allowedFormats = mutableListOf("singles", "doubles", "triples")
    var defaultFormat = "singles"
    var defaultCooldownSeconds = 0
    var maxCooldownSeconds = 604800
    var validateAgainstCobblemon = true
}

class InteractionSettings {
    var maxDialogueNodes = 30
    var maxChoices = 4
    var maxChoiceLength = 48
    var maxNodeIdLength = 24
    var dialogueRange = 8.0
    var sessionTimeoutSeconds = 120
    var maxRewards = 20
    var maxRewardCount = 2304
    var maxStages = 5
    var maxRequirements = 12
    var allowCommandRewards = true
    var commandPermissionLevel = 2
    var maxCommandLength = 200
    var announceRewards = true
    var commandWhitelist = mutableListOf(
        "give", "xp", "experience", "effect", "title", "tellraw", "say", "playsound", "particle", "advancement", "recipe", "scoreboard"
    )
    var commandBlacklist = mutableListOf(
        "op", "deop", "stop", "ban", "ban-ip", "pardon", "pardon-ip", "kick", "whitelist", "execute", "function", "reload",
        "save-all", "save-off", "save-on", "setidletimeout", "debug", "perf", "publish", "datapack", "data", "transfer", "npceditor", "npcdialogue"
    )
}

class TransferSettings {
    var maxFileSizeKb = 1024
    var maxBackups = 10
    var autoBackupOnStop = true
    var allowBuilderImport = false
    var allowBuilderTemplates = true
    var maxTemplates = 200
    var maxTemplateNameLength = 40
    var maxTemplateDescriptionLength = 160
    var folderName = "npceditor"
    var datapackNamespace = "npceditor_export"
    var datapackPackFormat = 48
}

class AdvancedSettings {
    var maxWaypoints = 16
    var maxScheduleSlots = 8
    var maxTournamentOpponents = 16
    var maxGroupNameLength = 24
    var movementTickInterval = 10
    var scheduleCheckTicks = 40
    var followRange = 16.0
    var followStopDistance = 3.0
    var maxPathPauseSeconds = 600
    var maxWanderRadius = 64
    var maxLevelPerWin = 20
    var conversationHoldSeconds = 15
    var spawnParticles = true
    var interactDebounceTicks = 8
    var faceNpcToPlayer = true
    var interactSound = "entity.villager.ambient"
    var rewardSound = "entity.experience_orb.pickup"
}

class SkinSettings {
    var enabled = true
    var allowPlayerLookup = true
    var allowSkindex = true
    var allowDirectUrl = true
    var allowedHosts = mutableListOf("minecraftskins.com", "www.minecraftskins.com", "textures.minecraft.net", "skins.minecraft.net")
    var maxDownloadKb = 256
    var maxPageKb = 1536
    var maxStoredKb = 64
    var fetchTimeoutSeconds = 10
    var fetchCooldownSeconds = 5
    var forceNpcClass = ""
    var userAgent = "CobblemonNpcEditor/1.0"
}

class NpcEditorConfig {
    var adminOpLevel = 4
    var builderOpLevel = 2
    var viewerOpLevel = 0
    var adminPermissionNode = "npceditor.admin"
    var builderPermissionNode = "npceditor.builder"
    var viewerPermissionNode = "npceditor.viewer"
    var useExternalPermissions = true
    var buildersCanEditOthers = true
    var buildersCanDelete = true
    var buildersCanTeleport = true
    var maxNpcsTotal = 500
    var maxNpcsPerBuilder = 100
    var maxNameLength = 48
    var maxTitleLength = 32
    var maxDescriptionLength = 256
    var maxIdLength = 32
    var maxAspects = 16
    var minScale = 0.1f
    var maxScale = 5.0f
    var maxMovementSpeed = 1.0f
    var actionCooldownTicks = 2
    var respawnCheckIntervalTicks = 100
    var respawnConfirmChecks = 2
    var removeOrphanedEntities = true
    var logActions = true
    var defaultNpcClass = ""
    var defaultWandMode = "CREATION"
    var allowedWandModes = mutableListOf("CREATION", "EDITING", "DUPLICATION", "SELECTION")
    var allowAdoptingUntrackedNpcs = true
    var blockedNpcClasses = mutableListOf<String>()
    var allowedDimensions = mutableListOf<String>()
    var defaults = NpcDefaults()
    var ui = UiSettings()
    var trainer = TrainerSettings()
    var interaction = InteractionSettings()
    var transfer = TransferSettings()
    var advanced = AdvancedSettings()
    var skin = SkinSettings()
}
