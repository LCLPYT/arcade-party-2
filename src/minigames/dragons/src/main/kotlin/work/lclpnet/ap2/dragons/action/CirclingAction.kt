package work.lclpnet.ap2.dragons.action

import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.inWholeTicks
import kotlin.time.Duration.Companion.seconds

private val MIN_CIRCLE_DURATION = 5.seconds
private val MAX_CIRCLE_DURATION = 10.seconds
private const val CIRCLING_MAX_ALTITUDE_OFFSET = 8.0

/** Flies around the map for a random time, before choosing the next action. */
internal class CirclingAction(
    private val context: DragonContext,
    private val chooseNext: () -> DragonAction?,
) : DragonAction {
    private var remainingTicks = context.random.nextLong(
        MIN_CIRCLE_DURATION.inWholeTicks,
        MAX_CIRCLE_DURATION.inWholeTicks + 1
    )
    private val clockwise = context.random.nextBoolean()
    private val altitudeOffset =
        2 * context.random.nextDouble() * CIRCLING_MAX_ALTITUDE_OFFSET - CIRCLING_MAX_ALTITUDE_OFFSET

    override fun tick(dragon: EnderDragon): DragonAction? =
        if (--remainingTicks > 0) this else chooseNext()

    override fun flyTarget(dragon: EnderDragon): Vec3 =
        context.orbit.nextTarget(dragon.position(), clockwise, altitudeOffset)
}
