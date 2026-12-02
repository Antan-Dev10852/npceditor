package antan.npceditor.permission

import antan.npceditor.config.ConfigManager
import net.minecraft.entity.Entity
import net.minecraft.server.network.ServerPlayerEntity
import java.lang.reflect.Method

enum class PermissionLevel(val rank: Int) {
    NONE(0),
    VIEWER(1),
    BUILDER(2),
    ADMIN(3);

    fun atLeast(other: PermissionLevel) = rank >= other.rank
}

object NpcPermissions {
    private val checkMethod: Method? = runCatching {
        Class.forName("me.lucko.fabric.api.permissions.v0.Permissions")
            .getMethod("check", Entity::class.java, String::class.java, Boolean::class.javaPrimitiveType)
    }.getOrNull()

    private fun external(player: ServerPlayerEntity, node: String): Boolean {
        val method = checkMethod ?: return false
        if (node.isBlank()) return false
        return runCatching { method.invoke(null, player, node, false) as Boolean }.getOrDefault(false)
    }

    fun hasNode(player: ServerPlayerEntity, node: String): Boolean =
        external(player, node) || player.hasPermissionLevel(ConfigManager.config.adminOpLevel)

    fun levelOf(player: ServerPlayerEntity): PermissionLevel {
        val c = ConfigManager.config
        val ext = c.useExternalPermissions
        if ((ext && external(player, c.adminPermissionNode)) || player.hasPermissionLevel(c.adminOpLevel)) return PermissionLevel.ADMIN
        if ((ext && external(player, c.builderPermissionNode)) || player.hasPermissionLevel(c.builderOpLevel)) return PermissionLevel.BUILDER
        if ((ext && external(player, c.viewerPermissionNode)) || player.hasPermissionLevel(c.viewerOpLevel)) return PermissionLevel.VIEWER
        return PermissionLevel.NONE
    }
}
