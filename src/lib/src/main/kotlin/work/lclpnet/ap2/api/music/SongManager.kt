package work.lclpnet.ap2.api.music

import net.minecraft.resources.Identifier

interface SongManager {

    /**
     * Get all songs of a tag. Whether the songs are actually available is only known after loading them.
     * @param tag The id of the song list, e.g. `ap2:dance_floor`.
     * @return The songs, or an empty set if they could not be fetched.
     */
    suspend fun getSongs(tag: Identifier): Set<WeightedSong>

    /**
     * Get a song by its id.
     * @param songId The song id, e.g. `ap2:game/ap2_game`.
     * @return The song, or null if it is not available.
     */
    suspend fun getSong(songId: Identifier): WeightedSong?
}
