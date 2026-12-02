(function (global) {
  "use strict";

  const CALLOUT_LABELS = {
    note: "Nota",
    tip: "Dica",
    important: "Importante",
    warning: "Atenção",
    caution: "Cuidado",
  };

  const SVG_NS = "http://www.w3.org/2000/svg";

  function createCalloutSvg(doc, type) {
    const svg = doc.createElementNS(SVG_NS, "svg");
    svg.setAttribute("width", "18");
    svg.setAttribute("height", "18");
    svg.setAttribute("viewBox", "0 0 24 24");
    svg.setAttribute("fill", "none");
    svg.setAttribute("stroke", "currentColor");
    svg.setAttribute("stroke-width", "2.2");
    svg.setAttribute("stroke-linecap", "round");
    svg.setAttribute("stroke-linejoin", "round");
    svg.setAttribute("aria-hidden", "true");

    const addPath = (tag, attrs) => {
      const el = doc.createElementNS(SVG_NS, tag);
      Object.entries(attrs).forEach(([k, v]) => el.setAttribute(k, v));
      svg.appendChild(el);
    };

    if (type === "tip") {
      addPath("path", { d: "M9 18h6" });
      addPath("path", { d: "M10 22h4" });
      addPath("path", { d: "M15.09 14c.18-.98.65-1.74 1.41-2.5A4.65 4.65 0 0 0 18 8 6 6 0 0 0 6 8c0 1 .23 2.23 1.5 3.5A4.61 4.61 0 0 1 8.91 14" });
    } else if (type === "important") {
      addPath("path", { d: "M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z" });
      addPath("line", { x1: "12", y1: "8", x2: "12", y2: "12" });
      addPath("line", { x1: "12", y1: "16", x2: "12.01", y2: "16" });
    } else if (type === "warning") {
      addPath("path", { d: "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3Z" });
      addPath("line", { x1: "12", y1: "9", x2: "12", y2: "13" });
      addPath("line", { x1: "12", y1: "17", x2: "12.01", y2: "17" });
    } else if (type === "caution") {
      addPath("polygon", { points: "7.86 2 16.14 2 22 7.86 22 16.14 16.14 22 7.86 22 2 16.14 2 7.86 7.86 2" });
      addPath("line", { x1: "12", y1: "8", x2: "12", y2: "12" });
      addPath("line", { x1: "12", y1: "16", x2: "12.01", y2: "16" });
    } else {
      addPath("circle", { cx: "12", cy: "12", r: "10" });
      addPath("line", { x1: "12", y1: "16", x2: "12", y2: "12" });
      addPath("line", { x1: "12", y1: "8", x2: "12.01", y2: "8" });
    }

    return svg;
  }

  function slugify(text, seenMap) {
    const base = String(text || "")
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .toLowerCase()
      .replace(/[^a-z0-9\s-]/g, " ")
      .trim()
      .replace(/\s+/g, "-")
      .replace(/-+/g, "-") || "secao";

    if (!seenMap) return base;
    const count = (seenMap.get(base) || 0) + 1;
    seenMap.set(base, count);
    return count === 1 ? base : `${base}-${count}`;
  }

  function sanitizeUrl(rawUrl) {
    if (typeof rawUrl !== "string") return null;
    const trimmed = rawUrl.trim();
    if (!trimmed) return null;

    // Strip ASCII control characters and whitespace before scheme inspection
    const compact = trimmed.replace(/[\u0000-\u001f\u007f\s]+/g, "").toLowerCase();
    if (
      compact.startsWith("javascript:") ||
      compact.startsWith("vbscript:") ||
      compact.startsWith("data:") ||
      compact.startsWith("file:")
    ) {
      return null;
    }

    const schemeMatch = compact.match(/^([a-z][a-z0-9+.-]*):/);
    if (schemeMatch) {
      const scheme = schemeMatch[1];
      if (scheme !== "http" && scheme !== "https" && scheme !== "mailto") {
        return null;
      }
    }

    return trimmed;
  }

  function normalizePosixSegments(parts) {
    const out = [];
    for (let i = 0; i < parts.length; i += 1) {
      const seg = parts[i];
      if (!seg || seg === ".") continue;
      if (seg === "..") {
        if (out.length > 0 && out[out.length - 1] !== "..") {
          out.pop();
        } else {
          out.push("..");
        }
      } else {
        out.push(seg);
      }
    }
    return out;
  }

  function resolveDocLink(rawHref, currentFile) {
    const clean = sanitizeUrl(rawHref);
    if (!clean) return null;

    const lower = clean.toLowerCase();
    if (
      lower.startsWith("http://") ||
      lower.startsWith("https://") ||
      lower.startsWith("mailto:") ||
      clean.startsWith("//")
    ) {
      return {
        href: clean,
        external: lower.startsWith("http://") || lower.startsWith("https://"),
        pageId: null,
        hash: null,
      };
    }

    const hashIdx = clean.indexOf("#");
    const pathPart = hashIdx >= 0 ? clean.slice(0, hashIdx) : clean;
    const hashPart = hashIdx >= 0 ? clean.slice(hashIdx + 1) : "";

    if (!pathPart) {
      const targetHash = hashPart || "";
      return {
        href: targetHash ? `#${targetHash}` : "#",
        external: false,
        pageId: null,
        hash: targetHash || null,
      };
    }

    if (!/\.md$/i.test(pathPart)) {
      const baseSegments = String(currentFile || "content/introducao.md")
        .replace(/\\/g, "/")
        .split("/")
        .slice(0, -1);
      const resolved = normalizePosixSegments(baseSegments.concat(pathPart.split("/")));
      const relUrl = resolved.join("/") + (hashPart ? `#${hashPart}` : "");
      return {
        href: relUrl,
        external: false,
        pageId: null,
        hash: null,
      };
    }

    let resolvedSegments;
    const cleanPath = pathPart.replace(/\\/g, "/");
    if (cleanPath.startsWith("/")) {
      resolvedSegments = normalizePosixSegments(cleanPath.slice(1).split("/"));
    } else {
      const baseSegments = String(currentFile || "content/introducao.md")
        .replace(/\\/g, "/")
        .split("/")
        .slice(0, -1);
      resolvedSegments = normalizePosixSegments(baseSegments.concat(cleanPath.split("/")));
    }

    if (
      resolvedSegments.length >= 3 &&
      resolvedSegments[0] === "docs" &&
      resolvedSegments[1] === "docs" &&
      resolvedSegments[2] === "content"
    ) {
      resolvedSegments = resolvedSegments.slice(2);
    }

    if (resolvedSegments[0] === "content") {
      const inner = resolvedSegments.slice(1).join("/").replace(/\.md$/i, "");
      if (inner && !inner.startsWith("..")) {
        const href = `?p=${inner}${hashPart ? `#${hashPart}` : ""}`;
        return {
          href,
          external: false,
          pageId: inner,
          hash: hashPart || null,
        };
      }
    }

    return {
      href: clean,
      external: false,
      pageId: null,
      hash: null,
    };
  }

  function resolveAssetSrc(rawSrc, currentFile) {
    const clean = sanitizeUrl(rawSrc);
    if (!clean) return null;
    const lower = clean.toLowerCase();
    if (
      lower.startsWith("http://") ||
      lower.startsWith("https://") ||
      clean.startsWith("/") ||
      clean.startsWith("//")
    ) {
      return clean;
    }
    const baseSegments = String(currentFile || "content/introducao.md")
      .replace(/\\/g, "/")
      .split("/")
      .slice(0, -1);
    const resolved = normalizePosixSegments(baseSegments.concat(clean.replace(/\\/g, "/").split("/")));
    return resolved.join("/");
  }

  function isWordChar(ch) {
    return !!ch && /[a-zA-Z0-9_\u00C0-\u024F]/.test(ch);
  }

  function findClosingBracket(str, openIndex) {
    let depth = 0;
    for (let i = openIndex; i < str.length; i += 1) {
      const ch = str[i];
      if (ch === "\\") {
        i += 1;
        continue;
      }
      if (ch === "`") {
        let ticks = 0;
        while (str[i + ticks] === "`") ticks += 1;
        const closeTicks = str.indexOf("`".repeat(ticks), i + ticks);
        if (closeTicks >= 0) {
          i = closeTicks + ticks - 1;
          continue;
        }
      }
      if (ch === "[") depth += 1;
      else if (ch === "]") {
        depth -= 1;
        if (depth === 0) return i;
      }
    }
    return -1;
  }

  function parseLinkDestination(str, openParenIndex) {
    let i = openParenIndex + 1;
    while (i < str.length && /\s/.test(str[i])) i += 1;
    if (i >= str.length) return null;

    let url = "";
    if (str[i] === "<") {
      const closeAngle = str.indexOf(">", i + 1);
      if (closeAngle < 0) return null;
      url = str.slice(i + 1, closeAngle);
      i = closeAngle + 1;
    } else {
      let depth = 0;
      const start = i;
      while (i < str.length) {
        const ch = str[i];
        if (ch === "\\") {
          i += 2;
          continue;
        }
        if (ch === "(") depth += 1;
        else if (ch === ")") {
          if (depth === 0) break;
          depth -= 1;
        } else if (/\s/.test(ch)) {
          break;
        }
        i += 1;
      }
      url = str.slice(start, i);
    }

    while (i < str.length && /\s/.test(str[i])) i += 1;
    let title = "";
    if (i < str.length && (str[i] === '"' || str[i] === "'")) {
      const quote = str[i];
      i += 1;
      const tStart = i;
      while (i < str.length && str[i] !== quote) {
        if (str[i] === "\\") i += 1;
        i += 1;
      }
      if (i >= str.length) return null;
      title = str.slice(tStart, i);
      i += 1;
      while (i < str.length && /\s/.test(str[i])) i += 1;
    }

    if (str[i] !== ")") return null;
    return { url, title, endIndex: i + 1 };
  }

  function findDelimClose(str, startIndex, delim, checkWordBoundary) {
    const len = delim.length;
    for (let i = startIndex; i <= str.length - len; i += 1) {
      if (str[i] === "\\") {
        i += 1;
        continue;
      }
      if (str[i] === "`") {
        let ticks = 0;
        while (str[i + ticks] === "`") ticks += 1;
        const closeTicks = str.indexOf("`".repeat(ticks), i + ticks);
        if (closeTicks >= 0) {
          i = closeTicks + ticks - 1;
          continue;
        }
      }
      if (str.startsWith(delim, i)) {
        if (delim.length === 1 && str[i + 1] === delim) {
          i += 1;
          continue;
        }
        const prev = i > 0 ? str[i - 1] : "";
        const next = i + len < str.length ? str[i + len] : "";
        if (!prev || !/\s/.test(prev)) {
          if (!checkWordBoundary || !isWordChar(next)) {
            return i;
          }
        }
      }
    }
    return -1;
  }

  function appendText(parent, doc, buffer) {
    if (!buffer) return;
    parent.appendChild(doc.createTextNode(buffer));
  }

  function renderInlineNodes(text, parent, ctx) {
    const doc = ctx.doc;
    const str = String(text || "");
    let buf = "";
    let i = 0;

    const flush = () => {
      if (buf) {
        appendText(parent, doc, buf);
        buf = "";
      }
    };

    while (i < str.length) {
      const ch = str[i];

      // Hard line break: two+ trailing spaces or backslash before \n
      if (ch === "\\" && str[i + 1] === "\n") {
        flush();
        parent.appendChild(doc.createElement("br"));
        i += 2;
        continue;
      }

      if (ch === " " && str[i + 1] === " ") {
        let spaces = 0;
        while (str[i + spaces] === " ") spaces += 1;
        if (str[i + spaces] === "\n") {
          flush();
          parent.appendChild(doc.createElement("br"));
          i += spaces + 1;
          continue;
        }
      }

      if (ch === "\n") {
        buf += " ";
        i += 1;
        continue;
      }

      // Escaped ASCII punctuation
      if (ch === "\\" && i + 1 < str.length && /[!"#$%&'()*+,\-./:;<=>?@[\\\]^_`{|}~]/.test(str[i + 1])) {
        buf += str[i + 1];
        i += 2;
        continue;
      }

      // Inline code span
      if (ch === "`") {
        let ticks = 0;
        while (str[i + ticks] === "`") ticks += 1;
        const fence = "`".repeat(ticks);
        let searchFrom = i + ticks;
        let closeIdx = -1;
        while (searchFrom < str.length) {
          const candidate = str.indexOf(fence, searchFrom);
          if (candidate < 0) break;
          if (str[candidate - 1] !== "`" && str[candidate + ticks] !== "`") {
            closeIdx = candidate;
            break;
          }
          searchFrom = candidate + 1;
        }
        if (closeIdx >= 0) {
          flush();
          let codeText = str.slice(i + ticks, closeIdx).replace(/\n/g, " ");
          if (
            codeText.length >= 2 &&
            codeText.startsWith(" ") &&
            codeText.endsWith(" ") &&
            /[^ ]/.test(codeText)
          ) {
            codeText = codeText.slice(1, -1);
          }
          const codeEl = doc.createElement("code");
          codeEl.textContent = codeText;
          parent.appendChild(codeEl);
          i = closeIdx + ticks;
          continue;
        }
      }

      // Image ![alt](src)
      if (ch === "!" && str[i + 1] === "[") {
        const closeBracket = findClosingBracket(str, i + 1);
        if (closeBracket >= 0 && str[closeBracket + 1] === "(") {
          const dest = parseLinkDestination(str, closeBracket + 1);
          if (dest) {
            flush();
            const altText = str.slice(i + 2, closeBracket);
            const safeSrc = resolveAssetSrc(dest.url, ctx.currentFile);
            if (safeSrc) {
              const img = doc.createElement("img");
              img.setAttribute("src", safeSrc);
              img.setAttribute("alt", altText);
              img.setAttribute("loading", "lazy");
              if (dest.title) img.setAttribute("title", dest.title);
              parent.appendChild(img);
            } else {
              appendText(parent, doc, altText || "[imagem bloqueada]");
            }
            i = dest.endIndex;
            continue;
          }
        }
      }

      // Link [label](url)
      if (ch === "[") {
        const closeBracket = findClosingBracket(str, i);
        if (closeBracket >= 0 && str[closeBracket + 1] === "(") {
          const dest = parseLinkDestination(str, closeBracket + 1);
          if (dest) {
            flush();
            const labelRaw = str.slice(i + 1, closeBracket);
            const resolved = resolveDocLink(dest.url, ctx.currentFile);
            if (resolved) {
              const a = doc.createElement("a");
              a.setAttribute("href", resolved.href);
              if (dest.title) a.setAttribute("title", dest.title);
              if (resolved.external) {
                a.setAttribute("target", "_blank");
                a.setAttribute("rel", "noopener noreferrer");
              }
              if (resolved.pageId) {
                a.dataset.docPage = resolved.pageId;
              }
              if (resolved.hash) {
                a.dataset.docHash = resolved.hash;
              }
              renderInlineNodes(labelRaw, a, ctx);
              parent.appendChild(a);
            } else {
              renderInlineNodes(labelRaw, parent, ctx);
            }
            i = dest.endIndex;
            continue;
          }
        }
      }

      // Autolink <https://...>
      if (ch === "<") {
        const closeAngle = str.indexOf(">", i + 1);
        if (closeAngle > i + 1) {
          const candidate = str.slice(i + 1, closeAngle);
          if (/^https?:\/\/[^\s<>]+$/i.test(candidate)) {
            const safe = sanitizeUrl(candidate);
            if (safe) {
              flush();
              const a = doc.createElement("a");
              a.setAttribute("href", safe);
              a.setAttribute("target", "_blank");
              a.setAttribute("rel", "noopener noreferrer");
              a.textContent = candidate;
              parent.appendChild(a);
              i = closeAngle + 1;
              continue;
            }
          }
        }
      }

      // Strikethrough ~~...~~
      if (ch === "~" && str[i + 1] === "~" && str[i + 2] && !/\s/.test(str[i + 2])) {
        const closeIdx = findDelimClose(str, i + 2, "~~", false);
        if (closeIdx > i + 2) {
          flush();
          const del = doc.createElement("del");
          renderInlineNodes(str.slice(i + 2, closeIdx), del, ctx);
          parent.appendChild(del);
          i = closeIdx + 2;
          continue;
        }
      }

      // Bold **...** or __...__
      if ((ch === "*" && str[i + 1] === "*") || (ch === "_" && str[i + 1] === "_")) {
        const delim = ch + ch;
        const prev = i > 0 ? str[i - 1] : "";
        const next = str[i + 2] || "";
        const wordBound = ch === "_";
        if (next && !/\s/.test(next) && (!wordBound || !isWordChar(prev))) {
          const closeIdx = findDelimClose(str, i + 2, delim, wordBound);
          if (closeIdx > i + 2) {
            flush();
            const strong = doc.createElement("strong");
            renderInlineNodes(str.slice(i + 2, closeIdx), strong, ctx);
            parent.appendChild(strong);
            i = closeIdx + 2;
            continue;
          }
        }
      }

      // Italic *...* or _..._
      if ((ch === "*" && str[i + 1] !== "*") || (ch === "_" && str[i + 1] !== "_")) {
        const prev = i > 0 ? str[i - 1] : "";
        const next = str[i + 1] || "";
        const wordBound = ch === "_";
        if (next && !/\s/.test(next) && (!wordBound || !isWordChar(prev))) {
          const closeIdx = findDelimClose(str, i + 1, ch, wordBound);
          if (closeIdx > i + 1) {
            flush();
            const em = doc.createElement("em");
            renderInlineNodes(str.slice(i + 1, closeIdx), em, ctx);
            parent.appendChild(em);
            i = closeIdx + 1;
            continue;
          }
        }
      }

      buf += ch;
      i += 1;
    }

    flush();
  }

  function stripInlineSyntax(text) {
    const codeTokens = [];
    let out = String(text || "").replace(/`+([^`]+)`+/g, (_, inner) => {
      const idx = codeTokens.push(inner) - 1;
      return `\u0000CODE${idx}\u0000`;
    });
    out = out
      .replace(/!\[([^\]]*)\]\([^)]*\)/g, "$1")
      .replace(/\[([^\]]+)\]\([^)]*\)/g, "$1")
      .replace(/(\*\*|~~)(.*?)\1/g, "$2")
      .replace(/(^|[^\w\u00C0-\u024F])__(.*?)__(?=[^\w\u00C0-\u024F]|$)/g, "$1$2")
      .replace(/\*([^*]+)\*/g, "$1")
      .replace(/(^|[^\w\u00C0-\u024F])_([^_]+)_(?=[^\w\u00C0-\u024F]|$)/g, "$1$2")
      .replace(/\\([!"#$%&'()*+,\-./:;<=>?@[\\\]^_`{|}~])/g, "$1")
      .replace(/\u0000CODE(\d+)\u0000/g, (_, idx) => codeTokens[Number(idx)] || "");
    return out.trim();
  }

  function isBlank(line) {
    return !line || /^\s*$/.test(line);
  }

  function isHr(line) {
    return /^ {0,3}([-*_])(?:\s*\1){2,}\s*$/.test(line);
  }

  function parseFenceStart(line) {
    const m = line.match(/^ {0,3}(`{3,}|~{3,})(.*)$/);
    if (!m) return null;
    const fence = m[1];
    const info = m[2].trim();
    if (fence[0] === "`" && info.includes("`")) return null;
    return {
      char: fence[0],
      length: fence.length,
      lang: info.split(/\s+/)[0] || "",
    };
  }

  function isFenceEnd(line, fence) {
    const m = line.match(/^ {0,3}(`{3,}|~{3,})\s*$/);
    if (!m) return false;
    return m[1][0] === fence.char && m[1].length >= fence.length;
  }

  function parseHeading(line) {
    const m = line.match(/^ {0,3}(#{1,6})(?:\s+(.*))?$/);
    if (!m) return null;
    const level = m[1].length;
    const raw = (m[2] || "").replace(/\s+#+\s*$/, "").trim();
    return { level, text: raw };
  }

  function splitTableCells(line) {
    let trimmed = line.trim();
    if (trimmed.startsWith("|")) trimmed = trimmed.slice(1);
    if (trimmed.endsWith("|") && !trimmed.endsWith("\\|")) trimmed = trimmed.slice(0, -1);

    const cells = [];
    let current = "";
    let inTicks = 0;

    for (let i = 0; i < trimmed.length; i += 1) {
      const ch = trimmed[i];
      if (ch === "\\" && i + 1 < trimmed.length && trimmed[i + 1] === "|") {
        current += "|";
        i += 1;
        continue;
      }
      if (ch === "`") {
        let run = 0;
        while (trimmed[i + run] === "`") run += 1;
        if (inTicks === 0) inTicks = run;
        else if (inTicks === run) inTicks = 0;
        current += "`".repeat(run);
        i += run - 1;
        continue;
      }
      if (ch === "|" && inTicks === 0) {
        cells.push(current.trim());
        current = "";
        continue;
      }
      current += ch;
    }
    cells.push(current.trim());
    return cells;
  }

  function parseTableDelimiter(line) {
    if (!line || !line.includes("|") && !/^ {0,3}:?-{3,}:?\s*$/.test(line)) return null;
    const rawCells = splitTableCells(line);
    if (rawCells.length === 0) return null;
    const aligns = [];
    for (let i = 0; i < rawCells.length; i += 1) {
      const cell = rawCells[i];
      if (!/^:?-{3,}:?$/.test(cell)) return null;
      if (cell.startsWith(":") && cell.endsWith(":")) aligns.push("center");
      else if (cell.endsWith(":")) aligns.push("right");
      else aligns.push("left");
    }
    return aligns;
  }

  function isTableStart(lines, idx) {
    if (idx + 1 >= lines.length) return false;
    if (!lines[idx].includes("|")) return false;
    const headerCells = splitTableCells(lines[idx]);
    const aligns = parseTableDelimiter(lines[idx + 1]);
    return Boolean(aligns && aligns.length === headerCells.length && headerCells.length > 0);
  }

  function expandIndent(line) {
    let cols = 0;
    for (let i = 0; i < line.length; i += 1) {
      if (line[i] === " ") cols += 1;
      else if (line[i] === "\t") cols += 2;
      else break;
    }
    return cols;
  }

  function parseListMarker(line) {
    const u = line.match(/^(\s*)([-*+])\s+(.*)$/);
    if (u) {
      return {
        ordered: false,
        indent: expandIndent(u[1]),
        markerLen: u[1].length + 2,
        start: 1,
        content: u[3],
      };
    }
    const o = line.match(/^(\s*)(\d{1,9})([.)])\s+(.*)$/);
    if (o) {
      return {
        ordered: true,
        indent: expandIndent(o[1]),
        markerLen: o[1].length + o[2].length + 2,
        start: parseInt(o[2], 10) || 1,
        content: o[4],
      };
    }
    return null;
  }

  function isBlockInterrupt(lines, idx) {
    const line = lines[idx];
    if (isBlank(line)) return true;
    if (parseHeading(line)) return true;
    if (parseFenceStart(line)) return true;
    if (isHr(line)) return true;
    if (/^ {0,3}>/.test(line)) return true;
    if (parseListMarker(line)) return true;
    if (isTableStart(lines, idx)) return true;
    return false;
  }

  function stripIndent(line, count) {
    let removed = 0;
    let i = 0;
    while (i < line.length && removed < count) {
      if (line[i] === " ") {
        removed += 1;
        i += 1;
      } else if (line[i] === "\t") {
        removed += 2;
        i += 1;
      } else {
        break;
      }
    }
    return line.slice(i);
  }

  function renderCodeBlock(codeText, lang, ctx) {
    const doc = ctx.doc;
    const wrap = doc.createElement("div");
    wrap.className = "code-block";

    const header = doc.createElement("div");
    header.className = "code-block-header";

    const langBadge = doc.createElement("span");
    langBadge.className = "code-lang";
    langBadge.textContent = lang || "código";

    const copyBtn = doc.createElement("button");
    copyBtn.type = "button";
    copyBtn.className = "code-copy-btn";
    copyBtn.textContent = "Copiar";
    copyBtn.setAttribute("aria-label", `Copiar bloco de código${lang ? ` em ${lang}` : ""}`);

    header.appendChild(langBadge);
    header.appendChild(copyBtn);

    const pre = doc.createElement("pre");
    const code = doc.createElement("code");
    if (lang) {
      code.className = `language-${lang.replace(/[^a-zA-Z0-9_-]/g, "")}`;
    }
    code.textContent = codeText;
    pre.appendChild(code);

    wrap.appendChild(header);
    wrap.appendChild(pre);
    return wrap;
  }

  function renderBlocks(lines, parent, ctx) {
    const doc = ctx.doc;
    let i = 0;

    while (i < lines.length) {
      const line = lines[i];

      if (isBlank(line)) {
        i += 1;
        continue;
      }

      // Fenced code block
      const fence = parseFenceStart(line);
      if (fence) {
        const codeLines = [];
        i += 1;
        while (i < lines.length && !isFenceEnd(lines[i], fence)) {
          codeLines.push(lines[i]);
          i += 1;
        }
        if (i < lines.length && isFenceEnd(lines[i], fence)) {
          i += 1;
        }
        parent.appendChild(renderCodeBlock(codeLines.join("\n"), fence.lang, ctx));
        continue;
      }

      // Heading
      const heading = parseHeading(line);
      if (heading) {
        const hEl = doc.createElement(`h${heading.level}`);
        renderInlineNodes(heading.text, hEl, ctx);
        const plainTitle = (hEl.textContent || "").trim() || stripInlineSyntax(heading.text);
        const id = slugify(plainTitle, ctx.slugCounts);
        hEl.id = id;

        if (heading.level === 1 && !ctx.title) {
          ctx.title = plainTitle;
        }
        if (heading.level === 2 || heading.level === 3) {
          ctx.toc.push({ level: heading.level, id, text: plainTitle });
        }

        const anchor = doc.createElement("a");
        anchor.className = "heading-anchor";
        anchor.setAttribute("href", `#${id}`);
        anchor.dataset.docHash = id;
        anchor.setAttribute("aria-label", `Link direto para ${plainTitle}`);
        anchor.textContent = "#";
        hEl.appendChild(anchor);

        parent.appendChild(hEl);
        ctx.plainChunks.push(plainTitle);
        i += 1;
        continue;
      }

      // Horizontal rule
      if (isHr(line)) {
        parent.appendChild(doc.createElement("hr"));
        i += 1;
        continue;
      }

      // Blockquote & GitHub Callout
      if (/^ {0,3}>/.test(line)) {
        const quoteLines = [];
        while (i < lines.length && /^ {0,3}>/.test(lines[i])) {
          quoteLines.push(lines[i].replace(/^ {0,3}>\s?/, ""));
          i += 1;
        }

        const firstLine = quoteLines[0] ? quoteLines[0].trim() : "";
        const calloutMatch = firstLine.match(/^\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)\]\s*(.*)$/i);
        if (calloutMatch) {
          const type = calloutMatch[1].toLowerCase();
          const inlineRemainder = calloutMatch[2] ? calloutMatch[2].trim() : "";
          const callout = doc.createElement("div");
          callout.className = `callout callout-${type}`;
          callout.setAttribute("role", "note");

          const titleEl = doc.createElement("div");
          titleEl.className = "callout-title";
          titleEl.appendChild(createCalloutSvg(doc, type));
          const labelSpan = doc.createElement("span");
          labelSpan.textContent = CALLOUT_LABELS[type] || "Nota";
          titleEl.appendChild(labelSpan);

          const bodyEl = doc.createElement("div");
          bodyEl.className = "callout-body";
          const innerLines = inlineRemainder
            ? [inlineRemainder, ...quoteLines.slice(1)]
            : quoteLines.slice(1);
          renderBlocks(innerLines, bodyEl, ctx);

          callout.appendChild(titleEl);
          callout.appendChild(bodyEl);
          parent.appendChild(callout);
        } else {
          const bq = doc.createElement("blockquote");
          renderBlocks(quoteLines, bq, ctx);
          parent.appendChild(bq);
        }
        continue;
      }

      // GFM Table
      if (isTableStart(lines, i)) {
        const headers = splitTableCells(lines[i]);
        const aligns = parseTableDelimiter(lines[i + 1]);
        i += 2;

        const wrap = doc.createElement("div");
        wrap.className = "table-wrap";
        const table = doc.createElement("table");
        const thead = doc.createElement("thead");
        const headRow = doc.createElement("tr");

        headers.forEach((cellText, colIdx) => {
          const th = doc.createElement("th");
          const align = aligns[colIdx] || "left";
          if (align !== "left") th.className = `align-${align}`;
          renderInlineNodes(cellText, th, ctx);
          headRow.appendChild(th);
          ctx.plainChunks.push(stripInlineSyntax(cellText));
        });
        thead.appendChild(headRow);
        table.appendChild(thead);

        const tbody = doc.createElement("tbody");
        while (i < lines.length && !isBlank(lines[i]) && lines[i].includes("|") && !isBlockInterrupt(lines, i)) {
          const rowCells = splitTableCells(lines[i]);
          const tr = doc.createElement("tr");
          for (let c = 0; c < headers.length; c += 1) {
            const td = doc.createElement("td");
            const align = aligns[c] || "left";
            if (align !== "left") td.className = `align-${align}`;
            const val = rowCells[c] || "";
            renderInlineNodes(val, td, ctx);
            tr.appendChild(td);
            if (val) ctx.plainChunks.push(stripInlineSyntax(val));
          }
          tbody.appendChild(tr);
          i += 1;
        }
        table.appendChild(tbody);
        wrap.appendChild(table);
        parent.appendChild(wrap);
        continue;
      }

      // Lists (ordered, unordered, nested, task list)
      const listStart = parseListMarker(line);
      if (listStart) {
        const baseIndent = listStart.indent;
        const isOrdered = listStart.ordered;
        const listEl = doc.createElement(isOrdered ? "ol" : "ul");
        if (isOrdered && listStart.start !== 1) {
          listEl.setAttribute("start", String(listStart.start));
        }

        let hasTaskItems = false;

        while (i < lines.length) {
          const curMarker = parseListMarker(lines[i]);
          if (!curMarker || curMarker.indent !== baseIndent || curMarker.ordered !== isOrdered) {
            break;
          }

          const itemLines = [curMarker.content];
          const childIndent = curMarker.indent + 2;
          i += 1;

          let loose = false;
          while (i < lines.length) {
            const nextLine = lines[i];
            if (isBlank(nextLine)) {
              let lookahead = i + 1;
              while (lookahead < lines.length && isBlank(lines[lookahead])) lookahead += 1;
              if (lookahead >= lines.length) break;
              const nextMarker = parseListMarker(lines[lookahead]);
              if (nextMarker && nextMarker.indent === baseIndent && nextMarker.ordered === isOrdered) {
                loose = true;
                i = lookahead;
                break;
              }
              if (expandIndent(lines[lookahead]) >= childIndent) {
                loose = true;
                itemLines.push("");
                i += 1;
                continue;
              }
              break;
            }

            const nextMarker = parseListMarker(nextLine);
            if (nextMarker && nextMarker.indent <= baseIndent) {
              break;
            }

            if (expandIndent(nextLine) >= childIndent) {
              itemLines.push(stripIndent(nextLine, childIndent));
              i += 1;
              continue;
            }

            // Lazy continuation of plain paragraph text inside list item
            if (!isBlockInterrupt(lines, i)) {
              itemLines.push(nextLine.trim());
              i += 1;
              continue;
            }

            break;
          }

          const li = doc.createElement("li");
          const firstItemLine = itemLines[0] || "";
          const taskMatch = !isOrdered ? firstItemLine.match(/^\[([ xX])\]\s+(.*)$/) : null;

          if (taskMatch) {
            hasTaskItems = true;
            li.className = "task-list-item";
            const checkbox = doc.createElement("input");
            checkbox.type = "checkbox";
            checkbox.disabled = true;
            if (taskMatch[1].toLowerCase() === "x") {
              checkbox.checked = true;
              checkbox.setAttribute("checked", "");
            }
            checkbox.setAttribute("aria-label", taskMatch[1].toLowerCase() === "x" ? "Concluído" : "Pendente");
            li.appendChild(checkbox);

            const contentSpan = doc.createElement("span");
            const adjusted = [taskMatch[2], ...itemLines.slice(1)];
            if (adjusted.length === 1 && !loose) {
              renderInlineNodes(adjusted[0], contentSpan, ctx);
              ctx.plainChunks.push(stripInlineSyntax(adjusted[0]));
            } else {
              renderBlocks(adjusted, contentSpan, ctx);
            }
            li.appendChild(contentSpan);
          } else if (itemLines.length === 1 && !loose && !isBlockInterrupt(itemLines, 0)) {
            renderInlineNodes(itemLines[0], li, ctx);
            ctx.plainChunks.push(stripInlineSyntax(itemLines[0]));
          } else if (!loose && itemLines.every((l) => !isBlank(l)) && !itemLines.slice(1).some((_, idx) => isBlockInterrupt(itemLines, idx + 1))) {
            renderInlineNodes(itemLines.join("\n"), li, ctx);
            ctx.plainChunks.push(stripInlineSyntax(itemLines.join(" ")));
          } else {
            renderBlocks(itemLines, li, ctx);
          }

          listEl.appendChild(li);
        }

        if (hasTaskItems && !isOrdered) {
          listEl.classList.add("task-list");
        }
        parent.appendChild(listEl);
        continue;
      }

      // Paragraph
      const paraLines = [line];
      i += 1;
      while (i < lines.length && !isBlockInterrupt(lines, i)) {
        paraLines.push(lines[i]);
        i += 1;
      }
      const p = doc.createElement("p");
      const rawPara = paraLines.join("\n");
      renderInlineNodes(rawPara, p, ctx);
      parent.appendChild(p);
      ctx.plainChunks.push(stripInlineSyntax(paraLines.join(" ")));
    }
  }

  function render(markdownText, options) {
    const opts = options || {};
    const doc = opts.document || global.document;
    const fragment = doc.createDocumentFragment();
    const ctx = {
      doc,
      currentFile: opts.currentFile || "content/introducao.md",
      slugCounts: new Map(),
      toc: [],
      title: "",
      plainChunks: [],
    };

    const normalized = String(markdownText || "").replace(/\r\n?/g, "\n");
    const lines = normalized.split("\n");
    renderBlocks(lines, fragment, ctx);

    return {
      fragment,
      toc: ctx.toc,
      title: ctx.title,
      plainText: ctx.plainChunks.join(" ").replace(/\s+/g, " ").trim(),
    };
  }

  function extractSearchData(markdownText) {
    const normalized = String(markdownText || "").replace(/\r\n?/g, "\n");
    const lines = normalized.split("\n");
    const slugCounts = new Map();
    const headings = [];
    const plainChunks = [];
    let title = "";
    let inFence = null;

    for (let i = 0; i < lines.length; i += 1) {
      const line = lines[i];
      if (inFence) {
        if (isFenceEnd(line, inFence)) inFence = null;
        continue;
      }
      const fence = parseFenceStart(line);
      if (fence) {
        inFence = fence;
        continue;
      }
      const heading = parseHeading(line);
      if (heading) {
        const plainTitle = stripInlineSyntax(heading.text);
        const id = slugify(plainTitle, slugCounts);
        if (heading.level === 1 && !title) title = plainTitle;
        if (heading.level === 2 || heading.level === 3) {
          headings.push({ level: heading.level, id, text: plainTitle });
        }
        plainChunks.push(plainTitle);
        continue;
      }
      if (!isBlank(line) && !isHr(line) && !parseTableDelimiter(line)) {
        const cleaned = stripInlineSyntax(line.replace(/^ {0,3}>\s?/, "").replace(/^(\s*)([-*+]|\d+[.)])\s+/, ""));
        if (cleaned) plainChunks.push(cleaned);
      }
    }

    return {
      title,
      headings,
      plainText: plainChunks.join(" ").replace(/\s+/g, " ").trim(),
    };
  }

  const DocsMarkdown = {
    render,
    extractSearchData,
    slugify,
    sanitizeUrl,
    resolveDocLink,
  };

  if (typeof module !== "undefined" && module.exports) {
    module.exports = DocsMarkdown;
  }
  if (global) {
    global.DocsMarkdown = DocsMarkdown;
  }
})(typeof window !== "undefined" ? window : globalThis);
