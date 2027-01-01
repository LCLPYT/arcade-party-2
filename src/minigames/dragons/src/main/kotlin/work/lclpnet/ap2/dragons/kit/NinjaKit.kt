package work.lclpnet.ap2.dragons.kit

import net.minecraft.core.component.DataComponents
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.alchemy.PotionContents
import net.minecraft.world.item.alchemy.Potions
import net.minecraft.world.item.component.DyedItemColor
import work.lclpnet.ap2.ext.inWholeTicks
import work.lclpnet.ap2.ext.mc.clearArmor
import work.lclpnet.ap2.ext.mc.equipLeatherArmor
import work.lclpnet.ap2.ext.mc.playNotifySound
import work.lclpnet.ap2.ext.mc.textureDiffuseColor
import work.lclpnet.ap2.game.kit.KitHandle
import work.lclpnet.ap2.game.kit.KitOptions
import work.lclpnet.ap2.game.kit.SingleItemKit
import work.lclpnet.ap2.game.kit.restrictItemUse
import work.lclpnet.ap2.game.kit.setupOnUse
import work.lclpnet.ap2.impl.util.VanishManager
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val SPEED_BOOST = 0.1
private const val VANISH_SPEED_BOOST = 0.1

class NinjaKit(
    handle: KitHandle,
    private val vanishManager: VanishManager,
    private val duration: Duration = 20.seconds,
    private val playerColor: (ServerPlayer) -> DyeColor?,
) : SingleItemKit(handle, ID, Items.POTION, 1) {

    override fun init(options: KitOptions) {
        // prevents drinking the potion before the game starts
        restrictItemUse()
        setupOnUse(::useItem)
    }

    override fun configureItemStack(stack: ItemStack) {
        super.configureItemStack(stack)

        stack.set(DataComponents.POTION_CONTENTS, PotionContents(Potions.INVISIBILITY))
    }

    override fun equip(player: ServerPlayer, options: KitOptions) {
        super.equip(player, options)

        player.equipLeatherArmor(playerColor(player)?.textureDiffuseColor ?: DyedItemColor.LEATHER_COLOR)
        player.addKitSpeed(SPEED_BOOST)
    }

    override fun unequip(player: ServerPlayer, options: KitOptions) {
        super.unequip(player, options)

        player.clearArmor()
        player.clearKitSpeed()
    }

    private fun useItem(player: ServerPlayer, stack: ItemStack) {
        stack.consume(1, player)

        val level = player.level()
        val ticks = duration.inWholeTicks

        level.sendParticles(ParticleTypes.LARGE_SMOKE, player.x, player.y + 1, player.z, 30, 0.3, 0.6, 0.3, 0.02)
        level.playSound(null, player.x, player.y, player.z,
            SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8f, 1.2f)

        vanishManager.vanish(player)
        player.addVanishSpeed(VANISH_SPEED_BOOST)
        player.addEffect(MobEffectInstance(MobEffects.JUMP_BOOST, ticks.toInt(), 3, false, false, true))

        val server = level.server
        val uuid = player.uuid

        handle.scheduler.timeout(ticks) { ->
            // the player could have reconnected in the meantime
            server.playerList.getPlayer(uuid)?.let(::endVanish)
        }
    }

    private fun endVanish(player: ServerPlayer) {
        // already revealed, if the player was eliminated
        if (!vanishManager.isVanished(player)) return

        reveal(player)
        player.playNotifySound(SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.8f, 1.2f)
    }

    fun reveal(player: ServerPlayer) {
        vanishManager.show(player)
        player.removeVanishSpeed()
    }

    companion object {
        const val ID = "ninja"
    }
}
