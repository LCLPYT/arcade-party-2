package work.lclpnet.ap2.dragons

import net.minecraft.core.Position
import net.minecraft.world.phys.Vec3
import work.lclpnet.gaco.ds.BlockBox
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val MIN_RADIUS = 24.0
private const val MAX_RADIUS = 60.0

/** How far ahead on the circle the dragon aims. */
private const val LEAD_ANGLE = PI / 4

/**
 * The circle on which dragons fly around the island while they are not attacking.
 */
data class DragonOrbit(val centerX: Double, val centerZ: Double, val radius: Double, val altitude: Double) {

    /**
     * @return The next position to steer towards, in order to follow the circle from the given position.
     */
    fun nextTarget(from: Position, clockwise: Boolean, altitudeOffset: Double): Vec3 {
        val lead = if (clockwise) LEAD_ANGLE else -LEAD_ANGLE
        val angle = atan2(from.z() - centerZ, from.x() - centerX) + lead

        return Vec3(
            centerX + cos(angle) * radius,
            altitude + altitudeOffset,
            centerZ + sin(angle) * radius
        )
    }

    companion object {
        /** Circles around the center of the map bounds, at the altitude of the dragon spawn. */
        fun of(mapBounds: BlockBox?, spawn: Position): DragonOrbit {
            if (mapBounds == null) {
                return DragonOrbit(spawn.x(), spawn.z(), MIN_RADIUS, spawn.y())
            }

            val center = mapBounds.center
            val radius = max(mapBounds.width(), mapBounds.length()) / 2.0

            return DragonOrbit(center.x(), center.z(), radius.coerceIn(MIN_RADIUS, MAX_RADIUS), spawn.y())
        }
    }
}
