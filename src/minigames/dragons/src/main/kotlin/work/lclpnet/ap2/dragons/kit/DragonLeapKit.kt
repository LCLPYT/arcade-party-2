package work.lclpnet.ap2.dragons.kit

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.DyedItemColor
import work.lclpnet.ap2.ext.mc.textureDiffuseColor
import work.lclpnet.ap2.ext.mc.unbreakable
import work.lclpnet.ap2.game.kit.KitHandle
import work.lclpnet.ap2.game.kit.KitOptions
import work.lclpnet.ap2.game.kit.shared.LeapKit
import work.lclpnet.ap2.impl.util.ItemHelper.getLeatherArmor

class DragonLeapKit(
    handle: KitHandle,
    val playerColor: (ServerPlayer) -> DyeColor?,
) : LeapKit(handle) {

    override fun equip(player: ServerPlayer, options: KitOptions) {
        super.equip(player, options)

        val color = playerColor(player)?.textureDiffuseColor ?: DyedItemColor.LEATHER_COLOR

        player.setItemSlot(EquipmentSlot.HEAD, getLeatherArmor(Items.LEATHER_HELMET, color).unbreakable())
        player.setItemSlot(EquipmentSlot.CHEST, getLeatherArmor(Items.LEATHER_CHESTPLATE, color).unbreakable())
        player.setItemSlot(EquipmentSlot.LEGS, getLeatherArmor(Items.LEATHER_LEGGINGS, color).unbreakable())
        player.setItemSlot(EquipmentSlot.FEET, getLeatherArmor(Items.LEATHER_BOOTS, color).unbreakable())
    }

    override fun unequip(player: ServerPlayer, options: KitOptions) {
        super.unequip(player, options)

        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY)
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY)
        player.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY)
        player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY)
    }
}