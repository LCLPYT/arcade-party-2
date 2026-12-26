package work.lclpnet.ap2.impl.music

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import net.fabricmc.fabric.api.networking.v1.PlayerLookup
import net.minecraft.ChatFormatting.*
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.resources.Identifier
import net.minecraft.server.MinecraftServer
import org.slf4j.Logger
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.api.music.ConfiguredSong
import work.lclpnet.ap2.api.music.LoadableSong
import work.lclpnet.ap2.api.music.SongInfo
import work.lclpnet.ap2.api.music.SongManager
import work.lclpnet.ap2.api.music.SongWrapper
import work.lclpnet.ap2.api.music.WeightedSong
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.ap2.impl.util.TranslationUtil.transformText
import work.lclpnet.ap2.impl.util.UriUtil
import work.lclpnet.gaco.ds.IndexedSet
import work.lclpnet.gaco.ds.queue.JsonFileQueuePersistence
import work.lclpnet.gaco.ds.queue.QueuePersistence
import work.lclpnet.gaco.ds.queue.SeamlessQueue
import work.lclpnet.kibu.translate.Translations
import work.lclpnet.kibu.translate.text.FormatWrapper.styled
import work.lclpnet.kibu.translate.text.RootText
import work.lclpnet.kibu.translate.text.TextTranslatable
import work.lclpnet.kibu.translate.text.TranslatedText
import work.lclpnet.notica.api.data.LoopOverride
import work.lclpnet.notica.api.data.SongMeta
import java.util.*
import kotlin.math.floor

class SongHandler(
    private val songManager: SongManager,
    private val translations: Translations,
    private val random: Random,
    private val logger: Logger,
    private val queuePersistence: QueuePersistence<Identifier>,
) {
    private val cache = VoidSongCache
    private val songsById = HashMap<Identifier, WeightedSong>()
    private val priority = ArrayList<WeightedSong>()

    // not bound to the owner, so that the queue is still stored when the game ends right after a song was played
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val songs: Set<WeightedSong>
        field = IndexedSet<WeightedSong>()

    var queue: SeamlessQueue<WeightedSong>? = null
        private set

    val songIds: Set<Identifier>
        get() = songs.flatMapTo(HashSet()) { song -> song.allElements.map { it.id } }

    constructor(handle: MiniGameHandle, random: Random) : this(
        handle.songManager, handle.translations, random, handle.logger,
        JsonFileQueuePersistence.create(
            ApConstants.RUNTIME_CONFIG_ID, handle.gameInfo.identifier("song_queue"),
            Identifier.CODEC, handle.logger
        )
    )

    suspend fun loadSongs(tag: Identifier) = coroutineScope {
        val restored = async(Dispatchers.IO) { queuePersistence.restore() }
        val loaded = songManager.getSongs(tag)

        songs.clear()
        songs.addAll(loaded)

        songsById.clear()
        loaded.associateByTo(songsById) { it.songId }

        val margin = floor(loaded.size * MARGIN_PERCENT).toInt()

        queue = SeamlessQueue(loaded, random, margin, restored.await().map { songsById[it] })
    }

    /**
     * Loads the next song. Songs that fail to load are skipped, up to a maximum number of attempts.
     */
    suspend fun loadNextSong(): ConfiguredSong {
        var attempts = MAX_LOAD_ATTEMPTS

        while (true) {
            val loadable = nextSong().getRandomElement(random)

            try {
                return loadable.load(cache, logger)
            } catch (t: Throwable) {
                if (t is CancellationException) {
                    currentCoroutineContext().ensureActive()
                }

                if (--attempts <= 0) throw t

                logger.error("Failed to load song {}, trying the next one", loadable.id, t)
            }
        }
    }

    @Synchronized
    private fun nextSong(): WeightedSong =
        priority.removeFirstOrNull() ?: checkNotNull(queue) { "Songs are not loaded" }.next()

    fun pushSongHistory(song: ConfiguredSong) {
        val id = song.checkedSong.id
        val weightedSong = songsById[id]

        if (weightedSong == null) {
            logger.error("Cannot push unknown song with id '{}'", id)
            return
        }

        queue?.pushElement(weightedSong)

        persistQueue()
    }

    fun getSongTitle(info: SongInfo, meta: SongMeta): TextTranslatable? {
        val title = createSongTitle(info, meta) ?: return null
        val license = info.license

        if (license.isBlank()) return title

        return TextTranslatable { language ->
            val hint = Component.literal(" ⚖").withStyle(LIGHT_PURPLE).withStyle { style ->
                val uri = UriUtil.findUris(license, 1).lastOrNull()
                val linked = if (uri != null) style.withClickEvent(ClickEvent.OpenUrl(uri)) else style

                linked.withHoverEvent(HoverEvent.ShowText(Component.literal(license).withStyle(GRAY)))
            }

            title.translateTo(language).append(hint)
        }
    }

    private fun createSongTitle(info: SongInfo, songMeta: SongMeta): TranslatedText? {
        val meta = info.meta
        val name = meta.title ?: songMeta.name()

        if (name.isBlank()) return null

        val originalAuthor = meta.originalBy ?: songMeta.originalAuthor()
        val author = meta.author ?: songMeta.author()
        val from = meta.from ?: ""

        val hasAuthor = author.isNotBlank()
        val hasOrigAuthor = originalAuthor.isNotBlank()

        if (from.isNotBlank()) {
            if (hasAuthor && hasOrigAuthor) {
                // Song "X" from "Y" by "Z" (original by "W")
                return translations.translateText(
                    "ap2.music.format.from_by_original",
                    styled(name, YELLOW), styled(from, AQUA), styled(author, AQUA), styled(originalAuthor, DARK_AQUA)
                ).withStyle(GREEN)
            }

            if (!hasAuthor && !hasOrigAuthor) {
                // Song "X" from "Y"
                return translations.translateText(
                    "ap2.music.format.from",
                    styled(name, YELLOW), styled(from, AQUA)
                ).withStyle(GREEN)
            }

            // Song "X" from "Y" by "Z"
            return translations.translateText(
                "ap2.music.format.from_by",
                styled(name, YELLOW), styled(from, AQUA), styled(if (hasAuthor) author else originalAuthor, AQUA)
            ).withStyle(GREEN)
        }

        if (hasAuthor && hasOrigAuthor) {
            // Song "X" by "Y" (original by "Z")
            return translations.translateText(
                "ap2.music.format.by_original",
                styled(name, YELLOW), styled(author, AQUA), styled(originalAuthor, DARK_AQUA)
            ).withStyle(GREEN)
        }

        if (!hasAuthor && !hasOrigAuthor) {
            // Song "X"
            val text = RootText.create().append(Component.literal(name).withStyle(YELLOW))

            return TranslatedText.create({ text }, translations::getLanguage)
        }

        // Song "X" by "Y"
        return translations.translateText(
            "ap2.music.format.by",
            styled(name, YELLOW), styled(if (hasAuthor) author else originalAuthor, AQUA)
        ).withStyle(GREEN)
    }

    fun nowPlayingText(song: ConfiguredSong): TranslatedText? {
        val title = getSongTitle(song.info, song.checkedSong.song.metaData()) ?: return null

        return transformText(
            translations.translateText("ap2.music.now_playing", title),
            { text -> Component.literal("🎵 ").append(text).withStyle(GREEN) },
            translations
        )
    }

    fun play(song: ConfiguredSong, server: MinecraftServer, startTick: Int, sendText: Boolean, noLoop: Boolean): SongWrapper {
        val loop = if (noLoop) LoopOverride.DEFAULT.withEnabled(false) else LoopOverride.DEFAULT
        val songWrapper = MusicHelper.playSong(song, MUSIC_VOLUME, loop, startTick, server)

        if (!sendText) return songWrapper

        nowPlayingText(song)?.sendTo(PlayerLookup.all(server))

        pushSongHistory(song)

        return songWrapper
    }

    /** Finds all variants of a song. */
    fun findSongsById(id: Identifier): List<LoadableSong> =
        songs.flatMap { it.allElements }.filter { it.id == id }

    fun getRandomSongById(id: Identifier): WeightedSong? =
        findSongsById(id).ifEmpty { null }?.let { SimpleWeightedSong(it.toSet(), id) }

    fun getSongByIdAndTime(id: Identifier, startTick: Int): WeightedSong? =
        findSongsById(id).find { it.startTick == startTick }?.let { SimpleWeightedSong(setOf(it), id) }

    @Synchronized
    fun pushPrioritySong(song: WeightedSong) {
        priority.addFirst(song)
    }

    @Synchronized
    fun hasPrioritySongs(): Boolean = priority.isNotEmpty()

    fun persistQueue() {
        val queue = this.queue ?: return

        persistScope.launch {
            queuePersistence.store(queue.transfer().map { it.songId })
        }
    }

    companion object {
        const val MUSIC_VOLUME = 0.75f
        const val MARGIN_PERCENT = 0.35f
        private const val MAX_LOAD_ATTEMPTS = 3
    }
}
