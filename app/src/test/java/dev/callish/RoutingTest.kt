package dev.callish

import org.junit.Assert.assertEquals
import org.junit.Test
import dev.callish.Service.*

class RoutingTest {
    private val both = Person("Alex", "4155550100", "+14155550100",
        mapOf(Signal to 5L, WhatsApp to 9L))

    @Test fun orderAndSettings() {
        assertEquals(listOf(Signal, WhatsApp, Mobile), routes(both, true, true))
        assertEquals(listOf(WhatsApp, Mobile), routes(both, false, true))
        assertEquals(listOf(Signal, Mobile), routes(both, true, false))
        assertEquals(listOf(Mobile), routes(both, false, false))
    }

    @Test fun unavailableShortcuts() {
        assertEquals(listOf(Mobile), routes(null, true, true))
        assertEquals(listOf(WhatsApp, Mobile),
            routes(both.copy(shortcuts = mapOf(WhatsApp to 9L)), true, true))
    }
}
