package work.lclpnet.ap2.mode_default.activity.preparation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import net.minecraft.SharedConstants
import net.minecraft.server.Bootstrap
import net.minecraft.server.MinecraftServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.mockito.Mockito.RETURNS_DEEP_STUBS
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.slf4j.LoggerFactory
import work.lclpnet.ap2.api.music.SongWrapper
import work.lclpnet.ap2.impl.util.Fireworks
import work.lclpnet.kibu.scheduler.api.Scheduler
import work.lclpnet.kibu.translate.Translations

/** Ticks after which the intro has begun, but the title is not yet shown. */
private const val BEGUN = 60

/** Ticks after which the title animation is over. */
private const val SHOW_OVER = 400

internal class PreparationIntroTest {

    private val serverTasks = ArrayDeque<Runnable>()
    private val scheduler = Scheduler(LoggerFactory.getLogger("test"))
    private val song = FakeSong()
    private var finished = 0

    @Test
    fun songEnds_finishesOnceOnServerThread() {
        intro { song }.start()
        tick(SHOW_OVER)

        song.stop()
        assertEquals(0, finished, "must not continue on the thread of the song")

        runServerTasks()
        assertEquals(1, finished)
    }

    @Test
    fun songEndsBeforeTitle_finishes() {
        intro { song }.start()
        tick(BEGUN)

        song.stop()
        runServerTasks()
        tick(SHOW_OVER)

        assertEquals(1, finished)
    }

    @Test
    fun noSong_finishesAfterTitle() {
        intro { null }.start()

        tick(BEGUN)
        assertEquals(0, finished)

        tick(SHOW_OVER)
        assertEquals(1, finished)
    }

    @Test
    fun cancel_stopsSongWithoutFinishing() {
        val intro = intro { song }
        intro.start()
        tick(BEGUN)

        intro.cancel()
        runServerTasks()
        tick(SHOW_OVER)

        assertTrue(song.stopped)
        assertEquals(0, finished)
    }

    @Test
    fun cancel_afterSongEnded_doesNotFinish() {
        val intro = intro { song }
        intro.start()
        tick(BEGUN)

        song.stop()
        intro.cancel()
        runServerTasks()

        assertEquals(0, finished)
    }

    @Test
    fun finish_duringSong_finishesOnce() {
        val intro = intro { song }
        intro.start()
        tick(SHOW_OVER)

        intro.finish()
        runServerTasks()

        assertTrue(song.stopped)
        assertEquals(1, finished)
    }

    @Test
    fun finish_beforeBegin_neverPlaysSong() {
        var played = false
        val intro = intro { played = true; song }
        intro.start()

        intro.finish()
        tick(SHOW_OVER)

        assertEquals(1, finished)
        assertEquals(false, played)
    }

    @Test
    fun finish_whileSongIsLoading_stopsLoadedSong() {
        val loading = CompletableDeferred<SongWrapper>()
        val intro = intro { loading.await() }
        intro.start()
        tick(BEGUN)

        intro.finish()
        loading.complete(song)
        runServerTasks()

        assertTrue(song.stopped)
        assertEquals(1, finished)
    }

    private fun intro(playSong: suspend () -> SongWrapper?): PreparationIntro {
        val server = mock(MinecraftServer::class.java, RETURNS_DEEP_STUBS)

        doAnswer { serverTasks.add(it.getArgument(0)); null }
            .`when`(server).execute(org.mockito.ArgumentMatchers.any())

        return PreparationIntro(
            server = server,
            scheduler = scheduler,
            scope = CoroutineScope(Dispatchers.Unconfined),
            translations = mock(Translations::class.java, RETURNS_DEEP_STUBS),
            fireworks = mock(Fireworks::class.java, RETURNS_DEEP_STUBS),
            playSong = playSong,
            onFinished = { finished++ },
        )
    }

    private fun tick(ticks: Int) = repeat(ticks) { scheduler.tick() }

    private fun runServerTasks() {
        while (serverTasks.isNotEmpty()) {
            serverTasks.removeFirst().run()
        }
    }

    /** Like the real songs, stopping also invokes the completion callbacks synchronously. */
    private class FakeSong : SongWrapper {
        private val actions = mutableListOf<() -> Unit>()
        var stopped = false
            private set

        override fun stop() {
            if (stopped) return

            stopped = true
            actions.forEach { it() }
        }

        override fun whenDone(action: () -> Unit) {
            actions.add(action)
        }
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun setup() {
            SharedConstants.tryDetectVersion()
            Bootstrap.bootStrap()
        }
    }
}
