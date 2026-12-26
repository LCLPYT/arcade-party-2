package work.lclpnet.ap2.impl.music

import work.lclpnet.ap2.api.music.SongCache
import work.lclpnet.notica.api.CheckedSong

/**
 * A [SongCache] that never caches any entries.
 */
object VoidSongCache : SongCache {

    override fun getCachedSong(key: Any): CheckedSong? = null

    override fun cacheSong(key: Any, song: CheckedSong) {}
}
