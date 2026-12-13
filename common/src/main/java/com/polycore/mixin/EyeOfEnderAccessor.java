package com.polycore.mixin;

import net.minecraft.world.entity.projectile.EyeOfEnder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Game tests only: where a thrown eye of ender flies to. */
@Mixin(EyeOfEnder.class)
public interface EyeOfEnderAccessor {
    @Accessor("tx")
    double polycore$tx();

    @Accessor("ty")
    double polycore$ty();

    @Accessor("tz")
    double polycore$tz();
}
