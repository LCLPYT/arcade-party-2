package work.lclpnet.ap2.mode_default.cmd

import com.mojang.brigadier.context.CommandContext
import net.minecraft.commands.CommandPermissionLevels
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component
import work.lclpnet.ap2.mode_default.api.SkipResult
import work.lclpnet.ap2.mode_default.api.Skippable
import work.lclpnet.kibu.cmd.type.CommandRegistrar
import work.lclpnet.kibu.cmd.type.KibuCommand

class SkipCommand(private val skippable: Skippable) : KibuCommand {

    override fun register(registrar: CommandRegistrar) {
        registrar.registerCommand(command())
    }

    private fun command() = Commands.literal("skip")
        .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
        .executes { ctx -> skip(ctx) }

    private fun skip(ctx: CommandContext<CommandSourceStack>): Int {
        val result = skippable.skip()

        ctx.getSource().sendSystemMessage(Component.literal(result.message))

        return if (result == SkipResult.ALREADY_SKIPPED) 0 else 1
    }
}
