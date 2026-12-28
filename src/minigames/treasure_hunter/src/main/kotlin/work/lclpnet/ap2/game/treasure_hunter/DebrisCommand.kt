package work.lclpnet.ap2.game.treasure_hunter

import com.mojang.brigadier.context.CommandContext
import net.minecraft.commands.CommandPermissionLevels
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.world.level.block.Blocks
import work.lclpnet.ap2.impl.util.math.MathUtil.randomUnitVec3d
import work.lclpnet.gaco.core.util.ThreadUtil.executeOn
import work.lclpnet.gaco.scene.Scene
import work.lclpnet.kibu.cmd.type.CommandRegistrar
import work.lclpnet.kibu.cmd.type.KibuCommand
import work.lclpnet.kibu.physics.impl.bullet.math.Convert.toBullet
import work.lclpnet.kibu.physics.impl.bullet.thread.PhysicsThread
import java.util.*

private const val DEBRIS_MIN_UP_SPEED = 8.0
private const val DEBRIS_MAX_UP_SPEED = 13.0
private const val DEBRIS_MIN_OUT_SPEED = 2.0
private const val DEBRIS_MAX_OUT_SPEED = 5.0

class DebrisCommand(
    val scene: Scene,
    val random: Random,
) : KibuCommand {

    override fun register(registrar: CommandRegistrar) {
        registrar.registerCommand(Commands.literal("ap2:debris")
            .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
            .executes(::spawnDebris))
    }

    private fun spawnDebris(ctx: CommandContext<CommandSourceStack>): Int {
        val player = ctx.source.playerOrException

        val pos = player.eyePosition

        // always launch upwards, as blocks below the center would get stuck in the ground otherwise
        val velocity = player.lookAngle
            .scale(random.nextDouble(DEBRIS_MIN_OUT_SPEED, DEBRIS_MAX_OUT_SPEED))
            .add(0.0, random.nextDouble(DEBRIS_MIN_UP_SPEED, DEBRIS_MAX_UP_SPEED), 0.0)

        val restSeconds = random.nextDouble(DEBRIS_MIN_REST_SECONDS, DEBRIS_MAX_REST_SECONDS)

        val level = player.level()

        executeOn(PhysicsThread.get(level)) {
            val obj = DebrisBlock(scene, Blocks.SAND.defaultBlockState(), level, restSeconds)

            obj.position.set(pos.x, pos.y, pos.z)

            obj.rigidBody.setPhysicsLocation(toBullet(pos))
            obj.rigidBody.setLinearVelocity(toBullet(velocity))
            obj.rigidBody.setAngularVelocity(toBullet(randomUnitVec3d(random).scale(3.0)))

            scene.add(obj)
        }

        return 1
    }
}