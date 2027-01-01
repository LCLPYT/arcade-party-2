package work.lclpnet.ap2.util.skin

import com.google.common.collect.ImmutableMultimap
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import com.mojang.authlib.properties.PropertyMap
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import work.lclpnet.ap2.util.heads.PlayerHead


/**
 * A skin, signed by Mojang.
 * Clients reject unsigned skins on other players, therefore a texture id is not sufficient.
 *
 * @property value The base64 encoded textures payload.
 * @property signature The base64 encoded signature of the value.
 */
data class SignedSkin(val value: String, val signature: String) {

    fun applyTo(profile: GameProfile): GameProfile {
        val properties = ImmutableMultimap.builder<String, Property>()

        for ([name, property] in profile.properties().entries()) {
            if (name != "textures") {
                properties.put(name, property)
            }
        }

        properties.put("textures", Property("textures", value, signature))

        return GameProfile(profile.id(), profile.name(), PropertyMap(properties.build()))
    }

    fun asPlayerHead(): PlayerHead? = PlayerHead.fromSkinValue(value)

    companion object {
        @JvmField
        val CODEC: Codec<SignedSkin> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("value").forGetter(SignedSkin::value),
                Codec.STRING.fieldOf("signature").forGetter(SignedSkin::signature)
            ).apply(instance, ::SignedSkin)
        }

        /**
         * Extracts the skin of a profile, e.g. to apply the skin of one player to another.
         * @return The skin, or null if the profile has no signed skin.
         */
        fun of(profile: GameProfile): SignedSkin? =
            profile.properties().get("textures")
                .firstOrNull { it.hasSignature() }
                ?.let { SignedSkin(it.value(), it.signature()!!) }
    }
}
