package antan.npceditor.item

import antan.npceditor.config.ConfigManager
import antan.npceditor.data.WandMode
import antan.npceditor.permission.NpcPermissions
import antan.npceditor.permission.PermissionLevel
import antan.npceditor.service.NpcService
import net.minecraft.component.DataComponentTypes
import net.minecraft.component.type.NbtComponent
import net.minecraft.entity.LivingEntity
import net.minecraft.entity.player.PlayerEntity
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.item.tooltip.TooltipType
import net.minecraft.nbt.NbtCompound
import net.minecraft.server.network.ServerPlayerEntity
import net.minecraft.text.Text
import net.minecraft.util.ActionResult
import net.minecraft.util.Formatting
import net.minecraft.util.Hand
import net.minecraft.util.TypedActionResult
import net.minecraft.world.World
import net.minecraft.item.ItemUsageContext

class NpcEditorWandItem(settings: Settings) : Item(settings) {
    override fun use(world: World, user: PlayerEntity, hand: Hand): TypedActionResult<ItemStack> {
        val stack = user.getStackInHand(hand)
        if (world.isClient || user !is ServerPlayerEntity) return TypedActionResult.success(stack, world.isClient)
        if (!NpcPermissions.levelOf(user).atLeast(PermissionLevel.VIEWER)) {
            user.sendMessage(Text.translatable("npceditor.wand.no_permission").formatted(Formatting.RED), true)
            return TypedActionResult.fail(stack)
        }
        if (user.isSneaking) {
            val next = cycle(stack)
            user.sendMessage(
                Text.translatable("npceditor.wand.mode_changed", Text.translatable(next.translationKey)).formatted(Formatting.GOLD),
                true
            )
        } else {
            NpcService.openEditor(user)
        }
        return TypedActionResult.success(stack, false)
    }

    override fun useOnBlock(context: ItemUsageContext): ActionResult {
        val player = context.player as? ServerPlayerEntity ?: return ActionResult.success(context.world.isClient)
        if (context.world.isClient) return ActionResult.SUCCESS
        if (!NpcPermissions.levelOf(player).atLeast(PermissionLevel.VIEWER)) return ActionResult.FAIL
        if (player.isSneaking) return ActionResult.PASS
        val mode = modeOf(context.stack)
        if (mode == WandMode.CREATION) {
            val pos = context.blockPos.offset(context.side)
            val hint = NbtCompound()
            hint.putString("dimension", player.serverWorld.registryKey.value.toString())
            hint.putDouble("x", pos.x + 0.5)
            hint.putDouble("y", pos.y.toDouble())
            hint.putDouble("z", pos.z + 0.5)
            hint.putFloat("yaw", player.yaw + 180f)
            NpcService.openEditor(player, "new", hint)
        } else {
            NpcService.openEditor(player)
        }
        return ActionResult.SUCCESS
    }

    override fun useOnEntity(stack: ItemStack, user: PlayerEntity, entity: LivingEntity, hand: Hand): ActionResult {
        if (user.world.isClient) return ActionResult.SUCCESS
        val player = user as? ServerPlayerEntity ?: return ActionResult.PASS
        val level = NpcPermissions.levelOf(player)
        if (!level.atLeast(PermissionLevel.VIEWER)) return ActionResult.FAIL
        var id = NpcService.idOf(entity)
        if (id == null) {
            if (!level.atLeast(PermissionLevel.BUILDER)) return ActionResult.PASS
            val adopted = NpcService.adopt(player, entity)
            if (adopted == null) {
                player.sendMessage(Text.translatable("npceditor.wand.not_managed").formatted(Formatting.RED), true)
                return ActionResult.FAIL
            }
            id = adopted.id
        }
        val storage = NpcService.storage(player.server)
        val data = storage.npcs[id] ?: return ActionResult.FAIL
        NpcService.select(player, id)
        when (modeOf(stack)) {
            WandMode.SELECTION -> {
                player.sendMessage(Text.translatable("npceditor.wand.selected", data.displayName).formatted(Formatting.GREEN), true)
                NpcService.send(player, false)
            }
            WandMode.DUPLICATION -> {
                if (!level.atLeast(PermissionLevel.BUILDER)) return ActionResult.FAIL
                val copy = NpcService.duplicateData(player, level, data)
                if (copy != null) {
                    NpcService.select(player, copy.id)
                    NpcService.spawn(player.server, copy)
                    player.sendMessage(Text.translatable("npceditor.wand.duplicated", copy.displayName).formatted(Formatting.GREEN), true)
                    NpcService.send(player, false)
                }
            }
            else -> NpcService.openEditor(player, "edit")
        }
        return ActionResult.SUCCESS
    }

    override fun appendTooltip(
        stack: ItemStack,
        context: TooltipContext,
        tooltip: MutableList<Text>,
        type: TooltipType
    ) {
        tooltip.add(
            Text.translatable("npceditor.wand.mode", Text.translatable(modeOf(stack).translationKey)).formatted(Formatting.GOLD)
        )
        tooltip.add(Text.translatable("npceditor.wand.hint").formatted(Formatting.GRAY))
        tooltip.add(Text.translatable("npceditor.wand.hint_sneak").formatted(Formatting.DARK_GRAY))
    }

    companion object {
        private const val MODE_KEY = "mode"

        fun allowedModes(): List<WandMode> {
            val modes = ConfigManager.config.allowedWandModes.mapNotNull { name ->
                WandMode.entries.firstOrNull { it.name.equals(name, true) }
            }
            return modes.ifEmpty { WandMode.entries.toList() }
        }

        fun modeOf(stack: ItemStack): WandMode {
            val fallback = WandMode.parse(ConfigManager.config.defaultWandMode)
            val nbt = stack.get(DataComponentTypes.CUSTOM_DATA)?.copyNbt() ?: return fallback
            val mode = WandMode.parse(nbt.getString(MODE_KEY), fallback)
            return if (mode in allowedModes()) mode else allowedModes().first()
        }

        fun setMode(stack: ItemStack, mode: WandMode) {
            val nbt = stack.get(DataComponentTypes.CUSTOM_DATA)?.copyNbt() ?: NbtCompound()
            nbt.putString(MODE_KEY, mode.name)
            stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt))
        }

        fun cycle(stack: ItemStack): WandMode {
            val modes = allowedModes()
            val current = modeOf(stack)
            val next = modes[(modes.indexOf(current) + 1).mod(modes.size)]
            setMode(stack, next)
            return next
        }

        fun heldWand(player: ServerPlayerEntity): ItemStack? {
            val main = player.mainHandStack
            if (main.item is NpcEditorWandItem) return main
            val off = player.offHandStack
            if (off.item is NpcEditorWandItem) return off
            return null
        }
    }
}
