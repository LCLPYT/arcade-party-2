package work.lclpnet.ap2.mode_default.activity.preparation

import net.minecraft.core.RegistryAccess
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.ItemStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import work.lclpnet.ap2.ApConstants
import work.lclpnet.ap2.api.base.GameStartContext
import work.lclpnet.ap2.game.GameType
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.game.MiniGameFactory
import work.lclpnet.ap2.impl.base.GameQueue

internal class NextGamePickerTest {

    @Test
    fun pick_firstPlayable_returned() {
        val game = StubGame()
        val queue = StubQueue(game, StubGame())

        assertSame(game, picker(queue).pick(forced = false))
        assertEquals(1, queue.games.size)
    }

    @Test
    fun pick_unplayable_skipped() {
        val game = StubGame()

        assertSame(game, picker(StubQueue(StubGame(playable = false), game)).pick(forced = false))
    }

    @Test
    fun pick_finale_onlyFinaleGames() {
        val game = StubGame(finale = true)

        assertSame(game, picker(StubQueue(StubGame(), game), isFinale = true).pick(forced = false))
    }

    @Test
    fun pick_teamGamesNotAllowed_teamGameSkipped() {
        val game = StubGame()
        val queue = StubQueue(StubGame(type = GameType.TEAM), game)

        assertSame(game, picker(queue, teamGamesAllowed = false).pick(forced = false))
    }

    @Test
    fun pick_forced_ignoresAllConditions() {
        val game = StubGame(type = GameType.TEAM, playable = false)
        val picker = picker(StubQueue(game, StubGame()), isFinale = true, teamGamesAllowed = false)

        assertSame(game, picker.pick(forced = true))
    }

    @Test
    fun pick_noPlayable_throwsAfterMaxTries() {
        val queue = StubQueue(*Array(5) { StubGame(playable = false) })

        assertThrows(IllegalStateException::class.java) {
            picker(queue, maxTries = 3).pick(forced = false)
        }

        assertEquals(2, queue.games.size)
    }

    @Test
    fun isEligible_ignoresPlayability() {
        val picker = picker(StubQueue())

        assertTrue(picker.isEligible(StubGame(type = GameType.TEAM, playable = false)))
    }

    @Test
    fun isEligible_finale_requiresFinaleGame() {
        val picker = picker(StubQueue(), isFinale = true)

        assertTrue(picker.isEligible(StubGame(finale = true)))
        assertFalse(picker.isEligible(StubGame(finale = false)))
    }

    private fun picker(
        queue: GameQueue,
        isFinale: Boolean = false,
        teamGamesAllowed: Boolean = true,
        maxTries: Int = 10,
    ) = NextGamePicker(queue, EmptyContext, isFinale, teamGamesAllowed, maxTries)

    private object EmptyContext : GameStartContext {
        override val participants: Set<ServerPlayer> = emptySet()
    }

    private class StubGame(
        override val type: GameType = GameType.FFA,
        private val playable: Boolean = true,
        private val finale: Boolean = false,
    ) : MiniGame {
        override val id: Identifier = ApConstants.identifier("test")
        override val author = "Dev"

        override fun getIcon(manager: RegistryAccess): ItemStack = throw UnsupportedOperationException()
        override fun canBeFinale(context: GameStartContext) = finale
        override fun canBePlayed(context: GameStartContext) = playable
        override fun createFactory(): MiniGameFactory = throw UnsupportedOperationException()
    }

    private class StubQueue(vararg games: MiniGame) : GameQueue {
        val games = ArrayDeque(games.toList())

        override fun pollNextGame(): MiniGame = games.removeFirst()
        override fun preview(): List<GameQueue.Entry> = throw UnsupportedOperationException()
        override fun setNextGame(miniGame: MiniGame) = throw UnsupportedOperationException()
        override fun shiftGame(miniGame: MiniGame) = throw UnsupportedOperationException()
        override fun setFilter(filter: (MiniGame) -> Boolean) = throw UnsupportedOperationException()
        override fun updateHistory(game: MiniGame) = throw UnsupportedOperationException()
    }
}
