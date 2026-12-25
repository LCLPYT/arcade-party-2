package work.lclpnet.ap2.impl.map

import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.Level
import org.slf4j.Logger
import work.lclpnet.ap2.game.util.setupGameLevel
import work.lclpnet.gaco.asset.AssetFetchResult
import work.lclpnet.gaco.asset.AssetListingResult
import work.lclpnet.gaco.asset.AssetService
import work.lclpnet.game.api.LevelFacade
import work.lclpnet.game.api.LevelOptions
import work.lclpnet.game.map.*
import work.lclpnet.kibu.hook.util.PositionRotation
import work.lclpnet.kibu.world.KibuLevels
import work.lclpnet.kibu.world.mixin.MinecraftServerAccessor
import work.lclpnet.map_api.GameMapApi
import work.lclpnet.map_api.data.type.PositionData
import xyz.nucleoid.fantasy.RuntimeLevelHandle
import java.io.IOException
import java.io.InputStream

class MapFacadeImpl(
    private val levelFacade: LevelFacade,
    private val mapRandomizer: MapRandomizer,
    private val assetService: AssetService,
    private val mapService: MapService,
    private val server: MinecraftServer,
    private val logger: Logger,
) : MapFacade {

    override suspend fun listMaps(gameId: Identifier): List<GameMapRef> =
        when (val res = mapService.listMaps(gameId.assetId)) {
            is ListMapsResult.Success -> res.list.sortedBy { it.levelId }

            is ListMapsResult.AssetFetchProblem -> when (res.reason) {
                is AssetListingResult.AssetNotFound -> emptyList()
                else -> throw MapException("Failed to list maps of $gameId: ${res.reason}")
            }
        }

    override suspend fun openMap(assetId: String, options: LevelOptions): Pair<ServerLevel, GameMap> =
        when (val res = mapService.fetchMap(assetId)) {
            is FetchMapResult.Success -> openLevel(res.map, options) to res.map
            else -> throw MapException("Failed to fetch map $assetId: $res")
        }

    override suspend fun openRandomMap(gameId: Identifier, options: LevelOptions): Pair<ServerLevel, GameMap> {
        val map = fetchRandomMap(gameId)
        val level = openLevel(map, options)

        setupGameLevel(level)

        return level to map
    }

    private suspend fun fetchRandomMap(gameId: Identifier): GameMap {
        var candidates = listMaps(gameId)

        while (candidates.isNotEmpty()) {
            val ref = mapRandomizer.pickMap(gameId, candidates)

            when (val res = mapService.fetchMap(ref)) {
                is FetchMapResult.Success -> return res.map

                else -> {
                    logger.warn("Skipping unavailable map {}: {}", ref.id, res)
                    candidates = candidates - ref
                }
            }
        }

        throw MapException("No available map found for $gameId")
    }

    override fun forceMap(mapId: Identifier?) {
        mapRandomizer.forceMap(mapId)
    }

    override suspend fun openFile(map: GameMap, file: String): InputStream =
        when (val res = assetService.get(map.asset, file)) {
            is AssetFetchResult.Success -> res.data
            else -> throw IOException("Failed to fetch file $file of ${map.asset}: $res")
        }

    private suspend fun openLevel(map: GameMap, options: LevelOptions): ServerLevel = levelFacade.changeLevel(
        map.levelId,
        options,
        { level -> findSpawn(level, map) },
        { key -> loadLevel(map, key) }
    )

    private suspend fun findSpawn(level: ServerLevel, map: GameMap): PositionRotation {
        val data = GameMapApi.get(server).dataManager.awaitWorldData(level.dimension()).await()

        data.get("spawn", PositionData)?.let { return it }

        val pos = map.spawnPosition

        return PositionRotation(pos.x(), pos.y(), pos.z(), map.spawnYaw, 0f)
    }

    private suspend fun loadLevel(map: GameMap, key: ResourceKey<Level>): RuntimeLevelHandle {
        val session = (server as MinecraftServerAccessor).storageSource
        val directory = session.getDimensionPath(key)

        val res = mapService.pullMap(map, directory)

        if (res !is PullMapResult.Success) {
            throw MapException("Failed to pull map ${map.id} to $directory: $res")
        }

        return withContext(server.asCoroutineDispatcher()) {
            KibuLevels.getInstance()
                .getWorldManager(server)
                .openPersistentLevel(key.identifier())
                .orElseThrow { IllegalStateException("Failed to load level $key") }
        }
    }
}
