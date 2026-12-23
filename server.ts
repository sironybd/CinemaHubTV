import express from 'express';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import dotenv from 'dotenv';
import { generateAndroidProjectZip, ANDROID_PROJECT_PREVIEW_FILES } from './server/androidProject.ts';
import {
  fetchAndParseXmltv,
  fetchWithSafeRedirects,
  parseM3uPlaylist,
  probeSingleStreamUrl,
  readBoundedText,
  type ProbeItemResult,
} from './server/iptvHelpers.ts';

dotenv.config();

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const app = express();
app.use(express.json({ limit: '6mb' }));

// Parse an M3U playlist from either an authorized remote URL (following safe redirects) or uploaded file text
app.post('/api/parse-m3u', async (req, res) => {
  const { url, rawText } = req.body as { url?: string; rawText?: string };

  if (typeof rawText === 'string' && rawText.trim().length > 0) {
    const parsed = parseM3uPlaylist(rawText.slice(0, 5 * 1024 * 1024));
    res.json({
      channels: parsed.channels,
      epgUrls: parsed.epgUrls,
      count: parsed.totalParsed,
    });
    return;
  }

  if (typeof url !== 'string' || !url.trim()) {
    res.status(400).json({ error: 'Provide a valid http:// or https:// M3U playlist URL or upload a file.' });
    return;
  }

  const fetched = await fetchWithSafeRedirects(url.trim(), {
    method: 'GET',
    timeoutMs: 10000,
  });

  if ('error' in fetched) {
    res.status(fetched.code === 'restricted_network' ? 422 : 400).json({ error: fetched.error });
    return;
  }

  const { response } = fetched;
  if (!response.ok) {
    await response.body?.cancel().catch(() => {});
    res.status(502).json({ error: `Playlist host responded with HTTP ${response.status}.` });
    return;
  }

  try {
    const text = await readBoundedText(response, 5 * 1024 * 1024);
    const parsed = parseM3uPlaylist(text);
    res.json({
      channels: parsed.channels,
      epgUrls: parsed.epgUrls,
      count: parsed.totalParsed,
      finalUrl: fetched.finalUrl,
    });
  } catch {
    res.status(502).json({ error: 'Unable to read playlist content from remote host.' });
  }
});

// Probe a batch of IPTV stream URLs in parallel (capped to 24 per request)
app.post('/api/probe-batch', async (req, res) => {
  const { items } = req.body as {
    items?: Array<{ url?: string; httpReferrer?: string; userAgent?: string }>;
  };

  if (!Array.isArray(items) || items.length === 0) {
    res.status(400).json({ error: 'Provide a non-empty items array.' });
    return;
  }

  const bounded = items
    .slice(0, 24)
    .filter((i): i is { url: string; httpReferrer?: string; userAgent?: string } => typeof i?.url === 'string' && i.url.trim().length > 0);

  const results: ProbeItemResult[] = await Promise.all(
    bounded.map((item) => probeSingleStreamUrl(item.url.trim(), item.httpReferrer, item.userAgent))
  );

  res.json({ results });
});

// Stream-parse an XMLTV (.xml or .xml.gz) EPG feed, keeping only shows near the current time window
app.post('/api/fetch-epg', async (req, res) => {
  const { url } = req.body as { url?: string };
  if (typeof url !== 'string' || !url.trim()) {
    res.status(400).json({ error: 'Provide a valid XMLTV EPG URL.' });
    return;
  }

  try {
    const epg = await fetchAndParseXmltv(url.trim());
    res.json(epg);
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Unable to fetch EPG guide.';
    res.status(502).json({ error: message });
  }
});

app.get('/api/android-preview', (_req, res) => {
  res.json({ files: ANDROID_PROJECT_PREVIEW_FILES });
});

app.get('/api/export-android-project', async (_req, res) => {
  try {
    const buffer = await generateAndroidProjectZip();
    res.setHeader('Content-Type', 'application/zip');
    res.setHeader('Content-Disposition', 'attachment; filename="IPTV-AndroidTV-Project.zip"');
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
    console.log(`CinemaHub IPTV server listening on port ${port}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start CinemaHub IPTV server:', err);
  process.exit(1);
});
