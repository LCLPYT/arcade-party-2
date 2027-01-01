package work.lclpnet.ap2.dragons

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import work.lclpnet.ap2.dragons.kit.ShadowLinks
import java.util.*

class ShadowLinksTest {

    private val a = UUID(0, 1)
    private val b = UUID(0, 2)
    private val c = UUID(0, 3)
    private val links = ShadowLinks()

    @Test
    fun linkedDemonsDieBeforeTheirShadow() {
        links.link(a, b)
        links.link(b, c)

        assertEquals(listOf(mapOf(a to b), mapOf(b to c)), links.takeLinkedDemons(c))
        assertNull(links.shadowOf(a))
        assertNull(links.shadowOf(b))
    }

    @Test
    fun cyclesTerminateWithoutIncludingTheDyingPlayer() {
        links.link(a, b)
        links.link(b, a)

        assertEquals(listOf(mapOf(b to a)), links.takeLinkedDemons(a))
    }

    @Test
    fun shadowSurvivesWhenDemonDies() {
        links.link(a, b)

        assertEquals(emptyList<Map<UUID, UUID>>(), links.takeLinkedDemons(a))
        assertNull(links.shadowOf(a))
    }

    @Test
    fun choosingAnotherShadowReplacesTheLink() {
        links.link(a, b)
        links.link(a, c)

        assertEquals(emptyList<Map<UUID, UUID>>(), links.takeLinkedDemons(b))
        assertEquals(listOf(mapOf(a to c)), links.takeLinkedDemons(c))
    }

    @Test
    fun demonsOfTheSameShadowDieTogether() {
        links.link(a, c)
        links.link(b, c)

        assertEquals(listOf(mapOf(a to c, b to c)), links.takeLinkedDemons(c))
    }

    @Test
    fun removeOnlyAffectsDirectLinks() {
        links.link(a, b)
        links.link(b, c)

        assertEquals(setOf(b), links.remove(c))
        assertEquals(b, links.shadowOf(a))
    }
}
