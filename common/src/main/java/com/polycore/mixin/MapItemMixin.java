package com.polycore.mixin;

import com.polycore.locate.AsyncLocate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A treasure map copied before its background search ended gets the target its original got (locate/AsyncLocate). */
@Mixin(MapItem.class)
abstract class MapItemMixin {
    @Inject(method = "inventoryTick", at = @At("HEAD"))
    private void polycore$patchCopy(ItemStack map, ServerLevel level, Entity owner, EquipmentSlot slot, CallbackInfo ci) {
        AsyncLocate.patchCopy(map);
    }
}
