/* Script de fundo da extensão do Gara.
 *
 * Economia de dados: com ela ligada, imagens, vídeos e fontes da web não são baixados.
 *
 * Bloqueador de anúncios: usa as regras de domínio da EasyList (linhas "||dominio^"),
 * baixada pelo próprio aparelho e guardada por uma semana. Sites na lista de exceções
 * não têm nada bloqueado.
 *
 * O app manda as configurações pela conexão nativa "gara". */

const EASYLIST_URL = "https://easylist.to/easylist/easylist.txt";
const LIST_MAX_AGE = 7 * 24 * 60 * 60 * 1000;

let dataSaver = false;
let adblock = false;
let allowedSites = new Set();
let blockAlways = new Set(); // ||dominio^
let blockThirdParty = new Set(); // ||dominio^$third-party

const port = browser.runtime.connectNative("gara");

const post = (message) => {
  try {
    port.postMessage(message);
  } catch (e) {
    /* O app ainda não está ouvindo. */
  }
};

port.onMessage.addListener((message) => {
  if (!message) return;
  if (message.action === "dataSaver") {
    dataSaver = Boolean(message.enabled);
  } else if (message.action === "adblock") {
    adblock = Boolean(message.enabled);
    allowedSites = new Set(message.allow || []);
    if (adblock && blockAlways.size === 0) loadList(false);
  } else if (message.action === "updateList") {
    loadList(true);
  }
});
post({ type: "ready" });

// ---- Lista de anúncios ----

const parseList = (text) => {
  const always = [];
  const thirdParty = [];
  const rule = /^\|\|([a-z0-9.-]+\.[a-z]{2,})\^(\$third-party)?$/;
  for (const raw of text.split("\n")) {
    const match = rule.exec(raw.trim());
    if (!match) continue;
    (match[2] ? thirdParty : always).push(match[1]);
  }
  return { always, thirdParty };
};

const useList = (list) => {
  blockAlways = new Set(list.always);
  blockThirdParty = new Set(list.thirdParty);
  post({ type: "adlist", domains: blockAlways.size + blockThirdParty.size });
};

async function loadList(force) {
  const cached = await browser.storage.local.get(["adlist", "adlistAt"]);
  const fresh = cached.adlist && Date.now() - (cached.adlistAt || 0) < LIST_MAX_AGE;
  if (fresh && !force) {
    useList(cached.adlist);
    return;
  }
  try {
    const response = await fetch(EASYLIST_URL, { cache: "no-store" });
    if (!response.ok) throw new Error("HTTP " + response.status);
    const list = parseList(await response.text());
    await browser.storage.local.set({ adlist: list, adlistAt: Date.now() });
    useList(list);
  } catch (e) {
    if (cached.adlist) useList(cached.adlist);
    post({ type: "adlistError", message: String(e) });
  }
}

// ---- Bloqueio ----

const hostOf = (url) => {
  try {
    return new URL(url).hostname.replace(/^www\./, "");
  } catch (e) {
    return "";
  }
};

// O domínio e os domínios acima dele: ads.exemplo.com → exemplo.com.
const parents = function* (host) {
  let current = host;
  while (current.includes(".")) {
    yield current;
    current = current.slice(current.indexOf(".") + 1);
  }
};

const isThirdParty = (host, pageHost) => {
  if (!pageHost) return true;
  const base = (h) => h.split(".").slice(-2).join(".");
  return base(host) !== base(pageHost);
};

const isAd = (details) => {
  const host = hostOf(details.url);
  if (!host) return false;
  const pageHost = hostOf(details.documentUrl || details.originUrl || "");
  if (pageHost && allowedSites.has(pageHost)) return false;
  for (const domain of parents(host)) {
    if (blockAlways.has(domain)) return true;
    if (blockThirdParty.has(domain) && isThirdParty(host, pageHost)) return true;
  }
  return false;
};

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    if (dataSaver && ["image", "imageset", "media", "font"].includes(details.type)) {
      return { cancel: true };
    }
    if (adblock && details.type !== "main_frame" && isAd(details)) {
      return { cancel: true };
    }
    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking"]
);
