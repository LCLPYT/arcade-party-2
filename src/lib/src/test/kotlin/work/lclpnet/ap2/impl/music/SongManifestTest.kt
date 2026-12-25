package work.lclpnet.ap2.impl.music

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import work.lclpnet.ap2.api.music.SongInfo
import work.lclpnet.notica.api.StereoMode
import java.io.IOException
import java.util.*

class SongManifestTest {

    @Test
    fun parse_full() {
        val manifest = SongManifest.parse("""
            source: "怪物 - YOASABI.nbs"
            title: "怪物（Monster）"
            author: Someone
            original_by: YOASOBI
            from: BEASTARS
            volume: 0.45
            start: 14
            stereo_mode: equal_power
            license: |
              Line 1
              Line 2
        """.trimIndent())

        assertEquals(SongManifest.Source(null, "怪物 - YOASABI.nbs"), manifest.source)
        assertEquals("Line 1\nLine 2", manifest.info.license)
        assertEquals(
            SongInfo.Meta("怪物（Monster）", "Someone", "YOASOBI", "BEASTARS", Optional.of(0.45f), Optional.of(14),
                Optional.of(StereoMode.EQUAL_POWER)),
            manifest.info.meta
        )
    }

    @Test
    fun parse_minimal() {
        val manifest = SongManifest.parse("source: song.nbs")

        assertEquals(SongInfo.EMPTY, manifest.info)
        assertNull(manifest.source.asset)
    }

    @Test
    fun parse_sourceOfOtherAsset() {
        val manifest = SongManifest.parse("source: { asset: ap2/pack/medley, file: Medley.nbs }")

        assertEquals(SongManifest.Source("ap2/pack/medley", "Medley.nbs"), manifest.source)
    }

    @Test
    fun parse_integerVolumeAndNumericTitle() {
        val meta = SongManifest.parse("{ source: a.nbs, volume: 1, title: 1985 }").info.meta

        assertEquals(Optional.of(1f), meta.volume)
        assertEquals("1985", meta.title)
    }

    @ParameterizedTest
    @ValueSource(strings = ["title: No source", "source: { asset: ap2/a }", "source: { file: a.nbs }", "- a", "source: [", ""])
    fun parse_invalid(yaml: String) {
        assertThrows<IOException> { SongManifest.parse(yaml) }
    }
}
