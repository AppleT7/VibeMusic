// VibeMusic multi-source discovery API.
// Public metadata only. Playback/download are returned only when the source provides
// a usable public stream or explicit download permission. No YouTube audio extraction.
const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Vary": "Origin"
};
const JSON_HEADERS = { ...CORS, "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" };
const RATE = new Map<string, number[]>();
let cachedSoundCloudClientId = "";
let soundCloudClientIdExpiresAt = 0;

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), { status, headers: JSON_HEADERS });
}
function clean(value: unknown, max = 180): string {
  return String(value ?? "").replace(/[\u0000-\u001f]/g, " ").replace(/\s+/g, " ").trim().slice(0, max);
}
function norm(value: unknown): string {
  return clean(value, 220).toLocaleLowerCase("ru").replace(/\([^)]*\)|\[[^\]]*\]/g, " ")
    .replace(/[^a-zа-яё0-9]+/gi, " ").replace(/\s+/g, " ").trim();
}
function parseDuration(value: unknown): number {
  const match = /^(\d{1,2}:)?\d{1,2}:\d{2}$/.exec(String(value ?? "").trim());
  if (!match) return 0;
  const parts = String(value).split(":").map(Number);
  return parts.length === 3 ? (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000
    : (parts[0] * 60 + parts[1]) * 1000;
}
async function request(url: string, init: RequestInit = {}, timeoutMs = 6500): Promise<Response> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...init, signal: controller.signal, redirect: "follow" });
  } finally {
    clearTimeout(timer);
  }
}
async function getText(url: string, headers: Record<string, string> = {}, timeoutMs = 6500): Promise<string> {
  const response = await request(url, { headers }, timeoutMs);
  if (!response.ok) throw new Error("HTTP " + response.status);
  return await response.text();
}
async function getJson(url: string, headers: Record<string, string> = {}, timeoutMs = 6500): Promise<any> {
  const response = await request(url, { headers }, timeoutMs);
  if (!response.ok) throw new Error("HTTP " + response.status);
  return await response.json();
}
function walkKey(value: any, key: string, out: any[] = [], depth = 0): any[] {
  if (!value || depth > 24) return out;
  if (Array.isArray(value)) {
    for (const item of value) walkKey(item, key, out, depth + 1);
    return out;
  }
  if (typeof value !== "object") return out;
  if (Object.prototype.hasOwnProperty.call(value, key)) out.push(value[key]);
  for (const child of Object.values(value)) walkKey(child, key, out, depth + 1);
  return out;
}
function columnText(renderer: any, index: number): string {
  const runs = renderer?.flexColumns?.[index]?.musicResponsiveListItemFlexColumnRenderer?.text?.runs;
  return Array.isArray(runs) ? runs.map((r: any) => clean(r?.text, 180)).join("").trim() : "";
}
function bestThumb(value: any): string {
  const list = value?.thumbnail?.musicThumbnailRenderer?.thumbnail?.thumbnails
    ?? value?.thumbnail?.thumbnails ?? [];
  if (!Array.isArray(list) || !list.length) return "";
  const best = list.reduce((a: any, b: any) => (Number(b?.width || 0) >= Number(a?.width || 0) ? b : a), list[0]);
  return clean(best?.url, 1000).replace(/w\d+-h\d+/g, "w544-h544");
}
function sourceResult(input: Record<string, unknown>) {
  return {
    id: clean(input.id, 300),
    title: clean(input.title, 180),
    artist: clean(input.artist, 180),
    album: clean(input.album, 180),
    durationMs: Math.max(0, Number(input.durationMs) || 0),
    artworkUrl: clean(input.artworkUrl, 1200),
    streamUrl: clean(input.streamUrl, 2000),
    webpageUrl: clean(input.webpageUrl, 1500),
    source: clean(input.source, 60),
    provider: clean(input.provider, 32),
    providerTrackId: clean(input.providerTrackId, 512),
    isPreview: input.isPreview === true,
    canDownload: input.canDownload === true && typeof input.downloadUrl === "string" && /^https:\/\//i.test(input.downloadUrl),
    downloadUrl: input.canDownload === true ? clean(input.downloadUrl, 2000) : ""
  };
}
async function searchItunes(query: string): Promise<any[]> {
  const url = "https://itunes.apple.com/search?term=" + encodeURIComponent(query) + "&media=music&entity=song&limit=20";
  const data = await getJson(url);
  return (Array.isArray(data?.results) ? data.results : []).map((r: any) => {
    const id = String(r?.trackId ?? "");
    return sourceResult({
      id: "itunes:" + (id || r?.previewUrl || clean(r?.trackName)), providerTrackId: id,
      title: r?.trackName, artist: r?.artistName, album: r?.collectionName,
      durationMs: r?.trackTimeMillis, artworkUrl: String(r?.artworkUrl100 ?? "").replace("100x100", "400x400"),
      streamUrl: r?.previewUrl, webpageUrl: r?.trackViewUrl, source: "iTunes · превью 30 сек",
      provider: "itunes", isPreview: true, canDownload: false
    });
  }).filter((t: any) => t.title && t.artist);
}
function parseYtm(raw: any): any[] {
  const renderers = walkKey(raw, "musicResponsiveListItemRenderer");
  const out: any[] = [];
  for (const renderer of renderers) {
    const videoId = clean(renderer?.playlistItemData?.videoId
      ?? renderer?.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint?.videoId, 80);
    const title = columnText(renderer, 0);
    const meta = columnText(renderer, 1);
    if (!videoId || !title) continue;
    const parts = meta.split("•").map((x: string) => x.trim()).filter(Boolean);
    const duration = parts.find((x: string) => /^\d{1,2}:\d{2}(:\d{2})?$/.test(x)) || "";
    const others = parts.filter((x: string) => x !== duration && !/^(song|track|video|трек|видео)$/i.test(x));
    out.push(sourceResult({
      id: "ytm:" + videoId, providerTrackId: videoId, title, artist: others[0] || "YouTube Music", album: others[1] || "",
      durationMs: parseDuration(duration), artworkUrl: bestThumb(renderer),
      webpageUrl: "https://music.youtube.com/watch?v=" + encodeURIComponent(videoId),
      source: "YouTube Music", provider: "youtube_music", isPreview: false, canDownload: false
    }));
  }
  return out;
}
async function searchYouTubeMusic(query: string): Promise<any[]> {
  const body = {
    context: { client: { clientName: "WEB_REMIX", clientVersion: "1.20241201.01.00", hl: "ru", gl: "US" } },
    query,
    params: "EgWKAQIIAWoKEAMQBBAJEAoQBQ=="
  };
  const response = await request("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", {
    method: "POST",
    headers: {
      "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131 Safari/537.36",
      "Content-Type": "application/json",
      "Origin": "https://music.youtube.com",
      "Referer": "https://music.youtube.com/"
    },
    body: JSON.stringify(body)
  });
  if (!response.ok) throw new Error("YouTube Music HTTP " + response.status);
  let items = parseYtm(await response.json());
  if (!items.length) {
    const fallback = { ...body, params: undefined };
    const again = await request("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", {
      method: "POST", headers: {
        "User-Agent": "Mozilla/5.0", "Content-Type": "application/json",
        "Origin": "https://music.youtube.com", "Referer": "https://music.youtube.com/"
      }, body: JSON.stringify(fallback)
    });
    if (again.ok) items = parseYtm(await again.json());
  }
  return items;
}
function parseYoutube(raw: any): any[] {
  const renderers = walkKey(raw, "videoRenderer");
  const out: any[] = [];
  for (const r of renderers) {
    const id = clean(r?.videoId, 80);
    const title = clean(r?.title?.runs?.map((x: any) => x?.text).join("") ?? r?.title?.simpleText, 180);
    const artist = clean(r?.ownerText?.runs?.map((x: any) => x?.text).join("") ?? r?.ownerText?.simpleText, 180);
    if (!id || !title) continue;
    const durationText = clean(r?.lengthText?.simpleText, 20);
    const thumbs = r?.thumbnail?.thumbnails;
    const thumb = Array.isArray(thumbs) && thumbs.length ? clean(thumbs[thumbs.length - 1]?.url, 1000) : "";
    const durationMs = parseDuration(durationText);
    if (durationMs > 20 * 60 * 1000) continue;
    out.push(sourceResult({
      id: "youtube:" + id, providerTrackId: id, title, artist: artist || "YouTube", durationMs, artworkUrl: thumb,
      webpageUrl: "https://www.youtube.com/watch?v=" + encodeURIComponent(id),
      source: "YouTube · открыть видео", provider: "youtube", isPreview: false, canDownload: false
    }));
  }
  return out;
}
async function searchYoutube(query: string): Promise<any[]> {
  const body = { context: { client: { clientName: "WEB", clientVersion: "2.20241201.00.00", hl: "ru", gl: "US" } }, query };
  const response = await request("https://www.youtube.com/youtubei/v1/search?prettyPrint=false", {
    method: "POST", headers: { "User-Agent": "Mozilla/5.0", "Content-Type": "application/json" }, body: JSON.stringify(body)
  });
  if (!response.ok) throw new Error("YouTube HTTP " + response.status);
  return parseYoutube(await response.json());
}
async function getSoundCloudClientId(): Promise<string> {
  if (cachedSoundCloudClientId && Date.now() < soundCloudClientIdExpiresAt) return cachedSoundCloudClientId;
  const html = await getText("https://soundcloud.com/", { "User-Agent": "Mozilla/5.0" }, 5000);
  const scripts = [...html.matchAll(/src=["'](https:\/\/a-v2\.sndcdn\.com\/assets\/[^"']+\.js)["']/g)]
    .map((m) => m[1]).reverse().slice(0, 5);
  const assets = await Promise.all(scripts.map((url) =>
    getText(url, { "User-Agent": "Mozilla/5.0" }, 4000).catch(() => "")
  ));
  for (const js of assets) {
    const match = /client_id\s*[:=]\s*["']([a-z0-9]{32})["']/i.exec(js);
    if (match?.[1]) {
      cachedSoundCloudClientId = match[1];
      soundCloudClientIdExpiresAt = Date.now() + 6 * 60 * 60 * 1000;
      return cachedSoundCloudClientId;
    }
  }
  throw new Error("SoundCloud public search token is unavailable");
}
async function searchSoundCloud(query: string): Promise<any[]> {
  const clientId = await getSoundCloudClientId();
  const url = "https://api-v2.soundcloud.com/search/tracks?q=" + encodeURIComponent(query) + "&client_id=" + encodeURIComponent(clientId) + "&limit=18";
  const data = await getJson(url, { "User-Agent": "Mozilla/5.0" });
  const list = Array.isArray(data?.collection) ? data.collection : [];
  const out: any[] = [];
  for (const item of list) {
    const id = Number(item?.id || 0);
    const titleRaw = clean(item?.title, 220);
    if (!id || !titleRaw) continue;
    const policy = clean(item?.policy, 40).toUpperCase();
    const monetization = clean(item?.monetization_model, 40).toUpperCase();
    const duration = Number(item?.duration || 0);
    const fullDuration = Number(item?.full_duration || duration);
    if (policy === "SNIP" || monetization === "SUB_HIGH_TIER" || (duration > 0 && fullDuration > duration + 15000)) continue;
    const user = item?.user || {};
    const artist = clean(user?.username, 180) || "SoundCloud";
    const artistPrefix = artist.toLocaleLowerCase("ru") + " - ";
    const displayTitle = titleRaw.toLocaleLowerCase("ru").startsWith(artistPrefix)
      ? titleRaw.slice(artistPrefix.length).trim() : titleRaw;
    const transcodings = item?.media?.transcodings;
    let streamUrl = "";
    // Resolve only the first few visible results; do not make a search fan out
    // into dozens of media requests. Every source page remains available below.
    if (Array.isArray(transcodings) && out.length < 6) {
      const candidates = transcodings.filter((t: any) =>
        !t?.snipped && t?.url && !String(t.url).includes("/preview/")
      ).sort((a: any, b: any) => {
        const aProg = a?.format?.protocol === "progressive" ? 0 : 1;
        const bProg = b?.format?.protocol === "progressive" ? 0 : 1;
        return aProg - bProg;
      }).slice(0, 2);
      const resolved = await Promise.all(candidates.map(async (tr: any) => {
        try {
          const endpoint = String(tr.url) + (String(tr.url).includes("?") ? "&" : "?") + "client_id=" + encodeURIComponent(clientId);
          const transcode = await getJson(endpoint, { "User-Agent": "Mozilla/5.0" }, 3500);
          const candidate = clean(transcode?.url, 2000);
          return /^https:\/\//i.test(candidate) ? candidate : "";
        } catch { return ""; }
      }));
      streamUrl = resolved.find(Boolean) || "";
    }
    const permalink = clean(item?.permalink_url, 1500);
    const rawDownloadUrl = clean(item?.download_url, 2000);
    const downloadable = item?.downloadable === true && /^https:\/\//i.test(rawDownloadUrl);
    const downloadUrl = downloadable
      ? rawDownloadUrl + (rawDownloadUrl.includes("?") ? "&" : "?") + "client_id=" + encodeURIComponent(clientId)
      : "";
    out.push(sourceResult({
      id: "sc:" + id, providerTrackId: String(id), title: displayTitle || titleRaw, artist, durationMs: duration,
      artworkUrl: clean(item?.artwork_url || user?.avatar_url, 1200).replace("-large.", "-t500x500."),
      streamUrl, webpageUrl: permalink, source: "SoundCloud · " + artist,
      provider: "soundcloud", isPreview: false,
      canDownload: downloadable, downloadUrl
    }));
  }
  return out;
}
async function resolveSoundCloudTrack(trackId: string): Promise<any> {
  if (!/^\d{1,20}$/.test(trackId)) throw new Error("Некорректный ID SoundCloud");
  const clientId = await getSoundCloudClientId();
  const item = await getJson("https://api-v2.soundcloud.com/tracks/" + encodeURIComponent(trackId) + "?client_id=" + encodeURIComponent(clientId), { "User-Agent": "Mozilla/5.0" });
  const titleRaw = clean(item?.title, 220);
  const artist = clean(item?.user?.username, 180) || "SoundCloud";
  if (!titleRaw) throw new Error("SoundCloud не вернул название трека");
  const prefix = artist.toLocaleLowerCase("ru") + " - ";
  const title = titleRaw.toLocaleLowerCase("ru").startsWith(prefix) ? titleRaw.slice(prefix.length).trim() : titleRaw;
  const durationMs = Number(item?.duration || 0);
  const fullDurationMs = Number(item?.full_duration || durationMs);
  if (String(item?.policy || "").toUpperCase() === "SNIP" || String(item?.monetization_model || "").toUpperCase() === "SUB_HIGH_TIER" || (durationMs > 0 && fullDurationMs > durationMs + 15000)) throw new Error("SoundCloud предоставляет только ограниченный фрагмент этого трека");
  const transcodings = Array.isArray(item?.media?.transcodings) ? item.media.transcodings : [];
  const candidates = transcodings.filter((t: any) => !t?.snipped && t?.url && t?.format?.protocol === "progressive" && !String(t.url).includes("/preview/")).slice(0, 4);
  const resolved = await Promise.all(candidates.map(async (tr: any) => {
    try {
      const endpoint = String(tr.url) + (String(tr.url).includes("?") ? "&" : "?") + "client_id=" + encodeURIComponent(clientId);
      const data = await getJson(endpoint, { "User-Agent": "Mozilla/5.0" }, 5000);
      const url = clean(data?.url, 2000);
      return /^https:/i.test(url) ? url : "";
    } catch { return ""; }
  }));
  const streamUrl = resolved.find(Boolean) || "";
  if (!streamUrl) throw new Error("SoundCloud не предоставил доступный поток для этого трека");
  const rawDownloadUrl = clean(item?.download_url, 2000);
  const canDownload = item?.downloadable === true && /^https:/i.test(rawDownloadUrl);
  const downloadUrl = canDownload ? rawDownloadUrl + (rawDownloadUrl.includes("?") ? "&" : "?") + "client_id=" + encodeURIComponent(clientId) : "";
  return { streamUrl, title, artist, durationMs, canDownload, downloadUrl, webpageUrl: clean(item?.permalink_url, 1500), artworkUrl: clean(item?.artwork_url || item?.user?.avatar_url, 1200).replace("-large.", "-t500x500.") };
}
function score(item: any, query: string): number {
  const q = norm(query);
  const title = norm(item.title), artist = norm(item.artist);
  let value = 0;
  if (!q) return 0;
  if (title === q || artist + " " + title === q || title + " " + artist === q) value += 160;
  if (title.includes(q)) value += 90;
  if (artist.includes(q)) value += 70;
  const words = q.split(" ").filter(Boolean);
  for (const word of words) {
    if (title.includes(word)) value += 18;
    if (artist.includes(word)) value += 16;
  }
  if (item.provider === "soundcloud" && item.streamUrl) value += 6;
  if (item.provider === "itunes") value -= 8;
  return value;
}
async function searchAll(query: string, provider: string): Promise<any> {
  const providers = ["youtube_music", "youtube", "soundcloud", "itunes"];
  const selected = provider === "all" ? providers : providers.includes(provider) ? [provider] : providers;
  const jobs: Promise<{provider: string; items: any[]; error: string}>[] = selected.map(async (name) => {
    try {
      let items: any[] = [];
      if (name === "youtube_music") items = await searchYouTubeMusic(query);
      if (name === "youtube") items = await searchYoutube(query);
      if (name === "soundcloud") items = await searchSoundCloud(query);
      if (name === "itunes") items = await searchItunes(query);
      return { provider: name, items, error: "" };
    } catch (error) {
      return { provider: name, items: [], error: clean((error as Error)?.message, 180) || "Источник временно недоступен" };
    }
  });
  const providerResults = await Promise.all(jobs);
  const results = providerResults.flatMap((p) => p.items)
    .filter((t) => t.title && t.artist)
    .sort((a, b) => score(b, query) - score(a, query))
    .slice(0, 50);
  return { results, providers: providerResults.map((p) => ({ id: p.provider, count: p.items.length, error: p.error })) };
}

const CHART_REGIONS: Record<string, string[]> = {
  "Мир": ["us", "gb"], "РФ": ["ru"], "Мир + РФ": ["ru", "us", "gb"],
  "США": ["us"], "Великобритания": ["gb"], "Германия": ["de"], "Казахстан": ["kz"]
};
async function yandexChart(): Promise<any[]> {
  const data = await getJson("https://api.music.yandex.net/landing3/chart", {
    "User-Agent": "Mozilla/5.0",
    "Accept-Language": "ru-RU,ru;q=0.9"
  });
  const tracks = data?.result?.chart?.tracks;
  if (!Array.isArray(tracks)) return [];
  return tracks.map((entry: any, index: number) => {
    const track = entry?.track || {};
    const artists = Array.isArray(track?.artists) ? track.artists.map((a: any) => clean(a?.name, 120)).filter(Boolean) : [];
    const cover = clean(track?.coverUri, 500);
    const album = Array.isArray(track?.albums) ? track.albums[0] : null;
    const trackId = clean(track?.id, 80);
    const albumId = clean(album?.id, 80);
    const webpageUrl = trackId && albumId
      ? "https://music.yandex.ru/album/" + encodeURIComponent(albumId) + "/track/" + encodeURIComponent(trackId)
      : "https://music.yandex.ru/search?text=" + encodeURIComponent((artists[0] || "") + " " + clean(track?.title, 180));
    return {
      rank: Number(entry?.chart?.position || index + 1), title: clean(track?.title, 180), artist: artists.join(", "),
      artworkUrl: cover ? "https://" + cover.replace("%%", "400x400") : "",
      source: "Яндекс Музыка", sourceCount: 1, sourceSummary: "Яндекс Музыка", provider: "yandex",
      streamUrl: "", webpageUrl, isPreview: false
    };
  }).filter((x: any) => x.title && x.artist);
}
async function appleChart(country: string): Promise<any[]> {
  const data = await getJson("https://rss.marketingtools.apple.com/api/v2/" + country + "/music/most-played/100/songs.json", { "User-Agent": "VibeMusic/1.0" });
  const items = data?.feed?.results;
  if (!Array.isArray(items)) return [];
  return items.map((item: any, index: number) => ({
    rank: index + 1, title: clean(item?.name, 180), artist: clean(item?.artistName, 180),
    artworkUrl: clean(item?.artworkUrl100, 1000).replace("100x100", "400x400"),
    source: "Apple Music · " + country.toUpperCase(), sourceCount: 1,
    sourceSummary: "Apple Music", provider: "apple", streamUrl: "", webpageUrl: clean(item?.url, 1200), isPreview: false
  })).filter((x: any) => x.title && x.artist);
}
async function spotifyGlobalChart(): Promise<any[]> {
  const data = await getJson("https://charts-spotify-com-service.spotify.com/public/v0/charts", { "User-Agent": "Mozilla/5.0" });
  const views = data?.chartEntryViewResponses;
  if (!Array.isArray(views)) return [];
  const entries = views.flatMap((x: any) => Array.isArray(x?.entries) ? x.entries : []);
  return entries.map((item: any, index: number) => {
    const tm = item?.trackMetadata || {};
    const artists = Array.isArray(tm?.artists) ? tm.artists.map((a: any) => clean(a?.name, 120)).filter(Boolean) : [];
    return {
      rank: Number(item?.chartEntryData?.currentRank || index + 1), title: clean(tm?.trackName, 180), artist: artists.join(", "),
      artworkUrl: clean(tm?.displayImageUri, 1000), source: "Spotify · Global",
      sourceCount: 1, sourceSummary: "Spotify", provider: "spotify", streamUrl: "",
      webpageUrl: clean(tm?.trackUri, 1200).replace(/^spotify:track:([A-Za-z0-9]+)$/, "https://open.spotify.com/track/$1"), isPreview: false
    };
  }).filter((x: any) => x.title && x.artist);
}
async function deezerChart(): Promise<any[]> {
  const data = await getJson("https://api.deezer.com/chart/0/tracks?limit=100&index=0", { "User-Agent": "Mozilla/5.0" });
  const items = data?.data ?? data?.tracks?.data;
  if (!Array.isArray(items)) return [];
  return items.map((item: any, index: number) => ({
    rank: index + 1, title: clean(item?.title, 180), artist: clean(item?.artist?.name, 180),
    artworkUrl: clean(item?.album?.cover_big || item?.album?.cover_medium, 1000),
    source: "Deezer", sourceCount: 1, sourceSummary: "Deezer", provider: "deezer",
    streamUrl: "", webpageUrl: clean(item?.link, 1200), isPreview: false
  })).filter((x: any) => x.title && x.artist);
}
async function kworbChart(country: string, label: string): Promise<any[]> {
  const html = await getText("https://kworb.net/spotify/country/" + country + "_daily.html", {
    "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/131 Safari/537.36"
  });
  const table = /<tbody>([\s\S]*?)<\/tbody>/i.exec(html)?.[1] || html;
  const rows = table.match(/<tr[^>]*>[\s\S]*?<\/tr>/gi) || [];
  const strip = (s: string) => clean(s.replace(/<[^>]+>/g, "").replace(/&amp;/g, "&").replace(/&#0?39;/g, "'"), 180);
  return rows.slice(0, 100).map((row, i) => {
    const cells = [...row.matchAll(/<td[^>]*>([\s\S]*?)<\/td>/gi)].map((m) => m[1]);
    const links = [...(cells[2] || "").matchAll(/<a[^>]*>([\s\S]*?)<\/a>/gi)].map((m) => strip(m[1]));
    return {
      rank: Number(strip(cells[0] || "")) || i + 1, artist: links[0] || "", title: links[1] || "",
      artworkUrl: "", source: label, sourceCount: 1, sourceSummary: label, provider: "spotify",
      streamUrl: "", webpageUrl: "https://open.spotify.com/search/" + encodeURIComponent((links[0] || "") + " " + (links[1] || "")), isPreview: false
    };
  }).filter((x: any) => x.title && x.artist);
}
function chartKey(item: any): string {
  return norm(item.title) + "|" + norm(item.artist).split(" ").slice(0, 2).join(" ");
}
async function loadCharts(region: string, platform: string): Promise<any> {
  const countries = CHART_REGIONS[region] || ["us"];
  const tasks: Promise<any[]>[] = [];
  if (platform === "yandex" || (platform === "all" && region !== "Мир" && region !== "США" && region !== "Великобритания" && region !== "Германия" && region !== "Казахстан")) {
    tasks.push(yandexChart());
  }
  if (platform === "all" || platform === "apple") {
    for (const country of countries) tasks.push(appleChart(country));
  }
  if (platform === "all" || platform === "spotify") {
    if (region === "РФ" || region === "Мир + РФ") {
      tasks.push(kworbChart("kz", "Spotify СНГ · Казахстан"));
      tasks.push(kworbChart("by", "Spotify СНГ · Беларусь"));
    } else {
      for (const country of countries) {
        tasks.push(kworbChart(country, "Spotify · " + country.toUpperCase()));
      }
    }
    if (region === "Мир" || region === "Мир + РФ") tasks.push(spotifyGlobalChart());
  }
  if (platform === "all" || platform === "deezer") tasks.push(deezerChart());

  const names = ["yandex", "apple", "spotify", "deezer"];
  const providers = await Promise.all(tasks.map(async (task, i) => {
    try { return { items: await task, error: "" }; }
    catch (error) { return { items: [], error: clean((error as Error)?.message, 160) || "Источник недоступен" }; }
  }));
  let raw = providers.flatMap((x) => x.items);
  if (!raw.length && platform === "yandex") {
    try {
      const ruFallback = await appleChart("ru");
      if (ruFallback.length) raw = ruFallback;
    } catch (_) {}
  }
  if (!raw.length) throw new Error("Пока не удалось получить чарты выбранной площадки. Попробуйте другой источник или регион.");
  if (platform !== "all") {
    const filtered = raw.sort((a, b) => a.rank - b.rank);
    return { items: filtered.map((x, i) => ({ ...x, rank: i + 1 })), providers: providers.map((p, i) => ({ id: platform, count: p.items.length, error: p.error })) };
  }
  const groups = new Map<string, any[]>();
  for (const item of raw) {
    const key = chartKey(item);
    const list = groups.get(key) || [];
    list.push(item);
    groups.set(key, list);
  }
  const aggregated = [...groups.values()].map((group) => {
    const best = group.reduce((a, b) => a.rank <= b.rank ? a : b);
    const sources = [...new Set(group.map((x) => x.source))];
    const average = group.reduce((sum, x) => sum + x.rank, 0) / group.length;
    return {
      ...best, rank: 0, averageRank: average, sourceCount: sources.length,
      sourceSummary: sources.join(" • "), source: sources.join(" • "), streamUrl: "", isPreview: false
    };
  }).sort((a, b) => (a.averageRank - b.averageRank) - ((b.sourceCount - a.sourceCount) * 2));
  aggregated.forEach((item, index) => item.rank = index + 1);
  return { items: aggregated.slice(0, 100), providers: providers.map((p, i) => ({ id: "provider-" + i, count: p.items.length, error: p.error })) };
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS });
  if (req.method !== "POST") return json({ error: "POST required" }, 405);
  const forwarded = req.headers.get("cf-connecting-ip")?.trim()
    || req.headers.get("x-real-ip")?.trim()
    || req.headers.get("x-forwarded-for")?.split(",")[0]?.trim()
    || "unknown";
  const now = Date.now();
  const recent = (RATE.get(forwarded) || []).filter((ts) => now - ts < 60_000);
  if (recent.length >= 60) return json({ error: "Слишком много запросов. Подождите минуту." }, 429);
  recent.push(now);
  RATE.set(forwarded, recent);
  if (RATE.size > 2000) {
    for (const [key, timestamps] of RATE) {
      const active = timestamps.filter((ts) => now - ts < 60_000);
      if (active.length) RATE.set(key, active);
      else RATE.delete(key);
    }
  }
  try {
    const body = await req.json();
    const action = clean(body?.action, 24);
    if (action === "search") {
      const query = clean(body?.query, 120);
      if (!query || query.length < 2) return json({ error: "Введите минимум два символа." }, 400);
      const provider = clean(body?.provider || "all", 32);
      const result = await searchAll(query, provider);
      return json({ ...result, query });
    }
    if (action === "resolve") {
      const provider = clean(body?.provider, 32);
      const trackId = clean(body?.trackId, 32);
      if (provider !== "soundcloud") return json({ error: "Для этого источника нет прямого потока." }, 400);
      if (!trackId) return json({ error: "Не указан ID трека." }, 400);
      return json(await resolveSoundCloudTrack(trackId));
    }
    if (action === "charts") {
      const region = clean(body?.region || "Мир", 32);
      const platform = clean(body?.platform || "all", 24);
      const result = await loadCharts(region, platform);
      return json({ ...result, region, platform });
    }
    return json({ error: "Неизвестное действие" }, 400);
  } catch (error) {
    return json({ error: clean((error as Error)?.message, 240) || "Ошибка сервера поиска" }, 502);
  }
});
