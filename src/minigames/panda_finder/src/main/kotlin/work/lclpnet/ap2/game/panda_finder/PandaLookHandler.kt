package work.lclpnet.ap2.game.panda_finder

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.network.ServerCommonPacketListenerImpl
import net.minecraft.server.network.ServerGamePacketListenerImpl
import net.minecraft.util.Mth
import net.minecraft.world.entity.animal.panda.Panda
import work.lclpnet.ap2.game.player.Participants
import work.lclpnet.kibu.hook.HookRegistrar
import work.lclpnet.kibu.hook.network.ServerSendPacketCallback
import work.lclpnet.kibu.hook.util.PendingResult
import java.util.*
import kotlin.math.atan2
import kotlin.math.hypot

private const val LOOK_RANGE = 10.0
private const val MAX_PITCH = 40f
private const val MIN_MOVEMENT_SQR = 2.5e-7

/**
 * Makes it easier for players to identify a panda by making the pandas face a player when nearby.
 */
class PandaLookHandler(
    private val pandaManager: PandaManager,
    private val participants: Participants
) {
    // viewer uuid -> (panda entity id -> faked rotation)
    private val looks = HashMap<UUID, Int2ObjectOpenHashMap<Look>>()

    fun init(hooks: HookRegistrar) {
        ServerSendPacketCallback.HOOK.registerWith(hooks, ::overridePacket)
    }

    fun reset() = looks.clear()

    fun tick() {
        looks.keys.retainAll(participants.mapTo(HashSet()) { it.uuid })

        for (viewer in participants) {
            val viewerLooks = looks.getOrPut(viewer.uuid) { Int2ObjectOpenHashMap() }

            for (panda in pandaManager.activePandas) {
                updateLook(viewer, panda, viewerLooks)
            }
        }
    }

    private fun updateLook(viewer: ServerPlayer, panda: Panda, viewerLooks: Int2ObjectOpenHashMap<Look>) {
        if (shouldLookAt(panda, viewer)) {
            val look = lookAt(panda, viewer)

            if (viewerLooks.put(panda.id, look) != look) {
                sendRotation(viewer, panda, look, look.yaw)
            }

            return
        }

        // the entry must be removed before sending, otherwise the actual rotation would be overridden again
        if (viewerLooks.remove(panda.id) == null || panda.isRemoved) return

        val actual = Look(Mth.packDegrees(panda.yRot), Mth.packDegrees(panda.xRot))

        sendRotation(viewer, panda, actual, Mth.packDegrees(panda.yHeadRot))
    }

    private fun shouldLookAt(panda: Panda, viewer: ServerPlayer): Boolean =
        !panda.isRemoved && panda.level() == viewer.level()
                && panda.distanceToSqr(viewer) <= LOOK_RANGE * LOOK_RANGE
                && !(panda.isLazy && panda.isOnBack)
                && !(panda.isPlayful && panda.isRolling)
                && !isMovingAway(panda, viewer)

    private fun isMovingAway(panda: Panda, viewer: ServerPlayer): Boolean {
        val dx = panda.x - panda.xo
        val dz = panda.z - panda.zo

        if (dx * dx + dz * dz < MIN_MOVEMENT_SQR) return false

        return dx * (viewer.x - panda.x) + dz * (viewer.z - panda.z) < 0
    }

    private fun lookAt(panda: Panda, viewer: ServerPlayer): Look {
        val offset = viewer.eyePosition.subtract(panda.eyePosition)
        val yaw = Math.toDegrees(atan2(offset.z, offset.x)).toFloat() - 90f
        val pitch = -Math.toDegrees(atan2(offset.y, hypot(offset.x, offset.z))).toFloat()

        return Look(Mth.packDegrees(yaw), Mth.packDegrees(pitch.coerceIn(-MAX_PITCH, MAX_PITCH)))
    }

    private fun sendRotation(viewer: ServerPlayer, panda: Panda, look: Look, headYaw: Byte) {
        viewer.connection.send(ClientboundMoveEntityPacket.Rot(panda.id, look.yaw, look.pitch, panda.onGround()))
        viewer.connection.send(ClientboundRotateHeadPacket(panda, headYaw))
    }

    private fun overridePacket(packet: Packet<*>, handler: ServerCommonPacketListenerImpl): PendingResult<Packet<*>> {
        if (handler !is ServerGamePacketListenerImpl) return PendingResult.pass()

        val modified = modifyPacket(packet, handler.player) ?: return PendingResult.pass()

        return PendingResult.of(modified)
    }

    private fun modifyPacket(packet: Packet<*>, viewer: ServerPlayer): Packet<*>? {
        val entity = when (packet) {
            is ClientboundMoveEntityPacket -> if (packet.hasRotation()) packet.getEntity(viewer.level()) else null
            is ClientboundRotateHeadPacket -> packet.getEntity(viewer.level())
            is ClientboundEntityPositionSyncPacket -> viewer.level().getEntity(packet.id())
            else -> null
        } ?: return null

        val look = looks[viewer.uuid]?.get(entity.id) ?: return null

        return when (packet) {
            is ClientboundMoveEntityPacket.Rot ->
                ClientboundMoveEntityPacket.Rot(entity.id, look.yaw, look.pitch, packet.isOnGround)

            is ClientboundMoveEntityPacket.PosRot ->
                ClientboundMoveEntityPacket.PosRot(
                    entity.id, packet.positionDelta, look.yaw, look.pitch, packet.isOnGround)

            is ClientboundRotateHeadPacket -> ClientboundRotateHeadPacket(entity, look.yaw)

            is ClientboundEntityPositionSyncPacket -> {
                val yaw = Mth.unpackDegrees(look.yaw)

                ClientboundEntityPositionSyncPacket(
                    packet.id(), packet.position(), yaw, Mth.unpackDegrees(look.pitch), yaw, packet.onGround())
            }

            else -> null
        }
    }

    /** A rotation with angles packed as they are sent over the network. */
    private data class Look(val yaw: Byte, val pitch: Byte)
}
