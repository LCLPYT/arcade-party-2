package work.lclpnet.ap2.impl.map

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.minecraft.resources.Identifier
import org.slf4j.Logger
import work.lclpnet.ap2.ApConstants
import work.lclpnet.gaco.ds.queue.JsonFileQueuePersistence
import work.lclpnet.gaco.ds.queue.SeamlessQueue
import work.lclpnet.game.map.GameMapRef
import java.util.*

class SeamlessMapRandomizer(
    private val random: Random,
    private val logger: Logger,
) : MapRandomizer {

    @Volatile
    private var forcedMap: Identifier? = null

    override suspend fun pickMap(gameId: Identifier, maps: List<GameMapRef>): GameMapRef {
        require(maps.isNotEmpty()) { "Maps must not be empty" }

        val mapsById = maps.associateBy { it.levelId }

        forcedMap?.let { forced ->
            mapsById[forced]?.let { return it }

            logger.warn("Forced map {} is not available for {}, picking a random map", forced, gameId)
        }

        val mapId = withContext(Dispatchers.IO) { nextMapId(gameId, mapsById.keys) }

        return mapsById.getValue(mapId)
    }

    private fun nextMapId(gameId: Identifier, mapIds: Set<Identifier>): Identifier {
        val queuePersistence = JsonFileQueuePersistence.create(
            ApConstants.RUNTIME_CONFIG_ID,
            gameId.withSuffix("/map_queue"),
            Identifier.CODEC,
            logger
        )

        // forget maps that no longer exist, otherwise they would count towards the current cycle
        val transfer = queuePersistence.restore().map { id: Identifier -> id.takeIf { it in mapIds } }

        val margin = (mapIds.size * MARGIN_PERCENT).toInt()
        val queue = SeamlessQueue(mapIds, random, margin, transfer)

        val next = queue.next()

        queue.pushElement(next)
        queuePersistence.store(queue.transfer())

        return next
    }

    override fun forceMap(mapId: Identifier?) {
        this.forcedMap = mapId
    }

    companion object {
        private const val MARGIN_PERCENT = 0.35f
    }
}
