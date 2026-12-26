package work.lclpnet.ap2.game.fine_tuning

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import net.minecraft.core.BlockPos
import net.minecraft.core.Vec3i
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.DyeColor
import net.minecraft.world.level.block.entity.BlockEntityTypes
import net.minecraft.world.level.block.entity.SignText
import net.minecraft.world.level.block.entity.SignTextSlot
import org.slf4j.Logger
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.ap2.impl.map.MapUtil
import work.lclpnet.ap2.impl.map.getList
import work.lclpnet.ap2.impl.util.world.StackedRoomGenerator
import work.lclpnet.ap2.util.MinecraftDispatcher
import work.lclpnet.game.map.GameMap
import work.lclpnet.kibu.structure.BlockStructure
import java.util.*

class FineTuningSetup(
    private val gameHandle: MiniGameHandle,
    private val map: GameMap,
    private val world: ServerLevel
) {
    val rooms = HashMap<UUID, FineTuningRoom>()

    suspend fun createRooms() {
        val generator = StackedRoomGenerator(world, map, StackedRoomGenerator.Coordinates.RELATIVE, ::createRoom)

        try {
            val result = generator.generate(gameHandle.participants)
            rooms.putAll(result.rooms)

            withContext(MinecraftDispatcher(world.server)) {
                setupRooms()
            }
        } catch (err: Throwable) {
            if (err is CancellationException) throw err

            gameHandle.logger.error("Failed to create rooms", err)
        }
    }

    private fun setupRooms() {
        val testSignRelPos = MapUtil.readBlockPos(map.properties.getList("test-sign"))
        val participants = gameHandle.participants
        val testMsg = gameHandle.translations.translateText("test")

        for ((uuid, room) in rooms) {
            val player: ServerPlayer = participants.getParticipant(uuid) ?: continue
            val testSignPos = room.pos.offset(testSignRelPos)
            val sign = world.getBlockEntity(testSignPos, BlockEntityTypes.SIGN).orElse(null) ?: continue

            val lines = listOf(Component.empty(), testMsg.translateFor(player), Component.literal("▶"), Component.empty())
            sign.setText(SignText(lines, lines, DyeColor.BLUE, false), SignTextSlot.FRONT)

            room.testSignPos = testSignPos
        }
    }

    private fun createRoom(pos: BlockPos, spawn: BlockPos, spawnYaw: Float, @Suppress("UNUSED_PARAMETER") structure: BlockStructure): FineTuningRoom {
        return FineTuningRoom(pos, spawn, spawnYaw)
    }

    fun teleportParticipants(noteBlockLocations: Array<out Vec3i>) {
        for (player in gameHandle.participants) {
            val room = rooms[player.uuid] ?: continue
            room.setNoteBlocks(noteBlockLocations)
            room.teleport(player, world)
        }
    }

    companion object {
        fun readNoteBlockLocations(noteBlockLocations: List<*>, logger: Logger): Array<BlockPos> {
            if (noteBlockLocations.isEmpty()) throw IllegalStateException("There must be at least one note block configured")

            val locations = mutableListOf<BlockPos>()

            for (obj in noteBlockLocations) {
                if (obj !is List<*>) {
                    logger.warn("Invalid note block location entry of type {}", obj?.javaClass?.simpleName)
                    continue
                }
                locations.add(MapUtil.readBlockPos(obj))
            }

            return locations.toTypedArray()
        }
    }
}
