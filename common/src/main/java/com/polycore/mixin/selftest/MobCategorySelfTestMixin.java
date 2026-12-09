package com.polycore.mixin.selftest;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.polycore.util.Hooks;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Plays "another mod" that changes the mob cap Polycore scales (@ModifyReturnValue on the same return): both run,
 * the mob spawn limit stays on (util/Conflicts, compatible). Changes nothing; test runs only.
 */
@Mixin(MobCategory.class)
abstract class MobCategorySelfTestMixin {
    @ModifyReturnValue(method = "getMaxInstancesPerChunk", at = @At("RETURN"))
    private int polycore$selfTest(int max) {
        Hooks.SELF_TEST_RAN.add("ModifyReturnValue");
        return max;
    }
}
