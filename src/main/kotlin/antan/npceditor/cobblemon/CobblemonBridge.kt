package antan.npceditor.cobblemon

import antan.npceditor.NpcEditorMod
import antan.npceditor.config.ConfigManager
import antan.npceditor.data.NpcData
import com.cobblemon.mod.common.CobblemonEntities
import com.cobblemon.mod.common.api.npc.NPCClasses
import com.cobblemon.mod.common.entity.npc.NPCEntity
import com.cobblemon.mod.common.entity.npc.NPCPlayerModelType
import com.cobblemon.mod.common.entity.npc.NPCPlayerTexture
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.entity.Entity
import net.minecraft.entity.LivingEntity
import net.minecraft.entity.data.TrackedData
import net.minecraft.util.Identifier
import net.minecraft.world.World
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object CobblemonBridge {
    private const val MODEL_DEFAULT = "model-default"
    private const val MODEL_SLIM = "model-slim"

    fun isNpc(entity: Entity): Boolean = entity is NPCEntity

    fun availableClasses(): List<String> =
        runCatching { NPCClasses.classes.map { it.id.toString() }.sorted() }.getOrDefault(emptyList())

    fun create(world: World): LivingEntity? = runCatching { CobblemonEntities.NPC.create(world) }.getOrNull()

    private fun skinWanted(data: NpcData): Boolean = data.skin.enabled && data.skin.png.isNotEmpty()

    private fun effectiveClassId(data: NpcData): String {
        val forced = ConfigManager.config.skin.forceNpcClass
        return if (skinWanted(data) && forced.isNotBlank()) forced else data.npcClass
    }

    fun applyAppearance(entity: Entity, data: NpcData) {
        val npc = entity as? NPCEntity ?: return
        val id = Identifier.tryParse(effectiveClassId(data))
        if (id != null) {
            val npcClass = NPCClasses.getByIdentifier(id)
            if (npcClass != null && npc.npc != npcClass) npc.npc = npcClass
        }
        val skinAspect = when {
            !skinWanted(data) -> null
            data.skin.slim -> MODEL_SLIM
            else -> MODEL_DEFAULT
        }
        val wanted = data.aspects.filter { it != MODEL_DEFAULT && it != MODEL_SLIM }.toMutableSet()
        if (skinAspect != null) wanted.add(skinAspect)
        if (npc.appliedAspects != wanted) {
            npc.appliedAspects.clear()
            npc.appliedAspects.addAll(wanted)
            npc.updateAspects()
        }
        applySkin(npc, data)
    }

    private var skinWarned = false

    private val textureTracked: Field? by lazy {
        var type: Class<*>? = NPCEntity::class.java
        var found: Field? = null
        while (type != null && found == null) {
            found = type.declaredFields.firstOrNull { f ->
                Modifier.isStatic(f.modifiers) && TrackedData::class.java.isAssignableFrom(f.type) &&
                        (f.name == "NPC_PLAYER_TEXTURE" ||
                                (f.genericType as? ParameterizedType)?.actualTypeArguments?.any { it.typeName.contains("NPCPlayerTexture") } == true)
            }
            type = type.superclass
        }
        found?.also { it.isAccessible = true }
    }

    private val loadedSkins = ConcurrentHashMap<UUID, String>()

    private fun hash(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }

    @Suppress("UNCHECKED_CAST")
    private fun trackedValue(npc: NPCEntity): NPCPlayerTexture? {
        val field = textureTracked ?: return null
        return runCatching { npc.dataTracker.get(field.get(null) as TrackedData<NPCPlayerTexture>) }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    private fun applySkinDirect(npc: NPCEntity, data: NpcData) {
        val field = textureTracked
        if (field == null) {
            if (skinWanted(data) && !skinWarned) {
                skinWarned = true
                NpcEditorMod.LOGGER.warn("Could not find the NPC player texture data in this Cobblemon version.")
            }
            return
        }
        runCatching {
            val tracked = field.get(null) as TrackedData<NPCPlayerTexture>
            val target = if (skinWanted(data)) {
                NPCPlayerTexture(data.skin.png, if (data.skin.slim) NPCPlayerModelType.SLIM else NPCPlayerModelType.DEFAULT)
            } else {
                NPCPlayerTexture(ByteArray(1), NPCPlayerModelType.NONE)
            }
            val current = npc.dataTracker.get(tracked)
            if (current.model != target.model || !current.texture.contentEquals(target.texture)) {
                npc.dataTracker.set(tracked, target)
            }
        }.onFailure { NpcEditorMod.LOGGER.warn("Could not apply the preview skin: ${it.message}") }
    }

    fun applySkin(npc: NPCEntity, data: NpcData) {
        if (npc.world.isClient) {
            applySkinDirect(npc, data)
            return
        }
        if (skinWanted(data)) {
            val model = if (data.skin.slim) NPCPlayerModelType.SLIM else NPCPlayerModelType.DEFAULT
            val key = hash(data.skin.png) + model.name
            if (loadedSkins[npc.uuid] == key) return
            runCatching {
                val dir = FabricLoader.getInstance().configDir.resolve("npceditor").resolve("skins")
                Files.createDirectories(dir)
                val file = dir.resolve(hash(data.skin.png) + ".png")
                if (!Files.exists(file)) Files.write(file, data.skin.png)
                npc.loadTexture(file.toUri(), model)
                loadedSkins[npc.uuid] = key
            }.onFailure { NpcEditorMod.LOGGER.warn("Could not apply the NPC skin: ${it.message}") }
        } else {
            loadedSkins.remove(npc.uuid)
            val current = trackedValue(npc)
            if (current != null && current.model != NPCPlayerModelType.NONE) {
                runCatching { npc.unloadTexture() }
            }
        }
    }

    fun currentClass(entity: Entity): String? = (entity as? NPCEntity)?.npc?.id?.toString()

    fun readAppearance(entity: Entity, data: NpcData) {
        val npc = entity as? NPCEntity ?: return
        data.npcClass = npc.npc.id.toString()
        data.aspects = npc.appliedAspects.filter { it != MODEL_DEFAULT && it != MODEL_SLIM }.toMutableList()
    }

    fun previewEntity(world: World, data: NpcData): LivingEntity? {
        val entity = create(world) ?: return null
        runCatching { applyAppearance(entity, data) }
        runCatching {
            val npc = entity as NPCEntity
            val npcClass = Identifier.tryParse(effectiveClassId(data))?.let { NPCClasses.getByIdentifier(it) }
            if (npcClass != null) npc.forcedResourceIdentifier = npcClass.resourceIdentifier
        }
        return entity
    }
}