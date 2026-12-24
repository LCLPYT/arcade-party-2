package work.lclpnet.ap2.game.dance_floor.cmd

import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.Suggestions
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import net.minecraft.commands.CommandPermissionLevels
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.arguments.IdentifierArgument
import net.minecraft.commands.arguments.IntegerArgument
import net.minecraft.commands.suggestions.SuggestionContext
import net.minecraft.commands.suggestions.SuggestionProviders
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import work.lclpnet.ap2.impl.music.SongHandler
import work.lclpnet.kibu.cmd.type.CommandRegistrar
import work.lclpnet.kibu.cmd.type.KibuCommand
import java.util.concurrent.CompletableFuture

class SetSongCommand(
    val songs: SongHandler,
    val skipCurrent: Runnable
) : KibuCommand {

    override fun register(registrar: CommandRegistrar) {
        registrar.registerCommand(
            Commands.literal("ap2:set_song")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(
                    Commands.argument("song", IdentifierArgument.id())
                        .suggests(SuggestionProviders.serverOnly { _, _, builder -> availableSongs(builder) })
                        .executes(this::setSong)
                        .then(
                            Commands.argument("time", IntegerArgument.integer())
                                .suggests(SuggestionProviders.serverOnly { _, ctx, builder -> availableTimes(ctx, builder) })
                                .executes(this::setSongTime)
                        )))
    }

    private fun availableSongs(
        builder: SuggestionsBuilder
    ): CompletableFuture<Suggestions> {
        songs.songIds.stream()
            .map { obj: Identifier? -> obj.toString() }
            .forEach { text: String? -> builder.suggest(text) }

        return builder.buildFuture()
    }

    private fun availableTimes(
        ctx: CommandContext<out SuggestionContext>,
        builder: SuggestionsBuilder
    ): CompletableFuture<Suggestions> {
        val id = IdentifierArgument.getId(ctx, "song")

        songs.streamSongsById(id)
            .mapToInt { song -> song!!.getInfo().meta.startTick.orElse(0)!! }
            .forEach(builder::suggest)

        return builder.buildFuture()
    }

    private fun setSong(ctx: CommandContext<CommandSourceStack>): Int {
        val id = IdentifierArgument.getId(ctx, "song")

        val song = songs.getRandomSongById(id).orElse(null)

        if (song == null) {
            ctx.getSource()!!.sendFailure(Component.literal("Unknown song \"$id\""))
            return 0
        }

        songs.pushPrioritySong(song)

        ctx.getSource()!!.sendSystemMessage(Component.literal("Set song to \"$id\""))

        skipCurrent.run()

        return 1
    }

    private fun setSongTime(ctx: CommandContext<CommandSourceStack>): Int {
        val id = IdentifierArgument.getId(ctx, "song")
        val startTick = IntegerArgument.getInteger(ctx, "time")

        val song = songs.getSongByIdAndTime(id, startTick).orElse(null)

        if (song == null) {
            ctx.getSource()!!.sendFailure(Component.literal("Unknown song \"$id\" with time $startTick"))
            return 0
        }

        songs.pushPrioritySong(song)

        ctx.getSource()!!.sendSystemMessage(Component.literal("Set song to \"$id\" with time $startTick"))

        skipCurrent.run()

        return 1
    }
}
