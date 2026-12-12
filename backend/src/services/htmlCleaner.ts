/**
 * Remove tags HTML respeitando aspas de atributos (ex.: @click="...setTimeout(...)"),
 * nunca parando no primeiro '>' dentro de uma string entre aspas.
 * Também remove scripts, estilos, menus, barras laterais, avisos de cookies e pilhas de relacionadas.
 */
export function stripHtmlQuoteAware(html: string): string {
  // Remove blocos de script, style, nav, header, footer, aside, noscript
  const withoutNoiseBlocks = html
    .replace(/<(script|style|noscript|nav|aside|footer|header|svg|iframe)\b[^>]*>[\s\S]*?<\/\1>/gi, " ")
    .replace(/<!--[\s\S]*?-->/g, " ");

  let out = "";
  let inTag = false;
  let quote: '"' | "'" | null = null;

  for (let i = 0; i < withoutNoiseBlocks.length; i++) {
    const ch = withoutNoiseBlocks[i];
    if (!inTag) {
      if (ch === "<") {
        inTag = true;
        quote = null;
        out += " ";
      } else {
        out += ch;
      }
    } else {
      if (quote) {
        if (ch === quote && withoutNoiseBlocks[i - 1] !== "\\") {
          quote = null;
        }
      } else {
        if (ch === '"' || ch === "'") {
          quote = ch;
        } else if (ch === ">") {
          inTag = false;
        }
      }
    }
  }

  return decodeHtmlEntities(out)
    .replace(/\r\n?/g, "\n")
    .split("\n")
    .map((line) => line.replace(/\s+/g, " ").trim())
    .filter((line) => line.length > 0 && !isBoilerplateLine(line))
    .join("\n\n");
}

function isBoilerplateLine(line: string): boolean {
  const lower = line.toLowerCase();
  const junkPatterns = [
    "aceitar cookies",
    "política de privacidade",
    "politica de privacidade",
    "compartilhe esta notícia",
    "compartilhar no whatsapp",
    "leia também",
    "veja também",
    "mais lidas",
    "últimas notícias",
    "assine já",
    "cadastre-se",
    "todos os direitos reservados",
    "leer más",
    "noticias relacionadas",
  ];
  return junkPatterns.some((p) => lower.includes(p)) && line.length < 140;
}

function decodeHtmlEntities(text: string): string {
  return text
    .replace(/&nbsp;/gi, " ")
    .replace(/&amp;/gi, "&")
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/&lt;/gi, "<")
    .replace(/&gt;/gi, ">")
    .replace(/&#(\d+);/g, (_, num) => String.fromCharCode(Number(num)));
}

/**
 * Amostragem inteligente para matérias muito longas:
 * inclui começo, meio e fim, nunca apenas os primeiros parágrafos.
 */
export function sampleFullArticleMaterial(cleanText: string, maxChars = 14000): string {
  if (cleanText.length <= maxChars) return cleanText;
  const part = Math.floor(maxChars / 3);
  const start = cleanText.slice(0, part);
  const midStart = Math.floor((cleanText.length - part) / 2);
  const middle = cleanText.slice(midStart, midStart + part);
  const end = cleanText.slice(cleanText.length - part);
  return `${start}\n\n[...]\n\n${middle}\n\n[...]\n\n${end}`;
}
