package work.lclpnet.ap2.dragons.action

import net.minecraft.server.level.ServerPlayer
import work.lclpnet.gaco.ds.WeightedList
import kotlin.random.asKotlinRandom

private const val DIVE_CHANCE = 0.63f
private const val ASCEND_STRIKE_CHANCE = 0.02f
private const val BREATH_LINE_CHANCE = 0.05f
private const val STATIONARY_BREATH_CHANCE = 0.05f
private const val FIREBALL_CHANCE = 0.05f
private const val DESTROY_MAP_CHANCE = 0.2f

internal class DragonActionSelector(
    private val context: DragonContext,
    private val onTargeted: (ServerPlayer) -> Unit,
    /** Provides the current actions of all dragons. */
    private val currentActions: () -> List<DragonAction>,
) {
    private val actions = WeightedList<() -> DragonAction?>().apply {
        add({ findAttackTarget()?.let { DiveAction(context, it) } }, DIVE_CHANCE)
        add({ findAttackTarget()?.let { DescendBelowPlayerAction(context, it) } }, ASCEND_STRIKE_CHANCE)
        add({ findAttackTarget()?.let { BreathLineApproachAction(context, it) } }, BREATH_LINE_CHANCE)
        add({ findAttackTarget()?.let { StationaryBreathApproach(context, it) } }, STATIONARY_BREATH_CHANCE)
        add({ findAttackTarget()?.let { FireballAction(context, it) } }, FIREBALL_CHANCE)
        add({ DestroyMapAction.atRandomBlock(context) }, DESTROY_MAP_CHANCE)
    }

    /** @return A random action, or null if the chosen action is not possible right now. */
    fun next(): DragonAction? {
        val action = actions.getRandomElement(context.random)?.invoke()

        if (action is TargetingAction) onTargeted(action.target)

        return action
    }

    /** Picks a random player, preferring those who aren't already being attacked by another dragon. */
    private fun findAttackTarget(): ServerPlayer? {
        val candidates = context.participants.filter(context::isAttackable)
        val attacked = currentActions().mapNotNull { (it as? TargetingAction)?.target }.toSet()

        return candidates.filter { it !in attacked }
            .ifEmpty { candidates }
            .randomOrNull(context.random.asKotlinRandom())
    }
}
