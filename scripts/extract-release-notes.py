#!/usr/bin/env python3
"""Extrai notas de versão do CHANGELOG.md (com <!-- versionCode: N -->) e sincroniza/verifica notas in-app Android/iOS."""

from __future__ import annotations

import argparse
from dataclasses import dataclass
import re
import sys
from pathlib import Path


@dataclass
class TopChangelogEntry:
    version_bare: str
    version_tag: str
    title: str
    items: list[str]
    version_code: int | None


@dataclass
class AppNoteEntry:
    start: int
    end: int
    version: str | None
    title: str | None
    badge: str | None
    is_latest: bool | None
    items: list[str]


def infer_from_gradle(gradle_path: Path) -> tuple[str | None, int | None]:
    if not gradle_path.is_file():
        return None, None
    text = gradle_path.read_text(encoding="utf-8")
    ver_match = re.search(r'\bversionName\s*=\s*"([^"]+)"', text)
    code_match = re.search(r"\bversionCode\s*=\s*(\d+)", text)
    version = ver_match.group(1) if ver_match else None
    code = int(code_match.group(1)) if code_match else None
    return version, code


def extract_section(changelog_text: str, version_bare: str) -> str | None:
    lines = changelog_text.splitlines()
    header_rx = re.compile(
        rf"^##\s+(?:\[)?v?{re.escape(version_bare)}(?:\b|\]|\s|$)"
    )
    captured: list[str] = []
    active = False
    for line in lines:
        if not active:
            if header_rx.match(line):
                active = True
                captured.append(line)
        else:
            if line.startswith("## "):
                break
            captured.append(line)

    while captured and captured[-1].strip() in ("", "---"):
        captured.pop()

    if not captured:
        return None
    return "\n".join(captured)


def build_release_notes(
    version: str,
    version_code: int | None,
    changelog_path: Path,
    strict: bool,
) -> str:
    version_bare = version[1:] if version.startswith("v") else version

    if not changelog_path.is_file():
        if strict:
            raise FileNotFoundError(f"CHANGELOG não encontrado em '{changelog_path}'.")
        body = f"## Vida Acadêmica v{version_bare}"
    else:
        changelog_text = changelog_path.read_text(encoding="utf-8")
        section = extract_section(changelog_text, version_bare)
        if section is None:
            if strict:
                raise ValueError(
                    f"Seção '## v{version_bare}' não encontrada em '{changelog_path}'."
                )
            body = f"## Vida Acadêmica v{version_bare}"
        else:
            body = section

    # Remove eventuais comentários versionCode residuais antes de anexar o oficial.
    cleaned = re.sub(
        r"(?im)^\s*<!--\s*versionCode\s*:\s*\d+\s*-->\s*\r?\n?",
        "",
        body,
    ).rstrip()

    if version_code is not None and version_code > 0:
        return f"{cleaned}\n\n<!-- versionCode: {version_code} -->\n"
    return f"{cleaned}\n"


def clean_markdown_inline(text: str) -> str:
    # Links markdown [label](url) -> label
    cleaned = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", text)
    # Código inline `...` -> ...
    cleaned = re.sub(r"`([^`]+)`", r"\1", cleaned)
    # Negrito **...** ou __...__ -> ...
    cleaned = re.sub(r"\*\*([^*]+)\*\*", r"\1", cleaned)
    cleaned = re.sub(r"__([^_]+)__", r"\1", cleaned)
    # Itálico *...* -> ...
    cleaned = re.sub(r"(?<!\*)\*([^*\n]+)\*(?!\*)", r"\1", cleaned)
    # Normaliza espaços
    cleaned = re.sub(r"\s+", " ", cleaned).strip()
    return cleaned


def parse_top_changelog_entry(changelog_path: Path) -> TopChangelogEntry:
    if not changelog_path.is_file():
        raise FileNotFoundError(f"CHANGELOG não encontrado em '{changelog_path}'.")

    header_rx = re.compile(
        r"^##\s+(?:\[)?v?(\d+\.\d+\.\d+)(?:\])?(?:\s+[—–-]\s+(.+?))?\s*$"
    )
    code_rx = re.compile(r"<!--\s*versionCode\s*:\s*(\d+)\s*-->", re.IGNORECASE)
    sub_bullet_rx = re.compile(r"^\s{2,}[-*]\s+(.+)$")
    top_bullet_rx = re.compile(r"^[-*]\s+(.+)$")

    version_bare: str | None = None
    title = ""
    version_code: int | None = None
    sub_bullets: list[str] = []
    top_bullets: list[str] = []
    last_target: list[str] | None = None

    with changelog_path.open("r", encoding="utf-8") as fh:
        for raw_line in fh:
            line = raw_line.rstrip("\r\n")
            if version_bare is None:
                m_head = header_rx.match(line)
                if m_head:
                    version_bare = m_head.group(1)
                    title = clean_markdown_inline(m_head.group(2) or f"Versão {version_bare}")
                continue

            if line.startswith("## ") or line.strip() == "---":
                break

            m_code = code_rx.search(line)
            if m_code:
                version_code = int(m_code.group(1))
                last_target = None
                continue

            if not line.strip():
                last_target = None
                continue

            m_sub = sub_bullet_rx.match(line)
            if m_sub:
                sub_bullets.append(clean_markdown_inline(m_sub.group(1)))
                last_target = sub_bullets
                continue

            m_top = top_bullet_rx.match(line)
            if m_top:
                top_bullets.append(clean_markdown_inline(m_top.group(1)))
                last_target = top_bullets
                continue

            if last_target is not None and line[0].isspace():
                cont = clean_markdown_inline(line.strip())
                if cont:
                    last_target[-1] = f"{last_target[-1]} {cont}".strip()

    if version_bare is None:
        raise ValueError(
            f"Nenhuma entrada '## vX.Y.Z' encontrada no topo de '{changelog_path}'."
        )

    items = [it for it in (sub_bullets if sub_bullets else top_bullets) if it]
    if not items:
        raise ValueError(
            f"A entrada '## v{version_bare}' em '{changelog_path}' não possui itens de lista."
        )

    return TopChangelogEntry(
        version_bare=version_bare,
        version_tag=f"v{version_bare}",
        title=title,
        items=items,
        version_code=version_code,
    )


def _unescape_code_string(raw: str) -> str:
    out: list[str] = []
    i = 0
    n = len(raw)
    while i < n:
        ch = raw[i]
        if ch == "\\" and i + 1 < n:
            nxt = raw[i + 1]
            if nxt == "n":
                out.append("\n")
            elif nxt == "t":
                out.append("\t")
            elif nxt == "r":
                out.append("\r")
            elif nxt in ('"', "\\", "$"):
                out.append(nxt)
            else:
                out.append(nxt)
            i += 2
        else:
            out.append(ch)
            i += 1
    return "".join(out)


def _escape_kotlin_string(value: str) -> str:
    return (
        value.replace("\\", "\\\\")
        .replace('"', '\\"')
        .replace("$", "\\$")
        .replace("\r", "")
        .replace("\n", "\\n")
    )


def _escape_swift_string(value: str) -> str:
    return (
        value.replace("\\", "\\\\")
        .replace('"', '\\"')
        .replace("\r", "")
        .replace("\n", "\\n")
    )


def _read_quoted_literal(text: str, quote_pos: int) -> tuple[str, int]:
    """Lê string literal entre aspas duplas começando em quote_pos; retorna (texto_decodificado, pos_apos_aspas)."""
    i = quote_pos + 1
    n = len(text)
    buf: list[str] = []
    while i < n:
        ch = text[i]
        if ch == "\\" and i + 1 < n:
            buf.append(ch)
            buf.append(text[i + 1])
            i += 2
            continue
        if ch == '"':
            return _unescape_code_string("".join(buf)), i + 1
        buf.append(ch)
        i += 1
    raise ValueError("String literal não terminada ao analisar arquivo de release notes.")


def _find_matching_delimiter(text: str, open_pos: int, open_ch: str, close_ch: str) -> int:
    depth = 0
    i = open_pos
    n = len(text)
    while i < n:
        ch = text[i]
        if ch == '"':
            _, i = _read_quoted_literal(text, i)
            continue
        if ch == "/" and i + 1 < n and text[i + 1] == "/":
            nl = text.find("\n", i)
            i = n if nl == -1 else nl + 1
            continue
        if ch == "/" and i + 1 < n and text[i + 1] == "*":
            end_blk = text.find("*/", i + 2)
            i = n if end_blk == -1 else end_blk + 2
            continue
        if ch == open_ch:
            depth += 1
        elif ch == close_ch:
            depth -= 1
            if depth == 0:
                return i
        i += 1
    raise ValueError(f"Delimitador '{open_ch}' sem fechamento '{close_ch}'.")


def _extract_string_field(block: str, field_name: str, sep: str) -> str | None:
    m = re.search(rf'\b{re.escape(field_name)}\s*{re.escape(sep)}\s*"', block)
    if not m:
        return None
    val, _ = _read_quoted_literal(block, m.end() - 1)
    return val


def _extract_bool_field(block: str, field_name: str, sep: str) -> bool | None:
    m = re.search(rf"\b{re.escape(field_name)}\s*{re.escape(sep)}\s*(true|false)\b", block)
    if not m:
        return None
    return m.group(1) == "true"


def _extract_items_list(block: str, lang: str) -> list[str]:
    if lang == "kotlin":
        m = re.search(r"\bitems\s*=\s*listOf\s*\(", block)
        if not m:
            return []
        open_pos = m.end() - 1
        close_pos = _find_matching_delimiter(block, open_pos, "(", ")")
    else:
        m = re.search(r"\bitems\s*:\s*\[", block)
        if not m:
            return []
        open_pos = m.end() - 1
        close_pos = _find_matching_delimiter(block, open_pos, "[", "]")

    items: list[str] = []
    i = open_pos + 1
    while i < close_pos:
        ch = block[i]
        if ch == '"':
            val, i = _read_quoted_literal(block, i)
            items.append(val)
            continue
        if ch == "/" and i + 1 < close_pos and block[i + 1] == "/":
            nl = block.find("\n", i, close_pos)
            i = close_pos if nl == -1 else nl + 1
            continue
        i += 1
    return items


def parse_app_note_entries(text: str, lang: str) -> tuple[int, int, list[AppNoteEntry]]:
    if lang == "kotlin":
        m = re.search(r"val\s+versions\s*:\s*List<ReleaseNoteEntry>\s*=\s*listOf\s*\(", text)
        if not m:
            raise ValueError("Não foi possível localizar 'val versions: List<ReleaseNoteEntry> = listOf(' em ReleaseNotesDialog.kt.")
        list_open = m.end() - 1
        list_close = _find_matching_delimiter(text, list_open, "(", ")")
        sep = "="
    else:
        m = re.search(r"public\s+static\s+let\s+versions\s*:\s*\[ReleaseNoteEntry\]\s*=\s*\[", text)
        if not m:
            raise ValueError("Não foi possível localizar 'public static let versions: [ReleaseNoteEntry] = [' em ReleaseNotesSheetView.swift.")
        list_open = m.end() - 1
        list_close = _find_matching_delimiter(text, list_open, "[", "]")
        sep = ":"

    entries: list[AppNoteEntry] = []
    pos = list_open + 1
    token = "ReleaseNoteEntry("
    while pos < list_close:
        ch = text[pos]
        if ch == '"':
            _, pos = _read_quoted_literal(text, pos)
            continue
        if ch == "/" and pos + 1 < list_close and text[pos + 1] == "/":
            nl = text.find("\n", pos, list_close)
            pos = list_close if nl == -1 else nl + 1
            continue
        if text.startswith(token, pos):
            open_paren = pos + len("ReleaseNoteEntry")
            close_paren = _find_matching_delimiter(text, open_paren, "(", ")")
            block = text[pos : close_paren + 1]
            entries.append(
                AppNoteEntry(
                    start=pos,
                    end=close_paren + 1,
                    version=_extract_string_field(block, "version", sep),
                    title=_extract_string_field(block, "title", sep),
                    badge=_extract_string_field(block, "badge", sep),
                    is_latest=_extract_bool_field(block, "isLatest", sep),
                    items=_extract_items_list(block, lang),
                )
            )
            pos = close_paren + 1
            continue
        pos += 1

    if not entries:
        raise ValueError(f"Nenhuma entrada ReleaseNoteEntry(...) encontrada ({lang}).")
    return list_open, list_close, entries


def _detect_line_indent(text: str, idx: int) -> str:
    line_start = text.rfind("\n", 0, idx) + 1
    prefix = text[line_start:idx]
    return prefix if prefix.isspace() else "        "


def _render_kotlin_entry(entry: TopChangelogEntry, indent: str, nl: str) -> str:
    inner = indent + "    "
    item_indent = inner + "    "
    rendered_items = f",{nl}".join(
        f'{item_indent}"{_escape_kotlin_string(it)}"' for it in entry.items
    )
    return (
        f"ReleaseNoteEntry({nl}"
        f'{inner}version = "{_escape_kotlin_string(entry.version_tag)}",{nl}'
        f'{inner}title = "{_escape_kotlin_string(entry.title)}",{nl}'
        f'{inner}badge = "ATUAL",{nl}'
        f"{inner}isLatest = true,{nl}"
        f"{inner}items = listOf({nl}"
        f"{rendered_items}{nl}"
        f"{inner}){nl}"
        f"{indent})"
    )


def _render_swift_entry(entry: TopChangelogEntry, indent: str, nl: str) -> str:
    inner = indent + "    "
    item_indent = inner + "    "
    rendered_items = f",{nl}".join(
        f'{item_indent}"{_escape_swift_string(it)}"' for it in entry.items
    )
    return (
        f"ReleaseNoteEntry({nl}"
        f'{inner}version: "{_escape_swift_string(entry.version_tag)}",{nl}'
        f'{inner}title: "{_escape_swift_string(entry.title)}",{nl}'
        f'{inner}badge: "ATUAL",{nl}'
        f"{inner}isLatest: true,{nl}"
        f"{inner}items: [{nl}"
        f"{rendered_items}{nl}"
        f"{inner}]{nl}"
        f"{indent})"
    )


def _demote_entry_block(block: str, lang: str) -> str:
    if lang == "kotlin":
        updated = re.sub(r'(\bbadge\s*=\s*)"ATUAL"', r'\1"ANTERIOR"', block)
        updated = re.sub(r"(\bisLatest\s*=\s*)true\b", r"\1false", updated)
        return updated
    updated = re.sub(r'(\bbadge\s*:\s*)"ATUAL"', r'\1"ANTERIOR"', block)
    updated = re.sub(r"(\bisLatest\s*:\s*)true\b", r"\1false", updated)
    return updated


def sync_or_check_app_notes(
    changelog_path: Path,
    android_notes_path: Path,
    ios_notes_path: Path,
    check_only: bool,
    exact_items: bool,
) -> int:
    top = parse_top_changelog_entry(changelog_path)

    for label, path in (("ReleaseNotesDialog.kt", android_notes_path), ("ReleaseNotesSheetView.swift", ios_notes_path)):
        if not path.is_file():
            print(f"Erro: arquivo obrigatório não encontrado ({label}): {path}", file=sys.stderr)
            return 1

    android_raw = android_notes_path.read_text(encoding="utf-8")
    ios_raw = ios_notes_path.read_text(encoding="utf-8")

    _, _, kt_entries = parse_app_note_entries(android_raw, "kotlin")
    _, _, sw_entries = parse_app_note_entries(ios_raw, "swift")

    if check_only:
        errors: list[str] = []
        notes: list[str] = []

        kt_top = kt_entries[0]
        if kt_top.version != top.version_tag:
            errors.append(
                f"ReleaseNotesDialog.kt: versão no topo é '{kt_top.version}', esperado '{top.version_tag}'."
            )
        if kt_top.title != top.title:
            errors.append(
                f"ReleaseNotesDialog.kt: título no topo diverge do CHANGELOG ('{kt_top.title}' != '{top.title}')."
            )
        if kt_top.badge != "ATUAL" or kt_top.is_latest is not True:
            errors.append(
                f"ReleaseNotesDialog.kt: entrada '{kt_top.version}' deve ter badge='ATUAL' e isLatest=true."
            )
        if not kt_top.items:
            errors.append("ReleaseNotesDialog.kt: entrada no topo sem itens.")
        elif kt_top.items != top.items:
            msg = "ReleaseNotesDialog.kt: itens no topo diferem do texto bruto do CHANGELOG."
            if exact_items:
                errors.append(msg)
            else:
                notes.append(msg)
        for older in kt_entries[1:]:
            if older.is_latest is True or older.badge == "ATUAL":
                errors.append(
                    f"ReleaseNotesDialog.kt: entrada anterior '{older.version}' ainda marcada como ATUAL/isLatest."
                )

        m_cur = re.search(r'\bcurrentVersionString\s*=\s*"([^"]+)"', ios_raw)
        if not m_cur or m_cur.group(1) != top.version_bare:
            found_cur = m_cur.group(1) if m_cur else "<ausente>"
            errors.append(
                f"ReleaseNotesSheetView.swift: currentVersionString é '{found_cur}', esperado '{top.version_bare}'."
            )

        sw_top = sw_entries[0]
        if sw_top.version != top.version_tag:
            errors.append(
                f"ReleaseNotesSheetView.swift: versão no topo é '{sw_top.version}', esperado '{top.version_tag}'."
            )
        if sw_top.title != top.title:
            errors.append(
                f"ReleaseNotesSheetView.swift: título no topo diverge do CHANGELOG ('{sw_top.title}' != '{top.title}')."
            )
        if sw_top.badge != "ATUAL" or sw_top.is_latest is not True:
            errors.append(
                f"ReleaseNotesSheetView.swift: entrada '{sw_top.version}' deve ter badge='ATUAL' e isLatest=true."
            )
        if not sw_top.items:
            errors.append("ReleaseNotesSheetView.swift: entrada no topo sem itens.")
        elif sw_top.items != top.items:
            msg = "ReleaseNotesSheetView.swift: itens no topo diferem do texto bruto do CHANGELOG."
            if exact_items:
                errors.append(msg)
            else:
                notes.append(msg)
        for older in sw_entries[1:]:
            if older.is_latest is True or older.badge == "ATUAL":
                errors.append(
                    f"ReleaseNotesSheetView.swift: entrada anterior '{older.version}' ainda marcada como ATUAL/isLatest."
                )

        for n in notes:
            print(f"[INFO] {n}")
        if errors:
            for e in errors:
                print(f"[FAIL] {e}", file=sys.stderr)
            return 1
        print(
            f"[PASS] Notas in-app Android/iOS sincronizadas com o topo do CHANGELOG ({top.version_tag}, {len(top.items)} itens)."
        )
        return 0

    # Modo escrita (--sync-app-notes): sincroniza Android e iOS a partir do topo do CHANGELOG
    def apply_sync(raw_text: str, entries: list[AppNoteEntry], lang: str) -> str:
        nl = "\r\n" if "\r\n" in raw_text else "\n"
        indent = _detect_line_indent(raw_text, entries[0].start)
        rendered = (
            _render_kotlin_entry(top, indent, nl)
            if lang == "kotlin"
            else _render_swift_entry(top, indent, nl)
        )

        updated = raw_text
        if entries[0].version == top.version_tag:
            # Rebaixa eventuais entradas anteriores marcadas como ATUAL (de trás para frente para preservar índices)
            for older in reversed(entries[1:]):
                old_blk = updated[older.start : older.end]
                demoted = _demote_entry_block(old_blk, lang)
                if demoted != old_blk:
                    updated = updated[: older.start] + demoted + updated[older.end :]
            updated = updated[: entries[0].start] + rendered + updated[entries[0].end :]
        else:
            # Rebaixa todas as entradas existentes e insere a nova no topo
            for existing in reversed(entries):
                old_blk = updated[existing.start : existing.end]
                demoted = _demote_entry_block(old_blk, lang)
                if demoted != old_blk:
                    updated = updated[: existing.start] + demoted + updated[existing.end :]
            insert_pos = entries[0].start
            updated = (
                updated[:insert_pos]
                + rendered
                + ","
                + nl
                + indent
                + updated[insert_pos:]
            )

        if lang == "swift":
            updated, count = re.subn(
                r'(\bcurrentVersionString\s*=\s*)"\d+\.\d+\.\d+"',
                rf'\1"{top.version_bare}"',
                updated,
                count=1,
            )
            if count == 0:
                raise ValueError("Não foi possível atualizar currentVersionString em ReleaseNotesSheetView.swift.")
        return updated

    new_android = apply_sync(android_raw, kt_entries, "kotlin")
    new_ios = apply_sync(ios_raw, sw_entries, "swift")

    if new_android != android_raw:
        with android_notes_path.open("w", encoding="utf-8", newline="") as fh:
            fh.write(new_android)
        print(f"[UPDATED] {android_notes_path} -> {top.version_tag} ({len(top.items)} itens)")
    else:
        print(f"[OK]      {android_notes_path} já sincronizado com {top.version_tag}")

    if new_ios != ios_raw:
        with ios_notes_path.open("w", encoding="utf-8", newline="") as fh:
            fh.write(new_ios)
        print(f"[UPDATED] {ios_notes_path} -> {top.version_tag} ({len(top.items)} itens)")
    else:
        print(f"[OK]      {ios_notes_path} já sincronizado com {top.version_tag}")

    return 0


def main() -> int:
    repo_root = Path(__file__).resolve().parent.parent
    parser = argparse.ArgumentParser(
        description="Extrai notas da release a partir do CHANGELOG.md e sincroniza/valida ReleaseNotes Android/iOS."
    )
    parser.add_argument(
        "--version",
        help="Versão alvo (ex.: 1.9.15 ou v1.9.15). Se omitida, lê build.gradle.kts.",
    )
    parser.add_argument(
        "--version-code",
        type=int,
        help="versionCode correspondente. Se omitido, lê build.gradle.kts.",
    )
    parser.add_argument(
        "--changelog",
        default=str(repo_root / "CHANGELOG.md"),
        help="Caminho para o CHANGELOG.md.",
    )
    parser.add_argument(
        "--gradle",
        default=str(repo_root / "android-app" / "app" / "build.gradle.kts"),
        help="Caminho para android-app/app/build.gradle.kts.",
    )
    parser.add_argument(
        "--out",
        help="Arquivo de saída UTF-8 (LF). Se omitido, imprime na saída padrão.",
    )
    parser.add_argument(
        "--strict",
        action="store_true",
        help="Falha com código != 0 se a seção da versão não existir no CHANGELOG.md.",
    )
    parser.add_argument(
        "--sync-app-notes",
        action="store_true",
        help="Lê apenas a entrada do topo do CHANGELOG.md e sincroniza ReleaseNotesDialog.kt e ReleaseNotesSheetView.swift.",
    )
    parser.add_argument(
        "--check",
        action="store_true",
        help="Usado com --sync-app-notes: apenas verifica sincronismo sem alterar arquivos.",
    )
    parser.add_argument(
        "--exact-items",
        action="store_true",
        help="Usado com --sync-app-notes --check: exige paridade textual exata dos itens com o CHANGELOG.md.",
    )
    parser.add_argument(
        "--android-notes",
        default=str(
            repo_root
            / "android-app"
            / "app"
            / "src"
            / "main"
            / "java"
            / "br"
            / "ufop"
            / "campus"
            / "ui"
            / "profile"
            / "ReleaseNotesDialog.kt"
        ),
        help="Caminho para ReleaseNotesDialog.kt.",
    )
    parser.add_argument(
        "--ios-notes",
        default=str(
            repo_root
            / "ios-app"
            / "CampusUFOP"
            / "Features"
            / "Profile"
            / "ReleaseNotesSheetView.swift"
        ),
        help="Caminho para ReleaseNotesSheetView.swift.",
    )
    args = parser.parse_args()

    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    if hasattr(sys.stderr, "reconfigure"):
        sys.stderr.reconfigure(encoding="utf-8")

    if args.sync_app_notes:
        try:
            return sync_or_check_app_notes(
                changelog_path=Path(args.changelog),
                android_notes_path=Path(args.android_notes),
                ios_notes_path=Path(args.ios_notes),
                check_only=args.check,
                exact_items=args.exact_items,
            )
        except (FileNotFoundError, ValueError) as exc:
            print(f"Erro: {exc}", file=sys.stderr)
            return 1

    gradle_version, gradle_code = infer_from_gradle(Path(args.gradle))
    version = args.version or gradle_version
    if not version:
        print(
            "Erro: informe --version ou garanta versionName em build.gradle.kts.",
            file=sys.stderr,
        )
        return 1

    version_code = args.version_code if args.version_code is not None else gradle_code

    try:
        notes = build_release_notes(
            version=version,
            version_code=version_code,
            changelog_path=Path(args.changelog),
            strict=args.strict,
        )
    except (FileNotFoundError, ValueError) as exc:
        print(f"Erro: {exc}", file=sys.stderr)
        return 1

    if args.out:
        out_path = Path(args.out)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(notes, encoding="utf-8", newline="\n")
    else:
        sys.stdout.write(notes)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
