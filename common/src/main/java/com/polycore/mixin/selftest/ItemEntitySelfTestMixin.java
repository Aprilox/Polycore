package com.polycore.mixin.selftest;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.polycore.util.Hooks;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Plays "another mod" that injects into every ItemEntity method ("*"), but only where an item is picked up, which
 * none of the item merging methods do: this must not count as a conflict. Also wraps the very call Polycore wraps in
 * mergeWithNeighbours (@WrapOperation, chained): both run, item merging stays on. Changes nothing; test runs only.
 */
@Mixin(ItemEntity.class)
abstract class ItemEntitySelfTestMixin {
    @Inject(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;take(Lnet/minecraft/world/entity/Entity;I)V"))
    private void polycore$selfTest(Player player, CallbackInfo ci) {}

    @WrapOperation(method = "mergeWithNeighbours", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;"))
    private AABB polycore$selfTestWrap(AABB box, double x, double y, double z, Operation<AABB> original) {
        Hooks.SELF_TEST_RAN.add("WrapOperation");
        return original.call(box, x, y, z);
    }
}
