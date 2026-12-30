package work.lclpnet.ap2.dragons.kit

import it.unimi.dsi.fastutil.ints.IntList
import net.minecraft.core.component.DataComponents
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.projectile.FireworkRocketEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.FireworkExplosion
import net.minecraft.world.item.component.Fireworks
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.dragons.DragonController
import work.lclpnet.ap2.ext.inWholeTicks
import work.lclpnet.ap2.ext.mc.unbreakable
import work.lclpnet.ap2.game.kit.KitHandle
import work.lclpnet.ap2.game.kit.KitOptions
import work.lclpnet.ap2.game.kit.SingleItemKit
import work.lclpnet.ap2.game.kit.setupOnUse
import work.lclpnet.ap2.impl.util.ItemHelper.getLeatherArmor
import work.lclpnet.kibu.access.VelocityModifier
import work.lclpnet.kibu.access.entity.FireworkEntityAccess
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class FlasherKit(
    handle: KitHandle,
    val dragonController: DragonController,
    val cooldown: Duration = 15.seconds,
    uses: Int = 3,
) : SingleItemKit(handle, ID, Items.EMERALD, uses) {

    override fun init(options: KitOptions) {
        setupOnUse(::useItem)
    }

    override fun equip(player: ServerPlayer, options: KitOptions) {
        super.equip(player, options)

        player.setItemSlot(EquipmentSlot.HEAD, ItemStack(Items.GOLDEN_HELMET).unbreakable())
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack(Items.GOLDEN_CHESTPLATE).unbreakable())
        player.setItemSlot(EquipmentSlot.LEGS, ItemStack(Items.GOLDEN_LEGGINGS).unbreakable())
        player.setItemSlot(EquipmentSlot.FEET, ItemStack(Items.GOLDEN_BOOTS).unbreakable())
    }

    override fun unequip(player: ServerPlayer, options: KitOptions) {
        super.unequip(player, options)

        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY)
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY)
        player.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY)
        player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY)
    }

    private fun useItem(player: ServerPlayer, stack: ItemStack) {
        stack.consume(1, player)
        player.cooldowns.addCooldown(stack, cooldown.inWholeTicks.toInt())

        val level = player.level()

        val item = ItemEntity(EntityTypes.ITEM, level)
        item.setPos(player.eyePosition)
        VelocityModifier.setVelocity(item, player.lookAngle.scale(1.5))
        item.item = ItemStack(Items.EMERALD)
        item.setGlowingTag(true)
        item.setPickUpDelay(Integer.MAX_VALUE)

        level.addFreshEntity(item)

        val attractor = DragonController.Attractor({ item.position() })

        dragonController.addAttractor(attractor)

        var timer = 0

        handle.scheduler.interval(1) { task ->
            if (item.isRemoved || timer >= DURATION.inWholeTicks) {
                task.cancel()
                item.discard()
                return@interval
            }

            val t = timer++

            if (t % 5 == 0) {
                spawnFirework(level, item.position())
            }
        }.whenComplete {
            dragonController.removeAttractor(attractor)
        }
    }

    fun spawnFirework(level: ServerLevel, pos: Vec3) {
        val explosion = FireworkExplosion(
            FireworkExplosion.Shape.SMALL_BALL,
            IntList.of(0xffff00, 0x94ff00),
            IntList.of(),
            false,
            false
        )

        val rocket = ItemStack(Items.FIREWORK_ROCKET)
        rocket.set(DataComponents.FIREWORKS, Fireworks(1, listOf(explosion)))

        val firework = FireworkRocketEntity(level, pos.x, pos.y, pos.z, rocket)
        level.addFreshEntity(firework)

        FireworkEntityAccess.explode(firework)
    }

    companion object {
        const val ID = "flasher"
        private val DURATION = 7.seconds
    }
}