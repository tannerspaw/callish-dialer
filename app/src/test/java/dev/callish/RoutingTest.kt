package dev.callish

import org.junit.Assert.assertEquals
import org.junit.Test
import dev.callish.Service.*

class RoutingTest {
    private val both = Person("Alex", "4155550100", "+14155550100",
        mapOf(Signal to 5L, WhatsApp to 9L))

    @Test fun alphabetIncludesOnlyAvailableLettersAndAccountsForHeadings() {
        val people = listOf("Amy", "ann", "Mia", "Zoe").map { both.copy(name = it) }
        assertEquals(listOf(Stop("★", 0), Stop("A", 3), Stop("M", 5), Stop("Z", 6)),
            alphabetStops(1, people))
        assertEquals(listOf(Stop("A", 0), Stop("M", 2), Stop("Z", 3)),
            alphabetStops(0, people))
    }

    @Test fun orderAndSettings() {
        assertEquals(listOf(Signal, WhatsApp, Mobile), routes(both, true, true))
        assertEquals(listOf(WhatsApp, Mobile), routes(both, false, true))
        assertEquals(listOf(Signal, Mobile), routes(both, true, false))
        assertEquals(listOf(Mobile), routes(both, false, false))
    }

    @Test fun videoRequiresDedicatedShortcutsAndNeverOpensThePhoneDialer() {
        val video = both.copy(videoShortcuts = mapOf(Signal to 90L, WhatsApp to 110L))
        assertEquals(listOf(Signal, WhatsApp), routes(video, true, true, true))
        assertEquals(listOf(WhatsApp), routes(video, false, true, true))
        assertEquals(emptyList<Service>(), routes(both, true, true, true))
        assertEquals(emptyList<Service>(), routes(null, true, true, true))
    }

    @Test fun unavailableShortcuts() {
        assertEquals(listOf(Mobile), routes(null, true, true))
        assertEquals(listOf(WhatsApp, Mobile),
            routes(both.copy(shortcuts = mapOf(WhatsApp to 9L)), true, true))
    }
}
