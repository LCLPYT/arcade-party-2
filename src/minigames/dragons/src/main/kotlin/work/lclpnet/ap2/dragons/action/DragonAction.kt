package work.lclpnet.ap2.dragons.action

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import kotlin.time.Duration.Companion.seconds

internal val MAX_ATTACK_DURATION = 10.seconds

/** Something a dragon is currently doing. Instances are stateful and only used for a single run by a single dragon. */
internal interface DragonAction {
    /** Whether the dragon should look like it is sitting. */
    val sitting: Boolean get() = false

    /** @return This action to continue, another action to switch to, or null to go back to circling. */
    fun tick(dragon: EnderDragon): DragonAction?

    /** @return The position towards which the dragon should fly. */
    fun flyTarget(dragon: EnderDragon): Vec3

    /** Can be used to adjust the motion of the dragon manually, using [steerTowards]. */
    fun steer(dragon: EnderDragon) {}
}

internal interface TargetingAction : DragonAction {
    val target: ServerPlayer

    /** Whether the actual attack has begun, so that the target has something to dodge. */
    val launched: Boolean get() = false
}
