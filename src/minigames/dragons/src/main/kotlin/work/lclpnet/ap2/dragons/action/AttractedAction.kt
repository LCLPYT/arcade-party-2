package work.lclpnet.ap2.dragons.action

import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.dragons.DragonController

/** Flies to the closest attractor. Has to be ended by removing all attractors. */
internal class AttractedAction(private val attractors: List<DragonController.Attractor>) : DragonAction {

    override fun tick(dragon: EnderDragon): DragonAction? = if (attractors.isEmpty()) null else this

    override fun flyTarget(dragon: EnderDragon): Vec3 {
        val pos = dragon.position()

        return attractors.minBy { it.position().distanceToSqr(pos) }.position()
    }
}
