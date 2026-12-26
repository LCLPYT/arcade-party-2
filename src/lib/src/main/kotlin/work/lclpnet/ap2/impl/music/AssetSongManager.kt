package work.lclpnet.ap2.impl.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/**
 * Provides songs from asset repositories.
 *
 * Every song is an asset with a `song.yml`, see [SongManifest].
 * Song tags are listing assets.
 */
class AssetSongManager(
    private val assetService: AssetService,
    private val logger: Logger,
) : SongManager {

    private val assets = SongAssets(assetService)

    override suspend fun getSongs(tag: Identifier): Set<WeightedSong> = withContext(Dispatchers.IO) {
        when (val res = assetService.getListing(tag.assetId)) {
            is AssetListingResult.Success -> res.listing.items.mapNotNullTo(LinkedHashSet()) { readItem(it.item) }

            else -> {
                logger.error("Failed to fetch songs for '{}': {}", tag, res)
                emptySet()
            }
        }
    }

    override suspend fun getSong(songId: Identifier): WeightedSong? = withContext(Dispatchers.IO) {
        try {
            val meta = assets.fetchSong(songId.assetId).manifest.info.meta

            createSong(songId, listOf(Variant(1f, meta)))
        } catch (e: IOException) {
            logger.error("Failed to fetch song '{}'", songId, e)
            null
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
        val songs = variants.mapTo(LinkedHashSet<LoadableSong>()) { AssetLoadableSong(songId, it.weight, it.overrides, assets) }

        return SimpleWeightedSong(songs, songId)
    }

    /**
     * @param weight The weight of the variant when choosing a random variant of the same song.
     * @param overrides Metadata that takes precedence over the metadata of the song.
     */
    private data class Variant(val weight: Float, val overrides: SongInfo.Meta)
}
