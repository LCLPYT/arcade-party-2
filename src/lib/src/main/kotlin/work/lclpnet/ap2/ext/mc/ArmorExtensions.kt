package work.lclpnet.ap2.ext.mc

import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import work.lclpnet.ap2.impl.util.ItemHelper.getLeatherArmor

val ARMOR_SLOTS: List<EquipmentSlot> =
    listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)

fun LivingEntity.equipArmor(head: ItemStack, chest: ItemStack, legs: ItemStack, feet: ItemStack) {
    setItemSlot(EquipmentSlot.HEAD, head)
    setItemSlot(EquipmentSlot.CHEST, chest)
    setItemSlot(EquipmentSlot.LEGS, legs)
    setItemSlot(EquipmentSlot.FEET, feet)
}

fun LivingEntity.equipUnbreakableArmor(head: Item, chest: Item, legs: Item, feet: Item) = equipArmor(
    ItemStack(head).unbreakable(),
    ItemStack(chest).unbreakable(),
    ItemStack(legs).unbreakable(),
    ItemStack(feet).unbreakable(),
)

/**
 * Equips unbreakable leather armor in the given color.
 * @param head The stack to wear on the head, a leather helmet in the same color by default.
 */
fun LivingEntity.equipLeatherArmor(
    color: Int,
    head: ItemStack = getLeatherArmor(Items.LEATHER_HELMET, color).unbreakable(),
) = equipArmor(
    head,
    getLeatherArmor(Items.LEATHER_CHESTPLATE, color).unbreakable(),
    getLeatherArmor(Items.LEATHER_LEGGINGS, color).unbreakable(),
    getLeatherArmor(Items.LEATHER_BOOTS, color).unbreakable(),
)

fun LivingEntity.clearArmor() {
    ARMOR_SLOTS.forEach { setItemSlot(it, ItemStack.EMPTY) }
}
