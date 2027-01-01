package work.lclpnet.ap2.dragons.kit

import net.minecraft.ChatFormatting
import net.minecraft.core.RegistryAccess
import net.minecraft.core.component.DataComponents
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ResolvableProfile
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.ext.mc.*
import work.lclpnet.ap2.game.kit.KitHandle
import work.lclpnet.ap2.game.kit.KitOptions
import work.lclpnet.ap2.game.kit.SingleItemKit
import work.lclpnet.ap2.game.kit.setupOnUse
import work.lclpnet.ap2.game.player.Participants
import work.lclpnet.ap2.impl.util.ApRegistries
import work.lclpnet.ap2.util.heads.createStackOrDefaultSkin
import work.lclpnet.ap2.util.skin.SignedSkin
import work.lclpnet.ap2.util.skin.SkinManager
import work.lclpnet.kibu.access.VelocityModifier
import work.lclpnet.kibu.inv.item.ItemStackUtil
import work.lclpnet.kibu.inv.prompt.OptionPrompt
import work.lclpnet.kibu.translate.text.FormatWrapper.styled

private val SHADOW_DEMON_HEAD: ResourceKey<SignedSkin> = ResourceKey.create(
    ApRegistries.SKIN,
    ApConstants.identifier("shadow_demon")
)

class ShadowDemonKit(
    handle: KitHandle,
    private val skinManager: SkinManager,
    private val participants: Participants,
) : SingleItemKit(handle, ID, Items.ECHO_SHARD, 1) {

    private val links = ShadowLinks()

    override fun init(options: KitOptions) {
        setupOnUse { player, _ -> openShadowPrompt(player) }
    }

    override fun createItemStack(manager: RegistryAccess, viewer: ServerPlayer): ItemStack {
        val stack = manager.lookupOrThrow(ApRegistries.SKIN)
            .getValueOrThrow(SHADOW_DEMON_HEAD)
            .asPlayerHead()
            .createStackOrDefaultSkin()

        configureItemStack(stack)

        return stack
    }

    override fun equip(player: ServerPlayer, options: KitOptions) {
        val stack = ItemStack(Items.ECHO_SHARD)

        stack.set(
            DataComponents.CUSTOM_NAME,
            handle.translations.translateText(player, "shadow_demon.item")
                .withStyle { it.withColor(ChatFormatting.LIGHT_PURPLE).withItalic(false) }
        )

        player.inventory.setItem(options.mainItemSlot, stack)

        val skin = handle.registries.lookupOrThrow(ApRegistries.SKIN)
            .getValueOrThrow(SHADOW_DEMON_HEAD)

        skinManager.setSkin(player, skin)

        player.setAttribute(Attributes.MAX_HEALTH, 16.0)
        player.setAttribute(Attributes.ARMOR, 14.0)
        player.setAttribute(Attributes.ARMOR_TOUGHNESS, 7.0)
        player.setAttribute(Attributes.SCALE, 0.85)
        player.setAttribute(Attributes.GRAVITY, 0.062)
        player.setAttribute(Attributes.MAX_ABSORPTION, 2.0)
        player.absorptionAmount = 2.0f
    }

    override fun unequip(player: ServerPlayer, options: KitOptions) {
        super.unequip(player, options)

        player.clearArmor()

        skinManager.resetSkin(player)

        player.resetAttribute(Attributes.MAX_HEALTH)
        player.resetAttribute(Attributes.ARMOR)
        player.resetAttribute(Attributes.ARMOR_TOUGHNESS)
        player.resetAttribute(Attributes.SCALE)
        player.resetAttribute(Attributes.GRAVITY)
        player.resetAttribute(Attributes.MAX_ABSORPTION)
        player.absorptionAmount = 0.0f
        player.health = player.maxHealth
    }

    private fun openShadowPrompt(player: ServerPlayer) {
        val title = handle.translations.translateText(player, "shadow_demon.choose")
        val options = participants.filter { it != player }.sortedBy { it.scoreboardName }
        val current = links.shadowOf(player.uuid)

        if (options.isEmpty()) {
            handle.translations.translateText("shadow_demon.no_players")
                .withStyle(ChatFormatting.RED)
                .sendTo(player)

            player.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.UI, 0.7f, 2f)
            return
        }

        val choices = buildList {
            if (current != null) add(ShadowChoice.Remove)

            options.mapTo(this) { ShadowChoice.Select(it) }
        }

        OptionPrompt.open(player, title, choices) { choice: ShadowChoice ->
            when (choice) {
                is ShadowChoice.Remove -> createRemoveIcon(player)
                is ShadowChoice.Select -> createOptionIcon(player, choice.shadow, choice.shadow.uuid == current)
            }
        }.thenAccept { result ->
            result.ifPresent { choice ->
                when (choice) {
                    is ShadowChoice.Remove -> removeShadow(player)
                    is ShadowChoice.Select -> chooseShadow(player, choice.shadow)
                }
            }
        }
    }

    private fun createRemoveIcon(viewer: ServerPlayer): ItemStack {
        val stack = ItemStack(Items.BARRIER)

        stack.set(DataComponents.CUSTOM_NAME, handle.translations.translateText(viewer, "shadow_demon.remove")
            .withStyle { it.withColor(ChatFormatting.RED).withItalic(false) })

        return stack
    }

    private fun createOptionIcon(viewer: ServerPlayer, option: ServerPlayer, selected: Boolean): ItemStack {
        val stack = ItemStack(Items.PLAYER_HEAD)
        val color = if (selected) ChatFormatting.GREEN else ChatFormatting.YELLOW

        stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(option.gameProfile))
        stack.set(DataComponents.CUSTOM_NAME, option.displayName.copy()
            .withStyle { it.withColor(color).withItalic(false) })

        if (selected) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)

            ItemStackUtil.setLore(stack, listOf(
                handle.translations.translateText(viewer, "shadow_demon.current")
                    .withStyle { it.withColor(ChatFormatting.GREEN).withItalic(false) }
            ))
        }

        return stack
    }

    private fun chooseShadow(player: ServerPlayer, shadow: ServerPlayer) {
        // the state could have changed while the prompt was open
        if (!handle.mayUseItems(player) || !participants.isParticipating(shadow) || findShard(player) == null) return

        links.link(player.uuid, shadow.uuid)

        handle.translations.translateText("shadow_demon.chosen", styled(shadow.scoreboardName, ChatFormatting.YELLOW))
            .withStyle(ChatFormatting.GREEN)
            .sendTo(player)

        player.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.UI, 0.7f, 2f)
    }

    private fun removeShadow(player: ServerPlayer) {
        // the state could have changed while the prompt was open
        if (!handle.mayUseItems(player) || links.shadowOf(player.uuid) == null) return

        links.unlink(player.uuid)

        handle.translations.translateText("shadow_demon.removed")
            .withStyle(ChatFormatting.YELLOW)
            .sendTo(player)

        player.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.UI, 0.7f, 1f)
    }

    /**
     * @return Whether the player was transferred.
     */
    fun tryTransfer(player: ServerPlayer): Boolean {
        if (!participants.isParticipating(player)) return false

        val shadow = links.shadowOf(player.uuid)?.let(participants::getParticipant) ?: return false
        val shard = findShard(player) ?: return false

        if (!shadow.isAlive || shadow.level() != player.level()) return false

        shard.shrink(1)
        links.unlink(player.uuid)

        playTransferEffects(player)

        player.closeContainer()
        player.stopRiding()
        player.teleport(shadow.position(), shadow.yRot)
        player.resetFallDistance()
        player.clearFire()
        VelocityModifier.setVelocity(player, Vec3.ZERO)
        player.health = shadow.health

        playTransferEffects(player)

        handle.translations.translateText("shadow_demon.transferred")
            .withStyle(ChatFormatting.AQUA)
            .sendTo(player)

        return true
    }

    /**
     * Removes and returns all shadow demons that die with the given player.
     *
     * @return Groups of demons mapped to their own shadow, in the order in which they die.
     */
    fun takeLinkedDemons(player: ServerPlayer): List<Map<ServerPlayer, ServerPlayer>> =
        links.takeLinkedDemons(player.uuid).map { group ->
            group.entries.mapNotNull { [demonId, shadowId] ->
                val demon = participants.getParticipant(demonId) ?: return@mapNotNull null
                val shadow = participants.getParticipant(shadowId) ?: return@mapNotNull null

                demon to shadow
            }.toMap()
        }

    fun onPlayerRemoved(player: ServerPlayer) {
        val demons = links.remove(player.uuid).mapNotNull(participants::getParticipant)

        handle.translations.translateText("shadow_demon.lost")
            .withStyle(ChatFormatting.RED)
            .sendTo(demons)
    }

    private fun findShard(player: ServerPlayer): ItemStack? {
        val inventory = player.inventory

        return (0 until inventory.containerSize)
            .map(inventory::getItem)
            .firstOrNull { it.isOf(item) }
    }

    private fun playTransferEffects(player: ServerPlayer) {
        val level = player.level()

        level.sendParticles(ParticleTypes.SCULK_SOUL, player.x, player.y + 1, player.z, 25, 0.3, 0.6, 0.3, 0.05)

        level.playSound(
            null,
            player.x,
            player.y,
            player.z,
            SoundEvents.SCULK_SHRIEKER_SHRIEK,
            SoundSource.PLAYERS,
            0.6f,
            1.4f
        )
    }

    private sealed interface ShadowChoice {
        data object Remove : ShadowChoice
        data class Select(val shadow: ServerPlayer) : ShadowChoice
    }

    companion object {
        const val ID = "shadow_demon"
    }
}
