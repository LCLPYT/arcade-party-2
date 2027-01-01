package work.lclpnet.ap2.game.red_light_green_light

import net.minecraft.core.RegistryAccess
import net.minecraft.resources.ResourceKey
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.api.base.GameStartContext
import work.lclpnet.ap2.game.GameType
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.game.MiniGameFactory
import work.lclpnet.ap2.game.util.MapLevelGameFactory
import work.lclpnet.ap2.impl.util.ApRegistries

val TRAFFIC_LIGHT_HEAD = ResourceKey.create(
    ApRegistries.PLAYER_HEAD,
    ApConstants.identifier("traffic_light")
)

class RedLightGreenLightMiniGame : MiniGame {
    override val id = ApConstants.identifier("red_light_green_light")
    override val type = GameType.FFA
    override val author = ApConstants.PERSON_LCLP

    override fun getIcon(manager: RegistryAccess): ItemStack = manager
        .lookupOrThrow(ApRegistries.PLAYER_HEAD)
        .getValueOrThrow(TRAFFIC_LIGHT_HEAD)
        .createStack()

    override fun canBeFinale(context: GameStartContext): Boolean = true
    override fun canBePlayed(context: GameStartContext): Boolean = true
    override fun createFactory(): MiniGameFactory = MapLevelGameFactory(::RedLightGreenLightInstance)
}
