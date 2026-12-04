#!/usr/bin/env python3
"""Gerador determinístico do overlay indoor completo da Escola de Minas (EM — OP_MC).

Gera `rust-core/assets/map_data/maps/indoor/EM.geojson` a partir do levantamento
arquitetônico e presencial dos 1º e 2º pavimentos (salas de aula, gabinetes docentes,
secretarias, laboratórios, Empresas Juniores, Salão Principal, Lanchonete/CAs,
BIBEM em 2 pavimentos, estrutura oblonga central de rampa + escada, acessos aos
jardins e torres de canto com banheiros e escadas).
"""

from __future__ import annotations

import json
import math
import re
import unicodedata
from pathlib import Path
from typing import Any

REPO_ROOT = Path(__file__).resolve().parent.parent
OUTPUT_PATH = REPO_ROOT / "rust-core" / "assets" / "map_data" / "maps" / "indoor" / "EM.geojson"

DEPARTMENTS_KNOWN = ("DEAMB", "DEARQ", "DECAT", "DECIV", "DEMEC", "DEMET", "DEPRO", "DEURB")


def _r(val: float) -> float:
    return round(val, 6)


def rect_ring(lon_min: float, lat_min: float, lon_max: float, lat_max: float) -> list[list[float]]:
    x0, y0, x1, y1 = _r(lon_min), _r(lat_min), _r(lon_max), _r(lat_max)
    return [[x0, y0], [x1, y0], [x1, y1], [x0, y1], [x0, y0]]


def stadium_half_ring(
    lon_min: float,
    lat_min: float,
    lon_max: float,
    lat_max: float,
    round_end: str,
) -> list[list[float]]:
    """Polígono oblongo/arredondado na ponta norte ou sul (estrutura central rampa+escada)."""
    cx = (lon_min + lon_max) / 2.0
    rx = (lon_max - lon_min) / 2.0
    ry = min((lat_max - lat_min) * 0.42, rx * 0.72)
    pts: list[list[float]] = []
    if round_end == "south":
        cy = lat_min + ry
        # Arco sul (pi -> 2*pi)
        for deg in (180, 210, 240, 270, 300, 330, 360):
            rad = math.radians(deg)
            pts.append([_r(cx + rx * math.cos(rad)), _r(cy + ry * math.sin(rad))])
        pts.append([_r(lon_max), _r(lat_max)])
        pts.append([_r(lon_min), _r(lat_max)])
    else:
        cy = lat_max - ry
        pts.append([_r(lon_min), _r(lat_min)])
        pts.append([_r(lon_max), _r(lat_min)])
        # Arco norte (0 -> pi)
        for deg in (0, 30, 60, 90, 120, 150, 180):
            rad = math.radians(deg)
            pts.append([_r(cx + rx * math.cos(rad)), _r(cy + ry * math.sin(rad))])
    pts.append(pts[0])
    return pts


def slug_ascii(text: str, max_len: int = 24) -> str:
    norm = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode("ascii")
    norm = re.sub(r"[^A-Za-z0-9]+", "_", norm).strip("_").upper()
    return norm[:max_len].strip("_") or "SALA"


def extract_departments(label: str) -> list[str]:
    upper = label.upper()
    found = [d for d in DEPARTMENTS_KNOWN if re.search(rf"\b{d}\b", upper)]
    if "PROPEC" in upper and "DECIV" not in found:
        found.append("DECIV")
    if "PROPEM" in upper and "DEMEC" not in found:
        found.append("DEMEC")
    return found


def infer_category_and_code(label: str, override_cat: str | None = None, override_code: str | None = None) -> tuple[str, str]:
    upper = label.upper()
    depts = extract_departments(label)
    if override_cat:
        cat = override_cat
    elif any(k in upper for k in ("LAB.", "LAB ", "LABOR", "LIGA (", "RECURSOS HÍDRICOS", "REMIN")):
        cat = "lab"
    elif any(k in upper for k in ("SECRETARIA", "RECEPÇÃO", "DIRETORIA", "COLEGIADO", "NDE", "FEMU")):
        cat = "administrative" if ("COLEGIADO" in upper or "RECEPÇÃO" in upper or "DIRETORIA" in upper) else "faculty_office"
    elif "SALA VAZIA" in upper or "SEM IDENTIFICAÇÃO" in upper:
        cat = "support"
    elif any(k in upper for k in ("PROPEC", "PROPEM", "MESTRADO", "DOUTORADO")):
        cat = "faculty_office"
    else:
        cat = "faculty_office"

    if override_code:
        code = override_code
    elif "REMIN" in upper:
        code = "REMIN"
    elif "FEMU" in upper:
        code = "FEMU"
    elif "LIGA" in upper:
        code = "LiGA"
    elif "PROPEC" in upper:
        code = "PROPEC"
    elif "PROPEM" in upper:
        code = "PROPEM"
    elif "MESTRADO" in upper:
        code = "MEST"
    elif "LCC" in upper:
        code = "LCC"
    elif "SIMULAÇÃO" in upper:
        code = "LAB-SIM"
    elif "REUNIÕES" in upper:
        code = "REUN"
    elif "SEM IDENTIFICAÇÃO" in upper or "SALA VAZIA" in upper:
        code = "SALA"
    elif depts:
        code = depts[0]
    else:
        code = "GAB"
    return cat, code


def build_room_aliases(label: str, extra: list[str] | None = None) -> list[str]:
    aliases: list[str] = []
    # Se há padrão "DEPT - Nome 1 / Nome 2", extrair partes individuais como aliases
    body = re.sub(r"^(?:DEAMB|DEARQ|DECAT|DECIV|DEMEC|DEMET|DEPRO|DEURB)\s*-\s*", "", label).strip()
    if body and body.lower() != label.lower():
        aliases.append(body)
    for part in re.split(r"\s*/\s*", body):
        clean_part = re.sub(r"^(?:DEAMB|DEARQ|DECAT|DECIV|DEMEC|DEMET|DEPRO|DEURB)\s*-\s*", "", part).strip()
        if clean_part and clean_part.lower() not in {a.lower() for a in aliases} and clean_part.lower() != label.lower():
            aliases.append(clean_part)
    if extra:
        for item in extra:
            if item.lower() not in {a.lower() for a in aliases}:
                aliases.append(item)
    return aliases


def make_room(
    room_id: str,
    name: str,
    code: str,
    category: str,
    floor: int,
    ring: list[list[float]],
    *,
    is_mock: bool = False,
    min_zoom: float = 1.8,
    departments: list[str] | None = None,
    aliases: list[str] | None = None,
    notes: str | None = None,
) -> dict[str, Any]:
    props: dict[str, Any] = {
        "id": room_id,
        "layer": "room",
        "parent_id": "EM",
        "building_id": "EM",
        "code": code,
        "name": name,
        "category": category,
        "floor": floor,
        "min_zoom": min_zoom,
        "is_mock": is_mock,
    }
    if departments:
        props["departments"] = departments
    if aliases:
        props["aliases"] = aliases
    if notes:
        props["notes"] = notes
    return {
        "type": "Feature",
        "id": room_id,
        "properties": props,
        "geometry": {"type": "Polygon", "coordinates": [ring]},
    }


def make_poi(
    poi_id: str,
    name: str,
    floor: int,
    lon: float,
    lat: float,
    *,
    poi_type: str | None = None,
    category: str | None = None,
    is_mock: bool = False,
    min_zoom: float = 1.6,
    aliases: list[str] | None = None,
    notes: str | None = None,
) -> dict[str, Any]:
    props: dict[str, Any] = {
        "id": poi_id,
        "layer": "poi",
        "parent_id": "EM",
        "building_id": "EM",
        "name": name,
        "floor": floor,
        "min_zoom": min_zoom,
        "is_mock": is_mock,
    }
    if poi_type:
        props["poi_type"] = poi_type
    if category:
        props["category"] = category
    if aliases:
        props["aliases"] = aliases
    if notes:
        props["notes"] = notes
    return {
        "type": "Feature",
        "id": poi_id,
        "properties": props,
        "geometry": {"type": "Point", "coordinates": [_r(lon), _r(lat)]},
    }


def partition_horizontal_strip(
    items: list[dict[str, Any]],
    *,
    prefix: str,
    floor: int,
    lon_start: float,
    lon_end: float,
    lat_min: float,
    lat_max: float,
    direction: str = "W_TO_E",
    gap: float = 0.000002,
    min_zoom: float = 2.2,
) -> list[dict[str, Any]]:
    """Particiona uma faixa horizontal em N salas proporcionais sem sobreposição."""
    n = len(items)
    total_span = lon_end - lon_start
    step = total_span / n
    features: list[dict[str, Any]] = []
    for idx, spec in enumerate(items):
        if direction == "W_TO_E":
            x0 = lon_start + idx * step + gap / 2.0
            x1 = lon_start + (idx + 1) * step - gap / 2.0
        else:
            x1 = lon_end - idx * step - gap / 2.0
            x0 = lon_end - (idx + 1) * step + gap / 2.0
        label = spec["name"]
        cat, code = infer_category_and_code(label, spec.get("category"), spec.get("code"))
        room_id = spec.get("id") or f"{prefix}_{idx + 1:02d}"
        depts = spec.get("departments") or extract_departments(label)
        aliases = build_room_aliases(label, spec.get("aliases"))
        features.append(
            make_room(
                room_id=room_id,
                name=label,
                code=code,
                category=cat,
                floor=floor,
                ring=rect_ring(x0, lat_min, x1, lat_max),
                is_mock=False,
                min_zoom=spec.get("min_zoom", min_zoom),
                departments=depts or None,
                aliases=aliases or None,
                notes=spec.get("notes"),
            )
        )
    return features


def partition_vertical_strip(
    items: list[dict[str, Any]],
    *,
    floor: int,
    lon_min: float,
    lon_max: float,
    lat_start: float,
    lat_end: float,
    gap: float = 0.000004,
) -> list[dict[str, Any]]:
    """Particiona uma faixa vertical (Sul -> Norte) com pesos opcionais."""
    total_weight = sum(float(it.get("weight", 1.0)) for it in items)
    total_span = lat_end - lat_start
    cur = lat_start
    features: list[dict[str, Any]] = []
    for spec in items:
        w = float(spec.get("weight", 1.0))
        seg = total_span * (w / total_weight)
        y0 = cur + gap / 2.0
        y1 = cur + seg - gap / 2.0
        cur += seg
        label = spec["name"]
        cat, code = infer_category_and_code(label, spec.get("category"), spec.get("code"))
        depts = spec.get("departments") or extract_departments(label)
        aliases = build_room_aliases(label, spec.get("aliases"))
        features.append(
            make_room(
                room_id=spec["id"],
                name=label,
                code=code,
                category=cat,
                floor=floor,
                ring=rect_ring(lon_min, y0, lon_max, y1),
                is_mock=False,
                min_zoom=spec.get("min_zoom", 1.8),
                departments=depts or None,
                aliases=aliases or None,
                notes=spec.get("notes"),
            )
        )
    return features


def build_west_classrooms() -> list[dict[str, Any]]:
    """Preserva exatamente as 28 salas de aula oeste (EM_01..EM_28) e o DA."""
    south_slots = [
        (-43.508962, -43.508866),  # 01 / 08
        (-43.509019, -43.508962),  # 02 / 09
        (-43.509125, -43.509019),  # 03 / 10
        (-43.509225, -43.509149),  # 04 / 11
        (-43.509302, -43.509225),  # 05 / 12
        (-43.509378, -43.509302),  # 06 / 13
        (-43.509435, -43.509378),  # 07 / 14
    ]
    north_slots = [
        (-43.508952, -43.508857),  # 15 / 22
        (-43.509047, -43.508952),  # 16 / 23
        (-43.509124, -43.509047),  # 17 / 24
        (-43.509225, -43.509149),  # 18 / 25
        (-43.509302, -43.509225),  # 19 / 26
        (-43.509378, -43.509302),  # 20 / 27
        (-43.509435, -43.509378),  # 21 / 28
    ]
    feats: list[dict[str, Any]] = []
    # 1º Pavimento (floor = 0, is_mock = True — compatibilidade com partial_floorplan)
    for idx, (x0, x1) in enumerate(south_slots, start=1):
        code = f"{idx:02d}"
        feats.append(
            make_room(
                f"EM_{code}",
                f"Sala {code} — Escola de Minas",
                code,
                "classroom",
                0,
                rect_ring(x0, -20.398496, x1, -20.398421),
                is_mock=True,
                min_zoom=1.8,
                aliases=[f"sala {code}", f"em {code}", f"em-{code}"],
            )
        )
    for idx, (x0, x1) in enumerate(north_slots, start=15):
        code = f"{idx:02d}"
        feats.append(
            make_room(
                f"EM_{code}",
                f"Sala {code} — Escola de Minas",
                code,
                "classroom",
                0,
                rect_ring(x0, -20.398000, x1, -20.397928),
                is_mock=True,
                min_zoom=1.8,
                aliases=[f"sala {code}", f"em {code}", f"em-{code}"],
            )
        )
    # 2º Pavimento (floor = 1, is_mock = False)
    for idx, (x0, x1) in enumerate(south_slots, start=8):
        code = f"{idx:02d}"
        feats.append(
            make_room(
                f"EM_{code}",
                f"Sala {code} — Escola de Minas",
                code,
                "classroom",
                1,
                rect_ring(x0, -20.398496, x1, -20.398421),
                is_mock=False,
                min_zoom=1.8,
                aliases=[f"sala {code}", f"em {code}", f"em-{code}"],
            )
        )
    for idx, (x0, x1) in enumerate(north_slots, start=22):
        code = f"{idx:02d}"
        feats.append(
            make_room(
                f"EM_{code}",
                f"Sala {code} — Escola de Minas",
                code,
                "classroom",
                1,
                rect_ring(x0, -20.398000, x1, -20.397928),
                is_mock=False,
                min_zoom=1.8,
                aliases=[f"sala {code}", f"em {code}", f"em-{code}"],
            )
        )
    # Diretório Acadêmico (DA) — 2º Pav
    feats.append(
        make_room(
            "EM_DA",
            "Diretório Acadêmico (DA)",
            "DA",
            "support",
            1,
            rect_ring(-43.508866, -20.398496, -43.508837, -20.398443),
            is_mock=False,
            min_zoom=1.8,
            aliases=["DAEM", "Diretório Acadêmico EM"],
        )
    )
    return feats


def build_corners_and_central_vertical() -> list[dict[str, Any]]:
    """Torres de canto (Banheiros + Escadas) e estrutura oblonga central (Rampa + Escada) nos 2 pavimentos."""
    feats: list[dict[str, Any]] = []

    corner_specs = [
        # (suffix, label_pt, stairs_bbox, wc_pt)
        ("NO", "Noroeste", (-43.509536, -20.398012, -43.509446, -20.397972), (-43.509490, -20.397950)),
        ("SO", "Sudoeste", (-43.509534, -20.398456, -43.509446, -20.398420), (-43.509490, -20.398476)),
        ("NE", "Nordeste", (-43.508188, -20.398002, -43.508102, -20.397966), (-43.508145, -20.397944)),
        ("SE", "Sudeste", (-43.508184, -20.398444, -43.508102, -20.398400), (-43.508143, -20.398470)),
    ]

    for floor in (0, 1):
        pav_label = "1º Pav" if floor == 0 else "2º Pav"
        for suffix, label_pt, (x0, y0, x1, y1), (wx, wy) in corner_specs:
            feats.append(
                make_room(
                    f"EM_ESCADA_{suffix}_{floor}",
                    f"Escada {label_pt} — {pav_label}",
                    "ESC",
                    "steps",
                    floor,
                    rect_ring(x0, y0, x1, y1),
                    is_mock=False,
                    min_zoom=2.0,
                    aliases=[f"escada {label_pt.lower()}", "escada em", "escadas"],
                )
            )
            feats.append(
                make_poi(
                    f"POI_EM_{floor}_WC_{suffix}",
                    f"Banheiros {pav_label} ({label_pt})",
                    floor,
                    wx,
                    wy,
                    poi_type="toilet",
                    is_mock=False,
                    min_zoom=1.6,
                    aliases=[f"banheiro {label_pt.lower()}", f"wc {suffix.lower()}"],
                )
            )

        # Estrutura oblonga central (entre Lanchonete/Corredor Central e BIBEM)
        # Metade Sul: Escada Central | Metade Norte: Rampa Acessível Central
        feats.append(
            make_room(
                f"EM_ESCADA_CENTRAL_{floor}",
                f"Escada Central (Acesso BIBEM) — {pav_label}",
                "ESC",
                "steps",
                floor,
                stadium_half_ring(-43.508826, -20.398322, -43.508734, -20.398212, "south"),
                is_mock=False,
                min_zoom=1.8,
                aliases=["escada central", "escada biblioteca", "escada bibem", "escada em"],
                notes="Escada principal da estrutura central entre a Lanchonete/Corredor Central e a BIBEM.",
            )
        )
        feats.append(
            make_room(
                f"EM_RAMPA_CENTRAL_{floor}",
                f"Rampa Acessível Central — {pav_label}",
                "RAMPA",
                "steps",
                floor,
                stadium_half_ring(-43.508826, -20.398208, -43.508734, -20.398098, "north"),
                is_mock=False,
                min_zoom=1.8,
                aliases=["rampa", "acessibilidade", "rampa biblioteca", "rampa bibem", "rampa central"],
                notes="Rampa acessível ligando o 1º e o 2º pavimento junto à biblioteca BIBEM.",
            )
        )

    return feats


def build_floor0_west_center_east() -> list[dict[str, Any]]:
    """Ala Oeste, BIBEM (1º pav), Lanchonete/CAs, Salão Principal e POIs do 1º Pavimento."""
    feats: list[dict[str, Any]] = []

    # Ala Oeste (lon ∈ [-43.509536, -43.509422])
    feats.append(
        make_room(
            "EM_EMPRESAS_JR",
            "Empresas Juniores (Projet Consultoria, Metal Jr, Civil Jr)",
            "EJ",
            "support",
            0,
            rect_ring(-43.509536, -20.398408, -43.509422, -20.398234),
            is_mock=False,
            min_zoom=1.8,
            aliases=[
                "Empresa Jr",
                "Empresas Juniores",
                "Projet",
                "Projet Consultoria",
                "Metal Jr",
                "Civil Jr",
            ],
            notes="Metade sul da Ala Oeste (à direita entrando pela Portaria de Trás / Estacionamento).",
        )
    )
    feats.append(
        make_room(
            "EM_ALA_OESTE_N",
            "Salas da Ala Oeste Norte — EM",
            "ALA-O",
            "support",
            0,
            rect_ring(-43.509536, -20.398202, -43.509422, -20.398026),
            is_mock=False,
            min_zoom=1.9,
            aliases=["ala oeste norte", "ala oeste em"],
        )
    )

    # BIBEM — 1º Pavimento / Entrada (mesma projeção da BIBEM 2º piso)
    feats.append(
        make_room(
            "EM_BIBEM_T",
            "Biblioteca da Escola de Minas — BIBEM (1º Pav / Entrada)",
            "BIBEM",
            "library",
            0,
            rect_ring(-43.509119, -20.398397, -43.508841, -20.398025),
            is_mock=False,
            min_zoom=1.8,
            aliases=["BIBEM", "Biblioteca EM", "Biblioteca Escola de Minas", "Entrada BIBEM"],
            notes="Entrada principal da BIBEM no 1º pavimento. A biblioteca possui 2 andares com acesso interno ao 2º piso.",
        )
    )
    feats.append(
        make_poi(
            "POI_EM_0_BIBEM",
            "Biblioteca da Escola de Minas — BIBEM (Entrada 1º Pav)",
            0,
            -43.508981,
            -20.398212,
            poi_type="library",
            is_mock=False,
            min_zoom=1.6,
            aliases=["BIBEM", "Biblioteca EM", "Entrada BIBEM"],
            notes="Entrada principal da biblioteca no térreo (2 pavimentos).",
        )
    )

    # Corredor Central (1º Pav): Lanchonete/Cantina + Salas dos CAs
    feats.append(
        make_room(
            "EM_LANCHONETE",
            "Lanchonete / Cantina da EM",
            "CANTINA",
            "dining",
            0,
            rect_ring(-43.508717, -20.398262, -43.508608, -20.398140),
            is_mock=False,
            min_zoom=1.8,
            aliases=["lanchonete", "cantina", "lanchonete em", "cantina em", "cafe em"],
            notes="Bloco central do 1º pavimento, na chegada da passarela coberta do pátio leste.",
        )
    )
    feats.append(
        make_poi(
            "POI_EM_0_LANCHONETE",
            "Lanchonete / Cantina da EM",
            0,
            -43.508662,
            -20.398201,
            poi_type="dining",
            is_mock=False,
            min_zoom=1.6,
            aliases=["lanchonete em", "cantina em"],
        )
    )
    feats.append(
        make_room(
            "EM_CAS",
            "Salas dos Centros Acadêmicos (CAs) — EM",
            "CAs",
            "support",
            0,
            rect_ring(-43.508717, -20.398401, -43.508608, -20.398272),
            is_mock=False,
            min_zoom=1.8,
            aliases=["CA", "CAs", "Centro Acadêmico", "Centros Acadêmicos", "CAs EM"],
            notes="Salas dos Centros Acadêmicos no bloco central do 1º pavimento.",
        )
    )

    # Salão Principal / Ala Leste (1º Pav — 4 salas, Pág. 13 do PDF)
    east_hall_rooms = [
        {
            "id": "EM_LESTE_0_THAYSA",
            "name": "DEPRO - Thaysa Viana Almeida de Lieberenz",
            "departments": ["DEPRO"],
            "code": "DEPRO",
            "category": "faculty_office",
            "min_zoom": 2.0,
        },
        {
            "id": "EM_LESTE_0_LABOR",
            "name": "LABOR",
            "code": "LABOR",
            "category": "lab",
            "min_zoom": 1.9,
            "aliases": ["Laboratorio LABOR", "LABOR EM"],
        },
        {
            "id": "EM_LESTE_0_SEC_COLEGIADOS",
            "name": "Secretaria dos Colegiados",
            "code": "SEC-COL",
            "category": "administrative",
            "min_zoom": 1.9,
            "aliases": ["Colegiados EM", "Secretaria Colegiados"],
        },
        {
            "id": "EM_LESTE_0_LAB_INSTRUMENTACAO",
            "name": "Lab. de Instrumentação",
            "code": "LAB-INST",
            "category": "lab",
            "min_zoom": 1.9,
            "aliases": ["Laboratorio de Instrumentacao", "Instrumentacao EM"],
        },
    ]
    feats.extend(
        partition_vertical_strip(
            east_hall_rooms,
            floor=0,
            lon_min=-43.508188,
            lon_max=-43.508102,
            lat_start=-20.398386,
            lat_end=-20.398014,
        )
    )

    # Entradas e Acessos ao Jardim Oeste (1º Pav)
    feats.append(
        make_poi(
            "POI_EM_0_ENTRADA",
            "Entrada Principal — Escola de Minas",
            0,
            -43.508102,
            -20.398201,
            poi_type="entrance",
            is_mock=False,
            min_zoom=1.6,
            aliases=["Entrada Leste EM", "Salão Principal EM", "Portaria Principal EM"],
        )
    )
    feats.append(
        make_poi(
            "POI_EM_0_ENTRADA_OESTE",
            "Portaria de Trás / Entrada Oeste (Estacionamento EM)",
            0,
            -43.509546,
            -20.398218,
            poi_type="entrance",
            is_mock=False,
            min_zoom=1.6,
            aliases=["Entrada Oeste EM", "Portaria de Trás EM", "Entrada Estacionamento EM"],
        )
    )
    feats.append(
        make_poi(
            "POI_EM_0_ACESSO_JARDIM_N",
            "Acesso Norte ao Jardim / Área de Descanso — EM",
            0,
            -43.509132,
            -20.398020,
            poi_type="entrance",
            is_mock=False,
            min_zoom=2.0,
            aliases=["Acesso Jardim Oeste", "Porta Jardim EM"],
        )
    )
    feats.append(
        make_poi(
            "POI_EM_0_ACESSO_JARDIM_S",
            "Acesso Sul ao Jardim / Área de Descanso — EM",
            0,
            -43.509132,
            -20.398395,
            poi_type="entrance",
            is_mock=False,
            min_zoom=2.0,
            aliases=["Acesso Jardim Oeste", "Porta Jardim EM"],
        )
    )
    feats.append(
        make_poi(
            "POI_EM_0_JARDIM_OESTE",
            "Jardim / Área de Descanso — EM",
            0,
            -43.509265,
            -20.398208,
            category="park",
            is_mock=False,
            min_zoom=1.8,
            aliases=["Jardim Oeste EM", "Area de Descanso EM", "Chamine EM", "Mesas de Pedra EM"],
            notes="Área verde com mesas e bancos de pedra ao redor da chaminé de tijolos, acessível pelos corredores norte e sul do 1º pavimento.",
        )
    )

    return feats


def build_floor0_east_wings() -> list[dict[str, Any]]:
    """Ala Sudeste (31 salas) e Ala Nordeste (38 salas) do 1º Pavimento."""
    feats: list[dict[str, Any]] = []

    # --- Ala Sudeste (floor = 0, Oeste -> Leste) ---
    se0_south = [
        {"name": "FEMU", "category": "administrative", "code": "FEMU"},
        {"name": "DEARQ - Flora Lopes Passos"},
        {"name": "DEARQ - Nathalia Francisco"},
        {"name": "DEARQ - Monique Sanches Marques"},
        {"name": "DECAT - Karla Boaventura / DEMEC - Luiz Joaquim Cardoso"},
        {"name": "DEMET - Cláudio Batista Vieira / Eloísio Queiroz Pena"},
        {"name": "DEMET - Paulo Santos Assis / Paulo von Krüger"},
        {"name": "DEMET - Artur Camposo Pereira"},
        {"name": "DEMET - Gilberto Henrique Tavares"},
        {"name": "DEMEC - Paulo Henrique Vieira Magalhães"},
        {"name": "DECAT - Paulo Marcos de Barros Monteiro"},
        {"name": "DEARQ - Maurício Leonard de Souza"},
        {"name": "DEARQ - Renata Oliveira e Gomes"},
        {"name": "DEARQ - Clécio Magalhães do Vale"},
        {"name": "DECAT - Alan Kardek / José Alberto Naves Cocota"},
        {"name": "REMIN — Inovações na Área de Processamento Metalúrgico", "category": "lab", "code": "REMIN"},
    ]
    se0_north = [
        {"name": "Sala sem identificação", "category": "support", "code": "SALA"},
        {"name": "DEARQ - Alice Viana de Araújo"},
        {"name": "DEARQ - Edézio Alves de Souza / Almir A. Malta Ferreira"},
        {"name": "DEARQ - Patrícia Junqueira Schettino"},
        {"name": "DEARQ - Ana Paula Silva de Assis"},
        {"name": "DEARQ - Iara Pezzuti / Gabriel da Cruz"},
        {"name": "DEARQ - Fernanda Alves de Brito Bueno"},
        {"name": "DEARQ - Karine Gonçalves Carneiro"},
        {"name": "DEARQ - Giselle O. Mascarenhas"},
        {"name": "DEARQ - Tito Flávio Rodrigues de Aguiar / Cláudia Maria Arcipreste"},
        {"name": "DEPRO - Davi Neves Pavanelli"},
        {"name": "DECAT - Bruno Nazário Coelho"},
        {"name": "DEARQ - Sandra Maria Nogueira"},
        {"name": "DEARQ - Guilherme Ferreira de Arruda"},
        {"name": "DEMET - Carlos Antônio da Silva / Itavahn Alves da Silva / Versiane Albis Leão"},
    ]
    feats.extend(
        partition_horizontal_strip(
            se0_south,
            prefix="EM_SE0_S",
            floor=0,
            lon_start=-43.508606,
            lon_end=-43.508196,
            lat_min=-20.398494,
            lat_max=-20.398448,
            direction="W_TO_E",
        )
    )
    feats.extend(
        partition_horizontal_strip(
            se0_north,
            prefix="EM_SE0_N",
            floor=0,
            lon_start=-43.508606,
            lon_end=-43.508196,
            lat_min=-20.398432,
            lat_max=-20.398390,
            direction="W_TO_E",
        )
    )

    # --- Ala Nordeste (floor = 0, Leste -> Oeste) ---
    ne0_south = [
        {"name": "DECIV - Antônio Fernando Gorgulho Bruzzi / Servidor de Programas e Rack"},
        {"name": "DEMEC - Sávio Sade Tayer"},
        {"name": "DECAT - Luciana Gomes Castanheira"},
        {"name": "Washington Luís Vieira da Silva"},
        {"name": "DEMEC - Zirlene Alves da Silva Santos"},
        {"name": "DECAT - Regiane de Souza e Silva Ramalho"},
        {"name": "DEMEC - Diogo Antônio de Sousa"},
        {"name": "DEMEC - Ana Maura Araújo Rocha"},
        {"name": "DECAT - Danny Augusto Vieira Tonidandel"},
        {"name": "DEPRO - Irce F. G. Guimarães"},
        {"name": "DEPRO - André Luís Silva"},
        {"name": "DEPRO - Cristiano Luís T. de F. e Silva"},
        {"name": "DEPRO - Máximo"},
        {"name": "DEPRO - Maurinice D. Rodrigues"},
        {"name": "DEPRO - Helton Gomes"},
        {"name": "DEPRO - Jorge L. Brescia Murta"},
        {"name": "DEPRO - Clarisse da Silva Vieira / Jane Dantas"},
        {"name": "DEPRO - Francisca D. F. Viana"},
        {"name": "DEPRO - Mateus P. Lavorato"},
        {"name": "DEPRO - Claver Vilela"},
        {"name": "DEPRO - Magno Silvério Campos"},
    ]
    ne0_north = [
        {"name": "Recursos Hídricos (LCC)", "category": "lab", "code": "LCC", "departments": ["DECIV"]},
        {"name": "DEMEC - Elisângela Martins Leal"},
        {"name": "DECAT - Adrielle de Carvalho Santana"},
        {"name": "DEMEC - Gustavo Paulinelli Guimarães"},
        {"name": "DEMEC - Luís Antônio Bortolaia"},
        {"name": "DEMEC - Jonathas Haniel"},
        {"name": "DECAT - João Carlos Vilela de Castro"},
        {"name": "DEMEC - Ronilson Rocha"},
        {"name": "DEMEC - Margarida Márcia Fernandes Lima"},
        {"name": "DECIV - PROPEC (Doutorado)"},
        {"name": "DECIV - Sala do Mestrado"},
        {"name": "DECIV - PROPEC"},
        {"name": "DEPRO - Isabela Carvalho de Morais"},
        {"name": "DEPRO - Rainier R. Simões"},
        {"name": "DEPRO - Gustavo Nikolaus Pinto de Mourão"},
        {"name": "DEPRO - Aluísio C. Gomes Jr."},
        {"name": "DEPRO - Elisângela F. Oliveira"},
    ]
    feats.extend(
        partition_horizontal_strip(
            ne0_south,
            prefix="EM_NE0_S",
            floor=0,
            lon_start=-43.508606,
            lon_end=-43.508196,
            lat_min=-20.398018,
            lat_max=-20.397980,
            direction="E_TO_W",
        )
    )
    feats.extend(
        partition_horizontal_strip(
            ne0_north,
            prefix="EM_NE0_N",
            floor=0,
            lon_start=-43.508606,
            lon_end=-43.508196,
            lat_min=-20.397966,
            lat_max=-20.397922,
            direction="E_TO_W",
        )
    )
    return feats


def build_floor1_west_center_east() -> list[dict[str, Any]]:
    """Labs DEARQ, BIBEM (2º piso), Diretoria e Corredor Central (2º Pav)."""
    feats: list[dict[str, Any]] = []

    # Labs DEARQ na Ala Oeste (preservados)
    feats.extend(
        [
            make_room(
                "EM_LAB_DEARQ_1",
                "Lab. Computação Gráfica (DEARQ)",
                "LAB-CG1",
                "lab",
                1,
                rect_ring(-43.509520, -20.398131, -43.509440, -20.398040),
                departments=["DEARQ"],
                aliases=["Computação Gráfica 1", "Lab CG1", "DEARQ Lab 1"],
            ),
            make_room(
                "EM_LAB_DEARQ_2",
                "Lab. Computação Gráfica (DEARQ)",
                "LAB-CG2",
                "lab",
                1,
                rect_ring(-43.509520, -20.398220, -43.509440, -20.398131),
                departments=["DEARQ"],
                aliases=["Computação Gráfica 2", "Lab CG2", "DEARQ Lab 2"],
            ),
            make_room(
                "EM_LAB_DEARQ_3",
                "Lab. Computação Gráfica (DEARQ)",
                "LAB-CG3",
                "lab",
                1,
                rect_ring(-43.509520, -20.398291, -43.509440, -20.398220),
                departments=["DEARQ"],
                aliases=["Computação Gráfica 3", "Lab CG3", "DEARQ Lab 3"],
            ),
            make_room(
                "EM_LAB_MAQUETES",
                "Lab. de Maquetes (DEARQ)",
                "LAB-MAQ",
                "lab",
                1,
                rect_ring(-43.509520, -20.398380, -43.509440, -20.398291),
                departments=["DEARQ"],
                aliases=["Maquetes", "Laboratorio de Maquetes"],
            ),
        ]
    )

    # BIBEM — 2º Piso (preservando ID e coordenadas para testes existentes)
    feats.append(
        make_room(
            "EM_BIBEM",
            "Biblioteca da Escola de Minas (BIBEM — 2º Piso)",
            "BIBEM",
            "library",
            1,
            rect_ring(-43.509119, -20.398397, -43.508841, -20.398025),
            aliases=["BIBEM", "Biblioteca EM", "Biblioteca Escola de Minas"],
            notes="2º piso da BIBEM. Entrada principal no 1º pavimento.",
        )
    )
    feats.append(
        make_poi(
            "POI_EM_1_BIBEM",
            "Biblioteca da Escola de Minas (BIBEM)",
            1,
            -43.508981,
            -20.398212,
            poi_type="library",
            aliases=["BIBEM", "Biblioteca EM"],
        )
    )

    # Diretoria EM — Ala Leste (2º Pav, preservada)
    feats.append(
        make_room(
            "EM_DIRETORIA",
            "Diretoria / Recepção / Congregação EM",
            "DIR-EM",
            "administrative",
            1,
            rect_ring(-43.508181, -20.398243, -43.508098, -20.398025),
            aliases=["Diretoria EM", "Congregação EM", "Recepção EM"],
        )
    )

    # Corredor Central (2º Pav) — Lado Oeste (Sul -> Norte, 8 espaços, Págs. 7–8 do PDF)
    center1_west = [
        {
            "id": "EM_DEAMB",
            "name": "DEAMB — Secretaria e Chefia",
            "code": "DEAMB",
            "category": "faculty_office",
            "departments": ["DEAMB"],
            "weight": 1.15,
            "aliases": ["Secretaria DEAMB", "Departamento de Engenharia Ambiental"],
        },
        {
            "id": "EM_DEURB",
            "name": "DEURB — Secretaria e Chefia",
            "code": "DEURB",
            "category": "faculty_office",
            "departments": ["DEURB"],
            "weight": 1.15,
            "aliases": ["Secretaria DEURB", "Departamento de Engenharia Urbana"],
        },
        {
            "id": "EM_WC_CS_2PAV",
            "name": "Banheiros Centro-Sul (2º Pav)",
            "code": "WC",
            "category": "toilet",
            "weight": 0.75,
            "min_zoom": 2.0,
            "aliases": ["Banheiro Centro Sul"],
        },
        {
            "id": "EM_RECEPCAO_POS",
            "name": "Recepção dos Programas de Pós-Graduação",
            "code": "POS",
            "category": "administrative",
            "weight": 1.0,
            "aliases": ["Pós-Graduação EM", "Recepção Pós-Graduação"],
        },
        {
            "id": "EM_ACESSO_BIBEM",
            "name": "Passarela / Acesso à Rampa e Escada para a BIBEM",
            "code": "ACESSO",
            "category": "steps",
            "weight": 0.9,
            "aliases": ["Passarela Amarela", "Acesso BIBEM", "Acesso Rampa EM"],
        },
        {
            "id": "EM_COZINHA_2PAV",
            "name": "Cozinha / Copa (2º Pav)",
            "code": "COPA",
            "category": "support",
            "weight": 0.85,
            "aliases": ["Copa EM", "Cozinha EM"],
        },
        {
            "id": "EM_WC_CN_2PAV",
            "name": "Banheiros Centro-Norte (2º Pav)",
            "code": "WC",
            "category": "toilet",
            "weight": 0.75,
            "min_zoom": 2.0,
            "aliases": ["Banheiro Centro Norte"],
        },
        {
            "id": "EM_DECIV_POS",
            "name": "DECIV — Pós-Graduação",
            "code": "DECIV-POS",
            "category": "faculty_office",
            "departments": ["DECIV"],
            "weight": 1.45,
            "aliases": ["Pós-Graduação DECIV", "PROPEC Secretaria"],
        },
    ]
    feats.extend(
        partition_vertical_strip(
            center1_west,
            floor=1,
            lon_min=-43.508717,
            lon_max=-43.508671,
            lat_start=-20.398401,
            lat_end=-20.398021,
        )
    )

    # Corredor Central (2º Pav) — Lado Leste (Sul -> Norte, 4 espaços)
    center1_east = [
        {
            "id": "EM_DECAT",
            "name": "DECAT — Secretaria e Chefia",
            "code": "DECAT",
            "category": "faculty_office",
            "departments": ["DECAT"],
            "weight": 1.0,
            "aliases": ["Secretaria DECAT", "Departamento de Engenharia de Controle e Automação"],
        },
        {
            "id": "EM_DEARQ",
            "name": "DEARQ — Departamento de Arquitetura",
            "code": "DEARQ",
            "category": "faculty_office",
            "departments": ["DEARQ"],
            "weight": 1.0,
            "aliases": ["Secretaria DEARQ", "Departamento de Arquitetura e Urbanismo"],
        },
        {
            "id": "EM_DEMET",
            "name": "DEMET — Secretaria e Chefia",
            "code": "DEMET",
            "category": "faculty_office",
            "departments": ["DEMET"],
            "weight": 1.0,
            "aliases": ["Secretaria DEMET", "Departamento de Engenharia Metalúrgica e de Materiais"],
        },
        {
            "id": "EM_DECIV",
            "name": "DECIV — Secretaria e Chefia",
            "code": "DECIV",
            "category": "faculty_office",
            "departments": ["DECIV"],
            "weight": 1.0,
            "aliases": ["Secretaria DECIV", "Departamento de Engenharia Civil"],
        },
    ]
    feats.extend(
        partition_vertical_strip(
            center1_east,
            floor=1,
            lon_min=-43.508652,
            lon_max=-43.508608,
            lat_start=-20.398401,
            lat_end=-20.398021,
        )
    )

    # POIs do corredor central (2º Pav)
    feats.extend(
        [
            make_poi(
                "POI_EM_1_DECAT",
                "Secretaria DECAT (2º Pav)",
                1,
                -43.508631,
                -20.398355,
                poi_type="faculty_office",
                aliases=["DECAT"],
            ),
            make_poi(
                "POI_EM_1_WC_CS",
                "Banheiros / Copa 2º Pav (Centro Sul)",
                1,
                -43.508694,
                -20.398276,
                poi_type="toilet",
                aliases=["Banheiros Centro Sul 2º Pav"],
            ),
            make_poi(
                "POI_EM_1_WC_CN",
                "Banheiros / Copa 2º Pav (Centro Norte)",
                1,
                -43.508694,
                -20.398108,
                poi_type="toilet",
                aliases=["Banheiros Centro Norte 2º Pav"],
            ),
        ]
    )

    return feats


def build_floor1_east_wings() -> list[dict[str, Any]]:
    """Ala Sudeste (33 salas) e Ala Nordeste (25 salas) do 2º Pavimento."""
    feats: list[dict[str, Any]] = []

    # --- Ala Sudeste (floor = 1, Leste -> Oeste) ---
    se1_south = [
        {"name": "DEMET - Lab. de Simulação Computacional", "category": "lab", "code": "LAB-SIM"},
        {"name": "DEMET - Geraldo Lúcio de Faria"},
        {"name": "DEMET - Danton Heleno Gameiro"},
        {"name": "DEMET - Leonardo B. Godefroid / Luiz Cláudio Cândido"},
        {"name": "DEMET - Paula Cibely Alves Flausino"},
        {"name": "DEAMB - Lívia Cristina Pinto Dias"},
        {"name": "DEMEC - Igor Cézar Pereira"},
        {"name": "DECAT - Bruno Randazzo Baroni"},
        {"name": "DECIV - Ernani Araújo"},
        {"name": "DECIV - Marcela Paula Grobério"},
        {"name": "DEARQ - Mateus Oliveira Xavier"},
        {"name": "DECAT - Agnaldo José da Rocha Reis"},
        {"name": "DEARQ - Jansen Faria"},
        {"name": "PROPEM — Pós-Graduação em Engenharia Mecânica", "code": "PROPEM", "departments": ["DEMEC"]},
        {
            "id": "EM_DEMEC",
            "name": "DEMEC — Secretaria e Chefia",
            "code": "DEMEC",
            "category": "faculty_office",
            "departments": ["DEMEC"],
            "min_zoom": 1.8,
            "aliases": ["Secretaria DEMEC", "Departamento de Engenharia Mecânica"],
        },
    ]
    se1_north = [
        {"name": "DEAMB - Guilherme José Cunha Gomes"},
        {"name": "DEAMB - LiGA (Lab. Interdisciplinar de Gestão Ambiental)", "category": "lab", "code": "LiGA"},
        {"name": "DEAMB - Alberto de Freitas Castro Fonseca"},
        {"name": "DEAMB - Hubert Mathias Peter Roeser"},
        {"name": "DEAMB - Lia de Mendonça Porto"},
        {"name": "DECIV - Francisco Célio"},
        {"name": "DEMET - Maria Aparecida Pinto"},
        {"name": "DEMET - Nayara Aparecida Neres da Silva"},
        {"name": "DEMET - Saturnino José de Souza / Victor de Alvarenga Oliveira"},
        {"name": "DEMET - Rodrigo Porcaro"},
        {"name": "DEMEC - Cláudio Márcio Santana"},
        {"name": "DEMEC - Edson Alves Figueira Júnior"},
        {"name": "DEMEC - Cleiton A. Martins / Thiago G. Viana"},
        {"name": "DEARQ - Clarisse Martins Villela / Isadora Nascentes"},
        {"name": "DEARQ - Rodrigo da Cunha Nogueira"},
        {"name": "DEARQ - Alexandre Mesquita Silva Bomfim"},
        {"name": "Sala de Reuniões de Colegiado e NDEs", "category": "administrative", "code": "REUN"},
        {"name": "Sala vazia (sem identificação)", "category": "support", "code": "SALA"},
    ]
    feats.extend(
        partition_horizontal_strip(
            se1_south,
            prefix="EM_SE1_S",
            floor=1,
            lon_start=-43.508606,
            lon_end=-43.508196,
            lat_min=-20.398494,
            lat_max=-20.398448,
            direction="E_TO_W",
        )
    )
    feats.extend(
        partition_horizontal_strip(
            se1_north,
            prefix="EM_SE1_N",
            floor=1,
            lon_start=-43.508606,
            lon_end=-43.508196,
            lat_min=-20.398432,
            lat_max=-20.398390,
            direction="E_TO_W",
        )
    )

    # --- Ala Nordeste (floor = 1, Oeste -> Leste) ---
    ne1_north = [
        {"name": "DEPRO - José Artur dos Santos Ferreira"},
        {"name": "DEPRO - Antônio Francisco Neto"},
        {"name": "DEPRO - Tays Torres Ribeiro da Chagas"},
        {"name": "DEPRO - Yã Grossi Andrade"},
        {"name": "DEPRO - Vanessa Parreiras de Oliveira"},
        {"name": "DEPRO - Karine Araújo Ferreira"},
        {"name": "DECIV - Adilson do Lago Leite"},
        {"name": "DECIV - Aline Santana Figueiredo / Walliston dos Santos Fernandes"},
        {"name": "DECIV - Arlene Maria Cunha Sarmanho / Vinícius Nicchio Alves"},
        {"name": "DECIV - Carlos Eduardo / Ricardo Silveira"},
        {"name": "DECIV - Kátia Inácio da Silva"},
        {"name": "DECIV - Francisco de Assis"},
        {"name": "DECIV - Paulo Anderson Santana Rocha"},
        {"name": "DECIV - Amilton Rodrigues da Silva"},
        {"name": "DECIV - Felipe de Campos Loch"},
        {"name": "DECIV - Maria Luíza Teófilo Gandini / Múcio André dos Santos Alves Mendes"},
    ]
    ne1_south = [
        {
            "id": "EM_DEPRO",
            "name": "DEPRO — Secretaria e Chefia",
            "code": "DEPRO",
            "category": "faculty_office",
            "departments": ["DEPRO"],
            "min_zoom": 1.8,
            "aliases": ["Secretaria DEPRO", "Departamento de Engenharia de Produção"],
        },
        {"name": "DECIV - Ana Letícia Pilz de Castro / Aníbal da Fonseca Santiago"},
        {"name": "DECIV - Andréa Regina Dias da Silva / Jaime Florencio Martins"},
        {"name": "DECIV - Júlia Castro Mendes / Daniela Antunes Lessa"},
        {"name": "DECIV - Fernando Antônio Borges Campos / Geraldo Donizetti de Paula"},
        {"name": "DEPRO - Bruna de Fátima Pedrosa Guedes Flausino"},
        {"name": "DECIV - Rovadavia Aline de Jesus Ribas / Marcílio Sousa da Rocha Freitas"},
        {"name": "DEAMB - Marina de Medeiros Machado / Rafaela Canuto Silva"},
        {"name": "DECIV - Guilherme Jorge Brigolini Silva / Ricardo André Fiorotti Peixoto"},
    ]
    feats.extend(
        partition_horizontal_strip(
            ne1_north,
            prefix="EM_NE1_N",
            floor=1,
            lon_start=-43.508606,
            lon_end=-43.508196,
            lat_min=-20.397966,
            lat_max=-20.397922,
            direction="W_TO_E",
        )
    )
    feats.extend(
        partition_horizontal_strip(
            ne1_south,
            prefix="EM_NE1_S",
            floor=1,
            lon_start=-43.508606,
            lon_end=-43.508196,
            lat_min=-20.398018,
            lat_max=-20.397980,
            direction="W_TO_E",
        )
    )

    return feats


def generate_em_overlay() -> dict[str, Any]:
    features: list[dict[str, Any]] = []
    features.extend(build_west_classrooms())
    features.extend(build_corners_and_central_vertical())
    features.extend(build_floor0_west_center_east())
    features.extend(build_floor0_east_wings())
    features.extend(build_floor1_west_center_east())
    features.extend(build_floor1_east_wings())

    # Verificação de unicidade de IDs
    seen: set[str] = set()
    for feat in features:
        fid = feat["properties"]["id"]
        if fid in seen:
            raise ValueError(f"ID duplicado gerado no overlay da EM: {fid}")
        seen.add(fid)

    return {
        "type": "FeatureCollection",
        "metadata": {
            "schema_version": "2.0.0",
            "campus_id": "OP_MC",
            "building_id": "EM",
            "replaces_mock_floors": [0, 1],
            "floor_status": {
                "0": "partial_floorplan",
                "1": "floorplan_2pav",
            },
            "notes": (
                "Levantamento completo da Escola de Minas (1º e 2º pavimentos): "
                "gabinetes docentes, secretarias, laboratórios, Empresas Juniores, "
                "Lanchonete/CAs, BIBEM em 2 pavimentos, rampa/escada central e torres de canto. "
                "Salas EM_01..EM_07 e EM_15..EM_21 preservadas com is_mock=true para compatibilidade."
            ),
        },
        "features": features,
    }


def main() -> None:
    doc = generate_em_overlay()
    OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_PATH.write_text(
        json.dumps(doc, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    rooms = [f for f in doc["features"] if f["properties"]["layer"] == "room"]
    pois = [f for f in doc["features"] if f["properties"]["layer"] == "poi"]
    print(f"Gerado {OUTPUT_PATH.relative_to(REPO_ROOT)}: {len(doc['features'])} feições ({len(rooms)} salas, {len(pois)} POIs).")


if __name__ == "__main__":
    main()
