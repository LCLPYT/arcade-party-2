package work.lclpnet.ap2.impl.map

import net.minecraft.resources.Identifier
import work.lclpnet.game.map.GameMapRef

interface MapRandomizer {

    /**
     * Picks the next map to play.
     * @param gameId The game identifier.
     * @param maps The maps to choose from. Must not be empty.
     * @return One of the [maps].
     */
    suspend fun pickMap(gameId: Identifier, maps: List<GameMapRef>): GameMapRef

    /**
     * Forces a map to be picked, if it is available.
     * @param mapId The [levelId] of the map, or null to reset.
     */
    fun forceMap(mapId: Identifier?)
}
