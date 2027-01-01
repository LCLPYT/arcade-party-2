package work.lclpnet.ap2.dragons.action

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.inWholeTicks
import kotlin.time.Duration.Companion.seconds

private const val STATIONARY_BREATH_APPROACH_HEIGHT = 8.0
private const val STATIONARY_BREATH_START_DISTANCE = 18.0
/** Horizontal distance from the player at which the dragon hovers while breathing. */
private const val STATIONARY_BREATH_HOVER_DISTANCE = 18.0
private const val STATIONARY_BREATH_CLIMB_HEIGHT = 14.0
/** In blocks per tick. The client tilts the body by 50 degrees per block, so this makes the dragon almost upright. */
private const val STATIONARY_BREATH_CLIMB_SPEED = 1.9
private const val STATIONARY_BREATH_STEERING = 0.3
private const val STATIONARY_BREATH_STOP_HEIGHT_DIFFERENCE = 2.0
private val STATIONARY_BREATH_CLIMB_MAX_DURATION = 1.seconds
private val STATIONARY_BREATH_DURATION = 2.seconds
private const val STATIONARY_BREATH_CLOUD_RADIUS = 5f

/** Followed by [StationaryBreath]. */
internal class StationaryBreathApproach(context: DragonContext, target: ServerPlayer) :
    BreathApproachAction(context, target, STATIONARY_BREATH_APPROACH_HEIGHT, STATIONARY_BREATH_START_DISTANCE) {

    override fun startBreathing(dragon: EnderDragon): DragonAction {
        val away = dragon.position().subtract(target.position()).horizontal().normalize()
        val hover = target.position().add(away.scale(STATIONARY_BREATH_HOVER_DISTANCE))

        return StationaryBreath(
            context,
            target,
            Vec3(hover.x, dragon.y + STATIONARY_BREATH_CLIMB_HEIGHT, hover.z)
        )
    }
}

/** Rears up by climbing steeply, then hovers while breathing at the target. */
internal class StationaryBreath(
    private val context: DragonContext,
    override val target: ServerPlayer,
    private val hover: Vec3,
) : TargetingAction {
    private var ticks = 0

    /** Where the breath lands, or null while still climbing. */
    private var impact: Vec3? = null

    /** Makes the dragon curl its neck and look down while breathing. */
    override val sitting: Boolean get() = impact != null

    override val launched: Boolean get() = impact != null

    override fun tick(dragon: EnderDragon): DragonAction? {
        ticks++

        val continues = impact?.let { breathe(dragon, it) } ?: climb(dragon)

        return if (continues) this else null
    }

    override fun flyTarget(dragon: EnderDragon): Vec3 {
        // only determines where the dragon looks, as it is steered manually
        val lookAt = impact ?: target.position()

        return Vec3(lookAt.x, hover.y, lookAt.z)
    }

    override fun steer(dragon: EnderDragon) =
        dragon.steerTowards(hover, STATIONARY_BREATH_CLIMB_SPEED, STATIONARY_BREATH_STEERING)

    /** @return Whether the dragon should continue breathing. */
    private fun breathe(dragon: EnderDragon, impact: Vec3): Boolean {
        context.breath.spray(dragon, impact, STATIONARY_BREATH_CLOUD_RADIUS)

        return ticks < STATIONARY_BREATH_DURATION.inWholeTicks
    }

    /** @return Whether the dragon should continue climbing, or start breathing. */
    private fun climb(dragon: EnderDragon): Boolean {
        if (!context.isAttackable(target)) return false

        val climbed = hover.y - dragon.y <= STATIONARY_BREATH_STOP_HEIGHT_DIFFERENCE
                || ticks >= STATIONARY_BREATH_CLIMB_MAX_DURATION.inWholeTicks

        if (climbed) startBreathing(dragon)

        return true
    }

    private fun startBreathing(dragon: EnderDragon) {
        val feet = target.position()
        val ground = context.findGround(feet.add(0.0, 0.5, 0.0), feet.y - BREATH_GROUND_SEARCH_DISTANCE, target)

        impact = ground ?: feet
        ticks = 0

        ground?.let { context.breath.scheduleCloud(dragon, it, STATIONARY_BREATH_CLOUD_RADIUS) }
    }
}
