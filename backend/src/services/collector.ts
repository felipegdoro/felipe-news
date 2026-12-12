import crypto from "crypto";
import { XMLParser } from "fast-xml-parser";
import {
  DEFAULT_RSS_SOURCES,
  FRESHNESS_HOURS,
  TabKey,
  UserConfigInput,
} from "../config/sources";
import { areDuplicates, canonicalizeUrl } from "./dedup";
import { stripHtmlQuoteAware } from "./htmlCleaner";
import { generateOwnSummaryPtBr } from "./summarizer";
import { cleanupExpiredAudios, ensureArticleAudio, getAudioPublicUrl } from "./audioPipeline";

export interface StoredArticle {
  slug: string;
  title: string;
  summary: string;
  sourceName: string;
  sourceUrl: string;
  dateLabel: string;
  originBadge?: string;
  isFavoriteTeam?: boolean;
  audioUrl: string | null;
  audioStatus: "ready" | "generating" | "failed";
  publishedAtIso: string;
  sectionOrigin: TabKey;
}

export interface StoredVideo {
  id: string;
  title: string;
  channelName: string;
  thumbnailUrl: string;
  youtubeUrl: string;
  isShort: boolean;
  publishedAtIso: string;
}

export interface StoredSection {
  tab: TabKey;
  updatedLabel: string;
  articles: StoredArticle[];
  teamArticles: StoredArticle[];
  videos: StoredVideo[];
  shorts: StoredVideo[];
}

const xmlParser = new XMLParser({ ignoreAttributes: false, attributeNamePrefix: "@_" });
const sectionCache = new Map<string, StoredSection>();
const inFlightSections = new Map<string, Promise<StoredSection>>();

function getSaoPauloParts(date: Date) {
  const fmt = new Intl.DateTimeFormat("pt-BR", {
    timeZone: "America/Sao_Paulo",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  });
  return Object.fromEntries(fmt.formatToParts(date).map((p) => [p.type, p.value]));
}

export function formatUpdatedLabelSp(date = new Date()): string {
  const p = getSaoPauloParts(date);
  return `Última atualização: hoje · ${p.day}/${p.month} às ${p.hour}:${p.minute}`;
}

function formatArticleDateLabelSp(published: Date): string {
  const nowP = getSaoPauloParts(new Date());
  const pubP = getSaoPauloParts(published);
  const nowKey = `${nowP.year}-${nowP.month}-${nowP.day}`;
  const pubKey = `${pubP.year}-${pubP.month}-${pubP.day}`;
  const yestP = getSaoPauloParts(new Date(Date.now() - 24 * 3600 * 1000));
  const yestKey = `${yestP.year}-${yestP.month}-${yestP.day}`;

  if (pubKey === nowKey) return `hoje · ${pubP.day}/${pubP.month}`;
  if (pubKey === yestKey) return `ontem · ${pubP.day}/${pubP.month}`;
  return `${pubP.day}/${pubP.month}`;
}

function isWithinFreshnessSp(published: Date, maxHours: number): boolean {
  const daysAllowed = Math.floor(maxHours / 24);
  const nowSp = new Date(new Date().toLocaleString("en-US", { timeZone: "America/Sao_Paulo" }));
  const cutoff = new Date(nowSp);
  cutoff.setHours(0, 0, 0, 0);
  cutoff.setDate(cutoff.getDate() - (daysAllowed - 1));

  const pubSp = new Date(published.toLocaleString("en-US", { timeZone: "America/Sao_Paulo" }));
  return pubSp >= cutoff;
}

function makeStableSlug(canonicalUrl: string): string {
  return crypto.createHash("sha1").update(canonicalUrl).digest("hex").slice(0, 14);
}

async function fetchArticleFullText(url: string): Promise<string> {
  try {
    const resp = await fetch(url, {
      headers: { "User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36" },
      signal: AbortSignal.timeout(6000),
    });
    if (!resp.ok) return "";
    const html = await resp.text();
    return stripHtmlQuoteAware(html);
  } catch {
    return "";
  }
}

async function fetchRssItems(feedUrl: string, sourceName: string) {
  try {
    const resp = await fetch(feedUrl, {
      headers: { "User-Agent": "Mozilla/5.0 (compatible; FelipeNewsBot/1.0)" },
      signal: AbortSignal.timeout(6000),
    });
    if (!resp.ok) return [];
    const xml = await resp.text();
    const parsed = xmlParser.parse(xml);
    const rawItems = parsed?.rss?.channel?.item || parsed?.feed?.entry || [];
    const list = Array.isArray(rawItems) ? rawItems : [rawItems];

    return list
      .map((item: any) => {
        const title = typeof item.title === "string" ? item.title : item.title?.["#text"] || "";
        const link =
          typeof item.link === "string"
            ? item.link
            : item.link?.["@_href"] || item.guid || "";
        const pubStr = item.pubDate || item.published || item.updated || "";
        const pubDate = pubStr ? new Date(pubStr) : null;
        if (!title || !link || !pubDate || isNaN(pubDate.getTime())) return null;
        return { title: String(title).trim(), link: String(link).trim(), pubDate, sourceName };
      })
      .filter(Boolean) as { title: string; link: string; pubDate: Date; sourceName: string }[];
  } catch {
    return [];
  }
}

function parseCustomSites(csv?: string): { name: string; feedUrl: string }[] {
  if (!csv) return [];
  return csv
    .split(",")
    .map((s) => s.trim())
    .filter((s) => s.startsWith("http"))
    .map((u) => {
      const host = new URL(u).hostname.replace(/^www\./, "");
      const feedUrl = u.endsWith("/feed") || u.endsWith(".xml") ? u : `${u.replace(/\/$/, "")}/feed/`;
      return { name: host, feedUrl };
    });
}

async function collectSectionInternal(
  tab: Exclude<TabKey, "top20" | "clima">,
  cfg: UserConfigInput
): Promise<StoredSection> {
  const voice = cfg.ttsVoice || process.env.DEFAULT_TTS_VOICE || "pt-BR-Neural2-B";
  const maxHours = FRESHNESS_HOURS[tab];
  const feeds = [...(DEFAULT_RSS_SOURCES[tab] || [])];

  if (tab === "futebol") feeds.push(...parseCustomSites(cfg.teamSites));
  if (tab === "local") feeds.push(...parseCustomSites(cfg.localSites));

  const fetchedLists = await Promise.all(feeds.map((f) => fetchRssItems(f.feedUrl, f.name)));
  const allCandidates = fetchedLists
    .flat()
    .filter((item) => isWithinFreshnessSp(item.pubDate, maxHours))
    .sort((a, b) => b.pubDate.getTime() - a.pubDate.getTime());

  // Dedup rápido antes de baixar as páginas e chamar a IA
  const uniqueCands: typeof allCandidates = [];
  for (const cand of allCandidates) {
    if (uniqueCands.length >= 14) break;
    const slug = makeStableSlug(canonicalizeUrl(cand.link));
    const dup = uniqueCands.some((u) =>
      areDuplicates(
        { slug: makeStableSlug(canonicalizeUrl(u.link)), sourceUrl: u.link, title: u.title, summary: "" },
        { slug, sourceUrl: cand.link, title: cand.title, summary: "" }
      )
    );
    if (!dup) uniqueCands.push(cand);
  }

  const teamRegex = cfg.favoriteTeam
    ? new RegExp(cfg.favoriteTeam.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "i")
    : null;

  // Processa em paralelo (até 5 matérias por vez) para ficar bem rápido
  const chosen: StoredArticle[] = [];
  const teamChosen: StoredArticle[] = [];
  const batchSize = 5;

  for (let i = 0; i < uniqueCands.length && chosen.length + teamChosen.length < 10; i += batchSize) {
    const batch = uniqueCands.slice(i, i + batchSize);
    const results = await Promise.all(
      batch.map(async (cand): Promise<StoredArticle | null> => {
        const slug = makeStableSlug(canonicalizeUrl(cand.link));
        const rawBody = await fetchArticleFullText(cand.link);
        if (rawBody.length < 250) return null;

        const summarized = await generateOwnSummaryPtBr(cand.title, cand.sourceName, rawBody);
        if (!summarized) return null;

        const existingAudio = getAudioPublicUrl(slug, voice);
        return {
          slug,
          title: summarized.rewrittenHeadline,
          summary: summarized.summary,
          sourceName: cand.sourceName,
          sourceUrl: cand.link,
          dateLabel: formatArticleDateLabelSp(cand.pubDate),
          isFavoriteTeam: tab === "futebol" && Boolean(teamRegex?.test(`${cand.title} ${summarized.summary}`)),
          audioUrl: existingAudio,
          audioStatus: existingAudio ? "ready" : "generating",
          publishedAtIso: cand.pubDate.toISOString(),
          sectionOrigin: tab,
        };
      })
    );

    for (const article of results) {
      if (!article) continue;
      if ([...chosen, ...teamChosen].some((ex) => areDuplicates(ex, article))) continue;
      if (tab === "futebol" && article.isFavoriteTeam && teamChosen.length < 3) {
        teamChosen.push(article);
      } else if (chosen.length < (tab === "futebol" ? 7 : 10)) {
        chosen.push(article);
      }
    }
  }

  const allNew = [...teamChosen, ...chosen];
  if (process.env.GOOGLE_TTS_API_KEY) {
    void Promise.all(
      allNew.map(async (art) => {
        const url = await ensureArticleAudio(art.slug, art.title, art.summary, art.sourceName, voice);
        art.audioUrl = url;
        art.audioStatus = url ? "ready" : "failed";
      })
    );
  }

  const section: StoredSection = {
    tab,
    updatedLabel: formatUpdatedLabelSp(),
    articles: chosen,
    teamArticles: teamChosen,
    videos: [],
    shorts: [],
  };

  const cacheKey = `${tab}:${cfg.city}:${cfg.favoriteTeam}`;
  const prev = sectionCache.get(cacheKey);
  if (allNew.length === 0 && prev) return prev;

  sectionCache.set(cacheKey, section);
  return section;
}

export function collectSection(
  tab: Exclude<TabKey, "top20" | "clima">,
  cfg: UserConfigInput
): Promise<StoredSection> {
  const cacheKey = `${tab}:${cfg.city}:${cfg.favoriteTeam}`;
  const running = inFlightSections.get(cacheKey);
  if (running) return running;

  const job = collectSectionInternal(tab, cfg).finally(() => {
    inFlightSections.delete(cacheKey);
  });
  inFlightSections.set(cacheKey, job);
  return job;
}

export async function buildTop20(cfg: UserConfigInput, forceRefresh = false): Promise<StoredSection> {
  const sourceTabs: Exclude<TabKey, "top20" | "clima">[] = [
    "brasil",
    "mundo",
    "economia",
    "futebol",
    "tecnologia",
    "famosos",
  ];

  // Dispara todas as 6 abas em paralelo, mas responde em no máximo 16s (antes do timeout de 25s do app)
  const jobs = sourceTabs.map((t) => {
    const cacheKey = `${t}:${cfg.city}:${cfg.favoriteTeam}`;
    const existing = sectionCache.get(cacheKey);
    return !existing || forceRefresh ? collectSection(t, cfg) : Promise.resolve(existing);
  });

  await Promise.race([
    Promise.allSettled(jobs),
    new Promise((resolve) => setTimeout(resolve, 16000)),
  ]);

  const sections: Record<string, StoredSection> = {};
  for (const t of sourceTabs) {
    const cacheKey = `${t}:${cfg.city}:${cfg.favoriteTeam}`;
    sections[t] = sectionCache.get(cacheKey) || {
      tab: t,
      updatedLabel: formatUpdatedLabelSp(),
      articles: [],
      teamArticles: [],
      videos: [],
      shorts: [],
    };
  }

  const selected: StoredArticle[] = [];
  const cutoff24h = Date.now() - 24 * 3600 * 1000;

  function pickUnique(pool: StoredArticle[], limit: number, badge: string) {
    let added = 0;
    for (const item of pool) {
      if (added >= limit) break;
      if (new Date(item.publishedAtIso).getTime() < cutoff24h) continue;
      if (selected.some((s) => areDuplicates(s, item))) continue;
      selected.push({ ...item, originBadge: badge });
      added++;
    }
  }

  const teamPool = sections.futebol.teamArticles;
  const teamCount = Math.min(4, Math.max(3, teamPool.length));
  const absorbDelta = teamCount === 4 ? 1 : 0;

  pickUnique(sections.brasil.articles, 4, "Brasil");
  pickUnique(sections.mundo.articles, 3 - absorbDelta, "Mundo");
  pickUnique(sections.economia.articles, 3, "Economia");
  pickUnique(sections.futebol.articles, 4, "Futebol");
  pickUnique(teamPool, teamCount, cfg.favoriteTeam);
  pickUnique(sections.tecnologia.articles, 3, "Tecnologia");
  pickUnique(sections.famosos.articles, 1, "Famosos");

  if (process.env.GOOGLE_TTS_API_KEY) {
    const voice = cfg.ttsVoice || process.env.DEFAULT_TTS_VOICE || "pt-BR-Neural2-B";
    void Promise.all(
      selected.map(async (art) => {
        if (!art.audioUrl) {
          art.audioUrl = await ensureArticleAudio(art.slug, art.title, art.summary, art.sourceName, voice);
          art.audioStatus = art.audioUrl ? "ready" : "failed";
        }
      })
    );
  }

  cleanupExpiredAudios(new Set(selected.map((s) => s.slug)));

  return {
    tab: "top20",
    updatedLabel: formatUpdatedLabelSp(),
    articles: selected.slice(0, 20),
    teamArticles: [],
    videos: [],
    shorts: [],
  };
}

export function getCachedSection(tab: TabKey, cfg: UserConfigInput): StoredSection | undefined {
  return sectionCache.get(`${tab}:${cfg.city}:${cfg.favoriteTeam}`);
}
