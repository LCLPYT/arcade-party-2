package work.lclpnet.ap2.mode_default.activity.preparation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.fabricmc.fabric.api.networking.v1.PlayerLookup
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import org.slf4j.Logger
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.api.music.SongCache
import work.lclpnet.ap2.api.music.SongWrapper
import work.lclpnet.ap2.api.music.WeightedSong
import work.lclpnet.ap2.ext.mc.playNotifySound
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.impl.data.DataManager
import work.lclpnet.ap2.impl.music.MusicHelper
import work.lclpnet.ap2.impl.util.title.AnimatedTitle
import work.lclpnet.ap2.impl.util.title.NextGameTitleAnimation
import work.lclpnet.kibu.scheduler.api.Scheduler
import work.lclpnet.kibu.translate.Translations
import work.lclpnet.kibu.translate.text.FormatWrapper

private const val SONG_VOLUME = 0.4f

class NextGameAnnouncer(
    private val server: MinecraftServer,
    private val logger: Logger,
    private val scheduler: Scheduler,
    private val scope: CoroutineScope,
    private val translations: Translations,
    private val dataManager: DataManager,
    private val songCache: SongCache,
    private val song: WeightedSong?,
) {
    private var animatedTitle: AnimatedTitle? = null
    private var playingSong: SongWrapper? = null

    private val players get() = PlayerLookup.all(server)

    fun announce(miniGame: MiniGame) {
        if (song == null) {
            logger.warn("The next game song wasn't found, fallback to default sound")
        }

        animatedTitle?.stop()

        val animatedTitle = AnimatedTitle()
        this.animatedTitle = animatedTitle

        val playedNextMsg = translations.translateText("ap2.prepare.will_be_played_next")
            .withStyle(ChatFormatting.GREEN)

        val separator = Component.literal(ApConstants.SEPARATOR)
            .withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.STRIKETHROUGH, ChatFormatting.BOLD)

        val author = dataManager.string(miniGame.author)

        val players = players

        for (player in players) {
            player.sendSystemMessage(separator)

            val gameTitle = translations.translateText(player, miniGame.titleKey)
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)

            player.sendSystemMessage(gameTitle)

            val descriptionKey = miniGame.descriptionKey
            val descArgs = miniGame.descriptionArguments(translations)

            val description = translations.translateText(player, descriptionKey, *descArgs)
                .withStyle(ChatFormatting.GREEN)

            player.sendSystemMessage(description)

            val createdBy = translations.translateText(
                player, "ap2.prepare.created_by",
                FormatWrapper.styled(author, ChatFormatting.YELLOW)
            ).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)

            player.sendSystemMessage(Component.literal(""))
            player.sendSystemMessage(createdBy)

            player.sendSystemMessage(separator)

            animatedTitle.add(NextGameTitleAnimation(player, gameTitle, playedNextMsg.translateFor(player)))

            if (song == null) {
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 1f)
            }
        }

        animatedTitle.start(scheduler, 2)

        if (song != null && !players.isEmpty()) {
            scope.launch {
                val wrapper = MusicHelper.playSong(song, SONG_VOLUME, players, server, songCache, logger)

                playingSong?.stop()
                playingSong = wrapper
            }
        }
    }

    fun announceInvalid(miniGame: MiniGame) {
        val gameTitle = translations.translateText(miniGame.titleKey).withStyle(ChatFormatting.YELLOW)
        val msg =
            translations.translateText("ap2.prepare.game_cannot_be_played", gameTitle).withStyle(ChatFormatting.RED)

        msg.acceptEach(players) { player, text ->
            player.sendSystemMessage(text)
            player.playNotifySound(SoundEvents.WITHER_HURT, SoundSource.PLAYERS, 0.4f, 0.9f)
        }
    }

    fun stop() {
        animatedTitle?.stop()
        playingSong?.stop()
    }
}
