package work.lclpnet.ap2.game.apocalypse_survival.util

import net.minecraft.server.level.ServerLevel
import work.lclpnet.ap2.impl.map.MapUtil
import work.lclpnet.ap2.impl.map.getList
import work.lclpnet.ap2.impl.map.getMap
import work.lclpnet.ap2.impl.map.getNumber
import work.lclpnet.game.map.GameMap
import java.util.*

class AsSetup(
    private val map: GameMap,
    private val world: ServerLevel,
    private val random: Random,
    private val targetManager: TargetManager
) {

    fun readSpawners(): List<MonsterSpawner> {
        val array = map.properties.getList("spawners")

        return array.filterIsInstance<Map<*, *>>().map { createSpawner(it) }
    }

    private fun createSpawner(props: Map<*, *>): MonsterSpawner {
        val stage = props.getMap("stage")
        val blockShape = MapUtil.readShape(stage)

        val minSpawnTicks = props.getNumber("min-spawn-ticks").toInt()
        val maxSpawnTicks = props.getNumber("max-spawn-ticks").toInt()

        return MonsterSpawner(world, blockShape, random, targetManager, minSpawnTicks, maxSpawnTicks)
    }
}
