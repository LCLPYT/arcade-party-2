package work.lclpnet.ap2.dragons.kit

import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import work.lclpnet.ap2.ApConstants
import work.lclpnet.kibu.access.entity.EntityUtil

private val KIT_SPEED_ID = ApConstants.identifier("dragons/kit_speed")
private val VANISH_SPEED_ID = ApConstants.identifier("dragons/vanish_speed")

/** @param amount The relative change of the base speed, e.g. 0.1 for +10%. */
internal fun ServerPlayer.addKitSpeed(amount: Double) = addSpeed(KIT_SPEED_ID, amount)

internal fun ServerPlayer.addVanishSpeed(amount: Double) = addSpeed(VANISH_SPEED_ID, amount)

internal fun ServerPlayer.removeVanishSpeed() =
    EntityUtil.removeAttributeModifier(this, Attributes.MOVEMENT_SPEED, VANISH_SPEED_ID)

/** Removes all speed changes made by kits. */
internal fun ServerPlayer.clearKitSpeed() {
    EntityUtil.removeAttributeModifier(this, Attributes.MOVEMENT_SPEED, KIT_SPEED_ID)
    removeVanishSpeed()
}

private fun ServerPlayer.addSpeed(id: Identifier, amount: Double) =
    EntityUtil.addAttributeModifier(
        this, Attributes.MOVEMENT_SPEED, id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE
    )
