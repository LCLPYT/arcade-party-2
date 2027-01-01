package work.lclpnet.ap2.mode_default.activity.preparation

import work.lclpnet.ap2.api.base.GameStartContext
import work.lclpnet.ap2.game.GameType
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.impl.base.GameQueue

/**
 * @param maxTries How many games are polled at most.
 */
class NextGamePicker(
    private val queue: GameQueue,
    private val context: GameStartContext,
    private val isFinale: Boolean,
    private val teamGamesAllowed: Boolean,
    private val maxTries: Int,
) {

    fun pick(forced: Boolean): MiniGame {
        if (forced) {
            return queue.pollNextGame()
        }

        repeat(maxTries) {
            val game = queue.pollNextGame()

            if (!isEligible(game)) return@repeat

            if (game.canBePlayed(context)) {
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
    fun isEligible(game: MiniGame): Boolean {
        if (isFinale && !game.canBeFinale(context)) return false

        // teammates of a player who is about to win could sabotage them on purpose
        if (!teamGamesAllowed && game.type == GameType.TEAM) return false

        return true
    }
}
