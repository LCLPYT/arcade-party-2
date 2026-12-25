package work.lclpnet.ap2.game.red_light_green_light

import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.block.Blocks
import work.lclpnet.ap2.impl.map.MapUtil
import work.lclpnet.ap2.impl.map.getList
import java.util.*

data class TrafficLight(val red: BlockPos, val yellow: BlockPos, val green: BlockPos) {

    fun set(status: EnumSet<Status>, world: ServerLevel) {
        val off = Blocks.CONCRETE.black.defaultBlockState()

        if (status.contains(Status.RED)) {
            world.setBlockAndUpdate(red, Blocks.CONCRETE.red.defaultBlockState())
        } else {
            world.setBlockAndUpdate(red, off)
        }

        if (status.contains(Status.YELLOW)) {
            world.setBlockAndUpdate(yellow, Blocks.CONCRETE.yellow.defaultBlockState())
        } else {
            world.setBlockAndUpdate(yellow, off)
        }

        if (status.contains(Status.GREEN)) {
            world.setBlockAndUpdate(green, Blocks.CONCRETE.lime.defaultBlockState())
        } else {
            world.setBlockAndUpdate(green, off)
        }
    }

    enum class Status {
        RED, YELLOW, GREEN
    }
}

fun trafficLightFromProps(props: Map<*, *>): TrafficLight {
    val red = MapUtil.readBlockPos(props.getList("red"))
    val yellow = MapUtil.readBlockPos(props.getList("yellow"))
    val green = MapUtil.readBlockPos(props.getList("green"))
    return TrafficLight(red, yellow, green)
}
