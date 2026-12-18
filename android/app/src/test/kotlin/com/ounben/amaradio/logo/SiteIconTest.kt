package com.ounben.amaradio.logo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteIconTest {
    @Test
    fun picksLargestIconAndResolvesRelativeLinks() {
        val html = """<link rel="icon" sizes="32x32" href="/a.png">
            <link rel='apple-touch-icon' href='assets/touch.png?x=1&amp;y=2'>
            <link rel="mask-icon" sizes="512x512" href="/mask.svg">"""
        assertEquals("https://x.de/p/assets/touch.png?x=1&y=2", SiteIcon.parse(html, "https://x.de/p/index.html"))
    }

    @Test
    fun ignoresPagesWithoutIcons() {
        assertNull(SiteIcon.parse("<link rel=\"stylesheet\" href=\"a.css\">", "https://x.de/"))
    }
}
