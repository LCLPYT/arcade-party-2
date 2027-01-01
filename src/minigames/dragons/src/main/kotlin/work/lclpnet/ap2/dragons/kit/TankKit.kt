package work.lclpnet.ap2.dragons.kit

import net.minecraft.core.RegistryAccess
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import work.lclpnet.ap2.ext.mc.clearArmor
import work.lclpnet.ap2.ext.mc.equipUnbreakableArmor
import work.lclpnet.ap2.game.kit.BaseKit
import work.lclpnet.ap2.game.kit.KitHandle
import work.lclpnet.ap2.game.kit.KitOptions

private const val SPEED_CHANGE = -0.1

class TankKit(handle: KitHandle) : BaseKit(handle, ID) {

    override fun createItemStack(manager: RegistryAccess, viewer: ServerPlayer) = ItemStack(Items.NETHERITE_CHESTPLATE)

    override fun equip(player: ServerPlayer, options: KitOptions) {
        player.equipUnbreakableArmor(
            Items.DIAMOND_HELMET, Items.NETHERITE_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS
        )

        player.addKitSpeed(SPEED_CHANGE)
    }

    override fun unequip(player: ServerPlayer, options: KitOptions) {
        player.clearArmor()
        player.clearKitSpeed()
    }

    companion object {
        const val ID = "tank"
    }
}
