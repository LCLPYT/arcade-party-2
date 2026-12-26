package work.lclpnet.ap2.api.music

import net.minecraft.resources.Identifier
import java.util.*

interface WeightedSong {

    val songId: Identifier

    val allElements: Set<LoadableSong>

    fun getRandomElement(random: Random): LoadableSong
}
