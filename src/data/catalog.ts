import {
  LanguageCode,
  LiveChannel,
  MediaItem,
  ServerConfig,
  WatchProgress,
} from '../types/cinema';

// Generated high-fidelity cinema artwork paths
const ART_HERO_MONSOON = '/src/assets/images/hero_midnight_monsoon_1797757360582.jpg';
const ART_HINDI_THRILLER = '/src/assets/images/poster_hindi_thriller_1797757360203.jpg';
const ART_BANGLA_RIVER = '/src/assets/images/poster_bangla_river_1797757360532.jpg';
const ART_ENGLISH_SCIFI = '/src/assets/images/poster_english_scifi_1797757361286.jpg';
const ART_CHINESE_WUXIA = '/src/assets/images/poster_chinese_wuxia_1797757360461.jpg';
const ART_DESERT_SERIES = '/src/assets/images/backdrop_series_desert_1797757360685.jpg';

// Legally accessible, public open-license HLS & MP4 streams for immediate playback
const STREAM_SINTEL_HLS = 'https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8';
const STREAM_MUX_HLS = 'https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8';
const STREAM_TEARS_MP4 = 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4';
const STREAM_BUNNY_MP4 = 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4';
const STREAM_ELEPHANTS_MP4 = 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4';
const STREAM_FOR_BLAZES = 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4';
const STREAM_BIPBOP_HLS = 'https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8';

// All servers are registered in the single unified International Mode.
// CinemaHub automatically tests connectivity and displays ONLY items playable on the current network.
export const DEFAULT_SERVERS: ServerConfig[] = [
  {
    id: 'public-hls',
    name: 'Open Cinema HLS',
    type: 'hls',
    baseUrl: 'https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8',
    isInternationalSafe: true,
    enabled: true,
    status: 'available',
    latencyMs: 38,
    note: 'Global adaptive HLS stream reachable worldwide.',
  },
  {
    id: 'open-archive',
    name: 'Open Film Mirror',
    type: 'http-dir',
    baseUrl: 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/',
    isInternationalSafe: true,
    enabled: true,
    status: 'available',
    latencyMs: 54,
    note: 'Open-license cinema MP4 mirror for instant playback.',
  },
  {
    id: 'akamai-hls',
    name: 'Akamai Adaptive CDN',
    type: 'hls',
    baseUrl: 'https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8',
    isInternationalSafe: true,
    enabled: true,
    status: 'available',
    latencyMs: 46,
    note: 'Secondary HLS mirror for failover and best-source ranking.',
  },
  {
    id: 'sample-m3u',
    name: 'Authorized Live TV Feed',
    type: 'm3u',
    baseUrl: 'https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8',
    isInternationalSafe: true,
    enabled: true,
    status: 'available',
    latencyMs: 61,
    note: 'Default authorized demo feed for Live TV. Replace with your own M3U/M3U8 playlist anytime.',
  },
  {
    id: 'bdix-dhakaflix',
    name: 'DhakaFlix (BDIX)',
    type: 'bdix',
    baseUrl: 'http://172.16.50.4/',
    isInternationalSafe: false,
    enabled: true,
    status: 'untested',
    latencyMs: null,
    note: 'Auto-checked on launch. Hidden from catalog whenever unreachable on your network.',
  },
  {
    id: 'bdix-ftpbd',
    name: 'FTPBD (BDIX)',
    type: 'bdix',
    baseUrl: 'http://103.58.73.8/',
    isInternationalSafe: false,
    enabled: true,
    status: 'untested',
    latencyMs: null,
    note: 'Auto-checked on launch. Appears in playback only on participating BDIX networks.',
  },
  {
    id: 'bdix-circleftp',
    name: 'Circle FTP (BDIX)',
    type: 'bdix',
    baseUrl: 'http://new.circleftp.net/',
    isInternationalSafe: false,
    enabled: true,
    status: 'untested',
    latencyMs: null,
    note: 'Auto-checked on launch. Filtered out automatically when unreachable.',
  },
  {
    id: 'bdix-roarzone',
    name: 'RoarZone (BDIX)',
    type: 'bdix',
    baseUrl: 'http://roarzone.info/',
    isInternationalSafe: false,
    enabled: true,
    status: 'untested',
    latencyMs: null,
    note: 'Auto-checked on launch. Filtered out automatically when unreachable.',
  },
  {
    id: 'bdix-iccftp',
    name: 'ICC FTP (BDIX)',
    type: 'bdix',
    baseUrl: 'http://10.16.100.244/',
    isInternationalSafe: false,
    enabled: true,
    status: 'untested',
    latencyMs: null,
    note: 'Auto-checked on launch. Private BDIX host visible in playback only when reachable.',
  },
];

export const RAW_CATALOG: MediaItem[] = [
  {
    id: 'midnight-monsoon',
    title: 'Midnight Monsoon',
    type: 'movie',
    originalLanguage: 'hi',
    availableAudio: ['hi', 'bn', 'en'],
    availableSubtitles: ['hi', 'bn', 'en', 'zh'],
    genres: ['Thriller', 'Crime', 'Drama'],
    year: 2025,
    rating: 8.6,
    runtimeMinutes: 134,
    cast: ['Rohan Deshmukh', 'Ananya Sen', 'Vikram Kapoor'],
    synopsis:
      'When a blackout paralyzes South Mumbai during the heaviest storm of the decade, a retired investigator traces a coded radio broadcast across rain-soaked rooftops before dawn.',
    posterUrl: ART_HINDI_THRILLER,
    backdropUrl: ART_HERO_MONSOON,
    posterTheme: { from: '#1a120b', via: '#3a2414', to: '#0a0a0c', accent: '#f59e0b', motif: 'noir' },
    sources: [
      {
        id: 'mm-hls-1',
        serverId: 'public-hls',
        serverName: 'Open Cinema HLS',
        protocol: 'hls',
        streamUrl: STREAM_SINTEL_HLS,
        quality: '1080p',
        reachable: true,
        latencyMs: 38,
      },
    ],
    trendingScore: 99,
    watchCount: 48200,
    addedAt: '2026-12-10',
    featured: true,
  },
  // Duplicate entry demonstrating cross-server deduplication and auto best-source ranking
  {
    id: 'midnight-monsoon-mirror',
    title: 'Midnight Monsoon 2025 1080p',
    type: 'movie',
    originalLanguage: 'hi',
    availableAudio: ['hi', 'en'],
    availableSubtitles: ['en', 'hi', 'bn', 'zh'],
    genres: ['Thriller', 'Crime'],
    year: 2025,
    rating: 8.6,
    runtimeMinutes: 134,
    cast: ['Rohan Deshmukh', 'Ananya Sen', 'Vikram Kapoor'],
    synopsis: 'Mirror copy of Midnight Monsoon.',
    posterTheme: { from: '#1a120b', via: '#3a2414', to: '#0a0a0c', accent: '#f59e0b', motif: 'noir' },
    sources: [
      {
        id: 'mm-mp4-2',
        serverId: 'open-archive',
        serverName: 'Open Film Mirror',
        protocol: 'mp4',
        streamUrl: STREAM_TEARS_MP4,
        quality: '4K',
        reachable: true,
        latencyMs: 54,
      },
      {
        id: 'mm-bdix-3',
        serverId: 'bdix-dhakaflix',
        serverName: 'DhakaFlix (BDIX)',
        protocol: 'http-dir',
        streamUrl: 'http://172.16.50.4/movies/midnight-monsoon.mp4',
        quality: '1080p',
        reachable: false,
        latencyMs: 999,
      },
    ],
    trendingScore: 95,
    watchCount: 12000,
    addedAt: '2026-12-11',
  },
  // Example BDIX-only entry that will automatically stay hidden unless DhakaFlix is actually reachable!
  {
    id: 'bdix-only-example',
    title: 'Metro Express Local Archive',
    type: 'movie',
    originalLanguage: 'bn',
    availableAudio: ['bn'],
    availableSubtitles: ['bn', 'en'],
    genres: ['Drama'],
    year: 2025,
    rating: 8.0,
    runtimeMinutes: 112,
    cast: ['Local Mirror Entry'],
    synopsis: 'Only shown when DhakaFlix BDIX mirror is reachable on your network.',
    posterTheme: { from: '#1c1917', via: '#292524', to: '#0a0a0c', accent: '#f59e0b', motif: 'river' },
    sources: [
      {
        id: 'bdix-only-src',
        serverId: 'bdix-dhakaflix',
        serverName: 'DhakaFlix (BDIX)',
        protocol: 'http-dir',
        streamUrl: 'http://172.16.50.4/movies/metro-express.mp4',
        quality: '1080p',
        reachable: false,
        latencyMs: 999,
      },
    ],
    trendingScore: 70,
    watchCount: 5000,
    addedAt: '2026-12-01',
  },
  {
    id: 'river-of-brass',
    title: 'River of Brass',
    type: 'movie',
    originalLanguage: 'bn',
    availableAudio: ['bn', 'hi'],
    availableSubtitles: ['bn', 'en', 'hi', 'zh'],
    genres: ['Drama', 'Mystery'],
    year: 2024,
    rating: 8.4,
    runtimeMinutes: 118,
    cast: ['Tahmid Rahman', 'Mehnaz Chowdhury', 'Arifur Islam'],
    synopsis:
      'A boatman crossing the Padma discovers a sealed brass dispatch box carrying letters from 1971, pulling two rival river towns back into an unfinished promise.',
    posterUrl: ART_BANGLA_RIVER,
    backdropUrl: ART_BANGLA_RIVER,
    posterTheme: { from: '#241a0d', via: '#4b361a', to: '#0d0b08', accent: '#d97706', motif: 'river' },
    sources: [
      {
        id: 'rob-1',
        serverId: 'akamai-hls',
        serverName: 'Akamai Adaptive CDN',
        protocol: 'hls',
        streamUrl: STREAM_MUX_HLS,
        quality: '1080p',
        reachable: true,
        latencyMs: 46,
      },
      {
        id: 'rob-2',
        serverId: 'open-archive',
        serverName: 'Open Film Mirror',
        protocol: 'mp4',
        streamUrl: STREAM_ELEPHANTS_MP4,
        quality: '720p',
        reachable: true,
        latencyMs: 68,
      },
    ],
    trendingScore: 94,
    watchCount: 39100,
    addedAt: '2026-12-08',
  },
  {
    id: 'orbital-horizon',
    title: 'Orbital Horizon',
    type: 'movie',
    originalLanguage: 'en',
    availableAudio: ['en', 'hi', 'zh'],
    availableSubtitles: ['en', 'hi', 'bn', 'zh'],
    genres: ['Sci-Fi', 'Adventure', 'Thriller'],
    year: 2026,
    rating: 8.8,
    runtimeMinutes: 146,
    cast: ['Clara Vance', 'Devon Brooks', 'Kenji Takahashi'],
    synopsis:
      'Stranded on a volcanic moon orbiting a ringed gas giant, a salvage engineer decodes a repeating distress beacon older than human spaceflight.',
    posterUrl: ART_ENGLISH_SCIFI,
    backdropUrl: ART_ENGLISH_SCIFI,
    posterTheme: { from: '#0b132b', via: '#1c2541', to: '#090a10', accent: '#60a5fa', motif: 'cosmos' },
    sources: [
      {
        id: 'oh-1',
        serverId: 'public-hls',
        serverName: 'Open Cinema HLS',
        protocol: 'hls',
        streamUrl: STREAM_SINTEL_HLS,
        quality: '4K',
        reachable: true,
        latencyMs: 39,
      },
      {
        id: 'oh-2',
        serverId: 'open-archive',
        serverName: 'Open Film Mirror',
        protocol: 'mp4',
        streamUrl: STREAM_TEARS_MP4,
        quality: '1080p',
        reachable: true,
        latencyMs: 58,
      },
    ],
    trendingScore: 97,
    watchCount: 54600,
    addedAt: '2026-12-14',
  },
  {
    id: 'blade-of-mist',
    title: 'Blade of Mist',
    type: 'movie',
    originalLanguage: 'zh',
    availableAudio: ['zh', 'en', 'hi'],
    availableSubtitles: ['zh', 'en', 'hi', 'bn'],
    genres: ['Action', 'Drama', 'Historical'],
    year: 2025,
    rating: 8.5,
    runtimeMinutes: 129,
    cast: ['Lin Wei', 'Zhou Mei', 'Chen Hao'],
    synopsis:
      'Inside a quiet northern bamboo valley, a disgraced swordsmith protects the last ledger of a vanished imperial archive as rival clans close in at sunrise.',
    posterUrl: ART_CHINESE_WUXIA,
    backdropUrl: ART_CHINESE_WUXIA,
    posterTheme: { from: '#121f18', via: '#22362a', to: '#0a0e0c', accent: '#c2410c', motif: 'bamboo' },
    sources: [
      {
        id: 'bom-1',
        serverId: 'akamai-hls',
        serverName: 'Akamai Adaptive CDN',
        protocol: 'hls',
        streamUrl: STREAM_BIPBOP_HLS,
        quality: '1080p',
        reachable: true,
        latencyMs: 49,
      },
      {
        id: 'bom-2',
        serverId: 'open-archive',
        serverName: 'Open Film Mirror',
        protocol: 'mp4',
        streamUrl: STREAM_BUNNY_MP4,
        quality: '720p',
        reachable: true,
        latencyMs: 65,
      },
    ],
    trendingScore: 92,
    watchCount: 31800,
    addedAt: '2026-12-05',
  },
  {
    id: 'desert-meridian',
    title: 'Desert Meridian',
    type: 'series',
    originalLanguage: 'hi',
    availableAudio: ['hi', 'en', 'bn'],
    availableSubtitles: ['hi', 'bn', 'en', 'zh'],
    genres: ['Thriller', 'Drama'],
    year: 2025,
    rating: 8.7,
    runtimeMinutes: 48,
    cast: ['Kabir Malhotra', 'Neha Nair', 'Tariq Al-Mansoor'],
    synopsis:
      'Across Dubai and Mumbai, a forensic marine insurer uncovers a missing cargo route connecting offshore ports, shell syndicates, and a midnight courier.',
    backdropUrl: ART_DESERT_SERIES,
    posterTheme: { from: '#152033', via: '#28324a', to: '#0b0c10', accent: '#f59e0b', motif: 'horizon' },
    sources: [
      {
        id: 'dm-1',
        serverId: 'public-hls',
        serverName: 'Open Cinema HLS',
        protocol: 'hls',
        streamUrl: STREAM_MUX_HLS,
        quality: '1080p',
        reachable: true,
        latencyMs: 41,
      },
    ],
    seasons: [
      {
        seasonNumber: 1,
        title: 'Season 1',
        episodes: [
          {
            id: 'dm-s1e1',
            seasonNumber: 1,
            episodeNumber: 1,
            title: 'Glass Harbor',
            runtimeMinutes: 48,
            synopsis: 'A vanished container manifest pulls Kabir from Mumbai straight to Creekside Port at dusk.',
            sources: [
              { id: 'dm-e1-a', serverId: 'public-hls', serverName: 'Open Cinema HLS', protocol: 'hls', streamUrl: STREAM_SINTEL_HLS, quality: '1080p', reachable: true, latencyMs: 39 },
              { id: 'dm-e1-b', serverId: 'open-archive', serverName: 'Open Film Mirror', protocol: 'mp4', streamUrl: STREAM_TEARS_MP4, quality: '720p', reachable: true, latencyMs: 56 },
            ],
          },
          {
            id: 'dm-s1e2',
            seasonNumber: 1,
            episodeNumber: 2,
            title: 'Low Tide Signal',
            runtimeMinutes: 46,
            synopsis: 'Satellite pings expose a shadow transponder crossing international waters after midnight.',
            sources: [
              { id: 'dm-e2-a', serverId: 'akamai-hls', serverName: 'Akamai Adaptive CDN', protocol: 'hls', streamUrl: STREAM_MUX_HLS, quality: '1080p', reachable: true, latencyMs: 45 },
            ],
          },
          {
            id: 'dm-s1e3',
            seasonNumber: 1,
            episodeNumber: 3,
            title: 'North Pier',
            runtimeMinutes: 51,
            synopsis: 'Neha confronts a port broker whose alibi unravels inside an empty hangar.',
            sources: [
              { id: 'dm-e3-a', serverId: 'open-archive', serverName: 'Open Film Mirror', protocol: 'mp4', streamUrl: STREAM_FOR_BLAZES, quality: '1080p', reachable: true, latencyMs: 52 },
            ],
          },
        ],
      },
      {
        seasonNumber: 2,
        title: 'Season 2',
        episodes: [
          {
            id: 'dm-s2e1',
            seasonNumber: 2,
            episodeNumber: 1,
            title: 'Dust Line',
            runtimeMinutes: 49,
            synopsis: 'Six months later, a second vessel surfaces with the exact same registration markings.',
            sources: [
              { id: 'dm-e4-a', serverId: 'public-hls', serverName: 'Open Cinema HLS', protocol: 'hls', streamUrl: STREAM_BIPBOP_HLS, quality: '1080p', reachable: true, latencyMs: 42 },
            ],
          },
        ],
      },
    ],
    trendingScore: 96,
    watchCount: 44100,
    addedAt: '2026-12-13',
  },
  {
    id: 'dhaka-night-line',
    title: 'Dhaka Night Line',
    type: 'series',
    originalLanguage: 'bn',
    availableAudio: ['bn', 'en'],
    availableSubtitles: ['bn', 'en', 'hi', 'zh'],
    genres: ['Crime', 'Mystery', 'Drama'],
    year: 2025,
    rating: 8.5,
    runtimeMinutes: 42,
    cast: ['Zarin Tasnim', 'Farhan Hossain', 'Rafiq Ahmed'],
    synopsis:
      'Every late-night commuter rail carries one unscheduled stop. A junior reporter boards after midnight to trace a pattern of missing journalists.',
    posterTheme: { from: '#191322', via: '#2d1c3d', to: '#0a0a0c', accent: '#e50914', motif: 'pulse' },
    sources: [
      { id: 'dnl-1', serverId: 'public-hls', serverName: 'Open Cinema HLS', protocol: 'hls', streamUrl: STREAM_SINTEL_HLS, quality: '1080p', reachable: true, latencyMs: 43 },
    ],
    seasons: [
      {
        seasonNumber: 1,
        title: 'Season 1',
        episodes: [
          {
            id: 'dnl-s1e1',
            seasonNumber: 1,
            episodeNumber: 1,
            title: 'Platform Four',
            runtimeMinutes: 41,
            synopsis: 'An unsigned cassette arrives at the newsroom moments before the final bell.',
            sources: [
              { id: 'dnl-e1-a', serverId: 'public-hls', serverName: 'Open Cinema HLS', protocol: 'hls', streamUrl: STREAM_MUX_HLS, quality: '1080p', reachable: true, latencyMs: 43 },
            ],
          },
          {
            id: 'dnl-s1e2',
            seasonNumber: 1,
            episodeNumber: 2,
            title: 'Red Lantern Crossing',
            runtimeMinutes: 44,
            synopsis: 'CCTV archives from the river bridge reveal an unexpected witness.',
            sources: [
              { id: 'dnl-e2-a', serverId: 'open-archive', serverName: 'Open Film Mirror', protocol: 'mp4', streamUrl: STREAM_ELEPHANTS_MP4, quality: '720p', reachable: true, latencyMs: 62 },
            ],
          },
        ],
      },
    ],
    trendingScore: 93,
    watchCount: 36800,
    addedAt: '2026-12-12',
  },
  {
    id: 'glass-circuit',
    title: 'Glass Circuit',
    type: 'series',
    originalLanguage: 'en',
    availableAudio: ['en', 'hi', 'zh'],
    availableSubtitles: ['en', 'hi', 'bn', 'zh'],
    genres: ['Sci-Fi', 'Thriller'],
    year: 2024,
    rating: 8.3,
    runtimeMinutes: 50,
    cast: ['Elena Rostova', 'Marcus Thorne', 'Sora Kim'],
    synopsis:
      'An independent security researcher uncovers a dormant transit mesh silently rerouting autonomous freight across coastal megacities.',
    posterTheme: { from: '#0f172a', via: '#1e293b', to: '#09090b', accent: '#38bdf8', motif: 'cosmos' },
    sources: [
      { id: 'gc-1', serverId: 'akamai-hls', serverName: 'Akamai Adaptive CDN', protocol: 'hls', streamUrl: STREAM_BIPBOP_HLS, quality: '1080p', reachable: true, latencyMs: 47 },
    ],
    seasons: [
      {
        seasonNumber: 1,
        title: 'Season 1',
        episodes: [
          {
            id: 'gc-s1e1',
            seasonNumber: 1,
            episodeNumber: 1,
            title: 'Zero Hop',
            runtimeMinutes: 50,
            synopsis: 'A ghost packet bounces between three harbors with impossible timestamps.',
            sources: [
              { id: 'gc-e1-a', serverId: 'akamai-hls', serverName: 'Akamai Adaptive CDN', protocol: 'hls', streamUrl: STREAM_BIPBOP_HLS, quality: '1080p', reachable: true, latencyMs: 47 },
            ],
          },
          {
            id: 'gc-s1e2',
            seasonNumber: 1,
            episodeNumber: 2,
            title: 'Cold Relay',
            runtimeMinutes: 48,
            synopsis: 'Elena traces the dormant firmware key to an abandoned sea tower.',
            sources: [
              { id: 'gc-e2-a', serverId: 'open-archive', serverName: 'Open Film Mirror', protocol: 'mp4', streamUrl: STREAM_TEARS_MP4, quality: '1080p', reachable: true, latencyMs: 55 },
            ],
          },
        ],
      },
    ],
    trendingScore: 89,
    watchCount: 28400,
    addedAt: '2026-11-29',
  },
  {
    id: 'harbor-of-jade',
    title: 'Harbor of Jade',
    type: 'series',
    originalLanguage: 'zh',
    availableAudio: ['zh', 'en'],
    availableSubtitles: ['zh', 'en', 'hi', 'bn'],
    genres: ['Mystery', 'Historical', 'Drama'],
    year: 2025,
    rating: 8.6,
    runtimeMinutes: 45,
    cast: ['Wang Jun', 'Su Ling', 'Zhang Yu'],
    synopsis:
      'In a misty southern port, a tea appraiser and a maritime clerk decode smuggled shipping ledgers written in disappearing ink.',
    posterTheme: { from: '#16211e', via: '#233b35', to: '#0a0d0c', accent: '#10b981', motif: 'bamboo' },
    sources: [
      { id: 'hoj-1', serverId: 'public-hls', serverName: 'Open Cinema HLS', protocol: 'hls', streamUrl: STREAM_MUX_HLS, quality: '1080p', reachable: true, latencyMs: 40 },
    ],
    seasons: [
      {
        seasonNumber: 1,
        title: 'Season 1',
        episodes: [
          {
            id: 'hoj-s1e1',
            seasonNumber: 1,
            episodeNumber: 1,
            title: 'Salt and Porcelain',
            runtimeMinutes: 45,
            synopsis: 'A damaged crate reveals a cipher hidden under a century-old kiln mark.',
            sources: [
              { id: 'hoj-e1-a', serverId: 'public-hls', serverName: 'Open Cinema HLS', protocol: 'hls', streamUrl: STREAM_SINTEL_HLS, quality: '1080p', reachable: true, latencyMs: 40 },
            ],
          },
          {
            id: 'hoj-s1e2',
            seasonNumber: 1,
            episodeNumber: 2,
            title: 'The Second Lantern',
            runtimeMinutes: 44,
            synopsis: 'Lantern signals along the inner dock guide a midnight auction.',
            sources: [
              { id: 'hoj-e2-a', serverId: 'open-archive', serverName: 'Open Film Mirror', protocol: 'mp4', streamUrl: STREAM_BUNNY_MP4, quality: '720p', reachable: true, latencyMs: 63 },
            ],
          },
        ],
      },
    ],
    trendingScore: 91,
    watchCount: 30200,
    addedAt: '2026-12-03',
  },
  {
    id: 'jaipur-echo',
    title: 'Jaipur Echo',
    type: 'movie',
    originalLanguage: 'hi',
    availableAudio: ['hi', 'en'],
    availableSubtitles: ['hi', 'en', 'bn', 'zh'],
    genres: ['Drama', 'Mystery'],
    year: 2024,
    rating: 8.1,
    runtimeMinutes: 122,
    cast: ['Siddharth Rao', 'Meera Joshi', 'Aarav Patel'],
    synopsis:
      'While restoring an acoustic courtyard in the old city, a sound archivist uncovers a 1962 recording that reshapes a family legacy.',
    posterTheme: { from: '#2d1414', via: '#4c1d1d', to: '#0c0808', accent: '#f97316', motif: 'horizon' },
    sources: [
      { id: 'je-1', serverId: 'open-archive', serverName: 'Open Film Mirror', protocol: 'mp4', streamUrl: STREAM_FOR_BLAZES, quality: '1080p', reachable: true, latencyMs: 51 },
    ],
    trendingScore: 86,
    watchCount: 25900,
    addedAt: '2026-11-22',
  },
  {
    id: 'sundarbans-watch',
    title: 'Sundarbans Watch',
    type: 'movie',
    originalLanguage: 'bn',
    availableAudio: ['bn', 'hi', 'en'],
    availableSubtitles: ['bn', 'en', 'hi', 'zh'],
    genres: ['Adventure', 'Thriller'],
    year: 2026,
    rating: 8.3,
    runtimeMinutes: 112,
    cast: ['Shakil Ahmed', 'Nusrat Karim', 'Imran Malik'],
    synopsis:
      'Two wildlife rangers race incoming cyclone tides to guide a stranded research vessel through narrow mangrove channels.',
    posterTheme: { from: '#0f2018', via: '#1b3828', to: '#080d0a', accent: '#22c55e', motif: 'river' },
    sources: [
      { id: 'sw-1', serverId: 'akamai-hls', serverName: 'Akamai Adaptive CDN', protocol: 'hls', streamUrl: STREAM_MUX_HLS, quality: '1080p', reachable: true, latencyMs: 44 },
    ],
    trendingScore: 90,
    watchCount: 27300,
    addedAt: '2026-12-09',
  },
  {
    id: 'sintel-open',
    title: 'Sintel',
    type: 'movie',
    originalLanguage: 'en',
    availableAudio: ['en'],
    availableSubtitles: ['en', 'hi', 'bn', 'zh'],
    genres: ['Adventure', 'Fantasy', 'Action'],
    year: 2010,
    rating: 8.1,
    runtimeMinutes: 15,
    cast: ['Halina Reijn', 'Thom Hoffman'],
    synopsis:
      'A lonely young woman travels across harsh deserts and frozen peaks in search of her lost dragon companion. (Open-license Blender Foundation film.)',
    posterTheme: { from: '#2b120e', via: '#4e2018', to: '#0a0808', accent: '#ef4444', motif: 'noir' },
    sources: [
      { id: 'sin-1', serverId: 'akamai-hls', serverName: 'Akamai Adaptive CDN', protocol: 'hls', streamUrl: STREAM_SINTEL_HLS, quality: '1080p', reachable: true, latencyMs: 42 },
    ],
    trendingScore: 84,
    watchCount: 41200,
    addedAt: '2026-11-15',
  },
  {
    id: 'sintel-open-dup',
    title: 'Sintel (4K)',
    type: 'movie',
    originalLanguage: 'en',
    availableAudio: ['en'],
    availableSubtitles: ['en', 'hi', 'bn', 'zh'],
    genres: ['Adventure', 'Fantasy'],
    year: 2010,
    rating: 8.1,
    runtimeMinutes: 15,
    cast: ['Halina Reijn', 'Thom Hoffman'],
    synopsis: 'Mirror copy of Sintel.',
    posterTheme: { from: '#2b120e', via: '#4e2018', to: '#0a0808', accent: '#ef4444', motif: 'noir' },
    sources: [
      { id: 'sin-2', serverId: 'open-archive', serverName: 'Open Film Mirror', protocol: 'mp4', streamUrl: STREAM_BUNNY_MP4, quality: '720p', reachable: true, latencyMs: 69 },
    ],
    trendingScore: 80,
    watchCount: 9000,
    addedAt: '2026-11-16',
  },
  {
    id: 'shanghai-echoes',
    title: 'Shanghai Echoes',
    type: 'movie',
    originalLanguage: 'zh',
    availableAudio: ['zh', 'en'],
    availableSubtitles: ['zh', 'en', 'hi', 'bn'],
    genres: ['Drama', 'Crime'],
    year: 2024,
    rating: 8.0,
    runtimeMinutes: 116,
    cast: ['Gao Fei', 'Qian Yi', 'Wu Liang'],
    synopsis:
      'A nocturnal jazz pianist living above a riverside repair shop becomes the unlikely witness to an art heist along the Bund.',
    posterTheme: { from: '#1e1629', via: '#302242', to: '#0b0a0f', accent: '#a855f7', motif: 'pulse' },
    sources: [
      { id: 'se-1', serverId: 'open-archive', serverName: 'Open Film Mirror', protocol: 'mp4', streamUrl: STREAM_TEARS_MP4, quality: '1080p', reachable: true, latencyMs: 53 },
    ],
    trendingScore: 83,
    watchCount: 22100,
    addedAt: '2026-11-18',
  },
];

// 50 Most Popular Bangladeshi Live TV channels shown first on the Live TV front page.
// Streams default to legally accessible public HLS feeds until you import your authorized M3U playlist in Settings.
const BD_50_CHANNELS: Array<{ name: string; category: string; accent: string }> = [
  { name: 'Somoy TV', category: 'News', accent: '#b91c1c' },
  { name: 'Jamuna TV', category: 'News', accent: '#0369a1' },
  { name: 'Independent TV', category: 'News', accent: '#dc2626' },
  { name: 'Ekattor TV', category: 'News', accent: '#1d4ed8' },
  { name: 'Channel 24', category: 'News', accent: '#be123c' },
  { name: 'DBC News', category: 'News', accent: '#0f766e' },
  { name: 'News24 BD', category: 'News', accent: '#c2410c' },
  { name: 'NTV Bangladesh', category: 'Entertainment', accent: '#0284c7' },
  { name: 'Rtv', category: 'Entertainment', accent: '#ca8a04' },
  { name: 'ATN Bangla', category: 'Entertainment', accent: '#15803d' },
  { name: 'ATN News', category: 'News', accent: '#166534' },
  { name: 'Channel i', category: 'Entertainment', accent: '#e11d48' },
  { name: 'Banglavision', category: 'Entertainment', accent: '#2563eb' },
  { name: 'Boishakhi TV', category: 'Entertainment', accent: '#d97706' },
  { name: 'Maasranga TV', category: 'Entertainment', accent: '#0891b2' },
  { name: 'Ekushey TV', category: 'Entertainment', accent: '#7c3aed' },
  { name: 'Desh TV', category: 'News', accent: '#059669' },
  { name: 'Mohona TV', category: 'Entertainment', accent: '#ea580c' },
  { name: 'BTV National', category: 'General', accent: '#16a34a' },
  { name: 'BTV World', category: 'General', accent: '#0d9488' },
  { name: 'BTV Chittagong', category: 'Regional', accent: '#0f766e' },
  { name: 'Sangsad TV', category: 'General', accent: '#334155' },
  { name: 'T Sports', category: 'Sports', accent: '#dc2626' },
  { name: 'Gazi TV (GTV)', category: 'Sports', accent: '#2563eb' },
  { name: 'Nagorik TV', category: 'Entertainment', accent: '#9333ea' },
  { name: 'Deepto TV', category: 'Entertainment', accent: '#c026d3' },
  { name: 'Duronto TV', category: 'Kids', accent: '#f59e0b' },
  { name: 'Nexus TV', category: 'Entertainment', accent: '#4f46e5' },
  { name: 'Ekhon TV', category: 'News', accent: '#e50914' },
  { name: 'Green TV', category: 'Entertainment', accent: '#16a34a' },
  { name: 'Global TV BD', category: 'Entertainment', accent: '#0284c7' },
  { name: 'Bangla TV', category: 'Entertainment', accent: '#b45309' },
  { name: 'Bijoy TV', category: 'Entertainment', accent: '#be185d' },
  { name: 'Asian TV', category: 'Entertainment', accent: '#0891b2' },
  { name: 'SATV', category: 'Entertainment', accent: '#475569' },
  { name: 'My TV', category: 'Entertainment', accent: '#db2777' },
  { name: 'Ananda TV', category: 'Entertainment', accent: '#d97706' },
  { name: 'Channel 9 BD', category: 'Sports', accent: '#1d4ed8' },
  { name: 'Channel S BD', category: 'News', accent: '#991b1b' },
  { name: 'GTV Sports Plus', category: 'Sports', accent: '#0369a1' },
  { name: 'Gaan Bangla', category: 'Music', accent: '#e11d48' },
  { name: 'Sangeet Bangla', category: 'Music', accent: '#a21caf' },
  { name: 'Islamic TV BD', category: 'Islamic', accent: '#15803d' },
  { name: 'Peace TV Bangla', category: 'Islamic', accent: '#047857' },
  { name: 'Madani Bangla', category: 'Islamic', accent: '#065f46' },
  { name: 'Qtv Bangla', category: 'Islamic', accent: '#0f766e' },
  { name: 'Sonar Bangla TV', category: 'Regional', accent: '#b45309' },
  { name: 'Sylhet TV', category: 'Regional', accent: '#4d7c0f' },
  { name: 'Ctg TV', category: 'Regional', accent: '#0369a1' },
  { name: 'Padma TV', category: 'Regional', accent: '#7c2d12' },
];

const DEMO_HLS_ROTATION = [STREAM_MUX_HLS, STREAM_BIPBOP_HLS, STREAM_SINTEL_HLS];

function makeLogoText(name: string): string {
  const clean = name.replace(/[()]/g, '').trim().split(/\s+/);
  if (clean.length >= 2) return `${clean[0][0]}${clean[1][0]}`.toUpperCase();
  return clean[0].slice(0, 2).toUpperCase();
}

export const DEFAULT_LIVE_CHANNELS: LiveChannel[] = [
  ...BD_50_CHANNELS.map((ch, idx) => ({
    id: `bd-${idx + 1}`,
    name: ch.name,
    category: ch.category,
    language: 'bn' as LanguageCode,
    logoText: makeLogoText(ch.name),
    accent: ch.accent,
    streamUrl: DEMO_HLS_ROTATION[idx % DEMO_HLS_ROTATION.length],
    serverId: 'sample-m3u',
    isBangladeshFeatured: true,
    isAuthorizedDemo: true,
  })),
  // Extra international channels — kept out of the Live TV front page and browsable under "More Channels"
  {
    id: 'intl-hi-cinema',
    name: 'Hindi Cinema Live',
    category: 'Movies',
    language: 'hi',
    logoText: 'HC',
    accent: '#e50914',
    streamUrl: STREAM_MUX_HLS,
    serverId: 'sample-m3u',
    isBangladeshFeatured: false,
    isAuthorizedDemo: true,
  },
  {
    id: 'intl-hi-music',
    name: 'South Asia Music',
    category: 'Music',
    language: 'hi',
    logoText: 'SM',
    accent: '#ec4899',
    streamUrl: STREAM_SINTEL_HLS,
    serverId: 'sample-m3u',
    isBangladeshFeatured: false,
    isAuthorizedDemo: true,
  },
  {
    id: 'intl-en-docs',
    name: 'Open Documentary',
    category: 'Documentary',
    language: 'en',
    logoText: 'OD',
    accent: '#3b82f6',
    streamUrl: STREAM_SINTEL_HLS,
    serverId: 'sample-m3u',
    isBangladeshFeatured: false,
    isAuthorizedDemo: true,
  },
  {
    id: 'intl-en-sports',
    name: 'Global Sports Feed',
    category: 'Sports',
    language: 'en',
    logoText: 'GS',
    accent: '#ef4444',
    streamUrl: STREAM_BIPBOP_HLS,
    serverId: 'sample-m3u',
    isBangladeshFeatured: false,
    isAuthorizedDemo: true,
  },
  {
    id: 'intl-zh-arts',
    name: 'Mandarin Arts TV',
    category: 'Culture',
    language: 'zh',
    logoText: 'MA',
    accent: '#f59e0b',
    streamUrl: STREAM_MUX_HLS,
    serverId: 'sample-m3u',
    isBangladeshFeatured: false,
    isAuthorizedDemo: true,
  },
  {
    id: 'intl-zh-news',
    name: 'Global Mandarin News',
    category: 'News',
    language: 'zh',
    logoText: 'MN',
    accent: '#0891b2',
    streamUrl: STREAM_BIPBOP_HLS,
    serverId: 'sample-m3u',
    isBangladeshFeatured: false,
    isAuthorizedDemo: true,
  },
];

export const INITIAL_WATCH_PROGRESS: Record<string, WatchProgress> = {
  'midnight-monsoon': {
    mediaId: 'midnight-monsoon',
    positionSeconds: 420,
    durationSeconds: 888,
    updatedAt: Date.now() - 3600_000 * 4,
  },
  'desert-meridian': {
    mediaId: 'desert-meridian',
    episodeId: 'dm-s1e1',
    seasonNumber: 1,
    episodeNumber: 1,
    episodeTitle: 'Glass Harbor',
    positionSeconds: 310,
    durationSeconds: 888,
    updatedAt: Date.now() - 3600_000 * 9,
  },
  'river-of-brass': {
    mediaId: 'river-of-brass',
    positionSeconds: 185,
    durationSeconds: 634,
    updatedAt: Date.now() - 3600_000 * 18,
  },
};

export const INITIAL_MY_LIST: string[] = ['midnight-monsoon', 'orbital-horizon', 'blade-of-mist'];

export function normalizeMediaTitle(raw: string): string {
  return raw
    .toLowerCase()
    .replace(/\b(19|20)\d{2}\b/g, '')
    .replace(/\b(1080p|720p|4k|uhd|hdr|bluray|web-dl|hdrip|remux)\b/g, '')
    .replace(/[^a-z0-9\u0900-\u09FF\u4E00-\u9FFF]+/g, ' ')
    .trim();
}

export function mergeDuplicateCatalog(items: MediaItem[], servers: ServerConfig[]): MediaItem[] {
  const serverMap = new Map(servers.map((s) => [s.id, s]));
  const grouped = new Map<string, MediaItem[]>();

  for (const item of items) {
    const norm = normalizeMediaTitle(item.title);
    const key = `${item.type}:${norm}`;
    const existing = grouped.get(key);
    if (existing) existing.push({ ...item, normalizedTitle: norm });
    else grouped.set(key, [{ ...item, normalizedTitle: norm }]);
  }

  const merged: MediaItem[] = [];
  for (const group of grouped.values()) {
    const primary = group.find((g) => Boolean(g.posterUrl || g.backdropUrl)) ?? group[0];
    const sourceMap = new Map<string, MediaItem['sources'][number]>();
    for (const entry of group) {
      for (const src of entry.sources) {
        const srv = serverMap.get(src.serverId);
        // Strictly reachable ONLY when the configured server is enabled and verified available
        const reachable = srv
          ? srv.enabled && srv.status === 'available'
          : src.reachable;
        const latencyMs = srv?.latencyMs ?? src.latencyMs;
        sourceMap.set(`${src.serverId}:${src.streamUrl}`, { ...src, reachable, latencyMs });
      }
    }
    const sortedSources = Array.from(sourceMap.values()).sort((a, b) => {
      if (a.reachable !== b.reachable) return a.reachable ? -1 : 1;
      return a.latencyMs - b.latencyMs;
    });
    const playable = sortedSources.some((s) => s.reachable);
    merged.push({
      ...primary,
      sources: sortedSources,
      playable,
      availableAudio: Array.from(new Set(group.flatMap((g) => g.availableAudio))),
      availableSubtitles: Array.from(new Set(group.flatMap((g) => g.availableSubtitles))),
    });
  }
  return merged;
}

export function sortByLanguagePriority(items: MediaItem[], order: LanguageCode[]): MediaItem[] {
  const rank = (lang: LanguageCode) => {
    const idx = order.indexOf(lang);
    return idx === -1 ? 99 : idx;
  };
  return [...items].sort((a, b) => {
    const langDiff = rank(a.originalLanguage) - rank(b.originalLanguage);
    if (langDiff !== 0) return langDiff;
    return b.trendingScore - a.trendingScore;
  });
}

export function formatRuntime(minutes: number): string {
  if (minutes < 60) return `${minutes}m`;
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return m > 0 ? `${h}h ${m}m` : `${h}h`;
}

export function formatSeconds(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds < 0) return '0:00';
  const total = Math.floor(seconds);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  if (h > 0) return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  return `${m}:${String(s).padStart(2, '0')}`;
}

export function createSubtitleVtt(title: string, lang: LanguageCode, syncOffsetMs: number): string {
  const linesByLang: Record<LanguageCode, string[]> = {
    hi: [
      `${title} — हिंदी उपशीर्षक सक्रिय`,
      'शहर की खामोशी आज कुछ अलग कहानी कह रही है।',
      'हमें सूरज निकलने से पहले यह सिग्नल ढूंढना होगा।',
      'हर कदम पर एक नया राज़ इंतज़ार कर रहा है।',
    ],
    bn: [
      `${title} — বাংলা সাবটাইটেল সক্রিয়`,
      'রাতের নিস্তব্ধতায় নদীর ওপার থেকে ভেসে আসছে সংকেত।',
      'ভোর হওয়ার আগেই আমাদের সত্যিটা খুঁজে বের করতে হবে।',
      'প্রতিটি ছায়ার আড়ালে লুকিয়ে আছে অজানা ইতিহাস।',
    ],
    en: [
      `${title} — English subtitles active`,
      'The city is unusually quiet before the storm breaks.',
      'We have to trace that signal before daybreak.',
      'Every shadow along the harbor tells a different story.',
    ],
    zh: [
      `${title} — 中文字幕已开启`,
      '暴雨来临前，整座城市异常安静。',
      '我们必须在天亮之前找到那个信号。',
      '港口里的每一道影子都隐藏着秘密。',
    ],
  };

  const shift = (sec: number) => Math.max(0, sec + syncOffsetMs / 1000);
  const toStamp = (sec: number) => {
    const ms = Math.round((sec % 1) * 1000);
    const total = Math.floor(sec);
    const h = String(Math.floor(total / 3600)).padStart(2, '0');
    const m = String(Math.floor((total % 3600) / 60)).padStart(2, '0');
    const s = String(total % 60).padStart(2, '0');
    return `${h}:${m}:${s}.${String(ms).padStart(3, '0')}`;
  };

  const lines = linesByLang[lang];
  let vtt = 'WEBVTT\n\n';
  lines.forEach((text, i) => {
    const start = shift(i * 6 + 0.5);
    const end = shift(i * 6 + 5.2);
    vtt += `${toStamp(start)} --> ${toStamp(end)}\n${text}\n\n`;
  });
  return vtt;
}

export const ALL_GENRES = ['Thriller', 'Drama', 'Crime', 'Sci-Fi', 'Action', 'Mystery', 'Adventure', 'Historical', 'Fantasy'];
