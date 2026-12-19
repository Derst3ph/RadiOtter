package com.ounben.amaradio.logo

import java.util.Locale

/**
 * Many directory entries have no logo although a sibling entry of the same broadcaster has one.
 * This index finds that sibling. Entries must be added with the most popular ones first.
 */
class LogoIndex {
    private val byDomainAndBrand = HashMap<String, String>()
    private val byDomainAndWord = HashMap<String, String>()
    private val byBrand = HashMap<String, String>()
    private val brandDomains = HashMap<String, String>()
    private val ambiguousBrands = HashSet<String>()
    private val brandSites = HashMap<String, HashMap<String, Int>>()
    private val domainHomepage = HashMap<String, String>()

    fun add(name: String?, homepage: String?, logoUrl: String?, clicks: Int = 0) {
        if (logoUrl.isNullOrBlank() || !logoUrl.startsWith("http")) return
        val favicon = standardThumbnail(logoUrl)
        val words = words(name)
        if (words.isEmpty()) return
        val domain = domain(homepage)
        val brand = brand(words)
        if (domain != null) {
            if (brand != null) {
                byDomainAndBrand.putIfAbsent("$domain|$brand", favicon)
                val known = brandDomains.putIfAbsent(brand, domain)
                // Two unrelated broadcasters share this name: never guess between them.
                if (known != null && known != domain) ambiguousBrands.add(brand)
                // Weighted by popularity: a small namesake abroad must not outvote the well-known station.
                brandSites.getOrPut(brand) { HashMap() }.merge(domain, clicks.coerceAtLeast(1), Int::plus)
                domainHomepage.putIfAbsent(domain, homepage.orEmpty().trim())
            }
            byDomainAndWord.putIfAbsent("$domain|${words[0]}", favicon)
        }
        if (brand != null) byBrand.putIfAbsent(brand, favicon)
        // "Radio Schlagerparadies" is also listed as just "Schlagerparadies".
        val single = words.getOrNull(1)?.takeIf { words[0] == "radio" && it.length >= 8 }
        if (single != null && domain != null) {
            byDomainAndWord.putIfAbsent("$domain|$single", favicon)
            brandSites.getOrPut(single) { HashMap() }.merge(domain, clicks.coerceAtLeast(1), Int::plus)
            domainHomepage.putIfAbsent(domain, homepage.orEmpty().trim())
        }
    }

    fun find(name: String?, homepage: String?): String? {
        val words = words(name)
        if (words.isEmpty()) return null
        val domain = domain(homepage)
        val brand = brand(words)
        if (domain != null) {
            brand?.let { b -> byDomainAndBrand["$domain|$b"]?.let { return it } }
            return byDomainAndWord["$domain|${words[0]}"]
        }
        return brand?.takeUnless { it in ambiguousBrands }?.let { byBrand[it] }
    }

    /** A website for an entry that has none: the one nearly all its namesakes point to. */
    fun homepageFor(name: String?): String? {
        val words = words(name)
        val sites = brandSites[brand(words) ?: words.singleOrNull()] ?: return null
        val best = sites.maxByOrNull { it.value } ?: return null
        return if (best.value * 5 >= sites.values.sum() * 4) domainHomepage[best.key] else null
    }

    /** Wikimedia rejects thumbnails of arbitrary widths, which many directory entries use. */
    private fun standardThumbnail(url: String): String =
        if (url.startsWith("https://upload.wikimedia.org/") && "/thumb/" in url) {
            url.replace(THUMBNAIL_WIDTH, "/500px-")
        } else {
            url
        }

    private fun words(name: String?): List<String> =
        name.orEmpty().lowercase(Locale.ROOT).split(SEPARATORS).filter { it.isNotEmpty() }

    /** The first two words, unless both are too general to identify a broadcaster. */
    private fun brand(words: List<String>): String? {
        if (words.size < 2 || (words[0] in GENERIC && words[1] in GENERIC)) return null
        return "${words[0]} ${words[1]}"
    }

    private fun domain(homepage: String?): String? {
        val host = homepage.orEmpty().trim().lowercase(Locale.ROOT)
            .substringAfter("://").substringBefore('/').substringBefore('?')
            .substringBefore('#').substringBefore(':')
        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val domain = parts.takeLast(2).joinToString(".")
        return domain.takeUnless { it in SHARED_HOSTS }
    }

    private companion object {
        val THUMBNAIL_WIDTH = Regex("/\\d+px-")
        val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")
        val GENERIC = setOf(
            "radio", "fm", "the", "my", "classic", "rock", "pop", "hits", "hit", "music",
            "dance", "best", "of", "web", "online", "station", "live", "hd", "1", "one"
        )
        /** Platforms hosting many unrelated stations. */
        val SHARED_HOSTS = setOf(
            "facebook.com", "instagram.com", "youtube.com", "twitter.com", "google.com",
            "radio.de", "radio.net", "laut.fm", "streamtheworld.com", "zeno.fm", "radio.co",
            "wordpress.com", "blogspot.com", "wixsite.com", "weebly.com", "co.uk", "com.br",
            "com.au", "com.ar", "tunein.com", "radionomy.com", "shoutcast.com"
        )
    }
}
