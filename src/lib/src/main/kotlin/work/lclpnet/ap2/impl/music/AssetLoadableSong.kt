package work.lclpnet.ap2.impl.music

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.future
import kotlinx.coroutines.withContext
import net.minecraft.resources.Identifier
import org.slf4j.Logger
import work.lclpnet.ap2.api.music.ConfiguredSong
import work.lclpnet.ap2.api.music.LoadableSong
import work.lclpnet.ap2.api.music.SongCache
import work.lclpnet.ap2.api.music.SongInfo
import work.lclpnet.ap2.impl.map.assetId
import work.lclpnet.notica.api.CheckedSong
import work.lclpnet.notica.util.ServerSongLoader
import java.util.concurrent.CompletableFuture

/**
 * A variant (e.g. a section) of a song asset.
 * @param overrides Takes precedence over the metadata in the `song.yml` of the asset.
 */
class AssetLoadableSong(
    private val songId: Identifier,
    private val weight: Float,
    private val overrides: SongInfo.Meta,
    private val assets: SongAssets,
    private val scope: CoroutineScope,
) : LoadableSong {

    override fun load(cache: SongCache, logger: Logger): CompletableFuture<ConfiguredSong> = scope.future {
        val song = assets.fetchSong(songId.assetId)
        val info = song.manifest.info

        // the cache key must be the song id and not the file, as songs can share a file but CheckedSong contains the id
        val checkedSong = cache.getCachedSong(songId)
            ?: readSong(song).also { cache.cacheSong(songId, it) }

        ConfiguredSong(checkedSong, info.withMeta(overrides.withParent(info.meta)))
    }

    private suspend fun readSong(song: SongAssets.Song): CheckedSong {
        val input = assets.openSource(song)

        return withContext(Dispatchers.IO) {
            input.use { ServerSongLoader.load(it, songId) }
        }
    }

    override fun getId(): Identifier = songId

    override fun getWeight(): Float = weight

    override fun getStartTick(): Int = overrides.startTick.orElse(0) ?: 0
}
