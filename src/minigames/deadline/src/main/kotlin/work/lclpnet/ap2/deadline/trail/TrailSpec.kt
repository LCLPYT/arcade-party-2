package work.lclpnet.ap2.deadline.trail

import work.lclpnet.ap2.impl.map.optInt
import work.lclpnet.ap2.impl.map.optMap
import work.lclpnet.game.map.GameMap

/**
 * Pacing of a rider's [LightTrail].
 *
 * @property initialSegments How many segments a trail keeps before its tail starts to disappear.
 * @property maxSegments The segment limit stops growing once it reaches this.
 * @property growthInterval How many ticks it takes for the segment limit to grow by one.
 */
data class TrailSpec(
    val initialSegments: Int = 100,
    val maxSegments: Int = 500,
    val growthInterval: Int = 9,
) {
    companion object {
        /**
         * Reads the optional "trail" object from the map properties.
         * Every entry is optional and falls back to the [TrailSpec] defaults.
         */
        fun fromMap(map: GameMap): TrailSpec {
            val props = map.properties.optMap("trail") ?: return TrailSpec()
            val defaults = TrailSpec()

            return TrailSpec(
                initialSegments = props.optInt("initial-segments", defaults.initialSegments),
                maxSegments = props.optInt("max-segments", defaults.maxSegments),
                growthInterval = props.optInt("growth-interval", defaults.growthInterval).coerceAtLeast(1),
            )
        }
    }
}
