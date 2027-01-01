package work.lclpnet.ap2.dragons

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

private const val GRACE_TICKS = 3

class DodgeTrackerTest {

    private val dodged = mutableListOf<String>()
    private val tracker = DodgeTracker<String, String>(GRACE_TICKS) { dodged.add(it) }

    private fun tick(times: Int) = repeat(times) { tracker.tick() }

    @Test
    fun attackIsDodgedOnceAfterGracePeriod() {
        tracker.start("dragon", "player")
        tick(10)
        tracker.finish("dragon")
        tick(GRACE_TICKS - 1)
        assertEquals(emptyList<String>(), dodged)

        tick(10)
        assertEquals(listOf("player"), dodged)
    }

    @Test
    fun hitDuringAttackIsNotDodged() {
        tracker.start("dragon", "player")
        tracker.hit("dragon", "player")
        tracker.finish("dragon")
        tick(10)

        assertEquals(emptyList<String>(), dodged)
    }

    @Test
    fun hitDuringGracePeriodIsNotDodged() {
        tracker.start("dragon", "player")
        tracker.finish("dragon")
        tick(GRACE_TICKS - 1)
        tracker.hit("dragon", "player")
        tick(10)

        assertEquals(emptyList<String>(), dodged)
    }

    @Test
    fun unrelatedHitsAreIgnored() {
        tracker.start("dragon", "player")
        tracker.hit("dragon", "bystander")
        tracker.hit("otherDragon", "player")
        tracker.finish("dragon")
        tick(GRACE_TICKS)

        assertEquals(listOf("player"), dodged)
    }

    @Test
    fun cancelledAttackIsNotDodged() {
        tracker.start("dragon", "player")
        tracker.cancel("dragon")
        tracker.finish("dragon")
        tick(10)

        assertEquals(emptyList<String>(), dodged)
    }

    @Test
    fun simultaneousAttacksAreCountedSeparately() {
        tracker.start("a", "player")
        tracker.start("b", "player")
        tracker.finish("a")
        tracker.finish("b")
        tick(GRACE_TICKS)

        assertEquals(listOf("player", "player"), dodged)
    }
}
