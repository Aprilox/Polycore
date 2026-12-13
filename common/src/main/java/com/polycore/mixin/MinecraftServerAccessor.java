package com.polycore.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Game tests only: the game test world is made without structures; the background search tests turn them on. */
@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
    @Mutable
    @Accessor("worldGenSettings")
    void polycore$setWorldGenSettings(WorldGenSettings settings);
}
