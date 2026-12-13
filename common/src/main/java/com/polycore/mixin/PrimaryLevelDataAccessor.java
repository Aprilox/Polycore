package com.polycore.mixin;

import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Game tests only: the game test world is made without structures; the background search tests turn them on. */
@Mixin(PrimaryLevelData.class)
public interface PrimaryLevelDataAccessor {
    @Mutable
    @Accessor("worldOptions")
    void polycore$setWorldOptions(WorldOptions options);
}
