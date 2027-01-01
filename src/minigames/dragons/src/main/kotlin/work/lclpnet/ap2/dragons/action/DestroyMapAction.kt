package work.lclpnet.ap2.dragons.action

import net.minecraft.core.BlockPos
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.inWholeTicks

private const val DESTROY_STOP_DISTANCE = 6.0
/** How many random positions to try, as most of the map bounds can be air. */
private const val DESTROY_POSITION_ATTEMPTS = 1000

/** Flies through a part of the map in order to destroy it. */
internal class DestroyMapAction private constructor(private val position: Vec3) : DragonAction {
    private var remainingTicks = MAX_ATTACK_DURATION.inWholeTicks

    override fun tick(dragon: EnderDragon): DragonAction? {
        val done = --remainingTicks <= 0
                || dragon.position().closerThan(position, DESTROY_STOP_DISTANCE)

        return if (done) null else this
    }

    override fun flyTarget(dragon: EnderDragon): Vec3 = position

    companion object {
        /** @return An action that targets a random block of the map, or null if none was found. */
        fun atRandomBlock(context: DragonContext): DestroyMapAction? {
            val bounds = context.mapBounds ?: return null
            val level = context.level
            val pos = BlockPos.MutableBlockPos()

            repeat(DESTROY_POSITION_ATTEMPTS) {
                bounds.randomBlockPos(pos, context.random)

                if (level.isLoaded(pos) && !level.getBlockState(pos).isAir) {
                    return DestroyMapAction(Vec3.atCenterOf(pos))
                }
            }

            return null
        }
    }
}
