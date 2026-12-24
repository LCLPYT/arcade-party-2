package work.lclpnet.ap2.mode_default.cmd.arg

import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.Suggestions
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion
import net.minecraft.commands.suggestions.SuggestionContext
import net.minecraft.server.MinecraftServer
import work.lclpnet.ap2.impl.base.MiniGameManager
import java.util.concurrent.CompletableFuture

class MiniGameSuggestionProvider(
    private val miniGameManager: MiniGameManager
) : ServerOnlyCustomSuggestion {

    override fun generate(
        server: MinecraftServer,
        context: CommandContext<out SuggestionContext>,
        builder: SuggestionsBuilder
    ): CompletableFuture<Suggestions> {
        for (game in miniGameManager.games) {
            builder.suggest(game.id.toString())
        }

        return builder.buildFuture()
    }
}
