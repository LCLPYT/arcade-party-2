package work.lclpnet.ap2.impl.map

import kotlinx.coroutines.*
import kotlinx.coroutines.future.await
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.Level
import org.apache.commons.io.FileUtils
import org.slf4j.Logger
import work.lclpnet.ap2.game.util.setupGameLevel
import work.lclpnet.game.api.LevelFacade
import work.lclpnet.game.api.LevelOptions
import work.lclpnet.game.map.*
import work.lclpnet.game.map.MapDescriptor
import work.lclpnet.kibu.hook.util.PositionRotation
import work.lclpnet.kibu.world.KibuLevels
import work.lclpnet.kibu.world.mixin.MinecraftServerAccessor
import work.lclpnet.map_api.GameMapApi
import work.lclpnet.map_api.data.type.PositionData
import xyz.nucleoid.fantasy.RuntimeLevelHandle
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

class MapFacadeImpl(
    private val levelFacade: LevelFacade,
    private val mapRandomizer: MapRandomizer,
    private val mapService: MapService,
    private val server: MinecraftServer,
    private val logger: Logger,
) : MapFacade {

    override suspend fun changeMap(assetId: String, options: LevelOptions): ServerLevel? {
        val map = when (val res = mapService.fetchMap(assetId)) {
            is FetchMapResult.Success -> res.map

            else -> {
                logger.error("Failed to fetch map {}: {}", assetId, res)
                return null
            }
        }

        try {
            return levelFacade.changeLevel(
                map.levelId,
                options,
                { level ->
                    val data = GameMapApi.get(server).dataManager.awaitWorldData(level.dimension()).await()

                    val spawn = data.get("spawn", PositionData) ?: run {
                        val pos = map.spawnPosition

                        PositionRotation(pos.x(), pos.y(), pos.z(), map.spawnYaw, 0f)
                    }

                    spawn
                },
                { key ->
                    changeToYetUnloadedMap(map, key) ?: error("Failed to create runtime level $key for map ${map.id}")
                }
            )
        } catch (err: Throwable) {
            if (err is CancellationException) {
                currentCoroutineContext().ensureActive()
            }

            logger.error("Failed to change level for map {}", map.id, err)

            return null
        }
    }

    private suspend fun changeToYetUnloadedMap(
        map: GameMap,
        key: ResourceKey<Level>
    ): RuntimeLevelHandle? {
        val session = (server as MinecraftServerAccessor).storageSource
        val directory = session.getDimensionPath(key)

        prepareMapFiles(map, directory)

        return loadMap(key)
    }

    private suspend fun prepareMapFiles(map: GameMap, directory: Path) {
        if (Files.exists(directory)) {
            FileUtils.forceDelete(directory.toFile())
        }

        when (val res = mapService.pullMap(map, directory)) {
            is PullMapResult.Success -> {}

            else -> logger.error("Failed to pull map {} to {}: {}", map.id, directory, res)
        }
    }

    private suspend fun loadMap(key: ResourceKey<Level>): RuntimeLevelHandle = withContext(server.asCoroutineDispatcher()) {
        KibuLevels.getInstance()
            .getWorldManager(server)
            .openPersistentLevel(key.identifier())
            .orElseThrow { IllegalStateException("Failed to load map $key") }
    }

    override suspend fun openRandomMap(
        gameId: Identifier,
        mapOptions: LevelOptions,
    ): Pair<ServerLevel, GameMap>? {
        val map = mapRandomizer.nextMap(gameId)
        val world = changeMap(map.asset.path, mapOptions) ?: return null

        setupGameLevel(world)

        return world to map
    }

    override suspend fun getMapIds(gameId: Identifier): List<Identifier> {
        return mapManager.collection()
            .mapIdsWithPrefix(gameId)
            .sorted()
            .toList()
    }

    override suspend fun getMaps(gameId: Identifier): List<GameMap> {
        return mapManager.collection()
            .mapsWithPrefix(gameId)
            .sorted(Comparator.comparing { map: GameMap ->
                map.levelId
            })
            .toList()
    }

    override suspend fun getMap(mapId: Identifier): GameMap? {
        return mapManager.collection().getMap(mapId).orElse(null)
    }

    override suspend fun reloadMaps(gameId: Identifier) = withContext(Dispatchers.IO) {
        try {
            mapManager.loadAll(MapDescriptor(gameId))
        } catch (e: IOException) {
            throw RuntimeException("Failed to reload maps for game id $gameId", e)
        }
    }

    override fun forceMap(mapId: Identifier?) {
        mapRandomizer.forceMap(mapId)
    }
}
