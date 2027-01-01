package work.lclpnet.ap2.dragons

internal class DodgeTracker<A : Any, T : Any>(
    /** Extra duration that still count as attack period after the attack was completed */
    private val graceTicks: Int,
    private val onDodged: (T) -> Unit,
) {
    private val attacks = HashMap<A, Attack<T>>()

    fun start(attacker: A, target: T) {
        attacks[attacker] = Attack(target)
    }

    fun cancel(attacker: A) {
        attacks.remove(attacker)
    }

    fun finish(attacker: A) {
        attacks[attacker]?.remainingTicks = graceTicks
    }

    fun hit(attacker: A, target: T) {
        if (attacks[attacker]?.target == target) {
            attacks.remove(attacker)
        }
    }

    fun tick() {
        val dodged = attacks.filterValues { attack ->
            attack.remainingTicks?.let { it <= 1 } ?: false
        }

        for (attack in attacks.values) {
            attack.remainingTicks = attack.remainingTicks?.minus(1)
        }

        attacks.keys.removeAll(dodged.keys)
        dodged.values.forEach { onDodged(it.target) }
    }

    private class Attack<T>(
        val target: T,
        /** Null while the attack is still ongoing. */
        var remainingTicks: Int? = null,
    )
}
