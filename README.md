# Felipe News — Aplicativo Android (APK) + Backend

Projeto completo do aplicativo **Felipe News** em **Kotlin + Jetpack Compose + Android Media3 (ExoPlayer)** com backend em **Node.js + TypeScript + FFmpeg**, pronto para compilar automaticamente em `.apk` pelo GitHub Actions (gratuito, sem precisar instalar Android Studio no PC).

---

## Como gerar e baixar o arquivo `.apk` em 3 minutos (grátis)

1. Crie uma conta (ou entre) no [GitHub](https://github.com).
2. Crie um **repositório novo** (pode ser privado ou público), por exemplo `felipe-news`.
3. Suba todos os arquivos desta pasta mantendo a estrutura (`.github/`, `android/`, `backend/`, `README.md`).
4. Abra a aba **Actions** no seu repositório do GitHub.
5. O workflow **Build Felipe News APK** vai iniciar automaticamente (ou clique em **Run workflow**).
6. Ao terminar (~3 minutos), clique na execução concluída e baixe o artefato **FelipeNews-Android-APK** (`app-debug.apk`).
7. Transfira o `.apk` para o celular Android e toque para instalar (autorize *Instalar apps desconhecidos* se o Android pedir).

---

## O que já funciona direto no celular (mesmo antes de subir o backend)

- **Tela inicial de Escolhas do Usuário (e Configurações):**
  - Time do coração
  - Cidade com busca automática de UF + latitude/longitude (Open-Meteo Geocoding)
  - Região (cidades vizinhas)
  - Sites do time, sites locais e sites extras por aba
  - Rádio de notícias no topo (padrão Jovem Pan 100.9 FM, editável)
  - Voz da narração
- **Clima de [Sua Cidade]:** conectado direto ao Open-Meteo com coordenadas e fuso `America/Sao_Paulo`, layout idêntico ao especificado (cartão `#1D2733`, próximas 12h e próximos 3 dias sem incluir hoje).
- **Painel de Economia:** cotações ao vivo via AwesomeAPI (USD/EUR/GBP com cores invertidas), Ibovespa e bolsas dos EUA via Yahoo Finance, maiores altas/baixas da B3 via Brapi.
- **Placares ao Vivo (Futebol):** atualização automática a cada 1 minuto direto da ESPN (`site.api.espn.com`), autores/minutos com `(P)` e `(C)` e aviso piscando **"Gol do \<Time\> ⚽"** com bola pulando.
- **Rádio e Modo Podcast nativo (Android Media3):** serviço `ForegroundService` + `MediaSessionService` com controles na tela de bloqueio, botão Pular estilo Spotify sem marcar matéria como ouvida, abertura automática da notícia tocando e imunidade a tela apagada, botão de volume e rolagem.

---

## Como ativar a coleta de notícias resumidas + áudios MP3 (Backend)

O diretório `backend/` contém o servidor responsável por:
- Coletar as notícias com corte de frescor em `America/Sao_Paulo` (48h / 96h)
- Limpar o HTML com parser sensível a aspas de atributos
- Deduplicar por URL canônica, slug, conteúdo e tema único (incluindo PL 6.155/2026 e zero duplicatas na Top 20)
- Gerar resumos próprios completos em pt-BR (com reescrita automática se vier curto) e descartar o texto da fonte
- Gerar áudios em paralelo (4 workers) e remuxar com **FFmpeg** em um único MP3 limpo sem cabeçalhos ID3 no meio (chave versionada `-v4`)

### Subindo o backend de graça (Render, Railway ou VPS com Docker)
1. Suba a pasta `backend/` no [Render](https://render.com) ou [Railway](https://railway.app) escolhendo **Docker** (o `Dockerfile` já instala o `ffmpeg`).
2. Configure as variáveis de ambiente do arquivo `backend/.env.example`:
   - `PUBLIC_BASE_URL` (ex.: `https://felipe-news-api.onrender.com`)
   - `GEMINI_API_KEY` (para resumos próprios em pt-BR)
   - `GOOGLE_TTS_API_KEY` (para gerar os MP3 na voz escolhida)
3. No app Android, toque na engrenagem (**Configurações**) e cole a URL do seu servidor em **Servidor Backend Felipe News (URL)**.
