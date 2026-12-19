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

    @Test
    fun popularityDecidesBetweenNamesakes() {
        val index = LogoIndex()
        index.add("Radio Paloma", "http://www.radiopaloma.de/", "https://a.example/1.png", 989)
        index.add("Radio Paloma - Volksmusik", "http://www.radiopaloma.de/", "https://a.example/2.png", 256)
        index.add("Radio Paloma", "https://radiopaloma.cl/", "https://b.example/icon.png", 57)
        assertEquals("http://www.radiopaloma.de/", index.homepageFor("Radio Paloma"))
    }

    @Test
    fun nameWithoutTheWordRadioFindsItsNamesake() {
        val index = LogoIndex()
        index.add("Radio Schlagerparadies", "https://schlagerparadies.de/", "https://a.example/1.png", 317)
        assertEquals("https://schlagerparadies.de/", index.homepageFor("Schlagerparadies"))
        assertEquals("https://a.example/1.png", index.find("SCHLAGERPARADIES", "https://schlagerparadies.de/"))
    }
}
