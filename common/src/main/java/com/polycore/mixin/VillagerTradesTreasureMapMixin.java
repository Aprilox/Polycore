package com.polycore.mixin;

import com.polycore.locate.AsyncLocate;
import com.polycore.util.Conflicts;
import java.time.Duration;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cartographer treasure maps search in the background: the offer is made at once with a map that has its id, then,
 * once found, the map gets the same content vanilla gives it (center, zoom, biome preview, target decoration). Nothing
 * found: the offer goes away, as vanilla never made it.
 */
@Mixin(targets = "net.minecraft.world.entity.npc.VillagerTrades$TreasureMapForEmeralds")
abstract class VillagerTradesTreasureMapMixin {
    @Shadow @Final private int emeraldCost;
    @Shadow @Final private TagKey<Structure> destination;
    @Shadow @Final private String displayName;
    @Shadow @Final private Holder<MapDecorationType> destinationType;
    @Shadow @Final private int maxUses;
    @Shadow @Final private int villagerXp;

    @Inject(method = "getOffer", at = @At("HEAD"), cancellable = true)
    private void polycore$getOffer(Entity trader, RandomSource random, CallbackInfoReturnable<MerchantOffer> cir) {
        if (!(trader.level() instanceof ServerLevel level) || !AsyncLocate.active(Conflicts.Feature.TRADE_MAP)) return;
        BlockPos from = trader.blockPosition();
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        MapId id = level.getFreeMapId(); // the id vanilla would give it: nothing else takes one during this call
        map.set(DataComponents.MAP_ID, id);
        map.set(DataComponents.ITEM_NAME, Component.translatable(displayName));
        MerchantOffer offer = new MerchantOffer(new ItemCost(Items.EMERALD, emeraldCost), Optional.of(new ItemCost(Items.COMPASS)), map, maxUses, villagerXp, 0.2F);
        TagKey<Structure> target = destination;
        BiConsumer<BlockPos, Duration> done = (found, took) -> {
            if (found == null) {
                // shortcut: vanilla would have drawn another trade in that slot; the cartographer has one trade less.
                if (trader instanceof AbstractVillager merchant) merchant.getOffers().remove(offer);
                map.setCount(0);
            } else {
                level.setMapData(id, MapItemSavedData.createFresh(found.getX(), found.getZ(), (byte) 2, true, true, level.dimension()));
                MapItem.renderBiomePreviewMap(level, map);
                MapItemSavedData.addTargetDecoration(map, found, "+", destinationType);
                AsyncLocate.filled(id, map.get(DataComponents.MAP_DECORATIONS));
            }
        };
        // World closed before the end: as if nothing was found, rather than a map (or a paid trade) blank for good.
        AsyncLocate.run(level.getServer(), () -> level.findNearestMapStructure(target, from, 100, true), done,
                () -> done.accept(null, Duration.ZERO));
        cir.setReturnValue(offer);
    }
}
