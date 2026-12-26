package work.lclpnet.ap2.game.pig_race

import work.lclpnet.ap2.game.MiniGameFactory
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.ap2.game.MiniGameInstance
import work.lclpnet.ap2.game.util.loadSchema
import work.lclpnet.ap2.game.util.openRandomMap

class PigRaceFactory : MiniGameFactory {
    override suspend fun createInstance(handle: MiniGameHandle): MiniGameInstance {
        val [level, map] = handle.openRandomMap()

        val schema = handle.loadSchema(level, PigRaceSchema::class.java)

        val nextRoundSong = handle.songManager.getSong(NEXT_ROUND_SONG_ID)

        return PigRaceInstance(handle, level, map, schema, nextRoundSong)
    }
}
