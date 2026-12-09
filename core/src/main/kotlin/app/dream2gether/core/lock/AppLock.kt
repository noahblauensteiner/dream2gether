package app.dream2gether.core.lock

/** The optional app lock (B-503): when the app asks to be unlocked again. */
object AppLock {
    /** Popping out to answer a message and coming back doesn't lock it again. */
    const val GRACE_MS = 30_000L

    /**
     * [awaySinceMs]: when the app last went to the background (a monotonic clock), or null on a
     * cold start, which always locks.
     */
    fun locksAgain(awaySinceMs: Long?, nowMs: Long): Boolean =
        awaySinceMs == null || nowMs - awaySinceMs >= GRACE_MS || nowMs < awaySinceMs
}
