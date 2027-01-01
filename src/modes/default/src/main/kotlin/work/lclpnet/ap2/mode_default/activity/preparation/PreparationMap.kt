package work.lclpnet.ap2.mode_default.activity.preparation

import net.minecraft.server.level.ServerLevel
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.impl.map.MapFacade
import work.lclpnet.game.api.LevelOptions
import work.lclpnet.game.map.GameMap

suspend fun openPreparationMap(mapFacade: MapFacade): Pair<ServerLevel, GameMap> =
    mapFacade.openMap("${ApConstants.ID}/preparation", LevelOptions.REUSABLE)
