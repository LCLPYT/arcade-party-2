package work.lclpnet.ap2.game.king_of_the_hill

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntityEvent
import net.minecraft.world.entity.ai.behavior.EntityTracker
import net.minecraft.world.entity.ai.memory.MemoryModuleType
import net.minecraft.world.entity.animal.goat.Goat
import net.minecraft.world.level.entity.EntityTypeTest
import work.lclpnet.ap2.game.player.Participants
import java.util.UUID

private const val AGGRO_RANGE = 5.0
private const val GIVE_UP_RANGE = 10.0
private const val WINDUP_TICKS = 20
private const val HOLD_COOLDOWN_TICKS = 100

/**
 * Makes goats charge at every participant that comes near them.
 */
class AggressiveGoats(private val level: ServerLevel, private val participants: Participants) {

    private class Windup(val target: ServerPlayer, var ticks: Int = 0)

    private val windups = mutableMapOf<UUID, Windup>()

    fun tick() {
        val goats = level.getEntities(EntityTypeTest.forClass(Goat::class.java)) { it.isAlive }

        windups.keys.retainAll(goats.mapTo(HashSet()) { it.uuid })
        goats.forEach(::tickGoat)
    }

    private fun tickGoat(goat: Goat) {
        val brain = goat.brain

        // already charging
        if (brain.hasMemoryValue(MemoryModuleType.RAM_TARGET)) return

        // keep the vanilla ram preparation from interfering
        brain.setMemory(MemoryModuleType.RAM_COOLDOWN_TICKS, HOLD_COOLDOWN_TICKS)

        val windup = windups[goat.uuid]

        if (windup == null) {
            val target = findTarget(goat) ?: return

            windups[goat.uuid] = Windup(target)
            level.broadcastEntityEvent(goat, EntityEvent.START_RAM)
            return
        }

        val target = windup.target

        if (!isValidTarget(target) || !goat.closerThan(target, GIVE_UP_RANGE)) {
            windups.remove(goat.uuid)
            level.broadcastEntityEvent(goat, EntityEvent.END_RAM)
            return
        }

        // stand still and face the target
        goat.navigation.stop()
        brain.eraseMemory(MemoryModuleType.WALK_TARGET)
        brain.setMemory(MemoryModuleType.LONG_JUMP_COOLDOWN_TICKS, HOLD_COOLDOWN_TICKS)
        brain.setMemory(MemoryModuleType.LOOK_TARGET, EntityTracker(target, true))

        if (++windup.ticks < WINDUP_TICKS) return

        windups.remove(goat.uuid)
        brain.eraseMemory(MemoryModuleType.RAM_COOLDOWN_TICKS)
        brain.setMemory(MemoryModuleType.RAM_TARGET, target.position())
    }

    private fun findTarget(goat: Goat): ServerPlayer? {
        if (!goat.onGround()) return null

        return participants
            .filter { isValidTarget(it) && goat.closerThan(it, AGGRO_RANGE) && goat.hasLineOfSight(it) }
            .minByOrNull { goat.distanceToSqr(it) }
    }

    private fun isValidTarget(player: ServerPlayer) =
        participants.isParticipating(player) && player.isAlive && player.level() === level
}
