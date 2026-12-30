package work.lclpnet.ap2.core.mixin.entity;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public interface EntityTrackerAccessor {

    @Invoker
    void invokeRemovePlayer(ServerPlayer player);

    @Invoker
    void invokeUpdatePlayers(List<ServerPlayer> players);
}
