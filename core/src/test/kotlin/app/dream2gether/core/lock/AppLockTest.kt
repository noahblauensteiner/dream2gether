package app.dream2gether.core.lock

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppLockTest {
    @Test
    fun `cold start locks, a quick look away doesn't, a long one does`() {
        assertTrue(AppLock.locksAgain(null, 1_000))
        assertFalse(AppLock.locksAgain(1_000, 1_000 + AppLock.GRACE_MS - 1))
        assertTrue(AppLock.locksAgain(1_000, 1_000 + AppLock.GRACE_MS))
    }

    @Test
    fun `a clock that went backwards (reboot) locks`() {
        assertTrue(AppLock.locksAgain(50_000, 10_000))
    }
}
