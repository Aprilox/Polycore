package com.polycore.mixin;

import com.polycore.locate.AsyncLocate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A treasure map copied before its background search ended gets the target its original got (locate/AsyncLocate). */
@Mixin(MapItem.class)
abstract class MapItemMixin {
    @Inject(method = "inventoryTick", at = @At("HEAD"))
    private void polycore$patchCopy(ItemStack map, Level level, Entity owner, int slot, boolean selected, CallbackInfo ci) {
        if (!level.isClientSide) AsyncLocate.patchCopy(map);
    }
}
