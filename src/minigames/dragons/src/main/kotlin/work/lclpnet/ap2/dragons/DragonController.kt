package work.lclpnet.ap2.dragons

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.HitResult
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

private const val ATTACK_STOP_DISTANCE = 10.0
/** Vanilla dragons hit everything within 4 blocks around their wings. */
private const val ATTACK_RANGE_SCALE = 0.25
/** Distance at which the dragon stops tracking the player and dives at their last position, so they can dodge. */
private const val ATTACK_COMMIT_DISTANCE = 24.0
/** Prevents the dragon from circling around the locked position if it can't turn quickly enough to reach it. */
private val ATTACK_COMMIT_MAX_DURATION = 2.seconds

private const val BREATH_ATTACK_CHANCE = 0.1
private const val BREATH_OVER_PLAYER_HEIGHT = 12.0
private const val BREATH_START_HEIGHT_DIFFERENCE = 6.0
private const val BREATH_START_HORIZONTAL_DISTANCE = 20.0
/** How far behind the player the dragon aims while breathing, so that it flies past them in a straight line. */
private const val BREATH_DRAGON_TRAVEL_OVERSHOOT = 40.0
private val BREATH_MAX_DURATION = 2.seconds
/** How far below the player to search for ground on which the breath can land. */
private const val BREATH_GROUND_SEARCH_DISTANCE = 24.0

private const val CIRCLING_MAX_ALTITUDE_OFFSET = 8.0

class DragonController(
    private val level: ServerLevel,
    private val random: Random,
    private val orbit: DragonOrbit,
    private val participants: Participants,
) {
    private val breath = DragonBreath(level, random)
    private val dragons = mutableListOf<ManagedDragon>()
    private val attractors = mutableListOf<Attractor>()

    fun spawnDragon(spawn: PositionRotation) {
        val dragon = EnderDragon(EntityTypes.ENDER_DRAGON, level)

        dragon.setPos(spawn.x(), spawn.y(), spawn.z())
        dragon.xRot = spawn.pitch
        dragon.yRot = spawn.yaw + 180f  // dragons fly backwards relative to their yaw

        dragon.asManaged().`ap2$setManuallyManaged`()
        dragon.asManaged().`ap2$setAttackRangeScale`(ATTACK_RANGE_SCALE)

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

                if (random.nextDouble() < BREATH_ATTACK_CHANCE) {
                    DragonState.BreathApproach(target, MAX_ATTACK_DURATION.inWholeTicks)
                } else {
                    DragonState.Attacking(target, MAX_ATTACK_DURATION.inWholeTicks)
                }
            }

            is DragonState.Attacking -> {
                val pos = dragon.entity.position()

                if (state.lockedAim == null && pos.closerThan(state.target.position(), ATTACK_COMMIT_DISTANCE)) {
                    state.commit()
                }

                val done = --state.remainingTicks <= 0
                        || !isAttackable(state.target)
                        || pos.closerThan(state.aim, ATTACK_STOP_DISTANCE)

                if (done) circle() else state
            }

            is DragonState.BreathApproach -> when {
                --state.remainingTicks <= 0 || !isAttackable(state.target) -> circle()
                canStartBreathing(dragon.entity, state.target) -> startBreathing(dragon.entity, state.target)
                else -> state
            }

            is DragonState.Breathing -> if (tickBreath(dragon.entity, state)) state else circle()
        }
    }

    private fun canStartBreathing(dragon: EnderDragon, target: ServerPlayer): Boolean {
        val offset = target.position().subtract(dragon.position())

        return offset.horizontalDistance() < BREATH_START_HORIZONTAL_DISTANCE && -offset.y >= BREATH_START_HEIGHT_DIFFERENCE
    }

    private fun startBreathing(dragon: EnderDragon, target: ServerPlayer): DragonState {
        val ground = findGround(target)
        val impact = ground ?: target.position()

        breath.playSound(dragon)

        return DragonState.Breathing(
            target = target,
            impact = impact,
            hasGround = ground != null,
            direction = impact.subtract(dragon.position()).multiply(1.0, 0.0, 1.0).normalize(),
        )
    }

    /** @return Whether the dragon should continue breathing. */
    private fun tickBreath(dragon: EnderDragon, state: DragonState.Breathing): Boolean {
        val ticks = ++state.ticks
        val passed = state.impact.subtract(dragon.head.position()).dot(state.direction) <= 0

        // always breathe until the cloud appears, so that it never comes without a warning
        val breathing = ticks < BREATH_TRAVEL_TICKS || (!passed && ticks < BREATH_MAX_DURATION.inWholeTicks)

        if (breathing) {
            breath.spray(dragon, state.impact)
        }

        if (ticks == BREATH_TRAVEL_TICKS && state.hasGround) {
            breath.spawnDragonBreathCloud(dragon, state.impact)
        }

        return breathing
    }

    private fun findGround(player: ServerPlayer): Vec3? {
        val from = player.position().add(0.0, 0.5, 0.0)
        val to = from.subtract(0.0, BREATH_GROUND_SEARCH_DISTANCE, 0.0)
        val hit = level.clip(ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))

        return if (hit.type == HitResult.Type.MISS) null else hit.location
    }

    private fun flyTarget(dragon: ManagedDragon): Vec3 {
        val pos = dragon.entity.position()

        return when (val state = dragon.state) {
            is DragonState.Attracted -> attractors.minBy { it.position.distanceToSqr(pos) }.position
            is DragonState.Circling -> orbit.nextTarget(pos, state.clockwise, state.altitudeOffset)
            is DragonState.Attacking -> state.aim
            is DragonState.BreathApproach -> state.target.position().add(0.0, BREATH_OVER_PLAYER_HEIGHT, 0.0)
            is DragonState.Breathing -> state.impact
                .add(state.direction.scale(BREATH_DRAGON_TRAVEL_OVERSHOOT))
                .add(0.0, BREATH_OVER_PLAYER_HEIGHT, 0.0)
        }
    }

    private fun circle(): DragonState {
        val min = MIN_CIRCLE_DURATION.inWholeTicks
        val max = MAX_CIRCLE_DURATION.inWholeTicks

        return DragonState.Circling(
            remainingTicks = random.nextLong(min, max + 1),
            clockwise = random.nextBoolean(),
            altitudeOffset = 2 * random.nextDouble() * CIRCLING_MAX_ALTITUDE_OFFSET - CIRCLING_MAX_ALTITUDE_OFFSET,
        )
    }

    /** Picks a random player, preferring those who aren't already being attacked by another dragon. */
    private fun findAttackTarget(): ServerPlayer? {
        val candidates = participants.filter(::isAttackable)
        val attacked = dragons.mapNotNull { (it.state as? DragonState.Targeting)?.target }.toSet()

        return candidates.filter { it !in attacked }
            .ifEmpty { candidates }
            .randomOrNull(random.asKotlinRandom())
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

        sealed interface Targeting : DragonState {
            val target: ServerPlayer
        }

        class Attacking(override val target: ServerPlayer, var remainingTicks: Long) : Targeting {
            var lockedAim: Vec3? = null
                private set

            val aim: Vec3 get() = lockedAim ?: target.position()

            fun commit() {
                lockedAim = target.position()
                remainingTicks = minOf(remainingTicks, ATTACK_COMMIT_MAX_DURATION.inWholeTicks)
            }
        }

        class BreathApproach(override val target: ServerPlayer, var remainingTicks: Long) : Targeting

        /** Flies in the given horizontal direction over the impact position, while spraying breath on it. */
        class Breathing(
            override val target: ServerPlayer,
            val impact: Vec3,
            val hasGround: Boolean,
            val direction: Vec3,
        ) : Targeting {
            var ticks = 0
        }

        data object Attracted : DragonState
    }
}
