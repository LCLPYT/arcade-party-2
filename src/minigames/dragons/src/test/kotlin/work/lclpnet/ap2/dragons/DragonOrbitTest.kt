package work.lclpnet.ap2.dragons

import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import work.lclpnet.gaco.ds.BlockBox
import kotlin.math.sqrt

class DragonOrbitTest {

    private val orbit = DragonOrbit(centerX = 100.0, centerZ = -50.0, radius = 30.0, altitude = 80.0)

    @Test
    fun nextTargetLeadsAheadOnCircle() {
        val from = Vec3(110.0, 64.0, -50.0)
        val offset = 30.0 * sqrt(0.5)

        assertVec(Vec3(100 + offset, 85.0, -50 + offset), orbit.nextTarget(from, true, 5.0))
        assertVec(Vec3(100 + offset, 80.0, -50 - offset), orbit.nextTarget(from, false, 0.0))
    }

    @Test
    fun usesMapBoundsForCircleAndSpawnForAltitude() {
        val spawn = Vec3(0.0, 90.0, 0.0)
        val result = DragonOrbit.of(BlockBox(100, 0, 200, 179, 100, 239), spawn)

        assertEquals(DragonOrbit(139.5, 219.5, 40.0, 90.0), result)
    }

    @Test
    fun smallMapsUseMinimumRadius() {
        val result = DragonOrbit.of(BlockBox(0, 0, 0, 9, 9, 9), Vec3.ZERO)

        assertEquals(24.0, result.radius)
    }

    private fun assertVec(expected: Vec3, actual: Vec3) {
        assertEquals(0.0, expected.distanceTo(actual), 1e-6)
    }
}
