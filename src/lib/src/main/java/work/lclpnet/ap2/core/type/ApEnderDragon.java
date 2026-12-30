package work.lclpnet.ap2.core.type;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public interface ApEnderDragon {

    /**
     * Disables the vanilla phase logic, so that the dragon no longer picks targets or switches phases by itself.
     */
    void ap2$setManuallyManaged();

    /**
     * Sets the fly target position of a manually managed dragon.
     *
     * @param target The target position, or null to disable steering and movement.
     */
    void ap2$setFlyTarget(@Nullable Vec3 target);
}
