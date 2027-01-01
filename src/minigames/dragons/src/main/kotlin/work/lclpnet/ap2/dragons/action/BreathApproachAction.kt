package work.lclpnet.ap2.dragons.action

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.inWholeTicks
import kotlin.math.cos
import kotlin.time.Duration.Companion.seconds

private val BREATH_APPROACH_MAX_DURATION = 20.seconds
/** How much the height above the player may differ from the desired height, when starting to breathe. */
private const val BREATH_HEIGHT_TOLERANCE = 6.0
private const val BREATH_MAX_ANGLE_DEGREES = 10.0
/** If the dragon can't start breathing when it reaches the player, it flies away this far before trying again. */
private const val BREATH_RUN_UP_DISTANCE = 40.0

internal const val BREATH_GROUND_SEARCH_DISTANCE = 24.0

/** Flies towards the target, until the dragon is in position to breathe at them. */
internal abstract class BreathApproachAction(
    protected val context: DragonContext,
    override val target: ServerPlayer,
    /** Desired height above the target. */
    private val height: Double,
    /** Horizontal distance from the target at which the attack starts. */
    private val startDistance: Double,
) : TargetingAction {
    private var remainingTicks = BREATH_APPROACH_MAX_DURATION.inWholeTicks

    /** Whether the dragon is gaining distance from the target, in order to approach them again. */
    private var runningUp = false

    protected abstract fun startBreathing(dragon: EnderDragon): DragonAction

    override fun tick(dragon: EnderDragon): DragonAction? {
        if (--remainingTicks <= 0 || !context.isAttackable(target)) return null
        if (!reachedBreathPosition(dragon)) return this

        context.breath.playSound(dragon)

        return startBreathing(dragon)
    }

    override fun flyTarget(dragon: EnderDragon): Vec3 {
        val targetPos = target.position()
        val towards = if (runningUp) {
            dragon.position().add(dragon.flyDirection().scale(STRAIGHT_FLIGHT_LEAD))
        } else {
            targetPos
        }

        return Vec3(towards.x, targetPos.y + height, towards.z)
    }

    /** @return Whether the dragon can start breathing. If it arrives in a bad position, it begins another run-up. */
    private fun reachedBreathPosition(dragon: EnderDragon): Boolean {
        val offset = target.position().subtract(dragon.head.position())
        val distance = offset.horizontalDistance()

        if (runningUp) {
            runningUp = distance < BREATH_RUN_UP_DISTANCE
            return false
        }

        if (distance > startDistance) return false

        val direction = offset.horizontal().normalize()
        val currentHeight = dragon.y - target.y

        val inPosition = currentHeight in (height - BREATH_HEIGHT_TOLERANCE)..(height + BREATH_HEIGHT_TOLERANCE)
                && dragon.flyDirection().dot(direction) > cos(Math.toRadians(BREATH_MAX_ANGLE_DEGREES))

        runningUp = !inPosition

        return inPosition
    }
}
