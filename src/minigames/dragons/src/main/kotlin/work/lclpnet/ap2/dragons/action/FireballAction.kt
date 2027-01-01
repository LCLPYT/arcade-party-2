package work.lclpnet.ap2.dragons.action

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball
import net.minecraft.world.level.block.LevelEvent
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.inWholeTicks
import kotlin.math.cos

private const val FIREBALL_OVER_PLAYER_HEIGHT = 12.0
private const val FIREBALL_MAX_DISTANCE = 64.0
/** How many ticks the dragon has to see the player before it can shoot. */
private const val FIREBALL_CHARGE_TICKS = 5
private const val FIREBALL_MAX_ANGLE_DEGREES = 10.0

/** Flies towards the target, until a fireball can be shot at them. */
internal class FireballAction(
    private val context: DragonContext,
    override val target: ServerPlayer,
) : TargetingAction {
    private var remainingTicks = MAX_ATTACK_DURATION.inWholeTicks
    private var charge = 0

    override var launched = false
        private set

    override fun tick(dragon: EnderDragon): DragonAction? {
        if (--remainingTicks <= 0 || !context.isAttackable(target)) return null
        if (!chargeFireball(dragon)) return this

        shootFireball(dragon)
        launched = true

        return null
    }

    override fun flyTarget(dragon: EnderDragon): Vec3 =
        target.position().add(0.0, FIREBALL_OVER_PLAYER_HEIGHT, 0.0)

    /** @return Whether the fireball is charged and the dragon is facing the target, so that it can be shot. */
    private fun chargeFireball(dragon: EnderDragon): Boolean {
        if (!dragon.closerThan(target, FIREBALL_MAX_DISTANCE) || !dragon.hasLineOfSight(target)) {
            charge = maxOf(charge - 1, 0)
            return false
        }

        charge++

        val aim = target.position().subtract(dragon.position()).horizontal().normalize()

        return charge >= FIREBALL_CHARGE_TICKS
                && dragon.flyDirection().dot(aim) > cos(Math.toRadians(FIREBALL_MAX_ANGLE_DEGREES))
    }

    private fun shootFireball(dragon: EnderDragon) {
        val level = context.level
        val head = dragon.head
        val start = Vec3(head.x, head.getY(0.5) + 0.5, head.z).add(dragon.flyDirection())
        val direction = Vec3(target.x, target.getY(0.5), target.z).subtract(start).normalize()

        val fireball = DragonFireball(level, dragon, direction)
        fireball.snapTo(start.x, start.y, start.z, 0f, 0f)

        level.levelEvent(null, LevelEvent.SOUND_DRAGON_FIREBALL, dragon.blockPosition(), 0)
        level.addFreshEntity(fireball)
    }
}
