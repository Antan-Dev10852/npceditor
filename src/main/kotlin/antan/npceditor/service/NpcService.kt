package antan.npceditor.service

import antan.npceditor.NpcEditorMod
import antan.npceditor.cobblemon.CobblemonBridge
import antan.npceditor.config.ConfigManager
import antan.npceditor.data.MovementType
import antan.npceditor.data.NpcData
import antan.npceditor.data.NpcStorage
import antan.npceditor.data.WandMode
import antan.npceditor.data.NpcProgress
import antan.npceditor.network.CatalogPayload
import antan.npceditor.network.EditorStatePayload
import antan.npceditor.permission.NpcPermissions
import antan.npceditor.permission.PermissionLevel
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.entity.Entity
import net.minecraft.nbt.NbtCompound
import net.minecraft.nbt.NbtList
import net.minecraft.nbt.NbtString
import net.minecraft.registry.RegistryKey
import net.minecraft.registry.RegistryKeys
import net.minecraft.server.MinecraftServer
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.server.world.ServerWorld
import net.minecraft.util.Identifier
import java.util.UUID

object NpcService {
    private const val TAG_PREFIX = "npceditor:"
    private val idPattern = Regex("[a-z0-9_\\-]+")
    private val aspectPattern = Regex("[a-z0-9_\\-:./]+")
    private val selections = HashMap<UUID, String>()
    private val lastAction = HashMap<UUID, Int>()
    private val missingCounts = HashMap<String, Int>()

    private val config get() = ConfigManager.config

    fun tagOf(id: String) = TAG_PREFIX + id

    fun idOf(entity: Entity): String? =
        entity.commandTags.firstOrNull { it.startsWith(TAG_PREFIX) }?.substring(TAG_PREFIX.length)

    fun storage(server: MinecraftServer): NpcStorage = NpcStorage.get(server)

    fun worldOf(server: MinecraftServer, dimension: String): ServerWorld? {
        val id = Identifier.tryParse(dimension) ?: return null
        return server.getWorld(RegistryKey.of(RegistryKeys.WORLD, id))
    }

    fun findEntity(server: MinecraftServer, data: NpcData): Entity? {
        val uuid = data.entityUuid ?: return null
        val preferred = worldOf(server, data.dimension)
        val first = preferred?.getEntity(uuid)
        if (first != null && !first.isRemoved) return first
        for (world in server.worlds) {
            if (world === preferred) continue
            val entity = world.getEntity(uuid)
            if (entity != null && !entity.isRemoved) return entity
        }
        return null
    }

    fun forget(player: ServerPlayerEntity) {
        selections.remove(player.uuid)
        lastAction.remove(player.uuid)
        TrainerService.forget(player)
    }

    fun select(player: ServerPlayerEntity, id: String) {
        selections[player.uuid] = id
    }

    fun selectedId(player: ServerPlayerEntity): String = selections[player.uuid] ?: ""

    fun log(message: String) {
        if (config.logActions) NpcEditorMod.LOGGER.info(message)
    }

    fun openEditor(player: ServerPlayerEntity, startMode: String = "dashboard", hint: NbtCompound? = null) {
        send(player, true, null, false, startMode, hint, false)
    }

    fun send(
        player: ServerPlayerEntity,
        open: Boolean,
        message: String? = null,
        error: Boolean = false,
        startMode: String = "dashboard",
        hint: NbtCompound? = null,
        saved: Boolean = false,
        extra: NbtCompound? = null
    ) {
        val state = buildState(player)
        state.putString("startMode", startMode)
        state.putBoolean("saved", saved)
        state.putBoolean("error", error)
        if (message != null) state.putString("message", message)
        if (hint != null) state.put("hint", hint)
        if (extra != null) for (k in extra.keys) extra.get(k)?.let { state.put(k, it) }
        ServerPlayNetworking.send(player, EditorStatePayload(state, open))
    }

    private fun usableClasses(): List<String> =
        CobblemonBridge.availableClasses().filter { it !in config.blockedNpcClasses }

    private fun buildState(player: ServerPlayerEntity): NbtCompound {
        val server = player.server
        val storage = storage(server)
        val level = NpcPermissions.levelOf(player)
        val c = config
        val nbt = NbtCompound()
        nbt.putInt("perm", level.rank)
        val held = antan.npceditor.item.NpcEditorWandItem.heldWand(player)
        val heldMode = if (held != null) antan.npceditor.item.NpcEditorWandItem.modeOf(held) else WandMode.parse(c.defaultWandMode)
        nbt.putString("mode", heldMode.name)
        nbt.putString("selected", selectedId(player))
        val list = NbtList()
        for (d in storage.npcs.values) {
            val s = NbtCompound()
            s.putString("id", d.id)
            s.putString("name", d.displayName)
            s.putString("npcClass", d.npcClass)
            s.putString("dimension", d.dimension)
            s.putDouble("x", d.x)
            s.putDouble("y", d.y)
            s.putDouble("z", d.z)
            s.putBoolean("disabled", d.disabled)
            s.putBoolean("loaded", findEntity(server, d) != null)
            s.putBoolean("trainer", d.trainer.enabled)
            s.putString("template", d.template)
            s.putString("owner", d.ownerName)
            s.putString("group", d.group)
            list.add(s)
        }
        nbt.put("npcs", list)
        nbt.put("templates", TemplateService.summaries(player))
        storage.npcs[selectedId(player)]?.let { nbt.put("selectedData", it.toNbt()) }
        val defaults = NpcData.fromConfig(c)
        if (defaults.npcClass.isBlank()) defaults.npcClass = usableClasses().firstOrNull() ?: ""
        defaults.dimension = player.serverWorld.registryKey.value.toString()
        defaults.x = player.x
        defaults.y = player.y
        defaults.z = player.z
        defaults.yaw = player.yaw
        defaults.pitch = 0f
        nbt.put("defaults", defaults.toNbt())
        val classes = NbtList()
        usableClasses().forEach { classes.add(NbtString.of(it)) }
        nbt.put("classes", classes)
        val limits = NbtCompound()
        limits.putFloat("minScale", c.minScale)
        limits.putFloat("maxScale", c.maxScale)
        limits.putFloat("maxSpeed", c.maxMovementSpeed)
        limits.putInt("maxName", c.maxNameLength)
        limits.putInt("maxTitle", c.maxTitleLength)
        limits.putInt("maxDescription", c.maxDescriptionLength)
        limits.putInt("maxId", c.maxIdLength)
        limits.putInt("maxPokemonLevel", c.trainer.maxLevel)
        limits.putInt("maxTeam", c.trainer.maxTeamSize)
        limits.putInt("maxEvTotal", c.trainer.maxEvTotal)
        limits.putInt("maxEvPerStat", c.trainer.maxEvPerStat)
        limits.putInt("maxDialogue", c.trainer.maxDialogueLength * c.trainer.maxDialogueLines)
        nbt.put("limits", limits)
        val ui = NbtCompound()
        val u = c.ui
        ui.putString("accent", u.accentColor)
        ui.putString("secondary", u.secondaryAccentColor)
        ui.putString("background", u.backgroundColor)
        ui.putString("panel", u.panelColor)
        ui.putString("highlight", u.panelHighlightColor)
        ui.putString("text", u.textColor)
        ui.putString("muted", u.mutedTextColor)
        ui.putString("danger", u.dangerColor)
        ui.putString("success", u.successColor)
        ui.putFloat("animation", u.animationSpeed)
        ui.putBoolean("tooltips", u.showTooltips)
        ui.putBoolean("animations", u.enableAnimations)
        ui.putBoolean("sprites", u.showSprites)
        ui.putBoolean("sounds", u.enableSounds)
        ui.putBoolean("contrast", u.highContrast)
        ui.putString("spriteNamespace", u.spriteNamespace)
        ui.putString("spriteRoot", u.spriteRoot)
        ui.putInt("maxWidth", u.maxPanelWidth)
        ui.putInt("maxHeight", u.maxPanelHeight)
        nbt.put("ui", ui)
        return nbt
    }

    private fun deny(player: ServerPlayerEntity) =
        send(player, false, "You do not have permission to do that.", true)

    fun handle(player: ServerPlayerEntity, action: String, data: NbtCompound) {
        val level = NpcPermissions.levelOf(player)
        if (!level.atLeast(PermissionLevel.VIEWER)) return
        val tick = player.server.ticks
        val last = lastAction[player.uuid]
        if (last != null && tick - last < config.actionCooldownTicks) return
        lastAction[player.uuid] = tick
        if (handleManagement(player, level, action, data)) return
        when (action) {
            "open", "refresh" -> send(player, false)
            "select" -> {
                val id = data.getString("id")
                if (storage(player.server).npcs.containsKey(id)) selections[player.uuid] = id
                send(player, false)
            }
            "resetprogress" -> if (level == PermissionLevel.ADMIN) {
                val id = data.getString("id")
                NpcProgress.get(player.server).clear(id)
                log("${player.gameProfile.name} reset progress for NPC $id")
                send(player, false, "Player progress for this NPC was reset.")
            } else deny(player)
            "catalog" -> ServerPlayNetworking.send(player, CatalogPayload(NpcCatalog.toNbt()))
            "testbattle" -> if (level.atLeast(PermissionLevel.BUILDER)) {
                val error = TrainerService.startTest(player, data.getString("id"))
                if (error != null) send(player, false, error, true)
            } else deny(player)
            "setmode" -> {
                val wand = antan.npceditor.item.NpcEditorWandItem.heldWand(player)
                if (wand != null) {
                    if (data.getBoolean("cycle")) {
                        antan.npceditor.item.NpcEditorWandItem.cycle(wand)
                    } else {
                        val requested = WandMode.parse(data.getString("mode"))
                        if (requested in antan.npceditor.item.NpcEditorWandItem.allowedModes()) {
                            antan.npceditor.item.NpcEditorWandItem.setMode(wand, requested)
                        }
                    }
                }
                send(player, false)
            }
            "save" -> if (level.atLeast(PermissionLevel.BUILDER)) save(player, level, data) else deny(player)
            "spawn" -> if (level.atLeast(PermissionLevel.BUILDER)) respawn(player, level, data.getString("id")) else deny(player)
            "despawn" -> if (level.atLeast(PermissionLevel.BUILDER)) despawn(player, level, data.getString("id")) else deny(player)
            "duplicate" -> if (level.atLeast(PermissionLevel.BUILDER)) duplicate(player, level, data.getString("id")) else deny(player)
            "teleport" -> if (level.atLeast(PermissionLevel.BUILDER) && (config.buildersCanTeleport || level == PermissionLevel.ADMIN)) teleport(player, data.getString("id")) else deny(player)
            "delete" -> if (level == PermissionLevel.ADMIN || (level == PermissionLevel.BUILDER && config.buildersCanDelete)) delete(player, level, data.getString("id")) else deny(player)
            else -> Unit
        }
    }

    private fun canTouch(player: ServerPlayerEntity, level: PermissionLevel, data: NpcData): Boolean =
        level == PermissionLevel.ADMIN || config.buildersCanEditOthers || data.owner == null || data.owner == player.uuid

    private fun slug(text: String): String {
        val s = text.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        return if (s.isEmpty()) "npc" else s
    }

    private fun uniqueId(storage: NpcStorage, base: String): String {
        val max = config.maxIdLength
        var root = base.take(max)
        if (root.isEmpty()) root = "npc"
        if (!storage.npcs.containsKey(root)) return root
        var n = 2
        while (true) {
            val suffix = "_$n"
            val candidate = root.take(max - suffix.length) + suffix
            if (!storage.npcs.containsKey(candidate)) return candidate
            n++
        }
    }

    private fun sanitize(server: MinecraftServer, d: NpcData): String? {
        val c = config
        d.displayName = d.displayName.trim().take(c.maxNameLength)
        if (d.displayName.isBlank()) return "The NPC needs a name."
        d.description = d.description.trim().take(c.maxDescriptionLength)
        d.title = d.title.trim().take(c.maxTitleLength)
        d.nameColor = NpcApplier.sanitizeColor(d.nameColor)
        d.scale = d.scale.coerceIn(c.minScale, c.maxScale)
        d.movementSpeed = d.movementSpeed.coerceIn(0f, c.maxMovementSpeed)
        d.aspects = d.aspects.map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && aspectPattern.matches(it) }
            .distinct().take(c.maxAspects).toMutableList()
        val classes = usableClasses()
        if (d.npcClass.isBlank()) d.npcClass = c.defaultNpcClass.ifBlank { classes.firstOrNull() ?: "" }
        if (d.npcClass in c.blockedNpcClasses) return "That NPC class is blocked on this server."
        if (classes.isNotEmpty() && d.npcClass !in classes) return "Unknown NPC class: ${d.npcClass}"
        if (worldOf(server, d.dimension) == null) return "Unknown dimension: ${d.dimension}"
        if (c.allowedDimensions.isNotEmpty() && d.dimension !in c.allowedDimensions) return "NPCs are not allowed in ${d.dimension}."
        if (!d.x.isFinite() || !d.y.isFinite() || !d.z.isFinite() || !d.yaw.isFinite() || !d.pitch.isFinite()) return "Invalid position."
        d.x = d.x.coerceIn(-29_999_000.0, 29_999_000.0)
        d.z = d.z.coerceIn(-29_999_000.0, 29_999_000.0)
        d.y = d.y.coerceIn(-2048.0, 4096.0)
        d.pitch = d.pitch.coerceIn(-90f, 90f)
        return TrainerValidator.sanitize(d.trainer)
    }

    private fun save(player: ServerPlayerEntity, level: PermissionLevel, data: NbtCompound) {
        val server = player.server
        val storage = storage(server)
        val incoming = NpcData.fromNbt(data)
        val error = sanitize(server, incoming)
        if (error != null) return send(player, false, error, true)
        val interactionError = InteractionValidator.sanitize(incoming, level, storage.npcs[incoming.id])
        if (interactionError != null) return send(player, false, interactionError, true)
        val existing = storage.npcs[incoming.id]
        val saved: NpcData
        if (existing == null) {
            if (storage.npcs.size >= config.maxNpcsTotal) return send(player, false, "The NPC limit for this server has been reached.", true)
            if (level != PermissionLevel.ADMIN && storage.npcs.values.count { it.owner == player.uuid } >= config.maxNpcsPerBuilder) {
                return send(player, false, "You have reached your personal NPC limit.", true)
            }
            val requested = incoming.id.trim()
            if (requested.isNotEmpty() && (!idPattern.matches(requested) || requested.length > config.maxIdLength)) {
                return send(player, false, "Invalid NPC identifier.", true)
            }
            if (requested.isNotEmpty() && storage.npcs.containsKey(requested)) {
                return send(player, false, "An NPC with that identifier already exists.", true)
            }
            incoming.id = if (requested.isNotEmpty()) requested else uniqueId(storage, slug(incoming.displayName))
            incoming.owner = player.uuid
            incoming.ownerName = player.gameProfile.name
            incoming.createdAt = System.currentTimeMillis()
            incoming.entityUuid = null
            incoming.revision = 1
            incoming.template = incoming.template.take(48)
            storage.npcs[incoming.id] = incoming
            saved = incoming
        } else {
            if (!canTouch(player, level, existing)) return deny(player)
            incoming.owner = existing.owner
            incoming.ownerName = existing.ownerName
            incoming.createdAt = existing.createdAt
            incoming.entityUuid = existing.entityUuid
            incoming.template = existing.template
            incoming.extra = existing.extra
            incoming.revision = existing.revision + 1
            storage.npcs[incoming.id] = incoming
            saved = incoming
        }
        storage.markDirty()
        selections[player.uuid] = saved.id
        val moveNow = data.getBoolean("moveNow")
        val spawnNow = data.getBoolean("spawnNow")
        val entity = findEntity(server, saved)
        when {
            saved.disabled -> {
                entity?.discard()
                saved.entityUuid = null
            }
            entity != null && !moveNow -> NpcApplier.apply(entity, saved)
            entity != null || spawnNow -> {
                entity?.discard()
                saved.entityUuid = null
                if (spawn(server, saved) == null) {
                    storage.markDirty()
                    return send(player, false, "Saved, but the NPC could not be spawned.", true, saved = true)
                }
            }
        }
        storage.markDirty()
        log("${player.gameProfile.name} saved NPC ${saved.id} (rev ${saved.revision})")
        send(player, false, "Saved ${saved.displayName}.", false, saved = true)
    }

    fun spawn(server: MinecraftServer, data: NpcData): Entity? {
        val world = worldOf(server, data.dimension) ?: return null
        val entity = CobblemonBridge.create(world) ?: return null
        entity.refreshPositionAndAngles(data.x, data.y, data.z, data.yaw, data.pitch)
        entity.headYaw = data.yaw
        entity.bodyYaw = data.yaw
        NpcApplier.apply(entity, data)
        if (!world.spawnEntity(entity)) return null
        InteractionFeel.puff(world, entity)
        data.entityUuid = entity.uuid
        storage(server).markDirty()
        missingCounts.remove(data.id)
        return entity
    }

    private fun respawn(player: ServerPlayerEntity, level: PermissionLevel, id: String) {
        val server = player.server
        val data = storage(server).npcs[id] ?: return send(player, false, "Unknown NPC.", true)
        if (!canTouch(player, level, data)) return deny(player)
        if (data.disabled) return send(player, false, "That NPC is disabled.", true)
        findEntity(server, data)?.discard()
        data.entityUuid = null
        if (spawn(server, data) == null) return send(player, false, "The NPC could not be spawned.", true)
        log("${player.gameProfile.name} spawned NPC ${data.id}")
        send(player, false, "Spawned ${data.displayName}.")
    }

    private fun despawn(player: ServerPlayerEntity, level: PermissionLevel, id: String) {
        val server = player.server
        val data = storage(server).npcs[id] ?: return send(player, false, "Unknown NPC.", true)
        if (!canTouch(player, level, data)) return deny(player)
        findEntity(server, data)?.discard()
        data.entityUuid = null
        storage(server).markDirty()
        send(player, false, "Despawned ${data.displayName}.")
    }

    private fun duplicate(player: ServerPlayerEntity, level: PermissionLevel, id: String) {
        val server = player.server
        val storage = storage(server)
        val source = storage.npcs[id] ?: return send(player, false, "Unknown NPC.", true)
        val copy = duplicateData(player, level, source) ?: return send(player, false, "NPC limit reached.", true)
        selections[player.uuid] = copy.id
        spawn(server, copy)
        log("${player.gameProfile.name} duplicated NPC ${source.id} as ${copy.id}")
        send(player, false, "Duplicated as ${copy.displayName}.")
    }

    fun duplicateData(player: ServerPlayerEntity, level: PermissionLevel, source: NpcData): NpcData? {
        val storage = storage(player.server)
        if (storage.npcs.size >= config.maxNpcsTotal) return null
        if (level != PermissionLevel.ADMIN && storage.npcs.values.count { it.owner == player.uuid } >= config.maxNpcsPerBuilder) return null
        val copy = source.copy()
        copy.id = uniqueId(storage, source.id + "_copy")
        copy.displayName = (source.displayName + " (Copy)").take(config.maxNameLength)
        copy.entityUuid = null
        copy.owner = player.uuid
        copy.ownerName = player.gameProfile.name
        copy.createdAt = System.currentTimeMillis()
        copy.revision = 1
        copy.dimension = player.serverWorld.registryKey.value.toString()
        copy.x = player.x
        copy.y = player.y
        copy.z = player.z
        copy.yaw = player.yaw
        storage.npcs[copy.id] = copy
        storage.markDirty()
        return copy
    }

    private fun teleport(player: ServerPlayerEntity, id: String) {
        val server = player.server
        val data = storage(server).npcs[id] ?: return send(player, false, "Unknown NPC.", true)
        val entity = findEntity(server, data)
        if (entity != null) {
            val world = entity.world as? ServerWorld ?: return
            player.teleport(world, entity.x, entity.y, entity.z, player.yaw, player.pitch)
        } else {
            val world = worldOf(server, data.dimension) ?: return send(player, false, "Unknown dimension.", true)
            player.teleport(world, data.x, data.y, data.z, data.yaw, data.pitch)
        }
        send(player, false, "Teleported to ${data.displayName}.")
    }

    private fun delete(player: ServerPlayerEntity, level: PermissionLevel, id: String) {
        val server = player.server
        val storage = storage(server)
        val data = storage.npcs[id] ?: return send(player, false, "Unknown NPC.", true)
        if (!canTouch(player, level, data)) return deny(player)
        findEntity(server, data)?.discard()
        storage.npcs.remove(id)
        storage.markDirty()
        NpcProgress.get(server).clear(id)
        selections.entries.removeIf { it.value == id }
        missingCounts.remove(id)
        log("${player.gameProfile.name} deleted NPC $id")
        send(player, false, "Deleted ${data.displayName}.")
    }

    private fun reply(player: ServerPlayerEntity, outcome: Outcome) =
        send(player, false, outcome.message, !outcome.ok)

    private fun reply(player: ServerPlayerEntity, error: String?, ok: String) =
        if (error != null) send(player, false, error, true) else send(player, false, ok)

    private fun handleManagement(player: ServerPlayerEntity, level: PermissionLevel, action: String, data: NbtCompound): Boolean {
        val server = player.server
        val storage = storage(server)
        val builder = level.atLeast(PermissionLevel.BUILDER)
        val admin = level == PermissionLevel.ADMIN
        val id = data.getString("id")
        when (action) {
            "template_save" -> if (builder) reply(player, TemplateService.save(player, level, data), "Template saved.") else deny(player)
            "template_delete" -> if (builder) reply(player, TemplateService.delete(player, level, id), "Template deleted.") else deny(player)
            "template_duplicate" -> if (builder) reply(player, TemplateService.duplicate(player, level, id), "Template duplicated.") else deny(player)
            "template_favorite" -> {
                TemplateService.favorite(player, id)
                send(player, false)
            }
            "template_use" -> {
                val draft = TemplateService.draftFor(server, id)
                if (draft == null) {
                    send(player, false, "Unknown template.", true)
                } else {
                    val extra = NbtCompound()
                    extra.put("templateDraft", draft)
                    send(player, false, extra = extra)
                }
            }
            "template_export" -> if (!builder) deny(player) else {
                val entry = TemplateService.find(server, id)
                if (entry == null) send(player, false, "Unknown template.", true) else reply(player, ExportService.exportTemplate(entry))
            }
            "listfiles" -> {
                val extra = NbtCompound()
                extra.put("files", antan.npceditor.data.PokemonSlot.stringList(ExportService.listFiles()))
                send(player, false, extra = extra)
            }
            "export" -> {
                val d = storage.npcs[id]
                if (!builder) deny(player) else if (d == null) send(player, false, "Unknown NPC.", true) else reply(player, ExportService.exportNpc(d))
            }
            "exportdatapack" -> {
                val d = storage.npcs[id]
                if (!admin) deny(player) else if (d == null) send(player, false, "Unknown NPC.", true) else reply(player, ExportService.exportDatapack(d))
            }
            "import" -> reply(player, ExportService.import(player, level, data.getString("path")))
            "backup" -> if (admin) reply(player, ExportService.backup(server, "manual")) else deny(player)
            "groupaction" -> {
                val group = data.getString("group").trim().lowercase()
                val op = data.getString("op")
                if (!builder) {
                    deny(player)
                } else if (group.isEmpty()) {
                    send(player, false, "Choose a group first.", true)
                } else {
                    val members = storage.npcs.values.filter { it.group == group && canTouch(player, level, it) }
                    for (m in members) {
                        when (op) {
                            "enable" -> if (m.disabled) {
                                m.disabled = false
                                m.revision++
                                if (findEntity(server, m) == null) spawn(server, m)
                            }
                            "disable" -> if (!m.disabled) {
                                m.disabled = true
                                m.revision++
                                findEntity(server, m)?.discard()
                                m.entityUuid = null
                            }
                            "respawn" -> if (!m.disabled) {
                                findEntity(server, m)?.discard()
                                m.entityUuid = null
                                spawn(server, m)
                            }
                        }
                    }
                    storage.markDirty()
                    log("${player.gameProfile.name} ran group action $op on $group (${members.size} NPCs)")
                    send(player, false, "Group '$group': $op applied to ${members.size} NPCs.")
                }
            }
            "fetchskin" -> {
                if (!builder) {
                    deny(player)
                } else {
                    val error = SkinService.request(player, data.getString("source"), data.getString("value"))
                    if (error != null) send(player, false, error, true) else send(player, false, "Fetching the skin…")
                }
            }
            "rename" -> {
                val d = storage.npcs[id]
                val name = data.getString("name").replace("§", "").trim().take(config.maxNameLength)
                when {
                    !builder -> deny(player)
                    d == null -> send(player, false, "Unknown NPC.", true)
                    !canTouch(player, level, d) -> deny(player)
                    name.isEmpty() -> send(player, false, "The NPC needs a name.", true)
                    else -> {
                        d.displayName = name
                        d.revision++
                        storage.markDirty()
                        findEntity(server, d)?.let { NpcApplier.apply(it, d) }
                        send(player, false, "Renamed to $name.")
                    }
                }
            }
            "toggle" -> {
                val d = storage.npcs[id]
                when {
                    !builder -> deny(player)
                    d == null -> send(player, false, "Unknown NPC.", true)
                    !canTouch(player, level, d) -> deny(player)
                    else -> {
                        d.disabled = !d.disabled
                        d.revision++
                        if (d.disabled) {
                            findEntity(server, d)?.discard()
                            d.entityUuid = null
                        } else if (findEntity(server, d) == null) {
                            spawn(server, d)
                        }
                        storage.markDirty()
                        send(player, false, if (d.disabled) "${d.displayName} is now disabled." else "${d.displayName} is now enabled.")
                    }
                }
            }
            "resetconfig" -> {
                val old = storage.npcs[id]
                when {
                    !builder -> deny(player)
                    old == null -> send(player, false, "Unknown NPC.", true)
                    !canTouch(player, level, old) -> deny(player)
                    else -> {
                        val fresh = NpcData.fromConfig(config)
                        fresh.id = old.id
                        fresh.displayName = old.displayName
                        fresh.npcClass = old.npcClass
                        fresh.owner = old.owner
                        fresh.ownerName = old.ownerName
                        fresh.createdAt = old.createdAt
                        fresh.revision = old.revision + 1
                        fresh.dimension = old.dimension
                        fresh.x = old.x
                        fresh.y = old.y
                        fresh.z = old.z
                        fresh.yaw = old.yaw
                        fresh.pitch = old.pitch
                        fresh.positionSaved = old.positionSaved
                        fresh.entityUuid = old.entityUuid
                        storage.npcs[id] = fresh
                        storage.markDirty()
                        findEntity(server, fresh)?.let { NpcApplier.apply(it, fresh) }
                        log("${player.gameProfile.name} reset configuration of NPC $id")
                        send(player, false, "Configuration reset to defaults.")
                    }
                }
            }
            else -> return false
        }
        return true
    }

    fun sendSkin(player: ServerPlayerEntity, result: SkinService.Result) {
        val extra = NbtCompound()
        val skin = NbtCompound()
        skin.putBoolean("ok", result.ok)
        skin.putByteArray("png", result.png ?: ByteArray(0))
        skin.putBoolean("slim", result.slim)
        skin.putString("source", result.source)
        skin.putString("reference", result.reference)
        extra.put("skinResult", skin)
        send(player, false, result.message, !result.ok, extra = extra)
    }

    fun addImported(player: ServerPlayerEntity, level: PermissionLevel, incoming: NpcData, keepIdentity: Boolean): String? {
        val server = player.server
        val storage = storage(server)
        if (storage.npcs.size >= config.maxNpcsTotal) return "The NPC limit for this server has been reached."
        if (!keepIdentity) {
            incoming.dimension = player.serverWorld.registryKey.value.toString()
            incoming.x = player.x
            incoming.y = player.y
            incoming.z = player.z
            incoming.yaw = player.yaw
            incoming.pitch = 0f
            incoming.positionSaved = true
        }
        sanitize(server, incoming)?.let { return it }
        InteractionValidator.sanitize(incoming, level, null)?.let { return it }
        val wanted = incoming.id.trim()
        val reusable = keepIdentity && wanted.isNotEmpty() && idPattern.matches(wanted) && wanted.length <= config.maxIdLength && !storage.npcs.containsKey(wanted)
        incoming.id = if (reusable) wanted else uniqueId(storage, slug(if (wanted.isNotEmpty()) wanted else incoming.displayName))
        if (!keepIdentity) {
            incoming.owner = player.uuid
            incoming.ownerName = player.gameProfile.name
            incoming.createdAt = System.currentTimeMillis()
        }
        incoming.entityUuid = null
        incoming.revision = 1
        incoming.template = incoming.template.take(48)
        storage.npcs[incoming.id] = incoming
        storage.markDirty()
        if (!keepIdentity && !incoming.disabled) spawn(server, incoming)
        return null
    }

    fun validateStored(server: MinecraftServer): List<String> {
        val out = mutableListOf<String>()
        val storage = storage(server)
        for (d in storage.npcs.values) {
            val copy = d.copy()
            sanitize(server, copy)?.let { out.add("${d.id}: $it") }
            InteractionValidator.sanitize(copy, PermissionLevel.ADMIN, d)?.let { out.add("${d.id}: $it") }
            for (o in d.tournament.opponents) if (d.tournament.enabled && !storage.npcs.containsKey(o)) out.add("${d.id}: tournament opponent '$o' does not exist")
        }
        return out
    }

    fun statusLines(server: MinecraftServer): List<String> {
        val storage = storage(server)
        val npcs = storage.npcs.values
        val loaded = npcs.count { findEntity(server, it) != null }
        return listOf(
            "NPCs: ${npcs.size} (${loaded} spawned, ${npcs.count { it.disabled }} disabled)",
            "Trainers: ${npcs.count { it.trainer.enabled }}, conversations: ${npcs.count { it.interaction.enabled }}, tournaments: ${npcs.count { it.tournament.enabled }}",
            "Groups: ${npcs.map { it.group }.filter { it.isNotBlank() }.distinct().size}, scheduled: ${npcs.count { it.schedule.enabled }}",
            "Templates saved: ${antan.npceditor.data.TemplateStore.get(server).templates.size}"
        )
    }

    fun selfTest(server: MinecraftServer) {
        val classes = CobblemonBridge.availableClasses().size
        val species = NpcCatalog.species().size
        val moves = NpcCatalog.moves().size
        val abilities = NpcCatalog.abilities().size
        val natures = NpcCatalog.natures().size
        NpcEditorMod.LOGGER.info("NPC Editor ready: $classes NPC classes, $species species, $moves moves, $abilities abilities, $natures natures")
        if (classes == 0) NpcEditorMod.LOGGER.warn("No Cobblemon NPC classes were found. Appearance options will be limited.")
        if (species == 0) NpcEditorMod.LOGGER.warn("No Pokémon species were found. Team validation is skipped until they load.")
        val problems = validateStored(server)
        if (problems.isNotEmpty()) NpcEditorMod.LOGGER.warn("NPC Editor found ${problems.size} problem(s) in stored NPCs. Run /npceditor validate for details.")
    }

    fun adopt(player: ServerPlayerEntity, entity: Entity): NpcData? {
        if (!config.allowAdoptingUntrackedNpcs || !CobblemonBridge.isNpc(entity)) return null
        val server = player.server
        val storage = storage(server)
        if (storage.npcs.size >= config.maxNpcsTotal) return null
        val data = NpcData.fromConfig(config)
        CobblemonBridge.readAppearance(entity, data)
        data.displayName = (entity.customName?.string ?: "NPC").take(config.maxNameLength).ifBlank { "NPC" }
        data.nameVisible = entity.isCustomNameVisible
        data.invulnerable = entity.isInvulnerable
        data.glowing = entity.isGlowing
        data.id = uniqueId(storage, slug(data.displayName))
        data.owner = player.uuid
        data.ownerName = player.gameProfile.name
        data.createdAt = System.currentTimeMillis()
        data.revision = 1
        data.dimension = (entity.world as ServerWorld).registryKey.value.toString()
        data.x = entity.x
        data.y = entity.y
        data.z = entity.z
        data.yaw = entity.yaw
        data.entityUuid = entity.uuid
        data.movement = MovementType.LOOK_AT_PLAYERS
        storage.npcs[data.id] = data
        storage.markDirty()
        entity.addCommandTag(tagOf(data.id))
        log("${player.gameProfile.name} adopted NPC entity as ${data.id}")
        return data
    }

    fun onEntityLoad(server: MinecraftServer, entity: Entity) {
        val id = idOf(entity) ?: return
        val storage = storage(server)
        val data = storage.npcs[id]
        if (data == null) {
            if (config.removeOrphanedEntities) server.execute { entity.discard() }
            return
        }
        if (data.disabled) {
            server.execute { entity.discard() }
            return
        }
        val current = data.entityUuid
        if (current == entity.uuid) return
        val existing = findEntity(server, data)
        if (existing != null && existing !== entity) {
            server.execute { entity.discard() }
            return
        }
        data.entityUuid = entity.uuid
        storage.markDirty()
    }

    fun tick(server: MinecraftServer) {
        Safe.run("scheduler") { Scheduler.tick(server) }
        Safe.run("movement") { MovementService.tick(server) }
        Safe.run("schedules") { ScheduleService.tick(server) }
        Safe.run("trainer tick") { TrainerService.tick(server) }
        Safe.run("respawn check") { respawnTick(server) }
    }

    private fun respawnTick(server: MinecraftServer) {
        val interval = config.respawnCheckIntervalTicks.coerceAtLeast(20)
        if (server.ticks % interval != 0) return
        val storage = storage(server)
        for (data in storage.npcs.values.toList()) {
            if (!data.autoRespawn || !data.positionSaved || data.disabled || data.schedule.enabled) continue
            if (findEntity(server, data) != null) {
                missingCounts.remove(data.id)
                continue
            }
            val world = worldOf(server, data.dimension) ?: continue
            val chunkX = Math.floorDiv(data.x.toInt(), 16)
            val chunkZ = Math.floorDiv(data.z.toInt(), 16)
            if (!world.chunkManager.isChunkLoaded(chunkX, chunkZ)) {
                missingCounts.remove(data.id)
                continue
            }
            val count = (missingCounts[data.id] ?: 0) + 1
            if (count >= config.respawnConfirmChecks) {
                spawn(server, data)
                missingCounts.remove(data.id)
            } else {
                missingCounts[data.id] = count
            }
        }
    }
}
