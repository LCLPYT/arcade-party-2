package work.lclpnet.ap2.util.heads

import com.google.common.collect.ImmutableMultimap
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import com.mojang.authlib.properties.PropertyMap
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.component.DataComponents
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ResolvableProfile
import net.minecraft.world.level.block.entity.SkullBlockEntity
import org.json.JSONObject
import work.lclpnet.ap2.core.mixin.block.SkullBlockEntityAccessor
import java.nio.charset.StandardCharsets
import java.util.*

data class PlayerHead(val textureId: String, val texture: String) {

    constructor(textureId: String) : this(textureId, getBase64Texture(textureId))

    fun createStack(): ItemStack {
        val stack = ItemStack(Items.PLAYER_HEAD)
        stack.set(DataComponents.PROFILE, createProfileComponent())

        return stack
    }

    fun createProfileComponent(): ResolvableProfile {
        val properties = PropertyMap(
            ImmutableMultimap.of(
                "textures", Property("textures", texture)
            )
        )

        return ResolvableProfile.createResolved(GameProfile(NULL_UUID, "", properties))
    }

    fun apply(skull: SkullBlockEntity) {
        (skull as SkullBlockEntityAccessor).setOwner(createProfileComponent())
    }

    companion object {
        private val NULL_UUID: UUID = UUID.fromString("00000000-0000-0000-0000-000000000000")

        val CODEC: Codec<PlayerHead> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("texture").forGetter(PlayerHead::textureId)
            ).apply(instance, ::PlayerHead)
        }

        @JvmStatic
        fun getBase64Texture(textureId: String): String {
            val json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/$textureId\"}}}"

            return Base64.getEncoder().encodeToString(json.toByteArray(StandardCharsets.UTF_8))
        }

        @JvmStatic
        fun fromSkinValue(value: String): PlayerHead? {
            val json = String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8)

            val obj = JSONObject(json)

            val textures = obj.optJSONObject("textures") ?: return null

            val skin = textures.getJSONObject("SKIN") ?: return null

            val url = skin.optString("url") ?: return null

            val prefix = "http://textures.minecraft.net/texture/"

            if (!url.startsWith(prefix)) return null

            val textureId = url.substring(prefix.length)

            return PlayerHead(textureId, value)
        }
    }
}

fun PlayerHead?.createStackOrDefaultSkin(): ItemStack = this?.createStack() ?: ItemStack(Items.PLAYER_HEAD)
