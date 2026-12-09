package app.dream2gether.android

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the recorder is doing right now, for the screen. The service is the only writer. */
object RecordingBus {
    sealed interface State {
        data object Idle : State
        data class Recording(val elapsedMs: Long, val levelDb: Double) : State
        data object Saving : State
        data class Saved(val label: String, val why: String) : State
        data class Discarded(val why: String) : State
        data class Failed(val message: String) : State
    }

    private val mutable = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutable.asStateFlow()

    internal fun set(s: State) {
        mutable.value = s
    }
}
