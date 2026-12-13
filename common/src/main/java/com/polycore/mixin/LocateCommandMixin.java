package com.polycore.mixin;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.polycore.locate.AsyncLocate;
import com.polycore.util.Conflicts;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceOrTagLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.commands.LocateCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.feature.ConfiguredStructureFeature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * /locate searches in the background (locate/AsyncLocate): the same vanilla search, its result shown with vanilla's
 * message once found (1.18.2: without the search time, vanilla shows none). The command itself returns 0 at once
 * instead of the distance. /locatebiome: LocateBiomeCommandMixin.
 */
@Mixin(LocateCommand.class)
abstract class LocateCommandMixin {
    @Shadow @Final private static DynamicCommandExceptionType ERROR_FAILED;

    @Inject(method = "locate", at = @At("HEAD"), cancellable = true)
    private static void polycore$locate(CommandSourceStack source, ResourceOrTagLocationArgument.Result<ConfiguredStructureFeature<?, ?>> name,
            CallbackInfoReturnable<Integer> cir) {
        if (!AsyncLocate.active(Conflicts.Feature.LOCATE_COMMAND)) return;
        ServerLevel level = source.getLevel();
        Registry<ConfiguredStructureFeature<?, ?>> registry = level.registryAccess().registryOrThrow(Registry.CONFIGURED_STRUCTURE_FEATURE_REGISTRY);
        // Same lookup as vanilla's locate
        Optional<? extends HolderSet<ConfiguredStructureFeature<?, ?>>> holders = name.unwrap().map(
                key -> registry.getHolder(key).map(HolderSet::direct), registry::getTag);
        if (holders.isEmpty()) return; // vanilla throws its "invalid structure" error
        HolderSet<ConfiguredStructureFeature<?, ?>> target = holders.get();
        BlockPos from = new BlockPos(source.getPosition());
        AsyncLocate.run(level.getServer(),
                () -> level.getChunkSource().getGenerator().findNearestMapFeature(level, target, from, 100, false),
                (nearest, took) -> {
                    if (nearest == null) fail(source, ERROR_FAILED.create(name.asPrintable()));
                    else LocateCommand.showLocateResult(source, name, from, nearest, "commands.locate.success");
                });
        cir.setReturnValue(0);
    }

    private static void fail(CommandSourceStack source, CommandSyntaxException e) {
        source.sendFailure(ComponentUtils.fromMessage(e.getRawMessage()));
    }
}
