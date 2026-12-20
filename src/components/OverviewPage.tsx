import React from 'react';
import { Download, ExternalLink, Gamepad2, Globe, Play, Search, ShieldCheck, Tv } from 'lucide-react';

interface OverviewPageProps {
  playableCount: number;
  reachableServerCount: number;
  totalServerCount: number;
  bdChannelCount: number;
  onLaunchHome: () => void;
  onOpenExport: () => void;
}

export const OverviewPage: React.FC<OverviewPageProps> = ({
  playableCount,
  reachableServerCount,
  totalServerCount,
  bdChannelCount,
  onLaunchHome,
  onOpenExport,
}) => {
  return (
    <section className="mx-auto max-w-[1200px] px-6 pb-20 pt-8 sm:px-10">
      <div className="grid grid-cols-1 items-center gap-8 border-b border-white/10 pb-12 lg:grid-cols-12">
        <div className="lg:col-span-7">
          <p className="font-mono text-xs tabular-nums text-[#e50914]">
            Single International Mode · English Interface
          </p>
          <h1 className="mt-2 font-display text-4xl font-bold tracking-tight text-[#f5f5f7] sm:text-5xl text-balance">
            CinemaHub for Xiaomi TV Box &amp; Android TV
          </h1>
          <p className="mt-4 max-w-xl text-sm leading-relaxed text-[#b4b4be] sm:text-base">
            A fast, YouTube TV-inspired movie, series, and Live TV application. Every configured server is checked automatically on your network so you only see titles that actually play.
          </p>

          <div className="mt-6 flex flex-wrap gap-3">
            <a
              href="https://github.com/sironybd/CinemaHubTV/releases/download/latest/CinemaHub-AndroidTV.apk"
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg bg-[#e50914] px-5 py-3 text-sm font-semibold text-white transition-colors hover:bg-[#c80812]"
            >
              <Download className="h-4 w-4" />
              <span>Download Ready APK</span>
            </a>
            <button
              type="button"
              onClick={onLaunchHome}
              className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg border border-white/20 bg-white/5 px-5 py-3 text-sm font-medium text-[#f5f5f7] transition-colors hover:bg-white/15"
            >
              <Play className="h-4 w-4 fill-current" />
              <span>Open TV Preview</span>
            </button>
            <a
              href="/api/export-android-project"
              download="CinemaHub-AndroidTV-Project.zip"
              className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg border border-white/15 px-4 py-3 text-sm font-medium text-[#b4b4be] hover:text-white"
            >
              <ExternalLink className="h-4 w-4" />
              <span>Source ZIP</span>
            </a>
            <button
              type="button"
              onClick={onOpenExport}
              className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg border border-white/15 px-4 py-3 text-sm font-medium text-[#b4b4be] hover:text-white"
            >
              <span>Build Guide</span>
            </button>
          </div>
        </div>

        {/* Live App Preview Snapshot Card */}
        <div className="rounded-xl border border-white/10 bg-[#141418] p-4 lg:col-span-5">
          <div className="grid min-h-[220px] grid-cols-[44px_1fr] gap-3 rounded-lg bg-[#0a0a0c] p-3">
            <div className="flex flex-col items-center gap-2.5 rounded-md bg-[#141418] py-3">
              <span className="h-1.5 w-6 rounded bg-[#e50914]" />
              <span className="h-1.5 w-5 rounded bg-white/20" />
              <span className="h-1.5 w-5 rounded bg-white/20" />
              <span className="h-1.5 w-5 rounded bg-white/20" />
              <span className="h-1.5 w-5 rounded bg-white/20" />
            </div>
            <div className="space-y-2.5">
              <div className="flex gap-1.5 text-[10px]">
                <span className="rounded bg-[#f5f5f7] px-2 py-0.5 font-semibold text-[#0a0a0c]">All</span>
                <span className="rounded bg-[#1a1a20] px-2 py-0.5 text-[#b4b4be]">Hindi</span>
                <span className="rounded bg-[#1a1a20] px-2 py-0.5 text-[#b4b4be]">Bangla</span>
                <span className="rounded bg-[#1a1a20] px-2 py-0.5 text-[#b4b4be]">English</span>
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div className="flex aspect-video flex-col justify-end rounded-md border-2 border-white bg-gradient-to-br from-[#4b1d1d] to-[#121216] p-2">
                  <span className="text-[11px] font-semibold">Midnight Monsoon</span>
                  <span className="font-mono text-[9px] text-[#b4b4be]">Hindi · 2025</span>
                </div>
                <div className="flex aspect-video flex-col justify-end rounded-md border border-white/10 bg-gradient-to-br from-[#2a2314] to-[#121216] p-2">
                  <span className="text-[11px] font-semibold">River of Brass</span>
                  <span className="font-mono text-[9px] text-[#b4b4be]">Bangla · 2024</span>
                </div>
                <div className="flex aspect-video flex-col justify-end rounded-md border border-white/10 bg-gradient-to-br from-[#132040] to-[#121216] p-2">
                  <span className="text-[11px] font-semibold">Orbital Horizon</span>
                  <span className="font-mono text-[9px] text-[#b4b4be]">English · 2026</span>
                </div>
                <div className="flex aspect-video flex-col justify-end rounded-md border border-white/10 bg-gradient-to-br from-[#142820] to-[#121216] p-2">
                  <span className="text-[11px] font-semibold">{bdChannelCount} BD Live TV</span>
                  <span className="font-mono text-[9px] text-[#b4b4be]">Somoy · Jamuna</span>
                </div>
              </div>
            </div>
          </div>
          <div className="mt-3 grid grid-cols-3 divide-x divide-white/10 text-center">
            <div>
              <p className="font-mono text-lg font-semibold tabular-nums text-[#f5f5f7]">{playableCount}</p>
              <p className="text-[11px] text-[#b4b4be]">Playable Now</p>
            </div>
            <div>
              <p className="font-mono text-lg font-semibold tabular-nums text-[#f5f5f7]">
                {reachableServerCount}/{totalServerCount}
              </p>
              <p className="text-[11px] text-[#b4b4be]">Active Servers</p>
            </div>
            <div>
              <p className="font-mono text-lg font-semibold tabular-nums text-[#f5f5f7]">{bdChannelCount}</p>
              <p className="text-[11px] text-[#b4b4be]">BD Live TV</p>
            </div>
          </div>
        </div>
      </div>

      {/* Feature Matrix */}
      <div className="mt-10 grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3">
        {[
          {
            icon: Globe,
            title: 'Auto-Checked Unified Mode',
            desc: 'All servers (Open HLS, DhakaFlix, FTPBD, Circle FTP, RoarZone, ICC FTP, Jellyfin, Emby) are tested automatically. Only playable titles appear.',
          },
          {
            icon: Tv,
            title: '50 Bangladeshi Live TV First',
            desc: 'Popular BD news, entertainment, sports, kids, and music channels lead the Live TV front page. Global channels live under More Channels.',
          },
          {
            icon: Search,
            title: 'YouTube TV Search',
            desc: 'On-screen D-pad keyboard grid, Google Assistant voice search support, and instant results across movies, series, and live channels.',
          },
          {
            icon: Gamepad2,
            title: 'Xiaomi TV Box Remote Safe',
            desc: 'Full D-pad, OK, and Back support. Home, Netflix, Prime Video, YouTube, Apps, and Volume buttons remain untouched by CinemaHub.',
          },
          {
            icon: ShieldCheck,
            title: 'Authorized Sources & Failover',
            desc: 'Duplicate titles merge cleanly across servers and automatically pick the fastest reachable mirror with error recovery.',
          },
          {
            icon: Download,
            title: 'GitHub Pages & APK Pipeline',
            desc: 'Ships with standalone docs/index.html static page plus GitHub Actions workflows for Pages hosting and automatic APK release builds.',
          },
        ].map((f) => {
          const Icon = f.icon;
          return (
            <div key={f.title} className="rounded-xl border border-white/10 bg-[#141418] p-5">
              <Icon className="h-5 w-5 text-[#e50914]" />
              <h2 className="mt-3 font-display text-base font-semibold text-[#f5f5f7]">{f.title}</h2>
              <p className="mt-1.5 text-xs leading-relaxed text-[#b4b4be]">{f.desc}</p>
            </div>
          );
        })}
      </div>
    </section>
  );
};
