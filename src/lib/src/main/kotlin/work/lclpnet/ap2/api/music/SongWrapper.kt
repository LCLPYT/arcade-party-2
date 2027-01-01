package work.lclpnet.ap2.api.music

interface SongWrapper {

    fun stop()

    fun whenDone(action: () -> Unit)
}
