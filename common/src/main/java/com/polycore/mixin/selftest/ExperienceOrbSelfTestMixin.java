package com.polycore.mixin.selftest;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.polycore.util.Hooks;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Plays "another mod" that injects into the XP orb merging method Polycore wraps (@Inject at its start, and
 * @ModifyExpressionValue on the very call Polycore wraps): both changes run, so XP merging must stay on
 * (util/Conflicts, compatible). Changes nothing; test runs only.
 */
@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbSelfTestMixin {
    @Inject(method = "scanForEntities", at = @At("HEAD"))
    private void polycore$selfTest(CallbackInfo ci) {
        Hooks.SELF_TEST_RAN.add("Inject");
    }

    @ModifyExpressionValue(method = "scanForEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(D)Lnet/minecraft/world/phys/AABB;"))
    private AABB polycore$selfTestValue(AABB box) {
        Hooks.SELF_TEST_RAN.add("ModifyExpressionValue");
        return box;
    }
}
