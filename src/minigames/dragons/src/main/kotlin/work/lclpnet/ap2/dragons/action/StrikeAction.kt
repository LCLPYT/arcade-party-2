package work.lclpnet.ap2.dragons.action

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.inWholeTicks
import kotlin.time.Duration.Companion.seconds

/** Distance at which the dragon stops tracking the player and dives at their last position, so they can dodge. */
private const val DIVE_COMMIT_DISTANCE = 24.0
/** Prevents the dragon from circling around the locked position if it can't turn quickly enough to reach it. */
private val DIVE_COMMIT_MAX_DURATION = 2.seconds

/** Flies at the target, but stops tracking them when close, so that they can dodge. */
internal abstract class StrikeAction(
    private val context: DragonContext,
    override val target: ServerPlayer,
    private val heightOffset: Double,
) : TargetingAction {
    private var remainingTicks = MAX_ATTACK_DURATION.inWholeTicks
    private var lockedAim: Vec3? = null

    override val launched: Boolean get() = lockedAim != null

    protected val aim: Vec3 get() = lockedAim ?: target.position().add(0.0, heightOffset, 0.0)

    protected abstract fun hasReachedAim(pos: Vec3): Boolean

    override fun tick(dragon: EnderDragon): DragonAction? {
        val pos = dragon.position()

        commitIfClose(pos)

        val done = --remainingTicks <= 0
                || !context.isAttackable(target)
                || hasReachedAim(pos)

        return if (done) null else this
    }

    override fun flyTarget(dragon: EnderDragon): Vec3 = aim

    private fun commitIfClose(pos: Vec3) {
        if (lockedAim != null || !pos.closerThan(target.position(), DIVE_COMMIT_DISTANCE)) return

        lockedAim = aim
        remainingTicks = minOf(remainingTicks, DIVE_COMMIT_MAX_DURATION.inWholeTicks)
    }
}
