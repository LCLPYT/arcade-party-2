package work.lclpnet.ap2.mode_default.util

import net.minecraft.commands.CommandPermissionLevels
import net.minecraft.server.level.ServerPlayer

fun ServerPlayer.isGameMaster(): Boolean =
    CommandPermissionLevels.LEVEL_GAMEMASTERS.check(level().server.getProfilePermissions(nameAndId()))
