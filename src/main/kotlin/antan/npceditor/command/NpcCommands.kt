package antan.npceditor.command

import antan.npceditor.config.ConfigManager
import antan.npceditor.item.ModItems
import antan.npceditor.permission.NpcPermissions
import antan.npceditor.permission.PermissionLevel
import antan.npceditor.service.DialogueService
import antan.npceditor.service.NpcService
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.IntegerArgumentType
import net.minecraft.item.ItemStack
import net.minecraft.server.command.CommandManager
import net.minecraft.server.command.ServerCommandSource
import net.minecraft.text.Text

object NpcCommands {
    private fun allowed(source: ServerCommandSource, level: PermissionLevel, fallbackOp: Int): Boolean {
        val player = source.player
        return if (player != null) NpcPermissions.levelOf(player).atLeast(level) else source.hasPermissionLevel(fallbackOp)
    }

    fun register(dispatcher: CommandDispatcher<ServerCommandSource>) {
        dispatcher.register(
            CommandManager.literal("npcdialogue")
                .then(
                    CommandManager.argument("token", IntegerArgumentType.integer())
                        .then(
                            CommandManager.argument("index", IntegerArgumentType.integer(0, 15))
                                .executes { ctx ->
                                    val player = ctx.source.player ?: return@executes 0
                                    DialogueService.choose(
                                        player,
                                        IntegerArgumentType.getInteger(ctx, "token"),
                                        IntegerArgumentType.getInteger(ctx, "index")
                                    )
                                    1
                                }
                        )
                )
        )
        dispatcher.register(
            CommandManager.literal("npceditor")
                .requires { allowed(it, PermissionLevel.VIEWER, 0) }
                .then(CommandManager.literal("open")
                    .requires { it.player != null }
                    .executes { ctx ->
                        NpcService.openEditor(ctx.source.playerOrThrow)
                        1
                    })
                .then(CommandManager.literal("wand")
                    .requires { allowed(it, PermissionLevel.BUILDER, 2) && it.player != null }
                    .executes { ctx ->
                        val player = ctx.source.playerOrThrow
                        val stack = ItemStack(ModItems.NPC_EDITOR_WAND)
                        if (!player.giveItemStack(stack)) player.dropItem(stack, false)
                        ctx.source.sendFeedback({ Text.translatable("npceditor.command.given") }, false)
                        1
                    })
                .then(CommandManager.literal("reload")
                    .requires { allowed(it, PermissionLevel.ADMIN, 3) }
                    .executes { ctx ->
                        ConfigManager.load()
                        ctx.source.sendFeedback({ Text.translatable("npceditor.command.reloaded") }, true)
                        1
                    })
                .then(CommandManager.literal("status")
                    .requires { allowed(it, PermissionLevel.ADMIN, 3) }
                    .executes { ctx ->
                        NpcService.statusLines(ctx.source.server).forEach { line -> ctx.source.sendFeedback({ Text.literal(line) }, false) }
                        1
                    })
                .then(CommandManager.literal("validate")
                    .requires { allowed(it, PermissionLevel.ADMIN, 3) }
                    .executes { ctx ->
                        val problems = NpcService.validateStored(ctx.source.server)
                        if (problems.isEmpty()) {
                            ctx.source.sendFeedback({ Text.literal("All stored NPCs passed validation.") }, false)
                        } else {
                            ctx.source.sendFeedback({ Text.literal("${problems.size} problem(s) found:") }, false)
                            problems.take(15).forEach { p -> ctx.source.sendFeedback({ Text.literal(" - $p") }, false) }
                            if (problems.size > 15) ctx.source.sendFeedback({ Text.literal(" ...and ${problems.size - 15} more, see the log.") }, false)
                            problems.forEach { p -> antan.npceditor.NpcEditorMod.LOGGER.warn("Validation: $p") }
                        }
                        problems.size
                    })
        )
    }
}
