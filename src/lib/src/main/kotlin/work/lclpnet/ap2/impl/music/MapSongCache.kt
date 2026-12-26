package work.lclpnet.ap2.impl.music

import work.lclpnet.ap2.api.music.SongCache
import work.lclpnet.notica.api.CheckedSong
import java.util.concurrent.ConcurrentHashMap

class MapSongCache : SongCache {

    private val cache = ConcurrentHashMap<Any, CheckedSong>()

    override fun getCachedSong(key: Any): CheckedSong? = cache[key]

    override fun cacheSong(key: Any, song: CheckedSong) {
        cache[key] = song
    }
}
