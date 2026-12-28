package com.polycore.mixin;

import com.polycore.locate.AsyncLocate;
import com.polycore.locate.StructureCheckTables;
import it.unimi.dsi.fastutil.longs.Long2BooleanMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.Map;
import net.minecraft.world.level.levelgen.feature.ConfiguredStructureFeature;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Background structure searches (locate/AsyncLocate) share the world's structure check with the server thread: its
 * tables are swapped for thread-safe ones before the first use.
 */
@Mixin(StructureCheck.class)
abstract class StructureCheckMixin {
    @Shadow @Final @Mutable private Long2ObjectMap<Object2IntMap<ConfiguredStructureFeature<?, ?>>> loadedChunks;
    @Shadow @Final @Mutable private Map<ConfiguredStructureFeature<?, ?>, Long2BooleanMap> featureChecks;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void polycore$threadSafeTables(CallbackInfo ci) {
        loadedChunks = StructureCheckTables.starts();
        featureChecks = StructureCheckTables.featureChecks();
    }

    /** Called for each place a search looks at. */
    @Inject(method = "checkStart", at = @At("HEAD"))
    private void polycore$endAbandonedSearch(CallbackInfoReturnable<StructureCheckResult> cir) {
        AsyncLocate.endIfAbandoned();
    }
}
