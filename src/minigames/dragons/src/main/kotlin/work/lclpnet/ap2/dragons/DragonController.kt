package work.lclpnet.ap2.dragons

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.core.type.ApEnderDragon
import work.lclpnet.ap2.ext.inWholeTicks
import work.lclpnet.ap2.game.player.Participants
import work.lclpnet.kibu.hook.util.PositionRotation
import java.util.Random
import kotlin.random.asKotlinRandom
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val MIN_CIRCLE_DURATION = 5.seconds
private val MAX_CIRCLE_DURATION = 10.seconds
private val MAX_ATTACK_DURATION = 10.seconds

/** The head is about 6.5 blocks in front of the dragon position, so it has reached the player at this distance. */
private const val ATTACK_REACH = 6.0

private const val MAX_ALTITUDE_OFFSET = 8.0

class DragonController(
    private val level: ServerLevel,
    private val random: Random,
    private val orbit: DragonOrbit,
    private val participants: Participants,
) {
    private val dragons = mutableListOf<ManagedDragon>()
    private val attractors = mutableListOf<Attractor>()

    fun spawnDragon(spawn: PositionRotation) {
        val dragon = EnderDragon(EntityTypes.ENDER_DRAGON, level)

        dragon.setPos(spawn.x(), spawn.y(), spawn.z())
        dragon.xRot = spawn.pitch
        dragon.yRot = spawn.yaw + 180f  // dragons fly backwards relative to their yaw

        dragon.asManaged().`ap2$setManuallyManaged`()

        // the default hovering phase counts as sitting, which disables wing damage
        dragon.phaseManager.setPhase(EnderDragonPhase.HOLDING_PATTERN)

        level.addFreshEntity(dragon)
        dragons.add(ManagedDragon(dragon, circle()))
    }

    /**
     * Makes all dragons abort what they are doing and fly to the given position, until the duration has elapsed.
     * If there are multiple attract positions at the same time, each dragon flies to the closest one.
     */
    fun attract(position: Vec3, duration: Duration) {
        val ticks = duration.inWholeTicks

        if (ticks > 0) {
            attractors.add(Attractor(position, ticks))
        }
    }

    fun tick() {
        dragons.removeIf { it.entity.isRemoved || it.entity.isDeadOrDying }

        for (dragon in dragons) {
            dragon.state = nextState(dragon)
            dragon.entity.asManaged().`ap2$setFlyTarget`(flyTarget(dragon))
        }

        attractors.removeIf { --it.remainingTicks <= 0 }
    }

    private fun nextState(dragon: ManagedDragon): DragonState {
        if (attractors.isNotEmpty()) {
            return DragonState.Attracted
        }

        return when (val state = dragon.state) {
            is DragonState.Attracted -> circle()

            is DragonState.Circling -> {
                if (--state.remainingTicks > 0) return state

                val target = findAttackTarget() ?: return circle()

                DragonState.Attacking(target, MAX_ATTACK_DURATION.inWholeTicks)
            }

            is DragonState.Attacking -> {
                val done = --state.remainingTicks <= 0
                        || !isAttackable(state.target)
                        || dragon.entity.position().closerThan(state.target.position(), ATTACK_REACH)

                if (done) circle() else state
            }
        }
    }

    private fun flyTarget(dragon: ManagedDragon): Vec3 {
        val pos = dragon.entity.position()

        return when (val state = dragon.state) {
            is DragonState.Attracted -> attractors.minBy { it.position.distanceToSqr(pos) }.position
            is DragonState.Circling -> orbit.nextTarget(pos, state.clockwise, state.altitudeOffset)
            is DragonState.Attacking -> state.target.position()
        }
    }

    private fun circle(): DragonState {
        val min = MIN_CIRCLE_DURATION.inWholeTicks
        val max = MAX_CIRCLE_DURATION.inWholeTicks

        return DragonState.Circling(
            remainingTicks = random.nextLong(min, max + 1),
            clockwise = random.nextBoolean(),
            altitudeOffset = random.nextDouble() * MAX_ALTITUDE_OFFSET,
        )
    }

    /** Picks a random player, preferring those who aren't already being attacked by another dragon. */
    private fun findAttackTarget(): ServerPlayer? {
        val candidates = participants.filter(::isAttackable)
        val attacked = dragons.mapNotNull { (it.state as? DragonState.Attacking)?.target }.toSet()

        return candidates.filter { it !in attacked }.ifEmpty { candidates }.randomOrNull(random.asKotlinRandom())
    }

    private fun isAttackable(player: ServerPlayer): Boolean =
        participants.isParticipating(player)
                && player.isAlive
                && !player.isRemoved
                && player.level() == level

    private fun EnderDragon.asManaged() = this as ApEnderDragon

    private class ManagedDragon(val entity: EnderDragon, var state: DragonState)

    private class Attractor(val position: Vec3, var remainingTicks: Long)

    private sealed interface DragonState {
        class Circling(var remainingTicks: Long, val clockwise: Boolean, val altitudeOffset: Double) : DragonState
        class Attacking(val target: ServerPlayer, var remainingTicks: Long) : DragonState
        data object Attracted : DragonState
    }
}
