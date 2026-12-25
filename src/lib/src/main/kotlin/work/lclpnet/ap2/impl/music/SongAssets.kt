package work.lclpnet.ap2.impl.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.lclpnet.gaco.asset.AssetDescriptor
import work.lclpnet.gaco.asset.AssetFetchResult
import work.lclpnet.gaco.asset.AssetService
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

class SongAssets(private val assetService: AssetService) {

    private val songs = ConcurrentHashMap<String, Song>()

    @Throws(IOException::class)
    suspend fun fetchSong(assetId: String): Song {
        songs[assetId]?.let { return it }

        val res = assetService.get(assetId, "song.yml").successOrThrow("song.yml of $assetId")

        val manifest = withContext(Dispatchers.IO) {
            val yaml = res.data.use { it.readBytes().decodeToString() }

            try {
                SongManifest.parse(yaml)
            } catch (e: IOException) {
                throw IOException("Failed to parse song.yml of $assetId", e)
            }
        }

        return Song(res.asset, manifest).also { songs[assetId] = it }
    }

    /**
     * Opens the .nbs file of a song.
     * The caller must close the stream.
     */
    @Throws(IOException::class)
    suspend fun openSource(song: Song): InputStream {
        val source = song.manifest.source

        val res = if (source.asset == null) {
            // use the descriptor, so that the file is from the same version as the manifest
            assetService.get(song.asset, source.file)
        } else {
            assetService.get(source.asset, source.file)
        }

        return res.successOrThrow("${source.file} of ${source.asset ?: song.asset}").data
    }

    private fun AssetFetchResult.successOrThrow(subject: String): AssetFetchResult.Success =
        this as? AssetFetchResult.Success ?: throw IOException("Failed to fetch $subject: $this")

    data class Song(val asset: AssetDescriptor, val manifest: SongManifest)
}
