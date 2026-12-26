package work.lclpnet.ap2.mode_default.cmd

import com.mojang.brigadier.context.CommandContext
import kotlinx.coroutines.CoroutineScope
import net.minecraft.commands.CommandPermissionLevels
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.arguments.IdentifierArgument
import net.minecraft.commands.suggestions.SuggestionProviders
import net.minecraft.network.chat.Component
import org.slf4j.Logger
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.impl.map.MapFacade
import work.lclpnet.ap2.mode_default.cmd.arg.MapSuggestionProvider
import work.lclpnet.kibu.cmd.type.CommandRegistrar
import work.lclpnet.kibu.cmd.type.KibuCommand
import java.util.function.Supplier

class ForceMapCommand(
    private val mapFacade: MapFacade,
    scope: CoroutineScope,
    logger: Logger,
    gameSupplier: Supplier<MiniGame?>
) : KibuCommand {

    private val mapSuggestions = MapSuggestionProvider(mapFacade, scope, logger, gameSupplier)

    override fun register(registrar: CommandRegistrar) {
        registrar.registerCommand(command())
    }

    private fun command() = Commands.literal("forcemap")
        .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
        .then(
            Commands.argument("mapId", IdentifierArgument.id())
                .suggests(SuggestionProviders.serverOnly(mapSuggestions))
                .executes { ctx -> forceMap(ctx) }
        )

    private fun forceMap(ctx: CommandContext<CommandSourceStack>): Int {
        val mapId = IdentifierArgument.getId(ctx, "mapId")

        mapFacade.forceMap(mapId)

        ctx.getSource().sendSystemMessage(Component.literal("Next map will be \"$mapId\""))

        return 1
    }
}
