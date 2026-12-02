(function () {
  "use strict";

  const ACCENT_STORAGE_KEY = "vida_academica_site_accent";
  const THEME_STORAGE_KEY = "vida_academica_site_theme";
  const VALID_ACCENTS = new Set([
    "RED",
    "GREEN",
    "ORANGE",
    "PURPLE",
    "YELLOW",
    "CYAN",
    "BROWN",
    "PINK",
    "BLUE",
  ]);
  const ACCENT_THEME_COLORS = {
    RED: "#8c1d35",
    GREEN: "#216b4a",
    ORANGE: "#b54717",
    PURPLE: "#5f3dc4",
    YELLOW: "#9a680e",
    CYAN: "#126e7b",
    BROWN: "#734a34",
    PINK: "#a62660",
    BLUE: "#2557b8",
  };

  const $ = (id) => document.getElementById(id);

  const state = {
    manifest: null,
    flatPages: [],
    pageMap: new Map(),
    currentPageId: null,
    pageCache: new Map(),
    searchIndex: null,
    searchIndexingPromise: null,
    selectedSearchIdx: -1,
    currentSearchResults: [],
    scrollSpyObserver: null,
    headingVisibility: new Map(),
    renderToken: 0,
  };

  /* ------------------------------------------------------------------ */
  /* Theme & Palette Sync                                               */
  /* ------------------------------------------------------------------ */

  function readSavedPreferences() {
    let accent = "RED";
    let theme =
      window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches
        ? "dark"
        : "light";
    try {
      accent = localStorage.getItem(ACCENT_STORAGE_KEY) || accent;
      theme = localStorage.getItem(THEME_STORAGE_KEY) || theme;
    } catch {
      // Ignore storage restrictions
    }
    return { accent, theme };
  }

  function applyAccent(accentKey, persist) {
    const key = VALID_ACCENTS.has(accentKey) ? accentKey : "RED";
    document.documentElement.setAttribute("data-accent", key);
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme && ACCENT_THEME_COLORS[key]) {
      metaTheme.setAttribute("content", ACCENT_THEME_COLORS[key]);
    }
    if (persist) {
      try {
        localStorage.setItem(ACCENT_STORAGE_KEY, key);
      } catch {
        // Ignore storage restrictions
      }
    }
    document.querySelectorAll(".swatch-btn").forEach((btn) => {
      const active = btn.getAttribute("data-accent") === key;
      btn.setAttribute("aria-pressed", active ? "true" : "false");
    });
  }

  function applyTheme(mode, persist) {
    const theme = mode === "dark" ? "dark" : "light";
    document.documentElement.setAttribute("data-theme", theme);
    if (persist) {
      try {
        localStorage.setItem(THEME_STORAGE_KEY, theme);
      } catch {
        // Ignore storage restrictions
      }
    }
    const toggleBtn = $("theme-toggle");
    const toggleLabel = $("theme-toggle-label");
    if (toggleBtn && toggleLabel) {
      toggleBtn.setAttribute("aria-pressed", theme === "dark" ? "true" : "false");
      toggleLabel.textContent = theme === "dark" ? "Claro" : "Escuro";
    }
  }

  function initThemeControls() {
    const prefs = readSavedPreferences();
    applyAccent(prefs.accent, false);
    applyTheme(prefs.theme, false);

    document.querySelectorAll(".swatch-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        applyAccent(btn.getAttribute("data-accent") || "RED", true);
      });
    });

    const themeBtn = $("theme-toggle");
    if (themeBtn) {
      themeBtn.addEventListener("click", () => {
        const current =
          document.documentElement.getAttribute("data-theme") === "dark" ? "dark" : "light";
        applyTheme(current === "dark" ? "light" : "dark", true);
      });
    }

    window.addEventListener("storage", (e) => {
      if (e.key === ACCENT_STORAGE_KEY && e.newValue) {
        applyAccent(e.newValue, false);
      }
      if (e.key === THEME_STORAGE_KEY && e.newValue) {
        applyTheme(e.newValue, false);
      }
    });
  }

  // Apply saved palette & theme immediately to minimize initial flash
  (function applyEarlyPrefs() {
    const prefs = readSavedPreferences();
    document.documentElement.setAttribute(
      "data-accent",
      VALID_ACCENTS.has(prefs.accent) ? prefs.accent : "RED"
    );
    document.documentElement.setAttribute(
      "data-theme",
      prefs.theme === "dark" ? "dark" : "light"
    );
  })();

  /* ------------------------------------------------------------------ */
  /* Utilities                                                          */
  /* ------------------------------------------------------------------ */

  function normalizeText(str) {
    return String(str || "")
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .toLowerCase();
  }

  function createChevronSvg() {
    const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("class", "sidebar-chevron");
    svg.setAttribute("viewBox", "0 0 24 24");
    svg.setAttribute("fill", "none");
    svg.setAttribute("stroke", "currentColor");
    svg.setAttribute("stroke-width", "2.2");
    svg.setAttribute("stroke-linecap", "round");
    svg.setAttribute("stroke-linejoin", "round");
    svg.setAttribute("aria-hidden", "true");
    const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", "m6 9 6 6 6-6");
    svg.appendChild(path);
    return svg;
  }

  function buildPageHref(pageId, hash) {
    const url = new URL(window.location.href);
    url.search = "";
    url.searchParams.set("p", pageId);
    url.hash = hash ? `#${hash}` : "";
    return `${url.pathname}${url.search}${url.hash}`;
  }

  function parseLocationRoute() {
    const params = new URLSearchParams(window.location.search);
    let pageId = params.get("p") || "";
    pageId = pageId.replace(/^\/+|\/+$/g, "").replace(/\.md$/i, "");
    const hash = window.location.hash ? window.location.hash.slice(1) : "";
    return { pageId, hash };
  }

  /* ------------------------------------------------------------------ */
  /* Mobile Drawer                                                      */
  /* ------------------------------------------------------------------ */

  function isDrawerMobile() {
    return window.matchMedia && window.matchMedia("(max-width: 1024px)").matches;
  }

  function openDrawer() {
    const sidebar = $("docs-sidebar");
    const backdrop = $("docs-backdrop");
    const toggle = $("drawer-toggle");
    const closeBtn = $("drawer-close");
    if (!sidebar) return;

    sidebar.classList.add("is-open");
    if (backdrop) backdrop.hidden = false;
    document.body.classList.add("drawer-open");
    if (toggle) toggle.setAttribute("aria-expanded", "true");
    if (closeBtn) closeBtn.focus();
  }

  function closeDrawer(restoreFocus) {
    const sidebar = $("docs-sidebar");
    const backdrop = $("docs-backdrop");
    const toggle = $("drawer-toggle");
    if (!sidebar || !sidebar.classList.contains("is-open")) return;

    sidebar.classList.remove("is-open");
    if (backdrop) backdrop.hidden = true;
    document.body.classList.remove("drawer-open");
    if (toggle) toggle.setAttribute("aria-expanded", "false");
    if (restoreFocus && toggle) toggle.focus();
  }

  function initDrawerControls() {
    const toggle = $("drawer-toggle");
    const closeBtn = $("drawer-close");
    const backdrop = $("docs-backdrop");

    if (toggle) {
      toggle.addEventListener("click", () => {
        const sidebar = $("docs-sidebar");
        if (sidebar && sidebar.classList.contains("is-open")) {
          closeDrawer(true);
        } else {
          openDrawer();
        }
      });
    }

    if (closeBtn) {
      closeBtn.addEventListener("click", () => closeDrawer(true));
    }

    if (backdrop) {
      backdrop.addEventListener("click", () => closeDrawer(true));
    }

    window.addEventListener("resize", () => {
      if (!isDrawerMobile()) {
        closeDrawer(false);
      }
    });
  }

  /* ------------------------------------------------------------------ */
  /* Sidebar Rendering & Keyboard Navigation                            */
  /* ------------------------------------------------------------------ */

  function renderSidebar(manifest) {
    const nav = $("sidebar-nav");
    if (!nav) return;
    nav.textContent = "";

    (manifest.sections || []).forEach((section) => {
      const group = document.createElement("div");
      group.className = "sidebar-group";
      group.dataset.sectionId = section.id;

      const listId = `sidebar-group-${section.id}`;
      const toggleBtn = document.createElement("button");
      toggleBtn.type = "button";
      toggleBtn.className = "sidebar-group-toggle";
      toggleBtn.setAttribute("aria-expanded", "true");
      toggleBtn.setAttribute("aria-controls", listId);

      const labelSpan = document.createElement("span");
      labelSpan.textContent = section.title;
      toggleBtn.appendChild(labelSpan);
      toggleBtn.appendChild(createChevronSvg());

      const list = document.createElement("ul");
      list.className = "sidebar-list";
      list.id = listId;

      toggleBtn.addEventListener("click", () => {
        const expanded = toggleBtn.getAttribute("aria-expanded") === "true";
        toggleBtn.setAttribute("aria-expanded", expanded ? "false" : "true");
        list.hidden = expanded;
      });

      (section.pages || []).forEach((page) => {
        const li = document.createElement("li");
        const a = document.createElement("a");
        a.className = "sidebar-link";
        a.href = buildPageHref(page.id);
        a.dataset.docPage = page.id;
        a.textContent = page.title;
        li.appendChild(a);
        list.appendChild(li);
      });

      group.appendChild(toggleBtn);
      group.appendChild(list);
      nav.appendChild(group);
    });

    nav.addEventListener("keydown", (e) => {
      if (!["ArrowDown", "ArrowUp", "Home", "End"].includes(e.key)) return;
      const focusable = Array.from(
        nav.querySelectorAll(".sidebar-group-toggle, .sidebar-link")
      ).filter((el) => {
        const list = el.closest(".sidebar-list");
        return !list || !list.hidden;
      });
      const idx = focusable.indexOf(document.activeElement);
      if (idx < 0 || focusable.length === 0) return;

      e.preventDefault();
      let nextIdx = idx;
      if (e.key === "ArrowDown") nextIdx = (idx + 1) % focusable.length;
      else if (e.key === "ArrowUp") nextIdx = (idx - 1 + focusable.length) % focusable.length;
      else if (e.key === "Home") nextIdx = 0;
      else if (e.key === "End") nextIdx = focusable.length - 1;
      focusable[nextIdx].focus();
    });
  }

  function updateActiveSidebar(pageId) {
    const nav = $("sidebar-nav");
    if (!nav) return;

    nav.querySelectorAll(".sidebar-link").forEach((link) => {
      const isActive = link.dataset.docPage === pageId;
      link.classList.toggle("is-active", isActive);
      if (isActive) {
        link.setAttribute("aria-current", "page");
        const group = link.closest(".sidebar-group");
        if (group) {
          const toggle = group.querySelector(".sidebar-group-toggle");
          const list = group.querySelector(".sidebar-list");
          if (toggle && list) {
            toggle.setAttribute("aria-expanded", "true");
            list.hidden = false;
          }
        }
      } else {
        link.removeAttribute("aria-current");
      }
    });
  }

  /* ------------------------------------------------------------------ */
  /* Breadcrumb, Pager & Edit Link                                      */
  /* ------------------------------------------------------------------ */

  function renderBreadcrumb(pageEntry) {
    const bc = $("doc-breadcrumb");
    if (!bc) return;
    bc.textContent = "";

    const defaultId = state.manifest.defaultPage || "introducao";
    const rootLink = document.createElement("a");
    rootLink.href = buildPageHref(defaultId);
    rootLink.dataset.docPage = defaultId;
    rootLink.textContent = "Documentação";
    bc.appendChild(rootLink);

    const addSep = () => {
      const sep = document.createElement("span");
      sep.className = "breadcrumb-sep";
      sep.setAttribute("aria-hidden", "true");
      sep.textContent = "›";
      bc.appendChild(sep);
    };

    if (pageEntry) {
      addSep();
      const secSpan = document.createElement("span");
      secSpan.textContent = pageEntry.sectionTitle;
      bc.appendChild(secSpan);

      addSep();
      const curSpan = document.createElement("span");
      curSpan.className = "breadcrumb-current";
      curSpan.setAttribute("aria-current", "page");
      curSpan.textContent = pageEntry.title;
      bc.appendChild(curSpan);
    } else {
      addSep();
      const curSpan = document.createElement("span");
      curSpan.className = "breadcrumb-current";
      curSpan.setAttribute("aria-current", "page");
      curSpan.textContent = "Página não encontrada";
      bc.appendChild(curSpan);
    }
  }

  function renderPager(pageEntry) {
    const pager = $("doc-pager");
    if (!pager) return;
    pager.textContent = "";
    if (!pageEntry) return;

    const prev = state.flatPages[pageEntry.index - 1] || null;
    const next = state.flatPages[pageEntry.index + 1] || null;

    if (prev) {
      const a = document.createElement("a");
      a.className = "pager-card pager-card--prev";
      a.href = buildPageHref(prev.id);
      a.dataset.docPage = prev.id;

      const label = document.createElement("span");
      label.className = "pager-label";
      label.textContent = "← Anterior";

      const title = document.createElement("span");
      title.className = "pager-title";
      title.textContent = prev.title;

      a.appendChild(label);
      a.appendChild(title);
      pager.appendChild(a);
    }

    if (next) {
      const a = document.createElement("a");
      a.className = "pager-card pager-card--next";
      a.href = buildPageHref(next.id);
      a.dataset.docPage = next.id;

      const label = document.createElement("span");
      label.className = "pager-label";
      label.textContent = "Próximo →";

      const title = document.createElement("span");
      title.className = "pager-title";
      title.textContent = next.title;

      a.appendChild(label);
      a.appendChild(title);
      pager.appendChild(a);
    }
  }

  function updateEditLink(pageEntry) {
    const editLink = $("doc-edit-link");
    if (!editLink || !state.manifest) return;

    if (!pageEntry) {
      editLink.hidden = true;
      return;
    }

    editLink.hidden = false;
    const repo = state.manifest.repo || "NuncaMorto/Vida-Academica";
    const branch = state.manifest.editBranch || "develop";
    const cleanFile = String(pageEntry.file || "").replace(/^\.?\//, "");
    editLink.href = `https://github.com/${repo}/edit/${branch}/docs/docs/${cleanFile}`;
  }

  /* ------------------------------------------------------------------ */
  /* Table of Contents & ScrollSpy                                      */
  /* ------------------------------------------------------------------ */

  function setActiveTocId(activeId) {
    [ $("toc-desktop-list"), $("toc-mobile-list") ].forEach((container) => {
      if (!container) return;
      container.querySelectorAll(".toc-link").forEach((link) => {
        const match = link.dataset.docHash === activeId;
        link.classList.toggle("is-active", match);
        if (match) {
          link.setAttribute("aria-current", "true");
        } else {
          link.removeAttribute("aria-current");
        }
      });
    });
  }

  function setupScrollSpy(tocItems) {
    if (state.scrollSpyObserver) {
      state.scrollSpyObserver.disconnect();
      state.scrollSpyObserver = null;
    }
    state.headingVisibility.clear();

    if (!tocItems || tocItems.length === 0) return;

    const article = $("doc-article");
    if (!article) return;

    const headingEls = tocItems
      .map((item) => document.getElementById(item.id))
      .filter(Boolean);

    if (headingEls.length === 0) return;

    setActiveTocId(headingEls[0].id);

    if (!("IntersectionObserver" in window)) return;

    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          state.headingVisibility.set(entry.target.id, entry.isIntersecting);
        });

        const visible = headingEls.find((el) => state.headingVisibility.get(el.id));
        if (visible) {
          setActiveTocId(visible.id);
          return;
        }

        // Fallback: highlight the last heading scrolled past the header line
        let passed = headingEls[0].id;
        for (let i = 0; i < headingEls.length; i += 1) {
          const rect = headingEls[i].getBoundingClientRect();
          if (rect.top <= 130) {
            passed = headingEls[i].id;
          } else {
            break;
          }
        }
        setActiveTocId(passed);
      },
      {
        rootMargin: "-90px 0px -65% 0px",
        threshold: [0, 1],
      }
    );

    headingEls.forEach((el) => observer.observe(el));
    state.scrollSpyObserver = observer;
  }

  function renderToc(tocItems) {
    const desktopAside = $("docs-toc");
    const desktopList = $("toc-desktop-list");
    const mobileDetails = $("toc-mobile");
    const mobileList = $("toc-mobile-list");

    const items = Array.isArray(tocItems) ? tocItems : [];
    const hasItems = items.length > 0;

    if (desktopAside) desktopAside.hidden = !hasItems;
    if (mobileDetails) {
      mobileDetails.hidden = !hasItems;
      mobileDetails.open = false;
    }

    [desktopList, mobileList].forEach((container) => {
      if (!container) return;
      container.textContent = "";
      items.forEach((item) => {
        const a = document.createElement("a");
        a.className = `toc-link ${item.level === 3 ? "is-h3" : "is-h2"}`;
        a.href = `#${item.id}`;
        a.dataset.docHash = item.id;
        a.textContent = item.text;
        container.appendChild(a);
      });
    });

    setupScrollSpy(items);
  }

  /* ------------------------------------------------------------------ */
  /* Copy Code Delegation                                               */
  /* ------------------------------------------------------------------ */

  async function copyTextToClipboard(text) {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      await navigator.clipboard.writeText(text);
      return;
    }
    const ta = document.createElement("textarea");
    ta.value = text;
    ta.setAttribute("readonly", "");
    ta.style.position = "fixed";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    const ok = document.execCommand("copy");
    document.body.removeChild(ta);
    if (!ok) throw new Error("Copy failed");
  }

  function initArticleInteractions() {
    const article = $("doc-article");
    if (!article) return;

    article.addEventListener("click", async (e) => {
      const copyBtn = e.target.closest(".code-copy-btn");
      if (!copyBtn) return;

      const block = copyBtn.closest(".code-block");
      const codeEl = block ? block.querySelector("pre code") : null;
      if (!codeEl) return;

      try {
        await copyTextToClipboard(codeEl.textContent || "");
        copyBtn.textContent = "Copiado!";
        copyBtn.classList.add("is-copied");
        if (copyBtn._resetTimer) clearTimeout(copyBtn._resetTimer);
        copyBtn._resetTimer = setTimeout(() => {
          copyBtn.textContent = "Copiar";
          copyBtn.classList.remove("is-copied");
        }, 2000);
      } catch {
        copyBtn.textContent = "Erro ao copiar";
        setTimeout(() => {
          copyBtn.textContent = "Copiar";
        }, 2000);
      }
    });
  }

  /* ------------------------------------------------------------------ */
  /* Page Fetching & Navigation                                         */
  /* ------------------------------------------------------------------ */

  async function fetchMarkdown(file) {
    const cleanFile = String(file || "").replace(/^\.?\//, "");
    if (state.pageCache.has(cleanFile)) {
      return state.pageCache.get(cleanFile);
    }
    const res = await fetch(`./${cleanFile}`);
    if (!res.ok) {
      throw new Error(`HTTP ${res.status}`);
    }
    const text = await res.text();
    state.pageCache.set(cleanFile, text);
    return text;
  }

  function scrollToTargetHash(hash) {
    if (!hash) {
      window.scrollTo({ top: 0, behavior: "auto" });
      return;
    }
    let target = document.getElementById(hash);
    if (!target && window.DocsMarkdown) {
      const slugged = window.DocsMarkdown.slugify(decodeURIComponent(hash));
      target = document.getElementById(slugged);
    }
    if (target) {
      target.scrollIntoView({ behavior: "smooth", block: "start" });
      setActiveTocId(target.id);
    } else {
      window.scrollTo({ top: 0, behavior: "auto" });
    }
  }

  function renderNotFound(requestedId) {
    const article = $("doc-article");
    if (!article) return;
    article.textContent = "";

    const h1 = document.createElement("h1");
    h1.textContent = "Página não encontrada";
    article.appendChild(h1);

    const box = document.createElement("div");
    box.className = "doc-error-box";

    const p = document.createElement("p");
    p.textContent = requestedId
      ? `Não encontramos o documento "${requestedId}" no índice atual da documentação.`
      : "O endereço solicitado não corresponde a uma página da documentação.";

    const actions = document.createElement("div");
    actions.className = "doc-error-actions";

    const defaultId = state.manifest.defaultPage || "introducao";
    const homeBtn = document.createElement("a");
    homeBtn.className = "doc-action-btn";
    homeBtn.href = buildPageHref(defaultId);
    homeBtn.dataset.docPage = defaultId;
    homeBtn.textContent = "Ir para Visão Geral";

    const searchBtn = document.createElement("button");
    searchBtn.type = "button";
    searchBtn.className = "doc-action-btn";
    searchBtn.textContent = "Buscar na documentação";
    searchBtn.addEventListener("click", openSearchDialog);

    actions.appendChild(homeBtn);
    actions.appendChild(searchBtn);
    box.appendChild(p);
    box.appendChild(actions);
    article.appendChild(box);

    renderToc([]);
    renderBreadcrumb(null);
    renderPager(null);
    updateEditLink(null);
    updateActiveSidebar("");
    document.title = `Página não encontrada · ${state.manifest.title}`;
  }

  function renderLoadError(pageEntry, errMsg) {
    const article = $("doc-article");
    if (!article) return;
    article.textContent = "";

    const h1 = document.createElement("h1");
    h1.textContent = pageEntry.title;
    article.appendChild(h1);

    const box = document.createElement("div");
    box.className = "doc-error-box";

    const p = document.createElement("p");
    p.textContent = `Não foi possível carregar este conteúdo agora (${errMsg}). Verifique sua conexão ou abra o arquivo diretamente no GitHub.`;

    const actions = document.createElement("div");
    actions.className = "doc-error-actions";

    const retryBtn = document.createElement("button");
    retryBtn.type = "button";
    retryBtn.className = "doc-action-btn";
    retryBtn.textContent = "Tentar novamente";
    retryBtn.addEventListener("click", () => {
      state.pageCache.delete(String(pageEntry.file || "").replace(/^\.?\//, ""));
      loadPage(pageEntry.id, "", { pushHistory: false });
    });

    actions.appendChild(retryBtn);
    box.appendChild(p);
    box.appendChild(actions);
    article.appendChild(box);
    renderToc([]);
  }

  async function loadPage(requestedId, hash, options) {
    const opts = options || {};
    if (!state.manifest) return;

    const targetId = requestedId || state.manifest.defaultPage || "introducao";
    const pageEntry = state.pageMap.get(targetId);

    if (opts.pushHistory) {
      const nextUrl = buildPageHref(targetId, hash);
      window.history.pushState({ pageId: targetId, hash: hash || "" }, "", nextUrl);
    }

    if (!pageEntry) {
      state.currentPageId = null;
      renderNotFound(targetId);
      return;
    }

    const token = ++state.renderToken;
    const samePage = state.currentPageId === pageEntry.id && !opts.forceReload;

    if (samePage && hash) {
      scrollToTargetHash(hash);
      return;
    }

    state.currentPageId = pageEntry.id;
    updateActiveSidebar(pageEntry.id);
    renderBreadcrumb(pageEntry);
    renderPager(pageEntry);
    updateEditLink(pageEntry);

    document.title = `${pageEntry.title} · ${state.manifest.title}`;
    const metaDesc = document.querySelector('meta[name="description"]');
    if (metaDesc && pageEntry.description) {
      metaDesc.setAttribute("content", pageEntry.description);
    }

    const article = $("doc-article");
    if (article && !state.pageCache.has(String(pageEntry.file || "").replace(/^\.?\//, ""))) {
      article.textContent = "";
      const loading = document.createElement("div");
      loading.className = "doc-loading";
      loading.setAttribute("role", "status");
      loading.textContent = "Carregando página…";
      article.appendChild(loading);
    }

    try {
      const markdown = await fetchMarkdown(pageEntry.file);
      if (token !== state.renderToken) return;

      if (!window.DocsMarkdown) {
        throw new Error("Renderer indisponível");
      }

      const rendered = window.DocsMarkdown.render(markdown, {
        currentFile: pageEntry.file,
        document,
      });

      if (article) {
        article.textContent = "";
        article.appendChild(rendered.fragment);
      }

      renderToc(rendered.toc);
      scrollToTargetHash(hash);
    } catch (err) {
      if (token !== state.renderToken) return;
      renderLoadError(pageEntry, err && err.message ? err.message : "erro desconhecido");
    }
  }

  function navigateTo(pageId, hash) {
    closeDrawer(false);
    const mobileToc = $("toc-mobile");
    if (mobileToc) mobileToc.open = false;
    loadPage(pageId, hash || "", { pushHistory: true });
  }

  function initLinkInterception() {
    document.addEventListener("click", (e) => {
      if (e.defaultPrevented || e.button !== 0) return;
      if (e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;

      const anchor = e.target.closest("a");
      if (!anchor) return;

      if (anchor.classList.contains("sidebar-ext-link")) {
        closeDrawer(false);
        return;
      }

      const targetPage = anchor.dataset.docPage;
      const targetHash = anchor.dataset.docHash || "";

      if (targetPage) {
        e.preventDefault();
        navigateTo(targetPage, targetHash);
        return;
      }

      if (targetHash || (anchor.getAttribute("href") || "").startsWith("#")) {
        const rawHref = anchor.getAttribute("href") || "";
        const hashName = targetHash || rawHref.slice(1);
        if (hashName) {
          e.preventDefault();
          const mobileToc = $("toc-mobile");
          if (mobileToc) mobileToc.open = false;
          const nextUrl = buildPageHref(
            state.currentPageId || state.manifest.defaultPage || "introducao",
            hashName
          );
          window.history.pushState(
            { pageId: state.currentPageId, hash: hashName },
            "",
            nextUrl
          );
          scrollToTargetHash(hashName);
        }
      }
    });

    window.addEventListener("popstate", () => {
      const route = parseLocationRoute();
      loadPage(route.pageId, route.hash, { pushHistory: false, forceReload: false });
    });

    const topBtn = $("doc-top-btn");
    if (topBtn) {
      topBtn.addEventListener("click", () => {
        window.scrollTo({ top: 0, behavior: "smooth" });
      });
    }
  }

  /* ------------------------------------------------------------------ */
  /* Search Modal & Indexing                                            */
  /* ------------------------------------------------------------------ */

  async function ensureSearchIndex() {
    if (state.searchIndex) return state.searchIndex;
    if (state.searchIndexingPromise) return state.searchIndexingPromise;

    state.searchIndexingPromise = (async () => {
      const statusEl = $("search-status");
      if (statusEl) statusEl.textContent = "Indexando páginas da documentação…";

      const entries = await Promise.all(
        state.flatPages.map(async (page) => {
          let extracted = { title: page.title, headings: [], plainText: "" };
          try {
            const md = await fetchMarkdown(page.file);
            if (window.DocsMarkdown && window.DocsMarkdown.extractSearchData) {
              extracted = window.DocsMarkdown.extractSearchData(md);
            }
          } catch {
            // Keep metadata fallback if page fails to fetch
          }
          return {
            page,
            headings: extracted.headings || [],
            plainText: extracted.plainText || "",
            normTitle: normalizeText(page.title),
            normDesc: normalizeText(page.description || ""),
            normSection: normalizeText(page.sectionTitle),
            normPlain: normalizeText(extracted.plainText || ""),
          };
        })
      );

      state.searchIndex = entries;
      return entries;
    })();

    return state.searchIndexingPromise;
  }

  function appendHighlightedText(parent, text, terms) {
    const raw = String(text || "");
    if (!terms || terms.length === 0) {
      parent.appendChild(document.createTextNode(raw));
      return;
    }

    const norm = normalizeText(raw);
    const ranges = [];
    terms.forEach((term) => {
      if (!term) return;
      let pos = 0;
      while (pos < norm.length) {
        const idx = norm.indexOf(term, pos);
        if (idx < 0) break;
        ranges.push([idx, idx + term.length]);
        pos = idx + term.length;
      }
    });

    if (ranges.length === 0 || norm.length !== raw.length) {
      parent.appendChild(document.createTextNode(raw));
      return;
    }

    ranges.sort((a, b) => a[0] - b[0]);
    const merged = [];
    ranges.forEach(([s, e]) => {
      if (merged.length === 0 || s > merged[merged.length - 1][1]) {
        merged.push([s, e]);
      } else {
        merged[merged.length - 1][1] = Math.max(merged[merged.length - 1][1], e);
      }
    });

    let cursor = 0;
    merged.forEach(([s, e]) => {
      if (s > cursor) {
        parent.appendChild(document.createTextNode(raw.slice(cursor, s)));
      }
      const mark = document.createElement("mark");
      mark.textContent = raw.slice(s, e);
      parent.appendChild(mark);
      cursor = e;
    });
    if (cursor < raw.length) {
      parent.appendChild(document.createTextNode(raw.slice(cursor)));
    }
  }

  function extractSnippet(plainText, normPlain, terms) {
    if (!plainText) return "";
    let firstIdx = -1;
    for (let i = 0; i < terms.length; i += 1) {
      const idx = normPlain.indexOf(terms[i]);
      if (idx >= 0 && (firstIdx < 0 || idx < firstIdx)) {
        firstIdx = idx;
      }
    }
    if (firstIdx < 0) {
      return plainText.length > 130 ? `${plainText.slice(0, 127)}…` : plainText;
    }
    const start = Math.max(0, firstIdx - 45);
    const end = Math.min(plainText.length, firstIdx + 100);
    const prefix = start > 0 ? "…" : "";
    const suffix = end < plainText.length ? "…" : "";
    return `${prefix}${plainText.slice(start, end).trim()}${suffix}`;
  }

  function searchDocs(query) {
    const entries = state.searchIndex || [];
    const normQuery = normalizeText(query).trim();
    if (!normQuery) {
      return entries.slice(0, 6).map((entry) => ({
        pageId: entry.page.id,
        hash: "",
        sectionTitle: entry.page.sectionTitle,
        title: entry.page.title,
        snippet: entry.page.description || "",
        score: 1,
        terms: [],
      }));
    }

    const terms = normQuery.split(/\s+/).filter(Boolean);
    const matches = [];

    entries.forEach((entry) => {
      const combinedNorm = `${entry.normTitle} ${entry.normSection} ${entry.normDesc} ${entry.normPlain}`;
      if (!terms.every((t) => combinedNorm.includes(t))) return;

      let score = 0;
      if (entry.normTitle.includes(normQuery)) score += 120;
      terms.forEach((t) => {
        if (entry.normTitle.includes(t)) score += 45;
        if (entry.normDesc.includes(t)) score += 20;
        if (entry.normSection.includes(t)) score += 12;
        if (entry.normPlain.includes(t)) score += 6;
      });

      // Check matching H2/H3 heading for direct deep link
      let bestHeading = null;
      let bestHeadingScore = 0;
      entry.headings.forEach((h) => {
        const nh = normalizeText(h.text);
        let hs = 0;
        if (nh.includes(normQuery)) hs += 80;
        terms.forEach((t) => {
          if (nh.includes(t)) hs += 25;
        });
        if (hs > bestHeadingScore) {
          bestHeadingScore = hs;
          bestHeading = h;
        }
      });

      score += bestHeadingScore;

      const useHeadingHash = bestHeading && bestHeadingScore >= 25 ? bestHeading.id : "";
      const titleDisplay =
        useHeadingHash && !entry.normTitle.includes(normQuery)
          ? `${entry.page.title} › ${bestHeading.text}`
          : entry.page.title;

      const snippet = extractSnippet(entry.plainText, entry.normPlain, terms) || entry.page.description;

      matches.push({
        pageId: entry.page.id,
        hash: useHeadingHash,
        sectionTitle: entry.page.sectionTitle,
        title: titleDisplay,
        snippet,
        score,
        terms,
      });
    });

    matches.sort((a, b) => b.score - a.score);
    return matches.slice(0, 12);
  }

  function renderSearchResults(results, query) {
    const list = $("search-results");
    const status = $("search-status");
    if (!list) return;

    list.textContent = "";
    state.currentSearchResults = results;
    state.selectedSearchIdx = results.length > 0 ? 0 : -1;

    const hasQuery = Boolean(query && query.trim());
    if (status) {
      if (!hasQuery) {
        status.textContent = "Acesso rápido";
      } else {
        status.textContent =
          results.length === 1
            ? "1 resultado encontrado"
            : `${results.length} resultados encontrados`;
      }
    }

    if (results.length === 0) {
      const empty = document.createElement("li");
      empty.className = "search-empty";
      empty.textContent = `Nenhum resultado encontrado para "${query.trim()}". Tente outro termo (ex.: faltas, PDF, UniFFI, Compose, mapa).`;
      list.appendChild(empty);
      return;
    }

    results.forEach((item, idx) => {
      const li = document.createElement("li");
      li.setAttribute("role", "option");
      li.setAttribute("aria-selected", idx === 0 ? "true" : "false");

      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = `search-result-btn${idx === 0 ? " is-selected" : ""}`;
      btn.dataset.resultIdx = String(idx);

      const meta = document.createElement("span");
      meta.className = "search-result-meta";
      meta.textContent = item.sectionTitle;

      const title = document.createElement("span");
      title.className = "search-result-title";
      appendHighlightedText(title, item.title, item.terms);

      const snippet = document.createElement("span");
      snippet.className = "search-result-snippet";
      appendHighlightedText(snippet, item.snippet, item.terms);

      btn.appendChild(meta);
      btn.appendChild(title);
      if (item.snippet) btn.appendChild(snippet);

      btn.addEventListener("click", () => activateSearchResult(idx));
      li.appendChild(btn);
      list.appendChild(li);
    });
  }

  function updateSearchSelection(nextIdx) {
    const list = $("search-results");
    if (!list || state.currentSearchResults.length === 0) return;

    const total = state.currentSearchResults.length;
    const idx = ((nextIdx % total) + total) % total;
    state.selectedSearchIdx = idx;

    const options = list.querySelectorAll('[role="option"]');
    options.forEach((opt, i) => {
      const selected = i === idx;
      opt.setAttribute("aria-selected", selected ? "true" : "false");
      const btn = opt.querySelector(".search-result-btn");
      if (btn) {
        btn.classList.toggle("is-selected", selected);
        if (selected) btn.scrollIntoView({ block: "nearest" });
      }
    });
  }

  function activateSearchResult(idx) {
    const item = state.currentSearchResults[idx];
    if (!item) return;
    closeSearchDialog();
    navigateTo(item.pageId, item.hash);
  }

  async function openSearchDialog() {
    const dialog = $("search-dialog");
    const input = $("search-input");
    if (!dialog) return;

    closeDrawer(false);
    if (!dialog.open) {
      if (typeof dialog.showModal === "function") {
        dialog.showModal();
      } else {
        dialog.setAttribute("open", "");
      }
    }

    if (input) {
      input.focus();
      input.select();
    }

    await ensureSearchIndex();
    const query = input ? input.value : "";
    renderSearchResults(searchDocs(query), query);
  }

  function closeSearchDialog() {
    const dialog = $("search-dialog");
    if (!dialog || !dialog.open) return;
    if (typeof dialog.close === "function") {
      dialog.close();
    } else {
      dialog.removeAttribute("open");
    }
  }

  function initSearchModal() {
    const trigger = $("search-trigger");
    const dialog = $("search-dialog");
    const closeBtn = $("search-close");
    const input = $("search-input");

    if (trigger) {
      trigger.addEventListener("click", openSearchDialog);
    }

    if (closeBtn) {
      closeBtn.addEventListener("click", closeSearchDialog);
    }

    if (dialog) {
      dialog.addEventListener("click", (e) => {
        if (e.target === dialog) closeSearchDialog();
      });
    }

    if (input) {
      input.addEventListener("input", async () => {
        await ensureSearchIndex();
        renderSearchResults(searchDocs(input.value), input.value);
      });

      input.addEventListener("keydown", (e) => {
        if (e.key === "ArrowDown") {
          e.preventDefault();
          updateSearchSelection(state.selectedSearchIdx + 1);
        } else if (e.key === "ArrowUp") {
          e.preventDefault();
          updateSearchSelection(state.selectedSearchIdx - 1);
        } else if (e.key === "Enter") {
          if (state.selectedSearchIdx >= 0) {
            e.preventDefault();
            activateSearchResult(state.selectedSearchIdx);
          }
        }
      });
    }

    document.addEventListener("keydown", (e) => {
      const dialogOpen = dialog && dialog.open;

      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        if (dialogOpen) closeSearchDialog();
        else openSearchDialog();
        return;
      }

      if (e.key === "/" && !dialogOpen && !e.ctrlKey && !e.metaKey && !e.altKey) {
        const tag = (document.activeElement && document.activeElement.tagName) || "";
        const editable =
          document.activeElement && document.activeElement.isContentEditable;
        if (!["INPUT", "TEXTAREA", "SELECT"].includes(tag) && !editable) {
          e.preventDefault();
          openSearchDialog();
        }
        return;
      }

      if (e.key === "Escape") {
        if (dialogOpen) {
          closeSearchDialog();
        } else {
          closeDrawer(true);
        }
      }
    });
  }

  /* ------------------------------------------------------------------ */
  /* Bootstrap                                                          */
  /* ------------------------------------------------------------------ */

  async function initDocs() {
    initThemeControls();
    initDrawerControls();
    initArticleInteractions();
    initLinkInterception();
    initSearchModal();

    try {
      const res = await fetch("./manifest.json");
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const manifest = await res.json();

      state.manifest = manifest;
      state.flatPages = [];
      state.pageMap.clear();

      (manifest.sections || []).forEach((section) => {
        (section.pages || []).forEach((page) => {
          const entry = {
            ...page,
            sectionId: section.id,
            sectionTitle: section.title,
            index: state.flatPages.length,
          };
          state.flatPages.push(entry);
          state.pageMap.set(page.id, entry);
        });
      });

      renderSidebar(manifest);

      const route = parseLocationRoute();
      await loadPage(route.pageId || manifest.defaultPage || "introducao", route.hash, {
        pushHistory: false,
      });
    } catch (err) {
      const article = $("doc-article");
      if (article) {
        article.textContent = "";
        const h1 = document.createElement("h1");
        h1.textContent = "Documentação indisponível";
        const p = document.createElement("p");
        p.textContent = `Não foi possível carregar o manifesto da documentação (${err && err.message ? err.message : "erro"}).`;
        article.appendChild(h1);
        article.appendChild(p);
      }
    }
  }

  document.addEventListener("DOMContentLoaded", initDocs);
})();
