import crypto from "crypto";
import { XMLParser } from "fast-xml-parser";
import {
  DEFAULT_RSS_SOURCES,
  FRESHNESS_HOURS,
  TabKey,
  UserConfigInput,
  YOUTUBE_CHANNELS,
} from "../config/sources";
import { areDuplicates, canonicalizeUrl, isFinancialStory } from "./dedup";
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

function getSaoPauloParts(date: Date) {
  const fmt = new Intl.DateTimeFormat("pt-BR", {
    timeZone: "America/Sao_Paulo",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  });
  const parts = Object.fromEntries(fmt.formatToParts(date).map((p) => [p.type, p.value]));
  return parts;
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
  const yestDate = new Date(Date.now() - 24 * 3600 * 1000);
  const yestP = getSaoPauloParts(yestDate);
  const yestKey = `${yestP.year}-${yestP.month}-${yestP.day}`;

  if (pubKey === nowKey) return `hoje · ${pubP.day}/${pubP.month}`;
  if (pubKey === yestKey) return `ontem · ${pubP.day}/${pubP.month}`;
  return `${pubP.day}/${pubP.month}`;
}

/**
 * Corte de frescor no fuso de São Paulo (meia-noite de Brasília do dia mais antigo permitido).
 */
function isWithinFreshnessSp(published: Date, maxHours: number): boolean {
  const daysAllowed = Math.floor(maxHours / 24); // 48h -> 2 dias (hoje e ontem); 96h -> 4 dias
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
      headers: { "User-Agent": "Mozilla/5.0 (compatible; FelipeNewsBot/1.0)" },
      signal: AbortSignal.timeout(12000),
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
      signal: AbortSignal.timeout(10000),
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

export async function collectSection(
  tab: Exclude<TabKey, "top20" | "clima">,
  cfg: UserConfigInput
): Promise<StoredSection> {
  const voice = cfg.ttsVoice || process.env.DEFAULT_TTS_VOICE || "pt-BR-Neural2-B";
  const maxHours = FRESHNESS_HOURS[tab];
  const feeds = [...(DEFAULT_RSS_SOURCES[tab] || [])];

  if (tab === "futebol") {
    feeds.push(...parseCustomSites(cfg.teamSites));
  }
  if (tab === "local") {
    feeds.push(...parseCustomSites(cfg.localSites));
  }

  const fetchedLists = await Promise.all(feeds.map((f) => fetchRssItems(f.feedUrl, f.name)));
  const allCandidates = fetchedLists
    .flat()
    .filter((item) => isWithinFreshnessSp(item.pubDate, maxHours))
    .sort((a, b) => b.pubDate.getTime() - a.pubDate.getTime());

  const chosen: StoredArticle[] = [];
  const teamChosen: StoredArticle[] = [];
  const teamRegex = cfg.favoriteTeam
    ? new RegExp(cfg.favoriteTeam.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "i")
    : null;

  for (const cand of allCandidates) {
    if (chosen.length + teamChosen.length >= 10) break;
    const canon = canonicalizeUrl(cand.link);
    const slug = makeStableSlug(canon);

    const isDup = [...chosen, ...teamChosen].some((existing) =>
      areDuplicates(existing, { slug, sourceUrl: cand.link, title: cand.title, summary: "" })
    );
    if (isDup) continue;

    // Coleta o corpo completo da página e gera resumo próprio (descartando o texto original)
    const rawBody = await fetchArticleFullText(cand.link);
    if (rawBody.length < 300) continue;

    const summarized = await generateOwnSummaryPtBr(cand.title, cand.sourceName, rawBody);
    if (!summarized) continue; // Regra: matéria sem resumo válido sai da edição

    const article: StoredArticle = {
      slug,
      title: summarized.rewrittenHeadline,
      summary: summarized.summary,
      sourceName: cand.sourceName,
      sourceUrl: cand.link,
      dateLabel: formatArticleDateLabelSp(cand.pubDate),
      isFavoriteTeam: tab === "futebol" && Boolean(teamRegex?.test(`${cand.title} ${summarized.summary}`)),
      audioUrl: getAudioPublicUrl(slug, voice),
      audioStatus: getAudioPublicUrl(slug, voice) ? "ready" : "generating",
      publishedAtIso: cand.pubDate.toISOString(),
      sectionOrigin: tab,
    };

    // Guard pós-resumo (compara manchete + resumo contra já aceitas)
    if ([...chosen, ...teamChosen].some((ex) => areDuplicates(ex, article))) continue;

    if (tab === "futebol" && article.isFavoriteTeam && teamChosen.length < 3) {
      teamChosen.push(article);
    } else if (chosen.length < (tab === "futebol" ? 7 : 10)) {
      chosen.push(article);
    }
  }

  // Dispara geração paralela de áudio em segundo plano
  const allNew = [...teamChosen, ...chosen];
  void Promise.all(
    allNew.map(async (art) => {
      const url = await ensureArticleAudio(art.slug, art.title, art.summary, art.sourceName, voice);
      art.audioUrl = url;
      art.audioStatus = url ? "ready" : "failed";
    })
  );

  const section: StoredSection = {
    tab,
    updatedLabel: formatUpdatedLabelSp(),
    articles: chosen,
    teamArticles: teamChosen,
    videos: [],
    shorts: [],
  };

  // Se uma seção inteira ficasse sem resumo válido, mantém a edição anterior no ar
  const cacheKey = `${tab}:${cfg.city}:${cfg.favoriteTeam}`;
  const prev = sectionCache.get(cacheKey);
  if (allNew.length === 0 && prev) {
    return prev;
  }

  sectionCache.set(cacheKey, section);
  return section;
}

/**
 * Monta a Top 20 do Dia com cotas fixas totalizando sempre 20, na ordem exata:
 * Brasil 4, Mundo 3, Economia 3, Futebol 4, [SEU TIME] 3 a 4, Tecnologia 3, Famosos 1
 * (com ZERO duplicatas — nem mesmo exceção financeira).
 */
export async function buildTop20(cfg: UserConfigInput, forceRefresh = false): Promise<StoredSection> {
  const sourceTabs: Exclude<TabKey, "top20" | "clima">[] = [
    "brasil",
    "mundo",
    "economia",
    "futebol",
    "tecnologia",
    "famosos",
  ];

  const sections: Record<string, StoredSection> = {};
  for (const t of sourceTabs) {
    const cacheKey = `${t}:${cfg.city}:${cfg.favoriteTeam}`;
    const existing = sectionCache.get(cacheKey);
    sections[t] = !existing || forceRefresh ? await collectSection(t, cfg) : existing;
  }

  const selected: StoredArticle[] = [];
  const cutoff24h = Date.now() - 24 * 3600 * 1000;

  function pickUnique(pool: StoredArticle[], limit: number, badge: string) {
    let added = 0;
    for (const item of pool) {
      if (added >= limit) break;
      if (new Date(item.publishedAtIso).getTime() < cutoff24h) continue;
      // NA TOP 20 NUNCA DUPLICA (nem exceção financeira)
      if (selected.some((s) => areDuplicates(s, item))) continue;
      selected.push({ ...item, originBadge: badge });
      added++;
    }
  }

  const teamPool = sections.futebol.teamArticles;
  const teamCount = Math.min(4, Math.max(3, teamPool.length));
  const absorbDelta = teamCount === 4 ? 1 : 0; // Mundo/Economia/Tecnologia absorve variação para total 20

  pickUnique(sections.brasil.articles, 4, "Brasil");
  pickUnique(sections.mundo.articles, 3 - absorbDelta, "Mundo");
  pickUnique(sections.economia.articles, 3, "Economia");
  pickUnique(sections.futebol.articles, 4, "Futebol");
  pickUnique(teamPool, teamCount, cfg.favoriteTeam);
  pickUnique(sections.tecnologia.articles, 3, "Tecnologia");
  pickUnique(sections.famosos.articles, 1, "Famosos");

  // Prioriza geração de áudio da Top 20 primeiro
  const voice = cfg.ttsVoice || process.env.DEFAULT_TTS_VOICE || "pt-BR-Neural2-B";
  for (const art of selected) {
    if (!art.audioUrl) {
      art.audioUrl = await ensureArticleAudio(art.slug, art.title, art.summary, art.sourceName, voice);
      art.audioStatus = art.audioUrl ? "ready" : "failed";
    }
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
