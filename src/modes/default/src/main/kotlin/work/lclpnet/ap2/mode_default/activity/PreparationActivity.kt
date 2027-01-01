package work.lclpnet.ap2.mode_default.activity

import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import net.fabricmc.fabric.api.networking.v1.PlayerLookup
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandPermissionLevels
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.TextColor
import net.minecraft.network.chat.numbers.StyledFormat
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.Display
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.phys.Vec3
import net.minecraft.world.scores.DisplaySlot
import net.minecraft.world.scores.criteria.ObjectiveCriteria
import org.joml.Vector3d
import org.slf4j.Logger
import work.lclpnet.activity.Activity
import work.lclpnet.activity.ComponentActivity
import work.lclpnet.activity.component.ComponentBundle
import work.lclpnet.activity.component.builtin.BossBarComponent
import work.lclpnet.activity.component.builtin.BuiltinComponents
import work.lclpnet.activity.component.builtin.BuiltinComponents.SCHEDULER
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.api.base.GameStartContext
import work.lclpnet.ap2.api.music.SongWrapper
import work.lclpnet.ap2.api.music.WeightedSong
import work.lclpnet.ap2.ext.inWholeTicks
import work.lclpnet.ap2.ext.mc.isOf
import work.lclpnet.ap2.ext.mc.playNotifySound
import work.lclpnet.ap2.ext.ticks
import work.lclpnet.ap2.game.GameType
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.game.util.PlayerUtil
import work.lclpnet.ap2.impl.activity.ArcadePartyComponents
import work.lclpnet.ap2.impl.base.GameQueue
import work.lclpnet.ap2.impl.data.DataManager
import work.lclpnet.ap2.impl.map.*
import work.lclpnet.ap2.impl.music.MusicHelper
import work.lclpnet.ap2.impl.util.ColorUtil
import work.lclpnet.ap2.impl.util.Fireworks
import work.lclpnet.ap2.impl.util.IconMaker
import work.lclpnet.ap2.impl.util.title.AnimatedTitle
import work.lclpnet.ap2.impl.util.title.NextGameTitleAnimation
import work.lclpnet.ap2.mode_default.ApMiniGameArgs
import work.lclpnet.ap2.mode_default.api.Skippable
import work.lclpnet.ap2.mode_default.cmd.ForceMapCommand
import work.lclpnet.ap2.mode_default.cmd.SkipCommand
import work.lclpnet.ap2.mode_default.cmd.SpectatorCommand
import work.lclpnet.ap2.mode_default.util.*
import work.lclpnet.ap2.util.MinecraftDispatcher
import work.lclpnet.ap2.util.scoreboard.CustomScoreboardManager
import work.lclpnet.gaco.dynamic_entities.DynamicEntityManager
import work.lclpnet.gaco.scene.MixedMountContext
import work.lclpnet.gaco.scene.Object3d
import work.lclpnet.gaco.scene.Scene
import work.lclpnet.gaco.scene.`object`.TranslatedTextDisplayObject
import work.lclpnet.game.api.LevelOptions
import work.lclpnet.game.map.GameMap
import work.lclpnet.game.map.GameMapRef
import work.lclpnet.game.map.spawnPosition
import work.lclpnet.game.util.BossBarTimer
import work.lclpnet.game.util.ProtectorComponent
import work.lclpnet.kibu.hook.HookRegistrar
import work.lclpnet.kibu.hook.entity.PlayerInteractionHooks
import work.lclpnet.kibu.hook.player.PlayerConnectionHooks
import work.lclpnet.kibu.scheduler.Ticks
import work.lclpnet.kibu.scheduler.api.RunningTask
import work.lclpnet.kibu.scheduler.api.TaskHandle
import work.lclpnet.kibu.scheduler.api.TaskScheduler
import work.lclpnet.kibu.title.Title
import work.lclpnet.kibu.translate.Translations
import work.lclpnet.kibu.translate.text.FormatWrapper
import java.lang.Runnable
import kotlin.math.floor
import kotlin.math.max
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds


private val GAME_ANNOUNCE_DELAY = Ticks.seconds(3)
private val PREPARATION_TIME = Ticks.seconds(18)
private val GAME_SONG_ID = ApConstants.identifier("game/ap2_game")
private val INTRO_SONG_ID = ApConstants.identifier("game/ap2_start")

class PreparationActivity(
    private val args: ApBaseArgs,
    private val intro: Boolean = false,
    ) : ComponentActivity(
    args.miniGameArgs.server,
    args.miniGameArgs.logger
), Skippable, GameStartContext {

    private val random = Random(Clock.System.now().toEpochMilliseconds())
    private var gameChooser: OptionChooser<MiniGame>? = null
    private var mapChooser: OptionChooser<GameMapRef>? = null
    private val activityConfigurator: BaseActivityConfigurator = BaseActivityConfigurator(this, args)
    private var time = 0
    override var isSkip = false
    private var gameForced = false
    private var miniGame: MiniGame? = null
    private var taskHandle: TaskHandle? = null
    private var bossBarTimer: BossBarTimer? = null
    private var animatedTitle: AnimatedTitle? = null
    private var playingSong: SongWrapper? = null
    private var onScoreUpdate: Runnable? = null
    private val scope = CoroutineScope(MinecraftDispatcher(args.miniGameArgs.server) + SupervisorJob())
    private lateinit var level: ServerLevel
    private lateinit var map: GameMap
    private var dynamicEntityManager: DynamicEntityManager? = null
    private var gameQueueDisplays = mutableListOf<Object3d>()
    private var nextGameSong: WeightedSong? = null
    private var introSong: WeightedSong? = null
    private var teamGamesAllowed = true

    override val participants: Set<ServerPlayer>
        get() = args.playerManager.asSet

    override fun registerComponents(componentBundle: ComponentBundle) {
        componentBundle.add(SCHEDULER)
            .add(BuiltinComponents.BOSS_BAR)
            .add(BuiltinComponents.HOOKS)
            .add(BuiltinComponents.COMMANDS)
            .add(ProtectorComponent.KEY)
            .add(ArcadePartyComponents.SCORE_BOARD)
    }

    override fun start() {
        super.start()

        args.viewDistanceManager.reset()

        activityConfigurator.configureProtector()

        args.tablistManager.setPreparation()
        args.tablistManager.update()

        scope.launch {
            try {
                val [world, map] = coroutineScope {
                    val setup = async {
                        openPreparationMap(args.miniGameArgs.mapFacade)
                    }

                    loadAssets()

                    setup.await()
                }

                onReady(world, map)
            } catch (t: Throwable) {
                if (t is CancellationException) {
                    ensureActive()
                }

                args.miniGameArgs.logger.error("Failed to setup preparation activity", t)
            }
        }
    }

    private suspend fun loadAssets() {
        val nextGameSong = scope.async {
            args.miniGameArgs.songManager.getSong(GAME_SONG_ID)
        }

        val introSong = scope.async {
            if (intro) {
                args.miniGameArgs.songManager.getSong(INTRO_SONG_ID)
            } else {
                null
            }
        }

        this.nextGameSong = nextGameSong.await()
        this.introSong = introSong.await()
    }

    override fun stop() {
        scope.cancel()

        args.forceGameCommand.gameEnforcer = { game -> args.gameQueue.setNextGame(game) }

        if (onScoreUpdate != null) {
            args.scoreManager.onChange.unregister(onScoreUpdate)
        }

        removeGameQueue()

        super.stop()
    }

    private fun onReady(level: ServerLevel, map: GameMap) {
        this.level = level
        this.map = map

        val mapFacade: MapFacade = args.miniGameArgs.mapFacade
        mapFacade.forceMap(null)  // reset forced map

        val scoreManager: ScoreManager = args.scoreManager

        if (scoreManager.hasClearWinner()) {
            beginWinSequence()
            return
        }

        if (scoreManager.hasMultipleWinners()) {
            args.playerManager.enterFinale(scoreManager.finalists)
        }

        // players close to winning could be sabotaged by their teammates
        teamGamesAllowed = !scoreManager.hasPotentialWinner()

        // remove games from the queue that are not eligible right now
        args.gameQueue.setFilter(::isGameEligible)

        args.playerManager.startPreparation()

        scoreManager.incrementRound()

        scoreManager.onChange.register(Runnable { restartActivity() }.also { onScoreUpdate = it })

        activityConfigurator.resetPlayers()
        activityConfigurator.configureHooks()

        level.waypointManager.breakAllConnections()

        val hooks = component(BuiltinComponents.HOOKS).hooks()
        val scheduler = component(SCHEDULER).scheduler()

        dynamicEntityManager = DynamicEntityManager(level)
        dynamicEntityManager!!.init(scheduler, hooks)

        setupAdminItems(hooks)
        setupSettingsMenu(hooks)

        if (intro) {
            val delay = PlayerUtil.getLoadingDelay(players.count()) - 3.seconds

            scheduler.timeout(delay.inWholeTicks) { ->
                when (val song = introSong) {
                    is WeightedSong -> startSong(song, 1.0f) {
                        beginIntro(it)
                    }
                    else -> beginIntro(null)
                }
            }
        } else {
            beginRegular()
        }

        val commandRegistrar = component(BuiltinComponents.COMMANDS).commands()

        SkipCommand(this).register(commandRegistrar)
        ForceMapCommand(mapFacade, scope, args.miniGameArgs.logger) { miniGame }.register(commandRegistrar)

        SpectatorCommand(args.playerManager, args.miniGameArgs.translations, immediate = true) { player ->
            args.miniGameArgs.playerUtil.resetPlayer(player)
            args.miniGameArgs.levelFacade.teleport(player)
        }.register(commandRegistrar)

        args.forceGameCommand.gameEnforcer = { miniGame -> forceGame(miniGame) }
    }

    private fun beginRegular() {
        showLeaderboard()
        displayGameQueue()
        prepareNextMiniGame()
    }

    private fun beginIntro(songHandle: SongWrapper?) {
        val scheduler = component(SCHEDULER).scheduler()
        val translations = args.miniGameArgs.translations

        val duration = 10.seconds

        fun completeIntro() {
            for (player in players) {
                Title.get(player).title(Component.empty(), Component.empty())
            }

            beginRegular()
        }

        fun startFireworkAndTitle(): TaskHandle {
            val fireworks = Fireworks(level, map.spawnPosition, 30.0, random)

            val fireworksHandle = fireworks.startFireworks(
                scheduler,
                duration = duration,
                minDelay = 3.ticks,
                maxDelay = 8.ticks,
            )

            val colorCycleDuration = 3.seconds
            val title = translations.translateText("game.ap2.title")
            var time = 0

            val titleTask = scheduler.interval(1) { task ->
                val t = time++

                val hue = time / colorCycleDuration.inWholeTicks.toFloat() * 360
                val color = ColorUtil.hsvToRgb(hue, 1f, 1f)

                title.withColor(color).acceptEach(players) { player, text ->
                    Title.get(player).title(text, Component.empty(), 0, 20, 10)
                }

                if (t >= duration.inWholeTicks) {
                    task.cancel()
                }
            }.whenComplete {
                fireworksHandle.stop()

                if (songHandle == null) {
                    completeIntro()
                }
            }

            return titleTask
        }

        translations.translateText("ap2.intro.welcome").withColor(TextColor.GRAY).sendTo(players)

        if (songHandle != null) {
            scheduler.timeout(47) { ->
                val titleTask = startFireworkAndTitle()

                songHandle.whenDone {
                    titleTask.cancel()
                    completeIntro()
                }
            }
        } else {
            startFireworkAndTitle()
        }
    }

    private fun startSong(
        song: WeightedSong,
        volume: Float,
        then: (SongWrapper?) -> Unit = {},
    ) = scope.launch {
        val song = MusicHelper.playSong(song, volume, players, server, args.sharedSongCache, logger)

        playingSong?.stop()
        playingSong = song

        then(song)
    }

    private fun restartActivity() {
        args.scoreManager.decrementRound()

        miniGame?.let {
            args.gameQueue.shiftGame(it)
        }

        switchActivity(PreparationActivity(args))
    }

    private fun prepareNextMiniGame() {
        if (miniGame == null) {
            miniGame = pickNextGame()
        }

        displayGameQueue()
        startTimer().whenDone(::onTimerEnded)

        taskHandle = component(SCHEDULER).scheduler()
            .interval(1, ::tick)

        for (player in players) {
            giveAdminItems(player)
        }
    }

    private fun showLeaderboard() {
        val scoreManager = args.scoreManager
        val scoreboard = component(ArcadePartyComponents.SCORE_BOARD)
            .scoreboardManager(args.miniGameArgs::translations)

        val leaderboard = PreparationLeaderboard(
            server, args.miniGameArgs.translations, scoreManager, args.playerManager
        )

        scoreboard.addVirtualObjective(leaderboard)

        for (player in players) {
            leaderboard.add(player)
        }

        setupPlayerListScoreObjective(scoreboard)
    }

    /**
     * Shows every participant's current score behind their name in the player list (tab list),
     * using a dedicated vanilla objective bound to [DisplaySlot.LIST].
     */
    private fun setupPlayerListScoreObjective(manager: CustomScoreboardManager) {
        val scoreManager = args.scoreManager

        val objective = manager.createObjective(
            "ap2_prep_score", ObjectiveCriteria.DUMMY, Component.empty(),
            ObjectiveCriteria.RenderType.INTEGER, StyledFormat.PLAYER_LIST_DEFAULT
        )

        manager.setDisplay(DisplaySlot.LIST, objective)

        for (player in args.playerManager.asSet) {
            manager.setScore(player, objective, scoreManager.score(player))
        }
    }

    private fun displayGameQueue() {
        val gameQueue = map.properties.optMap("game-queue") ?: return

        val pos = MapUtil.readVec3d(gameQueue.getList("pos"))
        val height = max(1.0, gameQueue.getNumber("height").toDouble())
        val yaw = Math.toRadians(gameQueue.optDouble("yaw", 0.0) + 90f)

        val scene = Scene(MixedMountContext(level, dynamicEntityManager))

        val translations = args.miniGameArgs.translations

        removeGameQueue()

        val frontDisplay = createGameQueueDisplay(scene, pos, yaw, height, translations)
        val backDisplay = createGameQueueDisplay(scene, pos, yaw + Math.PI, height, translations)

        scene.add(frontDisplay)
        scene.add(backDisplay)

        gameQueueDisplays.add(frontDisplay)
        gameQueueDisplays.add(backDisplay)
    }

    private fun createGameQueueDisplay(
        scene: Scene,
        pos: Vec3,
        yaw: Double,
        height: Double,
        translations: Translations
    ): Object3d {
        val display = Object3d(scene)
        display.position.set(pos.x(), pos.y(), pos.z())
        display.rotation.setAngleAxis(yaw, Vector3d(0.0, 1.0, 0.0))

        var offsetY = 0.0
        val textHeight = 0.25

        if (!args.playerManager.isFinale) {
            offsetY = addUpcomingGames(height, translations, offsetY, textHeight, display)
        }

        if (miniGame != null) {
            val obj = TranslatedTextDisplayObject(scene, translations)
            val currentTitle = translations.translateText(miniGame!!.titleKey).withStyle(ChatFormatting.AQUA)

            obj.controller().configure { controller ->
                controller.text = { lang: String ->
                    Component.literal("→ ")
                        .withStyle(ChatFormatting.YELLOW)
                        .append(currentTitle.translateTo(lang))
                }

                controller.displayFlags = Display.TextDisplay.FLAG_USE_DEFAULT_BACKGROUND
            }

            obj.position.set(0.0, offsetY, 0.0)

            offsetY += textHeight

            display.addChild(obj)
        }

        val title = TranslatedTextDisplayObject(scene, translations)

        title.controller().configure { controller ->
            controller.text = translations.translateText("ap2.prepare.game_queue")
                .withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE, ChatFormatting.BOLD)

            controller.displayFlags = Display.TextDisplay.FLAG_USE_DEFAULT_BACKGROUND
        }

        title.position.set(0.0, offsetY, 0.0)

        display.addChild(title)

        return display
    }

    private fun removeGameQueue() {
        for (display in gameQueueDisplays) {
            display.detach()
        }

        gameQueueDisplays.clear()
    }

    private fun addUpcomingGames(
        height: Double,
        translations: Translations,
        offsetY: Double,
        textHeight: Double,
        parent: Object3d,
    ): Double {
        var offsetY = offsetY
        var preview = args.gameQueue.preview()

        val reservedSpace = if (miniGame != null) 2 else 1
        val amount = Math.clamp((floor(height / textHeight).toInt() - reservedSpace).toLong(), 0, preview.size)
        preview = preview.subList(0, amount).reversed()

        for ((game, type) in preview) {
            val obj = TranslatedTextDisplayObject(parent.scene, translations)

            val color = when (type) {
                GameQueue.Type.REGULAR -> ChatFormatting.GREEN
                GameQueue.Type.VOTED -> ChatFormatting.GOLD
                GameQueue.Type.PRIORITY -> ChatFormatting.LIGHT_PURPLE
            }

            val mayPossiblyNotBePlayed = !game.canBePlayed(this)

            obj.controller().configure { controller ->
                val text = translations.translateText(game.titleKey).withStyle(color)

                if (mayPossiblyNotBePlayed) {
                    controller.text = { lang ->
                        Component.literal("⏳ ")
                            .withStyle(ChatFormatting.WHITE)
                            .append(text.translateTo(lang).withStyle(ChatFormatting.ITALIC))
                    }
                } else {
                    controller.text = text
                }

                controller.displayFlags = Display.TextDisplay.FLAG_USE_DEFAULT_BACKGROUND
            }

            obj.position.set(0.0, offsetY, 0.0)

            offsetY += textHeight

            parent.addChild(obj)
        }

        return offsetY
    }

    private fun tick(task: RunningTask) {
        val t = time++

        if (isSkip || timedLogic(t)) {
            task.cancel()
            bossBarTimer!!.stop()
        }
    }

    private fun timedLogic(t: Int): Boolean {
        if (gameConditionsNoLongerMatch()) {
            announceInvalidGame()
            reset()
            return true
        }

        if (gameForced) {
            if (t == 0) {
                announceNextGame()
            }
        } else {
            if (t == GAME_ANNOUNCE_DELAY - 40) {
                // "The next game will be %s"
                args.miniGameArgs.translations.translateText("ap2.prepare.next_game")
                    .withStyle(ChatFormatting.GRAY)
                    .sendTo(players)
            } else if (t == GAME_ANNOUNCE_DELAY) {
                announceNextGame()
            }
        }

        return t == PREPARATION_TIME
    }

    private fun startTimer(): BossBarTimer {
        val bossBars: BossBarComponent = component(BuiltinComponents.BOSS_BAR)
        val scheduler = component(SCHEDULER).scheduler()

        val translations = args.miniGameArgs.translations

        val label = translations.translateText("ap2.prepare.next_game_title")

        val bossBarTimer = BossBarTimer.builder(translations, label)
            .withIdentifier(ApConstants.identifier("prepare"))
            .withDurationTicks(PREPARATION_TIME)
            .build()

        bossBarTimer.addPlayers(players)

        bossBarTimer.start(bossBars, scheduler)

        bossBars.showOnJoin(bossBarTimer.bossBar)

        this.bossBarTimer = bossBarTimer

        return bossBarTimer
    }

    private fun onTimerEnded() {
        if (miniGame == null) {
            prepareNextMiniGame()
            return
        }

        startGame()
    }

    private fun startGame() {
        val miniGame = requireNotNull(miniGame) { "Mini-Game is not set" }

        val activity = MiniGameActivity(miniGame, args)

        switchActivity(activity)
    }

    private fun beginWinSequence() {
        val activity = WinActivity(args)

        switchActivity(activity)
    }

    private fun switchActivity(activity: Activity) {
        if (animatedTitle != null) {
            animatedTitle!!.stop()
        }

        if (playingSong != null) {
            playingSong!!.stop()
        }

        try {
            args.activitySwitcher.switchTo(activity)
        } catch (t: Throwable) {
            args.miniGameArgs.logger.error("Failed to switch activity", t)
        }
    }

    /**
     * Picks the next game.
     */
    private fun pickNextGame(): MiniGame {
        val queue: GameQueue = args.gameQueue

        if (gameForced) {
            return requireNotNull(queue.pollNextGame()) { "Could not determine next game" }
        }

        val maxTries = args.miniGameArgs.miniGames.games.size  // cycle through every registered game once

        repeat(maxTries) {
            val game = requireNotNull(queue.pollNextGame()) { "Next game from queue is null" }

            if (!isGameEligible(game)) return@repeat

            if (game.canBePlayed(this)) {
                return game
            }
        }

        throw IllegalStateException("No game was found that can be played")
    }

    /**
     * Checks whether a game is eligible to be played in the current situation.
     * This does not consider dynamic conditions like the participant count, see [MiniGame.canBePlayed].
     * @param game The game to check.
     * @return Whether the game may be played next.
     */
    private fun isGameEligible(game: MiniGame): Boolean {
        if (args.playerManager.isFinale && !game.canBeFinale(this)) return false

        // teammates of a player who is about to win could sabotage them on purpose
        if (!teamGamesAllowed && game.type == GameType.TEAM) return false

        return true
    }

    private fun forceGame(miniGame: MiniGame) {
        if (this.miniGame === miniGame) return

        val queue: GameQueue = args.gameQueue

        this.miniGame?.let {
            queue.shiftGame(it)
        }

        queue.shiftGame(miniGame)

        reset()

        gameForced = true
    }

    private fun reset() {
        taskHandle?.cancel()
        bossBarTimer?.stop()

        this.time = 0
        this.miniGame = null
        this.gameForced = false
    }

    private fun announceNextGame() {
        val container: ApMiniGameArgs = args.miniGameArgs
        val translations: Translations = container.translations
        val logger: Logger = container.logger
        val scheduler: TaskScheduler? = component(SCHEDULER).scheduler()
        val dataManager: DataManager = container.dataManager

        val nextGameSong = this.nextGameSong

        if (nextGameSong == null) {
            logger.warn("Sound {} wasn't found, fallback to default sound", GAME_SONG_ID)
        }

        if (animatedTitle != null) {
            animatedTitle!!.stop()
        }

        animatedTitle = AnimatedTitle()

        val playedNextMsg = translations.translateText("ap2.prepare.will_be_played_next")
            .withStyle(ChatFormatting.GREEN)

        val separator = Component.literal(ApConstants.SEPARATOR)
            .withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.STRIKETHROUGH, ChatFormatting.BOLD)

        val author = dataManager.string(miniGame!!.author)

        val players = players

        for (player in players) {
            player.sendSystemMessage(separator)

            val gameTitle = translations.translateText(player, miniGame!!.titleKey)
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)

            player.sendSystemMessage(gameTitle)

            val descriptionKey = miniGame!!.descriptionKey
            val descArgs = miniGame!!.descriptionArguments(translations)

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

            animatedTitle!!.add(NextGameTitleAnimation(player, gameTitle, playedNextMsg.translateFor(player)))

            if (nextGameSong == null) {
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 1f)
            }
        }

        animatedTitle!!.start(scheduler, 2)

        if (nextGameSong != null && !players.isEmpty()) {
            startSong(nextGameSong, 0.4f)
        }
    }

    /**
     * Check if the game conditions no longer match.
     * @return Whether the game conditions still match.
     */
    private fun gameConditionsNoLongerMatch(): Boolean {
        if (miniGame == null) {
            // game wasn't picked yet
            return false
        }

        return !miniGame!!.canBePlayed(this)
    }

    /**
     * Announces that the current game is no longer valid and that a new game will be picked.
     */
    private fun announceInvalidGame() {
        val translations: Translations = args.miniGameArgs.translations

        val gameTitle = translations.translateText(miniGame!!.titleKey).withStyle(ChatFormatting.YELLOW)
        val msg =
            translations.translateText("ap2.prepare.game_cannot_be_played", gameTitle).withStyle(ChatFormatting.RED)

        msg.acceptEach(players) { player, text ->
            player.sendSystemMessage(text)
            player.playNotifySound(SoundEvents.WITHER_HURT, SoundSource.PLAYERS, 0.4f, 0.9f)
        }
    }

    private fun setupSettingsMenu(hooks: HookRegistrar) {
        val settingsMenu = SettingsMenu(args.miniGameArgs.translations, args.colorPreferences)

        settingsMenu.init(hooks)
        settingsMenu.giveItems(args.playerManager)
    }

    private fun setupAdminItems(hooks: HookRegistrar) {
        val server = getServer()

        for (player in players) {
            giveAdminItems(player)
        }

        PlayerInteractionHooks.USE_ITEM.registerWith(hooks) { player, _, hand ->
            if (player !is ServerPlayer || !CommandPermissionLevels.LEVEL_GAMEMASTERS.check(server.getProfilePermissions(player.nameAndId()))) {
                return@registerWith InteractionResult.PASS
            }

            val stack = player.getItemInHand(hand)

            when {
                stack.isOf(Items.TOTEM_OF_UNDYING) -> {
                    openGamePicker(player)

                    InteractionResult.SUCCESS_SERVER
                }

                stack.isOf(Items.EMERALD_BLOCK) -> {
                    isSkip = true
                    player.sendSystemMessage(Component.literal("Skipped the preparation phase"))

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

        PlayerConnectionHooks.JOIN.registerWith(hooks) { player -> giveAdminItems(player) }

        val container: ApMiniGameArgs = args.miniGameArgs
        val translations: Translations = container.translations
        val dataManager: DataManager = container.dataManager

        gameChooser = OptionChooser<MiniGame>(
            ApConstants.identifier("force_game"), translations,
            { _ -> Component.literal("Force Game") },
            { player, game -> IconMaker.createIcon(game, player, translations) },
            { player, game -> translations.translate(player, game.titleKey) },
            { game, player ->
                forceGame(game)
                player.sendSystemMessage(Component.literal("Forcing mini-game \"${game.id}\""))
            }
        ).also { it.init(hooks) }

        mapChooser = OptionChooser<GameMapRef>(
            ApConstants.identifier("force_map"), translations,
            { _ -> Component.literal("Force Map") },
            { player, map -> IconMaker.createIcon(map, player, translations, dataManager) },
            { player, map -> map.getName(translations.getLanguage(player)) },
            { map, player ->
                val mapId = map.levelId
                args.miniGameArgs.mapFacade.forceMap(mapId)
                player.sendSystemMessage(Component.literal("Next map will be \"$mapId\""))
            }
        ).also { it.init(hooks) }
    }

    private fun giveAdminItems(player: ServerPlayer) {
        val server = getServer()

        if (!CommandPermissionLevels.LEVEL_GAMEMASTERS.check(server.getProfilePermissions(player.nameAndId()))) return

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

        if (miniGame != null && miniGame!!.usesMaps) {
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
        val games = args.miniGameArgs.miniGames.games.toList()

        gameChooser?.open(player, games)
    }

    private fun openMapPicker(player: ServerPlayer) {
        val gameId = miniGame?.id

        if (gameId == null) {
            player.sendSystemMessage(Component.literal("No maps found").withStyle(ChatFormatting.RED))
            return
        }

        scope.launch {
            val maps = try {
                args.miniGameArgs.mapFacade.listMaps(gameId)
            } catch (e: MapException) {
                args.miniGameArgs.logger.error("Failed to list maps for {}", gameId, e)
                player.sendSystemMessage(Component.literal("Failed to list maps").withStyle(ChatFormatting.RED))
                return@launch
            }

            mapChooser?.open(player, maps)
        }
    }

    private val players get() = PlayerLookup.all(server)
}

/** Opens the level that is used in between mini-games. */
suspend fun openPreparationMap(mapFacade: MapFacade): Pair<ServerLevel, GameMap> =
    mapFacade.openMap("${ApConstants.ID}/preparation", LevelOptions.REUSABLE)
