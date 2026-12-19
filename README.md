<h1><img src="cone.svg" width="40" height="40" alt="" align="top"> Cone</h1>

**Your playlist. Your player.** Cone is a private M3U and IPTV player that runs entirely in the browser. It is one HTML file: no build step, no account and no server of its own.

**▶ Try it now: [cone.htmlhost.co](https://cone.htmlhost.co)** · **📱 Android APK: [GitHub Releases](https://github.com/yuyuwp/cone/releases)**

## Android app

Cone has an official native Android app in [`android/`](android/) built with Kotlin, Jetpack Compose, and AndroidX Media3 (ExoPlayer):

- Direct HLS, DASH, MPEG-TS, and MP4 playback with custom `Referer`/`User-Agent` header support and no browser CORS limits.
- Import M3U/M3U8 playlists from URL (including a one-tap `iptv-org` shortcut), local files, pasted text, or single stream URLs, and export M3U backups.
- Live-edge status pill (orange when live, gray `Go live` when behind with lag readout), quality track selector, Picture-in-Picture, and fullscreen landscape mode.
- Download the latest APK from [GitHub Releases](https://github.com/yuyuwp/cone/releases), or build locally:

```sh
cd android
./gradlew assembleRelease
```

## Features

- Import playlists by uploading an M3U, pasting its text or opening a playlist URL. Channel names, groups and logos are read automatically.
- Play HLS streams (via [hls.js](https://github.com/video-dev/hls.js)) and any video or audio format your browser supports, with quality selection and DVR seeking on live streams.
- Favorites, watch history, search and filters, and resume where you left off.
- Before you press play, a recent frame from the selected channel.
- Picture in picture, full screen with auto-hiding controls, and keyboard shortcuts (press `?`).
- Everything stays in your browser (IndexedDB). Export an M3U backup at any time.
- An optional stream proxy (a Cloudflare Worker, in [`proxy/`](proxy/)) for streams a browser can't play directly.

## Get channels

Beyond the starter channels, you can load the [iptv-org](https://github.com/iptv-org/iptv) playlist, a community-maintained list of publicly available channels from around the world. Copy its address, then paste it into **Open playlist → Playlist URL**:

```
https://iptv-org.github.io/iptv/index.m3u
```

Many of its channels use plain HTTP and play only through a [stream proxy](#set-up-your-own-stream-proxy-optional).

## Run it locally

Cone needs to be served over HTTP, not opened as a `file://` page. From this folder:

```sh
npx serve .
# or
python3 -m http.server 8000
```

Then open the address it prints, such as http://localhost:3000 or http://localhost:8000.

## Host your own player

Upload `index.html` and the `logos/` folder to any static host. There is nothing to build.

- **GitHub Pages:** fork this repo, then go to **Settings → Pages**. Under **Build and deployment**, set the source to *Deploy from a branch*, then choose `main` and `/ (root)`. Your player appears at `https://<you>.github.io/cone/`.
- **Cloudflare Pages, Netlify, Vercel, htmlhost** and similar hosts: deploy the folder as a static site, with no build command and the root as the output directory.

Serve it over HTTPS. The player works without a proxy. Streams that already allow browser playback, including every starter channel, play directly.

## Set up your own stream proxy (optional)

This copy of Cone has **no proxy configured**. Your browser blocks some streams, and the proxy plays them by fetching them for you. It is needed for streams that:

- use plain `http://` while your player is on `https://`;
- don't send CORS headers;
- need a particular `Referer` or `User-Agent`, from an M3U's `#EXTVLCOPT:http-referrer` and `http-user-agent` lines.

It also runs the channel availability checks that mark offline channels in the list.

The proxy is a [Cloudflare Worker](https://developers.cloudflare.com/workers/). It fits easily within the free plan.

1. **Create a free [Cloudflare account](https://dash.cloudflare.com/sign-up)** if you don't have one, and install [Node.js](https://nodejs.org/) 18 or later.

2. **Allow your player's address.** In [`proxy/wrangler.jsonc`](proxy/wrangler.jsonc), replace `https://your-player.example.com` with the address your player is served from (its origin, with no path and no trailing slash). Add more addresses after it, separated by commas, with no spaces. `http://localhost` and `http://127.0.0.1` are already allowed on any port, for local testing.

   ```jsonc
   "ALLOWED_ORIGINS": "https://you.github.io,http://localhost,http://127.0.0.1"
   ```

3. **Deploy the Worker:**

   ```sh
   cd proxy
   npx wrangler login
   npx wrangler deploy
   ```

   Wrangler prints the Worker's address, for example `https://cone-proxy.your-account.workers.dev`.

4. **Check it.** Open that address in your browser. It should answer `{"ok":true,"service":"cone-proxy"}`.

5. **Connect the player.** Use one of these two ways:
   - **For everyone who uses your player:** set the address in `index.html`, then redeploy the page.

     ```js
     const DEFAULT_PROXY_URL = 'https://cone-proxy.your-account.workers.dev';
     ```

   - **Just for you:** in the player, open **Settings → Stream proxy** and paste the address into **Worker URL**.

   **Proxy mode** in Settings has three choices:
   - **Auto:** only HTTP streams, and streams that fail directly, go through the proxy.
   - **Always:** every stream goes through the proxy.
   - **Off:** nothing does.

### What the proxy protects against

- **Unknown sites:** it only serves sites listed in `ALLOWED_ORIGINS`, so other websites can't use your Worker.
- **Your own network:** it refuses private and local network addresses.
- **General web browsing:** it refuses web pages, scripts and JSON, so it can't be used as an all-purpose web proxy.
- **Heavy use:** it limits each visitor to 600 requests a minute. One viewer uses about 20–60. Change the number in `wrangler.jsonc`. If your account doesn't support the rate-limit binding, remove the `ratelimits` block; the proxy then runs without a limit.
- **Old versions:** preview URLs are turned off, so old versions can't be reached and used to get around newer protections.
- **Changed playlists:** it rewrites HLS playlists so that every segment also comes through the proxy.

Your Worker relays whatever streams your users open through it. **Only relay streams you have the right to watch and pass on.**

## The starter collection

New visitors get a starter collection. It holds:

- free live channels that broadcasters stream publicly on their own websites;
- the Unified Streaming *Tears of Steel* live test loop;
- two Creative Commons videos.

These channels always play **directly** from the broadcaster and never go through the proxy. To change them, edit `STARTER` in `index.html`, and raise its `rev` so returning visitors get the new list.

If you add channels, follow the same rules:

- use the broadcaster's own official HTTPS stream;
- use only streams that allow browser playback (CORS) and aren't geo-blocked;
- don't fake headers;
- don't use restreams or channel feeds taken from other apps or services.

## License

The code is released under the [MIT License](LICENSE).

The MIT License doesn't cover the channel names, logos and programmes; they belong to their owners. The logos in `logos/` are included only to identify each channel. Big Buck Bunny and Tears of Steel are © Blender Foundation, licensed CC BY 3.0. "A moment in bloom" is a CC0 clip from MDN Web Docs.

Cone is an independent player inspired by classic desktop media players. It is not affiliated with VideoLAN or with any of the broadcasters listed.
