package work.lclpnet.ap2.impl.music

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.future.future
import net.minecraft.resources.Identifier
import org.slf4j.Logger
import work.lclpnet.ap2.api.music.LoadableSong
import work.lclpnet.ap2.api.music.SongInfo
import work.lclpnet.ap2.api.music.SongManager
import work.lclpnet.ap2.api.music.WeightedSong
import work.lclpnet.ap2.impl.map.assetId
import work.lclpnet.gaco.asset.AssetListingResult
import work.lclpnet.gaco.asset.AssetService
import work.lclpnet.gaco.asset.ListingItem
import java.io.IOException
import java.util.*
import java.util.concurrent.CompletableFuture

/**
 * Provides songs from asset repositories.
 *
 * Every song is an asset with a `song.yml`, see [SongManifest].
 * Song tags are listing assets.
 */
class AssetSongManager(
    private val assetService: AssetService,
    private val logger: Logger,
) : SongManager, AutoCloseable {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val assets = SongAssets(assetService)

    override fun getSongs(tag: Identifier): CompletableFuture<Set<WeightedSong>> = scope.future {
        when (val res = assetService.getListing(tag.assetId)) {
            is AssetListingResult.Success -> res.listing.items.mapNotNullTo(LinkedHashSet()) { readItem(it.item) }

            else -> {
                logger.error("Failed to fetch songs for '{}': {}", tag, res)
                emptySet()
            }
        }
    }

    override fun getSong(songId: Identifier): CompletableFuture<Optional<WeightedSong>> = scope.future {
        try {
            val meta = assets.fetchSong(songId.assetId).manifest.info.meta

            Optional.of(createSong(songId, listOf(Variant(1f, meta))))
        } catch (e: IOException) {
            logger.error("Failed to fetch song '{}'", songId, e)
            Optional.empty()
        }
    }

    private fun readItem(item: ListingItem): WeightedSong? {
        val path = item.asset.trim('/')
        val songId = Identifier.tryBuild(path.substringBefore('/'), path.substringAfter('/', ""))

        if (songId == null) {
            logger.error("Skipping song '{}', its path is not a valid identifier", item.asset)
            return null
        }

        val variants = (item.properties["variants"] as? List<*>)
            ?.filterIsInstance<Map<*, *>>()
            ?.map { Variant((it["weight"] as? Number)?.toFloat() ?: 1f, parseSongMeta(it)) }
            ?.ifEmpty { null }
            ?: listOf(Variant(1f, SongInfo.Meta.DEFAULT))

        return createSong(songId, variants)
    }

    private fun createSong(songId: Identifier, variants: List<Variant>): WeightedSong {
        val songs = variants.mapTo(LinkedHashSet<LoadableSong>()) { AssetLoadableSong(songId, it.weight, it.overrides, assets, scope) }

        return SimpleWeightedSong(songs, songId)
    }

    override fun close() {
        scope.cancel()
    }

    /**
     * @param weight The weight of the variant when choosing a random variant of the same song.
     * @param overrides Metadata that takes precedence over the metadata of the song.
     */
    private data class Variant(val weight: Float, val overrides: SongInfo.Meta)
}
