package com.polycore.mixin;

import com.polycore.locate.AsyncLocate;
import com.polycore.util.Conflicts;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An eye of ender searches for its stronghold in the background, then flies from where it was thrown, exactly as
 * vanilla's, and only then is used up. Nothing found: nothing happens, as in vanilla.
 */
@Mixin(EnderEyeItem.class)
abstract class EnderEyeItemMixin {
    @Inject(method = "use", cancellable = true, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;"
            + "findNearestMapStructure(Lnet/minecraft/tags/TagKey;Lnet/minecraft/core/BlockPos;IZ)Lnet/minecraft/core/BlockPos;"))
    private void polycore$use(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (!(level instanceof ServerLevel serverLevel) || !AsyncLocate.active(Conflicts.Feature.ENDER_EYE)) return;
        ItemStack stack = player.getItemInHand(hand);
        Item self = (Item) (Object) this;
        BlockPos from = player.blockPosition();
        double x = player.getX(), y = player.getY(0.5), z = player.getZ(), feet = player.getY();
        AsyncLocate.run(serverLevel.getServer(),
                () -> serverLevel.findNearestMapStructure(StructureTags.EYE_OF_ENDER_LOCATED, from, 100, false),
                (found, took) -> {
                    // The eye already thrown away (moved, dropped) or its player gone: nothing to throw.
                    if (found == null || stack.isEmpty() || player.isRemoved()) return;
                    EyeOfEnder eye = new EyeOfEnder(level, x, y, z);
                    eye.setItem(stack);
                    eye.signalTo(found);
                    level.gameEvent(GameEvent.PROJECTILE_SHOOT, eye.position(), GameEvent.Context.of(player));
                    level.addFreshEntity(eye);
                    if (player instanceof ServerPlayer serverPlayer) CriteriaTriggers.USED_ENDER_EYE.trigger(serverPlayer, found);
                    level.playSound(null, x, feet, z, SoundEvents.ENDER_EYE_LAUNCH, SoundSource.NEUTRAL, 0.5F,
                            0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
                    level.levelEvent(null, 1003, from, 0);
                    if (!player.getAbilities().instabuild) stack.shrink(1);
                    player.awardStat(Stats.ITEM_USED.get(self));
                    player.swing(hand, true);
                });
        // What vanilla returns before it knows (its "nothing found" answer); the swing comes with the throw.
        cir.setReturnValue(InteractionResultHolder.consume(stack));
    }
}
