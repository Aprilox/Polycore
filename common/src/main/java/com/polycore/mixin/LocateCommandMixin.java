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
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * /locate structure and /locate biome search in the background (locate/AsyncLocate): the same vanilla search, its
 * result shown with vanilla's message once found (1.19.2: without the search time, vanilla shows none). The command itself returns 0 at once instead of the distance.
 */
@Mixin(LocateCommand.class)
abstract class LocateCommandMixin {
    @Shadow @Final private static DynamicCommandExceptionType ERROR_STRUCTURE_NOT_FOUND;
    @Shadow @Final private static DynamicCommandExceptionType ERROR_BIOME_NOT_FOUND;

    @Shadow
    private static Optional<? extends HolderSet.ListBacked<Structure>> getHolders(
            ResourceOrTagLocationArgument.Result<Structure> resourceOrTag, Registry<Structure> registry) {
        throw new AssertionError();
    }

    @Inject(method = "locateStructure", at = @At("HEAD"), cancellable = true)
    private static void polycore$locateStructure(CommandSourceStack source, ResourceOrTagLocationArgument.Result<Structure> name,
            CallbackInfoReturnable<Integer> cir) {
        if (!AsyncLocate.active(Conflicts.Feature.LOCATE_COMMAND)) return;
        ServerLevel level = source.getLevel();
        Optional<? extends HolderSet.ListBacked<Structure>> holders = getHolders(name, level.registryAccess().registryOrThrow(Registry.STRUCTURE_REGISTRY));
        if (holders.isEmpty()) return; // vanilla throws its "invalid structure" error
        HolderSet<Structure> target = holders.get();
        BlockPos from = new BlockPos(source.getPosition());
        AsyncLocate.run(level.getServer(),
                () -> level.getChunkSource().getGenerator().findNearestMapStructure(level, target, from, 100, false),
                (nearest, took) -> {
                    if (nearest == null) fail(source, ERROR_STRUCTURE_NOT_FOUND.create(name.asPrintable()));
                    else LocateCommand.showLocateResult(source, name, from, nearest, "commands.locate.structure.success", false);
                });
        cir.setReturnValue(0);
    }

    @Inject(method = "locateBiome", at = @At("HEAD"), cancellable = true)
    private static void polycore$locateBiome(CommandSourceStack source, ResourceOrTagLocationArgument.Result<Biome> name,
            CallbackInfoReturnable<Integer> cir) {
        if (!AsyncLocate.active(Conflicts.Feature.LOCATE_COMMAND)) return;
        ServerLevel level = source.getLevel();
        BlockPos from = new BlockPos(source.getPosition());
        AsyncLocate.run(level.getServer(),
                () -> level.findClosestBiome3d(name, from, 6400, 32, 64),
                (nearest, took) -> {
                    if (nearest == null) fail(source, ERROR_BIOME_NOT_FOUND.create(name.asPrintable()));
                    else LocateCommand.showLocateResult(source, name, from, nearest, "commands.locate.biome.success", true);
                });
        cir.setReturnValue(0);
    }

    private static void fail(CommandSourceStack source, CommandSyntaxException e) {
        source.sendFailure(ComponentUtils.fromMessage(e.getRawMessage()));
    }
}
