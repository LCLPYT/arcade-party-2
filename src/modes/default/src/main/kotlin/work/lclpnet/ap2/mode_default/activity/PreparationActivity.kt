package work.lclpnet.ap2.mode_default.activity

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
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.numbers.StyledFormat
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.scores.DisplaySlot
import net.minecraft.world.scores.criteria.ObjectiveCriteria
import work.lclpnet.activity.Activity
import work.lclpnet.activity.ComponentActivity
import work.lclpnet.activity.component.ComponentBundle
import work.lclpnet.activity.component.builtin.BossBarComponent
import work.lclpnet.activity.component.builtin.BuiltinComponents
import work.lclpnet.activity.component.builtin.BuiltinComponents.SCHEDULER
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.api.base.GameStartContext
import work.lclpnet.ap2.api.music.WeightedSong
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.impl.activity.ArcadePartyComponents
import work.lclpnet.ap2.impl.base.GameQueue
import work.lclpnet.ap2.impl.map.MapFacade
import work.lclpnet.ap2.impl.music.MusicHelper
import work.lclpnet.ap2.impl.util.Fireworks
import work.lclpnet.ap2.mode_default.activity.preparation.GameQueueDisplay
import work.lclpnet.ap2.mode_default.activity.preparation.NextGameAnnouncer
import work.lclpnet.ap2.mode_default.activity.preparation.NextGamePicker
import work.lclpnet.ap2.mode_default.activity.preparation.PreparationAdminTools
import work.lclpnet.ap2.mode_default.activity.preparation.PreparationIntro
import work.lclpnet.ap2.mode_default.activity.preparation.openPreparationMap
import work.lclpnet.ap2.mode_default.api.SkipResult
import work.lclpnet.ap2.mode_default.api.Skippable
import work.lclpnet.ap2.mode_default.cmd.ForceMapCommand
import work.lclpnet.ap2.mode_default.cmd.SkipCommand
import work.lclpnet.ap2.mode_default.cmd.SpectatorCommand
import work.lclpnet.ap2.mode_default.util.*
import work.lclpnet.ap2.util.MinecraftDispatcher
import work.lclpnet.ap2.util.scoreboard.CustomScoreboardManager
import work.lclpnet.gaco.dynamic_entities.DynamicEntityManager
import work.lclpnet.game.map.GameMap
import work.lclpnet.game.map.spawnPosition
import work.lclpnet.game.util.BossBarTimer
import work.lclpnet.game.util.ProtectorComponent
import work.lclpnet.kibu.hook.HookRegistrar
import work.lclpnet.kibu.scheduler.Ticks
import work.lclpnet.kibu.scheduler.api.RunningTask
import work.lclpnet.kibu.scheduler.api.TaskHandle
import java.lang.Runnable
import kotlin.random.Random
import kotlin.time.Clock

private val GAME_ANNOUNCE_DELAY = Ticks.seconds(3)
private val PREPARATION_TIME = Ticks.seconds(18)
private val GAME_SONG_ID = ApConstants.identifier("game/ap2_game")
private val INTRO_SONG_ID = ApConstants.identifier("game/ap2_start")

class PreparationActivity(
    private val args: ApBaseArgs,
    private val playIntro: Boolean = false,
) : ComponentActivity(
    args.miniGameArgs.server,
    args.miniGameArgs.logger
), Skippable, GameStartContext {

    private val random = Random(Clock.System.now().toEpochMilliseconds())
    private val activityConfigurator: BaseActivityConfigurator = BaseActivityConfigurator(this, args)
    private var time = 0
    private var skipped = false
    private var intro: PreparationIntro? = null
    private var gameForced = false
    private var miniGame: MiniGame? = null
    private var taskHandle: TaskHandle? = null
    private var bossBarTimer: BossBarTimer? = null
    private var announcer: NextGameAnnouncer? = null
    private lateinit var picker: NextGamePicker
    private lateinit var adminTools: PreparationAdminTools
    private var onScoreUpdate: Runnable? = null
    private val scope = CoroutineScope(MinecraftDispatcher(args.miniGameArgs.server) + SupervisorJob())
    private var gameQueueDisplay: GameQueueDisplay? = null
    private var nextGameSong: WeightedSong? = null
    private var introSong: WeightedSong? = null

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
            if (playIntro) {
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

        stopPresentation()

        args.forceGameCommand.gameEnforcer = { game -> args.gameQueue.setNextGame(game) }

        if (onScoreUpdate != null) {
            args.scoreManager.onChange.unregister(onScoreUpdate)
        }

        gameQueueDisplay?.remove()

        super.stop()
    }

    private fun onReady(level: ServerLevel, map: GameMap) {
        val mapFacade = args.miniGameArgs.mapFacade
        mapFacade.forceMap(null)

        val scoreManager = args.scoreManager

        if (scoreManager.hasClearWinner()) {
            beginWinSequence()
            return
        }

        if (scoreManager.hasMultipleWinners()) {
            args.playerManager.enterFinale(scoreManager.finalists)
        }

        picker = NextGamePicker(
            queue = args.gameQueue,
            context = this,
            isFinale = args.playerManager.isFinale,
            // players close to winning could be sabotaged by their teammates
            teamGamesAllowed = !scoreManager.hasPotentialWinner(),
            maxTries = args.miniGameArgs.miniGames.games.size,
        )

        args.gameQueue.setFilter(picker::isEligible)

        args.playerManager.startPreparation()

        scoreManager.incrementRound()

        scoreManager.onChange.register(Runnable { restartActivity() }.also { onScoreUpdate = it })

        activityConfigurator.resetPlayers()
        activityConfigurator.configureHooks()

        level.waypointManager.breakAllConnections()

        val hooks = component(BuiltinComponents.HOOKS).hooks()
        val scheduler = component(SCHEDULER).scheduler()

        val dynamicEntityManager = DynamicEntityManager(level)

        dynamicEntityManager.init(scheduler, hooks)

        gameQueueDisplay = GameQueueDisplay(
            level = level,
            map = map,
            dynamicEntityManager = dynamicEntityManager,
            translations = args.miniGameArgs.translations,
            queue = args.gameQueue,
            context = this,
            isFinale = args.playerManager.isFinale,
        )

        announcer = NextGameAnnouncer(
            server = server,
            logger = logger,
            scheduler = scheduler,
            scope = scope,
            translations = args.miniGameArgs.translations,
            dataManager = args.miniGameArgs.dataManager,
            songCache = args.sharedSongCache,
            song = nextGameSong,
        )

        setupAdminTools(hooks)
        setupSettingsMenu(hooks)

        if (playIntro) {
            startIntro(level, map)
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
        prepareNextMiniGame()
    }

    private fun startIntro(level: ServerLevel, map: GameMap) {
        intro = PreparationIntro(
            server = server,
            scheduler = component(SCHEDULER).scheduler(),
            scope = scope,
            translations = args.miniGameArgs.translations,
            fireworks = Fireworks(level, map.spawnPosition, 30.0, random),
            playSong = {
                introSong?.let {
                    MusicHelper.playSong(it, 1.0f, players, server, args.sharedSongCache, logger)
                }
            },
            onFinished = ::beginRegular,
        ).also { it.start() }
    }

    override fun skip(): SkipResult {
        val intro = this.intro

        if (intro != null && !intro.isOver) {
            intro.finish()
            return SkipResult.INTRO
        }

        if (skipped) return SkipResult.ALREADY_SKIPPED

        skipped = true

        return SkipResult.PREPARATION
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
            miniGame = picker.pick(forced = gameForced)
        }

        gameQueueDisplay?.update(miniGame)
        startTimer().whenDone(::onTimerEnded)

        taskHandle = component(SCHEDULER).scheduler()
            .interval(1, ::tick)

        adminTools.giveItems(players)
    }

    private fun showLeaderboard() {
        val scoreboard = component(ArcadePartyComponents.SCORE_BOARD)
            .scoreboardManager(args.miniGameArgs::translations)

        val leaderboard = PreparationLeaderboard(
            server, args.miniGameArgs.translations, args.scoreManager, args.playerManager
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

    private fun tick(task: RunningTask) {
        val t = time++

        // not yet picked, e.g. because another game was just forced
        val miniGame = this.miniGame ?: return

        if (!miniGame.canBePlayed(this)) {
            announcer?.announceInvalid(miniGame)
            reset()
            return
        }

        if (skipped || timedLogic(t, miniGame)) {
            task.cancel()
            bossBarTimer?.stop()
        }
    }

    private fun timedLogic(t: Int, miniGame: MiniGame): Boolean {
        if (gameForced) {
            if (t == 0) {
                announcer?.announce(miniGame)
            }
        } else {
            if (t == GAME_ANNOUNCE_DELAY - 40) {
                // "The next game will be %s"
                args.miniGameArgs.translations.translateText("ap2.prepare.next_game")
                    .withStyle(ChatFormatting.GRAY)
                    .sendTo(players)
            } else if (t == GAME_ANNOUNCE_DELAY) {
                announcer?.announce(miniGame)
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
        stopPresentation()

        try {
            args.activitySwitcher.switchTo(activity)
        } catch (t: Throwable) {
            args.miniGameArgs.logger.error("Failed to switch activity", t)
        }
    }

    private fun stopPresentation() {
        intro?.cancel()
        announcer?.stop()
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
        this.skipped = false
    }

    private fun setupSettingsMenu(hooks: HookRegistrar) {
        val settingsMenu = SettingsMenu(args.miniGameArgs.translations, args.colorPreferences)

        settingsMenu.init(hooks)
        settingsMenu.giveItems(args.playerManager)
    }

    private fun setupAdminTools(hooks: HookRegistrar) {
        val container = args.miniGameArgs

        adminTools = PreparationAdminTools(
            server = server,
            logger = logger,
            scope = scope,
            translations = container.translations,
            dataManager = container.dataManager,
            mapFacade = container.mapFacade,
            miniGames = container.miniGames.games,
            currentGame = { miniGame },
            onForceGame = ::forceGame,
            onSkip = ::skip,
        ).also { it.init(hooks) }
    }

    private val players get() = PlayerLookup.all(server)
}
