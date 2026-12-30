package work.lclpnet.ap2.dragons.action

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.inWholeTicks
import kotlin.time.Duration.Companion.seconds

private const val DIVE_ASCEND_DEPTH_BELOW_PLAYER = 50.0
private const val DIVE_ASCEND_DEPTH_TOLERANCE = 8.0
private val DIVE_DESCEND_MAX_DURATION = 20.seconds
private const val DIVE_ASCEND_START_HORIZONTAL_DISTANCE = 12.0
/** The dragon aims above the player, so that it flies through them. */
private const val DIVE_ASCEND_HEIGHT_OFFSET = 6.0
private const val DIVE_ASCEND_STOP_HEIGHT_DIFFERENCE = 2.0
/** In blocks per tick. */
private const val DIVE_ASCEND_SPEED = 1.2
/** How quickly the dragon changes from its previous motion to flying upwards, from 0 to 1. */
private const val DIVE_ASCEND_STEERING = 0.2

/**
 * Variation of the dive, which first descends far below the target to then attack them from below.
 * Followed by [AscendStrikeAction].
 */
internal class DescendBelowPlayerAction(
    private val context: DragonContext,
    override val target: ServerPlayer,
) : TargetingAction {
    private var remainingTicks = DIVE_DESCEND_MAX_DURATION.inWholeTicks
    private val clockwise = context.random.nextBoolean()

    override fun tick(dragon: EnderDragon): DragonAction? = when {
        --remainingTicks <= 0 || !context.isAttackable(target) -> null
        canStartAscending(dragon) -> AscendStrikeAction(context, target)
        else -> this
    }

    /** Follows the circle downwards around the map, then flies underneath the target. */
    override fun flyTarget(dragon: EnderDragon): Vec3 {
        val below = target.position().subtract(0.0, DIVE_ASCEND_DEPTH_BELOW_PLAYER, 0.0)

        if (isBelowTarget(dragon)) return below

        val onCircle = context.orbit.nextTarget(dragon.position(), clockwise, 0.0)

        return Vec3(onCircle.x, below.y, onCircle.z)
    }

    private fun isBelowTarget(dragon: EnderDragon): Boolean =
        target.y - dragon.y >= DIVE_ASCEND_DEPTH_BELOW_PLAYER - DIVE_ASCEND_DEPTH_TOLERANCE

    private fun canStartAscending(dragon: EnderDragon): Boolean =
        isBelowTarget(dragon)
                && target.position().subtract(dragon.position()).horizontalDistance() < DIVE_ASCEND_START_HORIZONTAL_DISTANCE
}

internal class AscendStrikeAction(context: DragonContext, target: ServerPlayer) :
    StrikeAction(context, target, DIVE_ASCEND_HEIGHT_OFFSET) {

    override fun hasReachedAim(pos: Vec3): Boolean = aim.y - pos.y <= DIVE_ASCEND_STOP_HEIGHT_DIFFERENCE

    override fun steer(dragon: EnderDragon) = dragon.steerTowards(aim, DIVE_ASCEND_SPEED, DIVE_ASCEND_STEERING)
}
