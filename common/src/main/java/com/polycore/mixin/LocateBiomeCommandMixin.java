package com.polycore.mixin;

import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.polycore.locate.AsyncLocate;
import com.polycore.util.Conflicts;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceOrTagLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.commands.LocateBiomeCommand;
import net.minecraft.server.commands.LocateCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** /locatebiome searches in the background, as /locate does (LocateCommandMixin). */
@Mixin(LocateBiomeCommand.class)
abstract class LocateBiomeCommandMixin {
    @Shadow @Final private static DynamicCommandExceptionType ERROR_BIOME_NOT_FOUND;

    @Inject(method = "locateBiome", at = @At("HEAD"), cancellable = true)
    private static void polycore$locateBiome(CommandSourceStack source, ResourceOrTagLocationArgument.Result<Biome> name,
            CallbackInfoReturnable<Integer> cir) {
        if (!AsyncLocate.active(Conflicts.Feature.LOCATE_COMMAND)) return;
        ServerLevel level = source.getLevel();
        BlockPos from = new BlockPos(source.getPosition());
        AsyncLocate.run(level.getServer(), () -> level.findNearestBiome(name, from, 6400, 8), (nearest, took) -> {
            if (nearest == null) source.sendFailure(ComponentUtils.fromMessage(ERROR_BIOME_NOT_FOUND.create(name.asPrintable()).getRawMessage()));
            else LocateCommand.showLocateResult(source, name, from, nearest, "commands.locatebiome.success");
        });
        cir.setReturnValue(0);
    }
}
