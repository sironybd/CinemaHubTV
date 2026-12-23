import zlib from 'node:zlib';
import { Readable } from 'node:stream';
import readline from 'node:readline';
import { validateOutboundUrl, sanitizeHttpUrl } from './urlSafety.ts';

export interface ParsedIptvChannel {
  name: string;
  category: string;
  logoUrl?: string;
  tvgId?: string;
  tvgName?: string;
  language?: string;
  country?: string;
  streamUrl: string;
  httpReferrer?: string;
  userAgent?: string;
}

export interface ParsedM3uResult {
  channels: ParsedIptvChannel[];
  epgUrls: string[];
  totalParsed: number;
}

export interface EpgProgramEntry {
  title: string;
  desc?: string;
  startMs: number;
  stopMs: number;
}

export interface ParsedEpgResult {
  epgUrl: string;
  programsByKey: Record<string, EpgProgramEntry[]>;
  channelCount: number;
  programCount: number;
  fetchedAt: number;
}

export interface ProbeItemResult {
  url: string;
  status: 'working' | 'offline' | 'restricted';
  httpStatus?: number;
  latencyMs: number | null;
  contentType?: string;
  reason?: string;
}

const MAX_REDIRECTS = 4;
const MAX_M3U_BYTES = 5 * 1024 * 1024; // 5 MB
const MAX_CHANNELS = 3000;
const MAX_EPG_DOWNLOAD_BYTES = 45 * 1024 * 1024; // 45 MB cap for raw XMLTV
const DEFAULT_UA = 'CinemaHub-IPTV/3.0';

/**
 * Safely fetches an external HTTP(S) URL while validating the initial target
 * and every redirect hop against private/loopback/metadata IP ranges.
 */
export async function fetchWithSafeRedirects(
  rawUrl: string,
  options: {
    method?: 'GET' | 'HEAD';
    headers?: Record<string, string>;
    timeoutMs?: number;
  } = {}
): Promise<{ response: Response; finalUrl: string } | { error: string; code: 'restricted_network' | 'invalid_url' | 'fetch_failed' }> {
  let currentUrl = rawUrl;
  const method = options.method ?? 'GET';
  const timeoutMs = options.timeoutMs ?? 6000;

  for (let hop = 0; hop <= MAX_REDIRECTS; hop++) {
    const check = await validateOutboundUrl(currentUrl);
    if (!check.ok || !check.url) {
      return {
        error: check.reason ?? 'Invalid or restricted URL.',
        code: check.code === 'restricted_network' ? 'restricted_network' : 'invalid_url',
      };
    }

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    let response: Response;
    try {
      response = await fetch(check.url.toString(), {
        method,
        redirect: 'manual',
        signal: controller.signal,
        headers: {
          'User-Agent': DEFAULT_UA,
          ...(options.headers ?? {}),
        },
      });
    } catch (err) {
      clearTimeout(timer);
      const isAbort = err instanceof Error && err.name === 'AbortError';
      return {
        error: isAbort ? 'Request timed out.' : 'Unable to reach remote host.',
        code: 'fetch_failed',
      };
    }
    clearTimeout(timer);

    if (response.status >= 300 && response.status < 400) {
      const location = response.headers.get('location');
      // Cancel unread redirect body promptly
      await response.body?.cancel().catch(() => {});
      if (!location) {
        return { error: `Redirect (HTTP ${response.status}) missing location header.`, code: 'fetch_failed' };
      }
      try {
        currentUrl = new URL(location, check.url).toString();
      } catch {
        return { error: 'Invalid redirect target URL.', code: 'invalid_url' };
      }
      continue;
    }

    return { response, finalUrl: check.url.toString() };
  }

  return { error: 'Too many redirects.', code: 'fetch_failed' };
}

function readAttr(line: string, name: string): string | undefined {
  const rx = new RegExp(`${name}="([^"]*)"`, 'i');
  const m = line.match(rx);
  return m?.[1]?.trim() || undefined;
}

export function parseM3uPlaylist(raw: string): ParsedM3uResult {
  const epgUrls = new Set<string>();
  const channels: ParsedIptvChannel[] = [];
  const lines = raw.split(/\r?\n/);

  let pendingName = '';
  let pendingGroup = 'General';
  let pendingLogo: string | undefined;
  let pendingTvgId: string | undefined;
  let pendingTvgName: string | undefined;
  let pendingLang: string | undefined;
  let pendingCountry: string | undefined;
  let pendingRef: string | undefined;
  let pendingUa: string | undefined;

  const resetPending = () => {
    pendingName = '';
    pendingGroup = 'General';
    pendingLogo = undefined;
    pendingTvgId = undefined;
    pendingTvgName = undefined;
    pendingLang = undefined;
    pendingCountry = undefined;
    pendingRef = undefined;
    pendingUa = undefined;
  };

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line) continue;

    if (line.startsWith('#EXTM3U')) {
      for (const attr of ['url-tvg', 'x-tvg-url', 'tvg-url']) {
        const val = readAttr(line, attr);
        if (val) {
          for (const part of val.split(',')) {
            const safe = sanitizeHttpUrl(part.trim());
            if (safe) epgUrls.add(safe);
          }
        }
      }
      continue;
    }

    if (line.startsWith('#EXTINF:')) {
      pendingGroup = readAttr(line, 'group-title') || 'General';
      pendingLogo = sanitizeHttpUrl(readAttr(line, 'tvg-logo'));
      pendingTvgId = readAttr(line, 'tvg-id') || readAttr(line, 'channel-id');
      pendingTvgName = readAttr(line, 'tvg-name');
      pendingLang = readAttr(line, 'tvg-language');
      pendingCountry = readAttr(line, 'tvg-country');
      const commaIdx = line.lastIndexOf(',');
      pendingName = commaIdx >= 0 ? line.slice(commaIdx + 1).trim() : '';
      continue;
    }

    if (line.startsWith('#EXTVLCOPT:')) {
      const opt = line.slice('#EXTVLCOPT:'.length).trim();
      const lower = opt.toLowerCase();
      if (lower.startsWith('http-referrer=')) {
        pendingRef = sanitizeHttpUrl(opt.slice('http-referrer='.length));
      } else if (lower.startsWith('http-user-agent=')) {
        pendingUa = opt.slice('http-user-agent='.length).trim().slice(0, 180) || undefined;
      }
      continue;
    }

    if (line.startsWith('#')) {
      continue;
    }

    const validUrl = sanitizeHttpUrl(line);
    if (validUrl && channels.length < MAX_CHANNELS) {
      const name = (pendingName || pendingTvgName || `Channel ${channels.length + 1}`).slice(0, 96);
      channels.push({
        name,
        category: pendingGroup.slice(0, 48) || 'General',
        logoUrl: pendingLogo,
        tvgId: pendingTvgId?.slice(0, 96),
        tvgName: pendingTvgName?.slice(0, 96),
        language: pendingLang?.slice(0, 24),
        country: pendingCountry?.slice(0, 16),
        streamUrl: validUrl,
        httpReferrer: pendingRef,
        userAgent: pendingUa,
      });
    }
    resetPending();
  }

  return {
    channels,
    epgUrls: Array.from(epgUrls),
    totalParsed: channels.length,
  };
}

export async function readBoundedText(response: Response, maxBytes = MAX_M3U_BYTES): Promise<string> {
  if (!response.body) return '';
  const reader = response.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    if (value) {
      const remaining = maxBytes - total;
      if (remaining <= 0) {
        await reader.cancel().catch(() => {});
        break;
      }
      const slice = value.length > remaining ? value.subarray(0, remaining) : value;
      chunks.push(slice);
      total += slice.length;
      if (total >= maxBytes) {
        await reader.cancel().catch(() => {});
        break;
      }
    }
  }

  return Buffer.concat(chunks).toString('utf8');
}

export async function probeSingleStreamUrl(url: string, referrer?: string, userAgent?: string): Promise<ProbeItemResult> {
  const startedAt = Date.now();
  const headers: Record<string, string> = {};
  if (userAgent) headers['User-Agent'] = userAgent.slice(0, 180);
  if (referrer) headers['Referer'] = referrer;

  let res = await fetchWithSafeRedirects(url, {
    method: 'HEAD',
    headers,
    timeoutMs: 3500,
  });

  if ('error' in res) {
    if (res.code === 'restricted_network') {
      return { url, status: 'restricted', latencyMs: null, reason: 'Private / BDIX LAN stream' };
    }
    if (res.code === 'invalid_url') {
      return { url, status: 'offline', latencyMs: null, reason: res.error };
    }
  }

  // Many IPTV/HLS servers block HEAD or return 403/405/501 — fall back to a tiny ranged GET
  if ('error' in res || res.response.status === 405 || res.response.status === 403 || res.response.status === 501 || res.response.status === 400) {
    if (!('error' in res)) {
      await res.response.body?.cancel().catch(() => {});
    }
    res = await fetchWithSafeRedirects(url, {
      method: 'GET',
      headers: { ...headers, Range: 'bytes=0-511' },
      timeoutMs: 4000,
    });
  }

  if ('error' in res) {
    return {
      url,
      status: res.code === 'restricted_network' ? 'restricted' : 'offline',
      latencyMs: null,
      reason: res.error,
    };
  }

  const { response } = res;
  const httpStatus = response.status;
  const contentType = response.headers.get('content-type')?.toLowerCase() ?? '';
  let bodyLooksLikeHtmlError = false;

  // Peek briefly on GET 200 to reject HTML error/login pages masquerading as streams
  if (httpStatus >= 200 && httpStatus < 300 && contentType.includes('text/html')) {
    bodyLooksLikeHtmlError = true;
  } else if (httpStatus >= 200 && httpStatus < 300 && response.body) {
    try {
      const reader = response.body.getReader();
      const first = await reader.read();
      if (first.value && first.value.length > 0) {
        const sample = Buffer.from(first.value.subarray(0, 128)).toString('utf8').trim().toLowerCase();
        if (sample.startsWith('<!doctype html') || sample.startsWith('<html')) {
          bodyLooksLikeHtmlError = true;
        }
      }
      await reader.cancel().catch(() => {});
    } catch {
      // Ignore peek errors; status code still determines reachability
    }
  } else {
    await response.body?.cancel().catch(() => {});
  }

  const latencyMs = Date.now() - startedAt;
  const isOk = httpStatus >= 200 && httpStatus < 400 && !bodyLooksLikeHtmlError;
  return {
    url,
    status: isOk ? 'working' : 'offline',
    httpStatus,
    latencyMs: isOk ? latencyMs : null,
    contentType: contentType.slice(0, 64),
    reason: isOk
      ? undefined
      : bodyLooksLikeHtmlError
        ? 'Returned web page instead of video stream'
        : `HTTP ${httpStatus}`,
  };
}

function decodeXmlEntities(text: string): string {
  return text
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&#(\d+);/g, (_m, n) => {
      const code = Number(n);
      return Number.isFinite(code) && code > 0 && code < 0x10ffff ? String.fromCodePoint(code) : '';
    })
    .trim();
}

function parseXmltvTimestamp(raw: string): number | null {
  // Format: YYYYMMDDHHMMSS +0600 (or -0500 / Z / omitted)
  const m = raw.trim().match(/^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})(?:\s*([+-]\d{2})(\d{2})|Z)?/);
  if (!m) return null;
  const [, y, mo, d, h, mi, s, tzH, tzM] = m;
  let utc = Date.UTC(Number(y), Number(mo) - 1, Number(d), Number(h), Number(mi), Number(s));
  if (tzH && tzM) {
    const sign = tzH.startsWith('-') ? -1 : 1;
    const offsetMin = Math.abs(Number(tzH)) * 60 + Number(tzM);
    utc -= sign * offsetMin * 60_000;
  }
  return utc;
}

export function normalizeEpgKey(raw: string): string {
  return raw.toLowerCase().replace(/[^a-z0-9]+/g, '');
}

/**
 * Streams an XMLTV file (.xml or .xml.gz) and keeps only programmes overlapping
 * [now - 2h, now + 8h] so even 30 MB EPG feeds parse in low memory.
 */
export async function fetchAndParseXmltv(epgUrl: string): Promise<ParsedEpgResult> {
  const res = await fetchWithSafeRedirects(epgUrl, {
    method: 'GET',
    timeoutMs: 12000,
  });
  if ('error' in res) {
    throw new Error(res.error);
  }
  const { response, finalUrl } = res;
  if (!response.ok || !response.body) {
    throw new Error(`EPG host returned HTTP ${response.status}.`);
  }

  const contentType = response.headers.get('content-type')?.toLowerCase() ?? '';
  const isGzip = finalUrl.toLowerCase().endsWith('.gz') || contentType.includes('gzip');

  // Enforce bounded byte stream before decompression
  let bytesRead = 0;
  const webReader = response.body.getReader();
  const boundedNodeStream = new Readable({
    async read() {
      try {
        const { done, value } = await webReader.read();
        if (done) {
          this.push(null);
          return;
        }
        bytesRead += value.length;
        if (bytesRead > MAX_EPG_DOWNLOAD_BYTES) {
          await webReader.cancel().catch(() => {});
          this.push(null);
          return;
        }
        this.push(Buffer.from(value));
      } catch (err) {
        this.destroy(err instanceof Error ? err : new Error('Stream read error'));
      }
    },
  });

  const inputStream = isGzip ? boundedNodeStream.pipe(zlib.createGunzip()) : boundedNodeStream;
  const rl = readline.createInterface({ input: inputStream, crlfDelay: Infinity });

  const now = Date.now();
  const minWindow = now - 2 * 3600_000;
  const maxWindow = now + 8 * 3600_000;

  const programsByKey: Record<string, EpgProgramEntry[]> = {};
  const channelIdToDisplay = new Map<string, string>();
  let programCount = 0;

  let curChannelId = '';
  let inChannel = false;
  let inProg = false;
  let progKey = '';
  let progStart = 0;
  let progStop = 0;
  let progTitle = '';
  let progDesc = '';

  const progStartRx = /<programme\b[^>]*start="([^"]+)"[^>]*stop="([^"]+)"[^>]*channel="([^"]+)"/i;
  const progStartAltRx = /<programme\b[^>]*channel="([^"]+)"[^>]*start="([^"]+)"[^>]*stop="([^"]+)"/i;
  const chStartRx = /<channel\b[^>]*id="([^"]+)"/i;
  const displayNameRx = /<display-name\b[^>]*>([^<]+)<\/display-name>/i;
  const titleRx = /<title\b[^>]*>([^<]+)<\/title>/i;
  const descRx = /<desc\b[^>]*>([^<]+)<\/desc>/i;

  const flushProgramme = () => {
    if (progKey && progTitle && progStop > minWindow && progStart < maxWindow && progStop > progStart) {
      const entry: EpgProgramEntry = {
        title: decodeXmlEntities(progTitle).slice(0, 120),
        desc: progDesc ? decodeXmlEntities(progDesc).slice(0, 220) : undefined,
        startMs: progStart,
        stopMs: progStop,
      };
      const addFor = (k: string) => {
        if (!k) return;
        const arr = programsByKey[k] ?? (programsByKey[k] = []);
        if (arr.length < 10) {
          arr.push(entry);
        }
      };
      const rawKey = progKey.toLowerCase();
      addFor(rawKey);
      const normKey = normalizeEpgKey(progKey);
      if (normKey !== rawKey) addFor(normKey);
      const disp = channelIdToDisplay.get(rawKey);
      if (disp) {
        const dispNorm = normalizeEpgKey(disp);
        if (dispNorm && dispNorm !== normKey && dispNorm !== rawKey) addFor(dispNorm);
      }
      programCount++;
    }
    inProg = false;
    progKey = '';
    progStart = 0;
    progStop = 0;
    progTitle = '';
    progDesc = '';
  };

  try {
    for await (const rawLine of rl) {
      const line = rawLine.trim();
      if (!line) continue;

      if (!inProg && line.includes('<channel')) {
        const cm = line.match(chStartRx);
        if (cm) {
          inChannel = true;
          curChannelId = cm[1].toLowerCase();
          const dm = line.match(displayNameRx);
          if (dm) channelIdToDisplay.set(curChannelId, decodeXmlEntities(dm[1]));
          if (line.includes('</channel>')) inChannel = false;
        }
        continue;
      }

      if (inChannel) {
        const dm = line.match(displayNameRx);
        if (dm && curChannelId && !channelIdToDisplay.has(curChannelId)) {
          channelIdToDisplay.set(curChannelId, decodeXmlEntities(dm[1]));
        }
        if (line.includes('</channel>')) inChannel = false;
        continue;
      }

      if (!inProg && line.includes('<programme')) {
        let startStr = '';
        let stopStr = '';
        let chStr = '';
        const m1 = line.match(progStartRx);
        if (m1) {
          startStr = m1[1];
          stopStr = m1[2];
          chStr = m1[3];
        } else {
          const m2 = line.match(progStartAltRx);
          if (m2) {
            chStr = m2[1];
            startStr = m2[2];
            stopStr = m2[3];
          }
        }
        if (chStr && startStr && stopStr) {
          const sMs = parseXmltvTimestamp(startStr);
          const eMs = parseXmltvTimestamp(stopStr);
          if (sMs !== null && eMs !== null && eMs > minWindow && sMs < maxWindow) {
            inProg = true;
            progKey = chStr;
            progStart = sMs;
            progStop = eMs;
            const tm = line.match(titleRx);
            if (tm) progTitle = tm[1];
            const dsm = line.match(descRx);
            if (dsm) progDesc = dsm[1];
            if (line.includes('</programme>')) flushProgramme();
          }
        }
        continue;
      }

      if (inProg) {
        if (!progTitle) {
          const tm = line.match(titleRx);
          if (tm) progTitle = tm[1];
        }
        if (!progDesc) {
          const dsm = line.match(descRx);
          if (dsm) progDesc = dsm[1];
        }
        if (line.includes('</programme>')) {
          flushProgramme();
        }
      }
    }
  } finally {
    rl.close();
    inputStream.destroy();
    boundedNodeStream.destroy();
  }

  for (const key of Object.keys(programsByKey)) {
    programsByKey[key].sort((a, b) => a.startMs - b.startMs);
  }

  return {
    epgUrl: finalUrl,
    programsByKey,
    channelCount: Object.keys(programsByKey).length,
    programCount,
    fetchedAt: now,
  };
}
