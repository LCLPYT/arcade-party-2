package work.lclpnet.ap2.impl.music

import net.minecraft.resources.Identifier
import work.lclpnet.ap2.api.music.LoadableSong
import work.lclpnet.ap2.api.music.WeightedSong
import work.lclpnet.gaco.ds.WeightedList
import java.util.*

class SimpleWeightedSong(
    override val allElements: Set<LoadableSong>,
    override val songId: Identifier,
) : WeightedSong {

    private val weightedSongs = WeightedList<LoadableSong>()

    init {
        require(allElements.isNotEmpty()) { "Songs cannot be empty" }

        for (song in allElements) {
            weightedSongs.add(song, song.weight)
        }
    }

    override fun getRandomElement(random: Random): LoadableSong = weightedSongs.getRandomElement(random)!!
}
