package work.lclpnet.ap2.api.music

import work.lclpnet.notica.api.CheckedSong

interface SongCache {

    fun getCachedSong(key: Any): CheckedSong?

    fun cacheSong(key: Any, song: CheckedSong)
}
