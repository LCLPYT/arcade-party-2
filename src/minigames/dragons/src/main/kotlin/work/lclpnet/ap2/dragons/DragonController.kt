package work.lclpnet.ap2.dragons

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.core.type.ApEnderDragon
import work.lclpnet.ap2.dragons.action.AttractedAction
import work.lclpnet.ap2.dragons.action.CirclingAction
import work.lclpnet.ap2.dragons.action.DragonAction
import work.lclpnet.ap2.dragons.action.DragonActionSelector
import work.lclpnet.ap2.dragons.action.DragonContext
import work.lclpnet.ap2.dragons.action.TargetingAction
import work.lclpnet.ap2.ext.inWholeTicks
import work.lclpnet.ap2.ext.mc.setAttribute
import work.lclpnet.ap2.ext.mc.setBlock
import work.lclpnet.ap2.game.player.Participants
import work.lclpnet.gaco.ds.BlockBox
import work.lclpnet.kibu.hook.util.PositionRotation
import java.util.*
import kotlin.time.Duration.Companion.seconds

/** Vanilla dragons hit everything within 4 blocks around their wings. */
private const val ATTACK_RANGE_SCALE = 0.25

private val DODGE_GRACE_DURATION = 3.seconds

class DragonController(
    private val level: ServerLevel,
    random: Random,
    orbit: DragonOrbit,
    private val participants: Participants,
    mapBounds: BlockBox?,
    isHidden: (ServerPlayer) -> Boolean = { false },
    onTargeted: (ServerPlayer) -> Unit = {},
    onDodged: (ServerPlayer) -> Unit = {},
) {
    private val breath = DragonBreath(level, random)
    private val dragons = mutableListOf<ManagedDragon>()
    private val attractors = mutableListOf<Attractor>()

    private val context = DragonContext(level, random, orbit, breath, participants, mapBounds, isHidden)
    private val selector = DragonActionSelector(context, onTargeted) { dragons.map { it.action } }
    private val attracted = AttractedAction(attractors)

    private val dodges = DodgeTracker<EnderDragon, ServerPlayer>(DODGE_GRACE_DURATION.inWholeTicks.toInt()) { player ->
        if (participants.isParticipating(player)) onDodged(player)
    }

    val dragonCount: Int get() = dragons.size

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

    /**
     * Makes the dragon give up its current attack, if it is targeting the given player.
     * @return Whether an attack was aborted.
     */
    fun abortAttack(dragon: EnderDragon, target: ServerPlayer): Boolean {
        val managed = dragons.firstOrNull { it.entity === dragon } ?: return false

        if ((managed.action as? TargetingAction)?.target != target) return false

        managed.action = circle()
        dodges.cancel(dragon)

        return true
    }

    fun onPlayerHurt(dragon: EnderDragon, player: ServerPlayer) {
        dodges.hit(dragon, player)
    }

    fun tick() {
        dragons.forEach { finishDying(it.entity) }
        removeDeadDragons()

        for (dragon in dragons) {
            val entity = dragon.entity

            val previous = dragon.action

            dragon.action = nextAction(dragon)
            trackDodge(entity, previous, dragon.action)

            entity.asManaged().`ap2$setFlyTarget`(dragon.action.flyTarget(entity))

            dragon.action.steer(entity)
            updatePose(dragon)
        }

        breath.tick()
        dodges.tick()

        dragons.forEach { destroyBlocks(it) }
    }

    private fun nextAction(dragon: ManagedDragon): DragonAction {
        if (attractors.isNotEmpty()) return attracted

        return dragon.action.tick(dragon.entity) ?: circle()
    }

    private fun trackDodge(dragon: EnderDragon, previous: DragonAction, next: DragonAction) {
        val attack = previous as? TargetingAction

        when {
            // attacks can consist of multiple actions
            next is TargetingAction -> if (attack == null) dodges.start(dragon, next.target)
            attack == null -> return
            attack.launched && next !== attracted -> dodges.finish(dragon)
            else -> dodges.cancel(dragon)
        }
    }

    private fun removeDeadDragons() {
        dragons.removeIf { dragon ->
            val dead = dragon.entity.isRemoved || dragon.entity.isDeadOrDying

            if (dead && dragon.action is TargetingAction) {
                dodges.cancel(dragon.entity)
            }

            dead
        }
    }

    private fun circle(): DragonAction = CirclingAction(context, selector::next)

    /** Only the phase that clients see is changed, because sitting dragons are immune to arrows and deal no wing damage. */
    private fun updatePose(dragon: ManagedDragon) {
        val entity = dragon.entity
        val phase = if (dragon.action.sitting) EnderDragonPhase.SITTING_SCANNING else entity.phaseManager.currentPhase.phase

        entity.entityData.set(EnderDragon.DATA_PHASE, phase.id)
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

    private fun EnderDragon.asManaged() = this as ApEnderDragon

    private class ManagedDragon(val entity: EnderDragon, var action: DragonAction)

    fun interface Attractor {
        fun position(): Vec3
    }
}
