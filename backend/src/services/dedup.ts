const PT_STOPWORDS = new Set([
  "de", "da", "do", "das", "dos", "a", "o", "as", "os", "em", "no", "na", "nos", "nas",
  "um", "uma", "uns", "umas", "para", "por", "com", "sem", "sob", "sobre", "entre",
  "que", "se", "ao", "aos", "como", "mais", "menos", "muito", "muita", "ja", "ainda",
  "foi", "sao", "ser", "esta", "estao", "ter", "tem", "tinha", "vai", "vao", "pode",
  "apos", "ante", "ate", "diz", "disse", "afirma", "segundo", "contra", "pelo", "pela",
]);

export function canonicalizeUrl(rawUrl: string): string {
  try {
    const u = new URL(rawUrl.trim());
    u.hostname = u.hostname.replace(/^www\./i, "").toLowerCase();
    u.pathname = u.pathname
      .replace(/\/amp\/?$/i, "")
      .replace(/\/+$/, "");
    // Remove parâmetros de rastreamento
    const dropPrefixes = ["utm_", "fbclid", "gclid", "ref", "source", "outputType"];
    for (const key of Array.from(u.searchParams.keys())) {
      if (dropPrefixes.some((p) => key.toLowerCase().startsWith(p.toLowerCase()))) {
        u.searchParams.delete(key);
      }
    }
    u.hash = "";
    return `${u.hostname}${u.pathname}${u.search}`.toLowerCase();
  } catch {
    return rawUrl.trim().toLowerCase();
  }
}

export function normalizeText(str: string): string {
  return str
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function lightStemPt(word: string): string {
  if (word.length <= 4) return word;
  return word.replace(/(coes|sao|oes|aes|ais|eis|ois|res|zes|ns|is|s|mente|ando|endo|indo|ado|ido|ar|er|ir)$/, "");
}

export function tokenizeContent(text: string): Map<string, number> {
  const norm = normalizeText(text);
  const freq = new Map<string, number>();
  for (const raw of norm.split(" ")) {
    if (raw.length < 3 || PT_STOPWORDS.has(raw)) continue;
    const stem = lightStemPt(raw);
    if (stem.length < 3) continue;
    freq.set(stem, (freq.get(stem) ?? 0) + 1);
  }
  return freq;
}

export function cosineSimilarity(a: Map<string, number>, b: Map<string, number>): number {
  let dot = 0;
  let magA = 0;
  let magB = 0;
  for (const [k, v] of a) {
    magA += v * v;
    const bv = b.get(k);
    if (bv) dot += v * bv;
  }
  for (const [, v] of b) magB += v * v;
  if (magA === 0 || magB === 0) return 0;
  return dot / (Math.sqrt(magA) * Math.sqrt(magB));
}

export interface DedupCandidate {
  slug: string;
  sourceUrl: string;
  title: string;
  summary: string;
  rawBody?: string;
}

/**
 * Impressão digital de tema único (ex.: PL 6.155/2026 - taxação de bancos/big techs)
 * lê manchete + resumo + corpo.
 */
export function detectSingleTopicFingerprint(item: DedupCandidate): string | null {
  const blob = normalizeText(`${item.title} ${item.summary} ${item.rawBody ?? ""}`);
  const hasPl6155 =
    blob.includes("6155") ||
    blob.includes("6 155") ||
    (blob.includes("taxacao") && (blob.includes("bancos") || blob.includes("big tech")));
  if (hasPl6155) return "SINGLE_TOPIC_PL_6155_2026";
  return null;
}

/**
 * Retorna true se duas notícias forem duplicadas por URL canônica, slug,
 * tema único ou semelhança combinada de manchete + conteúdo (mesmo republicada com título diferente).
 */
export function areDuplicates(a: DedupCandidate, b: DedupCandidate): boolean {
  if (a.slug === b.slug) return true;
  if (canonicalizeUrl(a.sourceUrl) === canonicalizeUrl(b.sourceUrl)) return true;

  const fpA = detectSingleTopicFingerprint(a);
  const fpB = detectSingleTopicFingerprint(b);
  if (fpA && fpB && fpA === fpB) return true;

  const titleA = tokenizeContent(a.title);
  const titleB = tokenizeContent(b.title);
  const titleSim = cosineSimilarity(titleA, titleB);
  if (titleSim >= 0.72) return true;

  const bodyA = tokenizeContent(`${a.title} ${a.title} ${a.summary}`);
  const bodyB = tokenizeContent(`${b.title} ${b.title} ${b.summary}`);
  const combinedSim = cosineSimilarity(bodyA, bodyB);
  if (combinedSim >= 0.56) return true;
  if (titleSim >= 0.48 && combinedSim >= 0.44) return true;

  return false;
}

export function isFinancialStory(item: DedupCandidate): boolean {
  const blob = normalizeText(`${item.title} ${item.summary}`);
  const keywords = [
    "selic", "copom", "banco central", "fed", "federal reserve",
    "inflacao", "ipca", "politica monetaria", "taxa basica", "juros",
  ];
  return keywords.some((k) => blob.includes(k));
}
