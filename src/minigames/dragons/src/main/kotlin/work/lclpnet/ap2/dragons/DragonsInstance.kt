package work.lclpnet.ap2.dragons

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.boss.enderdragon.EnderDragon
import net.minecraft.world.level.gamerules.GameRules
import work.lclpnet.ap2.dragons.kit.DragonLeapKit
import work.lclpnet.ap2.dragons.kit.FlasherKit
import work.lclpnet.ap2.ext.*
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.ap2.game.base.EliminationGameInstance
import work.lclpnet.ap2.game.kit.KitHandler
import work.lclpnet.ap2.game.util.GameStartSequence
import work.lclpnet.ap2.game.util.useOldCombat
import work.lclpnet.ap2.game.util.useProtector
import work.lclpnet.ap2.util.useGameRules
import work.lclpnet.game.impl.prot.ProtectionTypes
import work.lclpnet.game.map.GameMap
import work.lclpnet.kibu.hook.util.PositionRotation
import java.util.*
import kotlin.time.Duration.Companion.seconds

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

    val dragonController = DragonController(
        level,
        random,
        DragonOrbit.of(schema.mapBounds, dragonSpawn),
        players(),
        schema.mapBounds,
    )

    val kitHandler = KitHandler.create(gameHandle, level) { kitHandle ->
        listOf(
            DragonLeapKit(kitHandle) { player -> playerColors[player.uuid] },
            FlasherKit(kitHandle, dragonController),
        )
    }

    override fun prepare() {
        setupKits()
        useSmoothDeath()
        useOldCombat()
        eliminateBelowCriticalHeight()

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

    private fun setupKits() {
        kitHandler.setup()
    }

    override fun go() {
        kitHandler.disableKitChanger()
        kitHandler.enableItemUsage()

        scheduleSpawnDragons()

        runEveryTick { dragonController.tick() }

        useProtector {
            ProtectionTypes.ALLOW_DAMAGE.allow(this) { entity, source ->
                entity is ServerPlayer && source.entity is EnderDragon
            }

            ProtectionTypes.MOB_GRIEFING.allow(this) { entity, _ ->
                entity is EnderDragon
            }
        }
    }

    fun scheduleSpawnDragons() {
        val dragonSpawnIntervalTicks = (map.properties["dragonSpawnIntervalTicks"] as? Number)
            ?.toLong()?.coerceAtLeast(0) ?: 30.seconds.inWholeTicks

        val maxDragons = (map.properties["maxDragons"] as? Number)?.toInt() ?: 3
        var dragonCount = 0

        runEvery(dragonSpawnIntervalTicks.ticks) {
            if (dragonCount >= maxDragons) {
                cancel()
                return@runEvery
            }

            dragonCount++

            dragonController.spawnDragon(dragonSpawn)
        }
    }
}
