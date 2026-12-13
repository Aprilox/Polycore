package com.polycore.util;

import com.polycore.config.PolyConfig;
import com.mojang.serialization.MapCodec;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Who can see and change what.
 * <ul>
 *   <li>Singleplayer host (your own world, even without cheats): full access.</li>
 *   <li>Operators (level 2+): full access.</li>
 *   <li>Everyone else: read-only, if the server allows it (permissions.allowNonOpView).</li>
 * </ul>
 */
public final class Permissions {
    private Permissions() {}

    public static boolean isOwner(ServerPlayer p) {
        return p.level().getServer().isSingleplayerOwner(p.nameAndId());
    }

    public static boolean canEdit(ServerPlayer p) {
        return isOwner(p) || p.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
    }

    public static boolean canView(ServerPlayer p) {
        return canEdit(p) || PolyConfig.get().allowNonOpView;
    }

    /** The running server, for the command checks below; set by Polycore.onServerTickStart. */
    public static volatile @Nullable MinecraftServer server;

    /** Requirement of the /polycore commands that show things (26.4 command nodes only take a PermissionProviderCheck). */
    public static final PermissionProviderCheck<CommandSourceStack> VIEW_COMMAND = Commands.hasPermission(CommandCheck.VIEW);
    /** Requirement of the /polycore commands that change things. */
    public static final PermissionProviderCheck<CommandSourceStack> EDIT_COMMAND = Commands.hasPermission(CommandCheck.EDIT);

    /**
     * 26.4 command checks see the permission set, not the player: the singleplayer host passes while the world is not open
     * to LAN (they are then the only player); open to LAN, only operators do (the menu still checks the player itself).
     */
    private enum CommandCheck implements PermissionCheck {
        VIEW, EDIT;

        @Override
        public boolean check(PermissionSet permissions) {
            if (this == VIEW && PolyConfig.get().allowNonOpView) return true;
            MinecraftServer s = server;
            return permissions.hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)
                    || s != null && !s.isDedicatedServer() && !s.isPublished();
        }

        // shortcut: no registered check type, so vanilla's command report (data generator) cannot serialize these nodes; register one if it is ever needed.
        @Override
        public MapCodec<? extends PermissionCheck> codec() {
            return MapCodec.unit(this);
        }
    }
}
