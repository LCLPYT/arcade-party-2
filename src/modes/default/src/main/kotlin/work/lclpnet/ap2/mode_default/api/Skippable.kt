package work.lclpnet.ap2.mode_default.api

interface Skippable {
    fun skip(): SkipResult
}

enum class SkipResult(val message: String) {
    INTRO("Skipped the intro"),
    PREPARATION("Skipped the preparation phase"),
    ALREADY_SKIPPED("Already skipped"),
}
