package work.lclpnet.ap2.mode_default.activity.preparation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.fabricmc.fabric.api.networking.v1.PlayerLookup
import net.minecraft.ChatFormatting
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionResult
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import org.slf4j.Logger
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.ext.mc.isOf
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.impl.data.DataManager
import work.lclpnet.ap2.impl.map.MapException
import work.lclpnet.ap2.impl.map.MapFacade
import work.lclpnet.ap2.impl.map.levelId
import work.lclpnet.ap2.impl.util.IconMaker
import work.lclpnet.ap2.mode_default.api.SkipResult
import work.lclpnet.ap2.mode_default.util.OptionChooser
import work.lclpnet.ap2.mode_default.util.isGameMaster
import work.lclpnet.game.map.GameMapRef
import work.lclpnet.kibu.hook.HookRegistrar
import work.lclpnet.kibu.hook.entity.PlayerInteractionHooks
import work.lclpnet.kibu.hook.player.PlayerConnectionHooks
import work.lclpnet.kibu.translate.Translations

class PreparationAdminTools(
    private val server: MinecraftServer,
    private val logger: Logger,
    private val scope: CoroutineScope,
    private val translations: Translations,
    private val dataManager: DataManager,
    private val mapFacade: MapFacade,
    private val miniGames: Set<MiniGame>,
    private val currentGame: () -> MiniGame?,
    private val onForceGame: (MiniGame) -> Unit,
    private val onSkip: () -> SkipResult,
) {
    private val gameChooser = OptionChooser<MiniGame>(
        ApConstants.identifier("force_game"), translations,
        { _ -> Component.literal("Force Game") },
        { player, game -> IconMaker.createIcon(game, player, translations) },
        { player, game -> translations.translate(player, game.titleKey) },
        { game, player ->
            onForceGame(game)
            player.sendSystemMessage(Component.literal("Forcing mini-game \"${game.id}\""))
        }
    )

    private val mapChooser = OptionChooser<GameMapRef>(
        ApConstants.identifier("force_map"), translations,
        { _ -> Component.literal("Force Map") },
        { player, map -> IconMaker.createIcon(map, player, translations, dataManager) },
        { player, map -> map.getName(translations.getLanguage(player)) },
        { map, player ->
            val mapId = map.levelId
            mapFacade.forceMap(mapId)
            player.sendSystemMessage(Component.literal("Next map will be \"$mapId\""))
        }
    )

    fun init(hooks: HookRegistrar) {
        giveItems(PlayerLookup.all(server))

        PlayerInteractionHooks.USE_ITEM.registerWith(hooks) { player, _, hand ->
            if (player !is ServerPlayer || !player.isGameMaster()) {
                return@registerWith InteractionResult.PASS
            }

            val stack = player.getItemInHand(hand)

            when {
                stack.isOf(Items.TOTEM_OF_UNDYING) -> {
                    openGamePicker(player)

                    InteractionResult.SUCCESS_SERVER
                }

                stack.isOf(Items.EMERALD_BLOCK) -> {
                    player.sendSystemMessage(Component.literal(onSkip().message))

                    InteractionResult.SUCCESS_SERVER
                }

                stack.isOf(Items.HEART_OF_THE_SEA) -> {
                    openMapPicker(player)

                    InteractionResult.SUCCESS_SERVER
                }

                else -> {
                    InteractionResult.PASS
                }
            }
        }

        PlayerConnectionHooks.JOIN.registerWith(hooks) { player -> giveItems(player) }

        gameChooser.init(hooks)
        mapChooser.init(hooks)
    }

    fun giveItems(players: Iterable<ServerPlayer>) {
        for (player in players) {
            giveItems(player)
        }
    }

    fun giveItems(player: ServerPlayer) {
        if (!player.isGameMaster()) return

        player.inventory.setItem(0, ItemStack(Items.TOTEM_OF_UNDYING).apply {
            val label = Component.literal("Select Game")
                .withStyle { it.withItalic(false).applyFormat(ChatFormatting.YELLOW) }

            set(DataComponents.ITEM_NAME, label)
        })

        player.inventory.setItem(1, ItemStack(Items.EMERALD_BLOCK).apply {
            val label = Component.literal("Skip Preparation")
                .withStyle { it.withItalic(false).applyFormat(ChatFormatting.GREEN) }

            set(DataComponents.CUSTOM_NAME, label)
        })

        if (currentGame()?.usesMaps == true) {
            player.inventory.setItem(8, ItemStack(Items.HEART_OF_THE_SEA).apply {
                val label = Component.literal("Select Map")
                    .withStyle { it.withItalic(false).applyFormat(ChatFormatting.YELLOW) }

                set(DataComponents.CUSTOM_NAME, label)
            })
        } else {
            player.inventory.setItem(8, ItemStack.EMPTY)
        }
    }

    private fun openGamePicker(player: ServerPlayer) {
        gameChooser.open(player, miniGames)
    }

    private fun openMapPicker(player: ServerPlayer) {
        val gameId = currentGame()?.id

        if (gameId == null) {
            player.sendSystemMessage(Component.literal("No maps found").withStyle(ChatFormatting.RED))
            return
        }

        scope.launch {
            val maps = try {
                mapFacade.listMaps(gameId)
            } catch (e: MapException) {
                logger.error("Failed to list maps for {}", gameId, e)
                player.sendSystemMessage(Component.literal("Failed to list maps").withStyle(ChatFormatting.RED))
                return@launch
            }

            mapChooser.open(player, maps)
        }
    }
}
