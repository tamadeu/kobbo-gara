/* Economia de dados: com ela ligada, imagens, vídeos e fontes da web não são baixados.
 * O app liga e desliga pela conexão nativa "gara". */

let dataSaver = false;

const port = browser.runtime.connectNative("gara");
port.onMessage.addListener((message) => {
  if (message && message.action === "dataSaver") {
    dataSaver = Boolean(message.enabled);
  }
});
port.postMessage({ type: "ready" });

browser.webRequest.onBeforeRequest.addListener(
  () => (dataSaver ? { cancel: true } : {}),
  { urls: ["<all_urls>"], types: ["image", "imageset", "media", "font"] },
  ["blocking"]
);
