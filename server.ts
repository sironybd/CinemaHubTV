import express from 'express';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import dotenv from 'dotenv';
import { generateAndroidProjectZip, ANDROID_PROJECT_PREVIEW_FILES } from './server/androidProject.ts';
import { validateOutboundUrl, sanitizeHttpUrl } from './server/urlSafety.ts';

dotenv.config();

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const app = express();
app.use(express.json({ limit: '1mb' }));

interface ParsedChannel {
  name: string;
  category: string;
  logoUrl?: string;
  streamUrl: string;
  language: 'hi' | 'bn' | 'en' | 'zh';
}

function detectLanguage(text: string): 'hi' | 'bn' | 'en' | 'zh' {
  const lower = text.toLowerCase();
  if (/hindi|bollywood|india|desi|colors|zee|sony|star plus|aaj tak/.test(lower)) return 'hi';
  if (/bangla|bengali|bangladesh|dhaka|somoy|jamuna|atn|ekattor|ntv|rtv|btv/.test(lower)) return 'bn';
  if (/chinese|mandarin|cctv|china|phoenix|taiwan|hong kong|cgtn/.test(lower)) return 'zh';
  return 'en';
}

function parseM3uContent(raw: string): ParsedChannel[] {
  const lines = raw.split(/\r?\n/);
  const channels: ParsedChannel[] = [];
  let pendingName = '';
  let pendingGroup = 'General';
  let pendingLogo: string | undefined;

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line) continue;
    if (line.startsWith('#EXTINF:')) {
      const groupMatch = line.match(/group-title="([^"]*)"/i);
      const logoMatch = line.match(/tvg-logo="([^"]*)"/i);
      pendingGroup = groupMatch?.[1]?.trim() || 'General';
      pendingLogo = sanitizeHttpUrl(logoMatch?.[1]);
      const commaIdx = line.lastIndexOf(',');
      pendingName = commaIdx >= 0 ? line.slice(commaIdx + 1).trim() : '';
    } else if (!line.startsWith('#')) {
      const validUrl = sanitizeHttpUrl(line);
      if (validUrl) {
        const name = pendingName || `Channel ${channels.length + 1}`;
        channels.push({
          name: name.slice(0, 80),
          category: pendingGroup.slice(0, 40),
          logoUrl: pendingLogo,
          streamUrl: validUrl,
          language: detectLanguage(`${name} ${pendingGroup}`),
        });
      }
      pendingName = '';
      pendingGroup = 'General';
      pendingLogo = undefined;
      if (channels.length >= 250) break;
    }
  }
  return channels;
}

app.post('/api/probe-server', async (req, res) => {
  const { url } = req.body as { url?: string };
  const check = await validateOutboundUrl(url ?? '');
  if (!check.ok || !check.url) {
    res.status(check.code === 'restricted_network' ? 200 : 400).json({
      status: check.code === 'restricted_network' ? 'restricted' : 'unavailable',
      latencyMs: null,
      message: check.reason ?? 'Invalid server URL.',
    });
    return;
  }

  const startedAt = Date.now();
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 4500);

  try {
    let response = await fetch(check.url.toString(), {
      method: 'HEAD',
      redirect: 'manual',
      signal: controller.signal,
      headers: { 'User-Agent': 'CinemaHub-Diagnostics/1.0' },
    });

    if (response.status === 405 || response.status === 403 || response.status === 501) {
      response = await fetch(check.url.toString(), {
        method: 'GET',
        redirect: 'manual',
        signal: controller.signal,
        headers: {
          'User-Agent': 'CinemaHub-Diagnostics/1.0',
          Range: 'bytes=0-1023',
        },
      });
    }

    const latencyMs = Date.now() - startedAt;
    const ok = response.status >= 200 && response.status < 400;
    res.json({
      status: ok ? 'available' : 'unavailable',
      httpStatus: response.status,
      latencyMs,
      message: ok
        ? `Reachable (HTTP ${response.status})`
        : `Server returned HTTP ${response.status}`,
    });
  } catch (err) {
    const isAbort = err instanceof Error && err.name === 'AbortError';
    res.json({
      status: 'unavailable',
      latencyMs: null,
      message: isAbort
        ? 'Connection timed out (server may be offline or restricted to a local ISP).'
        : 'Could not reach server from this network.',
    });
  } finally {
    clearTimeout(timer);
  }
});

app.post('/api/parse-m3u', async (req, res) => {
  const { url, rawText } = req.body as { url?: string; rawText?: string };

  if (typeof rawText === 'string' && rawText.trim().length > 0) {
    const channels = parseM3uContent(rawText.slice(0, 500_000));
    res.json({ channels, count: channels.length });
    return;
  }

  const check = await validateOutboundUrl(url ?? '');
  if (!check.ok || !check.url) {
    res.status(400).json({
      error: check.reason ?? 'Please provide a valid authorized M3U/M3U8 URL.',
    });
    return;
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 6000);
  try {
    const response = await fetch(check.url.toString(), {
      method: 'GET',
      redirect: 'manual',
      signal: controller.signal,
      headers: { 'User-Agent': 'CinemaHub-Playlist/1.0' },
    });
    if (!response.ok) {
      res.status(502).json({ error: `Playlist host responded with HTTP ${response.status}.` });
      return;
    }
    const text = (await response.text()).slice(0, 500_000);
    const channels = parseM3uContent(text);
    res.json({ channels, count: channels.length });
  } catch {
    res.status(502).json({ error: 'Unable to fetch the playlist URL from this network.' });
  } finally {
    clearTimeout(timer);
  }
});

app.post('/api/scan-http-dir', async (req, res) => {
  const { url } = req.body as { url?: string };
  const check = await validateOutboundUrl(url ?? '');
  if (!check.ok || !check.url) {
    res.status(400).json({
      error: check.reason ?? 'Provide a valid authorized HTTP directory URL.',
    });
    return;
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 6000);
  try {
    const response = await fetch(check.url.toString(), {
      method: 'GET',
      redirect: 'manual',
      signal: controller.signal,
      headers: { 'User-Agent': 'CinemaHub-Scanner/1.0' },
    });
    if (!response.ok) {
      res.status(502).json({ error: `Directory returned HTTP ${response.status}.` });
      return;
    }
    const html = (await response.text()).slice(0, 400_000);
    const entries: Array<{ title: string; streamUrl: string; type: 'video' | 'folder' }> = [];
    const anchorRegex = /href="([^"#?]+)"/gi;
    let match: RegExpExecArray | null;
    while ((match = anchorRegex.exec(html)) !== null && entries.length < 100) {
      const href = match[1];
      if (href === '../' || href === '/' || href.startsWith('javascript:')) continue;
      let resolved: string;
      try {
        resolved = new URL(href, check.url).toString();
      } catch {
        continue;
      }
      const safe = sanitizeHttpUrl(resolved);
      if (!safe) continue;
      const decoded = decodeURIComponent(href.split('/').filter(Boolean).pop() ?? href);
      if (/\.(mp4|mkv|webm|m3u8)$/i.test(href)) {
        entries.push({
          title: decoded.replace(/\.(mp4|mkv|webm|m3u8)$/i, '').replace(/[._]+/g, ' ').trim(),
          streamUrl: safe,
          type: 'video',
        });
      } else if (href.endsWith('/')) {
        entries.push({
          title: decoded.replace(/[._]+/g, ' ').trim(),
          streamUrl: safe,
          type: 'folder',
        });
      }
    }
    res.json({ entries, count: entries.length });
  } catch {
    res.status(502).json({ error: 'Unable to read HTTP directory listing from this network.' });
  } finally {
    clearTimeout(timer);
  }
});

app.get('/api/android-preview', (_req, res) => {
  res.json({ files: ANDROID_PROJECT_PREVIEW_FILES });
});

app.get('/api/export-android-project', async (_req, res) => {
  try {
    const buffer = await generateAndroidProjectZip();
    res.setHeader('Content-Type', 'application/zip');
    res.setHeader('Content-Disposition', 'attachment; filename="CinemaHub-AndroidTV-Project.zip"');
    res.send(buffer);
  } catch {
    res.status(500).json({ error: 'Failed to package the Android Studio project.' });
  }
});

const port = Number(process.env.PORT ?? 3000);
const isProduction = process.env.NODE_ENV === 'production';

async function startServer() {
  if (!isProduction) {
    const { createServer } = await import('vite');
    const vite = await createServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(__dirname, 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  }

  app.listen(port, '0.0.0.0', () => {
    console.log(`CinemaHub server listening on port ${port}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start CinemaHub server:', err);
  process.exit(1);
});
