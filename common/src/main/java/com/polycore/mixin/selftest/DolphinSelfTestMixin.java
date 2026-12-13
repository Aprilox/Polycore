package com.polycore.mixin.selftest;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Plays "another mod" that changes the dolphins' treasure search: that path stays vanilla, the others stay Polycore's. Test runs only. */
@Mixin(targets = "net.minecraft.world.entity.animal.dolphin.Dolphin$DolphinSwimToTreasureGoal")
abstract class DolphinSelfTestMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void polycore$selfTest(CallbackInfo ci) {}
}
