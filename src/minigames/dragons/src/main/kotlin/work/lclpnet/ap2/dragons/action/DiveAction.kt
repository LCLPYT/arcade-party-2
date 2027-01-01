package work.lclpnet.ap2.dragons.action

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.phys.Vec3

private const val DIVE_STOP_DISTANCE = 10.0
private const val DIVE_HEIGHT_OFFSET = -2.0

internal class DiveAction(context: DragonContext, target: ServerPlayer) :
    StrikeAction(context, target, DIVE_HEIGHT_OFFSET) {

    override fun hasReachedAim(pos: Vec3): Boolean = pos.closerThan(aim, DIVE_STOP_DISTANCE)
}
