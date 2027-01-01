package work.lclpnet.ap2.dragons.kit

import net.minecraft.ChatFormatting
import net.minecraft.core.RegistryAccess
import net.minecraft.core.component.DataComponents
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.entity.projectile.arrow.ThrownTrident
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.enchantment.Enchantments
import work.lclpnet.ap2.api.stats.CommonStats.DamageDealt
import work.lclpnet.ap2.api.stats.FFAStatsManager
import work.lclpnet.ap2.dragons.DragonController
import work.lclpnet.ap2.dragons.DragonsScaredOff
import work.lclpnet.ap2.ext.mc.clearArmor
import work.lclpnet.ap2.ext.mc.enchant
import work.lclpnet.ap2.ext.mc.equipUnbreakableArmor
import work.lclpnet.ap2.ext.mc.isOf
import work.lclpnet.ap2.ext.mc.unbreakable
import work.lclpnet.ap2.game.kit.KitHandle
import work.lclpnet.ap2.game.kit.KitOptions
import work.lclpnet.ap2.game.kit.SingleItemKit
import work.lclpnet.ap2.game.kit.restrictItemUse
import work.lclpnet.kibu.hook.entity.EntityDamageCallback
import work.lclpnet.kibu.hook.entity.EntityRemovedCallback

class FighterKit(
    handle: KitHandle,
    private val dragonController: DragonController,
    private val stats: FFAStatsManager,
) : SingleItemKit(handle, ID, Items.TRIDENT, 1) {

    private lateinit var options: KitOptions

    override fun init(options: KitOptions) {
        this.options = options

        restrictItemUse()

        EntityDamageCallback.HOOK.registerWith(handle.hooks) { entity, source, amount ->
            val attacker = source.entity

            if (entity is EnderDragon && canDamageDragons(attacker)) {
                val player = attacker as ServerPlayer

                stats.modify(player, DamageDealt) { it + amount.coerceAtMost(entity.health) }

                if (dragonController.abortAttack(entity, player)) {
                    stats.increment(player, DragonsScaredOff)
                }

                if (player.health < 6f) {
                    player.heal((6f - player.health).coerceAtMost(2f))
                }
            }

            false
        }

        EntityRemovedCallback.HOOK.registerWith(handle.hooks) { entity, reason ->
            if (entity !is ThrownTrident || reason != Entity.RemovalReason.DISCARDED) return@registerWith

            val owner = entity.owner as? ServerPlayer ?: return@registerWith

            handle.scheduler.immediate { -> replaceLostTrident(owner) }
        }
    }

    override fun createItemStack(manager: RegistryAccess, viewer: ServerPlayer): ItemStack {
        val stack = super.createItemStack(manager, viewer)

        stack.enchant(Enchantments.LOYALTY, 3, manager)

        return stack.unbreakable()
    }

    override fun equip(player: ServerPlayer, options: KitOptions) {
        val stack = handle.createItemStack(this, player)

        stack.set(
            DataComponents.CUSTOM_NAME,
            handle.translations.translateText("fighter.trident")
                .withStyle { style -> style.withItalic(false).withColor(ChatFormatting.GOLD) }
                .translateFor(player)
        )

        player.inventory.setItem(options.mainItemSlot, stack)

        player.equipUnbreakableArmor(Items.TURTLE_HELMET, Items.COPPER_CHESTPLATE, Items.COPPER_LEGGINGS, Items.COPPER_BOOTS)
    }

    override fun unequip(player: ServerPlayer, options: KitOptions) {
        super.unequip(player, options)

        player.clearArmor()
    }

    fun canDamageDragons(entity: Entity?): Boolean =
        entity is ServerPlayer && handle.mayUseItems(entity) && handle.hasKitEquipped(entity, this)

    /** Tridents are discarded in the void, even if they have loyalty. */
    private fun replaceLostTrident(player: ServerPlayer) {
        if (player.isRemoved || !canDamageDragons(player)) return

        val inventory = player.inventory

        if ((0 until inventory.containerSize).any { inventory.getItem(it).isOf(item) }) return

        inventory.setItem(options.mainItemSlot, handle.createItemStack(this, player))
    }

    companion object {
        const val ID = "fighter"
    }
}
