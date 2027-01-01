package work.lclpnet.ap2.dragons.kit

import java.util.*

class ShadowLinks {

    private val shadowByDemon = HashMap<UUID, UUID>()

    fun shadowOf(demon: UUID): UUID? = shadowByDemon[demon]

    fun link(demon: UUID, shadow: UUID) {
        shadowByDemon[demon] = shadow
    }

    fun unlink(demon: UUID) {
        shadowByDemon.remove(demon)
    }

    /**
     * Removes and returns all demons that are directly or transitively linked to the given shadow.
     *
     * @return Groups of demons mapped to their own shadow, in the order in which they die.
     * Every demon is part of an earlier group than their shadow.
     */
    fun takeLinkedDemons(shadow: UUID): List<Map<UUID, UUID>> {
        val groups = ArrayDeque<Map<UUID, UUID>>()
        var shadows = setOf(shadow)

        while (true) {
            val demons = shadows
                .flatMap { current -> remove(current).map { it to current } }
                .toMap() - shadow

            if (demons.isEmpty()) return groups.toList()

            groups.addFirst(demons)
            shadows = demons.keys
        }
    }

    fun remove(player: UUID): Set<UUID> {
        shadowByDemon.remove(player)

        val demons = shadowByDemon.filterValues { it == player }.keys.toSet()
        shadowByDemon -= demons

        return demons
    }
}
