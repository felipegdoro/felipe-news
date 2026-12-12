export type TabKey =
  | "top20"
  | "brasil"
  | "mundo"
  | "futebol"
  | "local"
  | "economia"
  | "tecnologia"
  | "clima"
  | "famosos";

export interface UserConfigInput {
  favoriteTeam: string;
  city: string;
  stateCode: string;
  region: string;
  latitude: number;
  longitude: number;
  teamSites?: string;
  localSites?: string;
  extraSitesByTab?: string;
  ttsVoice?: string;
}

export const FRESHNESS_HOURS: Record<Exclude<TabKey, "top20" | "clima">, number> = {
  brasil: 48,
  mundo: 48,
  futebol: 48,
  local: 96,
  economia: 96,
  tecnologia: 96,
  famosos: 96,
};

export const DEFAULT_RSS_SOURCES: Record<string, { name: string; feedUrl: string }[]> = {
  brasil: [
    { name: "G1", feedUrl: "https://g1.globo.com/rss/g1/brasil/" },
    { name: "Revista Oeste", feedUrl: "https://revistaoeste.com/feed/" },
    { name: "Gazeta do Povo", feedUrl: "https://www.gazetadopovo.com.br/feed/rss/brasil.xml" },
    { name: "Jovem Pan", feedUrl: "https://jovempan.com.br/feed" },
  ],
  mundo: [
    { name: "NYTimes", feedUrl: "https://rss.nytimes.com/services/xml/rss/nyt/World.xml" },
    { name: "G1 Mundo", feedUrl: "https://g1.globo.com/rss/g1/mundo/" },
    { name: "El País", feedUrl: "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/section/america/portada" },
    { name: "The Economist", feedUrl: "https://www.economist.com/international/rss.xml" },
  ],
  futebol: [
    { name: "ge", feedUrl: "https://ge.globo.com/rss/ge/futebol/" },
    { name: "Lance!", feedUrl: "https://www.lance.com.br/feed" },
    { name: "Goal", feedUrl: "https://www.goal.com/feeds/br/news" },
  ],
  economia: [
    { name: "InfoMoney", feedUrl: "https://www.infomoney.com.br/feed/" },
    { name: "Jornal Contábil", feedUrl: "https://jornalcontabil.com.br/feed/" },
    { name: "G1 Economia", feedUrl: "https://g1.globo.com/rss/g1/economia/" },
  ],
  tecnologia: [
    { name: "Canaltech", feedUrl: "https://canaltech.com.br/rss/" },
    { name: "TudoCelular", feedUrl: "https://www.tudocelular.com/feed/" },
    { name: "Tecnoblog", feedUrl: "https://tecnoblog.net/feed/" },
    { name: "TechTudo", feedUrl: "https://www.techtudo.com.br/rss/techtudo/" },
    { name: "G1 Tecnologia", feedUrl: "https://g1.globo.com/rss/g1/tecnologia/" },
    { name: "O Vício", feedUrl: "https://ovicio.com.br/feed/" },
  ],
  famosos: [
    { name: "OFuxico", feedUrl: "https://ofuxico.com.br/feed/" },
    { name: "Portal LeoDias", feedUrl: "https://portalleodias.com/feed/" },
    { name: "UOL Splash", feedUrl: "https://www.uol.com.br/splash/celebs/rss.xml" },
  ],
};

// Canais do YouTube por aba (reserva 2x: busca 8 para exibir 4 vídeos; busca 12 para exibir 6 shorts)
export const YOUTUBE_CHANNELS: Record<string, { handle: string; name: string; isShort: boolean }[]> = {
  brasil: [
    { handle: "@cnnbrasil", name: "CNN Brasil", isShort: false },
    { handle: "@gazetadopovo", name: "Gazeta do Povo", isShort: false },
    { handle: "@jovempannews", name: "Jovem Pan News", isShort: false },
    { handle: "@UOL", name: "UOL", isShort: false },
  ],
  mundo: [
    { handle: "@cnnbrasil", name: "CNN Brasil", isShort: false },
    { handle: "@g1globo", name: "G1", isShort: false },
    { handle: "@bbcnewsbrasil", name: "BBC News Brasil", isShort: false },
  ],
  futebol: [
    { handle: "@canaldopedrosa", name: "Canal do Pedrosa", isShort: true },
    { handle: "@insiderfut.01", name: "Insider Fut", isShort: true },
    { handle: "@dribrae", name: "Dribrae", isShort: true },
    { handle: "@cazetv", name: "CazéTV", isShort: true },
    { handle: "@lance", name: "Lance!", isShort: true },
    { handle: "@getv", name: "ge", isShort: true },
  ],
  economia: [
    { handle: "@primopobre", name: "Primo Pobre", isShort: true },
    { handle: "@primorico", name: "Primo Rico", isShort: true },
    { handle: "@infomoney", name: "InfoMoney", isShort: true },
    { handle: "@contabilidadefacilitada", name: "Contabilidade Facilitada", isShort: true },
  ],
  tecnologia: [
    { handle: "@adrenaline", name: "Adrenaline", isShort: true },
    { handle: "@tukemperial", name: "TukEmperial", isShort: true },
    { handle: "@gesieltaveira", name: "Gesiel Taveira", isShort: true },
    { handle: "@gabcodes", name: "GabCodes", isShort: true },
    { handle: "@tecmundo", name: "TecMundo", isShort: true },
    { handle: "@flowgamespodcast", name: "Flow Games", isShort: true },
    { handle: "@ojeanbrito", name: "Jean Brito", isShort: true },
  ],
  famosos: [
    { handle: "@pipocaefofoca", name: "Pipoca e Fofoca", isShort: true },
    { handle: "@famozando", name: "Famozando", isShort: true },
    { handle: "@fofocashortstv", name: "Fofoca Shorts TV", isShort: true },
    { handle: "@blocodefofoca", name: "Bloco de Fofoca", isShort: true },
    { handle: "@leodiastv", name: "LeoDias TV", isShort: true },
    { handle: "@webtvbrasileira", name: "WebTVBrasileira", isShort: true },
  ],
};
