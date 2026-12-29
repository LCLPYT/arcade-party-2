package work.lclpnet.ap2.game.kit

import net.minecraft.core.component.DataComponents
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionResult
import net.minecraft.world.item.ItemStack
import work.lclpnet.ap2.ext.mc.isOf
import work.lclpnet.kibu.hook.entity.PlayerInteractionHooks
import work.lclpnet.kibu.hook.util.PlayerUtils

fun SingleItemKit.setupOnUse(onUse: (ServerPlayer, ItemStack) -> Unit) {
    setupOnUse(
        { stack -> stack.isOf(item) },
        onUse
    )
}

fun BaseKit.setupOnUse(
    isSpecialItem: (ItemStack) -> Boolean,
    onUse: (ServerPlayer, ItemStack) -> Unit,
) {
    PlayerInteractionHooks.USE_ITEM.registerWith(handle.hooks) { player, _, hand ->
        if (player !is ServerPlayer || !handle.mayUseItems(player)) {
            return@registerWith InteractionResult.PASS
        }

        val stack = player.getItemInHand(hand)

        if (isSpecialItem(stack) && !player.cooldowns.isOnCooldown(stack)) {
            onUse(player, stack)
            return@registerWith InteractionResult.SUCCESS_SERVER
        }

        InteractionResult.PASS
    }
}

/**
 * Cancels the use of the kit item for players that may not use items yet, see [KitHandle.mayUseItems].
 * Needed for kits whose item has vanilla use behavior, such as throwing an ender pearl.
 */
fun SingleItemKit.restrictItemUse() {
    restrictItemUse { stack -> stack.isOf(item) }
}

/**
 * Cancels the use of matching items for players that may not use items yet, see [KitHandle.mayUseItems].
 */
fun BaseKit.restrictItemUse(isKitItem: (ItemStack) -> Boolean) {
    PlayerInteractionHooks.USE_ITEM.registerWith(handle.hooks) { player, _, hand ->
        if (player !is ServerPlayer || handle.mayUseItems(player)) {
            return@registerWith InteractionResult.PASS
        }

        val stack = player.getItemInHand(hand)

        if (!isKitItem(stack)) return@registerWith InteractionResult.PASS

        // revert the cooldown and item usage predicted by the client
        if (stack.has(DataComponents.USE_COOLDOWN)) {
            player.cooldowns.addCooldown(stack, 0)
        }

        PlayerUtils.syncPlayerItems(player)

        InteractionResult.FAIL
    }
}
