package work.lclpnet.ap2.util.scene

import com.jme3.math.Vector3f
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.block.state.BlockState
import work.lclpnet.gaco.scene.Scene
import work.lclpnet.gaco.scene.animation.AnimationContext
import work.lclpnet.gaco.scene.physics.PhysicsBlockDisplayObject
import work.lclpnet.kibu.physics.impl.bullet.collision.body.shape.MinecraftShape

// debris spawns tightly packed; full-size shapes would touch their neighbours right away and jam
private const val COLLISION_SCALE = 0.9f
private const val RESTING_DELTA_SQUARED = 0.005f

/**
 * A physics-based block display, usually spawned from an explosion.
 * Must be created on the physics thread of the level.
 */
open class PhysicsDebris(
    scene: Scene,
    state: BlockState,
    level: ServerLevel,
    private val restSeconds: Double,
    private val maxAgeSeconds: Double = 10.0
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

        val expired = age >= maxAgeSeconds

        if ((expired || restTime >= restSeconds) && (onSettled() || expired)) {
            detach()
        }
    }

    /**
     * Called when the debris came to rest or expired.
     * @return Whether the debris can be removed. Ignored if the debris is expired.
     */
    protected open fun onSettled(): Boolean = true
}
