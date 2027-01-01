package work.lclpnet.ap2.dragons.action

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.inWholeTicks
import kotlin.time.Duration.Companion.seconds

private const val BREATH_LINE_HEIGHT = 12.0
/** Distance from the player at which the line of breath starts. It continues equally far behind them. */
private const val BREATH_LINE_START_DISTANCE = 15.0
private const val BREATH_LINE_LENGTH = 2 * BREATH_LINE_START_DISTANCE
private const val BREATH_LINE_CLOUD_SPACING = 5.0
private const val BREATH_LINE_CLOUD_RADIUS = 3.5f
private val BREATH_LINE_MAX_DURATION = 3.seconds

/** Followed by [BreathLineAction]. */
internal class BreathLineApproachAction(context: DragonContext, target: ServerPlayer) :
    BreathApproachAction(context, target, BREATH_LINE_HEIGHT, BREATH_LINE_START_DISTANCE) {

    override fun startBreathing(dragon: EnderDragon): DragonAction {
        val start = dragon.head.position()

        return BreathLineAction(
            context = context,
            target = target,
            start = start,
            direction = target.position().subtract(start).horizontal().normalize(),
            targetY = target.y,
        )
    }
}

/** Flies over the target in a straight line, while breathing on the ground below. */
internal class BreathLineAction(
    private val context: DragonContext,
    override val target: ServerPlayer,
    private val start: Vec3,
    private val direction: Vec3,
    private val targetY: Double,
) : TargetingAction {
    private var ticks = 0
    private var nextCloudDistance = 0.0

    override val launched: Boolean get() = true

    override fun tick(dragon: EnderDragon): DragonAction? {
        val breath = context.breath
        val head = dragon.head.position()
        val travelled = head.subtract(start).dot(direction)

        val ground = context.findGround(head, targetY - BREATH_GROUND_SEARCH_DISTANCE, dragon)
        breath.spray(dragon, ground ?: Vec3(head.x, targetY, head.z), BREATH_LINE_CLOUD_RADIUS)

        if (travelled >= nextCloudDistance) {
            nextCloudDistance += BREATH_LINE_CLOUD_SPACING
            ground?.let { breath.scheduleCloud(dragon, it, BREATH_LINE_CLOUD_RADIUS) }
        }

        val breathing = travelled < BREATH_LINE_LENGTH && ++ticks < BREATH_LINE_MAX_DURATION.inWholeTicks

        return if (breathing) this else null
    }

    override fun flyTarget(dragon: EnderDragon): Vec3 {
        val end = start.add(direction.scale(BREATH_LINE_LENGTH + STRAIGHT_FLIGHT_LEAD))

        return Vec3(end.x, targetY + BREATH_LINE_HEIGHT, end.z)
    }
}
