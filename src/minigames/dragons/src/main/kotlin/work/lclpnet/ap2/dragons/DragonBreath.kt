package work.lclpnet.ap2.dragons

import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.particles.PowerParticleOption
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.AreaEffectCloud
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.inWholeTicks
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.seconds

const val BREATH_TRAVEL_TICKS = 12
/** Horizontal velocity multiplier that the client applies to dragon breath particles each tick. */
private const val PARTICLE_FRICTION = 0.96
private const val PARTICLES_PER_TICK = 12
private const val MOUTH_SPREAD = 0.5
private val CLOUD_DURATION = 5.seconds
private const val CLOUD_POTION_SCALE = 0.25f

class DragonBreath(
    private val level: ServerLevel,
    private val random: Random,
) {
    private val pendingClouds = mutableListOf<PendingCloud>()

    /** Spawns the scheduled clouds, once the breath had time to reach the ground. */
    fun tick() {
        pendingClouds.removeIf { cloud ->
            if (--cloud.remainingTicks > 0) return@removeIf false

            spawnCloud(cloud)
            true
        }
    }

    fun playSound(dragon: EnderDragon) {
        val pitch = 0.8f + random.nextFloat() * 0.3f

        level.playSound(null, dragon.x, dragon.y, dragon.z, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 2.5f, pitch)
    }

    /** Emits one tick of breath from the mouth of the dragon, which spreads over the given radius around the impact. */
    fun spray(dragon: EnderDragon, impact: Vec3, radius: Float) {
        val head = dragon.head
        val mouth = Vec3(head.x, head.getY(0.5), head.z)
        val particle = PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1f)

        dragon.level().playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 1f, 1.7f)

        repeat(PARTICLES_PER_TICK) {
            val angle = random.nextDouble() * 2 * PI
            val distance = sqrt(random.nextDouble()) * radius

            val velocity = breathVelocity(
                mouth,
                impact.add(cos(angle) * distance, 0.0, sin(angle) * distance)
            )

            level.sendParticles(
                particle, true, false,
                mouth.x + random.nextGaussian() * MOUTH_SPREAD,
                mouth.y + random.nextGaussian() * MOUTH_SPREAD,
                mouth.z + random.nextGaussian() * MOUTH_SPREAD,
                0,  // count = 0 means offset is the velocity
                velocity.x, velocity.y, velocity.z,
                1.0
            )
        }
    }

    /** Creates a damaging cloud when breath that is sprayed now arrives, so that it never comes without a warning. */
    fun scheduleCloud(dragon: EnderDragon, impact: Vec3, radius: Float) {
        pendingClouds.add(PendingCloud(dragon, impact, radius, BREATH_TRAVEL_TICKS))
    }

    private fun spawnCloud(pending: PendingCloud) {
        val impact = pending.impact
        val cloud = AreaEffectCloud(level, impact.x, impact.y, impact.z)

        cloud.owner = pending.dragon
        cloud.radius = pending.radius
        cloud.duration = CLOUD_DURATION.inWholeTicks.toInt()
        cloud.waitTime = 0
        cloud.setCustomParticle(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1f))
        cloud.setPotionDurationScale(CLOUD_POTION_SCALE)
        cloud.addEffect(MobEffectInstance(MobEffects.INSTANT_DAMAGE))

        level.addFreshEntity(cloud)
    }

    private class PendingCloud(
        val dragon: EnderDragon,
        val impact: Vec3,
        val radius: Float,
        var remainingTicks: Int,
    )
}

/**
 * @return The initial velocity with which a dragon breath particle arrives after [BREATH_TRAVEL_TICKS].
 */
internal fun breathVelocity(from: Vec3, to: Vec3): Vec3 {
    val delta = to.subtract(from)

    // only the horizontal motion is slowed down by friction
    val horizontal = (1 - PARTICLE_FRICTION) / (1 - PARTICLE_FRICTION.pow(BREATH_TRAVEL_TICKS))

    return Vec3(delta.x * horizontal, delta.y / BREATH_TRAVEL_TICKS, delta.z * horizontal)
}
