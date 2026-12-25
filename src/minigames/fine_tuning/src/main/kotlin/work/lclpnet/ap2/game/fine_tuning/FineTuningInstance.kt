package work.lclpnet.ap2.game.fine_tuning

import net.minecraft.server.level.ServerLevel
import work.lclpnet.ap2.api.stats.CommonStats
import work.lclpnet.ap2.api.stats.Stat
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.ap2.game.base.FFAGameInstance
import work.lclpnet.ap2.game.util.*
import work.lclpnet.ap2.impl.map.getList
import work.lclpnet.game.map.GameMap
import java.util.*

const val MELODY_COUNT = 2

val PitchChanges = Stat("pitch_changes", 0)
val Probes = Stat("probes", 0)
val Replays = Stat("replays", 0)
val MelodiesCompleted = Stat("melodies_completed", 0)
val CorrectNotes = Stat("correct_notes", 0)

class FineTuningInstance(
    gameHandle: MiniGameHandle,
    level: ServerLevel,
    map: GameMap,
    private val setup: FineTuningSetup,
) : FFAGameInstance(gameHandle, level, map) {

    override val data = useDataContainer(::finaleCompatibleIntScoreContainer)
    private val stats = useFFAStats(winManager, data, CommonStats.IntScore, listOf(
        PitchChanges, Probes, Replays, MelodiesCompleted, CorrectNotes
    ))
    private val announcer = useAnnouncer()
    private lateinit var tuningPhase: TuningPhase

    init {
        useSurvivalMode()
    }

    override fun prepare() {
        val locations = map.properties.getList("room-note-blocks")
        val noteBlockLocations = FineTuningSetup.readNoteBlockLocations(locations, gameHandle.logger)
        setup.teleportParticipants(noteBlockLocations)

        val rooms: Map<UUID, FineTuningRoom> = setup.rooms

        tuningPhase = TuningPhase(gameHandle, rooms, data, stats, ::startStagePhase, level, announcer)
        tuningPhase.init()
        tuningPhase.giveBooks()
    }

    override fun go() {
        tuningPhase.beginListen()
    }

    private fun startStagePhase() {
        tuningPhase.unload()

        val stagePhase = StagePhase(gameHandle, tuningPhase.records, map, level, winManager)
        stagePhase.beginStage()
    }
}
