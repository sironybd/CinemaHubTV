package com.cinemahub.tv.data

import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CatalogData {
    const val MIN_CATEGORY_CHANNELS = 11 // Strictly more than 10 channels to be its own category; else "Other"
    const val MAX_RECENT_DISPLAY = 10    // Show at most 10 recently watched channels
    const val ALL_LANGUAGES_SENTINEL = "__ALL__"
    val DEFAULT_SELECTED_LANGUAGES: Set<String> = setOf("Bangla", "Hindi")
    val PRIORITY_LANGUAGES_DISPLAY: List<String> = listOf("Bangla", "Hindi", "Urdu", "English", "Chinese")

    fun buildDisplayCategories(
        channels: List<IptvChannel>,
        brandGroups: List<BrandGroup> = emptyList()
    ): Triple<List<String>, Map<String, String>, Map<String, String>> {
        val brandByChannelId = HashMap<String, String>()
        val brandNameByLower = HashMap<String, String>()
        for (group in brandGroups) {
            brandNameByLower[group.name.lowercase(Locale.US)] = group.name
            for (ch in group.channels) {
                if (!brandByChannelId.containsKey(ch.id)) {
                    brandByChannelId[ch.id] = group.name
                }
            }
        }

        val rawCounts = HashMap<String, Int>()
        for (ch in channels) {
            if (brandByChannelId.containsKey(ch.id)) continue
            val cat = ch.category.trim().ifBlank { "Other" }
            rawCounts[cat] = (rawCounts[cat] ?: 0) + 1
        }
        val effectiveMap = HashMap<String, String>(rawCounts.size)
        val displayCounts = HashMap<String, Int>()

        for (ch in channels) {
            val brandName = brandByChannelId[ch.id]
            if (brandName != null) {
                displayCounts[brandName] = (displayCounts[brandName] ?: 0) + 1
            }
        }

        for ((cat, count) in rawCounts) {
            val matchedBrand = brandNameByLower[cat.lowercase(Locale.US)]
            val display = when {
                matchedBrand != null -> matchedBrand
                count >= MIN_CATEGORY_CHANNELS && !cat.equals("Other", ignoreCase = true) -> cat
                else -> "Other"
            }
            effectiveMap[cat] = display
            displayCounts[display] = (displayCounts[display] ?: 0) + count
        }
        val ordered = displayCounts.entries
            .sortedWith { a, b ->
                when {
                    a.key == "Other" -> 1
                    b.key == "Other" -> -1
                    b.value != a.value -> b.value.compareTo(a.value)
                    else -> a.key.compareTo(b.key, ignoreCase = true)
                }
            }
            .map { it.key }
        return Triple(ordered, effectiveMap, brandByChannelId)
    }

    fun effectiveCategory(
        channel: IptvChannel,
        categoryMap: Map<String, String>,
        brandByChannelId: Map<String, String> = emptyMap()
    ): String {
        val brand = brandByChannelId[channel.id]
        if (!brand.isNullOrBlank()) return brand
        val raw = channel.category.trim().ifBlank { "Other" }
        return categoryMap[raw] ?: "Other"
    }

    fun getAvailableCategories(channels: List<IptvChannel>): List<Pair<String, Int>> {
        val counts = HashMap<String, Int>()
        val canonical = HashMap<String, String>()
        for (ch in channels) {
            val raw = ch.category.trim().ifBlank { "Other" }
            val key = raw.lowercase(Locale.US)
            if (!canonical.containsKey(key)) canonical[key] = raw
            counts[key] = (counts[key] ?: 0) + 1
        }
        return counts.entries
            .map { (key, count) -> (canonical[key] ?: key) to count }
            .sortedWith { a, b ->
                when {
                    a.first.equals("Other", ignoreCase = true) -> 1
                    b.first.equals("Other", ignoreCase = true) -> -1
                    b.second != a.second -> b.second.compareTo(a.second)
                    else -> a.first.compareTo(b.first, ignoreCase = true)
                }
            }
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

    fun extractBrandKey(channelName: String): String? = extractBrandToken(channelName)?.first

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

    private fun derivePlaylistNameFromUrl(url: String, fallbackIndex: Int): String {
        runCatching {
            val uri = URI(url)
            val segments = (uri.path ?: "").split('/').filter { it.isNotBlank() }
            val rawLast = segments.lastOrNull().orEmpty()
            val decodedLast = URLDecoder.decode(rawLast, "UTF-8")
            val cleanedFile = decodedLast
                .replace(Regex("\\.(m3u8?|txt|php)$", RegexOption.IGNORE_CASE), "")
                .trim()
            val generic = Regex("^(playlist|index|list|tv|iptv|channels?|live|get)$", RegexOption.IGNORE_CASE)
                .matches(cleanedFile)
            val host = (uri.host ?: "").replace(Regex("^www\\.", RegexOption.IGNORE_CASE), "")
            if (cleanedFile.isNotEmpty() && !generic && cleanedFile.length >= 2) {
                return cleanedFile.replace(Regex("[-_]+"), " ").take(40)
            }
            if (segments.size >= 2) {
                val parent = URLDecoder.decode(segments[segments.size - 2], "UTF-8")
                    .replace(Regex("[-_]+"), " ")
                    .trim()
                if (parent.length >= 2 && !Regex("^(main|master|raw|blob)$", RegexOption.IGNORE_CASE).matches(parent)) {
                    return parent.take(40)
                }
            }
            if (host.isNotEmpty()) return host.take(40)
        }
        return "Custom Playlist $fallbackIndex"
    }

    /**
     * Extracts 1 or more valid http/https playlist links from pasted text
     * (newlines, spaces, commas, or "Name | URL" lines).
     * Returns pairs of (name, url).
     */
    fun extractPlaylistLinks(rawText: String, customBaseName: String = ""): List<Pair<String, String>> {
        val results = ArrayList<Pair<String, String>>()
        val seen = HashSet<String>()
        val urlRegex = Regex("https?://[^\\s,;'\">]+", RegexOption.IGNORE_CASE)
        val trailingPunct = Regex("[)\\],.;'\">]+$")

        for (line in rawText.split('\n')) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val matches = urlRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) continue

            var inlineName = ""
            if (matches.size == 1 && matches[0].range.first > 0) {
                val prefix = trimmed.substring(0, matches[0].range.first)
                    .replace(Regex("[|,:;\\-\\s]+$"), "")
                    .trim()
                if (prefix.isNotEmpty() && !Regex("^https?$", RegexOption.IGNORE_CASE).matches(prefix)) {
                    inlineName = prefix.take(40)
                }
            }

            for (m in matches) {
                val cleaned = m.value.replace(trailingPunct, "")
                if (!isSafeHttpUrl(cleaned)) continue
                val norm = normalizeStreamUrl(cleaned)
                if (!seen.add(norm)) continue
                val label = inlineName.ifBlank { derivePlaylistNameFromUrl(cleaned, results.size + 1) }
                results.add(label to cleaned)
            }
        }

        val base = customBaseName.trim()
        if (base.isNotEmpty()) {
            if (results.size == 1) {
                return listOf(base to results[0].second)
            } else if (results.size > 1) {
                return results.mapIndexed { idx, (_, url) -> "$base (${idx + 1})" to url }
            }
        }
        return results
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
        Regex("\\b(bn|ben|bengali|bangla|bdix|bangladesh|bangladeshi|dhaka|kolkata|calcutta|somoy|ekattor|jamuna|boishakhi|banglavision|maasranga|deepto|ekushey|mohona|nagorik|duronto|bijoy|ananda|star jalsha|jalsha|zee bangla|colors bangla|sony aath|sun bangla|akaash aath|abp ananda|atn bangla|atn news|channel i|channel 24|dbc news|gazi tv|gtv|independent tv|my tv|mytv|rtv|ntv|satv|t sports|bongo|toffee|bioscope|chorki)\\b", RegexOption.IGNORE_CASE) to "Bangla",
        Regex("\\b(ta|tam|tamil|tamilnadu|chennai|kollywood|sun tv|sun music|sun news|sun life|ktv|adithya|star vijay|vijay tv|vijay super|zee tamil|zee thirai|colors tamil|jaya tv|jaya max|jaya plus|kalaignar|murasu|isaiaruvi|polimer|puthiya thalaimurai|thanthi|raj tv|raj musix|captain tv|makkal|vasanth|news18 tamil|sathiyam|dd podhigai)\\b", RegexOption.IGNORE_CASE) to "Tamil",
        Regex("\\b(mr|mar|marathi|maharashtra|mumbai|pune|zee marathi|zee talkies|zee yuva|colors marathi|star pravah|sony marathi|fakt marathi|marathibana|abp majha|saam tv|tv9 marathi|news18 lokmat|jai maharashtra|lokshahi|maiboli|sangeet marathi|9x jhakaas|dd sahyadri)\\b", RegexOption.IGNORE_CASE) to "Marathi",
        Regex("\\b(te|tel|telugu|andhra|telangana|hyderabad|tollywood|etv telugu|etv plus|etv cinema|etv andhra|gemini tv|gemini movies|gemini comedy|gemini music|star maa|maa tv|maa movies|maa gold|zee telugu|zee cinemalu|tv9 telugu|ntv telugu|abn andhra|sakshi tv|v6 news|hmtv|10tv|t news|dd saptagiri|dd yadagiri)\\b", RegexOption.IGNORE_CASE) to "Telugu",
        Regex("\\b(ml|mal|malayalam|kerala|kochi|trivandrum|asianet|mazhavil|manorama|surya tv|surya movies|surya music|kairali|amrita tv|flowers tv|mathrubhumi|kaumudy|jeevan tv|zee keralam|we tv|kiran tv|media one|reporter tv|24 news|dd malayalam)\\b", RegexOption.IGNORE_CASE) to "Malayalam",
        Regex("\\b(kn|kan|kannada|karnataka|bengaluru|bangalore|sandalwood|udaya|suvarna|star suvarna|zee kannada|colors kannada|tv9 kannada|public tv|kasturi|chintu|dd chandana)\\b", RegexOption.IGNORE_CASE) to "Kannada",
        Regex("\\b(gu|guj|gujarati|gujarat|ahmedabad|surat|colors gujarati|zee 24 kalak|abp asmita|tv9 gujarati|sandesh news|vtv gujarati|gstv|dd girnar)\\b", RegexOption.IGNORE_CASE) to "Gujarati",
        Regex("\\b(pa|pan|punjabi|punjab|chandigarh|ludhiana|amritsar|ptc punjabi|ptc chakde|ptc news|mh1|mh one|zee punjabi|brit asia|9x tashan|balle balle|pitaara|chardikla|dd punjabi)\\b", RegexOption.IGNORE_CASE) to "Punjabi",
        Regex("\\b(or|ori|odia|oriya|odisha|bhubaneswar|tarang|sarthak|zee sarthak|otv|kanak news|prameya|kalinga tv|alankar|sidharth|manjari|dd odia)\\b", RegexOption.IGNORE_CASE) to "Odia",
        Regex("\\b(bhojpuri|bihar|patna|dabangg|b4u kadak|b4u bhojpuri|filamchi|zee biscope|sangeet bhojpuri|oscar movies)\\b", RegexOption.IGNORE_CASE) to "Bhojpuri",
        Regex("\\b(as|asm|assamese|assam|guwahati|northeast|prag news|dy365|news live|pratidin time|rang tv|ramdhenu|jonack|dd north east)\\b", RegexOption.IGNORE_CASE) to "Assamese",
        Regex("\\b(hi|hin|hindi|bollywood|desi|bharat|hindustan|india|indian|aaj tak|abp news|abp ganga|zee news|zee tv|zee cinema|zee anmol|zee action|zee classic|zee bollywood|star plus|star bharat|star gold|star utsav|sony sab|sony max|sony wah|sony pal|sony set|sab tv|colors tv|colors rishtey|colors cineplex|ndtv india|republic bharat|news18 india|tv9 bharatvarsh|dd national|dd bharati|dd kisan|dangal|shemaroo|goldmines|b4u|9xm|9x jalwa|mastiii|zing|bindass|utv|big magic|ishara|manoranjan|sanskar|aastha)\\b", RegexOption.IGNORE_CASE) to "Hindi",
        Regex("\\b(ur|urd|urdu|pakistan|pakistani|pak|lahore|karachi|islamabad|pindi|geo news|geo tv|geo kahani|geo super|ary digital|ary news|ary musik|ary qtv|hum tv|hum sitaray|hum masala|samaa|dunya|express news|bol news|ptv|dawn news|aaj news|92 news|abb takk|ktn|sindhi|pashto|khyber|apna|waseb)\\b", RegexOption.IGNORE_CASE) to "Urdu",
        Regex("\\b(en|eng|english|usa|uk|british|american|hollywood|canada|australia|bbc|cnn|cnbc|bloomberg|msnbc|fox news|fox business|fox sports|abc news|cbs|nbc|pbs|hbo|cinemax|amc|tnt|tbs|syfy|axn|tlc|discovery|animal planet|nat geo|national geographic|history|hgtv|food network|travel channel|cartoon network|disney|nickelodeon|nick|pogo|boomerang|espn|sky sports|bt sport|tnt sports|eurosport|dazn|starz|showtime|sony pix|movies now|mnx|romedy|star movies|star world|comedy central|mtv|vh1|euronews|france 24|dw|nhk|wion|cgtn|sky news|willow|sony ten|star sports)\\b", RegexOption.IGNORE_CASE) to "English",
        Regex("\\b(ar|ara|arabic|arab|mbc|rotana|al jazeera|alarabiya|al arabiya|dubai|abu dhabi|qatar|saudi|ksa|kuwait|oman|bahrain|egypt|nile|osn|spacetoon|iqraa|makkah|madinah|quran|bein)\\b", RegexOption.IGNORE_CASE) to "Arabic",
        Regex("\\b(si|sin|sinhala|sri lanka|hiru|derana|sirasa|rupavahini|swarnavahini)\\b", RegexOption.IGNORE_CASE) to "Sinhala",
        Regex("\\b(ne|nep|nepali|nepal|kathmandu|kantipur|ap1|avenues|sagarmatha)\\b", RegexOption.IGNORE_CASE) to "Nepali",
        Regex("\\b(ru|rus|russian|russia)\\b", RegexOption.IGNORE_CASE) to "Russian",
        Regex("\\b(zh|zho|chi|chinese|mandarin|cantonese|cctv|china|taiwan|hong kong)\\b", RegexOption.IGNORE_CASE) to "Chinese",
        Regex("\\b(tr|tur|turkish|turkey|trt|atv|show tv)\\b", RegexOption.IGNORE_CASE) to "Turkish",
        Regex("\\b(fa|per|fas|persian|farsi|iran|afghan|afghanistan|dari|tolo|manoto|gem tv)\\b", RegexOption.IGNORE_CASE) to "Persian",
        Regex("\\b(ko|kor|korean|korea|kbs|mbc korea|sbs|arirang)\\b", RegexOption.IGNORE_CASE) to "Korean",
        Regex("\\b(ja|jpn|japanese|japan|tokyo|fuji|tv asahi)\\b", RegexOption.IGNORE_CASE) to "Japanese",
        Regex("\\b(fr|fra|fre|french|france|tf1|tv5)\\b", RegexOption.IGNORE_CASE) to "French",
        Regex("\\b(es|spa|spanish|spain|latino|mexico|argentina|colombia|telemundo|univision)\\b", RegexOption.IGNORE_CASE) to "Spanish",
        Regex("\\b(de|deu|ger|german|germany|zdf|ard|rtl|prosieben)\\b", RegexOption.IGNORE_CASE) to "German",
        Regex("\\b(it|ita|italian|italy|rai|mediaset)\\b", RegexOption.IGNORE_CASE) to "Italian",
        Regex("\\b(pt|por|portuguese|brazil|globo|rtp)\\b", RegexOption.IGNORE_CASE) to "Portuguese",
        Regex("\\b(id|ind|indonesian|indonesia|jakarta|rcti|sctv|trans tv)\\b", RegexOption.IGNORE_CASE) to "Indonesian",
        Regex("\\b(ms|msa|malay|malaysia|astro|rtm|tv3 malaysia)\\b", RegexOption.IGNORE_CASE) to "Malay",
        Regex("\\b(th|tha|thai|thailand|bangkok)\\b", RegexOption.IGNORE_CASE) to "Thai"
    )

    private val countryToLang: Map<String, String> = mapOf(
        "bd" to "Bangla",
        "bangladesh" to "Bangla",
        "in" to "Hindi",
        "india" to "Hindi",
        "pk" to "Urdu",
        "pakistan" to "Urdu",
        "lk" to "Sinhala",
        "np" to "Nepali",
        "nepal" to "Nepali",
        "us" to "English",
        "usa" to "English",
        "gb" to "English",
        "uk" to "English",
        "ca" to "English",
        "au" to "English",
        "ie" to "English",
        "nz" to "English",
        "ru" to "Russian",
        "tr" to "Turkish",
        "sa" to "Arabic",
        "ae" to "Arabic",
        "eg" to "Arabic",
        "qa" to "Arabic",
        "kw" to "Arabic",
        "om" to "Arabic",
        "bh" to "Arabic",
        "jo" to "Arabic",
        "lb" to "Arabic",
        "iq" to "Arabic",
        "ma" to "Arabic",
        "cn" to "Chinese",
        "tw" to "Chinese",
        "hk" to "Chinese",
        "jp" to "Japanese",
        "kr" to "Korean",
        "fr" to "French",
        "es" to "Spanish",
        "mx" to "Spanish",
        "ar" to "Spanish",
        "co" to "Spanish",
        "de" to "German",
        "at" to "German",
        "ch" to "German",
        "it" to "Italian",
        "pt" to "Portuguese",
        "br" to "Portuguese",
        "id" to "Indonesian",
        "my" to "Malay",
        "th" to "Thai",
        "ir" to "Persian",
        "af" to "Persian"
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

        val combined = "${ch.category} ${ch.name}"
        for ((rx, label) in languageAliases) {
            if (rx.containsMatchIn(combined)) return label
        }

        val countryCode = ch.country?.trim()?.lowercase(Locale.US).orEmpty()
        if (countryCode.isNotEmpty()) {
            countryToLang[countryCode]?.let { return it }
        }

        val urlLower = ch.streamUrl.lowercase(Locale.US)
        if (urlLower.contains("bdix") || Regex("\\.bd(/|:|$)").containsMatchIn(urlLower)) {
            return "Bangla"
        }
        return "Other"
    }

    private val priorityLanguageRank: Map<String, Int> = mapOf(
        "bangla" to 0,
        "hindi" to 1,
        "urdu" to 2,
        "english" to 3,
        "chinese" to 4
    )

    fun getAvailableLanguages(channels: List<IptvChannel>): List<Pair<String, Int>> {
        val counts = HashMap<String, Int>()
        for (ch in channels) {
            val lang = inferChannelLanguage(ch)
            counts[lang] = (counts[lang] ?: 0) + 1
        }
        return counts.entries
            .map { it.key to it.value }
            .sortedWith { a, b ->
                val rankA = priorityLanguageRank[a.first.lowercase(Locale.US)] ?: 999
                val rankB = priorityLanguageRank[b.first.lowercase(Locale.US)] ?: 999
                when {
                    a.first == "Other" -> 1
                    b.first == "Other" -> -1
                    rankA != rankB -> rankA.compareTo(rankB)
                    b.second != a.second -> b.second.compareTo(a.second)
                    else -> a.first.compareTo(b.first, ignoreCase = true)
                }
            }
    }
}
