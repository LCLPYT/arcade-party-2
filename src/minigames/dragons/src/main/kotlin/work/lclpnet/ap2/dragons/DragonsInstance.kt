package work.lclpnet.ap2.dragons

import net.minecraft.server.level.ServerLevel
import net.minecraft.world.item.DyeColor
import work.lclpnet.ap2.dragons.kit.DragonLeapKit
import work.lclpnet.ap2.dragons.kit.FlasherKit
import work.lclpnet.ap2.ext.players
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.ap2.game.base.EliminationGameInstance
import work.lclpnet.ap2.game.kit.KitHandler
import work.lclpnet.ap2.game.util.GameStartSequence
import work.lclpnet.game.map.GameMap
import java.util.Random

class DragonsInstance(
    gameHandle: MiniGameHandle,
    level: ServerLevel,
    map: GameMap,
    val schema: DragonEscapeMapSchema
) : EliminationGameInstance(gameHandle, level, map) {

    val random = Random()
    val playerColors = gameHandle.colorPreferences.assign(players(), random)
    val kitHandler = KitHandler.create(gameHandle, level) { kitHandle ->
        listOf(
            DragonLeapKit(kitHandle) { player -> playerColors[player.uuid] },
            FlasherKit(kitHandle),
        )
    }

    override fun prepare() {
        setupKits()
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
    }
}
