package com.polycore.mixin;

import com.polycore.locate.AsyncLocate;
import com.polycore.util.Conflicts;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.animal.dolphin.Dolphin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A dolphin fed a fish searches for its treasure in the background: it waits in place (the goal keeps running) until
 * the search ends, then swims to what vanilla finds, or gives up as vanilla does when nothing is found.
 */
@Mixin(targets = "net.minecraft.world.entity.animal.dolphin.Dolphin$DolphinSwimToTreasureGoal")
abstract class DolphinSwimToTreasureGoalMixin {
    @Shadow @Final private Dolphin dolphin;
    @Shadow private boolean stuck;
    @Unique private boolean polycore$searching;

    @Inject(method = "start", at = @At("HEAD"), cancellable = true)
    private void polycore$start(CallbackInfo ci) {
        if (!(dolphin.level() instanceof ServerLevel level) || !AsyncLocate.active(Conflicts.Feature.DOLPHIN_TREASURE)) return;
        stuck = false;
        dolphin.getNavigation().stop();
        BlockPos from = dolphin.blockPosition();
        polycore$searching = true;
        AsyncLocate.run(level.getServer(), () -> level.findNearestMapStructure(StructureTags.DOLPHIN_LOCATED, from, 50, false),
                (found, took) -> {
                    polycore$searching = false;
                    if (dolphin.isRemoved()) return;
                    if (found != null) {
                        ((DolphinAccessor) dolphin).polycore$setTreasurePos(found);
                        level.broadcastEntityEvent(dolphin, (byte) 38);
                    } else {
                        stuck = true;
                    }
                });
        ci.cancel();
    }

    @Inject(method = "canContinueToUse", at = @At("HEAD"), cancellable = true)
    private void polycore$waitForSearch(CallbackInfoReturnable<Boolean> cir) {
        if (polycore$searching) cir.setReturnValue(dolphin.getAirSupply() >= 100);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void polycore$tick(CallbackInfo ci) {
        if (polycore$searching) ci.cancel(); // no stale target from an earlier search meanwhile
    }
}
