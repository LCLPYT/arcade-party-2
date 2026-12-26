package work.lclpnet.ap2.api.music

import work.lclpnet.notica.api.CheckedSong

data class ConfiguredSong(val checkedSong: CheckedSong, val info: SongInfo)
