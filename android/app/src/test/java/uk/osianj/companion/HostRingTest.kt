package uk.osianj.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostRingTest {
    private fun ring(vararg h: String) = HostRing().apply { set(h.toList()) }

    @Test fun triesHomeThenAwayThenReportsFailure() {
        val r = ring("home", "away")
        assertEquals("home", r.current)
        assertFalse(r.failed())
        assertEquals("away", r.current)
        assertTrue(r.failed())
        assertEquals("home", r.current)
    }

    @Test fun startsWithTheOneThatWorkedLast() {
        val r = ring("home", "away")
        r.failed(); r.worked()
        r.set(listOf("home", "away"))
        assertEquals("away", r.current)
        assertFalse(r.failed()) // dropped: the other one is tried before giving up
        assertEquals("home", r.current)
    }

    @Test fun oneAddressBehavesAsBefore() {
        for (r in listOf(ring("home", ""), ring("home", " home "))) {
            assertTrue(r.failed())
            assertEquals("home", r.current)
        }
    }

    @Test fun changedSettingsStartFromTheTop() {
        val r = ring("home", "away")
        r.failed()
        r.set(listOf("new", "other"))
        assertEquals("new", r.current)
    }
}
