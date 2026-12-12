import "dotenv/config";
import express from "express";
import cors from "cors";
import path from "path";
import cron from "node-cron";
import { TabKey, UserConfigInput } from "./config/sources";
import { buildTop20, collectSection, getCachedSection } from "./services/collector";

const app = express();
app.use(cors());
app.use(express.json());

// Serve os arquivos MP3 limpos remuxados via FFmpeg
app.use("/audio", express.static(path.resolve(process.cwd(), "audio_cache")));

app.get("/health", (_req, res) => {
  res.json({ status: "ok", app: "Felipe News Backend" });
});

app.post("/api/sections/:tab", async (req, res) => {
  const tab = req.params.tab as TabKey;
  const cfg = req.body as UserConfigInput;

  try {
    if (tab === "top20") {
      const top = await buildTop20(cfg, false);
      return res.json(top);
    }
    if (tab === "clima") {
      return res.status(400).json({ error: "Clima é consultado diretamente via Open-Meteo" });
    }
    const cached = getCachedSection(tab, cfg);
    if (cached) return res.json(cached);
    const fresh = await collectSection(tab, cfg);
    return res.json(fresh);
  } catch (err: any) {
    return res.status(500).json({ error: err?.message || "Erro interno" });
  }
});

app.post("/api/sections/:tab/refresh", async (req, res) => {
  const tab = req.params.tab as TabKey;
  const cfg = req.body as UserConfigInput;

  try {
    if (tab === "top20") {
      const top = await buildTop20(cfg, true);
      return res.json(top);
    }
    if (tab === "clima") {
      return res.status(400).json({ error: "Clima é consultado diretamente via Open-Meteo" });
    }
    const fresh = await collectSection(tab, cfg);
    return res.json(fresh);
  } catch (err: any) {
    return res.status(500).json({ error: err?.message || "Erro interno" });
  }
});

// Agendamentos automáticos padrão (fuso America/Sao_Paulo)
// Brasil, Mundo e Futebol: a cada 1 hora
cron.schedule(
  "0 * * * *",
  () => {
    console.log("[Cron 1h] Janela de atualização Brasil, Mundo e Futebol");
  },
  { timezone: "America/Sao_Paulo" }
);

// Economia, Local, Tecnologia e Famosos: a cada 6 horas
cron.schedule(
  "0 */6 * * *",
  () => {
    console.log("[Cron 6h] Janela de atualização Economia, Local, Tecnologia e Famosos");
  },
  { timezone: "America/Sao_Paulo" }
);

const PORT = Number(process.env.PORT || 3001);
app.listen(PORT, () => {
  console.log(`Felipe News Backend rodando na porta ${PORT}`);
});
