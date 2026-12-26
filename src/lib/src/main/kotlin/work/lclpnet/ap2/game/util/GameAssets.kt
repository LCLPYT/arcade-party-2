package work.lclpnet.ap2.game.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.game.map.GameMap
import work.lclpnet.kibu.schematic.FabricBlockStateAdapter
import work.lclpnet.kibu.schematic.SchematicFormats
import work.lclpnet.kibu.structure.BlockStructure

/** Reads a schematic file from the asset of the given map. */
suspend fun MiniGameHandle.schematic(map: GameMap, file: String): BlockStructure = withContext(Dispatchers.IO) {
    mapFacade.openFile(map, file).use { input ->
        SchematicFormats.SPONGE_V2.reader().read(input, FabricBlockStateAdapter.getInstance())
    }
}
