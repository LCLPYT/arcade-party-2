package work.lclpnet.ap2.game.treasure_hunter

import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.shapes.CollisionContext
import work.lclpnet.ap2.util.scene.PhysicsDebris
import work.lclpnet.gaco.scene.Scene

private const val MAX_PLACE_OFFSET = 3

/** Debris that turns back into a block where it came to rest. */
class DebrisBlock(
    scene: Scene,
    state: BlockState,
    level: ServerLevel,
    restSeconds: Double
) : PhysicsDebris(scene, state, level, restSeconds) {

    override fun onSettled(): Boolean = placeBlock()

    private fun placeBlock(): Boolean {
        val origin = BlockPos.containing(position.x, position.y, position.z)

        val pos = (0..MAX_PLACE_OFFSET)
            .map(origin::above)
            .firstOrNull { world.getBlockState(it).canBeReplaced() }
            ?: return false

        // don't trap players inside of blocks
        if (!world.isUnobstructed(blockState, pos, CollisionContext.empty())) return false

        return world.setBlockAndUpdate(pos, blockState)
    }
}
