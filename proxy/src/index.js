import { connect } from 'cloudflare:sockets';

const MAX_PLAYLIST_BYTES = 5 * 1024 * 1024;
const MAX_REDIRECTS = 5;
const CONNECT_TIMEOUT_MS = 10000;
const HEADER_TIMEOUT_MS = 15000;
const MAX_HEADER_BYTES = 64 * 1024;

const encoder = new TextEncoder();
const decoder = new TextDecoder();

function isPrivateHost(hostname) {
  const host = hostname.toLowerCase().replace(/^\[|\]$/g, '');
  if (
    host === 'localhost' ||
    host.endsWith('.localhost') ||
    host.endsWith('.local') ||
    host === '0.0.0.0' ||
    host === '::1' ||
    host.startsWith('fe80:') ||
    host.startsWith('fc') ||
    host.startsWith('fd')
  ) {
    return true;
  }

  const ipv4 = host.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
  if (!ipv4) return false;

  const [a, b] = [Number(ipv4[1]), Number(ipv4[2])];
  return (
    a === 0 ||
    a === 10 ||
    a === 127 ||
    (a === 169 && b === 254) ||
    (a === 172 && b >= 16 && b <= 31) ||
    (a === 192 && b === 168) ||
    (a === 100 && b >= 64 && b <= 127)
  );
}

// fetch() from a Worker refuses bare IP addresses (Cloudflare error 1003),
// and most HTTP IPTV streams are served from one. Those go over a raw socket.
function isIpHost(hostname) {
  return /^\d{1,3}(?:\.\d{1,3}){3}$/.test(hostname) || hostname.startsWith('[');
}

function getAllowedOrigin(request, env) {
  const origin = request.headers.get('Origin');
  if (!origin) return null;

  const allowed = (env.ALLOWED_ORIGINS || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);

  if (allowed.includes('*')) return origin;

  let parsed;
  try {
    parsed = new URL(origin);
  } catch {
    return null;
  }

  for (const entry of allowed) {
    if (entry === origin) return origin;
    // Allow any port on http://localhost or http://127.0.0.1
    if (
      (entry === 'http://localhost' && parsed.protocol === 'http:' && parsed.hostname === 'localhost') ||
      (entry === 'http://127.0.0.1' && parsed.protocol === 'http:' && parsed.hostname === '127.0.0.1')
    ) {
      return origin;
    }
  }

  return null;
}

function corsHeaders(allowedOrigin) {
  const headers = new Headers({
    'Access-Control-Allow-Methods': 'GET, HEAD, POST, OPTIONS',
    'Access-Control-Allow-Headers': 'Range, Content-Type',
    'Access-Control-Expose-Headers': 'Content-Length, Content-Range, Content-Type, Accept-Ranges',
    'Vary': 'Origin',
  });
  if (allowedOrigin) {
    headers.set('Access-Control-Allow-Origin', allowedOrigin);
  }
  return headers;
}

function isM3u8(url, contentType) {
  const ct = (contentType || '').toLowerCase();
  if (ct.includes('mpegurl')) return true;
  try {
    const pathname = new URL(url).pathname.toLowerCase();
    return pathname.endsWith('.m3u8') || pathname.endsWith('.m3u');
  } catch {
    return false;
  }
}

// Media types that are never a playlist; anything else may be one
// (IPTV servers often send playlists as text/plain or octet-stream).
function isClearlyMedia(contentType) {
  return /^(video|audio|image)\//i.test(contentType || '') && !/mpegurl/i.test(contentType);
}

// IPTV playlists are written for VLC, so its user agent is the default.
// Some hosts refuse it, and some refuse a browser's: on 401/403 the other is tried.
const DEFAULT_USER_AGENT = 'VLC/3.0.21 LibVLC/3.0.21';
const BROWSER_USER_AGENT =
  'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const CHECK_BATCH_MAX = 10;
// A Worker holds at most 6 outgoing connections at once.
const CHECK_CONCURRENCY = 5;
const CHECK_TIMEOUT_MS = 9000;
const CHECK_READ_BYTES = 256 * 1024;

// Request headers some streams require (M3U http-referrer / http-user-agent).
// Browsers cannot set these, so the page passes them as ref / ua.
function cleanHeaderValue(value) {
  const text = String(value || '').replace(/[\r\n\x00-\x1f\x7f]/g, '').trim();
  return text.length <= 512 ? text : '';
}

function streamHeaders(options) {
  const headers = new Headers({
    'Accept': '*/*',
    'User-Agent': cleanHeaderValue(options.ua) || DEFAULT_USER_AGENT,
  });
  const referrer = cleanHeaderValue(options.ref);
  if (referrer) {
    try {
      const parsed = new URL(referrer);
      if (['http:', 'https:'].includes(parsed.protocol)) headers.set('Referer', parsed.href);
    } catch {}
  }
  return headers;
}

function hasCustomHeaders(options) {
  return Boolean(cleanHeaderValue(options.ref) || cleanHeaderValue(options.ua));
}

// Query suffix that carries ref / ua on to every URL inside a playlist.
function headerSuffix(options) {
  let suffix = '';
  const referrer = cleanHeaderValue(options.ref);
  const userAgent = cleanHeaderValue(options.ua);
  if (referrer) suffix += `&ref=${encodeURIComponent(referrer)}`;
  if (userAgent) suffix += `&ua=${encodeURIComponent(userAgent)}`;
  return suffix;
}

function rewritePlaylist(text, baseUrl, proxyBase, suffix = '') {
  const wrap = (raw) => {
    const trimmed = raw.trim();
    if (!trimmed || trimmed.startsWith('data:')) return raw;
    try {
      const resolved = new URL(trimmed, baseUrl).href;
      return `${proxyBase}?url=${encodeURIComponent(resolved)}${suffix}`;
    } catch {
      return raw;
    }
  };

  return text
    .split(/\r?\n/)
    .map((line) => {
      const trimmed = line.trim();
      if (!trimmed) return line;
      if (trimmed.startsWith('#')) {
        return line.replace(/URI="([^"]+)"/g, (_, uri) => `URI="${wrap(uri)}"`);
      }
      return wrap(trimmed);
    })
    .join('\n');
}

function withTimeout(promise, ms, message) {
  let timer;
  return Promise.race([
    promise,
    new Promise((_, reject) => {
      timer = setTimeout(() => reject(new Error(message)), ms);
    }),
  ]).finally(() => clearTimeout(timer));
}

function concatBytes(a, b) {
  const out = new Uint8Array(a.length + b.length);
  out.set(a, 0);
  out.set(b, a.length);
  return out;
}

function indexOfHeaderEnd(bytes) {
  for (let i = 3; i < bytes.length; i++) {
    if (bytes[i - 3] === 13 && bytes[i - 2] === 10 && bytes[i - 1] === 13 && bytes[i] === 10) return i - 3;
  }
  return -1;
}

// Reads from a socket stream, starting with bytes already buffered.
class ByteReader {
  constructor(reader, initial) {
    this.reader = reader;
    this.buf = initial;
    this.done = false;
  }

  async fill() {
    if (this.done) return false;
    const { value, done } = await this.reader.read();
    if (done) {
      this.done = true;
      return false;
    }
    this.buf = concatBytes(this.buf, value);
    return true;
  }

  async readLine() {
    while (true) {
      const nl = this.buf.indexOf(10);
      if (nl >= 0) {
        const line = decoder.decode(this.buf.subarray(0, nl)).replace(/\r$/, '');
        this.buf = this.buf.subarray(nl + 1);
        return line;
      }
      if (!(await this.fill())) return null;
    }
  }

  async readUpTo(max) {
    if (!this.buf.length && !(await this.fill())) return null;
    const chunk = this.buf.subarray(0, Math.min(max, this.buf.length));
    this.buf = this.buf.subarray(chunk.length);
    return chunk;
  }
}

// Minimal HTTP/1.1 client over a TCP socket, for IP-address hosts.
async function socketFetch(url, method, headers, signal) {
  const hostname = url.hostname.replace(/^\[|\]$/g, '');
  const port = Number(url.port) || (url.protocol === 'https:' ? 443 : 80);
  const socket = connect(
    { hostname, port },
    { secureTransport: url.protocol === 'https:' ? 'on' : 'off', allowHalfOpen: false }
  );

  const close = () => {
    try {
      socket.close();
    } catch {}
  };

  if (signal?.aborted) {
    close();
    throw new Error('Aborted');
  }
  signal?.addEventListener('abort', close, { once: true });

  try {
    await withTimeout(socket.opened, CONNECT_TIMEOUT_MS, 'Connection timed out');

    let head = `${method} ${url.pathname}${url.search} HTTP/1.1\r\nHost: ${url.host}\r\nConnection: close\r\n`;
    for (const [name, value] of headers) head += `${name}: ${value}\r\n`;
    head += '\r\n';

    const writer = socket.writable.getWriter();
    await writer.write(encoder.encode(head));
    writer.releaseLock();

    const reader = socket.readable.getReader();
    let buf = new Uint8Array(0);
    let end = -1;

    await withTimeout(
      (async () => {
        while ((end = indexOfHeaderEnd(buf)) < 0) {
          const { value, done } = await reader.read();
          if (done) throw new Error('Connection closed before response headers');
          buf = concatBytes(buf, value);
          if (buf.length > MAX_HEADER_BYTES) throw new Error('Response headers too large');
        }
      })(),
      HEADER_TIMEOUT_MS,
      'Response timed out'
    );

    const lines = decoder.decode(buf.subarray(0, end)).split('\r\n');
    const statusMatch = lines.shift().match(/^HTTP\/\d(?:\.\d)?\s+(\d{3})/);
    if (!statusMatch) throw new Error('Invalid HTTP response');
    const status = Number(statusMatch[1]);

    const responseHeaders = new Headers();
    for (const line of lines) {
      const colon = line.indexOf(':');
      if (colon <= 0) continue;
      try {
        responseHeaders.append(line.slice(0, colon).trim(), line.slice(colon + 1).trim());
      } catch {}
    }

    const body = new ByteReader(reader, buf.subarray(end + 4));
    const noBody = method === 'HEAD' || status === 204 || status === 304 || status < 200;

    if (noBody) {
      close();
      return { status, headers: responseHeaders, body: null };
    }

    const chunked = /chunked/i.test(responseHeaders.get('Transfer-Encoding') || '');
    let remaining = chunked ? 0 : Number(responseHeaders.get('Content-Length') ?? NaN);
    let chunkPending = false;
    responseHeaders.delete('Transfer-Encoding');

    const stream = new ReadableStream({
      async pull(controller) {
        try {
          if (chunked) {
            if (remaining === 0) {
              if (chunkPending) await body.readLine();
              const sizeLine = await body.readLine();
              const size = sizeLine === null ? 0 : parseInt(sizeLine, 16);
              if (!size) {
                controller.close();
                close();
                return;
              }
              remaining = size;
              chunkPending = true;
            }
          } else if (remaining === 0) {
            controller.close();
            close();
            return;
          }

          const chunk = await body.readUpTo(Number.isFinite(remaining) ? remaining : 65536);
          if (!chunk) {
            controller.close();
            close();
            return;
          }
          if (Number.isFinite(remaining)) remaining -= chunk.length;
          controller.enqueue(chunk.slice());
        } catch (err) {
          controller.error(err);
          close();
        }
      },
      cancel() {
        close();
      },
    });

    return { status, headers: responseHeaders, body: stream };
  } catch (err) {
    close();
    throw err;
  }
}

// Fetches the target, following redirects, through fetch() for hostnames and
// a socket for IP addresses. Returns { status, headers, body, url }.
async function upstreamFetch(target, method, headers, signal) {
  let url = target;

  for (let hop = 0; hop <= MAX_REDIRECTS; hop++) {
    if (isPrivateHost(url.hostname)) throw new Error('Target URL not allowed');

    let res;
    if (isIpHost(url.hostname)) {
      res = await socketFetch(url, method, headers, signal);
    } else {
      const r = await fetch(url.href, { method, headers, redirect: 'manual', signal });
      res = { status: r.status, headers: r.headers, body: r.body };
    }

    const location = res.headers.get('Location');
    if ([301, 302, 303, 307, 308].includes(res.status) && location) {
      try {
        await res.body?.cancel();
      } catch {}
      url = new URL(location, url);
      if (!['http:', 'https:'].includes(url.protocol)) throw new Error('Redirect target not allowed');
      continue;
    }

    return { ...res, url: url.href };
  }

  throw new Error('Too many redirects');
}

// When a server refuses a request (401/403), try the next set of headers:
// the playlist's own hints (they go stale), the VLC default, then a browser's.
// The headers that worked are returned so a playlist passes them on.
async function fetchStream(target, method, options, range, signal) {
  const attempts = hasCustomHeaders(options)
    ? [options, {}, { ua: BROWSER_USER_AGENT }]
    : [{}, { ua: BROWSER_USER_AGENT }];

  for (let i = 0; ; i++) {
    const headers = streamHeaders(attempts[i]);
    if (range) headers.set('Range', range);

    const response = await upstreamFetch(target, method, headers, signal);
    const refused = response.status === 401 || response.status === 403;
    if (!refused || i === attempts.length - 1) return { ...response, options: attempts[i] };

    response.body?.cancel().catch(() => {});
  }
}

async function readText(stream, limit) {
  const reader = stream.getReader();
  const parts = [];
  let size = 0;
  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    size += value.byteLength;
    if (size > limit) {
      await reader.cancel();
      return null;
    }
    parts.push(value);
  }
  const all = new Uint8Array(size);
  let offset = 0;
  for (const part of parts) {
    all.set(part, offset);
    offset += part.byteLength;
  }
  return decoder.decode(all);
}

// Reads the first bytes of a body to see whether it is an M3U playlist,
// and returns a stream that still yields every byte.
async function sniffPlaylist(stream) {
  const reader = stream.getReader();
  let head = new Uint8Array(0);
  while (head.length < 16) {
    const { value, done } = await reader.read();
    if (done) break;
    head = concatBytes(head, value);
  }
  const text = decoder.decode(head.subarray(0, 32)).replace(/^﻿/, '').trimStart();
  const replay = new ReadableStream({
    start(controller) {
      if (head.length) controller.enqueue(head);
    },
    async pull(controller) {
      const { value, done } = await reader.read();
      if (done) controller.close();
      else controller.enqueue(value);
    },
    cancel(reason) {
      return reader.cancel(reason);
    },
  });
  return { isPlaylist: text.startsWith('#EXTM3U'), stream: replay };
}

// Reads at most `limit` bytes of a body, then lets go of the rest.
async function readHead(stream, limit) {
  const reader = stream.getReader();
  let bytes = new Uint8Array(0);
  try {
    while (bytes.length < limit) {
      const { value, done } = await reader.read();
      if (done) break;
      bytes = concatBytes(bytes, value);
    }
  } finally {
    reader.cancel().catch(() => {});
  }
  return bytes.subarray(0, limit);
}

// Tells whether a stream answers with something playable.
// Returns { state: 'online' | 'offline', reason }.
async function checkStream(item) {
  let target;
  try {
    target = new URL(String(item?.url || ''));
  } catch {
    return { state: 'offline', reason: 'Invalid address' };
  }
  if (!['http:', 'https:'].includes(target.protocol) || isPrivateHost(target.hostname)) {
    return { state: 'offline', reason: 'Address not allowed' };
  }

  const controller = new AbortController();

  try {
    return await withTimeout(
      (async () => {
        const upstream = await fetchStream(target, 'GET', item || {}, null, controller.signal);

        if (upstream.status < 200 || upstream.status >= 300) {
          upstream.body?.cancel().catch(() => {});
          return { state: 'offline', reason: `Server answered ${upstream.status}` };
        }

        const contentType = (upstream.headers.get('Content-Type') || '').toLowerCase();
        if (isClearlyMedia(contentType)) {
          upstream.body?.cancel().catch(() => {});
          return { state: 'online', reason: '' };
        }

        if (!upstream.body) return { state: 'offline', reason: 'Empty response' };
        const head = decoder.decode(await readHead(upstream.body, CHECK_READ_BYTES))
          .replace(/^﻿/, '')
          .trimStart();

        if (head.startsWith('#EXTM3U')) {
          const hasEntries = head.split(/\r?\n/).some((line) => line.trim() && !line.trim().startsWith('#'));
          return hasEntries
            ? { state: 'online', reason: '' }
            : { state: 'offline', reason: 'Playlist has no streams' };
        }

        if (/^<(?:!doctype|html|\?xml(?![\s\S]*<MPD))/i.test(head)) {
          return { state: 'offline', reason: 'Returned a web page' };
        }

        if (!head.length) return { state: 'offline', reason: 'Empty response' };
        return { state: 'online', reason: '' };
      })(),
      CHECK_TIMEOUT_MS,
      'Timed out'
    );
  } catch (err) {
    const message = String(err?.message || err);
    return { state: 'offline', reason: /timed out/i.test(message) ? 'Timed out' : 'Unreachable' };
  } finally {
    controller.abort();
  }
}

async function handleCheck(request, allowedOrigin) {
  const headers = corsHeaders(allowedOrigin);
  let items;
  try {
    const text = await request.text();
    if (text.length > 64 * 1024) throw new Error('too large');
    items = JSON.parse(text)?.items;
  } catch {
    return Response.json({ error: 'Send JSON: { "items": [{ "url": "…" }] }' }, { status: 400, headers });
  }
  if (!Array.isArray(items) || !items.length || items.length > CHECK_BATCH_MAX) {
    return Response.json({ error: `Send 1 to ${CHECK_BATCH_MAX} items` }, { status: 400, headers });
  }

  // Each check's timeout starts when the check does, not while it waits.
  const results = new Array(items.length);
  let next = 0;
  await Promise.all(
    Array.from({ length: Math.min(CHECK_CONCURRENCY, items.length) }, async () => {
      while (next < items.length) {
        const i = next++;
        results[i] = await checkStream(items[i]);
      }
    })
  );
  headers.set('Cache-Control', 'no-store');
  return Response.json({ results }, { headers });
}

// Web pages, scripts and data are never needed to play a stream. Refusing
// them keeps the proxy from being usable as a general web proxy.
const WEB_CONTENT = /^(?:text\/html|application\/xhtml\+xml|application\/(?:json|javascript|ecmascript|x-javascript)|text\/(?:javascript|css)|image\/svg\+xml)/i;

// Per-visitor request limit (Workers rate limiting binding, see wrangler.jsonc).
async function overLimit(request, env) {
  if (!env.LIMITER) return false;
  try {
    const { success } = await env.LIMITER.limit({ key: request.headers.get('CF-Connecting-IP') || 'unknown' });
    return !success;
  } catch {
    return false;
  }
}

function tooManyRequests(allowedOrigin) {
  const headers = corsHeaders(allowedOrigin);
  headers.set('Retry-After', '10');
  return new Response('Too many requests', { status: 429, headers });
}

export default {
  async fetch(request, env) {
    const allowedOrigin = getAllowedOrigin(request, env);

    if (request.method === 'OPTIONS') {
      if (!allowedOrigin) {
        return new Response('Forbidden', { status: 403 });
      }
      return new Response(null, { status: 204, headers: corsHeaders(allowedOrigin) });
    }

    const reqUrl = new URL(request.url);

    // Batch availability check. A text/plain POST needs no CORS preflight.
    if (request.method === 'POST' && reqUrl.searchParams.get('check') === '1') {
      if (!allowedOrigin) return new Response('Origin not allowed', { status: 403 });
      if (await overLimit(request, env)) return tooManyRequests(allowedOrigin);
      return handleCheck(request, allowedOrigin);
    }

    if (request.method !== 'GET' && request.method !== 'HEAD') {
      return new Response('Method not allowed', { status: 405, headers: corsHeaders(allowedOrigin) });
    }
    const target = reqUrl.searchParams.get('url');

    if (!target) {
      return Response.json(
        { ok: true, service: 'cone-proxy' },
        { status: 200, headers: corsHeaders(allowedOrigin || '*') }
      );
    }

    if (!allowedOrigin) {
      return new Response('Origin not allowed', { status: 403 });
    }

    if (await overLimit(request, env)) return tooManyRequests(allowedOrigin);

    let parsedTarget;
    try {
      parsedTarget = new URL(target);
    } catch {
      return new Response('Invalid url parameter', { status: 400, headers: corsHeaders(allowedOrigin) });
    }

    if (!['http:', 'https:'].includes(parsedTarget.protocol) || isPrivateHost(parsedTarget.hostname)) {
      return new Response('Target URL not allowed', { status: 400, headers: corsHeaders(allowedOrigin) });
    }

    // hls.js adds Low-Latency HLS delivery directives to the proxy URL;
    // pass them on to the origin.
    for (const [name, value] of reqUrl.searchParams) {
      if (name.startsWith('_HLS_')) parsedTarget.searchParams.set(name, value);
    }

    const headerOptions = { ref: reqUrl.searchParams.get('ref'), ua: reqUrl.searchParams.get('ua') };
    const range = request.headers.get('Range');

    let upstream;
    try {
      upstream = await fetchStream(parsedTarget, request.method, headerOptions, range);
    } catch (err) {
      console.error(JSON.stringify({ event: 'upstream_fetch_error', host: parsedTarget.hostname, error: String(err) }));
      return new Response('Upstream stream unreachable', { status: 502, headers: corsHeaders(allowedOrigin) });
    }

    const contentType = upstream.headers.get('Content-Type') || 'application/octet-stream';
    const contentLength = Number(upstream.headers.get('Content-Length') || '0');
    const outHeaders = corsHeaders(allowedOrigin);
    outHeaders.set('Content-Type', contentType);
    outHeaders.set('Cache-Control', 'no-store');

    const acceptRanges = upstream.headers.get('Accept-Ranges');
    if (acceptRanges) outHeaders.set('Accept-Ranges', acceptRanges);
    const contentRange = upstream.headers.get('Content-Range');
    if (contentRange) outHeaders.set('Content-Range', contentRange);

    let body = upstream.body;
    const webContent = WEB_CONTENT.test(contentType);
    let isPlaylist = false;

    // Look at the first bytes when the type doesn't settle what this is.
    if (request.method === 'GET' && !range && body && (webContent || isM3u8(upstream.url, contentType) || !isClearlyMedia(contentType))) {
      const sniffed = await sniffPlaylist(body);
      body = sniffed.stream;
      isPlaylist = sniffed.isPlaylist;
    }

    if (webContent && !isPlaylist) {
      body?.cancel().catch(() => {});
      const ok = upstream.status >= 200 && upstream.status < 300;
      return new Response(ok ? 'Not a media stream' : null, { status: ok ? 415 : upstream.status, headers: outHeaders });
    }

    const mayRewrite =
      isPlaylist &&
      reqUrl.searchParams.get('raw') !== '1' &&
      upstream.status >= 200 && upstream.status < 300 &&
      contentLength <= MAX_PLAYLIST_BYTES;

    if (mayRewrite) {
      const text = await readText(body, MAX_PLAYLIST_BYTES);
      if (text === null) {
        return new Response('Playlist too large', { status: 502, headers: outHeaders });
      }
      const proxyBase = `${reqUrl.origin}${reqUrl.pathname}`;
      const rewritten = rewritePlaylist(text, upstream.url, proxyBase, headerSuffix(upstream.options));
      outHeaders.set('Content-Type', 'application/vnd.apple.mpegurl; charset=utf-8');
      return new Response(rewritten, { status: upstream.status, headers: outHeaders });
    }

    if (contentLength > 0) {
      outHeaders.set('Content-Length', String(contentLength));
    }

    const nullBodyStatus = [101, 204, 205, 304].includes(upstream.status);
    return new Response(request.method === 'HEAD' || nullBodyStatus ? null : body, {
      status: upstream.status,
      headers: outHeaders,
    });
  },
};
