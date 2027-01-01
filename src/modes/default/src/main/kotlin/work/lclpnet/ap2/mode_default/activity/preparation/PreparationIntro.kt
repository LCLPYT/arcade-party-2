package work.lclpnet.ap2.mode_default.activity.preparation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.fabricmc.fabric.api.networking.v1.PlayerLookup
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
import net.minecraft.server.MinecraftServer
import work.lclpnet.ap2.api.music.SongWrapper
import work.lclpnet.ap2.ext.inWholeTicks
import work.lclpnet.ap2.ext.ticks
import work.lclpnet.ap2.game.util.PlayerUtil
import work.lclpnet.ap2.impl.util.ColorUtil
import work.lclpnet.ap2.impl.util.Fireworks
import work.lclpnet.kibu.scheduler.api.Scheduler
import work.lclpnet.kibu.scheduler.api.TaskHandle
import work.lclpnet.kibu.title.Title
import work.lclpnet.kibu.translate.Translations
import kotlin.time.Duration.Companion.seconds

private val SHOW_DURATION = 10.seconds
private val COLOR_CYCLE_DURATION = 3.seconds
private val FIREWORKS_MIN_DELAY = 3.ticks
private val FIREWORKS_MAX_DELAY = 8.ticks

/** Delay until the title is shown, in sync with the intro song. */
private const val SONG_LEAD_TICKS = 47L

/**
 * @param playSong Starts the intro song. Returns null if there is no song.
 * @param onFinished Called at most once on the server thread. Never called after [cancel].
 */
class PreparationIntro(
    private val server: MinecraftServer,
    private val scheduler: Scheduler,
    private val scope: CoroutineScope,
    private val translations: Translations,
    private val fireworks: Fireworks,
    private val playSong: suspend () -> SongWrapper?,
    private val onFinished: () -> Unit,
) {
    private val tasks = mutableListOf<TaskHandle>()
    private var song: SongWrapper? = null

    var isOver = false
        private set

    private val players get() = PlayerLookup.all(server)

    fun start() {
        val delay = PlayerUtil.getLoadingDelay(players.count()) - 3.seconds

        tasks += scheduler.timeout(delay.inWholeTicks) { ->
            scope.launch {
                begin(playSong())
            }
        }
    }

    fun finish() {
        if (!end()) return

        for (player in players) {
            Title.get(player).title(Component.empty(), Component.empty())
        }

        onFinished()
    }

    fun cancel() {
        end()
    }

    private fun end(): Boolean {
        if (isOver) return false

        isOver = true

        tasks.forEach(TaskHandle::cancel)
        song?.stop()

        return true
    }

    private fun begin(song: SongWrapper?) {
        if (isOver) {
            song?.stop()
            return
        }

        this.song = song

        translations.translateText("ap2.intro.welcome").withColor(TextColor.GRAY).sendTo(players)

        if (song == null) {
            startShow().whenComplete { finish() }
            return
        }

        song.whenDone {
            server.execute {
                finish()
            }
        }

        tasks += scheduler.timeout(SONG_LEAD_TICKS) { ->
            startShow()
        }
    }

    private fun startShow(): TaskHandle {
        val fireworksHandle = fireworks.startFireworks(
            scheduler,
            duration = SHOW_DURATION,
            minDelay = FIREWORKS_MIN_DELAY,
            maxDelay = FIREWORKS_MAX_DELAY,
        )

        val title = translations.translateText("game.ap2.title")
        var time = 0

        val titleTask = scheduler.interval(1) { task ->
            val t = time++

            val hue = time / COLOR_CYCLE_DURATION.inWholeTicks.toFloat() * 360
            val color = ColorUtil.hsvToRgb(hue, 1f, 1f)

            title.withColor(color).acceptEach(players) { player, text ->
                Title.get(player).title(text, Component.empty(), 0, 20, 10)
            }

            if (t >= SHOW_DURATION.inWholeTicks) {
                task.cancel()
            }
        }.whenComplete {
            fireworksHandle.stop()
        }

        tasks += titleTask

        return titleTask
    }
}
