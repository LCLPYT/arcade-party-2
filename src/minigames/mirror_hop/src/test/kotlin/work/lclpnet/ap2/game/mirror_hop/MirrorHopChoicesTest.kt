package work.lclpnet.ap2.game.mirror_hop

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory

private val logger = LoggerFactory.getLogger(MirrorHopChoicesTest::class.java)

class MirrorHopChoicesTest {

    @Test
    fun from() {
        val choices = mirrorHopChoicesFrom(listOf(
            listOf(
                listOf(listOf(-3, 63, 8), listOf(-1, 63, 10)),
                listOf(listOf(2, 63, 8), listOf(4, 63, 10)),
            ),
            listOf(
                listOf(listOf(-3, 63, 13), listOf(-1, 63, 15)),
                listOf(listOf(2, 63, 13), listOf(4, 63, 15)),
            ),
            listOf(
                listOf(listOf(-3, 63, 18), listOf(-1, 63, 20)),
                listOf(listOf(2, 63, 18), listOf(4, 63, 20)),
            ),
        ), logger)

        val choiceList = choices.choices
        assertEquals(3, choiceList.size)

        for (i in 0 until 3) {
            assertEquals(2, choiceList[i].platforms.size)
        }
    }
}
