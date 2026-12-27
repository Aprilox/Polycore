package com.polycore.mixin;

import com.polycore.locate.AsyncLocate;
import com.polycore.util.Conflicts;
import java.time.Duration;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.ExplorationMapFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Treasure maps of chests and of cartographers (26.1 trades run this same function) search in the background. The empty
 * map becomes at once a filled map with its id (vanilla's next trade filter drops a map without one), then, once found,
 * gets the same content vanilla gives it: center, zoom, biome preview and target decoration. Nothing found: the map goes
 * away (shortcut: vanilla left a blank map in a chest; here the chest has one item less).
 */
@Mixin(ExplorationMapFunction.class)
abstract class ExplorationMapFunctionMixin {
    @Shadow @Final private TagKey<Structure> destination;
    @Shadow @Final private Holder<MapDecorationType> mapDecoration;
    @Shadow @Final private byte zoom;
    @Shadow @Final private int searchRadius;
    @Shadow @Final private boolean skipKnownStructures;

    @Inject(method = "run", at = @At("HEAD"), cancellable = true)
    private void polycore$run(ItemStack stack, LootContext context, CallbackInfoReturnable<ItemStack> cir) {
        if (!stack.is(Items.MAP)) return;
        Vec3 origin = context.getOptionalParameter(LootContextParams.ORIGIN);
        if (origin == null) return;
        Entity self = context.getOptionalParameter(LootContextParams.THIS_ENTITY);
        AbstractVillager merchant = self instanceof AbstractVillager v ? v : null;
        if (!AsyncLocate.active(merchant != null ? Conflicts.Feature.TRADE_MAP : Conflicts.Feature.TREASURE_MAP)) return;
        ServerLevel level = context.getLevel();
        BlockPos from = BlockPos.containing(origin);
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        MapId id = level.getFreeMapId(); // the id vanilla would give it: nothing else takes one during this call
        map.set(DataComponents.MAP_ID, id);
        TagKey<Structure> target = destination;
        int radius = searchRadius;
        boolean skip = skipKnownStructures;
        BiConsumer<BlockPos, Duration> done = (found, took) -> {
            if (found == null) {
                // shortcut: vanilla would have drawn another trade in that slot; the cartographer has one trade less.
                if (merchant != null) merchant.getOffers().removeIf(o -> o.getResult() == map);
                map.setCount(0);
            } else {
                level.setMapData(id, MapItemSavedData.createFresh(found.getX(), found.getZ(), zoom, true, true, level.dimension()));
                MapItem.renderBiomePreviewMap(level, map);
                MapItemSavedData.addTargetDecoration(map, found, "+", mapDecoration);
                AsyncLocate.filled(id, map.get(DataComponents.MAP_DECORATIONS));
            }
            // The chest may have been saved before its map was filled: save it again.
            LevelChunk chunk = merchant == null ? level.getChunkSource().getChunkNow(from.getX() >> 4, from.getZ() >> 4) : null;
            if (chunk != null) chunk.markUnsaved();
        };
        // World closed before the end: as if nothing was found, rather than a map (or a paid trade) blank for good.
        AsyncLocate.run(level.getServer(), () -> level.findNearestMapStructure(target, from, radius, skip), done,
                () -> done.accept(null, Duration.ZERO));
        cir.setReturnValue(map);
    }
}
