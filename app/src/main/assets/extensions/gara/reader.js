/* Leitor de página do Gara.
 *
 * Em cada página, avisa o app se ela parece um artigo (isProbablyReaderable). Quando o app
 * pede, monta a versão de leitura com o Readability por cima da página original, que fica
 * escondida e volta intacta ao sair. */

(() => {
  if (window.top !== window) return; // Só na página principal, não em iframes.

  const port = browser.runtime.connectNative("gara");
  let reader = null; // { container, style, scrollY }
  let fontSize = 19;
  let theme = "auto";

  const readerable = () => {
    try {
      return isProbablyReaderable(document);
    } catch (e) {
      return false;
    }
  };

  const post = (message) => {
    try {
      port.postMessage(message);
    } catch (e) {
      /* A página já foi trocada. */
    }
  };

  const CSS = `
    html.gara-reader-on > body { display: none !important; }
    #gara-reader {
      --bg: #FBFBFA; --fg: #12151C; --muted: #5B6170; --line: #E2E5EB; --link: #3B5BFD;
      background: var(--bg); color: var(--fg);
      min-height: 100vh; box-sizing: border-box;
      padding: 24px 20px 120px;
      font: 400 var(--size, 19px)/1.65 Georgia, "Noto Serif", serif;
      -webkit-text-size-adjust: 100%;
    }
    #gara-reader[data-theme="sepia"] { --bg: #F4ECD8; --fg: #3B2F20; --muted: #7A6A55; --line: #E2D6BC; --link: #8A4B12; }
    #gara-reader[data-theme="dark"] { --bg: #0E1014; --fg: #ECEEF2; --muted: #9AA1AF; --line: #262A33; --link: #7B93FF; }
    @media (prefers-color-scheme: dark) {
      #gara-reader[data-theme="auto"] { --bg: #0E1014; --fg: #ECEEF2; --muted: #9AA1AF; --line: #262A33; --link: #7B93FF; }
    }
    #gara-reader .gr-wrap { max-width: 680px; margin: 0 auto; }
    #gara-reader .gr-tools {
      display: flex; gap: 8px; flex-wrap: wrap; align-items: center;
      font: 600 14px/1 system-ui, sans-serif; margin-bottom: 28px;
    }
    #gara-reader .gr-tools button {
      min-width: 44px; height: 40px; padding: 0 14px; border-radius: 999px;
      border: 1px solid var(--line); background: transparent; color: var(--fg); font: inherit;
    }
    #gara-reader .gr-tools button[aria-pressed="true"] { border-color: var(--link); color: var(--link); }
    #gara-reader .gr-tools .gr-space { flex: 1; }
    #gara-reader .gr-site { font: 600 13px/1.3 system-ui, sans-serif; letter-spacing: .06em; text-transform: uppercase; color: var(--muted); }
    #gara-reader h1.gr-title { font: 700 1.6em/1.2 system-ui, sans-serif; letter-spacing: -.01em; margin: 8px 0 10px; }
    #gara-reader .gr-meta { font: 400 14px/1.4 system-ui, sans-serif; color: var(--muted); margin-bottom: 28px; }
    #gara-reader .gr-content img, #gara-reader .gr-content video, #gara-reader .gr-content figure { max-width: 100%; height: auto; }
    #gara-reader .gr-content figure { margin: 1.5em 0; }
    #gara-reader .gr-content figcaption { font-size: .8em; color: var(--muted); }
    #gara-reader .gr-content a { color: var(--link); }
    #gara-reader .gr-content pre, #gara-reader .gr-content code { font-size: .85em; white-space: pre-wrap; word-break: break-word; }
    #gara-reader .gr-content blockquote { margin: 1.2em 0; padding-left: 1em; border-left: 3px solid var(--line); color: var(--muted); }
    #gara-reader .gr-content table { display: block; overflow-x: auto; max-width: 100%; }
    #gara-reader .gr-content h2, #gara-reader .gr-content h3 { font-family: system-ui, sans-serif; line-height: 1.3; }
  `;

  const button = (label, onClick, extra = {}) => {
    const b = document.createElement("button");
    b.type = "button";
    b.textContent = label;
    Object.entries(extra).forEach(([k, v]) => b.setAttribute(k, v));
    b.addEventListener("click", onClick);
    return b;
  };

  const enter = () => {
    if (reader) return true;
    let article = null;
    try {
      article = new Readability(document.cloneNode(true)).parse();
    } catch (e) {
      article = null;
    }
    if (!article || !article.content) return false;

    const style = document.createElement("style");
    style.textContent = CSS;
    document.documentElement.appendChild(style);

    const container = document.createElement("div");
    container.id = "gara-reader";
    container.dataset.theme = theme;
    container.style.setProperty("--size", fontSize + "px");
    container.setAttribute("lang", document.documentElement.lang || "");

    const wrap = document.createElement("div");
    wrap.className = "gr-wrap";

    const tools = document.createElement("div");
    tools.className = "gr-tools";
    const setSize = (delta) => {
      fontSize = Math.min(30, Math.max(14, fontSize + delta));
      container.style.setProperty("--size", fontSize + "px");
    };
    const themeButtons = [];
    const setTheme = (value) => {
      theme = value;
      container.dataset.theme = value;
      themeButtons.forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.value === value)));
    };
    tools.append(
      button("A−", () => setSize(-1), { "aria-label": "Diminuir o texto" }),
      button("A+", () => setSize(1), { "aria-label": "Aumentar o texto" })
    );
    const space = document.createElement("span");
    space.className = "gr-space";
    tools.append(space);
    [["auto", "Auto"], ["sepia", "Sépia"], ["dark", "Escuro"]].forEach(([value, label]) => {
      const b = button(label, () => setTheme(value), { "data-value": value, "aria-pressed": String(value === theme) });
      themeButtons.push(b);
      tools.append(b);
    });

    const site = document.createElement("div");
    site.className = "gr-site";
    site.textContent = article.siteName || location.hostname.replace(/^www\./, "");

    const title = document.createElement("h1");
    title.className = "gr-title";
    title.textContent = article.title || document.title;

    const meta = document.createElement("div");
    meta.className = "gr-meta";
    const minutes = Math.max(1, Math.round((article.length || 0) / 1100));
    meta.textContent = [article.byline, `${minutes} min de leitura`].filter(Boolean).join(" · ");

    const content = document.createElement("div");
    content.className = "gr-content";
    // Conteúdo já limpo pelo Readability (sem scripts), vindo da própria página.
    content.innerHTML = article.content;

    wrap.append(tools, site, title, meta, content);
    container.append(wrap);

    reader = { container, style, scrollY: window.scrollY };
    document.documentElement.appendChild(container);
    document.documentElement.classList.add("gara-reader-on");
    window.scrollTo(0, 0);
    return true;
  };

  const exit = () => {
    if (!reader) return;
    document.documentElement.classList.remove("gara-reader-on");
    reader.container.remove();
    reader.style.remove();
    const y = reader.scrollY;
    reader = null;
    window.scrollTo(0, y);
  };

  // Texto do artigo em blocos, para ouvir em voz alta.
  const paragraphs = () => {
    let article = null;
    try {
      article = new Readability(document.cloneNode(true)).parse();
    } catch (e) {
      article = null;
    }
    const holder = document.createElement("div");
    if (article && article.content) {
      holder.innerHTML = article.content;
    }
    const blocks = Array.from(holder.querySelectorAll("h1, h2, h3, h4, p, li, blockquote, figcaption"))
      .filter((el) => !el.querySelector("p, li")) // Evita repetir o texto de blocos aninhados.
      .map((el) => el.textContent.replace(/\s+/g, " ").trim())
      .filter((text) => text.length > 1);
    const title = (article && article.title) || document.title;
    return {
      type: "paragraphs",
      title,
      lang: document.documentElement.lang || "",
      items: blocks.length ? [title, ...blocks] : [],
    };
  };

  port.onMessage.addListener((message) => {
    if (message && message.action === "paragraphs") {
      post(paragraphs());
      return;
    }
    if (!message || message.action !== "toggle") return;
    if (reader) {
      exit();
      post({ type: "reader", active: false });
    } else {
      const ok = enter();
      post({ type: "reader", active: ok, failed: !ok });
    }
  });

  post({ type: "readerable", value: readerable() });
})();
