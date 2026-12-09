package app.dream2gether.core.record

/**
 * Decides when a recording stops by itself: after [silenceMs] without speech, or at [maxMs].
 * It must never record a whole night (docs/concept.md#1-nightly-capture).
 *
 * Speech is anything clearly above the room's noise floor: the quietest moment of the last
 * [floorWindowMs]. People pause between words, so while they talk the floor stays at the room's
 * quiet level; a fan or rain never pauses, so after one window it becomes the floor and counts as
 * silence. Until a full window has passed, a quiet-room guess keeps the floor low, so talking right
 * from the start counts as talking.
 */
class AutoStop(
    private val maxMs: Long = 30 * 60_000L,
    private val silenceMs: Long = 3 * 60_000L,
    private val floorWindowMs: Long = 20_000L,
    private val minSpeechDb: Double = -50.0,
    private val marginDb: Double = 8.0,
) {
    enum class Decision { CONTINUE, STOP_SILENCE, STOP_MAX }

    var elapsedMs = 0L
        private set
    var quietMs = 0L
        private set
    private val window = ArrayDeque<Pair<Long, Double>>()

    /** Feed one frame's level ([Levels.rmsDb]) lasting [frameMs]. */
    fun feed(levelDb: Double, frameMs: Long): Decision {
        elapsedMs += frameMs
        window.addLast(elapsedMs to levelDb)
        while (window.first().first <= elapsedMs - floorWindowMs) window.removeFirst()
        var floor = window.minOf { it.second }
        if (elapsedMs < floorWindowMs) floor = minOf(floor, minSpeechDb - marginDb)

        val speech = levelDb > maxOf(minSpeechDb, floor + marginDb)
        quietMs = if (speech) 0 else quietMs + frameMs
        return when {
            elapsedMs >= maxMs -> Decision.STOP_MAX
            quietMs >= silenceMs -> Decision.STOP_SILENCE
            else -> Decision.CONTINUE
        }
    }
}
