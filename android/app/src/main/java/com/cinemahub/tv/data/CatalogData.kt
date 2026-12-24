package com.cinemahub.tv.data

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CatalogData {
    const val MIN_CATEGORY_CHANNELS = 11 // Strictly more than 10 channels to be its own category; else "Other"
    const val MAX_RECENT_DISPLAY = 10    // Show at most 10 recently watched channels
    val DEFAULT_SELECTED_LANGUAGES: Set<String> = setOf("Bangla", "Hindi")

    fun buildDisplayCategories(channels: List<IptvChannel>): Pair<List<String>, Map<String, String>> {
        val rawCounts = HashMap<String, Int>()
        for (ch in channels) {
            val cat = ch.category.trim().ifBlank { "Other" }
            rawCounts[cat] = (rawCounts[cat] ?: 0) + 1
        }
        val effectiveMap = HashMap<String, String>(rawCounts.size)
        val displayCounts = HashMap<String, Int>()
        for ((cat, count) in rawCounts) {
            val display = if (count >= MIN_CATEGORY_CHANNELS && !cat.equals("Other", ignoreCase = true)) cat else "Other"
            effectiveMap[cat] = display
            displayCounts[display] = (displayCounts[display] ?: 0) + count
        }
        val ordered = displayCounts.entries
            .sortedWith { a, b ->
                when {
                    a.key == "Other" -> 1
                    b.key == "Other" -> -1
                    else -> b.value.compareTo(a.value)
                }
            }
            .map { it.key }
        return ordered to effectiveMap
    }

    fun effectiveCategory(channel: IptvChannel, categoryMap: Map<String, String>): String {
        val raw = channel.category.trim().ifBlank { "Other" }
        return categoryMap[raw] ?: "Other"
    }

    const val MIN_BRAND_GROUP_CHANNELS = 6 // Strictly more than 5 channels sharing the same leading brand word

    data class BrandGroup(
        val key: String,
        val name: String,
        val channels: List<IptvChannel>
    )

    private val brandNoiseTokens = setOf(
        "hd", "sd", "fhd", "uhd", "4k", "8k", "1080p", "720p", "480p", "360p",
        "hevc", "h264", "h265", "live", "tv", "bd", "bdix", "in", "ind", "us", "usa",
        "uk", "gb", "pk", "the", "and", "new", "pro", "plus", "vip", "hq", "lq",
        "channel", "ch", "server", "srv", "backup", "mirror", "alt", "my", "all",
        "top", "best", "official", "free", "web", "net", "online", "multi", "audio", "sub"
    )

    private fun extractBrandToken(channelName: String): Pair<String, String>? {
        val cleaned = channelName
            .replace(bracketRegex, " ")
            .replace(Regex("[^a-zA-Z0-9]+"), " ")
            .trim()
        if (cleaned.isEmpty()) return null
        val words = cleaned.split(Regex("\\s+"))
        for (w in words) {
            val lower = w.lowercase(Locale.US)
            if (lower.length < 3) continue
            if (lower.all { it.isDigit() }) continue
            if (brandNoiseTokens.contains(lower)) continue
            return lower to w
        }
        return null
    }

    private fun formatBrandLabel(samples: List<String>, key: String): String {
        val upperCount = samples.count { s ->
            s.length <= 4 && s == s.uppercase(Locale.US) && s.any { it.isLetter() }
        }
        return if (key.length <= 4 && upperCount * 2 >= samples.size) {
            key.uppercase(Locale.US)
        } else {
            key.replaceFirstChar { it.uppercase(Locale.US) }
        }
    }

    fun detectBrandGroups(channels: List<IptvChannel>): List<BrandGroup> {
        val buckets = LinkedHashMap<String, Pair<MutableList<IptvChannel>, MutableList<String>>>()
        for (ch in channels) {
            val (key, raw) = extractBrandToken(ch.name) ?: continue
            val entry = buckets.getOrPut(key) { ArrayList<IptvChannel>() to ArrayList<String>() }
            entry.first.add(ch)
            if (entry.second.size < 10) entry.second.add(raw)
        }
        return buckets.entries
            .filter { it.value.first.size >= MIN_BRAND_GROUP_CHANNELS }
            .map { (key, entry) ->
                BrandGroup(
                    key = key,
                    name = formatBrandLabel(entry.second, key),
                    channels = entry.first
                )
            }
            .sortedWith { a, b ->
                val cmp = b.channels.size.compareTo(a.channels.size)
                if (cmp != 0) cmp else a.name.compareTo(b.name, ignoreCase = true)
            }
            .take(30)
    }

    val defaultPlaylists: List<IptvPlaylist> = listOf(
        IptvPlaylist(
            id = "pl-bdix-iptv",
            name = "BDIX IPTV",
            url = "https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/IPTV-Playlist.m3u",
            sourceType = "url",
            scope = PlaylistScope.STANDARD,
            enabled = true,
            detectedEpgUrls = listOf("https://raw.githubusercontent.com/saeidrahmanbd/BDIX-IPTV/main/epg/epg.xml"),
            isDefault = true
        ),
        IptvPlaylist(
            id = "pl-mrgify-bdix",
            name = "Mrgify BDIX IPTV",
            url = "https://github.com/abusaeeidx/Mrgify-BDIX-IPTV/raw/main/playlist.m3u",
            sourceType = "url",
            scope = PlaylistScope.STANDARD,
            enabled = true,
            detectedEpgUrls = emptyList(),
            isDefault = true
        ),
        IptvPlaylist(
            id = "pl-rokon-iptv",
            name = "Rokon IPTV",
            url = "https://raw.githubusercontent.com/time2shine/Rokon-IPTV/main/playlist.m3u",
            sourceType = "url",
            scope = PlaylistScope.STANDARD,
            enabled = true,
            detectedEpgUrls = listOf("https://rokon-iptv.pages.dev/epg.xml.gz"),
            isDefault = true
        )
    )

    private val cardPalette = listOf(
        0xFF991B1B,
        0xFF1E3A8A,
        0xFF166534,
        0xFF6B21A8,
        0xFF9A3412,
        0xFF115E59,
        0xFF9F1239,
        0xFF3730A3,
        0xFF075985,
        0xFF3F6212
    )

    fun colorFor(seed: String): Long {
        var sum = 0
        for (c in seed) sum += c.code
        return cardPalette[kotlin.math.abs(sum) % cardPalette.size]
    }

    fun initialsFor(name: String): String {
        val cleaned = name.replace(Regex("[()\\[\\]|/\\\\_-]+"), " ").trim()
        val parts = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> "${parts[0][0]}${parts[1][0]}".uppercase(Locale.US)
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.US)
            else -> "TV"
        }
    }

    fun makeChannelId(playlistId: String, streamUrl: String, name: String): String {
        val raw = "$streamUrl|$name"
        var h = 2166136261L
        for (c in raw) {
            h = h xor c.code.toLong()
            h = (h * 16777619L) and 0xFFFFFFFFL
        }
        return "ch_${playlistId}_${h.toString(36)}"
    }

    fun normalizeEpgKey(raw: String): String {
        return raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "")
    }

    fun findEpgSnapshot(
        channel: IptvChannel,
        epgMap: Map<String, List<EpgProgram>>,
        nowMs: Long = System.currentTimeMillis()
    ): EpgSnapshot? {
        val list = findPrograms(channel, epgMap) ?: return null
        val idx = list.indexOfFirst { nowMs >= it.startMs && nowMs < it.stopMs }
        if (idx == -1) return null
        val now = list[idx]
        val duration = (now.stopMs - now.startMs).coerceAtLeast(1L)
        val fraction = ((nowMs - now.startMs).toFloat() / duration.toFloat()).coerceIn(0.02f, 1f)
        val next = list.getOrNull(idx + 1)
        return EpgSnapshot(now = now, next = next, progressFraction = fraction)
    }

    fun findUpcomingPrograms(
        channel: IptvChannel,
        epgMap: Map<String, List<EpgProgram>>,
        nowMs: Long = System.currentTimeMillis()
    ): List<EpgProgram> {
        val list = findPrograms(channel, epgMap) ?: return emptyList()
        return list.filter { it.stopMs > nowMs }.take(6)
    }

    private fun findPrograms(
        channel: IptvChannel,
        epgMap: Map<String, List<EpgProgram>>
    ): List<EpgProgram>? {
        if (epgMap.isEmpty()) return null
        val keys = ArrayList<String>(4)
        if (!channel.tvgId.isNullOrBlank()) {
            keys.add(channel.tvgId.lowercase(Locale.US))
            keys.add(normalizeEpgKey(channel.tvgId))
        }
        if (!channel.tvgName.isNullOrBlank()) {
            keys.add(normalizeEpgKey(channel.tvgName))
        }
        keys.add(normalizeEpgKey(channel.name))

        for (k in keys) {
            if (k.isNotBlank()) {
                val found = epgMap[k]
                if (!found.isNullOrEmpty()) return found
            }
        }
        return null
    }

    fun formatTimeRange(startMs: Long, stopMs: Long): String {
        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        return "${fmt.format(Date(startMs))} – ${fmt.format(Date(stopMs))}"
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private val noiseRegex = Regex(
        "\\b(fhd|uhd|hd|sd|4k|8k|1080p|720p|480p|360p|hevc|h264|h265|live|tv|backup|mirror|alt|server|srv|bdix|bd|vip|hq|lq|multi|audio|sub)\\b"
    )
    private val bracketRegex = Regex("\\([^)]*\\)|\\[[^]]*]")
    private val nonAlnumSpaceRegex = Regex("[^a-z0-9]+")

    fun normalizeStreamUrl(raw: String): String {
        return raw.trim().substringBefore('#').trimEnd('/').lowercase(Locale.US)
    }

    fun normalizeChannelStem(name: String): String {
        return name
            .lowercase(Locale.US)
            .replace(bracketRegex, " ")
            .replace(noiseRegex, " ")
            .replace(nonAlnumSpaceRegex, " ")
            .trim()
    }

    private fun qualityScore(ch: IptvChannel, favIds: Set<String>): Int {
        var score = 0
        when (ch.status) {
            ChannelStatus.WORKING -> score += 10000
            ChannelStatus.RESTRICTED -> score += 4000
            ChannelStatus.UNTESTED -> score += 2000
            ChannelStatus.OFFLINE -> Unit
        }
        if (ch.status == ChannelStatus.WORKING && ch.latencyMs != null) {
            score += (3000L - ch.latencyMs.coerceIn(0L, 3000L)).toInt()
        }
        if (!ch.logoUrl.isNullOrBlank()) score += 200
        if (!ch.tvgId.isNullOrBlank()) score += 150
        if (favIds.contains(ch.id)) score += 500
        return score
    }

    private fun mergeFavoriteMetadata(fav: IptvChannel, other: IptvChannel): IptvChannel {
        val otherIsBetter = qualityScore(other, emptySet()) > qualityScore(fav, emptySet())
        if (!otherIsBetter) return fav
        return fav.copy(
            status = other.status,
            latencyMs = other.latencyMs,
            statusReason = other.statusReason,
            lastCheckedAt = if (other.lastCheckedAt > 0L) other.lastCheckedAt else fav.lastCheckedAt,
            logoUrl = fav.logoUrl ?: other.logoUrl,
            tvgId = fav.tvgId ?: other.tvgId,
            tvgName = fav.tvgName ?: other.tvgName
        )
    }

    /**
     * Removes duplicate channels across playlists (by normalized stream URL and normalized name).
     * Keeps the fastest working copy, preferring logos, EPG IDs, and favorites.
     * Favorited channels are always preserved even when offline or unreachable.
     */
    fun dedupeChannels(list: List<IptvChannel>, favIds: Set<String>): Pair<List<IptvChannel>, Int> {
        val byUrl = LinkedHashMap<String, IptvChannel>()
        for (ch in list) {
            val key = normalizeStreamUrl(ch.streamUrl)
            val prev = byUrl[key]
            if (prev == null) {
                byUrl[key] = ch
                continue
            }
            val chFav = favIds.contains(ch.id)
            val prevFav = favIds.contains(prev.id)
            when {
                chFav && !prevFav -> byUrl[key] = mergeFavoriteMetadata(ch, prev)
                prevFav && !chFav -> byUrl[key] = mergeFavoriteMetadata(prev, ch)
                qualityScore(ch, favIds) > qualityScore(prev, favIds) -> byUrl[key] = ch
            }
        }

        val out = ArrayList<IptvChannel>(byUrl.size)
        val idxByStem = HashMap<String, Int>()
        val bestByStem = HashMap<String, IptvChannel>()

        for (ch in byUrl.values) {
            val stem = normalizeChannelStem(ch.name)
            if (stem.length < 3) {
                out.add(ch)
                continue
            }
            val existing = bestByStem[stem]
            if (existing == null) {
                bestByStem[stem] = ch
                idxByStem[stem] = out.size
                out.add(ch)
                continue
            }
            val chFav = favIds.contains(ch.id)
            val exFav = favIds.contains(existing.id)
            when {
                chFav && exFav -> {
                    // Keep both distinct favorited entries so neither disappears
                    out.add(ch)
                }
                chFav && !exFav -> {
                    // Always keep the favorited channel (preserving its ID and URL)
                    bestByStem[stem] = ch
                    val idx = idxByStem[stem]
                    if (idx != null) out[idx] = ch
                }
                exFav && !chFav -> {
                    // Never drop an existing favorited channel even when offline
                }
                qualityScore(ch, favIds) > qualityScore(existing, favIds) -> {
                    bestByStem[stem] = ch
                    val idx = idxByStem[stem]
                    if (idx != null) out[idx] = ch
                }
            }
        }

        return out to (list.size - out.size).coerceAtLeast(0)
    }

    /**
     * YouTube-style related channel ordering:
     * 1) Same base name / leading brand keyword
     * 2) Same category (fastest first)
     * 3) Other working channels (fastest first)
     */
    fun rankRelatedChannels(
        current: IptvChannel,
        pool: List<IptvChannel>
    ): List<Pair<IptvChannel, String>> {
        val currentStem = normalizeChannelStem(current.name)
        val currentWords = currentStem.split(' ').filter { it.length >= 3 }
        val leadWord = currentWords.firstOrNull() ?: ""
        val currentCat = current.category.trim().lowercase(Locale.US)

        val sameName = ArrayList<IptvChannel>()
        val sameCat = ArrayList<IptvChannel>()
        val others = ArrayList<IptvChannel>()

        for (ch in pool) {
            if (ch.id == current.id) continue
            val stem = normalizeChannelStem(ch.name)
            val stemMatch = (currentStem.length >= 3 && (stem.contains(currentStem) || currentStem.contains(stem))) ||
                (leadWord.length >= 4 && stem.startsWith(leadWord))
            when {
                stemMatch -> sameName.add(ch)
                currentCat.isNotEmpty() && ch.category.trim().lowercase(Locale.US) == currentCat -> sameCat.add(ch)
                else -> others.add(ch)
            }
        }

        val byFast = compareBy<IptvChannel> { it.latencyMs ?: 99999L }
        sameName.sortWith(byFast)
        sameCat.sortWith(byFast)
        others.sortWith(byFast)

        val result = ArrayList<Pair<IptvChannel, String>>(sameName.size + sameCat.size + others.size)
        for (c in sameName) result.add(c to "Same name")
        for (c in sameCat) result.add(c to "Same category")
        for (c in others) result.add(c to "More channels")
        return result
    }

    private val languageAliases: List<Pair<Regex, String>> = listOf(
        Regex("\\b(bn|ben|bengali|bangla|bdix|bangladesh)\\b", RegexOption.IGNORE_CASE) to "Bangla",
        Regex("\\b(hi|hin|hindi|bollywood|desi)\\b", RegexOption.IGNORE_CASE) to "Hindi",
        Regex("\\b(en|eng|english|usa|uk|british|american|hollywood)\\b", RegexOption.IGNORE_CASE) to "English",
        Regex("\\b(ru|rus|russian|russia)\\b", RegexOption.IGNORE_CASE) to "Russian",
        Regex("\\b(ar|ara|arabic|arab)\\b", RegexOption.IGNORE_CASE) to "Arabic",
        Regex("\\b(ur|urd|urdu|pakistan)\\b", RegexOption.IGNORE_CASE) to "Urdu",
        Regex("\\b(ta|tam|tamil)\\b", RegexOption.IGNORE_CASE) to "Tamil",
        Regex("\\b(te|tel|telugu)\\b", RegexOption.IGNORE_CASE) to "Telugu",
        Regex("\\b(pa|pan|punjabi)\\b", RegexOption.IGNORE_CASE) to "Punjabi",
        Regex("\\b(ml|mal|malayalam)\\b", RegexOption.IGNORE_CASE) to "Malayalam",
        Regex("\\b(kn|kan|kannada)\\b", RegexOption.IGNORE_CASE) to "Kannada",
        Regex("\\b(mr|mar|marathi)\\b", RegexOption.IGNORE_CASE) to "Marathi",
        Regex("\\b(zh|zho|chi|chinese|mandarin|cantonese|cctv|china)\\b", RegexOption.IGNORE_CASE) to "Chinese",
        Regex("\\b(tr|tur|turkish|turkey)\\b", RegexOption.IGNORE_CASE) to "Turkish",
        Regex("\\b(fa|per|fas|persian|farsi|iran)\\b", RegexOption.IGNORE_CASE) to "Persian",
        Regex("\\b(ko|kor|korean|korea)\\b", RegexOption.IGNORE_CASE) to "Korean",
        Regex("\\b(ja|jpn|japanese|japan)\\b", RegexOption.IGNORE_CASE) to "Japanese",
        Regex("\\b(fr|fra|fre|french|france)\\b", RegexOption.IGNORE_CASE) to "French",
        Regex("\\b(es|spa|spanish|spain|latino)\\b", RegexOption.IGNORE_CASE) to "Spanish",
        Regex("\\b(de|deu|ger|german|germany)\\b", RegexOption.IGNORE_CASE) to "German",
        Regex("\\b(it|ita|italian|italy)\\b", RegexOption.IGNORE_CASE) to "Italian",
        Regex("\\b(pt|por|portuguese|brazil)\\b", RegexOption.IGNORE_CASE) to "Portuguese",
        Regex("\\b(id|ind|indonesian|indonesia)\\b", RegexOption.IGNORE_CASE) to "Indonesian",
        Regex("\\b(ms|msa|malay|malaysia)\\b", RegexOption.IGNORE_CASE) to "Malay",
        Regex("\\b(th|tha|thai|thailand)\\b", RegexOption.IGNORE_CASE) to "Thai",
        Regex("\\b(ne|nep|nepali|nepal)\\b", RegexOption.IGNORE_CASE) to "Nepali"
    )

    private val countryToLang: Map<String, String> = mapOf(
        "bd" to "Bangla",
        "in" to "Hindi",
        "pk" to "Urdu",
        "us" to "English",
        "gb" to "English",
        "uk" to "English",
        "ca" to "English",
        "au" to "English",
        "ru" to "Russian",
        "tr" to "Turkish",
        "sa" to "Arabic",
        "ae" to "Arabic",
        "eg" to "Arabic",
        "cn" to "Chinese",
        "jp" to "Japanese",
        "kr" to "Korean",
        "fr" to "French",
        "es" to "Spanish",
        "de" to "German",
        "it" to "Italian",
        "pt" to "Portuguese",
        "br" to "Portuguese",
        "id" to "Indonesian",
        "my" to "Malay",
        "th" to "Thai",
        "np" to "Nepali",
        "ir" to "Persian"
    )

    fun inferChannelLanguage(ch: IptvChannel): String {
        val explicit = ch.language?.trim().orEmpty()
        if (explicit.isNotEmpty()) {
            for ((rx, label) in languageAliases) {
                if (rx.containsMatchIn(explicit)) return label
            }
            val clean = explicit.lowercase(Locale.US).replaceFirstChar { it.uppercase(Locale.US) }
            if (clean.length in 2..20) return clean
        }

        val countryCode = ch.country?.trim()?.lowercase(Locale.US).orEmpty()
        if (countryCode.isNotEmpty()) {
            countryToLang[countryCode]?.let { return it }
        }

        val combined = "${ch.category} ${ch.name}"
        for ((rx, label) in languageAliases) {
            if (rx.containsMatchIn(combined)) return label
        }
        return "Other"
    }

    fun getAvailableLanguages(channels: List<IptvChannel>): List<Pair<String, Int>> {
        val counts = HashMap<String, Int>()
        for (ch in channels) {
            val lang = inferChannelLanguage(ch)
            counts[lang] = (counts[lang] ?: 0) + 1
        }
        return counts.entries
            .map { it.key to it.value }
            .sortedWith { a, b ->
                if (a.first == "Other") 1
                else if (b.first == "Other") -1
                else b.second.compareTo(a.second)
            }
    }
}
