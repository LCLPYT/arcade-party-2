package work.lclpnet.ap2.game.treasure_hunter

import com.jme3.math.Vector3f
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.shapes.CollisionContext
import work.lclpnet.gaco.scene.Scene
import work.lclpnet.gaco.scene.animation.AnimationContext
import work.lclpnet.gaco.scene.physics.PhysicsBlockDisplayObject
import work.lclpnet.kibu.physics.impl.bullet.collision.body.shape.MinecraftShape

// debris spawns tightly packed; full-size shapes would touch their neighbours right away and jam
private const val COLLISION_SCALE = 0.9f
private const val RESTING_DELTA_SQUARED = 0.005f
private const val MAX_AGE_SECONDS = 10.0
private const val MAX_PLACE_OFFSET = 3

class DebrisBlock(
    scene: Scene,
    state: BlockState,
    level: ServerLevel,
    private val restSeconds: Double
) : PhysicsBlockDisplayObject(scene, state, level) {

    private val locationDelta = Vector3f()
    private var restTime = 0.0
    private var age = 0.0

    override fun createShape(): MinecraftShape.Convex =
        super.createShape().apply { setScale(COLLISION_SCALE) }

    override fun updateAnimation(dt: Double, ctx: AnimationContext) {
        // the body is added asynchronously; until then its frame is still located at the world origin
        if (!rigidBody.isInWorld) return

        super.updateAnimation(dt, ctx)

        age += dt

        val resting = rigidBody.frame.getLocationDelta(locationDelta).lengthSquared() < RESTING_DELTA_SQUARED
        restTime = if (resting) restTime + dt else 0.0

        val expired = age >= MAX_AGE_SECONDS

        if ((expired || restTime >= restSeconds) && (placeBlock() || expired)) {
            detach()
        }
    }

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
