package com.ounben.amaradio.logo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogoIndexTest {
    private val index = LogoIndex().apply {
        add("Sunshine Live", "https://www.sunshine-live.de/", "https://example.org/main.png")
        add("Sunshine Live - Hardcore", "https://sunshine-live.de/", "https://example.org/hardcore.png")
        add("Radio Rock", "https://rock-a.example/", "https://example.org/a.png")
        add("Antenne Nord", "https://nord-one.example/", "https://example.org/n1.png")
        add("Antenne Nord", "https://nord-two.example/", "https://example.org/n2.png")
    }

    @Test
    fun siblingOfSameBroadcasterSharesTheMostPopularLogo() {
        assertEquals("https://example.org/main.png",
            index.find("Sunshine Live - Techno", "http://www.sunshine-live.de/"))
    }

    @Test
    fun nameAloneIsEnoughWhenItIsUnambiguous() {
        assertEquals("https://example.org/main.png", index.find("sunshine-live Trance", ""))
    }

    @Test
    fun wikimediaThumbnailsUseASupportedWidth() {
        val wiki = "https://upload.wikimedia.org/wikipedia/commons/thumb/0/00/Logo.svg/"
        val other = LogoIndex().apply { add("Test Welle", null, wiki + "640px-Logo.svg.png") }
        assertEquals(wiki + "500px-Logo.svg.png", other.find("Test Welle Jazz", null))
    }

    @Test
    fun genericAndAmbiguousNamesAreNeverGuessed() {
        assertNull(index.find("Radio Rock Antenna", null))
        assertNull(index.find("Antenne Nord", null))
        assertNull(index.find("Sunshine Live", "https://unrelated.example/"))
    }
}
