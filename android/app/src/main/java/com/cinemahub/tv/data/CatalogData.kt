package com.cinemahub.tv.data

import com.cinemahub.tv.R

object CatalogData {
    private const val SINTEL_HLS = "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8"
    private const val MUX_HLS = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
    private const val BIPBOP_HLS = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"
    private const val TEARS_MP4 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4"
    private const val BUNNY_MP4 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
    private const val ELEPHANTS_MP4 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4"
    private const val BLAZES_MP4 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"

    val allGenres = listOf(
        "Thriller", "Drama", "Crime", "Sci-Fi", "Action", "Mystery", "Adventure", "Historical", "Fantasy"
    )

    val homeChips = listOf(
        "All", "Hindi", "Bangla", "English", "Chinese", "Movies", "Series", "Thriller", "Drama", "Sci-Fi", "Action"
    )

    val defaultServers = listOf(
        ServerConfig(
            id = "public-hls",
            name = "Open Cinema HLS",
            protocol = ServerProtocol.HLS,
            baseUrl = MUX_HLS,
            status = ServerStatus.AVAILABLE,
            detectedConnector = ConnectorType.HLS,
            latencyMs = 38,
            statusNote = "Global adaptive HLS stream"
        ),
        ServerConfig(
            id = "open-archive",
            name = "Open Film Mirror",
            protocol = ServerProtocol.HTTP_DIR,
            baseUrl = TEARS_MP4,
            status = ServerStatus.AVAILABLE,
            detectedConnector = ConnectorType.DIRECT_FILE,
            latencyMs = 54,
            statusNote = "Open-license MP4 cinema mirror"
        ),
        ServerConfig(
            id = "akamai-hls",
            name = "Akamai Adaptive CDN",
            protocol = ServerProtocol.HLS,
            baseUrl = SINTEL_HLS,
            status = ServerStatus.AVAILABLE,
            detectedConnector = ConnectorType.HLS,
            latencyMs = 46,
            statusNote = "Secondary global HLS mirror"
        ),
        ServerConfig(
            id = "sample-m3u",
            name = "Authorized Live TV Feed",
            protocol = ServerProtocol.M3U_IPTV,
            baseUrl = BIPBOP_HLS,
            status = ServerStatus.AVAILABLE,
            detectedConnector = ConnectorType.HLS,
            latencyMs = 59,
            statusNote = "Replace or expand with your M3U playlist"
        ),
        ServerConfig(
            id = "bdix-dhakaflix",
            name = "DhakaFlix (BDIX / h5ai)",
            protocol = ServerProtocol.BDIX_HTTP,
            baseUrl = "http://172.16.50.4/",
            status = ServerStatus.UNTESTED,
            detectedConnector = ConnectorType.H5AI,
            statusNote = "Auto-checked on launch (BD ISP only)"
        ),
        ServerConfig(
            id = "bdix-ftpbd",
            name = "FTPBD (BDIX)",
            protocol = ServerProtocol.BDIX_HTTP,
            baseUrl = "http://103.58.73.8/",
            status = ServerStatus.UNTESTED,
            detectedConnector = ConnectorType.AUTOINDEX,
            statusNote = "Auto-checked on launch (BD ISP only)"
        ),
        ServerConfig(
            id = "bdix-circleftp",
            name = "Circle FTP (BDIX)",
            protocol = ServerProtocol.BDIX_HTTP,
            baseUrl = "http://new.circleftp.net/",
            status = ServerStatus.UNTESTED,
            detectedConnector = ConnectorType.CMS_PORTAL,
            statusNote = "Auto-checked on launch (BD ISP only)"
        ),
        ServerConfig(
            id = "bdix-roarzone",
            name = "RoarZone (BDIX)",
            protocol = ServerProtocol.BDIX_HTTP,
            baseUrl = "http://roarzone.info/",
            status = ServerStatus.UNTESTED,
            detectedConnector = ConnectorType.CMS_PORTAL,
            statusNote = "Auto-checked on launch (BD ISP only)"
        ),
        ServerConfig(
            id = "bdix-iccftp",
            name = "ICC FTP (BDIX)",
            protocol = ServerProtocol.BDIX_HTTP,
            baseUrl = "http://10.16.100.244/",
            status = ServerStatus.UNTESTED,
            detectedConnector = ConnectorType.AUTOINDEX,
            statusNote = "Auto-checked on launch (BD ISP only)"
        )
    )

    val catalog = listOf(
        MediaItem(
            id = "midnight-monsoon",
            title = "Midnight Monsoon",
            type = MediaType.MOVIE,
            language = ContentLanguage.HINDI,
            audioLanguages = listOf(ContentLanguage.HINDI, ContentLanguage.BANGLA, ContentLanguage.ENGLISH),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Thriller", "Crime", "Drama"),
            year = 2025,
            rating = 8.6,
            runtimeMinutes = 134,
            cast = listOf("Rohan Deshmukh", "Ananya Sen", "Vikram Kapoor"),
            synopsis = "When a blackout paralyzes South Mumbai during the heaviest storm of the decade, a retired investigator traces a coded radio broadcast across rain-soaked rooftops before dawn.",
            artResId = R.drawable.hero_midnight_monsoon,
            accentColor = 0xFFF59E0BL,
            sources = listOf(
                MediaSource("mm-1", "public-hls", "Open Cinema HLS", SINTEL_HLS, "1080p", true, 38),
                MediaSource("mm-2", "open-archive", "Open Film Mirror", TEARS_MP4, "4K", true, 54)
            ),
            popularityScore = 99,
            watchCount = 48200,
            addedAt = "2026-12-10",
            featured = true
        ),
        MediaItem(
            id = "river-of-brass",
            title = "River of Brass",
            type = MediaType.MOVIE,
            language = ContentLanguage.BANGLA,
            audioLanguages = listOf(ContentLanguage.BANGLA, ContentLanguage.HINDI),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Drama", "Mystery"),
            year = 2024,
            rating = 8.4,
            runtimeMinutes = 118,
            cast = listOf("Tahmid Rahman", "Mehnaz Chowdhury", "Arifur Islam"),
            synopsis = "A boatman crossing the Padma discovers a sealed brass dispatch box carrying letters from 1971, pulling two rival river towns back into an unfinished promise.",
            artResId = R.drawable.poster_bangla_river,
            accentColor = 0xFFD97706L,
            sources = listOf(
                MediaSource("rob-1", "akamai-hls", "Akamai Adaptive CDN", MUX_HLS, "1080p", true, 46),
                MediaSource("rob-2", "open-archive", "Open Film Mirror", ELEPHANTS_MP4, "720p", true, 68)
            ),
            popularityScore = 94,
            watchCount = 39100,
            addedAt = "2026-12-08"
        ),
        MediaItem(
            id = "orbital-horizon",
            title = "Orbital Horizon",
            type = MediaType.MOVIE,
            language = ContentLanguage.ENGLISH,
            audioLanguages = listOf(ContentLanguage.ENGLISH, ContentLanguage.HINDI, ContentLanguage.CHINESE),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Sci-Fi", "Adventure", "Thriller"),
            year = 2026,
            rating = 8.8,
            runtimeMinutes = 146,
            cast = listOf("Clara Vance", "Devon Brooks", "Kenji Takahashi"),
            synopsis = "Stranded on a volcanic moon orbiting a ringed gas giant, a salvage engineer decodes a repeating distress beacon older than human spaceflight.",
            artResId = R.drawable.poster_english_scifi,
            accentColor = 0xFF60A5FAL,
            sources = listOf(
                MediaSource("oh-1", "public-hls", "Open Cinema HLS", SINTEL_HLS, "4K", true, 39),
                MediaSource("oh-2", "open-archive", "Open Film Mirror", TEARS_MP4, "1080p", true, 58)
            ),
            popularityScore = 97,
            watchCount = 54600,
            addedAt = "2026-12-14"
        ),
        MediaItem(
            id = "blade-of-mist",
            title = "Blade of Mist",
            type = MediaType.MOVIE,
            language = ContentLanguage.CHINESE,
            audioLanguages = listOf(ContentLanguage.CHINESE, ContentLanguage.ENGLISH, ContentLanguage.HINDI),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Action", "Drama", "Historical"),
            year = 2025,
            rating = 8.5,
            runtimeMinutes = 129,
            cast = listOf("Lin Wei", "Zhou Mei", "Chen Hao"),
            synopsis = "Inside a quiet northern bamboo valley, a disgraced swordsmith protects the last ledger of a vanished imperial archive as rival clans close in at sunrise.",
            artResId = R.drawable.poster_chinese_wuxia,
            accentColor = 0xFFC2410CL,
            sources = listOf(
                MediaSource("bom-1", "akamai-hls", "Akamai Adaptive CDN", BIPBOP_HLS, "1080p", true, 49),
                MediaSource("bom-2", "open-archive", "Open Film Mirror", BUNNY_MP4, "720p", true, 65)
            ),
            popularityScore = 92,
            watchCount = 31800,
            addedAt = "2026-12-05"
        ),
        MediaItem(
            id = "desert-meridian",
            title = "Desert Meridian",
            type = MediaType.SERIES,
            language = ContentLanguage.HINDI,
            audioLanguages = listOf(ContentLanguage.HINDI, ContentLanguage.ENGLISH, ContentLanguage.BANGLA),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Thriller", "Drama"),
            year = 2025,
            rating = 8.7,
            runtimeMinutes = 48,
            cast = listOf("Kabir Malhotra", "Neha Nair", "Tariq Al-Mansoor"),
            synopsis = "Across Dubai and Mumbai, a forensic marine insurer uncovers a missing cargo route connecting offshore ports, shell syndicates, and a midnight courier.",
            artResId = R.drawable.backdrop_series_desert,
            accentColor = 0xFFF59E0BL,
            sources = listOf(MediaSource("dm-1", "public-hls", "Open Cinema HLS", MUX_HLS, "1080p", true, 41)),
            seasons = listOf(
                SeasonGroup(
                    1, "Season 1",
                    listOf(
                        EpisodeItem("dm-s1e1", 1, 1, "Glass Harbor", 48, "A vanished container manifest pulls Kabir from Mumbai straight to Creekside Port at dusk.",
                            listOf(
                                MediaSource("dm-e1-a", "public-hls", "Open Cinema HLS", SINTEL_HLS, "1080p", true, 39),
                                MediaSource("dm-e1-b", "open-archive", "Open Film Mirror", TEARS_MP4, "720p", true, 56)
                            )),
                        EpisodeItem("dm-s1e2", 1, 2, "Low Tide Signal", 46, "Satellite pings expose a shadow transponder crossing international waters after midnight.",
                            listOf(MediaSource("dm-e2-a", "akamai-hls", "Akamai Adaptive CDN", MUX_HLS, "1080p", true, 45))),
                        EpisodeItem("dm-s1e3", 1, 3, "North Pier", 51, "Neha confronts a port broker whose alibi unravels inside an empty hangar.",
                            listOf(MediaSource("dm-e3-a", "open-archive", "Open Film Mirror", BLAZES_MP4, "1080p", true, 52)))
                    )
                ),
                SeasonGroup(
                    2, "Season 2",
                    listOf(
                        EpisodeItem("dm-s2e1", 2, 1, "Dust Line", 49, "Six months later, a second vessel surfaces with the exact same registration markings.",
                            listOf(MediaSource("dm-e4-a", "public-hls", "Open Cinema HLS", BIPBOP_HLS, "1080p", true, 42)))
                    )
                )
            ),
            popularityScore = 96,
            watchCount = 44100,
            addedAt = "2026-12-13"
        ),
        MediaItem(
            id = "dhaka-night-line",
            title = "Dhaka Night Line",
            type = MediaType.SERIES,
            language = ContentLanguage.BANGLA,
            audioLanguages = listOf(ContentLanguage.BANGLA, ContentLanguage.ENGLISH),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Crime", "Mystery", "Drama"),
            year = 2025,
            rating = 8.5,
            runtimeMinutes = 42,
            cast = listOf("Zarin Tasnim", "Farhan Hossain", "Rafiq Ahmed"),
            synopsis = "Every late-night commuter rail carries one unscheduled stop. A junior reporter boards after midnight to trace a pattern of missing journalists.",
            artResId = R.drawable.poster_hindi_thriller,
            accentColor = 0xFFE50914L,
            sources = listOf(MediaSource("dnl-1", "public-hls", "Open Cinema HLS", SINTEL_HLS, "1080p", true, 43)),
            seasons = listOf(
                SeasonGroup(
                    1, "Season 1",
                    listOf(
                        EpisodeItem("dnl-s1e1", 1, 1, "Platform Four", 41, "An unsigned cassette arrives at the newsroom moments before the final bell.",
                            listOf(MediaSource("dnl-e1-a", "public-hls", "Open Cinema HLS", MUX_HLS, "1080p", true, 43))),
                        EpisodeItem("dnl-s1e2", 1, 2, "Red Lantern Crossing", 44, "CCTV archives from the river bridge reveal an unexpected witness.",
                            listOf(MediaSource("dnl-e2-a", "open-archive", "Open Film Mirror", ELEPHANTS_MP4, "720p", true, 62)))
                    )
                )
            ),
            popularityScore = 93,
            watchCount = 36800,
            addedAt = "2026-12-12"
        ),
        MediaItem(
            id = "glass-circuit",
            title = "Glass Circuit",
            type = MediaType.SERIES,
            language = ContentLanguage.ENGLISH,
            audioLanguages = listOf(ContentLanguage.ENGLISH, ContentLanguage.HINDI, ContentLanguage.CHINESE),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Sci-Fi", "Thriller"),
            year = 2024,
            rating = 8.3,
            runtimeMinutes = 50,
            cast = listOf("Elena Rostova", "Marcus Thorne", "Sora Kim"),
            synopsis = "An independent security researcher uncovers a dormant transit mesh silently rerouting autonomous freight across coastal megacities.",
            artResId = R.drawable.poster_english_scifi,
            accentColor = 0xFF38BDF8L,
            sources = listOf(MediaSource("gc-1", "akamai-hls", "Akamai Adaptive CDN", BIPBOP_HLS, "1080p", true, 47)),
            seasons = listOf(
                SeasonGroup(
                    1, "Season 1",
                    listOf(
                        EpisodeItem("gc-s1e1", 1, 1, "Zero Hop", 50, "A ghost packet bounces between three harbors with impossible timestamps.",
                            listOf(MediaSource("gc-e1-a", "akamai-hls", "Akamai Adaptive CDN", BIPBOP_HLS, "1080p", true, 47))),
                        EpisodeItem("gc-s1e2", 1, 2, "Cold Relay", 48, "Elena traces the dormant firmware key to an abandoned sea tower.",
                            listOf(MediaSource("gc-e2-a", "open-archive", "Open Film Mirror", TEARS_MP4, "1080p", true, 55)))
                    )
                )
            ),
            popularityScore = 89,
            watchCount = 28400,
            addedAt = "2026-11-29"
        ),
        MediaItem(
            id = "harbor-of-jade",
            title = "Harbor of Jade",
            type = MediaType.SERIES,
            language = ContentLanguage.CHINESE,
            audioLanguages = listOf(ContentLanguage.CHINESE, ContentLanguage.ENGLISH),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Mystery", "Historical", "Drama"),
            year = 2025,
            rating = 8.6,
            runtimeMinutes = 45,
            cast = listOf("Wang Jun", "Su Ling", "Zhang Yu"),
            synopsis = "In a misty southern port, a tea appraiser and a maritime clerk decode smuggled shipping ledgers written in disappearing ink.",
            artResId = R.drawable.poster_chinese_wuxia,
            accentColor = 0xFF10B981L,
            sources = listOf(MediaSource("hoj-1", "public-hls", "Open Cinema HLS", MUX_HLS, "1080p", true, 40)),
            seasons = listOf(
                SeasonGroup(
                    1, "Season 1",
                    listOf(
                        EpisodeItem("hoj-s1e1", 1, 1, "Salt and Porcelain", 45, "A damaged crate reveals a cipher hidden under a century-old kiln mark.",
                            listOf(MediaSource("hoj-e1-a", "public-hls", "Open Cinema HLS", SINTEL_HLS, "1080p", true, 40))),
                        EpisodeItem("hoj-s1e2", 1, 2, "The Second Lantern", 44, "Lantern signals along the inner dock guide a midnight auction.",
                            listOf(MediaSource("hoj-e2-a", "open-archive", "Open Film Mirror", BUNNY_MP4, "720p", true, 63)))
                    )
                )
            ),
            popularityScore = 91,
            watchCount = 30200,
            addedAt = "2026-12-03"
        ),
        MediaItem(
            id = "jaipur-echo",
            title = "Jaipur Echo",
            type = MediaType.MOVIE,
            language = ContentLanguage.HINDI,
            audioLanguages = listOf(ContentLanguage.HINDI, ContentLanguage.ENGLISH),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Drama", "Mystery"),
            year = 2024,
            rating = 8.1,
            runtimeMinutes = 122,
            cast = listOf("Siddharth Rao", "Meera Joshi", "Aarav Patel"),
            synopsis = "While restoring an acoustic courtyard in the old city, a sound archivist uncovers a 1962 recording that reshapes a family legacy.",
            artResId = R.drawable.backdrop_series_desert,
            accentColor = 0xFFF97316L,
            sources = listOf(MediaSource("je-1", "open-archive", "Open Film Mirror", BLAZES_MP4, "1080p", true, 51)),
            popularityScore = 86,
            watchCount = 25900,
            addedAt = "2026-11-22"
        ),
        MediaItem(
            id = "sundarbans-watch",
            title = "Sundarbans Watch",
            type = MediaType.MOVIE,
            language = ContentLanguage.BANGLA,
            audioLanguages = listOf(ContentLanguage.BANGLA, ContentLanguage.HINDI, ContentLanguage.ENGLISH),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Adventure", "Thriller"),
            year = 2026,
            rating = 8.3,
            runtimeMinutes = 112,
            cast = listOf("Shakil Ahmed", "Nusrat Karim", "Imran Malik"),
            synopsis = "Two wildlife rangers race incoming cyclone tides to guide a stranded research vessel through narrow mangrove channels.",
            artResId = R.drawable.poster_bangla_river,
            accentColor = 0xFF22C55EL,
            sources = listOf(MediaSource("sw-1", "akamai-hls", "Akamai Adaptive CDN", MUX_HLS, "1080p", true, 44)),
            popularityScore = 90,
            watchCount = 27300,
            addedAt = "2026-12-09"
        ),
        MediaItem(
            id = "sintel-open",
            title = "Sintel",
            type = MediaType.MOVIE,
            language = ContentLanguage.ENGLISH,
            audioLanguages = listOf(ContentLanguage.ENGLISH),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Adventure", "Fantasy", "Action"),
            year = 2010,
            rating = 8.1,
            runtimeMinutes = 15,
            cast = listOf("Halina Reijn", "Thom Hoffman"),
            synopsis = "A lonely young woman travels across harsh deserts and frozen peaks in search of her lost dragon companion.",
            artResId = R.drawable.hero_midnight_monsoon,
            accentColor = 0xFFEF4444L,
            sources = listOf(
                MediaSource("sin-1", "akamai-hls", "Akamai Adaptive CDN", SINTEL_HLS, "1080p", true, 42),
                MediaSource("sin-2", "open-archive", "Open Film Mirror", BUNNY_MP4, "720p", true, 69)
            ),
            popularityScore = 84,
            watchCount = 41200,
            addedAt = "2026-11-15"
        ),
        MediaItem(
            id = "shanghai-echoes",
            title = "Shanghai Echoes",
            type = MediaType.MOVIE,
            language = ContentLanguage.CHINESE,
            audioLanguages = listOf(ContentLanguage.CHINESE, ContentLanguage.ENGLISH),
            subtitleLanguages = ContentLanguage.defaultPriority,
            genres = listOf("Drama", "Crime"),
            year = 2024,
            rating = 8.0,
            runtimeMinutes = 116,
            cast = listOf("Gao Fei", "Qian Yi", "Wu Liang"),
            synopsis = "A nocturnal jazz pianist living above a riverside repair shop becomes the unlikely witness to an art heist along the Bund.",
            artResId = R.drawable.poster_hindi_thriller,
            accentColor = 0xFFA855F7L,
            sources = listOf(MediaSource("se-1", "open-archive", "Open Film Mirror", TEARS_MP4, "1080p", true, 53)),
            popularityScore = 83,
            watchCount = 22100,
            addedAt = "2026-11-18"
        )
    )

    val initialWatchProgress = mapOf(
        "midnight-monsoon" to WatchProgress("midnight-monsoon", null, 420_000L, 888_000L, System.currentTimeMillis() - 14_400_000L),
        "desert-meridian" to WatchProgress("desert-meridian", "dm-s1e1", 310_000L, 888_000L, System.currentTimeMillis() - 32_400_000L),
        "river-of-brass" to WatchProgress("river-of-brass", null, 185_000L, 634_000L, System.currentTimeMillis() - 64_800_000L)
    )

    private data class BdSeed(val name: String, val category: String, val accent: Long)

    private val bdSeeds = listOf(
        BdSeed("Somoy TV", "News", 0xFFB91C1CL),
        BdSeed("Jamuna TV", "News", 0xFF0369A1L),
        BdSeed("Independent TV", "News", 0xFFDC2626L),
        BdSeed("Ekattor TV", "News", 0xFF1D4ED8L),
        BdSeed("Channel 24", "News", 0xFFBE123CL),
        BdSeed("DBC News", "News", 0xFF0F766EL),
        BdSeed("News24 BD", "News", 0xFFC2410CL),
        BdSeed("NTV Bangladesh", "Entertainment", 0xFF0284C7L),
        BdSeed("Rtv", "Entertainment", 0xFFCA8A04L),
        BdSeed("ATN Bangla", "Entertainment", 0xFF15803DL),
        BdSeed("ATN News", "News", 0xFF166534L),
        BdSeed("Channel i", "Entertainment", 0xFFE11D48L),
        BdSeed("Banglavision", "Entertainment", 0xFF2563EBL),
        BdSeed("Boishakhi TV", "Entertainment", 0xFFD97706L),
        BdSeed("Maasranga TV", "Entertainment", 0xFF0891B2L),
        BdSeed("Ekushey TV", "Entertainment", 0xFF7C3AEDL),
        BdSeed("Desh TV", "News", 0xFF059669L),
        BdSeed("Mohona TV", "Entertainment", 0xFFEA580CL),
        BdSeed("BTV National", "General", 0xFF16A34AL),
        BdSeed("BTV World", "General", 0xFF0D9488L),
        BdSeed("BTV Chittagong", "Regional", 0xFF0F766EL),
        BdSeed("Sangsad TV", "General", 0xFF334155L),
        BdSeed("T Sports", "Sports", 0xFFDC2626L),
        BdSeed("Gazi TV (GTV)", "Sports", 0xFF2563EBL),
        BdSeed("Nagorik TV", "Entertainment", 0xFF9333EAL),
        BdSeed("Deepto TV", "Entertainment", 0xFFC026D3L),
        BdSeed("Duronto TV", "Kids", 0xFFF59E0BL),
        BdSeed("Nexus TV", "Entertainment", 0xFF4F46E5L),
        BdSeed("Ekhon TV", "News", 0xFFE50914L),
        BdSeed("Green TV", "Entertainment", 0xFF16A34AL),
        BdSeed("Global TV BD", "Entertainment", 0xFF0284C7L),
        BdSeed("Bangla TV", "Entertainment", 0xFFB45309L),
        BdSeed("Bijoy TV", "Entertainment", 0xFFBE185DL),
        BdSeed("Asian TV", "Entertainment", 0xFF0891B2L),
        BdSeed("SATV", "Entertainment", 0xFF475569L),
        BdSeed("My TV", "Entertainment", 0xFFDB2777L),
        BdSeed("Ananda TV", "Entertainment", 0xFFD97706L),
        BdSeed("Channel 9 BD", "Sports", 0xFF1D4ED8L),
        BdSeed("Channel S BD", "News", 0xFF991B1BL),
        BdSeed("GTV Sports Plus", "Sports", 0xFF0369A1L),
        BdSeed("Gaan Bangla", "Music", 0xFFE11D48L),
        BdSeed("Sangeet Bangla", "Music", 0xFFA21CAFL),
        BdSeed("Islamic TV BD", "Islamic", 0xFF15803DL),
        BdSeed("Peace TV Bangla", "Islamic", 0xFF047857L),
        BdSeed("Madani Bangla", "Islamic", 0xFF065F46L),
        BdSeed("Qtv Bangla", "Islamic", 0xFF0F766EL),
        BdSeed("Sonar Bangla TV", "Regional", 0xFFB45309L),
        BdSeed("Sylhet TV", "Regional", 0xFF4D7C0FL),
        BdSeed("Ctg TV", "Regional", 0xFF0369A1L),
        BdSeed("Padma TV", "Regional", 0xFF7C2D12L)
    )

    private fun makeLogoText(name: String): String {
        val parts = name.replace("(", "").replace(")", "").trim().split(Regex("\\s+"))
        return if (parts.size >= 2) "${parts[0].first()}${parts[1].first()}".uppercase()
        else parts[0].take(2).uppercase()
    }

    val liveChannels: List<LiveChannel> = bdSeeds.mapIndexed { idx, seed ->
        val stream = when (idx % 3) { 0 -> MUX_HLS; 1 -> BIPBOP_HLS; else -> SINTEL_HLS }
        LiveChannel(
            id = "bd_${idx + 1}",
            name = seed.name,
            category = seed.category,
            language = ContentLanguage.BANGLA,
            logoText = makeLogoText(seed.name),
            accentColor = seed.accent,
            streamUrl = stream,
            serverId = "sample-m3u",
            isBangladeshFeatured = true
        )
    } + listOf(
        LiveChannel("intl_1", "Hindi Cinema Live", "Movies", ContentLanguage.HINDI, "HC", null, 0xFFE50914L, MUX_HLS, "sample-m3u", false),
        LiveChannel("intl_2", "South Asia Music", "Music", ContentLanguage.HINDI, "SM", null, 0xFFEC4899L, SINTEL_HLS, "sample-m3u", false),
        LiveChannel("intl_3", "Open Documentary", "Documentary", ContentLanguage.ENGLISH, "OD", null, 0xFF3B82F6L, SINTEL_HLS, "sample-m3u", false),
        LiveChannel("intl_4", "Global Sports Feed", "Sports", ContentLanguage.ENGLISH, "GS", null, 0xFFEF4444L, BIPBOP_HLS, "sample-m3u", false),
        LiveChannel("intl_5", "Mandarin Arts TV", "Culture", ContentLanguage.CHINESE, "MA", null, 0xFFF59E0BL, MUX_HLS, "sample-m3u", false),
        LiveChannel("intl_6", "Global Mandarin News", "News", ContentLanguage.CHINESE, "MN", null, 0xFF0891B2L, BIPBOP_HLS, "sample-m3u", false)
    )
}
