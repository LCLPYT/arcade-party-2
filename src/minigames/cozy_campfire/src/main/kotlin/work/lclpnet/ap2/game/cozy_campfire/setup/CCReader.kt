package work.lclpnet.ap2.game.cozy_campfire.setup

import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import org.slf4j.Logger
import work.lclpnet.ap2.game.team.Team
import work.lclpnet.ap2.impl.map.MapUtil
import work.lclpnet.ap2.impl.map.getList
import work.lclpnet.ap2.impl.map.getMap
import work.lclpnet.ap2.impl.map.getString
import work.lclpnet.ap2.impl.map.optList
import work.lclpnet.ap2.impl.map.optString
import work.lclpnet.gaco.ds.BlockBox
import work.lclpnet.game.map.GameMap
import work.lclpnet.kibu.schematic.FabricBlockStateAdapter
import work.lclpnet.kibu.schematic.SchematicFormats
import work.lclpnet.kibu.structure.BlockStructure
import work.lclpnet.kibu.world.mixin.MinecraftServerAccessor
import java.io.IOException
import java.nio.file.Files
import java.util.*
import java.util.concurrent.CompletableFuture

class CCReader(
    private val map: GameMap,
    private val world: ServerLevel,
    private val logger: Logger
) {

    fun readBases(teams: Set<Team>): CompletableFuture<Map<Team, CCBase>> =
        CompletableFuture.supplyAsync { readBasesSync(teams) }

    private fun readBasesSync(teams: Set<Team>): Map<Team, CCBase> {
        val server = checkNotNull(world.server)
        val session = (server as MinecraftServerAccessor).storageSource
        val storage = session.getDimensionPath(world.dimension())
        val schematicsDir = storage.resolve("schematics")

        val basesProps = map.properties.getMap("bases")
        val bases = mutableMapOf<Team, CCBase>()

        for (team in teams) {
            val id = team.key.id
            val mapId = map.id

            if (id !in basesProps) {
                logger.error("No base configured for team {} in map {}", id, mapId)
                continue
            }

            val base = readBase(basesProps.getMap(id), id, mapId, schematicsDir) ?: continue
            bases[team] = base
        }

        return bases
    }

    private fun readBase(props: Map<*, *>, teamId: String, mapId: String, schematicsDir: java.nio.file.Path): CCBase? {
        if ("bounds" !in props) {
            logger.error("Base of team {} in map {} does not contain property 'bounds'", teamId, mapId)
            return null
        }

        val boundsList = props.getList("bounds")
        val bounds = mutableListOf<BlockBox>()

        for (entry in boundsList) {
            if (entry !is List<*>) continue
            bounds.add(MapUtil.readBox(entry))
        }

        if ("campfire" !in props) {
            logger.error("Base of team {} in map {} does not contain property 'campfire'", teamId, mapId)
            return null
        }

        val campfirePos: BlockPos = MapUtil.readBlockPos(props.getList("campfire"))

        if ("entity" !in props) {
            logger.error("Base of team {} in map {} does not contain property 'entity'", teamId, mapId)
            return null
        }

        val entityUuid: UUID = UUID.fromString(props.getString("entity"))

        val doorPosTuple = props.optList("door-pos")
        val doorPos: BlockPos? = doorPosTuple?.let { MapUtil.readBlockPos(it) }

        val doorSchem = readDoor(props, schematicsDir)

        return CCBase(bounds, campfirePos, entityUuid, doorSchem, doorPos)
    }

    private fun readDoor(props: Map<*, *>, schematicsDir: java.nio.file.Path): BlockStructure? {
        val name = props.optString("door-schematic")?.takeIf { it.isNotEmpty() } ?: return null
        val path = schematicsDir.resolve("$name.schem")

        return try {
            Files.newInputStream(path).use { input ->
                SchematicFormats.SPONGE_V2.reader().read(input, FabricBlockStateAdapter.getInstance())
            }
        } catch (e: IOException) {
            logger.error("Failed to read schematic {}", path, e)
            null
        }
    }
}
