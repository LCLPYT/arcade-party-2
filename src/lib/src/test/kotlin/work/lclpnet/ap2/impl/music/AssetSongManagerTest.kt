package work.lclpnet.ap2.impl.music

import net.minecraft.resources.Identifier
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.slf4j.LoggerFactory
import work.lclpnet.ap2.api.music.ConfiguredSong
import work.lclpnet.ap2.api.music.LoadableSong
import work.lclpnet.ap2.api.music.SongCache
import work.lclpnet.ap2.api.music.WeightedSong
import work.lclpnet.gaco.asset.AssetService
import work.lclpnet.gaco.asset.AssetServiceFactory
import work.lclpnet.gaco.asset.config.AssetRepoConfigParser
import work.lclpnet.gaco.asset.config.ConfigLoadResult
import work.lclpnet.gaco.ds.queue.QueuePersistence
import work.lclpnet.gaco.ds.queue.QueueTransfer
import work.lclpnet.kibu.translate.Translations
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Path
import java.util.*
import java.util.concurrent.CompletionException
import kotlin.io.path.createDirectories
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText
import org.mockito.Mockito.mock

class AssetSongManagerTest {

    private val logger = LoggerFactory.getLogger(AssetSongManagerTest::class.java)
    private val tag = Identifier.parse("ap2:dance_floor")

    @TempDir
    lateinit var dir: Path

    private lateinit var service: AssetService
    private lateinit var manager: AssetSongManager

    @BeforeEach
    fun setUp() {
        val yaml = "version: 1\nrepositories:\n  - { id: first, uri: first }\n  - { id: second, uri: second }"
        val config = (AssetRepoConfigParser(logger).load(yaml) as ConfigLoadResult.Success).config

        service = AssetServiceFactory(logger, null, dir).create(config)
        manager = AssetSongManager(service, logger)
    }

    @AfterEach
    fun tearDown() {
        manager.close()
        service.close()
    }

    @Test
    fun getSongs_mergesRepositories() {
        listing("first", "- asset: ap2/pack/a\n- asset: ap2/pack/shared\n  properties: { variants: [{ start: 1 }] }")
        listing("second", "- asset: ap2/pack/shared\n- asset: ap2/pack/b")

        val songs = getSongs()

        assertEquals(setOf("ap2:pack/a", "ap2:pack/shared", "ap2:pack/b"), songs.keys)
        assertEquals(1, songs.getValue("ap2:pack/shared").single().startTick)
    }

    @Test
    fun getSongs_unknownTag_empty() {
        assertEquals(emptyMap<String, Any>(), getSongs())
    }

    @Test
    fun getSongs_invalidIdentifier_skipped() {
        listing("first", "- asset: ap2/pack/怪物\n- asset: ap2/pack/a")

        assertEquals(setOf("ap2:pack/a"), getSongs().keys)
    }

    @Test
    fun load_variantOverridesManifest() {
        song("first", "a", "source: 怪物.nbs\ntitle: Title\nlicense: MIT\nvolume: 0.5\nstart: 14", "怪物.nbs")
        listing("first", "- asset: ap2/pack/a\n  properties:\n    variants:\n      - { start: 0, volume: 0.7, weight: 2 }\n      - {}")

        val [first, second] = getSongs().getValue("ap2:pack/a")

        assertEquals(2f, first.weight)
        assertEquals(1f, second.weight)

        val override = load(first).info
        assertEquals("MIT", override.license)
        assertEquals("Title", override.meta.title)
        assertEquals(Optional.of(0.7f), override.meta.volume)
        assertEquals(Optional.of(0), override.meta.startTick)

        val default = load(second).info
        assertEquals(Optional.of(0.5f), default.meta.volume)
        assertEquals(Optional.of(14), default.meta.startTick)
    }

    @Test
    fun load_sharedSource_keepsOwnIdWithSharedCache() {
        song("first", "medley", "source: Medley.nbs\ntitle: Medley", "Medley.nbs")
        song("second", "section", "source: { asset: ap2/pack/medley, file: Medley.nbs }\ntitle: Section")

        val cache = MapSongCache()
        val medley = load(getSong("medley")!!.allElements.single(), cache)
        val section = load(getSong("section")!!.allElements.single(), cache)

        assertEquals("ap2:pack/medley", medley.checkedSong.id.toString())
        assertEquals("ap2:pack/section", section.checkedSong.id.toString())
        assertEquals("Section", section.info.meta.title)
        assertNotNull(cache.getCachedSong(section.checkedSong.id))
    }

    @Test
    fun getSong_missing_empty() {
        assertNull(getSong("missing"))
    }

    @Test
    fun getSong_usesDefaultStart() {
        song("first", "a", "source: a.nbs\nstart: 5", "a.nbs")

        assertEquals(5, getSong("a")!!.allElements.single().startTick)
    }

    @Test
    fun songHandler_skipsBrokenSong() {
        song("first", "good", "source: a.nbs", "a.nbs")
        listing("first", "- asset: ap2/pack/good\n- asset: ap2/pack/missing")

        val handler = songHandler()

        repeat(4) {
            assertEquals("ap2:pack/good", handler.loadNextSong().join().checkedSong.id.toString())
        }
    }

    @Test
    fun songHandler_onlyBrokenSongs_fails() {
        listing("first", "- asset: ap2/pack/missing")

        assertThrows<CompletionException> { songHandler().loadNextSong().join() }
    }

    private fun songHandler(): SongHandler {
        val persistence = object : QueuePersistence<Identifier> {
            override fun restore(): QueueTransfer<Identifier> = QueueTransfer.empty()
            override fun store(transfer: QueueTransfer<Identifier>) {}
        }

        return SongHandler(manager, mock(Translations::class.java), Random(0), logger, persistence)
            .also { it.loadSongs(tag).join() }
    }

    private fun getSongs(): Map<String, List<LoadableSong>> = manager.getSongs(tag).join()
        .associate { it.songId.toString() to it.allElements.toList() }

    private fun getSong(name: String): WeightedSong? =
        manager.getSong(Identifier.parse("ap2:pack/$name")).join().orElse(null)

    private fun load(song: LoadableSong, cache: SongCache = VoidSongCache.INSTANCE): ConfiguredSong =
        song.load(cache, logger).join()

    private fun listing(repo: String, items: String) {
        asset(repo, "ap2/dance_floor").resolve("index.yml").writeText("items:\n" + items.prependIndent("  "))
    }

    private fun song(repo: String, name: String, manifest: String, file: String? = null) {
        val version = asset(repo, "ap2/pack/$name")

        version.resolve("song.yml").writeText(manifest)
        file?.let { version.resolve(it).writeBytes(emptySong()) }
    }

    private fun asset(repo: String, path: String): Path {
        val asset = dir.resolve(repo).resolve(path)

        return asset.resolve("@1").createDirectories().also {
            asset.resolve("asset.yml").writeText("versions:\n  - id: 1")
        }
    }

    /** A song without notes in the classic NBS format. */
    private fun emptySong(): ByteArray = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(1)  // duration
        .putShort(0)  // layer count
        .put(ByteArray(4 * Int.SIZE_BYTES))  // name, author, original author, description
        .putShort(1000)  // tempo
        .array()  // everything else is zero
}
