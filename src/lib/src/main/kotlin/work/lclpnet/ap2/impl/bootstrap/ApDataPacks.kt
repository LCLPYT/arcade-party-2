package work.lclpnet.ap2.impl.bootstrap

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.future.future
import kotlinx.coroutines.withContext
import org.slf4j.Logger
import work.lclpnet.ap2.api.config.Ap2Config
import work.lclpnet.config.json.JsonConfigFactory
import work.lclpnet.gaco.asset.AssetListingResult
import work.lclpnet.gaco.asset.CommonAssets
import work.lclpnet.game.api.data.DataPackSink
import work.lclpnet.game.api.data.GameDataPacks
import work.lclpnet.game.map.FetchMapResult
import work.lclpnet.game.map.GameMapRef
import work.lclpnet.game.map.ListMapsResult
import work.lclpnet.game.map.MapService
import work.lclpnet.game.map.PullMapResult
import java.io.IOException
import java.lang.AutoCloseable
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor

class ApDataPacks(
    private val cacheDirectory: Path,
    private val configFactory: JsonConfigFactory<Ap2Config>,
    private val logger: Logger
) : GameDataPacks {

    override fun downloadPacks(dataPackSink: DataPackSink, executor: Executor): CompletableFuture<Void?> {
        return CoroutineScope(executor.asCoroutineDispatcher()).future {
            val cleanup = ArrayList<Runnable>()
            val resources = ArrayList<AutoCloseable>()

            try {
                downloadPacksAsync(dataPackSink, cleanup, resources)
            } catch (e: Throwable) {
                logger.error("Failed to locate data packs", e)
                throw e
            } finally {
                for (resource in resources) {
                    try {
                        resource.close()
                    } catch (e: Throwable) {
                        logger.error("Failed to close resource {}", resource, e)
                    }
                }

                for (action in cleanup) {
                    try {
                        action.run()
                    } catch (e: Throwable) {
                        logger.error("Failed to cleanup", e)
                    }
                }
            }

            null
        }
    }

    private suspend fun downloadPacksAsync(
        dataPackSink: DataPackSink,
        cleanup: MutableList<Runnable>,
        resources: MutableList<AutoCloseable>
    ) {
        val bootstrap = ApBootstrap(configFactory, logger) { task -> cleanup.add(task) }

        val assetService = bootstrap.createAssetService(CommonAssets.MAPS).also { resources.add(it) }
        val mapService = MapService(assetService, logger).also { resources.add(it) }

        val maps = when (val res = mapService.listMaps("datapacks")) {
            is ListMapsResult.Success -> res.list

            is ListMapsResult.AssetFetchProblem -> {
                if (res.reason is AssetListingResult.AssetNotFound) return

                throw IOException("Failed to list data pack maps: ${res.reason}")
            }
        }

        for (ref in maps) {
            fetchDataPacks(mapService, ref, dataPackSink)
        }
    }

    private suspend fun fetchDataPacks(mapService: MapService, ref: GameMapRef, sink: DataPackSink) {
        val map = when (val res = mapService.fetchMap(ref)) {
            is FetchMapResult.Success -> res.map

            else -> {
                logger.error("Failed to fetch data packs of map {}: {}", ref.id, res)
                return
            }
        }

        val directory = cacheDirectory.resolve("data_pack_maps").resolve(map.id)

        when (val res = mapService.pullMap(map, directory)) {
            is PullMapResult.Success -> {}

            else -> {
                logger.error("Failed to pull data packs of map {}: {}", map.id, res)
                return
            }
        }

        try {
            withContext(Dispatchers.IO) {
                offerPacksFrom(directory, sink)
            }
        } catch (e: IOException) {
            logger.error("Failed to read data packs of map {}", map.id, e)
        }
    }

    @Throws(IOException::class)
    private fun offerPacksFrom(directory: Path, sink: DataPackSink) {
        val packsDir = directory.resolve("datapacks")

        if (!Files.isDirectory(packsDir)) return

        val packs: List<Path>

        Files.list(packsDir).use { files ->
            packs = files.filter { it.fileName.toString().endsWith(".zip") }
                .filter { Files.isRegularFile(it) }
                .toList()
        }

        for (pack in packs) {
            try {
                Files.newInputStream(pack).use { input ->
                    sink.offer(pack.fileName, input)
                }
            } catch (e: IOException) {
                logger.error("Failed to copy data pack {}", pack, e)
            }
        }
    }
}
