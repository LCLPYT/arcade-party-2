package work.lclpnet.ap2.impl.bootstrap

import io.ktor.utils.io.CancellationException
import kotlinx.coroutines.*
import kotlinx.coroutines.future.await
import org.slf4j.Logger
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.api.config.Ap2Config
import work.lclpnet.ap2.api.config.ConfigManager
import work.lclpnet.ap2.api.music.SongManager
import work.lclpnet.ap2.impl.data.DataManager
import work.lclpnet.ap2.impl.data.JsonDataSource
import work.lclpnet.ap2.impl.data.MapDynamicData
import work.lclpnet.ap2.impl.data.MutableDataManager
import work.lclpnet.ap2.impl.i18n.VanillaTranslations
import work.lclpnet.ap2.impl.map.MapFacade
import work.lclpnet.ap2.impl.map.MapFacadeImpl
import work.lclpnet.ap2.impl.map.SeamlessMapRandomizer
import work.lclpnet.ap2.impl.music.AssetSongManager
import work.lclpnet.ap2.util.AssetManager
import work.lclpnet.ap2.util.FontService
import work.lclpnet.ap2.util.mojang.SkinFetcher.Companion.createHttpClient
import work.lclpnet.ap2.util.mojang.SkinFetcher.Companion.sharedAssetCacheBlocking
import work.lclpnet.config.json.JsonConfigFactory
import work.lclpnet.gaco.asset.*
import work.lclpnet.gaco.asset.cache.AssetCache
import work.lclpnet.gaco.asset.config.AssetRepoConfigParser
import work.lclpnet.gaco.asset.config.ConfigLoadResult
import work.lclpnet.game.api.GameEnvironment
import work.lclpnet.game.api.LevelFacade
import work.lclpnet.game.map.MapService
import work.lclpnet.game.util.commonProvides
import java.io.IOException
import java.io.InputStream
import java.lang.Runnable
import java.net.MalformedURLException
import java.net.URI
import java.net.URL
import java.nio.file.Files
import java.nio.file.Path
import java.util.*
import kotlin.io.path.createParentDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText

private const val CACHE_TTL_SECONDS = 3600

class ApBootstrap(
    private val configFactory: JsonConfigFactory<Ap2Config>,
    private val logger: Logger,
    private val cleanup: Cleanup,
) {
    suspend fun loadConfig(): ConfigManager {
        val configPath = Path.of("config")
            .resolve(ApConstants.ID)
            .resolve("config.json")

        val configManager = ConfigManager(configPath, configFactory, logger)

        configManager.init(Dispatchers.IO.asExecutor()).await()

        return configManager
    }

    /**
     * Creates the asset service for maps, configured in `config/ap2/maps.yml`.
     * If the config file does not exist, the bundled default config is copied first.
     */
    suspend fun createMapAssetService(): AssetService = withContext(Dispatchers.IO) {
        val configPath = Path.of("config")
            .resolve(ApConstants.ID)
            .resolve("maps.yml")

        if (!configPath.exists()) {
            configPath.createParentDirectories()

            openResource("/ap2/maps.yml").use { Files.copy(it, configPath) }
        }

        val config = when (val res = AssetRepoConfigParser(logger).load(configPath.readText())) {
            is ConfigLoadResult.Success -> res.config
            is ConfigLoadResult.Failure -> throw IOException("Failed to parse $configPath: ${res.error}")
        }

        AssetServiceFactory(logger, AssetServiceFactory.getSharedCacheDir(CommonAssets.MAPS))
            .create(config, commonProvides())
    }

    private fun createMultiAssetRepo(uris: List<URI>, cache: AssetCache?, type: String): MultiAssetRepository {
        val repositories = uris
            .map { uri -> createAssetRepo(uri, cache) }
            .toTypedArray()

        check(repositories.isNotEmpty()) {
            "Asset source '$type' is empty"
        }

        return MultiAssetRepository(repositories, logger)
    }

    private fun createAssetRepo(uri: URI, cache: AssetCache?): AssetRepository {
        val repo = UriAssetRepository(uri, logger)

        // if uri is remote, use cache repository
        if (cache == null || uri.host == null) {
            return repo
        }

        val url: URL

        try {
            url = uri.toURL()
        } catch (_: MalformedURLException) {
            return repo
        }

        if ("file".equals(url.protocol, ignoreCase = true)) {
            return repo
        }

        return CacheAssetRepository(cache, repo, CACHE_TTL_SECONDS, logger)
    }

    fun createAssetCache(type: String): AssetCache? {
        try {
            return AssetCache.createUserCache(type, logger)
        } catch (e: IOException) {
            logger.error("Failed to create $type cache", e)
            return null
        }
    }

    suspend fun dispatch(
        config: Ap2Config,
        environment: GameEnvironment,
        vanillaTranslations: VanillaTranslations,
        fontService: FontService
    ): Result {
        val server = environment.server

        val songsCache = withCleanup("songs cache") { createAssetCache(ASSET_TYPE_SONGS) }
        val levelFacade = withCleanup("level facade") { environment.worldFacade }
        val mapAssetService = withCleanup("map asset service") { createMapAssetService() }
        val mapService = withCleanup("map service") { MapService(mapAssetService, logger) }

        val mapFacade = MapFacadeImpl(
            levelFacade,
            SeamlessMapRandomizer(Random(), logger),
            mapAssetService,
            mapService,
            server,
            logger
        )

        val songRepo: AssetRepository = createMultiAssetRepo(config.songsSource, songsCache, ASSET_TYPE_SONGS)
        val songManager = AssetSongManager(songRepo, logger)
        val dataManager = MutableDataManager()

        return coroutineScope {
            val assetManagerTask = async(Dispatchers.IO) { createAssetManagerBlocking() }
            launch(Dispatchers.IO) { loadContainer(dataManager) }
            launch(Dispatchers.IO) { vanillaTranslations.init() }
            launch(Dispatchers.IO) { fontService.init() }

            val assetManager = assetManagerTask.await()

            Result(levelFacade, mapFacade, songManager, dataManager, assetManager)
        }
    }

    private fun createAssetManagerBlocking(): AssetManager {
        val httpClient = withCleanup("http client") { createHttpClient() }
        val mojangAssetCache = withCleanup("mojang asset cache") { sharedAssetCacheBlocking(logger) }

        return AssetManager(httpClient, mojangAssetCache)
    }

    suspend fun loadContainer(dataManager: MutableDataManager) =
        withContext(Dispatchers.IO) {
            val data = MapDynamicData.builder()
                .addSource(JsonDataSource(logger) { openConfigurationFile() })
                .build()

            dataManager.setData(data)
        }

    fun openConfigurationFile(): InputStream = openResource("/configuration.json")

    private fun openResource(path: String): InputStream =
        requireNotNull(javaClass.getResourceAsStream(path)) {
            "File not found: $path"
        }

    private inline fun <T : AutoCloseable> withCleanup(subject: String, block: () -> T): T {
        val closable = block()

        cleanup.whenDone {
            try {
                closable.close()
            } catch (err: Throwable) {
                if (err is CancellationException) {
                    throw err
                }

                logger.error("Failed to close $subject", err)
            }
        }

        return closable
    }

    data class Result(
        val levelFacade: LevelFacade,
        val mapFacade: MapFacade,
        val songManager: SongManager,
        val dataManager: DataManager,
        val assetManager: AssetManager
    )

    fun interface Cleanup {
        fun whenDone(action: Runnable)
    }

    companion object {
        const val ASSET_TYPE_SONGS: String = "songs"
    }
}
