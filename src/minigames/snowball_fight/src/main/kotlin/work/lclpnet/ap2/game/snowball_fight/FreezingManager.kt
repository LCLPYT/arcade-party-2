package work.lclpnet.ap2.game.snowball_fight

import net.minecraft.ChatFormatting
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE
import net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH
import net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.core.hook.FrozenTickChangeCallback
import work.lclpnet.ap2.core.hook.PowderedSnowSlowCallback
import work.lclpnet.ap2.ext.mc.playNotifySound
import work.lclpnet.ap2.ext.mc.resetAttribute
import work.lclpnet.ap2.ext.mc.setAttribute
import work.lclpnet.ap2.game.player.Participants
import work.lclpnet.ap2.impl.util.world.CombatIdleManager
import work.lclpnet.kibu.hook.HookRegistrar
import work.lclpnet.kibu.scheduler.api.TaskHandle
import work.lclpnet.kibu.scheduler.api.TaskScheduler
import work.lclpnet.kibu.translate.Translations
import java.util.*
import kotlin.math.roundToInt


class FreezingManager(
    private val scheduler: TaskScheduler,
    private val translations: Translations,
    private val participants: Participants,
    private val freezingStartTicks: Int,
) {
    private val startFreezingListeners = ArrayList<(ServerPlayer) -> Unit>()
    private val stopFreezingListeners = ArrayList<(ServerPlayer) -> Unit>()

    fun onStartFreezing(listener: (ServerPlayer) -> Unit) {
        startFreezingListeners.add(listener)
    }

    fun onStopFreezing(listener: (ServerPlayer) -> Unit) {
        stopFreezingListeners.add(listener)
    }

    fun enable(hooks: HookRegistrar) {
        val idleManager = CombatIdleManager(participants, freezingStartTicks)

        idleManager.onEnterIdle().register { player ->
            translations.translateText("idle")
                .withStyle(ChatFormatting.YELLOW)
                .sendTo(player)

            player.level().sendParticles(ParticleTypes.SNOWFLAKE, player.x, player.y + 1, player.z, 50, 0.5, 1.0, 0.5, 0.1)

            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 0.5f)
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.25f, 0.8f)
            player.playNotifySound(SoundEvents.BREEZE_IDLE_GROUND, SoundSource.PLAYERS, 0.2f, 1.8f)

            startFreezing(player)
        }

        idleManager.onLeaveIdle().register(::stopFreezing)
        idleManager.enable(scheduler, hooks)
    }

    fun startFreezing(player: ServerPlayer) {
        player.addEffect(MobEffectInstance(MobEffects.FREEZING, Integer.MAX_VALUE, 0, false, false, true))

        for (listener in startFreezingListeners) {
            listener(player)
        }
    }

    fun stopFreezing(player: ServerPlayer) {
        for (listener in stopFreezingListeners) {
            listener(player)
        }

        player.removeEffect(MobEffects.FREEZING)
        player.ticksFrozen = 0
    }
}
