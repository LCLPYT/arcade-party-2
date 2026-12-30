package work.lclpnet.ap2.core.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {

    /**
     * @return Tracked entities by entity id. Values can be cast to {@link work.lclpnet.ap2.core.mixin.entity.EntityTrackerAccessor}.
     */
    @Accessor
    Int2ObjectMap<?> getEntityMap();
}
