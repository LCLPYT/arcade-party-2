package work.lclpnet.ap2.core.hook

import com.mojang.authlib.GameProfile
import net.minecraft.server.level.ServerPlayer
import work.lclpnet.kibu.hook.Hook
import work.lclpnet.kibu.hook.HookFactory

/**
 * Invoked when the profile of a player is about to be sent to clients.
 * Can be used to modify the profile seen by clients, without changing the actual profile of the player.
 * The profile id must not be changed.
 */
fun interface PlayerInfoProfileCallback {

    fun modifyProfile(player: ServerPlayer, profile: GameProfile): GameProfile

    companion object {
        @JvmField
        val HOOK: Hook<PlayerInfoProfileCallback> =
            HookFactory.createArrayBacked(PlayerInfoProfileCallback::class.java) { hooks ->
                PlayerInfoProfileCallback { player, profile ->
                    hooks.fold(profile) { current, hook -> hook.modifyProfile(player, current) }
                }
            }
    }
}
