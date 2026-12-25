package work.lclpnet.ap2.impl.music

import com.charleskorn.kaml.Yaml
import work.lclpnet.ap2.api.music.SongInfo
import work.lclpnet.gaco.asset.internal.format.toKotlin
import work.lclpnet.notica.api.StereoMode
import java.io.IOException
import java.util.*

/**
 * Content of the `song.yml` of a song asset.
 */
data class SongManifest(val source: Source, val info: SongInfo) {

    /**
     * Where the .nbs file of the song is located.
     * @param asset The song asset containing the file, or null if it is the asset of the manifest itself.
     * @param file The file name within the asset.
     */
    data class Source(val asset: String?, val file: String)

    companion object {
        @Throws(IOException::class)
        fun parse(yaml: String): SongManifest {
            val content = try {
                Yaml.default.parseToYamlNode(yaml).toKotlin()
            } catch (e: Exception) {
                throw IOException("Invalid yaml", e)
            }

            val props = content as? Map<*, *> ?: throw IOException("Expected a map")

            val source = when (val source = props["source"]) {
                is String -> Source(null, source)
                is Map<*, *> -> Source(requireString(source, "asset"), requireString(source, "file"))
                else -> throw IOException("Property 'source' is missing or invalid")
            }

            val license = props["license"]?.toString()?.trim() ?: ""

            return SongManifest(source, SongInfo(license, parseSongMeta(props)))
        }

        private fun requireString(map: Map<*, *>, key: String): String =
            map[key] as? String ?: throw IOException("Property 'source.$key' is missing or invalid")
    }
}

/**
 * Reads the song metadata that can be defined in `song.yml` and be overridden by the variants of a song listing.
 */
internal fun parseSongMeta(props: Map<*, *>) = SongInfo.Meta(
    props["title"]?.toString(),
    props["author"]?.toString(),
    props["original_by"]?.toString(),
    props["from"]?.toString(),
    Optional.ofNullable((props["volume"] as? Number)?.toFloat()),
    Optional.ofNullable((props["start"] as? Number)?.toInt()),
    Optional.ofNullable(props["stereo_mode"]?.toString()?.let(::parseStereoMode)),
)

private fun parseStereoMode(name: String): StereoMode =
    StereoMode.entries.find { it.name.equals(name, ignoreCase = true) } ?: StereoMode.SPATIAL
