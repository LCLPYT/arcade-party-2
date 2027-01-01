package work.lclpnet.ap2.util.skin

import com.google.common.collect.ImmutableMultimap
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import com.mojang.authlib.properties.PropertyMap
import net.minecraft.SharedConstants
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import net.minecraft.server.Bootstrap
import net.minecraft.server.level.ChunkMap
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.network.ServerGamePacketListenerImpl
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import work.lclpnet.ap2.core.hook.PlayerInfoProfileCallback
import work.lclpnet.ap2.core.mixin.ChunkMapAccessor
import work.lclpnet.ap2.core.mixin.entity.EntityTrackerAccessor
import java.util.*

class SkinManagerTest {

    companion object {
        private val ORIGINAL = SignedSkin("original", "originalSignature")
        private val CUSTOM = SignedSkin("custom", "customSignature")

        @JvmStatic
        @BeforeAll
        fun bootstrap() {
            SharedConstants.tryDetectVersion()
            Bootstrap.bootStrap()
        }
    }

    private fun profile() = GameProfile(UUID.randomUUID(), "Test", PropertyMap(ImmutableMultimap.of(
        "textures", Property("textures", ORIGINAL.value, ORIGINAL.signature),
        "other", Property("other", "value")
    )))

    @Test
    fun applyTo_replacesOnlyTextures() {
        val profile = profile()
        val modified = CUSTOM.applyTo(profile)

        assertEquals(profile.id(), modified.id())
        assertEquals(profile.name(), modified.name())
        assertEquals(1, modified.properties().get("textures").size)
        assertEquals(1, modified.properties().get("other").size)
        assertEquals(CUSTOM, SignedSkin.of(modified))
        assertEquals(ORIGINAL, SignedSkin.of(profile))
    }

    @Test
    fun of_unsigned_isNull() {
        val profile = GameProfile(UUID.randomUUID(), "Test", PropertyMap(ImmutableMultimap.of(
            "textures", Property("textures", "value")
        )))

        assertNull(SignedSkin.of(profile))
    }

    @Test
    fun playerInfoPacket_usesProfileOfHook() {
        val profile = profile()
        val player = mock(ServerPlayer::class.java)
        player.connection = mock(ServerGamePacketListenerImpl::class.java)
        `when`(player.getUUID()).thenReturn(profile.id())
        `when`(player.gameProfile).thenReturn(profile)

        PlayerInfoProfileCallback.HOOK.register { p, original ->
            if (p === player) CUSTOM.applyTo(original) else original
        }

        val packet = ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(listOf(player))
        val sent = packet.entries().first().profile()!!

        assertEquals(CUSTOM, SignedSkin.of(sent))
        assertEquals(profile.id(), sent.id())
    }

    @Test
    fun trackerAccessors_areApplied() {
        val trackedEntity = Class.forName(ChunkMap::class.java.name + "\$TrackedEntity")

        assertTrue(ChunkMapAccessor::class.java.isAssignableFrom(ChunkMap::class.java))
        assertTrue(EntityTrackerAccessor::class.java.isAssignableFrom(trackedEntity))
    }
}
