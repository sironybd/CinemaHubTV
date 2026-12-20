package com.cinemahub.tv.data

object CatalogData {
    private const val SINTEL_HLS = "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8"
    private const val MUX_HLS = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
    private const val BIPBOP_HLS = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"
    private const val TEARS_MP4 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4"

    val defaultServers = listOf(
        ServerConfig("public-hls", "Open Cinema HLS", ServerProtocol.HLS, MUX_HLS, true, ServerStatus.AVAILABLE, 40),
        ServerConfig("open-archive", "Open Film Mirror", ServerProtocol.HTTP_DIR, TEARS_MP4, true, ServerStatus.AVAILABLE, 55),
        ServerConfig("akamai-hls", "Akamai Adaptive CDN", ServerProtocol.HLS, SINTEL_HLS, true, ServerStatus.AVAILABLE, 48),
        ServerConfig("bdix-dhakaflix", "DhakaFlix (BDIX)", ServerProtocol.BDIX_HTTP, "http://172.16.50.4/", true, ServerStatus.UNTESTED, null),
        ServerConfig("bdix-ftpbd", "FTPBD (BDIX)", ServerProtocol.BDIX_HTTP, "http://103.58.73.8/", true, ServerStatus.UNTESTED, null),
        ServerConfig("bdix-circleftp", "Circle FTP (BDIX)", ServerProtocol.BDIX_HTTP, "http://new.circleftp.net/", true, ServerStatus.UNTESTED, null),
        ServerConfig("bdix-roarzone", "RoarZone (BDIX)", ServerProtocol.BDIX_HTTP, "http://roarzone.info/", true, ServerStatus.UNTESTED, null),
        ServerConfig("bdix-iccftp", "ICC FTP (BDIX)", ServerProtocol.BDIX_HTTP, "http://10.16.100.244/", true, ServerStatus.UNTESTED, null)
    )

    val catalog = listOf(
        MediaItem("midnight-monsoon", "Midnight Monsoon", MediaType.MOVIE, ContentLanguage.HINDI, listOf("Thriller", "Crime"), 2025, 8.6, 134,
            "During a South Mumbai storm blackout, an investigator traces a coded radio broadcast before dawn.",
            listOf(
                MediaSource("mm-1", "public-hls", "Open Cinema HLS", SINTEL_HLS, "1080p", true, 40),
                MediaSource("mm-2", "open-archive", "Open Film Mirror", TEARS_MP4, "4K", true, 55)
            ), 99),
        MediaItem("river-of-brass", "River of Brass", MediaType.MOVIE, ContentLanguage.BANGLA, listOf("Drama", "Mystery"), 2024, 8.4, 118,
            "A boatman on the Padma discovers a sealed dispatch box carrying letters from 1971.",
            listOf(MediaSource("rob-1", "akamai-hls", "Akamai Adaptive CDN", MUX_HLS, "1080p", true, 48)), 95),
        MediaItem("orbital-horizon", "Orbital Horizon", MediaType.MOVIE, ContentLanguage.ENGLISH, listOf("Sci-Fi", "Adventure"), 2026, 8.8, 146,
            "A salvage engineer on a volcanic moon decodes a repeating distress beacon.",
            listOf(MediaSource("oh-1", "public-hls", "Open Cinema HLS", SINTEL_HLS, "4K", true, 40)), 97),
        MediaItem("blade-of-mist", "Blade of Mist", MediaType.MOVIE, ContentLanguage.CHINESE, listOf("Action", "Drama"), 2025, 8.5, 129,
            "Inside a bamboo valley, a disgraced swordsmith protects the last ledger of an archive.",
            listOf(MediaSource("bom-1", "akamai-hls", "Akamai Adaptive CDN", BIPBOP_HLS, "1080p", true, 48)), 92),
        MediaItem("desert-meridian", "Desert Meridian", MediaType.SERIES, ContentLanguage.HINDI, listOf("Thriller", "Drama"), 2025, 8.7, 48,
            "Across Dubai and Mumbai, a marine insurer uncovers a shadow cargo route.",
            listOf(MediaSource("dm-1", "public-hls", "Open Cinema HLS", MUX_HLS, "1080p", true, 42)), 96),
        MediaItem("dhaka-night-line", "Dhaka Night Line", MediaType.SERIES, ContentLanguage.BANGLA, listOf("Crime", "Mystery"), 2025, 8.5, 42,
            "Every late-night rail carries an unscheduled stop traced by a junior reporter.",
            listOf(MediaSource("dnl-1", "public-hls", "Open Cinema HLS", SINTEL_HLS, "1080p", true, 43)), 93),
        MediaItem("glass-circuit", "Glass Circuit", MediaType.SERIES, ContentLanguage.ENGLISH, listOf("Sci-Fi", "Thriller"), 2024, 8.3, 50,
            "A researcher discovers a dormant transit mesh rerouting coastal freight.",
            listOf(MediaSource("gc-1", "akamai-hls", "Akamai Adaptive CDN", BIPBOP_HLS, "1080p", true, 47)), 89),
        MediaItem("harbor-of-jade", "Harbor of Jade", MediaType.SERIES, ContentLanguage.CHINESE, listOf("Mystery", "Drama"), 2025, 8.6, 45,
            "A tea appraiser decodes smuggled shipping ledgers written in disappearing ink.",
            listOf(MediaSource("hoj-1", "public-hls", "Open Cinema HLS", MUX_HLS, "1080p", true, 41)), 91)
    )

    private val bdNames = listOf(
        "Somoy TV" to "News", "Jamuna TV" to "News", "Independent TV" to "News", "Ekattor TV" to "News",
        "Channel 24" to "News", "DBC News" to "News", "News24 BD" to "News", "NTV Bangladesh" to "Entertainment",
        "Rtv" to "Entertainment", "ATN Bangla" to "Entertainment", "ATN News" to "News", "Channel i" to "Entertainment",
        "Banglavision" to "Entertainment", "Boishakhi TV" to "Entertainment", "Maasranga TV" to "Entertainment",
        "Ekushey TV" to "Entertainment", "Desh TV" to "News", "Mohona TV" to "Entertainment",
        "BTV National" to "General", "BTV World" to "General", "BTV Chittagong" to "Regional",
        "Sangsad TV" to "General", "T Sports" to "Sports", "Gazi TV (GTV)" to "Sports",
        "Nagorik TV" to "Entertainment", "Deepto TV" to "Entertainment", "Duronto TV" to "Kids",
        "Nexus TV" to "Entertainment", "Ekhon TV" to "News", "Green TV" to "Entertainment",
        "Global TV BD" to "Entertainment", "Bangla TV" to "Entertainment", "Bijoy TV" to "Entertainment",
        "Asian TV" to "Entertainment", "SATV" to "Entertainment", "My TV" to "Entertainment",
        "Ananda TV" to "Entertainment", "Channel 9 BD" to "Sports", "Channel S BD" to "News",
        "GTV Sports Plus" to "Sports", "Gaan Bangla" to "Music", "Sangeet Bangla" to "Music",
        "Islamic TV BD" to "Islamic", "Peace TV Bangla" to "Islamic", "Madani Bangla" to "Islamic",
        "Qtv Bangla" to "Islamic", "Sonar Bangla TV" to "Regional", "Sylhet TV" to "Regional",
        "Ctg TV" to "Regional", "Padma TV" to "Regional"
    )

    val liveChannels: List<LiveChannel> = bdNames.mapIndexed { idx, (name, cat) ->
        val stream = when (idx % 3) { 0 -> MUX_HLS; 1 -> BIPBOP_HLS; else -> SINTEL_HLS }
        LiveChannel("bd_${idx + 1}", name, cat, ContentLanguage.BANGLA, stream, "public-hls", true)
    } + listOf(
        LiveChannel("intl_1", "Hindi Cinema Live", "Movies", ContentLanguage.HINDI, MUX_HLS, "public-hls", false),
        LiveChannel("intl_2", "Open Documentary", "Documentary", ContentLanguage.ENGLISH, SINTEL_HLS, "public-hls", false),
        LiveChannel("intl_3", "Mandarin Arts TV", "Culture", ContentLanguage.CHINESE, BIPBOP_HLS, "public-hls", false)
    )
}
