package work.lclpnet.ap2.impl.music

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import net.fabricmc.fabric.api.networking.v1.PlayerLookup
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import org.slf4j.Logger
import work.lclpnet.ap2.api.music.ConfiguredSong
import work.lclpnet.ap2.api.music.SongCache
import work.lclpnet.ap2.api.music.SongWrapper
import work.lclpnet.ap2.api.music.WeightedSong
import work.lclpnet.notica.Notica
import work.lclpnet.notica.api.ChannelMode
import work.lclpnet.notica.api.PlaybackOptions
import work.lclpnet.notica.api.PlaybackVariant
import work.lclpnet.notica.api.StereoMode
import work.lclpnet.notica.api.data.LoopOverride
import java.util.*

object MusicHelper {

    private val random = Random()

    /**
     * Loads a random variant of a song and plays it.
     * @return The playing song, or null if it could not be loaded.
     */
    suspend fun playSong(
        song: WeightedSong,
        volume: Float,
        players: Collection<ServerPlayer>,
        server: MinecraftServer,
        cache: SongCache,
        logger: Logger,
        random: Random = this.random,
    ): SongWrapper? {
        val loadable = song.getRandomElement(random)

        return try {
            val config = loadable.load(cache, logger)

            playSong(config, volume, LoopOverride.DEFAULT, config.info.meta.startTick ?: 0, players, server)
        } catch (t: Throwable) {
            if (t is CancellationException) {
                currentCoroutineContext().ensureActive()
            }

            logger.error("Failed to load song {}", loadable.id, t)
            null
        }
    }

    fun playSong(
        song: ConfiguredSong,
        volume: Float,
        loop: LoopOverride,
        startTick: Int,
        server: MinecraftServer,
    ): SongWrapper = playSong(song, volume, loop, startTick, PlayerLookup.all(server), server)

    private fun playSong(
        song: ConfiguredSong,
        volume: Float,
        loop: LoopOverride,
        startTick: Int,
        players: Collection<ServerPlayer>,
        server: MinecraftServer,
    ): SongWrapper {
        val meta = song.info.meta

        val playbackOptions = PlaybackOptions(
            (meta.volume ?: 1f) * volume,
            PlaybackVariant.STREAMED,
            meta.stereoMode ?: StereoMode.SPATIAL,
            loop,
            ChannelMode.STEREO
        )

        val handle = Notica.getInstance(server).playSong(song.checkedSong, playbackOptions, startTick, players)

        return object : SongWrapper {

            override fun stop() {
                handle.stop()
            }

            override fun whenDone(action: () -> Unit) {
                handle.onDestroy { action() }
            }
        }
    }
}
