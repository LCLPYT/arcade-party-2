package work.lclpnet.ap2.game.speed_builders.data

import net.minecraft.core.BlockPos
import work.lclpnet.ap2.impl.map.MapUtil
import work.lclpnet.ap2.impl.map.getList
import work.lclpnet.ap2.impl.map.getNumber
import work.lclpnet.ap2.impl.map.getString
import work.lclpnet.gaco.ds.BlockBox

data class SbIslandData(val id: String, val spawn: BlockPos, val yaw: Float, val buildArea: BlockBox)

@Throws(IllegalArgumentException::class)
fun sbIslandDataFromProps(props: Map<*, *>): SbIslandData {
    val id = props.getString("id")

    val spawn = MapUtil.readBlockPos(props.getList("spawn"))

    val yaw = if ("yaw" in props) MapUtil.readAngle(props.getNumber("yaw")) else 0f

    val buildArea = MapUtil.readBox(props.getList("build-area"))

    return SbIslandData(id, spawn, yaw, buildArea)
}
