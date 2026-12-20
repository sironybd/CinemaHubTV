import dns from 'node:dns/promises';
import net from 'node:net';

export interface SafeUrlCheckResult {
  ok: boolean;
  url?: URL;
  reason?: string;
  code?: 'invalid_url' | 'restricted_network' | 'unsupported_scheme';
}

function isPrivateIpv4(ip: string): boolean {
  const parts = ip.split('.').map(Number);
  if (parts.length !== 4 || parts.some((n) => Number.isNaN(n) || n < 0 || n > 255)) {
    return true;
  }
  const [a, b] = parts;
  if (a === 0 || a === 10 || a === 127) return true;
  if (a === 169 && b === 254) return true;
  if (a === 172 && b >= 16 && b <= 31) return true;
  if (a === 192 && b === 168) return true;
  if (a === 100 && b >= 64 && b <= 127) return true;
  if (a >= 224) return true;
  return false;
}

function isPrivateIpv6(ip: string): boolean {
  const normalized = ip.toLowerCase();
  if (normalized === '::1' || normalized === '::') return true;
  if (normalized.startsWith('fc') || normalized.startsWith('fd')) return true;
  if (normalized.startsWith('fe80:')) return true;
  if (normalized.startsWith('::ffff:')) {
    const mapped = normalized.slice(7);
    if (net.isIPv4(mapped)) return isPrivateIpv4(mapped);
  }
  return false;
}

function isBlockedHostname(hostname: string): boolean {
  const lower = hostname.toLowerCase().trim();
  if (!lower) return true;
  if (
    lower === 'localhost' ||
    lower.endsWith('.localhost') ||
    lower.endsWith('.local') ||
    lower.endsWith('.internal') ||
    lower === 'metadata.google.internal'
  ) {
    return true;
  }
  if (net.isIPv4(lower)) return isPrivateIpv4(lower);
  if (net.isIPv6(lower)) return isPrivateIpv6(lower);
  return false;
}

export async function validateOutboundUrl(rawUrl: string): Promise<SafeUrlCheckResult> {
  if (typeof rawUrl !== 'string' || rawUrl.trim().length === 0 || rawUrl.length > 2048) {
    return { ok: false, code: 'invalid_url', reason: 'Please enter a valid http:// or https:// URL.' };
  }

  let parsed: URL;
  try {
    parsed = new URL(rawUrl.trim());
  } catch {
    return { ok: false, code: 'invalid_url', reason: 'The URL format is invalid.' };
  }

  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    return {
      ok: false,
      code: 'unsupported_scheme',
      reason: 'Only http:// and https:// URLs are supported.',
    };
  }

  if (isBlockedHostname(parsed.hostname)) {
    return {
      ok: false,
      code: 'restricted_network',
      reason:
        'Private LAN, loopback, and local NAS addresses cannot be reached from the web proxy. Test those directly on your home network in the exported Android TV APK.',
    };
  }

  try {
    const records = await dns.lookup(parsed.hostname, { all: true, verbatim: true });
    if (!records.length) {
      return { ok: false, code: 'invalid_url', reason: 'Could not resolve this server hostname.' };
    }
    for (const record of records) {
      const blocked = record.family === 4 ? isPrivateIpv4(record.address) : isPrivateIpv6(record.address);
      if (blocked) {
        return {
          ok: false,
          code: 'restricted_network',
          reason:
            'This host resolves to a private network address. Use the native Android TV APK on the same network to reach private LAN/BDIX servers.',
        };
      }
    }
  } catch {
    return {
      ok: false,
      code: 'invalid_url',
      reason: 'Unable to reach host DNS from the current network.',
    };
  }

  return { ok: true, url: parsed };
}

export function sanitizeHttpUrl(raw: string | undefined | null): string | undefined {
  if (!raw || typeof raw !== 'string') return undefined;
  const trimmed = raw.trim();
  try {
    const u = new URL(trimmed);
    if (u.protocol === 'http:' || u.protocol === 'https:') {
      return u.toString();
    }
  } catch {
    return undefined;
  }
  return undefined;
}
