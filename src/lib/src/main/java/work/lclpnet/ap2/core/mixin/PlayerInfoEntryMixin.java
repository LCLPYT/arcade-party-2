package work.lclpnet.ap2.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.authlib.GameProfile;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import work.lclpnet.ap2.core.hook.PlayerInfoProfileCallback;

@Mixin(ClientboundPlayerInfoUpdatePacket.Entry.class)
public class PlayerInfoEntryMixin {

    @ModifyExpressionValue(
            method = "<init>(Lnet/minecraft/server/level/ServerPlayer;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayer;getGameProfile()Lcom/mojang/authlib/GameProfile;"
            )
    )
    private static GameProfile ap2$modifyProfile(GameProfile original, @Local(argsOnly = true, name = "player") ServerPlayer player) {
        return PlayerInfoProfileCallback.HOOK.invoker().modifyProfile(player, original);
    }
}
