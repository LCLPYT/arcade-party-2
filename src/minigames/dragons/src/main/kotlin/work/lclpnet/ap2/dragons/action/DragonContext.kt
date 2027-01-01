package work.lclpnet.ap2.dragons.action

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.dragons.DragonBreath
import work.lclpnet.ap2.dragons.DragonOrbit
import work.lclpnet.ap2.game.player.Participants
import work.lclpnet.gaco.ds.BlockBox
import java.util.*

/** Dependencies and world queries that are shared by all actions. */
internal class DragonContext(
    val level: ServerLevel,
    val random: Random,
    val orbit: DragonOrbit,
    val breath: DragonBreath,
    val participants: Participants,
    val mapBounds: BlockBox?,
    private val isHidden: (ServerPlayer) -> Boolean,
) {
    fun isAttackable(player: ServerPlayer): Boolean =
        participants.isParticipating(player)
                && player.isAlive
                && !player.isRemoved
                && player.level() == level
                && !isHidden(player)

    fun findGround(from: Vec3, minY: Double, entity: Entity): Vec3? {
        val to = Vec3(from.x, minY, from.z)
        val hit = level.clip(ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity))

        return if (hit.type == HitResult.Type.MISS) null else hit.location
    }
}
