package work.lclpnet.ap2.dragons.action

import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import kotlin.math.cos
import kotlin.math.sin

/** How far ahead the dragon aims when flying in a straight line. */
internal const val STRAIGHT_FLIGHT_LEAD = 40.0

/** The horizontal direction in which the dragon is flying. */
internal fun EnderDragon.flyDirection(): Vec3 {
    val yaw = Math.toRadians(yRot.toDouble())

    return Vec3(sin(yaw), 0.0, -cos(yaw))
}

/**
 * Vanilla dragons always fly forward and can only climb in a spiral.
 * To fly straight up or hover, the motion has to be directed at the target manually.
 */
internal fun EnderDragon.steerTowards(aim: Vec3, speed: Double, steering: Double) {
    val offset = aim.subtract(position())
    val motion = offset.scale(speed / maxOf(offset.length(), speed))

    deltaMovement = deltaMovement.lerp(motion, steering)
}
