package app.dream2gether.core.record

import app.dream2gether.core.record.AutoStop.Decision
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AutoStopTest {
    private fun run(stop: AutoStop, levelDb: Double, ms: Long): Decision {
        var d = Decision.CONTINUE
        repeat((ms / 100).toInt()) { d = stop.feed(levelDb, 100) }
        return d
    }

    /** Talking with short pauses between words, like people do. */
    private fun talk(stop: AutoStop, ms: Long): Decision {
        var d = Decision.CONTINUE
        repeat((ms / 1_000).toInt()) {
            d = run(stop, -25.0, 900)
            if (d == Decision.CONTINUE) d = stop.feed(-70.0, 100)
        }
        return d
    }

    @Test
    fun `stops after the silence window that follows talking`() {
        val stop = AutoStop(silenceMs = 3 * 60_000L)
        assertEquals(Decision.CONTINUE, run(stop, -80.0, 5_000))
        assertEquals(Decision.CONTINUE, talk(stop, 60_000))
        assertEquals(Decision.CONTINUE, run(stop, -80.0, 179_000))
        assertEquals(Decision.STOP_SILENCE, run(stop, -80.0, 1_000))
    }

    @Test
    fun `talking resets the silence timer`() {
        val stop = AutoStop(silenceMs = 10_000)
        run(stop, -80.0, 1_000)
        repeat(5) {
            assertEquals(Decision.CONTINUE, run(stop, -80.0, 8_000))
            assertEquals(Decision.CONTINUE, run(stop, -30.0, 1_000))
        }
        assertEquals(0, stop.quietMs)
    }

    @Test
    fun `talking right from the start counts as talking`() {
        val stop = AutoStop(silenceMs = 10_000)
        assertEquals(Decision.CONTINUE, run(stop, -20.0, 15_000))
        assertEquals(0, stop.quietMs)
    }

    @Test
    fun `steady background noise counts as silence once it has filled the floor window`() {
        val stop = AutoStop(silenceMs = 60_000, floorWindowMs = 20_000)
        // A fan at -40 dB is louder than the -50 dB minimum, but it never pauses: it's the floor.
        assertEquals(Decision.CONTINUE, run(stop, -40.0, 60_000))
        assertEquals(Decision.STOP_SILENCE, run(stop, -40.0, 20_000))
    }

    @Test
    fun `rain starting later stops being speech after one window`() {
        val stop = AutoStop(silenceMs = 30_000, floorWindowMs = 20_000)
        talk(stop, 30_000)
        assertEquals(Decision.CONTINUE, run(stop, -38.0, 25_000))
        assertEquals(Decision.STOP_SILENCE, run(stop, -38.0, 30_000))
    }

    @Test
    fun `hard cap even while talking`() {
        val stop = AutoStop(maxMs = 30 * 60_000L)
        run(stop, -80.0, 1_000)
        assertEquals(Decision.STOP_MAX, talk(stop, 30 * 60_000L))
    }

    @Test
    fun `levels in dBFS`() {
        assertEquals(Levels.FLOOR_DB, Levels.rmsDb(ShortArray(100)))
        val sine = ShortArray(1600) { (sin(2 * PI * 440 * it / 16_000) * 32767).toInt().toShort() }
        assertEquals(-3.0, Levels.rmsDb(sine), 0.1)
        assertTrue(Levels.rmsDb(ShortArray(100) { 30 }) < -60)
    }
}
