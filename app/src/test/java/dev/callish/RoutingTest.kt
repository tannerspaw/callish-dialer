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

    @Test fun manualChoiceNeverLeaksToAnotherService() {
        val p = both.copy(videoShortcuts = mapOf(Signal to 90L, WhatsApp to 110L))
        for (choice in listOf(Signal, WhatsApp, Mobile)) {
            assertEquals(listOf(choice), routes(p, true, true, preferred = choice))
        }
        assertEquals(listOf(WhatsApp), routes(p, true, true, true, WhatsApp))
        assertEquals(emptyList<Service>(), routes(p, true, true, true, Mobile))
        assertEquals(emptyList<Service>(), routes(p, false, true, preferred = Signal))
        assertEquals(emptyList<Service>(), routes(null, true, true, preferred = WhatsApp))
    }

    @Test fun telegramAfterWhatsAppBeforePhone() {
        val all = both.copy(shortcuts = both.shortcuts + (Telegram to 3L),
            videoShortcuts = mapOf(Telegram to 3L, WhatsApp to 2L, Signal to 1L))
        assertEquals(listOf(Signal, WhatsApp, Telegram, Mobile), routes(all, true, true))
        assertEquals(listOf(Signal, WhatsApp, Telegram), routes(all, true, true, true))
        assertEquals(listOf(Telegram), routes(all, false, false, true))
        assertEquals(emptyList<Service>(), routes(all, false, false, true, telegram = false))
        assertEquals(listOf(Mobile), routes(all, false, false, telegram = false))
        for (video in listOf(true, false)) {
            assertEquals(listOf(Telegram), routes(all, true, true, video, Telegram))
            assertEquals(emptyList<Service>(), routes(all, true, true, video, Telegram, telegram = false))
        }
    }

    @Test fun meetPriorityAndOverrides() {
        val actions = both.shortcuts + mapOf(Telegram to 3L, GoogleMeet to 4L)
        val all = both.copy(shortcuts = actions, videoShortcuts = actions)
        assertEquals(listOf(Signal, WhatsApp, Telegram, GoogleMeet, Mobile), routes(all, true, true))
        assertEquals(listOf(Signal, WhatsApp, Telegram, GoogleMeet), routes(all, true, true, true))
        for (video in listOf(true, false)) {
            assertEquals(listOf(GoogleMeet), routes(all, true, true, video, GoogleMeet))
            assertEquals(emptyList<Service>(), routes(all, true, true, video, GoogleMeet, meet = false))
            assertEquals(emptyList<Service>(), routes(both, true, true, video, GoogleMeet))
        }
    }

    @Test fun unavailableShortcuts() {
        assertEquals(listOf(Mobile), routes(null, true, true))
        assertEquals(listOf(WhatsApp, Mobile),
            routes(both.copy(shortcuts = mapOf(WhatsApp to 9L)), true, true))
    }
}
