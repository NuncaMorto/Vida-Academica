#!/usr/bin/env python3
"""Coleta e valida a base offline de horários de ônibus (Ouro Preto e Mariana) do Vida Acadêmica UFOP.

Fontes oficiais:
- Consórcio Rota Real (12 linhas urbanas de Ouro Preto: 01 a 12)
- Transcotta (2 linhas intermunicipais: 25 Mariana ↔ Ouro Preto e 26 Mariana ↔ Saramenha)

Gera arquivos sincronizados:
- android-app/app/src/main/assets/ufop_bus_schedules.json
- docs/data/ufop_bus_schedules.json
"""

from __future__ import annotations

import argparse
from copy import deepcopy
from datetime import datetime, timezone
from html.parser import HTMLParser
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

REPO_ROOT = Path(__file__).resolve().parent.parent
ANDROID_ASSET_PATH = REPO_ROOT / "android-app" / "app" / "src" / "main" / "assets" / "ufop_bus_schedules.json"
DOCS_DATA_PATH = REPO_ROOT / "docs" / "data" / "ufop_bus_schedules.json"

ROTA_REAL_INDEX_URL = "https://consorciorotareal.com.br/horarios-linhas-onibus/"
TRANSCOTTA_INDEX_URL = "https://transcotta.com.br/horario/"
TRANSCOTTA_25_URL = "https://transcotta.com.br/horarios-mariana-x-ouro-preto/"
TRANSCOTTA_26_URL = "https://transcotta.com.br/horarios-mariana-x-saramenha/"
OSRM_BASE_URL = "https://router.project-osrm.org/route/v1/driving"

HTTP_TIMEOUT_SECONDS = 20
OSRM_TIMEOUT_SECONDS = 8
USER_AGENT = "VidaAcademicaUFOP/1.0 (+https://github.com/NuncaMorto/Vida-Academica)"
TIME_RE = re.compile(r"\b(\d{2}:\d{2})\b")
STRICT_TIME_RE = re.compile(r"^(?:[01]\d|2[0-3]):[0-5]\d$")

# Pontos de referência reais (WGS84) para estimativa de passagem via OSRM.
STOP_DEFINITIONS: dict[str, tuple[str, float, float]] = {
    "bauxita": ("Bauxita", -20.400027, -43.505982),
    "campus_ufop": ("Campus UFOP (Morro do Cruzeiro)", -20.396500, -43.508754),
    "cooperouro": ("Cooperouro", -20.402843, -43.500207),
    "hospital": ("Hospital (Santa Casa)", -20.407080, -43.509823),
    "pocinho": ("Pocinho", -20.406194, -43.496345),
    "upa": ("Nova UPA (Saramenha)", -20.400204, -43.519682),
    "saramenha": ("Saramenha", -20.409687, -43.528154),
    "estacao_barra": ("Estação / Barra", -20.390598, -43.506938),
    "barra": ("Barra", -20.391068, -43.502442),
    "ifmg": ("IFMG / Barra", -20.395070, -43.501715),
    "praca_tiradentes": ("Praça Tiradentes", -20.385772, -43.503625),
    "pilar": ("Pilar / Rosário", -20.385584, -43.510819),
    "rodoviaria": ("Rodoviária de Ouro Preto", -20.380814, -43.507535),
    "sao_cristovao": ("São Cristóvão", -20.376220, -43.515120),
    "veloso": ("São Cristóvão (Veloso)", -20.372800, -43.521500),
    "morro_sao_sebastiao": ("Morro São Sebastião", -20.375013, -43.500621),
    "morro_santana": ("Morro Santana", -20.381924, -43.488298),
    "piedade": ("Piedade", -20.385348, -43.488260),
    "padre_faria": ("Padre Faria", -20.388072, -43.491449),
    "santa_cruz": ("Santa Cruz", -20.391871, -43.491527),
    "taquaral": ("Taquaral", -20.385201, -43.479000),
    "vila_aparecida": ("Vila Aparecida", -20.395800, -43.513800),
    "jardim_alvorada": ("Jardim Alvorada", -20.404500, -43.512500),
    "passagem_mariana": ("Passagem de Mariana", -20.398951, -43.454025),
    "mariana_terminal": ("Terminal Mariana", -20.389066, -43.426787),
}

HIGHWAY_NODES = {"mariana_terminal", "passagem_mariana"}

# Cadeias de paradas ordenadas por linha e sentido (ida / volta).
ROUTE_STOP_CHAINS: dict[str, dict[str, list[str]]] = {
    "01": {
        "ida": ["rodoviaria", "praca_tiradentes", "estacao_barra", "campus_ufop", "bauxita"],
        "volta": ["bauxita", "campus_ufop", "estacao_barra", "praca_tiradentes", "rodoviaria"],
    },
    "02": {
        "ida": ["cooperouro", "bauxita", "campus_ufop", "estacao_barra", "praca_tiradentes", "morro_sao_sebastiao"],
        "volta": ["morro_sao_sebastiao", "praca_tiradentes", "estacao_barra", "campus_ufop", "bauxita", "cooperouro"],
    },
    "03": {
        "ida": ["cooperouro", "bauxita", "campus_ufop", "barra", "praca_tiradentes", "piedade"],
        "volta": ["piedade", "praca_tiradentes", "barra", "campus_ufop", "bauxita", "cooperouro"],
    },
    "04": {
        "ida": ["cooperouro", "bauxita", "campus_ufop", "barra", "praca_tiradentes", "santa_cruz"],
        "volta": ["santa_cruz", "praca_tiradentes", "barra", "campus_ufop", "bauxita", "cooperouro"],
    },
    "05": {
        "ida": ["jardim_alvorada", "campus_ufop", "bauxita", "hospital"],
    },
    "06": {
        "ida": ["morro_santana", "morro_sao_sebastiao", "praca_tiradentes", "pilar", "veloso"],
        "volta": ["veloso", "pilar", "praca_tiradentes", "morro_sao_sebastiao", "morro_santana"],
    },
    "07": {
        "ida": ["morro_sao_sebastiao", "praca_tiradentes", "pilar", "veloso"],
        "volta": ["veloso", "pilar", "praca_tiradentes", "morro_sao_sebastiao"],
    },
    "08": {
        "ida": ["pocinho", "cooperouro", "bauxita", "campus_ufop", "upa", "estacao_barra", "veloso"],
        "volta": ["veloso", "estacao_barra", "upa", "campus_ufop", "bauxita", "cooperouro", "pocinho"],
    },
    "09": {
        "ida": ["santa_cruz", "padre_faria", "barra", "praca_tiradentes", "pilar", "rodoviaria"],
        "volta": ["rodoviaria", "pilar", "praca_tiradentes", "barra", "padre_faria", "santa_cruz"],
    },
    "10": {
        "ida": ["saramenha", "upa", "bauxita", "campus_ufop", "estacao_barra", "pilar", "sao_cristovao"],
        "volta": ["sao_cristovao", "pilar", "estacao_barra", "campus_ufop", "bauxita", "upa", "saramenha"],
    },
    "11": {
        "ida": ["taquaral", "piedade", "barra", "ifmg", "campus_ufop", "bauxita", "cooperouro"],
        "volta": ["cooperouro", "bauxita", "campus_ufop", "ifmg", "barra", "piedade", "taquaral"],
    },
    "12": {
        "ida": ["piedade", "praca_tiradentes", "estacao_barra", "campus_ufop", "vila_aparecida"],
        "volta": ["vila_aparecida", "campus_ufop", "estacao_barra", "praca_tiradentes", "piedade"],
    },
    "25": {
        "ida": ["mariana_terminal", "passagem_mariana", "barra", "praca_tiradentes", "rodoviaria"],
        "volta": ["rodoviaria", "praca_tiradentes", "barra", "passagem_mariana", "mariana_terminal"],
    },
    "26": {
        "ida": ["mariana_terminal", "passagem_mariana", "estacao_barra", "campus_ufop", "bauxita", "saramenha"],
        "volta": ["saramenha", "bauxita", "campus_ufop", "estacao_barra", "passagem_mariana", "mariana_terminal"],
    },
}

# Tabela determinística de fallback offline (calculada previamente via OSRM + fatores urbanos/MG-262).
FALLBACK_OFFSETS: dict[str, list[int]] = {
    "01_ida": [0, 3, 7, 17, 26],
    "01_volta": [0, 8, 18, 23, 28],
    "02_ida": [0, 5, 13, 24, 28, 36],
    "02_volta": [0, 6, 11, 20, 29, 34],
    "03_ida": [0, 5, 13, 22, 27, 36],
    "03_volta": [0, 7, 12, 21, 29, 34],
    "04_ida": [0, 5, 13, 22, 27, 35],
    "04_volta": [0, 7, 11, 20, 29, 34],
    "05_ida": [0, 9, 17, 22],
    "06_ida": [0, 9, 15, 21, 32],
    "06_volta": [0, 11, 17, 26, 34],
    "07_ida": [0, 6, 13, 23],
    "07_volta": [0, 11, 17, 26],
    "08_ida": [0, 4, 10, 18, 29, 36, 48],
    "08_volta": [0, 12, 21, 30, 39, 45, 49],
    "09_ida": [0, 3, 11, 16, 22, 29],
    "09_volta": [0, 5, 11, 16, 22, 25],
    "10_ida": [0, 5, 11, 20, 30, 35, 43],
    "10_volta": [0, 8, 13, 22, 31, 37, 42],
    "11_ida": [0, 5, 16, 21, 29, 37, 43],
    "11_volta": [0, 5, 13, 22, 27, 37, 42],
    "12_ida": [0, 7, 11, 21, 29],
    "12_volta": [0, 8, 18, 23, 31],
    "25_ida": [0, 9, 24, 29, 34],
    "25_volta": [0, 3, 8, 22, 30],
    "26_ida": [0, 9, 25, 35, 43, 53],
    "26_volta": [0, 10, 19, 29, 44, 53],
}

# Metadados canônicos das 12 linhas urbanas de Ouro Preto (Rota Real).
ROTA_REAL_LINE_META: dict[str, dict[str, Any]] = {
    "01": {"id": "rr-01-bauxita-rodoviaria", "name": "Bauxita ↔ Rodoviária", "campus": True},
    "02": {"id": "rr-02-cooperouro-morro-sao-sebastiao", "name": "Cooperouro ↔ Morro São Sebastião", "campus": True},
    "03": {"id": "rr-03-cooperouro-piedade", "name": "Cooperouro ↔ Piedade", "campus": True},
    "04": {"id": "rr-04-cooperouro-santa-cruz", "name": "Cooperouro ↔ Santa Cruz", "campus": True},
    "05": {"id": "rr-05-jardim-alvorada-hospital", "name": "Jardim Alvorada ↔ Hospital", "campus": True},
    "06": {"id": "rr-06-morro-santana-sao-cristovao", "name": "Morro Santana ↔ São Cristóvão", "campus": False},
    "07": {"id": "rr-07-morro-sao-sebastiao-sao-cristovao", "name": "Morro São Sebastião ↔ São Cristóvão", "campus": False},
    "08": {"id": "rr-08-pocinho-sao-cristovao", "name": "Pocinho ↔ São Cristóvão", "campus": True},
    "09": {"id": "rr-09-rodoviaria-santa-cruz", "name": "Rodoviária ↔ Santa Cruz", "campus": False},
    "10": {"id": "rr-10-saramenha-sao-cristovao", "name": "Saramenha ↔ São Cristóvão", "campus": True},
    "11": {"id": "rr-11-taquaral-cooperouro", "name": "Taquaral ↔ Cooperouro", "campus": True},
    "12": {"id": "rr-12-vila-aparecida-piedade", "name": "Vila Aparecida ↔ Piedade", "campus": True},
}

TAG_EXPAND_MAP: dict[str, str] = {
    "v. veloso": "Saída do Pocinho via Veloso",
    "s. pocinho": "Saída do Pocinho",
    "ñ passa ufop": "Não passa na UFOP",
    "sem ufop": "Não passa na UFOP",
    "não passa na ufop": "Não passa na UFOP",
    "via praça": "Via Praça Tiradentes",
    "rota estendida": "Rota estendida (Praça, Av. JK e Fundação Gorceix)",
    "direto coop.": "Viagem direta para a Cooperouro",
    "via coop.": "Via Cooperouro",
    "piedade coop.": "Saída da Piedade para a Cooperouro",
    "para coop.": "Destino Cooperouro",
    "via c. p/ piedade": "Via Cooperouro em direção à Piedade",
    "m. santana": "Via Morro Santana",
    "m. s. seb.": "Partida iniciada no Morro São Sebastião",
    "liberdade": "Partida do bairro Liberdade (via UFOP)",
    "l. pocinho": "Atendida pela linha do Pocinho via Saramenha",
    "saramenha": "Via Saramenha de Cima",
    "em trânsito": "Horário previsto em trânsito",
}


class ScheduleDivParser(HTMLParser):
    """Extrai seções diárias, cartões de sentido, horários e notas de `div.transcotta-schedule-*`."""

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.in_schedule = False
        self.schedule_depth = 0
        self.in_section = False
        self.section_depth = 0
        self.in_card = False
        self.card_depth = 0

        self.capture_tag: str | None = None
        self.capture_depth = 0
        self.buf: list[str] = []
        self.tag_classes: list[str] = []

        self.header_title = ""
        self.sections: list[dict[str, Any]] = []
        self.current_section: dict[str, Any] | None = None
        self.current_card: dict[str, Any] | None = None
        self.banners: list[str] = []
        self.all_links: list[str] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        attr_dict = dict(attrs)
        cls = attr_dict.get("class") or ""
        classes = cls.split()

        if tag == "a" and attr_dict.get("href"):
            self.all_links.append(attr_dict["href"] or "")

        if not self.in_schedule:
            if tag == "div" and any(c.startswith("transcotta-schedule") for c in classes):
                self.in_schedule = True
                self.schedule_depth = 1
            return

        if tag == "div":
            self.schedule_depth += 1

        if tag == "section" and any(c.startswith("day-section") for c in classes):
            self.in_section = True
            self.section_depth = 1
            self.current_section = {"title": "", "cards": []}
            self.sections.append(self.current_section)
            return

        if self.in_section and tag == "section":
            self.section_depth += 1

        if self.in_section and tag == "div" and any(c.startswith("route-card") for c in classes):
            self.in_card = True
            self.card_depth = 1
            self.current_card = {"heading": "", "times": [], "notes": []}
            assert self.current_section is not None
            self.current_section["cards"].append(self.current_card)
            return

        if self.in_card and tag == "div":
            self.card_depth += 1

        if self.capture_tag is None:
            if tag == "h1":
                self.capture_tag = "h1"
                self.capture_depth = 1
                self.buf = []
            elif self.in_section and tag == "h2" and not self.in_card:
                self.capture_tag = "h2"
                self.capture_depth = 1
                self.buf = []
            elif self.in_card and tag == "h3":
                self.capture_tag = "h3"
                self.capture_depth = 1
                self.buf = []
            elif self.in_card and tag == "div" and any(c.startswith("time-tag") for c in classes):
                self.capture_tag = "time-tag"
                self.capture_depth = 1
                self.buf = []
                self.tag_classes = classes
            elif self.in_card and tag == "div" and any(
                c.startswith("card-note") or c.startswith("legend-item") for c in classes
            ):
                self.capture_tag = "note"
                self.capture_depth = 1
                self.buf = []
            elif tag == "div" and any(c.startswith("no-service-banner") for c in classes):
                self.capture_tag = "banner"
                self.capture_depth = 1
                self.buf = []
        else:
            if tag == self.capture_tag or (
                self.capture_tag in ("time-tag", "note", "banner") and tag == "div"
            ):
                self.capture_depth += 1
            if tag == "br" and self.capture_tag == "time-tag":
                self.buf.append(" | ")

    def handle_endtag(self, tag: str) -> None:
        if not self.in_schedule:
            return

        if self.capture_tag is not None:
            is_match = (
                (self.capture_tag in ("h1", "h2", "h3") and tag == self.capture_tag)
                or (self.capture_tag in ("time-tag", "note", "banner") and tag == "div")
            )
            if is_match:
                self.capture_depth -= 1
                if self.capture_depth == 0:
                    text = re.sub(r"\s+", " ", "".join(self.buf)).strip()
                    if self.capture_tag == "h1":
                        self.header_title = text
                    elif self.capture_tag == "h2" and self.current_section is not None:
                        self.current_section["title"] = text
                    elif self.capture_tag == "h3" and self.current_card is not None:
                        self.current_card["heading"] = text
                    elif self.capture_tag == "time-tag" and self.current_card is not None:
                        self.current_card["times"].append({"raw": text, "classes": self.tag_classes})
                    elif self.capture_tag == "note" and self.current_card is not None and text:
                        self.current_card["notes"].append(text)
                    elif self.capture_tag == "banner" and text:
                        self.banners.append(text)
                    self.capture_tag = None

        if self.in_card and tag == "div":
            self.card_depth -= 1
            if self.card_depth == 0:
                self.in_card = False
                self.current_card = None

        if self.in_section and tag == "section":
            self.section_depth -= 1
            if self.section_depth == 0:
                self.in_section = False
                self.current_section = None

        if tag == "div":
            self.schedule_depth -= 1
            if self.schedule_depth == 0:
                self.in_schedule = False

    def handle_data(self, data: str) -> None:
        if self.capture_tag is not None:
            self.buf.append(data)


class TranscottaLineParser(HTMLParser):
    """Extrai tarifa, avisos, quadros por dia, sentidos, partidas e legendas da Transcotta."""

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.in_root = False
        self.root_depth = 0
        self.in_quadro = False
        self.quadro_depth = 0
        self.in_sentido = False
        self.sentido_depth = 0
        self.in_partida = False
        self.in_avisos = False
        self.in_legenda = False

        self.capture: str | None = None
        self.capture_depth = 0
        self.buf: list[str] = []

        self.avisos: list[str] = []
        self.tarifa = ""
        self.quadros: list[dict[str, Any]] = []
        self.current_quadro: dict[str, Any] | None = None
        self.current_sentido: dict[str, Any] | None = None
        self.current_partida: dict[str, Any] | None = None

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        attr_dict = dict(attrs)
        cls = attr_dict.get("class") or ""
        classes = cls.split()

        if not self.in_root:
            if tag == "div" and "tc-horarios" in classes:
                self.in_root = True
                self.root_depth = 1
            return

        if tag == "div":
            self.root_depth += 1

        if tag == "p" and "tc-horarios-tarifa" in classes:
            self.capture = "tarifa"
            self.capture_depth = 1
            self.buf = []
            return

        if tag == "ul" and "tc-horarios-avisos" in classes:
            self.in_avisos = True
            return

        if self.in_avisos and tag == "li":
            self.capture = "aviso"
            self.capture_depth = 1
            self.buf = []
            return

        if tag == "section" and "tc-horarios-quadro" in classes:
            self.in_quadro = True
            self.quadro_depth = 1
            self.current_quadro = {
                "id": attr_dict.get("id") or "",
                "name": "",
                "sentidos": [],
            }
            self.quadros.append(self.current_quadro)
            return

        if self.in_quadro and tag == "section":
            self.quadro_depth += 1

        if self.in_quadro and tag == "span" and "tc-horarios-quadro-nome" in classes:
            self.capture = "quadro_nome"
            self.capture_depth = 1
            self.buf = []
            return

        if self.in_quadro and tag == "article" and "tc-horarios-sentido" in classes:
            self.in_sentido = True
            self.sentido_depth = 1
            self.current_sentido = {
                "origin": "",
                "destination": "",
                "departures": [],
                "legend": [],
            }
            assert self.current_quadro is not None
            self.current_quadro["sentidos"].append(self.current_sentido)
            return

        if self.in_sentido and tag == "article":
            self.sentido_depth += 1

        if self.in_sentido:
            if tag == "h3" and "tc-horarios-sentido-titulo" in classes:
                self.capture = "sentido_titulo"
                self.capture_depth = 1
                self.buf = []
            elif tag == "p" and "tc-horarios-sentido-destino" in classes:
                self.capture = "sentido_destino"
                self.capture_depth = 1
                self.buf = []
            elif tag == "li" and "tc-horarios-partida" in classes:
                self.in_partida = True
                self.current_partida = {"time": "", "note": None, "inTransit": False}
                assert self.current_sentido is not None
                self.current_sentido["departures"].append(self.current_partida)
            elif self.in_partida and tag == "span" and "tc-horarios-hora" in classes:
                self.capture = "hora"
                self.capture_depth = 1
                self.buf = []
            elif self.in_partida and tag == "span" and "tc-horarios-variante" in classes:
                self.capture = "variante"
                self.capture_depth = 1
                self.buf = []
            elif tag == "div" and "tc-horarios-legenda" in classes:
                self.in_legenda = True
            elif self.in_legenda and tag == "li" and "tc-horarios-legenda-item" in classes:
                self.capture = "legenda_item"
                self.capture_depth = 1
                self.buf = []
            elif self.capture is not None:
                self.capture_depth += 1
        elif self.capture is not None:
            self.capture_depth += 1

    def handle_endtag(self, tag: str) -> None:
        if not self.in_root:
            return

        if self.capture is not None:
            self.capture_depth -= 1
            if self.capture_depth == 0:
                text = re.sub(r"\s+", " ", "".join(self.buf)).strip()
                if self.capture == "tarifa":
                    self.tarifa = text
                elif self.capture == "aviso" and text:
                    self.avisos.append(text)
                elif self.capture == "quadro_nome" and self.current_quadro is not None:
                    self.current_quadro["name"] = text
                elif self.capture == "sentido_titulo" and self.current_sentido is not None:
                    self.current_sentido["origin"] = re.sub(r"^Partidas de\s+", "", text, flags=re.I).strip()
                elif self.capture == "sentido_destino" and self.current_sentido is not None:
                    cleaned = re.sub(r"^[→\s]*com destino a\s+", "", text, flags=re.I).strip()
                    self.current_sentido["destination"] = cleaned
                elif self.capture == "hora" and self.current_partida is not None:
                    self.current_partida["time"] = text
                elif self.capture == "variante" and self.current_partida is not None and text:
                    self.current_partida["note"] = text
                elif self.capture == "legenda_item" and self.current_sentido is not None and text:
                    self.current_sentido["legend"].append(text)
                self.capture = None

        if self.in_avisos and tag == "ul":
            self.in_avisos = False
        if self.in_legenda and tag == "div":
            self.in_legenda = False
        if self.in_partida and tag == "li":
            self.in_partida = False
            self.current_partida = None

        if self.in_sentido and tag == "article":
            self.sentido_depth -= 1
            if self.sentido_depth == 0:
                self.in_sentido = False
                self.current_sentido = None

        if self.in_quadro and tag == "section":
            self.quadro_depth -= 1
            if self.quadro_depth == 0:
                self.in_quadro = False
                self.current_quadro = None

        if tag == "div":
            self.root_depth -= 1
            if self.root_depth == 0:
                self.in_root = False

    def handle_data(self, data: str) -> None:
        if self.capture is not None:
            self.buf.append(data)


def fetch_text(url: str, timeout: int = HTTP_TIMEOUT_SECONDS) -> str:
    """Baixa conteúdo UTF-8 de uma URL HTTPS com User-Agent explícito."""
    ctx = ssl.create_default_context()
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=timeout, context=ctx) as resp:
        return resp.read().decode("utf-8", errors="replace")


def clean_notice(text: str) -> str:
    """Normaliza avisos e legendas removendo marcadores soltos e garantindo pontuação final."""
    cleaned = text.replace("🚫", "").strip()
    cleaned = re.sub(r"^[•*]\s*", "", cleaned)
    cleaned = re.sub(r"\s+", " ", cleaned).strip()
    if cleaned and cleaned[-1] not in ".!?":
        cleaned += "."
    return cleaned


def compute_osrm_offsets(
    code: str,
    direction_id: str,
    chain: list[str],
    leg_cache: dict[tuple[str, str], float],
    offline: bool = False,
) -> tuple[list[dict[str, Any]], bool]:
    """Calcula `offsetMinutes` via OSRM com multiplicador realista de ônibus e fallback determinístico."""
    fallback_key = f"{code}_{direction_id}"
    fallback_list = FALLBACK_OFFSETS[fallback_key]

    offsets: list[int] | None = None
    used_osrm = False

    if not offline:
        try:
            coord_str = ";".join(
                f"{STOP_DEFINITIONS[s][2]},{STOP_DEFINITIONS[s][1]}" for s in chain
            )
            url = f"{OSRM_BASE_URL}/{coord_str}?overview=false"
            raw = fetch_text(url, timeout=OSRM_TIMEOUT_SECONDS)
            payload = json.loads(raw)
            if payload.get("code") != "Ok" or not payload.get("routes"):
                raise ValueError(f"Resposta OSRM inválida para {fallback_key}: {payload.get('code')}")
            legs = payload["routes"][0]["legs"]
            if len(legs) != len(chain) - 1:
                raise ValueError(f"Quantidade de trechos OSRM inesperada para {fallback_key}: {len(legs)}")
            offsets_calc = [0]
            cum_minutes = 0.0
            for (a, b), leg in zip(zip(chain, chain[1:]), legs):
                dur_sec = float(leg["duration"])
                leg_cache[(a, b)] = dur_sec
                mult = 1.20 if (a in HIGHWAY_NODES or b in HIGHWAY_NODES) else 1.45
                cum_minutes += (dur_sec * mult) / 60.0 + 1.0
                next_offset = max(offsets_calc[-1] + 1, round(cum_minutes))
                offsets_calc.append(next_offset)
            offsets = offsets_calc
            used_osrm = True
            time.sleep(0.15)
        except (urllib.error.URLError, TimeoutError, ValueError, KeyError, json.JSONDecodeError) as exc:
            print(f"[AVISO] OSRM indisponível para {fallback_key} ({exc}); usando fallback offline.", file=sys.stderr)

    if offsets is None:
        offsets = list(fallback_list)

    stops: list[dict[str, Any]] = []
    for idx, (stop_id, offset) in enumerate(zip(chain, offsets)):
        stop_name = STOP_DEFINITIONS[stop_id][0]
        if idx == 0:
            stop_name = f"{stop_name} (Saída)"
        stops.append({
            "id": stop_id,
            "name": stop_name,
            "offsetMinutes": int(offset),
        })
    return stops, used_osrm


def extract_rota_real_urban_links(index_html: str) -> dict[str, str]:
    """Extrai o mapa `{código '01'..'12': url}` dos cartões `data-category='urbana'` da Rota Real."""
    cards = re.findall(r'<a\b[^>]*class="[^"]*rr-line-card[^"]*"[^>]*>.*?</a>', index_html, re.S)
    urls: dict[str, str] = {}
    for card in cards:
        cat_m = re.search(r'data-category="([^"]*)"', card)
        if not cat_m or cat_m.group(1).strip().lower() != "urbana":
            continue
        href_m = re.search(r'href="([^"]*)"', card)
        num_m = re.search(r'rr-line-number[^>]*>(.*?)</span>', card, re.S)
        if not href_m or not num_m:
            continue
        code = re.sub(r"<[^>]+>", "", num_m.group(1)).strip().zfill(2)
        urls[code] = urllib.parse.urljoin(ROTA_REAL_INDEX_URL, href_m.group(1).strip())
    return urls


def classify_rota_real_day_groups(section_title: str) -> list[str]:
    """Mapeia o título de uma seção da Rota Real para os grupos de dia canônicos."""
    t = section_title.lower()
    groups: list[str] = []
    if "segunda" in t:
        groups.append("weekday")
    if "sábado" in t or "sabado" in t:
        groups.append("saturday")
    if "domingo" in t or "feriado" in t:
        groups.append("sunday")
    return groups


def resolve_rota_real_direction(
    code: str,
    card_heading: str,
    card_index: int,
) -> tuple[str, str, str]:
    """Determina `(direction_id, origin, destination)` para um cartão da Rota Real."""
    chains = ROUTE_STOP_CHAINS[code]
    ida_chain = chains["ida"]
    ida_origin = STOP_DEFINITIONS[ida_chain[0]][0]
    ida_dest = STOP_DEFINITIONS[ida_chain[-1]][0]

    h = card_heading.lower()
    if code == "05":
        return "ida", ida_origin, ida_dest
    if code == "01":
        return ("ida", ida_origin, ida_dest) if "rodovi" in h else ("volta", ida_dest, ida_origin)
    if code in ("02", "03", "04"):
        return ("ida", ida_origin, ida_dest) if "cooperouro" in h else ("volta", ida_dest, ida_origin)
    if code in ("06", "07"):
        if "são cristóvão" in h or "sao cristovao" in h or "veloso" in h:
            return "volta", ida_dest, ida_origin
        return "ida", ida_origin, ida_dest
    if code == "08":
        return ("ida", ida_origin, ida_dest) if "pocinho" in h else ("volta", ida_dest, ida_origin)
    if code == "09":
        return ("ida", ida_origin, ida_dest) if "santa cruz" in h else ("volta", ida_dest, ida_origin)
    if code == "10":
        return ("ida", ida_origin, ida_dest) if "saramenha" in h else ("volta", ida_dest, ida_origin)
    if code == "11":
        return ("ida", ida_origin, ida_dest) if "taquaral" in h else ("volta", ida_dest, ida_origin)
    if code == "12":
        return ("ida", ida_origin, ida_dest) if "piedade" in h else ("volta", ida_dest, ida_origin)

    return ("ida", ida_origin, ida_dest) if card_index == 0 else ("volta", ida_dest, ida_origin)


def format_rota_real_departure(
    code: str,
    day_group: str,
    direction_id: str,
    raw_item: dict[str, Any],
) -> dict[str, Any] | None:
    """Converte um `time-tag` da Rota Real em `{time, note, inTransit}`."""
    raw = raw_item["raw"]
    classes = set(raw_item["classes"])
    m = TIME_RE.search(raw)
    if not m:
        return None
    hhmm = m.group(1)

    inline_tag = ""
    if "|" in raw:
        inline_tag = raw.split("|", 1)[1].strip()

    notes: list[str] = []
    in_transit = False

    if "em-transito" in classes or "route-green" in classes or "trânsito" in inline_tag.lower():
        if code == "10" and "route-green" in classes:
            pass
        else:
            in_transit = True

    if "via-tiradentes" in classes:
        notes.append("Via Praça Tiradentes")
    if "via-padre-faria" in classes:
        notes.append("Via Padre Faria")
    if "via-praça" in classes or "via-praca" in classes:
        notes.append("Via Praça Tiradentes")
    if "extensao-noturna" in classes:
        notes.append("Rota estendida (Praça, Av. JK e Fundação Gorceix)")
    if "direto-coop" in classes:
        notes.append("Viagem direta para a Cooperouro")

    if "route-red" in classes:
        if code == "02" and day_group == "weekday":
            notes.append(
                "Reforço até o Morro Santana"
                if direction_id == "ida"
                else "Partida do Morro Santana direto para a Cooperouro"
            )
        elif code == "02" and day_group == "saturday" and direction_id == "ida":
            notes.append("Partida do Pocinho")
        elif code == "07" and day_group == "weekday":
            notes.append("Saída do Morro São Sebastião" if direction_id == "ida" else "Destino Morro São Sebastião")
        elif code == "08" and day_group == "weekday" and direction_id == "ida":
            notes.append("Sentido M. S. Sebastião (não passa na UPA/Veloso)")

    if "route-blue" in classes:
        if code == "07" and day_group == "weekday":
            notes.append("Saída do Morro Santana" if direction_id == "ida" else "Destino Morro Santana")
        elif code == "08" and day_group == "weekday":
            notes.append("Via Saramenha de Cima")

    if "route-green" in classes and code == "10" and day_group == "weekday":
        notes.append("Atendida pela linha do Pocinho via Saramenha")

    if inline_tag:
        tag_key = inline_tag.lower()
        if tag_key == "cooperouro":
            if code == "01":
                notes.append("Ponto final na Cooperouro")
            elif code == "07":
                notes.append("Partida da Cooperouro")
            else:
                notes.append("Via Cooperouro")
        elif tag_key == "s. pocinho" and code == "10":
            notes.append("Saída do Pocinho via Saramenha")
        elif tag_key in TAG_EXPAND_MAP:
            expanded = TAG_EXPAND_MAP[tag_key]
            if expanded not in notes:
                notes.append(expanded)
        else:
            notes.append(inline_tag)

    if in_transit and not notes:
        notes.append("Horário em trânsito (sujeito a atrasos)")

    # Remove duplicatas preservando ordem
    dedup_notes: list[str] = []
    for n in notes:
        if n and n not in dedup_notes:
            dedup_notes.append(n)

    return {
        "time": hhmm,
        "note": " • ".join(dedup_notes) if dedup_notes else None,
        "inTransit": in_transit,
    }


def sort_departures(departures: list[dict[str, Any]]) -> list[dict[str, Any]]:
    """Ordena partidas cronologicamente preservando a ordem relativa para horários idênticos."""
    def key_fn(item: tuple[int, dict[str, Any]]) -> tuple[int, int]:
        idx, dep = item
        hh, mm = dep["time"].split(":")
        return (int(hh) * 60 + int(mm), idx)

    return [dep for _, dep in sorted(enumerate(departures), key=key_fn)]


def build_rota_real_line(
    code: str,
    source_url: str,
    html_by_code: dict[str, str],
    url_by_code: dict[str, str],
    stops_by_dir: dict[str, list[dict[str, Any]]],
) -> dict[str, Any]:
    """Constrói o objeto canônico de uma linha urbana da Rota Real (01 a 12)."""
    meta = ROTA_REAL_LINE_META[code]
    parser = ScheduleDivParser()
    parser.feed(html_by_code[code])

    line_notices: list[str] = []
    day_groups: dict[str, dict[str, Any]] = {
        "weekday": {"available": False, "unavailableNotice": None, "directions": []},
        "saturday": {"available": False, "unavailableNotice": None, "directions": []},
        "sunday": {"available": False, "unavailableNotice": None, "directions": []},
    }

    # Caso especial da Linha 06: atendida pela Linha 07 (horários em azul = Morro Santana).
    if code == "06" and not parser.sections:
        ref_url = url_by_code.get("07", "")
        if "07" not in html_by_code or (ref_url and ref_url not in " ".join(parser.all_links)):
            raise RuntimeError("Estrutura inesperada na linha 06 da Rota Real: link para linha 07 não encontrado.")

        p07 = ScheduleDivParser()
        p07.feed(html_by_code["07"])
        line_notices.append(
            "Atendimento integrado pela linha 07 (Morro São Sebastião ↔ São Cristóvão). "
            "Em dias úteis, os horários listados correspondem às partidas e destinos do Morro Santana."
        )
        for sec in p07.sections:
            target_groups = classify_rota_real_day_groups(sec["title"])
            for dg in target_groups:
                directions: list[dict[str, Any]] = []
                for idx, card in enumerate(sec["cards"]):
                    dir_id, origin, dest = resolve_rota_real_direction("06", card["heading"], idx)
                    deps: list[dict[str, Any]] = []
                    for item in card["times"]:
                        classes = set(item["classes"])
                        if dg == "weekday" and "route-blue" not in classes:
                            continue
                        dep = format_rota_real_departure("06", dg, dir_id, item)
                        if dep is not None:
                            if dg != "weekday":
                                dep["note"] = "Atendimento compartilhado pela linha 07 (Morro São Sebastião)"
                            deps.append(dep)
                    if deps:
                        directions.append({
                            "id": dir_id,
                            "origin": origin,
                            "destination": dest,
                            "label": f"{origin} → {dest}",
                            "stops": deepcopy(stops_by_dir[dir_id]),
                            "departures": sort_departures(deps),
                        })
                if directions:
                    day_groups[dg] = {
                        "available": True,
                        "unavailableNotice": None,
                        "directions": directions,
                    }
        return {
            "id": meta["id"],
            "code": code,
            "name": meta["name"],
            "operatorId": "rota_real",
            "operatorName": "Consórcio Rota Real",
            "category": "urbana_op",
            "sourceUrl": source_url,
            "campusHighlight": meta["campus"],
            "notices": line_notices,
            "dayGroups": day_groups,
        }

    if not parser.sections:
        raise RuntimeError(f"Nenhuma seção de horário encontrada para a linha {code} ({source_url}).")

    for sec in parser.sections:
        target_groups = classify_rota_real_day_groups(sec["title"])
        if not target_groups:
            raise RuntimeError(f"Título de seção não reconhecido na linha {code}: {sec['title']!r}")
        for dg in target_groups:
            directions = []
            for idx, card in enumerate(sec["cards"]):
                dir_id, origin, dest = resolve_rota_real_direction(code, card["heading"], idx)
                deps = []
                for item in card["times"]:
                    dep = format_rota_real_departure(code, dg, dir_id, item)
                    if dep is not None:
                        deps.append(dep)
                for raw_note in card["notes"]:
                    cleaned = clean_notice(raw_note)
                    if cleaned and cleaned not in line_notices:
                        line_notices.append(cleaned)
                if deps:
                    directions.append({
                        "id": dir_id,
                        "origin": origin,
                        "destination": dest,
                        "label": f"{origin} → {dest}",
                        "stops": deepcopy(stops_by_dir[dir_id]),
                        "departures": sort_departures(deps),
                    })
            if not directions:
                raise RuntimeError(f"Seção {dg} da linha {code} sem partidas extraídas.")
            day_groups[dg] = {
                "available": True,
                "unavailableNotice": None,
                "directions": directions,
            }

    for banner in parser.banners:
        cleaned_banner = clean_notice(banner)
        b_low = cleaned_banner.lower()
        if "sábado" in b_low or "sabado" in b_low:
            if not day_groups["saturday"]["directions"]:
                day_groups["saturday"]["unavailableNotice"] = cleaned_banner
        if "domingo" in b_low or "feriado" in b_low:
            if not day_groups["sunday"]["directions"]:
                day_groups["sunday"]["unavailableNotice"] = cleaned_banner

    for dg_name, dg_obj in day_groups.items():
        if not dg_obj["available"] and not dg_obj["unavailableNotice"]:
            dg_obj["unavailableNotice"] = "Não há atendimento informado para este dia."

    return {
        "id": meta["id"],
        "code": code,
        "name": meta["name"],
        "operatorId": "rota_real",
        "operatorName": "Consórcio Rota Real",
        "category": "urbana_op",
        "sourceUrl": source_url,
        "campusHighlight": meta["campus"],
        "notices": line_notices,
        "dayGroups": day_groups,
    }


def build_transcotta_line(
    code: str,
    line_id: str,
    name: str,
    source_url: str,
    campus_highlight: bool,
    html_text: str,
    stops_by_dir: dict[str, list[dict[str, Any]]],
) -> dict[str, Any]:
    """Constrói o objeto canônico para uma linha intermunicipal da Transcotta (25 ou 26)."""
    parser = TranscottaLineParser()
    parser.feed(html_text)
    if not parser.quadros:
        raise RuntimeError(f"Nenhum quadro de horários encontrado para a linha {code} ({source_url}).")

    notices: list[str] = []
    sunday_notice: str | None = None
    for av in parser.avisos:
        cleaned = clean_notice(av)
        low = cleaned.lower()
        if "domingo" in low and ("não há" in low or "nao ha" in low):
            sunday_notice = cleaned
        elif cleaned and cleaned not in notices:
            notices.append(cleaned)

    if parser.tarifa:
        tarifa_m = re.search(r"R\$\s*[\d.,]+", parser.tarifa)
        if tarifa_m:
            t_notice = f"Tarifa oficial informada: {tarifa_m.group(0)}."
            if t_notice not in notices:
                notices.append(t_notice)

    day_groups: dict[str, dict[str, Any]] = {
        "weekday": {"available": False, "unavailableNotice": None, "directions": []},
        "saturday": {"available": False, "unavailableNotice": None, "directions": []},
        "sunday": {"available": False, "unavailableNotice": sunday_notice, "directions": []},
    }

    for quadro in parser.quadros:
        q_name = quadro["name"].lower()
        q_id = quadro["id"].lower()
        if "segunda" in q_name or "segunda" in q_id:
            dg_key = "weekday"
        elif "sábado" in q_name or "sabado" in q_name or "sabado" in q_id:
            dg_key = "saturday"
        elif "domingo" in q_name or "domingo" in q_id:
            dg_key = "sunday"
        else:
            raise RuntimeError(f"Quadro desconhecido na linha {code}: {quadro['name']!r}")

        directions: list[dict[str, Any]] = []
        for idx, sentido in enumerate(quadro["sentidos"]):
            origin = sentido["origin"]
            destination = sentido["destination"]
            dir_id = "ida" if origin.lower().startswith("mariana") else "volta"
            if dir_id not in stops_by_dir:
                dir_id = "ida" if idx == 0 else "volta"
            deps = []
            for d in sentido["departures"]:
                if STRICT_TIME_RE.match(d["time"]):
                    deps.append({
                        "time": d["time"],
                        "note": d["note"],
                        "inTransit": False,
                    })
            if not deps:
                raise RuntimeError(f"Sentido {origin}->{destination} ({dg_key}) da linha {code} sem partidas.")
            directions.append({
                "id": dir_id,
                "origin": origin,
                "destination": destination,
                "label": f"{origin} → {destination}",
                "stops": deepcopy(stops_by_dir[dir_id]),
                "departures": sort_departures(deps),
            })

        day_groups[dg_key] = {
            "available": True,
            "unavailableNotice": None,
            "directions": directions,
        }

    for dg_obj in day_groups.values():
        if not dg_obj["available"] and not dg_obj["unavailableNotice"]:
            dg_obj["unavailableNotice"] = "Não há funcionamento aos domingos e feriados."

    return {
        "id": line_id,
        "code": code,
        "name": name,
        "operatorId": "transcotta",
        "operatorName": "Transcotta",
        "category": "intermunicipal",
        "sourceUrl": source_url,
        "campusHighlight": campus_highlight,
        "notices": notices,
        "dayGroups": day_groups,
    }


def validate_catalog(data: dict[str, Any]) -> list[str]:
    """Valida estritamente o schema do JSON e retorna lista de violações encontradas."""
    errors: list[str] = []

    if data.get("schemaVersion") != 1:
        errors.append(f"schemaVersion inválido: {data.get('schemaVersion')!r}")

    gen_at = data.get("generatedAt")
    if not isinstance(gen_at, str) or not re.match(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$", gen_at):
        errors.append(f"generatedAt inválido (esperado ISO-8601 UTC): {gen_at!r}")

    sources = data.get("sources")
    if not isinstance(sources, list) or len(sources) != 2:
        errors.append("sources deve conter exatamente 2 operadoras.")

    lines = data.get("lines")
    if not isinstance(lines, list) or len(lines) != 14:
        errors.append(f"lines deve conter exatamente 14 linhas (encontrado {len(lines) if isinstance(lines, list) else type(lines).__name__}).")
        return errors

    expected_codes = {f"{i:02d}" for i in range(1, 13)} | {"25", "26"}
    seen_codes: set[str] = set()
    seen_ids: set[str] = set()

    for line in lines:
        code = line.get("code")
        line_id = line.get("id")
        if code in seen_codes:
            errors.append(f"Código duplicado: {code!r}")
        seen_codes.add(str(code))
        if line_id in seen_ids:
            errors.append(f"ID duplicado: {line_id!r}")
        seen_ids.add(str(line_id))

        if line.get("operatorId") not in ("rota_real", "transcotta"):
            errors.append(f"Linha {code}: operatorId inválido {line.get('operatorId')!r}")
        if line.get("category") not in ("urbana_op", "intermunicipal"):
            errors.append(f"Linha {code}: category inválido {line.get('category')!r}")
        if not isinstance(line.get("campusHighlight"), bool):
            errors.append(f"Linha {code}: campusHighlight deve ser boolean")
        if not isinstance(line.get("notices"), list):
            errors.append(f"Linha {code}: notices deve ser lista")

        day_groups = line.get("dayGroups")
        if not isinstance(day_groups, dict) or set(day_groups.keys()) != {"weekday", "saturday", "sunday"}:
            errors.append(f"Linha {code}: dayGroups deve ter exatamente weekday, saturday, sunday")
            continue

        for dg_key in ("weekday", "saturday", "sunday"):
            dg = day_groups[dg_key]
            avail = dg.get("available")
            if not isinstance(avail, bool):
                errors.append(f"Linha {code}.{dg_key}: available deve ser boolean")
                continue
            dirs = dg.get("directions")
            if not isinstance(dirs, list):
                errors.append(f"Linha {code}.{dg_key}: directions deve ser lista")
                continue
            if avail and not dirs:
                errors.append(f"Linha {code}.{dg_key}: available=true mas directions está vazio")
            if not avail and not dg.get("unavailableNotice"):
                errors.append(f"Linha {code}.{dg_key}: available=false sem unavailableNotice")

            for d in dirs:
                stops = d.get("stops")
                if not isinstance(stops, list) or len(stops) < 2:
                    errors.append(f"Linha {code}.{dg_key}.{d.get('id')}: stops insuficientes")
                else:
                    if stops[0].get("offsetMinutes") != 0:
                        errors.append(f"Linha {code}.{dg_key}.{d.get('id')}: primeiro stop não tem offsetMinutes == 0")
                    prev = -1
                    for st in stops:
                        off = st.get("offsetMinutes")
                        if not isinstance(off, int) or off <= prev:
                            errors.append(
                                f"Linha {code}.{dg_key}.{d.get('id')}: offsets não estritamente crescentes ({stops})"
                            )
                            break
                        prev = off

                deps = d.get("departures")
                if not isinstance(deps, list) or not deps:
                    errors.append(f"Linha {code}.{dg_key}.{d.get('id')}: departures vazio")
                else:
                    for dep in deps:
                        t = dep.get("time")
                        if not isinstance(t, str) or not STRICT_TIME_RE.match(t):
                            errors.append(f"Linha {code}.{dg_key}.{d.get('id')}: horário inválido {t!r}")
                        if not isinstance(dep.get("inTransit"), bool):
                            errors.append(f"Linha {code}.{dg_key}.{d.get('id')}: inTransit deve ser boolean")

    if seen_codes != expected_codes:
        errors.append(f"Códigos esperados {sorted(expected_codes)}, encontrados {sorted(seen_codes)}")

    return errors


def build_catalog(offline_osrm: bool = False) -> tuple[dict[str, Any], int, int]:
    """Coleta HTMLs oficiais, calcula offsets OSRM e monta o catálogo JSON completo."""
    rr_index_html = fetch_text(ROTA_REAL_INDEX_URL)
    url_by_code = extract_rota_real_urban_links(rr_index_html)
    missing_codes = [f"{i:02d}" for i in range(1, 13) if f"{i:02d}" not in url_by_code]
    if missing_codes:
        raise RuntimeError(
            f"Falha ao localizar linhas urbanas da Rota Real ({missing_codes}) em {ROTA_REAL_INDEX_URL}."
        )

    html_by_code: dict[str, str] = {}
    for code in sorted(url_by_code):
        html_by_code[code] = fetch_text(url_by_code[code])
        time.sleep(0.15)

    tc25_html = fetch_text(TRANSCOTTA_25_URL)
    time.sleep(0.15)
    tc26_html = fetch_text(TRANSCOTTA_26_URL)

    leg_cache: dict[tuple[str, str], float] = {}
    osrm_dirs = 0
    fallback_dirs = 0

    stops_by_line: dict[str, dict[str, list[dict[str, Any]]]] = {}
    for code, dir_chains in ROUTE_STOP_CHAINS.items():
        stops_by_line[code] = {}
        for dir_id, chain in dir_chains.items():
            stops, used_osrm = compute_osrm_offsets(
                code=code,
                direction_id=dir_id,
                chain=chain,
                leg_cache=leg_cache,
                offline=offline_osrm,
            )
            stops_by_line[code][dir_id] = stops
            if used_osrm:
                osrm_dirs += 1
            else:
                fallback_dirs += 1

    lines: list[dict[str, Any]] = []
    for i in range(1, 13):
        code = f"{i:02d}"
        lines.append(
            build_rota_real_line(
                code=code,
                source_url=url_by_code[code],
                html_by_code=html_by_code,
                url_by_code=url_by_code,
                stops_by_dir=stops_by_line[code],
            )
        )

    lines.append(
        build_transcotta_line(
            code="25",
            line_id="tc-mariana-ouro-preto",
            name="Mariana ↔ Ouro Preto",
            source_url=TRANSCOTTA_25_URL,
            campus_highlight=False,
            html_text=tc25_html,
            stops_by_dir=stops_by_line["25"],
        )
    )
    lines.append(
        build_transcotta_line(
            code="26",
            line_id="tc-mariana-saramenha",
            name="Mariana ↔ Saramenha",
            source_url=TRANSCOTTA_26_URL,
            campus_highlight=True,
            html_text=tc26_html,
            stops_by_dir=stops_by_line["26"],
        )
    )

    catalog = {
        "schemaVersion": 1,
        "generatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "sources": [
            {
                "operatorId": "rota_real",
                "operatorName": "Consórcio Rota Real",
                "url": ROTA_REAL_INDEX_URL,
            },
            {
                "operatorId": "transcotta",
                "operatorName": "Transcotta",
                "url": TRANSCOTTA_INDEX_URL,
            },
        ],
        "lines": lines,
    }
    return catalog, osrm_dirs, fallback_dirs


def print_summary(catalog: dict[str, Any]) -> None:
    """Imprime resumo compacto das 14 linhas geradas."""
    for line in catalog["lines"]:
        parts = []
        for dg_key, label in (("weekday", "Seg-Sex"), ("saturday", "Sab"), ("sunday", "Dom")):
            dg = line["dayGroups"][dg_key]
            if not dg["available"]:
                parts.append(f"{label}:--")
            else:
                counts = "/".join(str(len(d["departures"])) for d in dg["directions"])
                parts.append(f"{label}:{len(dg['directions'])}d({counts})")
        stops_info = "/".join(
            str(len(d["stops"]))
            for d in line["dayGroups"]["weekday"]["directions"]
        )
        campus = "UFOP" if line["campusHighlight"] else "-"
        print(
            f"  [{line['code']}] {line['name']:38s} | {campus:4s} | stops={stops_info:5s} | " + " | ".join(parts)
        )


def run_check() -> int:
    """Valida ambos os arquivos JSON (Android asset e docs mirror) e verifica sincronia exata."""
    for path in (ANDROID_ASSET_PATH, DOCS_DATA_PATH):
        if not path.is_file():
            print(f"[ERRO] Arquivo ausente: {path.relative_to(REPO_ROOT)}", file=sys.stderr)
            return 1

    raw_android = ANDROID_ASSET_PATH.read_text(encoding="utf-8")
    raw_docs = DOCS_DATA_PATH.read_text(encoding="utf-8")
    if raw_android != raw_docs:
        print("[ERRO] Dessincronia entre android-app/app/src/main/assets/ufop_bus_schedules.json e docs/data/ufop_bus_schedules.json.", file=sys.stderr)
        return 1

    try:
        data = json.loads(raw_android)
    except json.JSONDecodeError as exc:
        print(f"[ERRO] JSON inválido: {exc}", file=sys.stderr)
        return 1

    errors = validate_catalog(data)
    if errors:
        for err in errors:
            print(f"[ERRO] {err}", file=sys.stderr)
        return 1

    size_kb = len(raw_android.encode("utf-8")) / 1024.0
    print(f"[OK] Schema válido (14 linhas, {size_kb:.1f} KB), stops monotônicos e JSONs idênticos em sincronia.")
    print_summary(data)
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Coleta e valida horários de ônibus UFOP (Ouro Preto e Mariana).")
    parser.add_argument("--check", action="store_true", help="Valida schema, horários, paradas e sincronia entre os JSONs.")
    parser.add_argument("--dry-run", action="store_true", help="Executa coleta e validação em memória sem gravar arquivos.")
    parser.add_argument("--offline-osrm", action="store_true", help="Usa diretamente a tabela determinística offline para offsets.")
    args = parser.parse_args()

    if args.check:
        return run_check()

    catalog, osrm_dirs, fallback_dirs = build_catalog(offline_osrm=args.offline_osrm)
    errors = validate_catalog(catalog)
    if errors:
        for err in errors:
            print(f"[ERRO] {err}", file=sys.stderr)
        return 1

    rendered = json.dumps(catalog, ensure_ascii=False, indent=2) + "\n"
    size_kb = len(rendered.encode("utf-8")) / 1024.0
    print(
        f"[OK] Catálogo gerado: 14 linhas ({size_kb:.1f} KB) | direções OSRM={osrm_dirs}, fallback={fallback_dirs}"
    )
    print_summary(catalog)

    if args.dry_run:
        print("[DRY-RUN] Nenhum arquivo gravado.")
        return 0

    for path in (ANDROID_ASSET_PATH, DOCS_DATA_PATH):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(rendered, encoding="utf-8")
        print(f"[GRAVADO] {path.relative_to(REPO_ROOT)}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
