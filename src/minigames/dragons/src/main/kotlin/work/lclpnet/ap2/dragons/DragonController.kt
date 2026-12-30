package work.lclpnet.ap2.dragons

import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase
import net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.LevelEvent
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.core.type.ApEnderDragon
import work.lclpnet.ap2.ext.inWholeTicks
import work.lclpnet.ap2.ext.mc.setAttribute
import work.lclpnet.ap2.ext.mc.setBlock
import work.lclpnet.ap2.game.player.Participants
import work.lclpnet.gaco.ds.BlockBox
import work.lclpnet.gaco.ds.WeightedList
import work.lclpnet.kibu.hook.util.PositionRotation
import java.util.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.asKotlinRandom
import kotlin.time.Duration.Companion.seconds

private val MIN_CIRCLE_DURATION = 5.seconds
private val MAX_CIRCLE_DURATION = 10.seconds
private val MAX_ATTACK_DURATION = 10.seconds

/** Vanilla dragons hit everything within 4 blocks around their wings. */
private const val ATTACK_RANGE_SCALE = 0.25

private const val DIVE_STOP_DISTANCE = 10.0
/** Distance at which the dragon stops tracking the player and dives at their last position, so they can dodge. */
private const val DIVE_COMMIT_DISTANCE = 24.0
/** Prevents the dragon from circling around the locked position if it can't turn quickly enough to reach it. */
private val DIVE_COMMIT_MAX_DURATION = 2.seconds
private const val DIVE_HEIGHT_OFFSET = -2.0

/** Chance that a dive is replaced by an attack from below. */
private const val DIVE_ASCEND_CHANCE = 0.1f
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

private const val BREATH_OVER_PLAYER_HEIGHT = 12.0
private const val BREATH_START_HEIGHT_DIFFERENCE = 6.0
private const val BREATH_START_HORIZONTAL_DISTANCE = 20.0
/** How far behind the player the dragon aims while breathing, so that it flies past them in a straight line. */
private const val BREATH_DRAGON_TRAVEL_OVERSHOOT = 40.0
private val BREATH_MAX_DURATION = 2.seconds
/** How far below the player to search for ground on which the breath can land. */
private const val BREATH_GROUND_SEARCH_DISTANCE = 24.0

private const val FIREBALL_OVER_PLAYER_HEIGHT = 12.0
private const val FIREBALL_MAX_DISTANCE = 64.0
/** How many ticks the dragon has to see the player before it can shoot. */
private const val FIREBALL_CHARGE_TICKS = 5
private const val FIREBALL_MAX_ANGLE_DEGREES = 10.0

private const val DESTROY_STOP_DISTANCE = 6.0
/** How many random positions to try, as most of the map bounds can be air. */
private const val DESTROY_POSITION_ATTEMPTS = 1000

private const val CIRCLING_MAX_ALTITUDE_OFFSET = 8.0

private const val ACTION_DIVE_CHANCE = 0.65f
private const val ACTION_BREATH_CHANCE = 0.1f
private const val ATTACK_FIREBALL_CHANCE = 0.05f
private const val ACTION_DESTROY_CHANCE = 0.2f

class DragonController(
    private val level: ServerLevel,
    private val random: Random,
    private val orbit: DragonOrbit,
    private val participants: Participants,
    private val mapBounds: BlockBox?,
    private val isHidden: (ServerPlayer) -> Boolean = { false },
) {
    private val breath = DragonBreath(level, random)
    private val dragons = mutableListOf<ManagedDragon>()
    private val attractors = mutableListOf<Attractor>()

    val dragonCount: Int get() = dragons.size

    /** Actions to choose from after circling */
    private val actions = WeightedList<() -> DragonState?>().apply {
        val maxTicks = MAX_ATTACK_DURATION.inWholeTicks

        add({ findAttackTarget()?.let { dive(it, maxTicks) } }, ACTION_DIVE_CHANCE)
        add({ findAttackTarget()?.let { DragonState.BreathApproach(it, maxTicks) } }, ACTION_BREATH_CHANCE)
        add({ findAttackTarget()?.let { DragonState.FireballAttack(it, maxTicks) } }, ATTACK_FIREBALL_CHANCE)
        add({ findDestroyTarget()?.let { DragonState.DestroyMap(it, maxTicks) } }, ACTION_DESTROY_CHANCE)
    }

    fun spawnDragon(spawn: PositionRotation) {
        val dragon = EnderDragon(EntityTypes.ENDER_DRAGON, level)

        dragon.setPos(spawn.x(), spawn.y(), spawn.z())
        dragon.xRot = spawn.pitch
        dragon.yRot = spawn.yaw + 180f  // dragons fly backwards relative to their yaw
        dragon.setAttribute(Attributes.MAX_HEALTH, 25.0 + 20.0 * participants.count())

        dragon.asManaged().`ap2$setManuallyManaged`()
        dragon.asManaged().`ap2$setAttackRangeScale`(ATTACK_RANGE_SCALE)

        // the default hovering phase counts as sitting, which disables wing damage
        dragon.phaseManager.setPhase(EnderDragonPhase.HOLDING_PATTERN)

        level.addFreshEntity(dragon)
        dragons.add(ManagedDragon(dragon, circle()))
    }

    /**
     * Makes all dragons abort what they are doing and fly to the given position
     * If there are multiple attract positions at the same time, each dragon flies to the closest one.
     */
    fun addAttractor(attractor: Attractor) {
        attractors.add(attractor)
    }

    fun removeAttractor(attractor: Attractor) {
        attractors.remove(attractor)
    }

    /** Makes the dragon give up its current attack, if it is targeting the given player. */
    fun abortAttack(dragon: EnderDragon, target: ServerPlayer) {
        val managed = dragons.firstOrNull { it.entity === dragon } ?: return

        if ((managed.state as? DragonState.Targeting)?.target == target) {
            managed.state = circle()
        }
    }

    fun tick() {
        dragons.forEach { finishDying(it.entity) }
        dragons.removeIf { it.entity.isRemoved || it.entity.isDeadOrDying }

        for (dragon in dragons) {
            dragon.state = nextState(dragon)
            dragon.entity.asManaged().`ap2$setFlyTarget`(flyTarget(dragon))

            (dragon.state as? DragonState.AscendToPlayer)?.let { steerDirectly(dragon.entity, it.aim) }
        }

        dragons.forEach { destroyBlocks(it) }
    }

    /**
     * Vanilla dragons always fly forward and can only climb in a spiral.
     * To fly straight up, the motion has to be directed at the target manually.
     */
    private fun steerDirectly(dragon: EnderDragon, aim: Vec3) {
        val motion = aim.subtract(dragon.position()).normalize().scale(DIVE_ASCEND_SPEED)

        dragon.deltaMovement = dragon.deltaMovement.lerp(motion, DIVE_ASCEND_STEERING)
    }

    private fun finishDying(dragon: EnderDragon) {
        if (dragon.phaseManager.currentPhase.phase == EnderDragonPhase.DYING) {
            dragon.health = 0f
        }
    }

    private fun destroyBlocks(dragon: ManagedDragon) {
        val box = BlockBox.of(dragon.entity.boundingBox)

        for (pos in box) {
            // only remove fluid, since the vanilla logic already handles block destruction
            val fluid = level.getFluidState(pos)

            if (!fluid.isEmpty) {
                level.setBlock(pos, Blocks.AIR)
            }
        }
    }

    private fun nextState(dragon: ManagedDragon): DragonState {
        if (attractors.isNotEmpty()) {
            return DragonState.Attracted
        }

        return when (val state = dragon.state) {
            is DragonState.Attracted -> circle()

            is DragonState.Circling -> {
                if (--state.remainingTicks > 0) return state

                actions.getRandomElement(random)?.invoke() ?: circle()
            }

            is DragonState.DivePlayer -> {
                val pos = dragon.entity.position()

                state.commitIfClose(pos)

                val done = --state.remainingTicks <= 0
                        || !isAttackable(state.target)
                        || pos.closerThan(state.aim, DIVE_STOP_DISTANCE)

                if (done) circle() else state
            }

            is DragonState.DescendBelowPlayer -> when {
                --state.remainingTicks <= 0 || !isAttackable(state.target) -> circle()
                canStartAscending(dragon.entity, state.target) ->
                    DragonState.AscendToPlayer(state.target, MAX_ATTACK_DURATION.inWholeTicks)
                else -> state
            }

            is DragonState.AscendToPlayer -> {
                val pos = dragon.entity.position()

                state.commitIfClose(pos)

                val done = --state.remainingTicks <= 0
                        || !isAttackable(state.target)
                        || state.aim.y - pos.y <= DIVE_ASCEND_STOP_HEIGHT_DIFFERENCE

                if (done) circle() else state
            }

            is DragonState.BreathApproach -> when {
                --state.remainingTicks <= 0 || !isAttackable(state.target) -> circle()
                canStartBreathing(dragon.entity, state.target) -> startBreathing(dragon.entity, state.target)
                else -> state
            }

            is DragonState.Breathing -> if (tickBreath(dragon.entity, state)) state else circle()

            is DragonState.FireballAttack -> when {
                --state.remainingTicks <= 0 || !isAttackable(state.target) -> circle()
                chargeFireball(dragon.entity, state) -> {
                    shootFireball(dragon.entity, state.target)
                    circle()
                }
                else -> state
            }

            is DragonState.DestroyMap -> {
                val done = --state.remainingTicks <= 0
                        || dragon.entity.position().closerThan(state.position, DESTROY_STOP_DISTANCE)

                if (done) circle() else state
            }
        }
    }

    private fun dive(target: ServerPlayer, maxTicks: Long): DragonState =
        if (random.nextFloat() < DIVE_ASCEND_CHANCE) {
            DragonState.DescendBelowPlayer(target, DIVE_DESCEND_MAX_DURATION.inWholeTicks, clockwise = random.nextBoolean())
        } else {
            DragonState.DivePlayer(target, maxTicks)
        }

    private fun isBelow(dragon: EnderDragon, target: ServerPlayer): Boolean =
        target.y - dragon.y >= DIVE_ASCEND_DEPTH_BELOW_PLAYER - DIVE_ASCEND_DEPTH_TOLERANCE

    private fun canStartAscending(dragon: EnderDragon, target: ServerPlayer): Boolean =
        isBelow(dragon, target)
                && target.position().subtract(dragon.position()).horizontalDistance() < DIVE_ASCEND_START_HORIZONTAL_DISTANCE

    /** Follows the circle downwards around the map, then flies underneath the target. */
    private fun descendTarget(dragon: EnderDragon, state: DragonState.DescendBelowPlayer): Vec3 {
        val below = state.target.position().subtract(0.0, DIVE_ASCEND_DEPTH_BELOW_PLAYER, 0.0)

        if (isBelow(dragon, state.target)) return below

        val onCircle = orbit.nextTarget(dragon.position(), state.clockwise, 0.0)

        return Vec3(onCircle.x, below.y, onCircle.z)
    }

    /** @return Whether the fireball is charged and the dragon is facing the target, so that it can be shot. */
    private fun chargeFireball(dragon: EnderDragon, state: DragonState.FireballAttack): Boolean {
        val target = state.target

        if (!dragon.closerThan(target, FIREBALL_MAX_DISTANCE) || !dragon.hasLineOfSight(target)) {
            state.charge = maxOf(state.charge - 1, 0)
            return false
        }

        state.charge++

        val aim = target.position().subtract(dragon.position()).multiply(1.0, 0.0, 1.0).normalize()

        return state.charge >= FIREBALL_CHARGE_TICKS
                && flyDirection(dragon).dot(aim) > cos(Math.toRadians(FIREBALL_MAX_ANGLE_DEGREES))
    }

    private fun shootFireball(dragon: EnderDragon, target: ServerPlayer) {
        val head = dragon.head
        val start = Vec3(head.x, head.getY(0.5) + 0.5, head.z).add(flyDirection(dragon))
        val direction = Vec3(target.x, target.getY(0.5), target.z).subtract(start).normalize()

        val fireball = DragonFireball(level, dragon, direction)
        fireball.snapTo(start.x, start.y, start.z, 0f, 0f)

        level.levelEvent(null, LevelEvent.SOUND_DRAGON_FIREBALL, dragon.blockPosition(), 0)
        level.addFreshEntity(fireball)
    }

    private fun flyDirection(dragon: EnderDragon): Vec3 {
        val yaw = Math.toRadians(dragon.yRot.toDouble())

        return Vec3(sin(yaw), 0.0, -cos(yaw))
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
            is DragonState.Attracted -> attractors.minBy { it.position().distanceToSqr(pos) }.position()
            is DragonState.Circling -> orbit.nextTarget(pos, state.clockwise, state.altitudeOffset)
            is DragonState.Strike -> state.aim
            is DragonState.DescendBelowPlayer -> descendTarget(dragon.entity, state)
            is DragonState.BreathApproach -> state.target.position().add(0.0, BREATH_OVER_PLAYER_HEIGHT, 0.0)
            is DragonState.Breathing -> state.impact
                .add(state.direction.scale(BREATH_DRAGON_TRAVEL_OVERSHOOT))
                .add(0.0, BREATH_OVER_PLAYER_HEIGHT, 0.0)
            is DragonState.FireballAttack -> state.target.position().add(0.0, FIREBALL_OVER_PLAYER_HEIGHT, 0.0)
            is DragonState.DestroyMap -> state.position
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

    private fun findDestroyTarget(): Vec3? {
        val bounds = mapBounds ?: return null
        val pos = BlockPos.MutableBlockPos()

        repeat(DESTROY_POSITION_ATTEMPTS) {
            bounds.randomBlockPos(pos, random)

            if (level.isLoaded(pos) && !level.getBlockState(pos).isAir) {
                return Vec3.atCenterOf(pos)
            }
        }

        return null
    }

    private fun isAttackable(player: ServerPlayer): Boolean =
        participants.isParticipating(player)
                && player.isAlive
                && !player.isRemoved
                && player.level() == level
                && !isHidden(player)

    private fun EnderDragon.asManaged() = this as ApEnderDragon

    private class ManagedDragon(val entity: EnderDragon, var state: DragonState)

    fun interface Attractor {
        fun position(): Vec3
    }

    private sealed interface DragonState {
        class Circling(var remainingTicks: Long, val clockwise: Boolean, val altitudeOffset: Double) : DragonState

        sealed interface Targeting : DragonState {
            val target: ServerPlayer
        }

        /** Flies at the target, but stops tracking them when close, so that they can dodge. */
        sealed class Strike(
            override val target: ServerPlayer,
            var remainingTicks: Long,
            private val heightOffset: Double,
        ) : Targeting {
            private var lockedAim: Vec3? = null

            val aim: Vec3 get() = lockedAim ?: target.position().add(0.0, heightOffset, 0.0)

            fun commitIfClose(pos: Vec3) {
                if (lockedAim != null || !pos.closerThan(target.position(), DIVE_COMMIT_DISTANCE)) return

                lockedAim = aim
                remainingTicks = minOf(remainingTicks, DIVE_COMMIT_MAX_DURATION.inWholeTicks)
            }
        }

        class DivePlayer(target: ServerPlayer, remainingTicks: Long) :
            Strike(target, remainingTicks, DIVE_HEIGHT_OFFSET)

        /** Variation of the dive, which first descends far below the target to then attack them from below. */
        class DescendBelowPlayer(
            override val target: ServerPlayer,
            var remainingTicks: Long,
            val clockwise: Boolean,
        ) : Targeting

        class AscendToPlayer(target: ServerPlayer, remainingTicks: Long) :
            Strike(target, remainingTicks, DIVE_ASCEND_HEIGHT_OFFSET)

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

        /** Flies towards the target, until a fireball can be shot at them. */
        class FireballAttack(override val target: ServerPlayer, var remainingTicks: Long) : Targeting {
            var charge = 0
        }

        class DestroyMap(val position: Vec3, var remainingTicks: Long) : DragonState

        data object Attracted : DragonState
    }
}
