package work.lclpnet.ap2.impl.util

import it.unimi.dsi.fastutil.ints.IntList
import net.minecraft.core.component.DataComponents
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.util.Mth
import net.minecraft.world.entity.projectile.FireworkRocketEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.FireworkExplosion
import net.minecraft.world.item.component.Fireworks
import net.minecraft.world.level.levelgen.Heightmap
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.inWholeTicks
import work.lclpnet.ap2.ext.random
import work.lclpnet.ap2.impl.util.ColorUtil.getRandomHsvColor
import work.lclpnet.kibu.access.entity.FireworkEntityAccess
import work.lclpnet.kibu.scheduler.api.TaskHandle
import work.lclpnet.kibu.scheduler.api.TaskScheduler
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.Duration

class Fireworks(
    private val world: ServerLevel,
    private val basePosition: Vec3,
    private val radius: Double,
    private val random: Random,
) {

    fun startFireworks(
        scheduler: TaskScheduler,
        duration: Duration,
        minDelay: Duration,
        maxDelay: Duration,
    ): Handle {
        fun randomDelay() = minDelay + (minDelay..maxDelay).random(random)

        var t = 0
        var nextFirework = randomDelay().inWholeTicks

        val task = scheduler.interval(1) { task ->
            if (nextFirework-- <= 0) {
                nextFirework = randomDelay().inWholeTicks

                spawnFirework()
            }

            if (++t >= duration.inWholeTicks) {
                task.cancel()
            }
        }

        val handle = Handle(task)

        task.whenComplete {
            handle.actions.forEach { it() }
        }

        return handle
    }

    fun spawnFirework() {
        val angle = random.nextDouble() * Math.PI * 2
        val x = basePosition.x + cos(angle) * radius
        val z = basePosition.z + sin(angle) * radius

        val topY = world.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z))

        val rocket = ItemStack(Items.FIREWORK_ROCKET)
        rocket.set(DataComponents.FIREWORKS, Fireworks(1, randomExplosions()))

        val firework = FireworkRocketEntity(world, x, (topY + 3).toDouble(), z, rocket)
        world.addFreshEntity(firework)
    }

    fun randomExplosions(): List<FireworkExplosion> {
        val type = FireworkExplosion.Shape.entries.random(random)

        val colors = randomColors()
        val fadeColors = randomColors()

        val trail = random.nextDouble() <= TRAIL_CHANCE
        val twinkle = random.nextDouble() <= TWINKLE_CHANCE

        val explosion = FireworkExplosion(type, colors, fadeColors, trail, twinkle)
        return listOf(explosion)
    }

    private fun randomColors(): IntList {
        val amount = (MIN_COLORS..MAX_COLORS).random()
        val colors = IntArray(amount)

        for (i in 0..<amount) {
            colors[i] = getRandomHsvColor(random)
        }

        return IntList.of(*colors)
    }

    class Handle(private val task: TaskHandle) {
        val actions = mutableListOf<() -> Unit>()

        fun whenDone(action: () -> Unit) {
            actions.add(action)
        }

        fun stop() {
            task.cancel()
        }
    }

    companion object {
        private const val TRAIL_CHANCE = 0.75
        private const val TWINKLE_CHANCE = 0.35

        private const val MIN_COLORS = 1
        private const val MAX_COLORS = 3

        fun spawnGoalFirework(player: ServerPlayer) {
            val explosion = FireworkExplosion(
                FireworkExplosion.Shape.LARGE_BALL,
                IntList.of(0x20FF4D),
                IntList.of(0x1E7220),
                false,
                true
            )

            val rocket = ItemStack(Items.FIREWORK_ROCKET)
            rocket.set(DataComponents.FIREWORKS, Fireworks(1, listOf(explosion)))

            val world = player.level()
            val firework = FireworkRocketEntity(world, player.x, player.y, player.z, rocket)
            world.addFreshEntity(firework)

            FireworkEntityAccess.explode(firework)
        }
    }
}
