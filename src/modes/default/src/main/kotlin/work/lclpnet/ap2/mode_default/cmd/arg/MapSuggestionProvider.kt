package work.lclpnet.ap2.mode_default.cmd.arg

import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.Suggestions
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.future.future
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion
import net.minecraft.commands.suggestions.SuggestionContext
import net.minecraft.resources.Identifier
import net.minecraft.server.MinecraftServer
import org.slf4j.Logger
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.impl.map.MapException
import work.lclpnet.ap2.impl.map.MapFacade
import work.lclpnet.ap2.impl.map.levelId
import java.util.concurrent.CompletableFuture
import java.util.function.Supplier

/**
 * Suggests the maps of the currently selected mini-game.
 * As suggestions are requested on every keystroke, the maps are only listed once per selected mini-game.
 */
class MapSuggestionProvider(
    private val mapFacade: MapFacade,
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val gameSupplier: Supplier<MiniGame?>
) : ServerOnlyCustomSuggestion {

    private var buffer: Buffer? = null

    override fun generate(
        server: MinecraftServer,
        context: CommandContext<out SuggestionContext>,
        builder: SuggestionsBuilder
    ): CompletableFuture<Suggestions> {
        val miniGame = gameSupplier.get() ?: return builder.buildFuture()
        val mapIds = bufferedMapIds(miniGame.id)

        return scope.future {
            for (mapId in mapIds.await()) {
                builder.suggest(mapId.toString())
            }

            builder.build()
        }
    }

    @Synchronized
    private fun bufferedMapIds(gameId: Identifier): Deferred<List<Identifier>> {
        buffer?.takeIf { it.gameId == gameId }?.let { return it.mapIds }

        val mapIds = scope.async { listMapIds(gameId) }

        buffer = Buffer(gameId, mapIds)

        return mapIds
    }

    private suspend fun listMapIds(gameId: Identifier): List<Identifier> = try {
        mapFacade.listMaps(gameId).map { it.levelId }
    } catch (e: MapException) {
        logger.error("Failed to list maps of {} for suggestions", gameId, e)
        emptyList()
    }

    private class Buffer(val gameId: Identifier, val mapIds: Deferred<List<Identifier>>)
}
