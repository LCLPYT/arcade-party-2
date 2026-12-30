package work.lclpnet.ap2.deadline.rider

import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.DyeColor
import work.lclpnet.ap2.ext.mc.clearArmor
import work.lclpnet.ap2.ext.mc.equipLeatherArmor
import work.lclpnet.ap2.ext.mc.textureDiffuseColor

/**
 * The rider's leather armor, dyed to match their sheep and trail.
 */
object RiderOutfit {

    fun equip(player: ServerPlayer, color: DyeColor) {
        player.equipLeatherArmor(color.textureDiffuseColor)
    }

    fun unequip(player: ServerPlayer) {
        player.clearArmor()
    }
}
