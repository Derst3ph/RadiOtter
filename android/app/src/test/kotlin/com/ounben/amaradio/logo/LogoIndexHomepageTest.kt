package com.ounben.amaradio.logo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogoIndexHomepageTest {
    @Test
    fun lendsTheWebsiteOfNamesakes() {
        val index = LogoIndex()
        repeat(4) { index.add("Sunshine Live - $it", "https://www.sunshine-live.de", "https://x.de/a.png") }
        assertEquals("https://www.sunshine-live.de", index.homepageFor("Sunshine Live - Die 90er"))
        index.add("Sunshine Live Fan", "https://fan.example.org", "https://x.de/b.png")
        index.add("Sunshine Live Other", "https://other.example.net", "https://x.de/c.png")
        assertNull(index.homepageFor("Sunshine Live"))
    }
}
