package work.lclpnet.ap2.dragons

import net.minecraft.world.phys.Vec3
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DragonBreathTest {

    @Test
    fun particlesArriveAtTarget() {
        val from = Vec3(10.0, 80.0, -5.0)
        val to = Vec3(-6.0, 66.0, 7.0)

        var pos = from
        var velocity = breathVelocity(from, to)

        // same motion as DragonBreathParticle on the client
        repeat(BREATH_TRAVEL_TICKS) {
            pos = pos.add(velocity)
            velocity = velocity.multiply(0.96, 1.0, 0.96)
        }

        assertEquals(0.0, to.distanceTo(pos), 1e-6)
    }
}
