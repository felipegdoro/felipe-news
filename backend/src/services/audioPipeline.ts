import fs from "fs";
import path from "path";
import { execFile } from "child_process";
import { promisify } from "util";

const execFileAsync = promisify(execFile);

const AUDIO_DIR = path.resolve(process.cwd(), "audio_cache");
const MODEL_VERSION = "v4"; // Chave versionada: slug + modelo v4 (resumo completo)
const MAX_CONCURRENT_WORKERS = 4;

if (!fs.existsSync(AUDIO_DIR)) {
  fs.mkdirSync(AUDIO_DIR, { recursive: true });
}

export function getAudioFileName(slug: string, voice: string): string {
  const safeSlug = slug.replace(/[^a-z0-9-_]/gi, "_").slice(0, 80);
  const safeVoice = voice.replace(/[^a-z0-9-_]/gi, "_");
  return `${safeSlug}-${safeVoice}-${MODEL_VERSION}.mp3`;
}

export function getAudioPublicUrl(slug: string, voice: string): string | null {
  const fileName = getAudioFileName(slug, voice);
  const fullPath = path.join(AUDIO_DIR, fileName);
  if (!fs.existsSync(fullPath)) return null;
  const base = (process.env.PUBLIC_BASE_URL || "http://localhost:3001").replace(/\/$/, "");
  return `${base}/audio/${fileName}`;
}

/**
 * Divide texto narrado (manchete + resumo + fonte, teto ~3600 chars) em partes de ~450 chars
 * respeitando pontuação, para gerar em paralelo e depois remuxar num único MP3 limpo.
 */
function splitForTts(fullNarration: string): string[] {
  const trimmed = fullNarration.slice(0, 3600).trim();
  const sentences = trimmed.match(/[^.!?]+[.!?]+|[^.!?]+$/g) || [trimmed];
  const chunks: string[] = [];
  let current = "";
  for (const s of sentences) {
    if ((current + " " + s).trim().length > 450 && current.length > 0) {
      chunks.push(current.trim());
      current = s;
    } else {
      current = (current + " " + s).trim();
    }
  }
  if (current.trim()) chunks.push(current.trim());
  return chunks.slice(0, 9);
}

async function synthesizePartGoogleTts(text: string, voiceName: string): Promise<Buffer> {
  const apiKey = process.env.GOOGLE_TTS_API_KEY;
  if (!apiKey) {
    throw new Error("GOOGLE_TTS_API_KEY não configurada");
  }
  const resp = await fetch(
    `https://texttospeech.googleapis.com/v1/text:synthesize?key=${apiKey}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        input: { text },
        voice: { languageCode: "pt-BR", name: voiceName },
        audioConfig: { audioEncoding: "MP3", speakingRate: 1.04 },
      }),
    }
  );
  if (!resp.ok) {
    throw new Error(`TTS falhou: ${resp.status}`);
  }
  const json = (await resp.json()) as { audioContent: string };
  return Buffer.from(json.audioContent, "base64");
}

/**
 * REMUXAGEM LIMPA VIA FFMPEG (Regra 10):
 * Nunca concatena bytes de MP3 diretamente (evita tags ID3 no meio e tabela de busca quebrada).
 * Gera um único MP3 limpo com um único cabeçalho Info e duração exata.
 */
async function remuxPartsWithFfmpeg(partFiles: string[], outPath: string): Promise<void> {
  const listPath = `${outPath}.concat.txt`;
  const lines = partFiles.map((f) => `file '${f.replace(/'/g, "'\\''")}'`).join("\n");
  fs.writeFileSync(listPath, lines, "utf-8");

  try {
    await execFileAsync("ffmpeg", [
      "-y",
      "-f", "concat",
      "-safe", "0",
      "-i", listPath,
      "-c", "copy",
      "-map_metadata", "-1",
      "-write_id3v1", "0",
      "-id3v2_version", "0",
      outPath,
    ]);
  } finally {
    if (fs.existsSync(listPath)) fs.unlinkSync(listPath);
  }
}

const inFlight = new Map<string, Promise<string | null>>();

/**
 * Gera o MP3 estável da matéria (se já existir no cache -v4, reutiliza sem regerar).
 */
export async function ensureArticleAudio(
  slug: string,
  title: string,
  summary: string,
  sourceName: string,
  voiceName: string
): Promise<string | null> {
  const existing = getAudioPublicUrl(slug, voiceName);
  if (existing) return existing;

  const key = `${slug}:${voiceName}`;
  if (inFlight.has(key)) return inFlight.get(key)!;

  const job = (async (): Promise<string | null> => {
    const fileName = getAudioFileName(slug, voiceName);
    const outPath = path.join(AUDIO_DIR, fileName);
    const tmpDir = path.join(AUDIO_DIR, `tmp_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`);
    fs.mkdirSync(tmpDir, { recursive: true });

    try {
      const narration = `${title}. ${summary}. Fonte: ${sourceName}.`;
      const parts = splitForTts(narration);
      const partPaths: string[] = new Array(parts.length);

      // Geração em paralelo (até 4 partes simultâneas)
      let cursor = 0;
      const workers = Array.from({ length: Math.min(MAX_CONCURRENT_WORKERS, parts.length) }, async () => {
        while (cursor < parts.length) {
          const idx = cursor++;
          const buf = await synthesizePartGoogleTts(parts[idx], voiceName);
          const pPath = path.join(tmpDir, `part_${String(idx).padStart(2, "0")}.mp3`);
          fs.writeFileSync(pPath, buf);
          partPaths[idx] = pPath;
        }
      });
      await Promise.all(workers);

      await remuxPartsWithFfmpeg(partPaths, outPath);
      return getAudioPublicUrl(slug, voiceName);
    } catch (err) {
      console.error(`[AudioPipeline] Erro em ${slug}:`, err);
      return null;
    } finally {
      fs.rmSync(tmpDir, { recursive: true, force: true });
      inFlight.delete(key);
    }
  })();

  inFlight.set(key, job);
  return job;
}

/**
 * Limpa áudios antigos com carência de 6 horas (nunca apaga matéria ainda na edição).
 */
export function cleanupExpiredAudios(activeSlugs: Set<string>, graceMs = 6 * 3600 * 1000): void {
  const now = Date.now();
  for (const file of fs.readdirSync(AUDIO_DIR)) {
    if (!file.endsWith(".mp3")) continue;
    const full = path.join(AUDIO_DIR, file);
    const stat = fs.statSync(full);
    const isOld = now - stat.mtimeMs > graceMs;
    const isActive = Array.from(activeSlugs).some((s) => file.startsWith(s.replace(/[^a-z0-9-_]/gi, "_")));
    if (isOld && !isActive) {
      fs.unlinkSync(full);
    }
  }
}
