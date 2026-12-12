import { sampleFullArticleMaterial } from "./htmlCleaner";

export interface SummaryOutput {
  rewrittenHeadline: string;
  summary: string;
}

/**
 * Pontua português contra inglês, espanhol, indonésio/malaio, italiano, francês e alemão
 * para nunca deixar resumo em língua estrangeira passar.
 */
export function isPortugueseText(text: string): boolean {
  const norm = text.toLowerCase();
  const words = norm.split(/[^a-zà-ÿ]+/).filter(Boolean);
  if (words.length < 20) return false;

  const langMarkers: Record<string, string[]> = {
    pt: ["que", "para", "com", "uma", "não", "mais", "como", "pelo", "pela", "também", "segundo", "após", "ainda", "entre", "sobre", "foram", "disse"],
    en: ["the", "and", "that", "with", "from", "have", "this", "which", "would", "their", "about", "were"],
    es: ["los", "las", "del", "pero", "también", "según", "desde", "hasta", "sobre", "fueron", "dijo", "hacia", "quien"],
    fr: ["les", "des", "dans", "pour", "avec", "sont", "mais", "cette", "selon", "plus", "nous", "aux"],
    it: ["degli", "della", "nella", "sono", "anche", "questo", "secondo", "hanno", "dalla", "dopo"],
    de: ["der", "die", "das", "und", "nicht", "mit", "sich", "auch", "nach", "wird", "werden", "einem"],
    id: ["yang", "dan", "dari", "untuk", "dengan", "pada", "tidak", "dalam", "akan", "oleh", "tersebut"],
  };

  const scores: Record<string, number> = {};
  for (const [lang, markers] of Object.entries(langMarkers)) {
    let score = 0;
    const set = new Set(markers);
    for (const w of words) {
      if (set.has(w)) score++;
    }
    scores[lang] = score;
  }

  // Diferencial explícito do português (cedilha, til, "não", "também", "pelo/pela")
  const ptSpecific = (norm.match(/[ãõç]/g)?.length ?? 0) * 1.5;
  const ptTotal = scores.pt + ptSpecific;

  return (
    ptTotal > scores.en * 1.3 &&
    ptTotal > scores.es * 1.25 &&
    ptTotal > scores.fr * 1.3 &&
    ptTotal > scores.it * 1.3 &&
    ptTotal > scores.de * 1.3 &&
    ptTotal > scores.id * 1.3
  );
}

function targetRangeForMaterial(materialLen: number): { min: number; max: number; paragraphs: string } {
  if (materialLen >= 7000) return { min: 1900, max: 2600, paragraphs: "3 a 5 parágrafos" };
  if (materialLen >= 4000) return { min: 1600, max: 2200, paragraphs: "3 a 4 parágrafos" };
  if (materialLen >= 2200) return { min: 1300, max: 1800, paragraphs: "3 parágrafos" };
  if (materialLen >= 1200) return { min: 900, max: 1400, paragraphs: "2 a 3 parágrafos" };
  return { min: Math.max(380, Math.floor(materialLen * 0.65)), max: 900, paragraphs: "1 a 2 parágrafos" };
}

/**
 * Gera manchete reescrita + resumo próprio completo diretamente em português do Brasil
 * a partir do material limpo (mesmo se a fonte estiver em outro idioma).
 * Se o resumo voltar curto demais para o tamanho do material, faz 1 reescrita automática.
 */
export async function generateOwnSummaryPtBr(
  originalTitle: string,
  sourceName: string,
  fullCleanMaterial: string
): Promise<SummaryOutput | null> {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey) return null;

  const model = process.env.GEMINI_MODEL || "gemini-2.5-flash";
  const sampled = sampleFullArticleMaterial(fullCleanMaterial, 14000);
  const range = targetRangeForMaterial(fullCleanMaterial.length);

  const basePrompt = `Você é editor do portal Felipe News. Crie uma MANCHETE REESCRITA com palavras próprias e um RESUMO PRÓPRIO completo em português do Brasil (mesmo se o material estiver em inglês, espanhol ou outro idioma — nunca devolva texto em idioma estrangeiro).

REGRAS OBRIGATÓRIAS:
- Resuma a PÁGINA TODA (início, meio e fim), resumindo pouco: inclua o que aconteceu, quem, quando, onde, todos os números, valores, placares, datas, declarações importantes atribuídas, contexto, consequências e próximos passos.
- Tamanho alvo: ${range.paragraphs}, entre ${range.min} e ${range.max} caracteres (teto absoluto: 3000 caracteres).
- NÃO invente fatos e NÃO copie frases literais longas da fonte.
- Responda estritamente em JSON válido: {"rewrittenHeadline":"...","summary":"..."}

FONTE: ${sourceName}
TÍTULO ORIGINAL: ${originalTitle}
MATERIAL COMPLETO:
${sampled}`;

  let result = await callGeminiJson(apiKey, model, basePrompt);
  if (!result) return null;

  // Reescrita única se voltou curto demais para o tamanho do material
  if (result.summary.length < range.min * 0.78 && fullCleanMaterial.length >= 1200) {
    const rewritePrompt = `O rascunho abaixo ficou curto demais (${result.summary.length} caracteres) para uma matéria de ${fullCleanMaterial.length} caracteres. Reescreva expandindo entre ${range.min} e ${range.max} caracteres (${range.paragraphs}), trazendo todos os detalhes, números, citações e desdobramentos omitidos do meio e do fim do material.
Responda estritamente em JSON válido: {"rewrittenHeadline":"...","summary":"..."}

RASCUNHO CURTO:
${result.summary}

MATERIAL COMPLETO:
${sampled}`;

    const expanded = await callGeminiJson(apiKey, model, rewritePrompt);
    if (expanded && expanded.summary.length > result.summary.length) {
      result = expanded;
    }
  }

  result.summary = result.summary.slice(0, 3000).trim();
  if (!isPortugueseText(result.summary)) return null;
  return result;
}

async function callGeminiJson(
  apiKey: string,
  model: string,
  prompt: string
): Promise<SummaryOutput | null> {
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${apiKey}`;
  const resp = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      contents: [{ parts: [{ text: prompt }] }],
      generationConfig: {
        responseMimeType: "application/json",
        temperature: 0.3,
      },
    }),
  });
  if (!resp.ok) return null;
  const data = (await resp.json()) as any;
  const rawText = data?.candidates?.[0]?.content?.parts?.[0]?.text;
  if (!rawText) return null;
  try {
    const parsed = JSON.parse(rawText);
    if (typeof parsed.rewrittenHeadline === "string" && typeof parsed.summary === "string") {
      return {
        rewrittenHeadline: parsed.rewrittenHeadline.trim(),
        summary: parsed.summary.trim(),
      };
    }
  } catch {
    return null;
  }
  return null;
}
