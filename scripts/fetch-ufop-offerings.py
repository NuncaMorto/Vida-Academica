#!/usr/bin/env python3
"""Extrai as ofertas oficiais de disciplinas da UFOP (Zeppelin10) por departamento.

Fonte oficial:
- https://zeppelin10.ufop.br/HorarioAulas/ (sessão JSF/Mojarra)

Gera arquivos JSON compactos, determinísticos e sincronizados:
- android-app/app/src/main/assets/ufop_ofertas_<semestre>.json
- docs/data/ufop_ofertas_<semestre>.json
"""

from __future__ import annotations

import argparse
from collections import Counter
from datetime import datetime, timezone
import html
import http.cookiejar
import json
from pathlib import Path
import re
import ssl
import sys
import time
from typing import Any
import urllib.error
import urllib.parse
import urllib.request

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8")

REPO_ROOT = Path(__file__).resolve().parent.parent
ANDROID_ASSETS_DIR = REPO_ROOT / "android-app" / "app" / "src" / "main" / "assets"
DOCS_DATA_DIR = REPO_ROOT / "docs" / "data"

ZEPPELIN_URL = "https://zeppelin10.ufop.br/HorarioAulas/"
ZEPPELIN_ORIGIN = "https://zeppelin10.ufop.br/"
USER_AGENT = "VidaAcademicaUFOP/1.0 (+https://github.com/NuncaMorto/Vida-Academica)"
HTTP_TIMEOUT_SECONDS = 30

# 16 slots oficiais de 50 min da UFOP (manhã, tarde e noite).
OFFICIAL_SLOTS: tuple[tuple[str, str, str], ...] = (
    ("07:30", "08:20", "manha"),
    ("08:20", "09:10", "manha"),
    ("09:20", "10:10", "manha"),
    ("10:10", "11:00", "manha"),
    ("11:10", "12:00", "manha"),
    ("12:00", "12:50", "manha"),
    ("13:30", "14:20", "tarde"),
    ("14:20", "15:10", "tarde"),
    ("15:20", "16:10", "tarde"),
    ("16:10", "17:00", "tarde"),
    ("17:10", "18:00", "tarde"),
    ("18:00", "18:50", "tarde"),
    ("19:00", "19:50", "noite"),
    ("19:50", "20:40", "noite"),
    ("21:00", "21:50", "noite"),
    ("21:50", "22:40", "noite"),
)

DAY_ORDER: dict[str, int] = {
    "SEG": 0,
    "TER": 1,
    "QUA": 2,
    "QUI": 3,
    "SEX": 4,
    "SAB": 5,
    "DOM": 6,
}

TIME_ORDER: dict[str, int] = {start: idx for idx, (start, _, _) in enumerate(OFFICIAL_SLOTS)}
SLOT_LOOKUP: dict[str, tuple[str, str]] = {
    start: (end, turno) for start, end, turno in OFFICIAL_SLOTS
}

FORM_ACTION_RE = re.compile(
    r'<form\b[^>]*\bid=["\']formPrincipal["\'][^>]*\baction=["\']([^"\']+)["\']',
    re.I,
)
VIEWSTATE_INPUT_RE = re.compile(
    r'<input\b[^>]*\bname=["\']javax\.faces\.ViewState["\'][^>]*\bvalue=["\']([^"\']+)["\']',
    re.I,
)
VIEWSTATE_AJAX_RE = re.compile(
    r'<update\s+id=["\'][^"\']*javax\.faces\.ViewState[^"\']*["\']><!\[CDATA\[([^\]]+)\]\]></update>',
    re.I,
)
SELECTED_SEMESTER_RE = re.compile(
    r'<select\b[^>]*\bid=["\']formPrincipal:anoSemestre["\'][^>]*>.*?'
    r'<option\b[^>]*\bvalue=["\']([^"\']+)["\'][^>]*\bselected=["\']selected["\']',
    re.I | re.S,
)
DEPT_ROW_RE = re.compile(
    r"formPrincipal:tabela:(\d+):(j_idt\d+)['\"].*?"
    r'id=["\']formPrincipal:tabela:\1:codigoDepartamento["\'][^>]*>(.*?)</span>.*?'
    r'id=["\']formPrincipal:tabela:\1:descricao["\'][^>]*>(.*?)</span>',
    re.I | re.S,
)
OFFERING_TABLE_RE = re.compile(
    r'<table\b[^>]*\bid=["\']formPrincipal:tabela["\'][^>]*>(.*?)</table>',
    re.I | re.S,
)
TR_ROW_RE = re.compile(
    r'<tr\b[^>]*\bclass=["\'](?:impar|par)["\'][^>]*>(.*?)</tr>',
    re.I | re.S,
)
SPAN_FIELD_RE = re.compile(
    r'<span\b[^>]*\bid=["\']formPrincipal:tabela:\d+:([a-zA-Z0-9_]+)["\'][^>]*>(.*?)</span>',
    re.I | re.S,
)
SCHEDULE_PART_RE = re.compile(
    r"^(SEG|TER|QUA|QUI|SEX|SAB|DOM)\s+(\d{2}:\d{2})\s*[-–]\s*(\d{2}:\d{2})(?:\(([A-Z+]+)\))?$",
    re.I,
)
PROF_KIND_SUFFIX_RE = re.compile(r"\s*\((T\+P|T|P)\)\s*$", re.I)
TAG_STRIP_RE = re.compile(r"<[^>]+>")


def to_minutes(hhmm: str) -> int:
    hh, mm = hhmm.split(":")
    return int(hh) * 60 + int(mm)


OFFICIAL_SLOTS_MINUTES: tuple[tuple[str, str, str, int, int], ...] = tuple(
    (start, end, turno, to_minutes(start), to_minutes(end))
    for start, end, turno in OFFICIAL_SLOTS
)


def clean_html_text(raw: str) -> str:
    text = html.unescape(TAG_STRIP_RE.sub("", raw))
    return re.sub(r"\s+", " ", text).strip()


def normalize_modality(raw_oferta: str) -> str:
    cleaned = re.sub(r"\s+", " ", raw_oferta).strip().upper()
    if not cleaned:
        return ""
    if cleaned == "PRESENCIAL":
        return "Presencial"
    if cleaned in ("ENSINO À DISTÂNCIA", "ENSINO A DISTANCIA", "EAD"):
        return "Ensino à Distância"
    if cleaned in ("SEMI PRESENCIAL", "SEMIPRESENCIAL", "SEMI-PRESENCIAL"):
        return "Semipresencial"
    return raw_oferta.strip().title()


def normalize_language(raw_idioma: str) -> str:
    cleaned = re.sub(r"\s+", " ", raw_idioma).strip().upper()
    mapping = {
        "PORTUGUES": "Português",
        "PORTUGUÊS": "Português",
        "INGLES": "Inglês",
        "INGLÊS": "Inglês",
        "ESPANHOL": "Espanhol",
        "FRANCES": "Francês",
        "FRANCÊS": "Francês",
        "ALEMAO": "Alemão",
        "ALEMÃO": "Alemão",
        "ITALIANO": "Italiano",
    }
    if not cleaned:
        return ""
    return mapping.get(cleaned, raw_idioma.strip().title())


def parse_professors(raw_professors: str) -> tuple[list[str], set[str]]:
    """Extrai lista deduplicada de professores e os tipos (T/P) inferidos dos sufixos."""
    names: list[str] = []
    seen: set[str] = set()
    inferred_kinds: set[str] = set()

    for part in raw_professors.split("/"):
        token = re.sub(r"\s+", " ", part).strip()
        if not token:
            continue
        m_kind = PROF_KIND_SUFFIX_RE.search(token)
        if m_kind:
            raw_k = m_kind.group(1).upper()
            if raw_k == "T+P":
                inferred_kinds.update(("T", "P"))
            else:
                inferred_kinds.add(raw_k)
            token = PROF_KIND_SUFFIX_RE.sub("", token).strip()
        if token and token.casefold() not in seen:
            seen.add(token.casefold())
            names.append(token)
    return names, inferred_kinds


def combine_kinds(existing: str, incoming: str) -> str:
    parts: set[str] = set()
    for val in (existing, incoming):
        up = val.strip().upper()
        if up == "T+P":
            parts.update(("T", "P"))
        elif up:
            parts.add(up)
    if "T" in parts and "P" in parts:
        return "T+P"
    if "T" in parts:
        return "T"
    if "P" in parts:
        return "P"
    return sorted(parts)[0] if parts else ""


def parse_schedule_slots(raw_schedule: str) -> list[dict[str, str]]:
    """Normaliza a string de horário UFOP nos 16 slots oficiais de 50 minutos."""
    if not raw_schedule.strip():
        return []

    slot_map: dict[tuple[str, str], dict[str, str]] = {}
    for raw_part in raw_schedule.split("/"):
        part = re.sub(r"\s+", " ", raw_part).strip()
        if not part:
            continue
        m = SCHEDULE_PART_RE.match(part)
        if not m:
            continue

        day = m.group(1).upper()
        start_min = to_minutes(m.group(2))
        end_min = to_minutes(m.group(3))
        kind = (m.group(4) or "T").upper()

        matched = [
            (s_start, s_end, turno)
            for s_start, s_end, turno, s_start_min, s_end_min in OFFICIAL_SLOTS_MINUTES
            if s_start_min >= start_min and s_end_min <= end_min
        ]
        if not matched:
            matched = [
                (s_start, s_end, turno)
                for s_start, s_end, turno, s_start_min, s_end_min in OFFICIAL_SLOTS_MINUTES
                if s_start_min < end_min and s_end_min > start_min
            ]

        for s_start, s_end, turno in matched:
            key = (day, s_start)
            if key in slot_map:
                slot_map[key]["kind"] = combine_kinds(slot_map[key]["kind"], kind)
            else:
                slot_map[key] = {
                    "day": day,
                    "time": s_start,
                    "end": s_end,
                    "turno": turno,
                    "kind": kind,
                }

    return sorted(
        slot_map.values(),
        key=lambda s: (DAY_ORDER.get(s["day"], 99), TIME_ORDER.get(s["time"], 99)),
    )


def parse_int(raw: str) -> int:
    digits = re.sub(r"[^\d-]", "", raw.strip())
    if not digits:
        return 0
    try:
        return max(0, int(digits))
    except ValueError:
        return 0


class ZeppelinSession:
    """Gerencia sessão JSF/Mojarra (cookies, ViewState e POSTs) no Zeppelin10 UFOP."""

    def __init__(self, timeout: int = HTTP_TIMEOUT_SECONDS, retries: int = 3) -> None:
        self.timeout = timeout
        self.retries = max(1, retries)
        self.cookie_jar = http.cookiejar.CookieJar()
        self.ssl_ctx = ssl.create_default_context()
        self.opener = urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(self.cookie_jar),
            urllib.request.HTTPSHandler(context=self.ssl_ctx),
        )
        self.post_url: str = ZEPPELIN_URL
        self.view_state: str = ""
        self.semester: str = ""
        self.departments: list[dict[str, Any]] = []

    def _open_with_retry(self, req: urllib.request.Request) -> str:
        last_exc: Exception | None = None
        for attempt in range(1, self.retries + 1):
            try:
                with self.opener.open(req, timeout=self.timeout) as resp:
                    return resp.read().decode("utf-8", errors="replace")
            except (urllib.error.URLError, TimeoutError, OSError) as exc:
                last_exc = exc
                if attempt < self.retries:
                    time.sleep(0.5 * attempt)
        assert last_exc is not None
        raise last_exc

    def initialize(self, target_semester: str) -> list[dict[str, Any]]:
        """Abre a página inicial, ajusta o semestre alvo se necessário e lê os departamentos."""
        self.cookie_jar.clear()
        req = urllib.request.Request(
            ZEPPELIN_URL,
            headers={"User-Agent": USER_AGENT},
        )
        page_html = self._open_with_retry(req)

        m_action = FORM_ACTION_RE.search(page_html)
        if not m_action:
            raise RuntimeError("Não foi possível localizar action do formPrincipal no Zeppelin10.")
        self.post_url = urllib.parse.urljoin(ZEPPELIN_ORIGIN, html.unescape(m_action.group(1)))

        m_vs = VIEWSTATE_INPUT_RE.search(page_html)
        if not m_vs:
            raise RuntimeError("Não foi possível localizar javax.faces.ViewState no Zeppelin10.")
        self.view_state = html.unescape(m_vs.group(1))

        m_sem = SELECTED_SEMESTER_RE.search(page_html)
        selected_semester = html.unescape(m_sem.group(1)).strip() if m_sem else ""
        self.semester = target_semester

        dept_source_html = page_html
        if selected_semester and selected_semester != target_semester:
            dept_source_html = self._switch_semester(target_semester)

        self.departments = self._parse_departments(dept_source_html)
        if not self.departments:
            raise RuntimeError(
                f"Nenhum departamento encontrado no Zeppelin10 para o semestre '{target_semester}'."
            )
        return self.departments

    def _switch_semester(self, target_semester: str) -> str:
        """Dispara o evento Mojarra partial/ajax de troca de `formPrincipal:anoSemestre`."""
        payload = urllib.parse.urlencode(
            {
                "javax.faces.partial.ajax": "true",
                "javax.faces.source": "formPrincipal:anoSemestre",
                "javax.faces.partial.execute": "@all",
                "javax.faces.partial.render": "formPrincipal:caminhoMenu formPrincipal:tabela",
                "javax.faces.behavior.event": "change",
                "javax.faces.partial.event": "change",
                "formPrincipal": "formPrincipal",
                "formPrincipal:anoSemestre": target_semester,
                "javax.faces.ViewState": self.view_state,
            }
        ).encode("utf-8")
        req = urllib.request.Request(
            self.post_url,
            data=payload,
            headers={
                "User-Agent": USER_AGENT,
                "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8",
                "Faces-Request": "partial/ajax",
            },
        )
        xml_resp = self._open_with_retry(req)
        m_vs = VIEWSTATE_AJAX_RE.search(xml_resp)
        if m_vs:
            self.view_state = html.unescape(m_vs.group(1))
        return xml_resp

    @staticmethod
    def _parse_departments(source_html: str) -> list[dict[str, Any]]:
        depts: list[dict[str, Any]] = []
        for row_idx_str, btn_id, raw_code, raw_name in DEPT_ROW_RE.findall(source_html):
            depts.append(
                {
                    "code": clean_html_text(raw_code).upper(),
                    "name": clean_html_text(raw_name),
                    "rowIndex": int(row_idx_str),
                    "buttonId": btn_id,
                }
            )
        depts.sort(key=lambda d: d["rowIndex"])
        return depts

    def fetch_department_html(self, dept: dict[str, Any]) -> str:
        """Executa POST JSF para um departamento específico com fallback de renovação de sessão."""
        field_name = f"formPrincipal:tabela:{dept['rowIndex']}:{dept['buttonId']}"
        for session_try in range(2):
            payload = urllib.parse.urlencode(
                {
                    "formPrincipal": "formPrincipal",
                    "formPrincipal:anoSemestre": self.semester,
                    field_name: field_name,
                    "javax.faces.ViewState": self.view_state,
                }
            ).encode("utf-8")
            req = urllib.request.Request(
                self.post_url,
                data=payload,
                headers={
                    "User-Agent": USER_AGENT,
                    "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8",
                },
            )
            page_html = self._open_with_retry(req)
            if "formPrincipal:tabela" in page_html and (
                ":disciplina" in page_html or "cabecalhoTabela" in page_html
            ):
                return page_html
            if session_try == 0:
                # ViewState/sessão pode ter expirado; reinicializa e tenta mais uma vez.
                self.initialize(self.semester)
        raise RuntimeError(
            f"Resposta HTML inválida do Zeppelin10 ao consultar departamento {dept['code']}."
        )


def parse_department_rows(dept_html: str) -> list[dict[str, str]]:
    """Extrai as linhas brutas da tabela `formPrincipal:tabela` de um departamento."""
    m_table = OFFERING_TABLE_RE.search(dept_html)
    table_body = m_table.group(1) if m_table else dept_html
    parsed_rows: list[dict[str, str]] = []
    for tr_html in TR_ROW_RE.findall(table_body):
        fields: dict[str, str] = {}
        for field_name, raw_val in SPAN_FIELD_RE.findall(tr_html):
            fields[field_name] = clean_html_text(raw_val)
        if fields.get("codigo") or fields.get("disciplina"):
            parsed_rows.append(fields)
    return parsed_rows


def turma_sort_key(turma_id: str) -> tuple[int, str]:
    if turma_id.isdigit():
        return (int(turma_id), turma_id)
    m = re.match(r"^(\d+)", turma_id)
    if m:
        return (int(m.group(1)), turma_id)
    return (999999, turma_id)


def merge_distinct_text(existing: str, incoming: str) -> str:
    if not incoming:
        return existing
    if not existing:
        return incoming
    parts = [p.strip() for p in existing.split(" / ") if p.strip()]
    for inc in [p.strip() for p in incoming.split(" / ") if p.strip()]:
        if inc not in parts:
            parts.append(inc)
    return " / ".join(parts)


def build_offerings_from_rows(
    dept: dict[str, Any],
    rows: list[dict[str, str]],
    offerings_by_code: dict[str, dict[str, Any]],
) -> None:
    """Agrupa linhas de um departamento em disciplinas -> turmas deduplicando slots."""
    for row in rows:
        code = row.get("codigo", "").upper().strip()
        if not code:
            continue
        name = row.get("disciplina", "").strip()
        turma_id = row.get("turma", "").strip() or "1"
        raw_schedule = row.get("horario", "").strip()
        slots = parse_schedule_slots(raw_schedule)
        modality = normalize_modality(row.get("oferta", ""))
        vac_remaining = parse_int(row.get("vagas", "0"))
        enrolled = parse_int(row.get("matriculados", "0"))
        professors, prof_kinds = parse_professors(row.get("professores", ""))
        building = row.get("predio", "").strip()
        language = normalize_language(row.get("idioma", ""))
        reservation = row.get("reserva", "").strip()

        course_entry = offerings_by_code.get(code)
        if course_entry is None:
            course_entry = {
                "code": code,
                "name": name,
                "department": dept["code"],
                "departmentName": dept["name"],
                "_modalities": Counter(),
                "_turmas": {},
            }
            offerings_by_code[code] = course_entry
        elif not course_entry["name"] and name:
            course_entry["name"] = name

        if modality:
            course_entry["_modalities"][modality] += 1

        turma_entry = course_entry["_turmas"].get(turma_id)
        if turma_entry is None:
            turma_entry = {
                "id": turma_id,
                "_slot_map": {},
                "_inferred_kinds": set(),
                "professors": [],
                "_prof_seen": set(),
                "building": building,
                "language": language,
                "reservation": reservation,
                "vacanciesRemaining": vac_remaining,
                "enrolledCount": enrolled,
                "rawSchedule": raw_schedule,
            }
            course_entry["_turmas"][turma_id] = turma_entry
        else:
            turma_entry["building"] = merge_distinct_text(turma_entry["building"], building)
            turma_entry["language"] = merge_distinct_text(turma_entry["language"], language)
            turma_entry["reservation"] = merge_distinct_text(
                turma_entry["reservation"], reservation
            )
            turma_entry["rawSchedule"] = merge_distinct_text(
                turma_entry["rawSchedule"], raw_schedule
            )
            turma_entry["vacanciesRemaining"] = max(
                turma_entry["vacanciesRemaining"], vac_remaining
            )
            turma_entry["enrolledCount"] = max(turma_entry["enrolledCount"], enrolled)

        turma_entry["_inferred_kinds"].update(prof_kinds)
        for prof in professors:
            key = prof.casefold()
            if key not in turma_entry["_prof_seen"]:
                turma_entry["_prof_seen"].add(key)
                turma_entry["professors"].append(prof)

        for slot in slots:
            s_key = (slot["day"], slot["time"])
            if s_key in turma_entry["_slot_map"]:
                turma_entry["_slot_map"][s_key]["kind"] = combine_kinds(
                    turma_entry["_slot_map"][s_key]["kind"], slot["kind"]
                )
            else:
                turma_entry["_slot_map"][s_key] = dict(slot)


def finalize_offerings(offerings_by_code: dict[str, dict[str, Any]]) -> list[dict[str, Any]]:
    """Finaliza estrutura canônica ordenada por código de disciplina e ID de turma."""
    finalized: list[dict[str, Any]] = []
    for code in sorted(offerings_by_code.keys()):
        raw_course = offerings_by_code[code]
        turmas_out: list[dict[str, Any]] = []

        for turma_id in sorted(raw_course["_turmas"].keys(), key=turma_sort_key):
            raw_turma = raw_course["_turmas"][turma_id]
            sorted_slots = sorted(
                raw_turma["_slot_map"].values(),
                key=lambda s: (DAY_ORDER.get(s["day"], 99), TIME_ORDER.get(s["time"], 99)),
            )

            kind_acc = ""
            for s in sorted_slots:
                kind_acc = combine_kinds(kind_acc, s["kind"])
            if not kind_acc:
                for pk in sorted(raw_turma["_inferred_kinds"]):
                    kind_acc = combine_kinds(kind_acc, pk)

            turma_label = f"{turma_id}{kind_acc}" if kind_acc else turma_id
            vac_rem = int(raw_turma["vacanciesRemaining"])
            enrolled = int(raw_turma["enrolledCount"])
            vac_total = vac_rem + enrolled

            turmas_out.append(
                {
                    "id": turma_id,
                    "label": turma_label,
                    "type": kind_acc,
                    "professors": raw_turma["professors"],
                    "building": raw_turma["building"],
                    "language": raw_turma["language"],
                    "reservation": raw_turma["reservation"],
                    "vacanciesTotal": vac_total,
                    "vacanciesRemaining": vac_rem,
                    "enrolledCount": enrolled,
                    "rawSchedule": raw_turma["rawSchedule"],
                    "slots": sorted_slots,
                }
            )

        modalities: Counter[str] = raw_course["_modalities"]
        modality = modalities.most_common(1)[0][0] if modalities else "Presencial"
        hours_week = max((len(t["slots"]) for t in turmas_out), default=0)

        finalized.append(
            {
                "code": raw_course["code"],
                "name": raw_course["name"],
                "department": raw_course["department"],
                "departmentName": raw_course["departmentName"],
                "modality": modality,
                "hoursWeek": hours_week,
                "turmas": turmas_out,
            }
        )
    return finalized


def build_catalog(
    semester: str,
    delay: float,
    retries: int,
    department_filter: str | None = None,
) -> dict[str, Any]:
    """Executa coleta completa do Zeppelin10 para o semestre especificado."""
    session = ZeppelinSession(timeout=HTTP_TIMEOUT_SECONDS, retries=retries)
    departments = session.initialize(semester)

    target_depts = departments
    if department_filter:
        code_up = department_filter.strip().upper()
        target_depts = [d for d in departments if d["code"] == code_up]
        if not target_depts:
            raise RuntimeError(f"Departamento '{code_up}' não encontrado na lista oficial.")

    offerings_by_code: dict[str, dict[str, Any]] = {}
    total_raw_rows = 0

    for pos, dept in enumerate(target_depts):
        dept_html = session.fetch_department_html(dept)
        rows = parse_department_rows(dept_html)
        total_raw_rows += len(rows)
        build_offerings_from_rows(dept, rows, offerings_by_code)
        print(
            f"  [{pos + 1:02d}/{len(target_depts):02d}] {dept['code']:6s} "
            f"({len(rows):3d} linhas) — {dept['name']}"
        )
        if delay > 0 and pos + 1 < len(target_depts):
            time.sleep(delay)

    offerings = finalize_offerings(offerings_by_code)
    section_count = sum(len(o["turmas"]) for o in offerings)
    clean_departments = [
        {
            "code": d["code"],
            "name": d["name"],
            "rowIndex": d["rowIndex"],
        }
        for d in target_depts
    ]

    print(
        f"[INFO] Linhas HTML processadas: {total_raw_rows} | "
        f"Disciplinas: {len(offerings)} | Turmas: {section_count}"
    )

    return {
        "schemaVersion": 1,
        "semester": semester,
        "sourceUrl": ZEPPELIN_URL,
        "generatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "departmentCount": len(clean_departments),
        "courseCount": len(offerings),
        "sectionCount": section_count,
        "departments": clean_departments,
        "offerings": offerings,
    }


def validate_catalog(catalog: dict[str, Any], expect_full: bool = True) -> list[str]:
    """Valida integridade estrutural, contagens e normalização de slots do catálogo."""
    errors: list[str] = []
    required_root = (
        "schemaVersion",
        "semester",
        "sourceUrl",
        "generatedAt",
        "departmentCount",
        "courseCount",
        "sectionCount",
        "departments",
        "offerings",
    )
    for key in required_root:
        if key not in catalog:
            errors.append(f"Campo raiz obrigatório ausente: {key}")
    if errors:
        return errors

    if catalog["schemaVersion"] != 1:
        errors.append(f"schemaVersion inesperado: {catalog['schemaVersion']}")

    departments = catalog["departments"]
    offerings = catalog["offerings"]
    if not isinstance(departments, list) or not isinstance(offerings, list):
        errors.append("departments e offerings devem ser listas.")
        return errors

    if catalog["departmentCount"] != len(departments):
        errors.append(
            f"departmentCount ({catalog['departmentCount']}) != len(departments) ({len(departments)})"
        )
    if expect_full and len(departments) < 40:
        errors.append(f"Poucos departamentos extraídos: {len(departments)}")
    if catalog["courseCount"] != len(offerings):
        errors.append(
            f"courseCount ({catalog['courseCount']}) != len(offerings) ({len(offerings)})"
        )

    dept_codes = [d.get("code") for d in departments]
    if len(dept_codes) != len(set(dept_codes)):
        errors.append("Códigos de departamento duplicados em departments.")

    seen_courses: set[str] = set()
    total_sections = 0
    for off in offerings:
        code = off.get("code", "")
        if not code:
            errors.append("Oferta sem código.")
            continue
        if code in seen_courses:
            errors.append(f"Código de disciplina duplicado: {code}")
        seen_courses.add(code)

        turmas = off.get("turmas", [])
        if not turmas:
            errors.append(f"Disciplina sem turmas: {code}")
            continue
        total_sections += len(turmas)

        seen_turmas: set[str] = set()
        for turma in turmas:
            tid = turma.get("id", "")
            if not tid:
                errors.append(f"Turma sem id em {code}")
            elif tid in seen_turmas:
                errors.append(f"Turma duplicada {tid} em {code}")
            seen_turmas.add(tid)

            vac_rem = turma.get("vacanciesRemaining")
            enrolled = turma.get("enrolledCount")
            vac_tot = turma.get("vacanciesTotal")
            if not all(isinstance(v, int) and v >= 0 for v in (vac_rem, enrolled, vac_tot)):
                errors.append(f"Contagens de vagas inválidas em {code}/{tid}")
            elif vac_tot != vac_rem + enrolled:
                errors.append(
                    f"vacanciesTotal ({vac_tot}) != vacanciesRemaining ({vac_rem}) + enrolledCount ({enrolled}) em {code}/{tid}"
                )

            seen_slots: set[tuple[str, str]] = set()
            for slot in turma.get("slots", []):
                day = slot.get("day", "")
                start = slot.get("time", "")
                end = slot.get("end", "")
                turno = slot.get("turno", "")
                if day not in DAY_ORDER:
                    errors.append(f"Dia inválido '{day}' em {code}/{tid}")
                expected = SLOT_LOOKUP.get(start)
                if expected is None or expected != (end, turno):
                    errors.append(f"Slot fora da grade oficial {slot} em {code}/{tid}")
                if (day, start) in seen_slots:
                    errors.append(f"Slot duplicado {(day, start)} em {code}/{tid}")
                seen_slots.add((day, start))

    if catalog["sectionCount"] != total_sections:
        errors.append(
            f"sectionCount ({catalog['sectionCount']}) != total real ({total_sections})"
        )
    if expect_full and total_sections == 0:
        errors.append("Nenhuma turma extraída.")

    return errors


def output_paths_for_semester(semester: str) -> tuple[Path, Path]:
    slug = re.sub(r"[^0-9A-Za-z]+", "_", semester.strip()).strip("_")
    filename = f"ufop_ofertas_{slug}.json"
    return ANDROID_ASSETS_DIR / filename, DOCS_DATA_DIR / filename


def run_check(semester: str) -> int:
    android_path, docs_path = output_paths_for_semester(semester)
    for path in (android_path, docs_path):
        if not path.is_file():
            print(f"[ERRO] Arquivo ausente: {path.relative_to(REPO_ROOT)}", file=sys.stderr)
            return 1

    raw_android = android_path.read_text(encoding="utf-8")
    raw_docs = docs_path.read_text(encoding="utf-8")
    if raw_android != raw_docs:
        print(
            f"[ERRO] Dessincronia entre {android_path.relative_to(REPO_ROOT)} "
            f"e {docs_path.relative_to(REPO_ROOT)}.",
            file=sys.stderr,
        )
        return 1

    try:
        data = json.loads(raw_android)
    except json.JSONDecodeError as exc:
        print(f"[ERRO] JSON inválido: {exc}", file=sys.stderr)
        return 1

    errors = validate_catalog(data, expect_full=True)
    if errors:
        for err in errors[:20]:
            print(f"[ERRO] {err}", file=sys.stderr)
        return 1

    size_kb = len(raw_android.encode("utf-8")) / 1024.0
    print(
        f"[OK] Catálogo {data['semester']} válido e sincronizado ({size_kb:.1f} KB): "
        f"{data['departmentCount']} departamentos, {data['courseCount']} disciplinas, "
        f"{data['sectionCount']} turmas."
    )
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Extrai ofertas oficiais de disciplinas da UFOP (Zeppelin10) por departamento."
    )
    parser.add_argument(
        "--semester",
        default="2026/2",
        help="Semestre alvo no Zeppelin10 (padrão: 2026/2).",
    )
    parser.add_argument(
        "--delay",
        type=float,
        default=0.12,
        help="Intervalo cortês em segundos entre POSTs de departamentos (padrão: 0.12).",
    )
    parser.add_argument(
        "--retries",
        type=int,
        default=3,
        help="Número máximo de tentativas por requisição HTTP (padrão: 3).",
    )
    parser.add_argument(
        "--department",
        default=None,
        help="Filtra um único departamento (ex.: DECOM) para depuração com --dry-run.",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Executa coleta e validação em memória sem gravar arquivos.",
    )
    parser.add_argument(
        "--check",
        action="store_true",
        help="Valida schema e sincronia entre os dois JSONs gerados.",
    )
    args = parser.parse_args()

    if args.check:
        return run_check(args.semester)

    if args.department and not args.dry_run:
        print(
            "[ERRO] Use --department apenas em conjunto com --dry-run para evitar sobrescrever o catálogo completo.",
            file=sys.stderr,
        )
        return 2

    catalog = build_catalog(
        semester=args.semester,
        delay=max(0.0, args.delay),
        retries=max(1, args.retries),
        department_filter=args.department,
    )
    errors = validate_catalog(catalog, expect_full=args.department is None)
    if errors:
        for err in errors[:20]:
            print(f"[ERRO] {err}", file=sys.stderr)
        return 1

    rendered = json.dumps(catalog, ensure_ascii=False, separators=(",", ":")) + "\n"
    size_kb = len(rendered.encode("utf-8")) / 1024.0
    print(
        f"[OK] Catálogo {catalog['semester']} gerado ({size_kb:.1f} KB): "
        f"{catalog['departmentCount']} departamentos, {catalog['courseCount']} disciplinas, "
        f"{catalog['sectionCount']} turmas."
    )

    if args.dry_run:
        print("[DRY-RUN] Nenhum arquivo gravado.")
        return 0

    android_path, docs_path = output_paths_for_semester(args.semester)
    for path in (android_path, docs_path):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(rendered, encoding="utf-8", newline="\n")
        print(f"[GRAVADO] {path.relative_to(REPO_ROOT)}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
