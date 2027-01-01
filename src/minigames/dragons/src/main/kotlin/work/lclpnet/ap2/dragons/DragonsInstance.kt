package work.lclpnet.ap2.dragons

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.level.gamerules.GameRules
import work.lclpnet.ap2.api.stats.CommonStats.DamageDealt
import work.lclpnet.ap2.api.stats.CommonStats.DistanceMoved
import work.lclpnet.ap2.api.stats.CommonStats.TimeSurvived
import work.lclpnet.ap2.api.stats.Stat
import work.lclpnet.ap2.dragons.kit.*
import work.lclpnet.ap2.ext.*
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.ap2.game.base.EliminationGameInstance
import work.lclpnet.ap2.game.kit.KitHandler
import work.lclpnet.ap2.game.kit.hasKitEquipped
import work.lclpnet.ap2.game.util.GameStartSequence
import work.lclpnet.ap2.game.util.useFFAStats
import work.lclpnet.ap2.game.util.useOldCombat
import work.lclpnet.ap2.game.util.useProtector
import work.lclpnet.ap2.game.util.whenBelowCriticalHeight
import work.lclpnet.ap2.impl.util.VanishManager
import work.lclpnet.ap2.util.skin.SkinManager
import work.lclpnet.ap2.util.useGameRules
import work.lclpnet.game.impl.prot.ProtectionTypes
import work.lclpnet.game.map.GameMap
import work.lclpnet.kibu.hook.entity.EntityDamageCallback
import work.lclpnet.kibu.hook.util.PositionRotation
import work.lclpnet.kibu.translate.text.TranslatedText
import java.util.*
import kotlin.time.Duration.Companion.seconds

val TimesTargeted = Stat("times_targeted", 0)
val AttacksDodged = Stat("attacks_dodged", 0)
val DragonsScaredOff = Stat("dragons_scared_off", 0)

class DragonsInstance(
    gameHandle: MiniGameHandle,
    level: ServerLevel,
    map: GameMap,
    schema: DragonEscapeMapSchema,
) : EliminationGameInstance(gameHandle, level, map) {

    val random = Random()
    val playerColors = gameHandle.colorPreferences.assign(players(), random)

    private val dragonSpawn: PositionRotation = schema.dragonsSpawn ?: run {
        logger.error("No dragon spawn defined in map schema")
        PositionRotation(0.0, 0.0, 0.0, 0f, 0f)
    }

    private val vanishManager = VanishManager.setup(gameHandle)
    private val skinManager = SkinManager.setup(gameHandle)

    val stats = useFFAStats(winManager, listOf(
        TimeSurvived, TimesTargeted, AttacksDodged, DistanceMoved, DamageDealt, DragonsScaredOff
    ))

    val dragonController = DragonController(
        level,
        random,
        DragonOrbit.of(schema.mapBounds, dragonSpawn),
        players(),
        schema.mapBounds,
        isHidden = vanishManager::isVanished,
        onTargeted = { player -> stats.increment(player, TimesTargeted) },
        onDodged = { player -> stats.increment(player, AttacksDodged) },
    )

    val kitHandler = KitHandler.create(gameHandle, level) { kitHandle ->
        listOf(
            DragonLeapKit(kitHandle) { player -> playerColors[player.uuid] },
            FlasherKit(kitHandle, dragonController),
            NinjaKit(kitHandle, vanishManager) { player -> playerColors[player.uuid] },
            TankKit(kitHandle),
            FighterKit(kitHandle, dragonController, stats),
            ShadowDemonKit(kitHandle, skinManager, players()),
        )
    }

    private val ninjaKit: NinjaKit = kitHandler.manager.get()
    private val fighterKit: FighterKit = kitHandler.manager.get()
    private val shadowDemonKit: ShadowDemonKit = kitHandler.manager.get()

    override fun prepare() {
        kitHandler.setup()
        setupDeath()
        useRemainingPlayersDisplay()
        useOldCombat()

        trackSurvivalTime(stats)
        useSurvivalTimeDetail()

        winManager.addListener(skinManager::destroy)

        useGameRules {
            set(GameRules.MOB_GRIEFING, true)
        }
    }

    override fun configureStartup(sequence: GameStartSequence) {
        val delay = KitHandler.DEFAULT_TIMER_DURATION
        kitHandler.startKitSelectionTimer(this, delay + sequence.initialDelay)
        sequence.extraDelay += delay

        super.configureStartup(sequence)
    }

    private fun setupDeath() {
        // like useSmoothDeath() and eliminateBelowCriticalHeight(), but shadow demons can escape
        onDeathOf<ServerPlayer> { player, source ->
            if (shadowDemonKit.tryTransfer(player)) return@onDeathOf

            onDeath(player, source.entity)
            eliminate(player, source)
        }

        whenBelowCriticalHeight { player ->
            if (!shadowDemonKit.tryTransfer(player)) {
                eliminate(player)
            }
        }
    }

    override fun eliminate(player: ServerPlayer, source: DamageSource?, customMsg: TranslatedText?) {
        if (isParticipating(player)) {
            eliminateLinkedDemons(player)
        }

        super.eliminate(player, source, customMsg)
    }

    /** Shadow demons die before their shadow, so that the last two players can't draw. */
    private fun eliminateLinkedDemons(player: ServerPlayer) {
        val deathMessages = gameHandle.deathMessages

        for (shadowByDemon in shadowDemonKit.takeLinkedDemons(player)) {
            eliminateAll(shadowByDemon.keys) { demon ->
                deathMessages.root(
                    "shadow_demon.died_with_shadow",
                    deathMessages.wrap(demon),
                    deathMessages.wrap(shadowByDemon.getValue(demon))
                )
            }
        }
    }

    override fun onEliminated(player: ServerPlayer) {
        ninjaKit.reveal(player)

        super.onEliminated(player)
    }

    override fun participantRemoved(player: ServerPlayer) {
        shadowDemonKit.onPlayerRemoved(player)

        super.participantRemoved(player)
    }

    override fun go() {
        kitHandler.disableKitChanger()
        kitHandler.enableItemUsage()

        scheduleSpawnDragons()

        trackDistanceMoved(stats)

        runEveryTick { dragonController.tick() }

        EntityDamageCallback.HOOK.registerWith(gameHandle.hooks) { entity, source, _ ->
            val dragon = source.entity

            if (entity is ServerPlayer && dragon is EnderDragon) {
                dragonController.onPlayerHurt(dragon, entity)
            }

            false
        }

        useProtector {
            ProtectionTypes.ALLOW_DAMAGE.allow(this) { entity, source ->
                when (entity) {
                    is ServerPlayer -> source.entity is EnderDragon
                    is EnderDragon -> fighterKit.canDamageDragons(source.entity)
                    else -> false
                }
            }

            ProtectionTypes.PICKUP_PROJECTILE.allow(this) { player, projectile ->
                projectile.owner == player
            }

            ProtectionTypes.MOB_GRIEFING.allow(this) { entity, _ ->
                entity is EnderDragon
            }

            ProtectionTypes.HUNGER.allow(this) { player ->
                player !is ServerPlayer || !kitHandler.manager.hasKitEquipped<NinjaKit>(player)
            }
        }
    }

    fun scheduleSpawnDragons() {
        val dragonSpawnIntervalTicks = (map.properties["dragonSpawnIntervalTicks"] as? Number)
            ?.toLong()?.coerceAtLeast(0) ?: 30.seconds.inWholeTicks

        val maxDragons = (map.properties["maxDragons"] as? Number)?.toInt() ?: 3

        runEvery(dragonSpawnIntervalTicks.ticks) {
            if (dragonController.dragonCount < maxDragons) {
                dragonController.spawnDragon(dragonSpawn)
            }
        }
    }
}
