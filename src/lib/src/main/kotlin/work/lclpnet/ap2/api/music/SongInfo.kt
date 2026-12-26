package work.lclpnet.ap2.api.music

import work.lclpnet.notica.api.StereoMode

data class SongInfo(val license: String, val meta: Meta) {

    data class Meta(
        val title: String? = null,
        val author: String? = null,
        val originalBy: String? = null,
        val from: String? = null,
        val volume: Float? = null,
        val startTick: Int? = null,
        val stereoMode: StereoMode? = null,
    ) {
        /**
         * Fills every property that is not set with the value of the [parent].
         */
        fun withParent(parent: Meta) = Meta(
            title ?: parent.title,
            author ?: parent.author,
            originalBy ?: parent.originalBy,
            from ?: parent.from,
            volume ?: parent.volume,
            startTick ?: parent.startTick,
            stereoMode ?: parent.stereoMode,
        )

        companion object {
            val DEFAULT = Meta()
        }
    }

    companion object {
        val EMPTY = SongInfo("", Meta.DEFAULT)
    }
}
