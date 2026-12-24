package work.lclpnet.ap2.ext.mc

import net.minecraft.core.BlockPos
import net.minecraft.core.Position
import net.minecraft.core.RegistryAccess
import net.minecraft.core.TypedInstance
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.TagKey
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.damagesource.DamageType
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.enchantment.Enchantment
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import work.lclpnet.ap2.impl.util.ItemHelper
import work.lclpnet.kibu.core.util.DyeColorUtil

fun Level.setBlock(
    pos: BlockPos,
    block: Block,
    updateFlags: Int = Block.UPDATE_NEIGHBORS or Block.UPDATE_CLIENTS,
) = setBlock(
    pos,
    block.defaultBlockState(),
    updateFlags
)

fun <T : ParticleOptions> ServerLevel.spawnParticles(
    particle: T,
    pos: Position,
    count: Int,
    offsetX: Double,
    offsetY: Double,
    offsetZ: Double,
    speed: Double
) = sendParticles(
    particle,
    pos.x(),
    pos.y(),
    pos.z(),
    count,
    offsetX,
    offsetY,
    offsetZ,
    speed
)

fun ServerLevel.setBlocks(
    blocks: Iterable<BlockPos>,
    block: Block,
    updateFlags: Int = Block.UPDATE_NEIGHBORS or Block.UPDATE_CLIENTS,
) {
    for (pos in blocks) {
        setBlock(pos, block, updateFlags)
    }
}

fun ItemStack.unbreakable(): ItemStack = ItemHelper.unbreakable(this)

fun ItemStack.enchant(
    enchantment: ResourceKey<Enchantment>,
    level: Int,
    registryAccess: RegistryAccess,
): ItemStack {
    enchant(ItemHelper.getEnchantment(enchantment, registryAccess), level)
    return this
}

fun <T : Any> TypedInstance<T>.isOf(rawType: T) = `is`(rawType)
fun <T : Any> TypedInstance<T>.isIn(tag: TagKey<T>) = `is`(tag)

fun DamageSource.isOf(type: ResourceKey<DamageType>) = `is`(type)
fun DamageSource.isIn(tag: TagKey<DamageType>) = `is`(tag)

val DyeColor.textureDiffuseColor: Int
    get() = DyeColorUtil.getTextureDiffuseColor(this)

val DyeColor.textColor: Int
    get() = DyeColorUtil.getTextColor(this)

fun DyeColor.displayName(): Component =
    Component.translatable("color.minecraft.${this.getName()}").withColor(textureDiffuseColor)
