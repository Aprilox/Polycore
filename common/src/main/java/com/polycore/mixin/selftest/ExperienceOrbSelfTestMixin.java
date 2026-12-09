package com.polycore.mixin.selftest;

import net.minecraft.world.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Plays "another mod" that injects into the XP orb merging method Polycore wraps: both changes run, so XP merging
 * must stay on (util/Conflicts, compatible). Does nothing; test runs only.
 */
@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbSelfTestMixin {
    @Inject(method = "scanForMerges", at = @At("HEAD"))
    private void polycore$selfTest(CallbackInfo ci) {}
}
