package work.lclpnet.ap2.impl.map

import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerLevel
import work.lclpnet.game.api.LevelOptions
import work.lclpnet.game.map.GameMap
import work.lclpnet.game.map.GameMapRef
import java.io.IOException
import java.io.InputStream

interface MapFacade {

    /**
     * Lists all maps of a mini-game, sorted by id.
     * Display properties, such as the name, authors and the icon, are defined in the listing.
     *
     * **NOTE**: The listing is currently not checked for compatibility, a listed map might have no version for the current environment.
     * @param gameId The game identifier.
     * @return References to the maps. Empty, if there is no listing for the game.
     * @throws MapException If the listing could not be fetched.
     */
    suspend fun listMaps(gameId: Identifier): List<GameMapRef>

    /**
     * Opens a specific map and makes it the current map.
     * If the map is not yet loaded, it will be loaded first.
     * Newly joining players will be moved to the new map.
     * As the map is not discovered by a listing, only properties of the `map.yml` are available.
     * @param assetId The asset id of the map, e.g. `ap2/preparation`.
     * @param options The level options to specify loading behavior.
     * @return The opened map level and its map data.
     * @throws MapException If the map could not be fetched.
     */
    suspend fun openMap(assetId: String, options: LevelOptions): Pair<ServerLevel, GameMap>

    /**
     * Opens a random map that matches a given game identifier.
     * For example, if `ap2:spleef` is given, this method will open a random map for the "spleef" mini-game.
     * If a map was forced using [forceMap], it is preferred.
     * Listed maps that are unavailable, e.g. because they are incompatible, are skipped.
     * @param gameId The game identifier.
     * @param options The level options to specify loading behavior.
     * @return The opened map level and its map data, including the properties from the listing.
     * @throws MapException If there is no available map for the game or if the map could not be fetched.
     */
    suspend fun openRandomMap(gameId: Identifier, options: LevelOptions): Pair<ServerLevel, GameMap>

    /**
     * Forces a map to be picked by [openRandomMap], if it is listed for the requested game.
     * @param mapId The [levelId] of the map, or null to reset.
     */
    fun forceMap(mapId: Identifier?)

    /**
     * Opens a file of the exact asset version [map] is from.
     * @param map The map.
     * @param file The path of the file within the map asset.
     * @return The file content. The caller has to close the stream.
     * @throws IOException If the file could not be fetched.
     */
    suspend fun openFile(map: GameMap, file: String): InputStream
}

class MapException(message: String) : Exception(message)
