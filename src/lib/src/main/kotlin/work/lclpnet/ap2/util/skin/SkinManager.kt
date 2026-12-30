package work.lclpnet.ap2.util.skin

import net.minecraft.network.protocol.game.*
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.PositionMoveRotation
import net.minecraft.world.entity.Relative
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.core.hook.PlayerInfoProfileCallback
import work.lclpnet.ap2.core.mixin.ChunkMapAccessor
import work.lclpnet.ap2.core.mixin.ServerChunkCacheAccessor
import work.lclpnet.ap2.core.mixin.entity.EntityTrackerAccessor
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.kibu.hook.HookRegistrar
import java.util.*

/**
 * Provides the ability to temporarily change player skins in the current session.
 */
class SkinManager(private val server: MinecraftServer) {

    private val skins = HashMap<UUID, SignedSkin>()

    fun init(hooks: HookRegistrar) {
        PlayerInfoProfileCallback.HOOK.registerWith(hooks) { player, profile ->
            skins[player.getUUID()]?.applyTo(profile) ?: profile
        }
    }

    fun setSkin(player: ServerPlayer, skin: SignedSkin) {
        if (skins.put(player.getUUID(), skin) == skin) return

        refresh(player)
    }

    fun resetSkin(player: ServerPlayer) {
        if (skins.remove(player.getUUID()) == null) return

        refresh(player)
    }

    /**
     * @return The skin set by this manager, or null if the player has their own skin.
     */
    fun getSkin(player: ServerPlayer): SignedSkin? = skins[player.getUUID()]

    fun destroy() {
        val changed = skins.keys.toList()

        skins.clear()

        for (uuid in changed) {
            server.playerList.getPlayer(uuid)?.let(::refresh)
        }
    }

    private fun refresh(player: ServerPlayer) {
        // This does not use PlayerCanTrackCallback, because mini-game hooks are already unregistered on destroy
        val chunkMap = (player.level().chunkSource as ServerChunkCacheAccessor).chunkMap
        val tracker = (chunkMap as ChunkMapAccessor).entityMap.get(player.id) as EntityTrackerAccessor?
        val viewers = player.level().players().toList()

        // clients cache the player info in the player entity, so the entity must be re-created
        if (tracker != null) {
            viewers.forEach(tracker::invokeRemovePlayer)
        }

        val playerList = server.playerList
        playerList.broadcastAll(ClientboundPlayerInfoRemovePacket(listOf(player.getUUID())))
        playerList.broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(listOf(player)))

        tracker?.invokeUpdatePlayers(viewers)

        // dead players are re-created when they respawn
        if (player.isAlive) {
            recreateOnOwnClient(player)
        }
    }

    /**
     * Makes the client re-create its own player by respawning it in the same dimension.
     * The client keeps the level with all its chunks and entities, but state of the player has to be sent again.
     *
     * @see ServerPlayer.teleport
     */
    private fun recreateOnOwnClient(player: ServerPlayer) {
        val playerList = server.playerList
        val connection = player.connection

        if (player.containerMenu !== player.inventoryMenu) {
            player.closeContainer()
        }

        player.stopUsingItem()

        connection.send(ClientboundRespawnPacket(
            player.createCommonSpawnInfo(player.level()),
            ClientboundRespawnPacket.KEEP_ALL_DATA
        ))

        // velocity and rotation are kept by the client
        connection.teleport(
            PositionMoveRotation(player.position(), Vec3.ZERO, 0f, 0f),
            Relative.union(Relative.DELTA, Relative.ROTATION)
        )

        // the client stays in the loading screen until it receives this
        connection.send(ClientboundGameEventPacket(ClientboundGameEventPacket.LEVEL_CHUNKS_LOAD_START, 0f))

        // not using onUpdateAbilities(), as it would also reset the invisibility of the player
        connection.send(ClientboundPlayerAbilitiesPacket(player.abilities))
        playerList.sendPlayerPermissionLevel(player)
        playerList.sendAllPlayerInfo(player)
        playerList.sendActivePlayerEffects(player)
        player.sendPostEffects()

        connection.send(ClientboundSetExperiencePacket(
            player.experienceProgress,
            player.totalExperience,
            player.experienceLevel
        ))

        player.vehicle?.let { connection.send(ClientboundSetPassengersPacket(it)) }

        if (player.isVehicle) {
            connection.send(ClientboundSetPassengersPacket(player))
        }

        if (player.camera !== player) {
            connection.send(ClientboundSetCameraPacket(player.camera))
        }
    }

    companion object {
        fun setup(gameHandle: MiniGameHandle): SkinManager {
            val skinManager = SkinManager(gameHandle.server)

            gameHandle.whenDone(skinManager::destroy)

            skinManager.init(gameHandle.hooks)

            return skinManager
        }
    }
}
