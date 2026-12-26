package work.lclpnet.ap2.api.music

import net.minecraft.resources.Identifier
import org.slf4j.Logger
import java.io.IOException

interface LoadableSong {

    val id: Identifier

    val weight: Float

    /**
     * The tick at which the song starts, as far as it is known without loading the song.
     */
    val startTick: Int

    /**
     * Loads the song.
     * @throws IOException If the song could not be loaded.
     */
    @Throws(IOException::class)
    suspend fun load(cache: SongCache, logger: Logger): ConfiguredSong
}
