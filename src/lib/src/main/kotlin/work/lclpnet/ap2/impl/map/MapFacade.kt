package work.lclpnet.ap2.impl.map

import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerLevel
import work.lclpnet.game.api.LevelOptions
import work.lclpnet.game.map.GameMap

interface MapFacade {

    /**
     * Changes the current map.
     * If the new map is not yet loaded, it will be loaded first.
     * All players will be moved to the new map by default.
     * Newly joining players will be moved to the new map as well.
     * @param assetId The asset id of the map to download and open.
     * @param options The world options to specify loading behavior.
     * @return The loaded map level, or null if there was an error.
     */
    suspend fun changeMap(assetId: String, options: LevelOptions): ServerLevel?

    /**
     * Opens a random map that matches a given game identifier.
     * For example, if `ap:spleef` is given, this method will open a random map for the "spleef" mini-game.
     * @param gameId The game identifier.
     * @param mapOptions The map options.
     * @return The opened map level and its map data, or null if there was an error.
     */
    suspend fun openRandomMap(gameId: Identifier, mapOptions: LevelOptions): Pair<ServerLevel, GameMap>?

    suspend fun getMapIds(gameId: Identifier): List<Identifier>

    suspend fun getMaps(gameId: Identifier): List<GameMap>

    suspend fun getMap(mapId: Identifier): GameMap?

    suspend fun reloadMaps(gameId: Identifier)

    fun forceMap(mapId: Identifier?)

    suspend fun findMapIdByPrefix(prefix: Identifier): Identifier? {
        return getMapIds(prefix).firstOrNull()
    }

    /**
     * Opens a random map that matches a given game identifier.
     * For example, if `ap:spleef` is given, this method will open a random map for the "spleef" mini-game.
     * @param gameId The game identifier.
     * @return The opened map level and its map data.
     */
    suspend fun openRandomMap(gameId: Identifier): Pair<ServerLevel, GameMap> {
        return openRandomMap(gameId, LevelOptions.TEMPORARY)
    }
}
