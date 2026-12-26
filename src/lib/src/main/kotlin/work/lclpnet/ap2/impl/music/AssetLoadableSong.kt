package work.lclpnet.ap2.impl.music

import kotlinx.coroutines.Dispatchers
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

/**
 * A variant (e.g. a section) of a song asset.
 * @param overrides Takes precedence over the metadata in the `song.yml` of the asset.
 */
class AssetLoadableSong(
    override val id: Identifier,
    override val weight: Float,
    private val overrides: SongInfo.Meta,
    private val assets: SongAssets,
) : LoadableSong {

    override val startTick: Int
        get() = overrides.startTick ?: 0

    override suspend fun load(cache: SongCache, logger: Logger): ConfiguredSong = withContext(Dispatchers.IO) {
        val song = assets.fetchSong(id.assetId)
        val info = song.manifest.info

        // the cache key must be the song id and not the file, as songs can share a file but CheckedSong contains the id
        val checkedSong = cache.getCachedSong(id)
            ?: readSong(song).also { cache.cacheSong(id, it) }

        ConfiguredSong(checkedSong, info.copy(meta = overrides.withParent(info.meta)))
    }

    private suspend fun readSong(song: SongAssets.Song): CheckedSong =
        assets.openSource(song).use { ServerSongLoader.load(it, id) }
}
