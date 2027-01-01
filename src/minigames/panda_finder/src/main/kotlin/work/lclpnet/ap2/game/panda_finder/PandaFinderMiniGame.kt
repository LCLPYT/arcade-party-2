package work.lclpnet.ap2.game.panda_finder

import net.minecraft.ChatFormatting
import net.minecraft.core.RegistryAccess
import net.minecraft.resources.ResourceKey
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.api.base.GameStartContext
import work.lclpnet.ap2.game.GameType
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.game.util.MapLevelGameFactory
import work.lclpnet.ap2.impl.util.ApRegistries
import work.lclpnet.kibu.translate.Translations
import work.lclpnet.kibu.translate.text.FormatWrapper

val PANDA_HEAD = ResourceKey.create(
    ApRegistries.PLAYER_HEAD,
    ApConstants.identifier("panda")
)

class PandaFinderMiniGame : MiniGame {
    override val id = ApConstants.identifier("panda_finder")
    override val type = GameType.FFA
    override val author = ApConstants.PERSON_LCLP

    override fun getIcon(manager: RegistryAccess) = manager
        .lookupOrThrow(ApRegistries.PLAYER_HEAD)
        .getValueOrThrow(PANDA_HEAD).createStack()

    override fun canBeFinale(context: GameStartContext) = true
    override fun canBePlayed(context: GameStartContext) = true
    override fun createFactory() = MapLevelGameFactory(::PandaFinderInstance)
    override fun descriptionArguments(translations: Translations): Array<Any> = arrayOf(
        FormatWrapper.styled(WIN_SCORE, ChatFormatting.YELLOW)
    )
}
