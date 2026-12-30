package work.lclpnet.ap2.core.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import work.lclpnet.ap2.core.type.ApEnderDragon;

@Mixin(EnderDragon.class)
public class EnderDragonMixin implements ApEnderDragon {

    @Unique
    private boolean manuallyManaged = false;

    @Unique
    private @Nullable Vec3 flyTarget = null;

    @Override
    public void ap2$setManuallyManaged() {
        manuallyManaged = true;
    }

    @Override
    public void ap2$setFlyTarget(@Nullable Vec3 target) {
        flyTarget = target;
    }

    @WrapOperation(
            method = "aiStep",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/boss/enderdragon/phases/DragonPhaseInstance;doServerTick(Lnet/minecraft/server/level/ServerLevel;)V"
            )
    )
    private void ap2$skipPhaseLogic(DragonPhaseInstance instance, ServerLevel level, Operation<Void> original) {
        if (manuallyManaged) return;

        original.call(instance, level);
    }

    @WrapOperation(
            method = "aiStep",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/boss/enderdragon/phases/DragonPhaseInstance;getFlyTargetLocation()Lnet/minecraft/world/phys/Vec3;"
            )
    )
    private Vec3 ap2$overridePhasePathTarget(DragonPhaseInstance instance, Operation<Vec3> original) {
        if (manuallyManaged) return flyTarget;

        return original.call(instance);
    }
}
