package work.lclpnet.ap2.mode_default

import net.minecraft.world.item.ItemStackTemplate
import net.minecraft.world.item.Items
import org.json.JSONObject
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.impl.bootstrap.ApDataPacks
import work.lclpnet.config.json.JsonConfigFactory
import work.lclpnet.game.api.Game
import work.lclpnet.game.api.GameConfig
import work.lclpnet.game.api.GameIcon
import work.lclpnet.game.api.data.GameDataPacks
import work.lclpnet.game.api.start.GameStartScope
import work.lclpnet.game.api.start.GameStatusManager
import work.lclpnet.game.impl.MinecraftGameConfig
import work.lclpnet.game.util.GameStartUtil
import java.nio.file.Path

class ArcadePartyDefaultGame : Game {
    private val cacheDirectory: Path = Path.of(".cache", ApConstants.ID)
    private val minRequiredPlayers = if (ApConstants.DEVELOPMENT) 1 else 2

    override val config: GameConfig
        get() = MinecraftGameConfig(
            ApConstants.ID,
            ItemStackTemplate(Items.GOLD_BLOCK),
            GameIcon.fromAssets(ApConstants.ID, ApConstants.logger)
        )

    override fun canBePlayed(scope: GameStartScope) =
        scope.playerCount >= minRequiredPlayers

    override fun configureStatusManager(manager: GameStatusManager) {
        GameStartUtil.configureNotEnoughPlayersMessage(manager, minRequiredPlayers)
        GameStartUtil.configureWaitingForPlayersBossBar(manager)
    }

    override val bootstrapDataPacks: GameDataPacks
        get() = ApDataPacks(cacheDirectory, ApConstants.logger)

    override fun createFactory() =
        ArcadePartyFactory(ApConstants.logger)
}
