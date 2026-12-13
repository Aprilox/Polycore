package com.polycore.mixin;

import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Game tests only: where a thrown eye of ender flies to. */
@Mixin(EyeOfEnder.class)
public interface EyeOfEnderAccessor {
    @Accessor("target")
    Vec3 polycore$target();
}
