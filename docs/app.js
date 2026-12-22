const REPO = "NuncaMorto/Vida-Academica";
const API_RELEASES = `https://api.github.com/repos/${REPO}/releases?per_page=8`;
const FALLBACK_TAG = "v1.9.34";
const FALLBACK_URL = "https://github.com/NuncaMorto/Vida-Academica/releases/tag/v1.9.34";

const ACCENT_STORAGE_KEY = "vida_academica_site_accent";
const THEME_STORAGE_KEY = "vida_academica_site_theme";

const PALETTES = {
  RED: { name: "Vinho", swatch: "#8c1d35", darkSwatch: "#a82e42" },
  GREEN: { name: "Mata", swatch: "#216b4a", darkSwatch: "#267a54" },
  ORANGE: { name: "Terracota", swatch: "#b54717", darkSwatch: "#bd501e" },
  PURPLE: { name: "Ametista", swatch: "#5f3dc4", darkSwatch: "#7554d1" },
  YELLOW: { name: "Ouro Velho", swatch: "#9a680e", darkSwatch: "#e0ae43" },
  CYAN: { name: "Mineral", swatch: "#126e7b", darkSwatch: "#177c8a" },
  BROWN: { name: "Cacau", swatch: "#734a34", darkSwatch: "#8f6249" },
  PINK: { name: "Rubi", swatch: "#a62660", darkSwatch: "#c43e78" },
  BLUE: { name: "Cobalto", swatch: "#2557b8", darkSwatch: "#356ad1" },
};

const VALID_ACCENTS = new Set(Object.keys(PALETTES));
const PREVIEW_KEYS = ["agenda", "disciplinas", "atividades", "mapa"];

const $ = (id) => document.getElementById(id);

function updateThemeColorMeta() {
  const meta = document.querySelector('meta[name="theme-color"]');
  if (!meta) return;
  const accent = document.documentElement.getAttribute("data-accent") || "RED";
  const isDark = document.documentElement.getAttribute("data-theme") === "dark";
  const info = PALETTES[accent] || PALETTES.RED;
  meta.setAttribute("content", isDark ? info.darkSwatch : info.swatch);
}

function applyAccent(accentKey) {
  const key = VALID_ACCENTS.has(accentKey) ? accentKey : "RED";
  const info = PALETTES[key];
  document.documentElement.setAttribute("data-accent", key);
  try {
    localStorage.setItem(ACCENT_STORAGE_KEY, key);
  } catch {
    // Ignore storage restrictions
  }

  document.querySelectorAll(".palette-option").forEach((btn) => {
    const active = btn.getAttribute("data-accent") === key;
    btn.setAttribute("aria-pressed", active ? "true" : "false");
  });

  const triggerDot = $("palette-trigger-dot");
  if (triggerDot) {
    triggerDot.style.setProperty("--swatch", info.swatch);
  }
  const triggerLabel = $("palette-trigger-label");
  if (triggerLabel) {
    triggerLabel.textContent = info.name;
  }
  const triggerBtn = $("palette-trigger");
  if (triggerBtn) {
    triggerBtn.setAttribute("aria-label", `Paleta de cores: ${info.name}`);
  }

  updateThemeColorMeta();
}

function applyTheme(mode) {
  const theme = mode === "dark" ? "dark" : "light";
  document.documentElement.setAttribute("data-theme", theme);
  try {
    localStorage.setItem(THEME_STORAGE_KEY, theme);
  } catch {
    // Ignore storage restrictions
  }
  const toggleBtn = $("theme-toggle");
  const toggleLabel = $("theme-toggle-label");
  if (toggleBtn && toggleLabel) {
    toggleBtn.setAttribute("aria-pressed", theme === "dark" ? "true" : "false");
    toggleBtn.setAttribute(
      "aria-label",
      theme === "dark" ? "Alternar para tema claro" : "Alternar para tema escuro"
    );
    toggleLabel.textContent = theme === "dark" ? "Claro" : "Escuro";
  }

  updateThemeColorMeta();
}

function setPalettePopoverOpen(open, restoreFocus = false) {
  const trigger = $("palette-trigger");
  const popover = $("palette-popover");
  if (!trigger || !popover) return;
  const shouldOpen = Boolean(open);
  popover.hidden = !shouldOpen;
  trigger.setAttribute("aria-expanded", shouldOpen ? "true" : "false");
  if (!shouldOpen && restoreFocus) {
    trigger.focus();
  }
}

function selectPreviewTab(key) {
  const safeKey = PREVIEW_KEYS.includes(key) ? key : "agenda";

  document.querySelectorAll(".phone-tab").forEach((tab) => {
    const active = tab.getAttribute("data-preview") === safeKey;
    tab.setAttribute("aria-selected", active ? "true" : "false");
    tab.setAttribute("tabindex", active ? "0" : "-1");
  });

  PREVIEW_KEYS.forEach((panelKey) => {
    const panel = $(`preview-${panelKey}`);
    if (panel) {
      panel.hidden = panelKey !== safeKey;
    }
  });

  document.querySelectorAll(".mock-nav-btn[data-preview]").forEach((btn) => {
    const active = btn.getAttribute("data-preview") === safeKey;
    btn.classList.toggle("is-on", active);
    btn.setAttribute("aria-pressed", active ? "true" : "false");
  });
}

function initThemeAndPreviewControls() {
  let savedAccent = "RED";
  let savedTheme =
    window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches
      ? "dark"
      : "light";
  try {
    savedAccent = localStorage.getItem(ACCENT_STORAGE_KEY) || savedAccent;
    savedTheme = localStorage.getItem(THEME_STORAGE_KEY) || savedTheme;
  } catch {
    // Ignore storage restrictions
  }

  applyAccent(savedAccent);
  applyTheme(savedTheme);

  const picker = $("palette-picker");
  const trigger = $("palette-trigger");
  const popover = $("palette-popover");

  if (trigger && popover) {
    trigger.addEventListener("click", (event) => {
      event.stopPropagation();
      setPalettePopoverOpen(popover.hidden);
    });

    popover.querySelectorAll(".palette-option").forEach((btn) => {
      btn.addEventListener("click", () => {
        applyAccent(btn.getAttribute("data-accent") || "RED");
        setPalettePopoverOpen(false, true);
      });
    });

    document.addEventListener("click", (event) => {
      if (popover.hidden) return;
      if (picker && !picker.contains(event.target)) {
        setPalettePopoverOpen(false);
      }
    });

    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape" && !popover.hidden) {
        event.preventDefault();
        setPalettePopoverOpen(false, true);
      }
    });
  }

  const themeBtn = $("theme-toggle");
  if (themeBtn) {
    themeBtn.addEventListener("click", () => {
      const current =
        document.documentElement.getAttribute("data-theme") === "dark" ? "dark" : "light";
      applyTheme(current === "dark" ? "light" : "dark");
    });
  }

  const phoneTabs = Array.from(document.querySelectorAll(".phone-tab"));
  phoneTabs.forEach((tab, index) => {
    tab.addEventListener("click", () => {
      selectPreviewTab(tab.getAttribute("data-preview") || "agenda");
    });
    tab.addEventListener("keydown", (event) => {
      if (event.key !== "ArrowRight" && event.key !== "ArrowLeft") return;
      event.preventDefault();
      const delta = event.key === "ArrowRight" ? 1 : -1;
      const nextTab = phoneTabs[(index + delta + phoneTabs.length) % phoneTabs.length];
      if (nextTab) {
        selectPreviewTab(nextTab.getAttribute("data-preview") || "agenda");
        nextTab.focus();
      }
    });
  });

  document.querySelectorAll(".mock-nav-btn[data-preview]").forEach((btn) => {
    btn.addEventListener("click", () => {
      selectPreviewTab(btn.getAttribute("data-preview") || "agenda");
    });
  });

  selectPreviewTab("agenda");
}

function formatBytes(bytes) {
  if (!bytes || bytes < 1024) return "";
  return `${(bytes / (1024 * 1024)).toFixed(1).replace(".", ",")} MB`;
}

function formatDateBr(isoString) {
  if (!isoString) return "";
  const dt = new Date(isoString);
  if (Number.isNaN(dt.getTime())) return "";
  return dt.toLocaleDateString("pt-BR", { day: "2-digit", month: "short", year: "numeric" });
}

function setStatus(text) {
  const el = $("dl-status");
  if (el) el.textContent = text || "";
}

function appendInlineCodeOnly(parent, text) {
  const parts = String(text || "").split(/(`[^`]+`)/g);
  parts.forEach((part) => {
    if (!part) return;
    if (part.startsWith("`") && part.endsWith("`") && part.length > 2) {
      const code = document.createElement("code");
      code.textContent = part.slice(1, -1);
      parent.appendChild(code);
    } else {
      parent.appendChild(document.createTextNode(part));
    }
  });
}

function appendInlineMarkdown(parent, text, allowBold = true) {
  const source = String(text || "");
  const pattern = allowBold
    ? /(`[^`]+`|\*\*(?:(?!\*\*).)+\*\*|\*[^*\s](?:[^*]*[^*\s])?\*)/g
    : /(`[^`]+`|\*[^*\s](?:[^*]*[^*\s])?\*)/g;

  let lastIndex = 0;
  let match;
  while ((match = pattern.exec(source)) !== null) {
    if (match.index > lastIndex) {
      parent.appendChild(document.createTextNode(source.slice(lastIndex, match.index)));
    }
    const token = match[0];
    if (token.startsWith("`") && token.endsWith("`") && token.length > 2) {
      const code = document.createElement("code");
      code.textContent = token.slice(1, -1);
      parent.appendChild(code);
    } else if (allowBold && token.startsWith("**") && token.endsWith("**") && token.length > 4) {
      const strong = document.createElement("strong");
      appendInlineMarkdown(strong, token.slice(2, -2), false);
      parent.appendChild(strong);
    } else if (token.startsWith("*") && token.endsWith("*") && token.length > 2) {
      const em = document.createElement("em");
      appendInlineCodeOnly(em, token.slice(1, -1));
      parent.appendChild(em);
    } else {
      parent.appendChild(document.createTextNode(token));
    }
    lastIndex = pattern.lastIndex;
  }

  if (lastIndex < source.length) {
    parent.appendChild(document.createTextNode(source.slice(lastIndex)));
  }
}

function renderReleaseNotesSafely(container, markdownBody) {
  if (!container) return;
  container.textContent = "";
  const lines = String(markdownBody || "")
    .replace(/\r/g, "")
    .split("\n")
    .filter((line) => !line.includes("versionCode:") && !line.trim().startsWith("<!--"));

  let currentList = null;

  const flushList = () => {
    if (currentList) {
      container.appendChild(currentList);
      currentList = null;
    }
  };

  lines.forEach((rawLine) => {
    const line = rawLine.trim();
    if (!line) {
      flushList();
      return;
    }
    if (line.startsWith("### ") || line.startsWith("## ")) {
      flushList();
      const heading = document.createElement("h4");
      appendInlineMarkdown(heading, line.replace(/^#{2,4}\s+/, ""));
      container.appendChild(heading);
      return;
    }
    if (line.startsWith("- ") || line.startsWith("* ")) {
      if (!currentList) {
        currentList = document.createElement("ul");
      }
      const li = document.createElement("li");
      appendInlineMarkdown(li, line.slice(2));
      currentList.appendChild(li);
      return;
    }
    flushList();
    const p = document.createElement("p");
    p.className = "release-paragraph";
    appendInlineMarkdown(p, line);
    container.appendChild(p);
  });
  flushList();

  if (!container.childNodes.length) {
    const p = document.createElement("p");
    p.textContent =
      "Consulte os detalhes completos desta compilação na página do lançamento no GitHub.";
    container.appendChild(p);
  }
}

async function resolveSha256(assets, apkName) {
  const shaEl = $("sha-value");
  const capEl = $("sha-caption");
  const copyBtn = $("btn-copy-sha");
  if (!shaEl) return;

  const sumsAsset = (assets || []).find((a) => /sha256/i.test(a.name));
  if (!sumsAsset || !sumsAsset.browser_download_url) {
    shaEl.textContent =
      "Arquivo SHA256SUMS.txt indisponível neste lançamento — verifique na página do GitHub.";
    return;
  }

  try {
    const res = await fetch(sumsAsset.browser_download_url, { cache: "no-store" });
    if (!res.ok) throw new Error("fetch");
    const text = await res.text();
    const lines = text
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean);
    const matchedLine =
      (apkName ? lines.find((l) => l.includes(apkName)) : null) ||
      lines.find((l) => /\.apk/i.test(l)) ||
      lines[0];
    if (!matchedLine) throw new Error("empty");
    const hashToken = matchedLine.split(/\s+/)[0];
    shaEl.textContent = hashToken;
    if (capEl && apkName) {
      capEl.textContent = `SHA-256 referente ao arquivo ${apkName}`;
    }
    if (copyBtn) {
      copyBtn.addEventListener("click", async () => {
        try {
          await navigator.clipboard.writeText(hashToken);
          copyBtn.textContent = "Hash copiado";
          setTimeout(() => {
            copyBtn.textContent = "Copiar hash";
          }, 2200);
        } catch {
          setStatus("Selecione e copie o código SHA-256 exibido.");
        }
      });
    }
  } catch {
    shaEl.textContent =
      "Confira o arquivo SHA256SUMS.txt diretamente na página do lançamento no GitHub.";
  }
}

function triggerFallback(btn, message) {
  btn.removeAttribute("aria-busy");
  if (message) setStatus(message);
  window.location.href = FALLBACK_URL;
}

async function hydrateReleases() {
  const btn = $("btn-dl");
  const dlLabel = $("btn-dl-label");
  const ipaBtn = $("btn-ipa");
  const ghBtn = $("btn-gh");
  const metaEl = $("apk-meta");
  const latestTitle = $("latest-release-title");
  const latestTag = $("latest-release-tag");
  const latestDate = $("latest-release-date");
  const latestNotes = $("latest-release-notes");
  const historyDetails = $("history-details");
  const historyList = $("history-list");

  $("ver-badge").textContent = "v1.9.34 · Beta";

  try {
    const res = await fetch(API_RELEASES, {
      headers: { Accept: "application/vnd.github+json" },
    });
    if (!res.ok) throw new Error("GitHub API");
    const releases = await res.json();
    if (!Array.isArray(releases) || releases.length === 0) {
      throw new Error("Empty releases");
    }

    const latest =
      releases.find((r) => (r.assets || []).some((a) => /\.apk$/i.test(a.name))) ||
      releases[0];
    const tag = latest.tag_name || FALLBACK_TAG;
    const isPre = Boolean(latest.prerelease);
    $("ver-badge").textContent = `${tag}${isPre ? " · Beta" : ""}`;

    const releaseUrl = latest.html_url || FALLBACK_URL;
    if (ghBtn) ghBtn.href = releaseUrl;

    const assets = latest.assets || [];
    const apk =
      assets.find((a) => /\.apk$/i.test(a.name) && !/debug/i.test(a.name)) ||
      assets.find((a) => /\.apk$/i.test(a.name));
    const ipa = assets.find((a) => /\.ipa$/i.test(a.name));

    if (ipa && ipa.browser_download_url && ipaBtn) {
      ipaBtn.href = ipa.browser_download_url;
      ipaBtn.hidden = false;
    }

    const published = formatDateBr(latest.published_at);
    if (apk && apk.browser_download_url && btn) {
      btn.href = apk.browser_download_url;
      btn.setAttribute("download", apk.name);
      if (dlLabel) dlLabel.textContent = `Baixar APK (${tag})`;

      const metaParts = [
        apk.name,
        formatBytes(apk.size),
        published,
        "Android 8.0+",
      ].filter(Boolean);
      if (metaEl) metaEl.textContent = metaParts.join(" · ");

      btn.addEventListener("click", () => {
        setStatus(`Iniciando download de ${apk.name}...`);
      });

      resolveSha256(assets, apk.name);
    } else if (btn) {
      btn.href = releaseUrl;
      resolveSha256(assets, "");
    }

    if (latestTitle) latestTitle.textContent = latest.name || `Vida Acadêmica ${tag}`;
    if (latestTag) latestTag.textContent = `${tag}${isPre ? " · Pre-release" : ""}`;
    if (latestDate) latestDate.textContent = published ? `Publicado em ${published}` : "";
    renderReleaseNotesSafely(latestNotes, latest.body);

    const older = releases.filter((r) => r.id !== latest.id).slice(0, 5);
    if (older.length > 0 && historyDetails && historyList) {
      historyList.textContent = "";
      older.forEach((rel) => {
        const card = document.createElement("article");
        card.className = "history-item";

        const head = document.createElement("div");
        head.className = "history-item-head";

        const title = document.createElement("strong");
        title.textContent = rel.name || rel.tag_name;

        const dateSpan = document.createElement("span");
        dateSpan.className = "release-date tabular";
        dateSpan.textContent = formatDateBr(rel.published_at);

        head.appendChild(title);
        head.appendChild(dateSpan);

        const body = document.createElement("div");
        body.className = "release-notes";
        renderReleaseNotesSafely(body, rel.body);

        card.appendChild(head);
        card.appendChild(body);
        historyList.appendChild(card);
      });
      historyDetails.hidden = false;
    }
  } catch {
    if (latestTitle) latestTitle.textContent = `Vida Acadêmica ${FALLBACK_TAG}`;
    if (latestTag) latestTag.textContent = FALLBACK_TAG;
    if (latestNotes) {
      latestNotes.textContent =
        "Não foi possível carregar as notas automaticamente agora. Abrindo a página da versão v1.9.34 no GitHub para consulta completa.";
    }
    const shaEl = $("sha-value");
    if (shaEl) {
      shaEl.textContent =
        "Confira o arquivo SHA256SUMS.txt na página oficial do lançamento no GitHub.";
    }
    if (btn) {
      btn.addEventListener("click", (e) => {
        if (!btn.hasAttribute("download")) {
          e.preventDefault();
          triggerFallback(btn, "Abrindo a página da versão v1.9.34 no GitHub.");
        }
      });
    }
  }
}

function initScreenshotShowcase() {
  const items = Array.from(document.querySelectorAll(".showcase-item[data-src]"));
  const img = $("showcase-img");
  const counterEl = $("showcase-counter");
  const titleEl = $("showcase-active-title");
  const prevBtn = $("showcase-prev");
  const nextBtn = $("showcase-next");
  const mockup = $("showcase-mockup");
  if (!items.length || !img) return;

  let activeIndex = 0;
  let swapTimer = null;

  // Pré-carrega discretamente as demais capturas para troca instantânea
  items.slice(1).forEach((item) => {
    const src = item.getAttribute("data-src");
    if (src) {
      const preload = new Image();
      preload.src = src;
    }
  });

  function renderIndex(nextIndex, animate = true) {
    const total = items.length;
    activeIndex = ((nextIndex % total) + total) % total;
    const activeItem = items[activeIndex];
    const nextSrc = activeItem.getAttribute("data-src") || "";
    const nextAlt = activeItem.getAttribute("data-alt") || "";
    const nextTitle = activeItem.getAttribute("data-title") || "";

    items.forEach((btn, idx) => {
      const isCurrent = idx === activeIndex;
      btn.classList.toggle("is-active", isCurrent);
      btn.setAttribute("aria-selected", isCurrent ? "true" : "false");
    });

    if (counterEl) {
      counterEl.textContent = `${String(activeIndex + 1).padStart(2, "0")} / ${String(total).padStart(2, "0")}`;
    }
    if (titleEl) {
      titleEl.textContent = nextTitle;
    }

    if (swapTimer) {
      clearTimeout(swapTimer);
      swapTimer = null;
    }

    if (animate && img.getAttribute("src") !== nextSrc) {
      img.classList.add("is-swapping");
      swapTimer = setTimeout(() => {
        img.src = nextSrc;
        img.alt = nextAlt;
        requestAnimationFrame(() => img.classList.remove("is-swapping"));
      }, 90);
    } else {
      img.src = nextSrc;
      img.alt = nextAlt;
      img.classList.remove("is-swapping");
    }
  }

  items.forEach((btn, idx) => {
    btn.addEventListener("click", () => renderIndex(idx));
  });

  if (prevBtn) {
    prevBtn.addEventListener("click", () => renderIndex(activeIndex - 1));
  }
  if (nextBtn) {
    nextBtn.addEventListener("click", () => renderIndex(activeIndex + 1));
  }

  if (mockup) {
    let touchStartX = null;
    mockup.addEventListener("touchstart", (e) => {
      if (e.touches && e.touches.length === 1) {
        touchStartX = e.touches[0].clientX;
      }
    }, { passive: true });
    mockup.addEventListener("touchend", (e) => {
      if (touchStartX === null || !e.changedTouches || !e.changedTouches.length) return;
      const dx = e.changedTouches[0].clientX - touchStartX;
      touchStartX = null;
      if (Math.abs(dx) > 40) {
        renderIndex(dx < 0 ? activeIndex + 1 : activeIndex - 1);
      }
    }, { passive: true });
  }

  renderIndex(0, false);
}

document.addEventListener("DOMContentLoaded", () => {
  initThemeAndPreviewControls();
  initScreenshotShowcase();
  hydrateReleases();
});
