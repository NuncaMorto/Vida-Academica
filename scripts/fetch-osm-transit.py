#!/usr/bin/env python3
"""Fetch and import OpenStreetMap bus stops and bus routes into UFOP base campus GeoJSONs.

Uses Python 3 standard library only. Queries Overpass API mirrors around each campus
bounding box (+ buffer in meters), deduplicates nearby stops (< 18 m), clips bus route
ways to the buffered bounding box, and updates the base GeoJSONs idempotently.
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass, field
import json
import math
from pathlib import Path
import sys
import time
from typing import Any
import urllib.error
import urllib.parse
import urllib.request

REPO_ROOT = Path(__file__).resolve().parent.parent
MAPS_DIR = REPO_ROOT / "rust-core" / "assets" / "map_data" / "maps"

CAMPUS_FILES: dict[str, str] = {
    "OP_MC": "morro_do_cruzeiro.geojson",
    "JM_ICEA": "icea_joao_monlevade.geojson",
    "MA_ICHS": "ichs_mariana.geojson",
    "MA_ICSA": "icsa_mariana.geojson",
}

OVERPASS_MIRRORS: tuple[str, ...] = (
    "https://maps.vk.com/osm/tools/overpass/api/interpreter",
    "https://overpass-api.de/api/interpreter",
    "https://lz4.overpass-api.de/api/interpreter",
    "https://z.overpass-api.de/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
)

USER_AGENT = "VidaAcademicaUFOP/1.0 (+https://github.com/NuncaMorto/Vida-Academica)"
HTTP_TIMEOUT_SECONDS = 25
OVERPASS_QUERY_TIMEOUT_SECONDS = 20
DEDUP_RADIUS_METERS = 18.0
METERS_PER_DEG_LAT = 110_540.0
METERS_PER_DEG_LON_EQUATOR = 111_320.0
OSM_TRANSIT_SOURCE = "osm_transit"

SKIP_ROUTE_ROLES = frozenset(
    {
        "platform",
        "platform_entry_only",
        "platform_exit_only",
        "stop",
        "stop_entry_only",
        "stop_exit_only",
    }
)

RAIL_PLATFORMS = frozenset(
    {
        "platform",
        "station",
        "halt",
        "tram_stop",
        "subway_entrance",
    }
)


@dataclass
class StopCandidate:
    osm_type: str
    osm_id: int
    lat: float
    lon: float
    tags: dict[str, str] = field(default_factory=dict)


def iter_geometry_coords(geometry: dict[str, Any]):
    gtype = geometry.get("type")
    coords = geometry.get("coordinates")
    if not isinstance(coords, list):
        return
    if gtype == "Point":
        if len(coords) >= 2:
            yield coords[0], coords[1]
    elif gtype in ("LineString", "MultiPoint"):
        for pt in coords:
            if isinstance(pt, list) and len(pt) >= 2:
                yield pt[0], pt[1]
    elif gtype in ("Polygon", "MultiLineString"):
        for ring in coords:
            if isinstance(ring, list):
                for pt in ring:
                    if isinstance(pt, list) and len(pt) >= 2:
                        yield pt[0], pt[1]
    elif gtype == "MultiPolygon":
        for poly in coords:
            if isinstance(poly, list):
                for ring in poly:
                    if isinstance(ring, list):
                        for pt in ring:
                            if isinstance(pt, list) and len(pt) >= 2:
                                yield pt[0], pt[1]


def compute_campus_bbox(features: list[dict[str, Any]]) -> tuple[float, float, float, float]:
    base_features = [
        ft
        for ft in features
        if (ft.get("properties") or {}).get("source") != OSM_TRANSIT_SOURCE
    ]
    source_features = base_features if base_features else features
    lons: list[float] = []
    lats: list[float] = []
    for ft in source_features:
        geom = ft.get("geometry")
        if isinstance(geom, dict):
            for lon, lat in iter_geometry_coords(geom):
                lons.append(float(lon))
                lats.append(float(lat))
    if not lons or not lats:
        raise ValueError("Campus GeoJSON has no valid coordinates to compute bounding box.")
    return min(lats), min(lons), max(lats), max(lons)


def expand_bbox(
    bbox: tuple[float, float, float, float],
    buffer_m: float,
) -> tuple[float, float, float, float]:
    min_lat, min_lon, max_lat, max_lon = bbox
    center_lat = (min_lat + max_lat) * 0.5
    dlat = buffer_m / METERS_PER_DEG_LAT
    cos_lat = max(math.cos(math.radians(center_lat)), 1e-6)
    dlon = buffer_m / (METERS_PER_DEG_LON_EQUATOR * cos_lat)
    return (
        min_lat - dlat,
        min_lon - dlon,
        max_lat + dlat,
        max_lon + dlon,
    )


def haversine_m(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    earth_radius_m = 6_371_000.0
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    dphi = math.radians(lat2 - lat1)
    dlambda = math.radians(lon2 - lon1)
    sin_half_phi = math.sin(dphi * 0.5)
    sin_half_lambda = math.sin(dlambda * 0.5)
    a = sin_half_phi * sin_half_phi + math.cos(phi1) * math.cos(phi2) * sin_half_lambda * sin_half_lambda
    return 2.0 * earth_radius_m * math.atan2(math.sqrt(a), math.sqrt(max(0.0, 1.0 - a)))


def build_overpass_query(bbox: tuple[float, float, float, float]) -> str:
    s, w, n, e = bbox
    return (
        f"[out:json][timeout:{OVERPASS_QUERY_TIMEOUT_SECONDS}];"
        "("
        f'nwr["highway"="bus_stop"]({s:.6f},{w:.6f},{n:.6f},{e:.6f});'
        f'nwr["public_transport"~"^(platform|stop_position)$"]({s:.6f},{w:.6f},{n:.6f},{e:.6f});'
        ")->.stops;"
        ".stops out center;"
        f'relation["type"="route"]["route"="bus"]({s:.6f},{w:.6f},{n:.6f},{e:.6f})->.routes;'
        ".routes out geom;"
    )


def validate_overpass_payload(raw_bytes: bytes, source_label: str) -> dict[str, Any]:
    text = raw_bytes.decode("utf-8", errors="replace").strip()
    if not text or not text.startswith("{"):
        preview = text[:160].replace("\n", " ")
        raise ValueError(f"{source_label}: non-JSON payload ({preview!r})")
    payload = json.loads(text)
    if not isinstance(payload, dict):
        raise ValueError(f"{source_label}: JSON root is not an object")
    elements = payload.get("elements")
    if not isinstance(elements, list):
        raise ValueError(f"{source_label}: missing 'elements' list")
    remark = payload.get("remark")
    if isinstance(remark, str) and remark.strip():
        raise ValueError(f"{source_label}: Overpass remark error: {remark.strip()}")
    return payload


def fetch_overpass_json(
    query: str,
    mirrors: tuple[str, ...] = OVERPASS_MIRRORS,
    rounds: int = 3,
    timeout_s: int = HTTP_TIMEOUT_SECONDS,
) -> dict[str, Any]:
    encoded = urllib.parse.urlencode({"data": query}).encode("utf-8")
    errors: list[str] = []

    for round_idx in range(rounds):
        for mirror_idx, endpoint in enumerate(mirrors):
            attempt_num = round_idx * len(mirrors) + mirror_idx
            if attempt_num > 0:
                delay = min(5.0, 0.8 * (1.5 ** min(attempt_num - 1, 5)))
                time.sleep(delay)
            req = urllib.request.Request(
                endpoint,
                data=encoded,
                headers={
                    "User-Agent": USER_AGENT,
                    "Accept": "application/json",
                    "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8",
                },
                method="POST",
            )
            try:
                with urllib.request.urlopen(req, timeout=timeout_s) as resp:
                    status = getattr(resp, "status", None) or resp.getcode()
                    if status != 200:
                        errors.append(f"{endpoint}: HTTP {status}")
                        continue
                    body = resp.read()
                return validate_overpass_payload(body, endpoint)
            except urllib.error.HTTPError as exc:
                errors.append(f"{endpoint}: HTTP {exc.code} {exc.reason}")
            except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, ValueError, OSError) as exc:
                errors.append(f"{endpoint}: {type(exc).__name__}: {exc}")

    raise RuntimeError("All Overpass mirrors failed:\n  - " + "\n  - ".join(errors))


def normalize_tags(raw_tags: Any) -> dict[str, str]:
    if not isinstance(raw_tags, dict):
        return {}
    clean: dict[str, str] = {}
    for k, v in raw_tags.items():
        if isinstance(k, str) and isinstance(v, str):
            val = " ".join(v.strip().split())
            if val:
                clean[k.strip()] = val
    return clean


def resolve_element_center(
    el: dict[str, Any],
    nodes_by_id: dict[int, tuple[float, float]],
) -> tuple[float, float] | None:
    if "lat" in el and "lon" in el:
        return float(el["lat"]), float(el["lon"])
    center = el.get("center")
    if isinstance(center, dict) and "lat" in center and "lon" in center:
        return float(center["lat"]), float(center["lon"])
    geom = el.get("geometry")
    if isinstance(geom, list) and geom:
        pts = [(float(p["lat"]), float(p["lon"])) for p in geom if isinstance(p, dict) and "lat" in p and "lon" in p]
        if pts:
            return sum(p[0] for p in pts) / len(pts), sum(p[1] for p in pts) / len(pts)
    node_ids = el.get("nodes")
    if isinstance(node_ids, list) and node_ids:
        pts = [nodes_by_id[int(nid)] for nid in node_ids if int(nid) in nodes_by_id]
        if pts:
            return sum(p[0] for p in pts) / len(pts), sum(p[1] for p in pts) / len(pts)
    bounds = el.get("bounds")
    if isinstance(bounds, dict) and all(k in bounds for k in ("minlat", "maxlat", "minlon", "maxlon")):
        return (
            (float(bounds["minlat"]) + float(bounds["maxlat"])) * 0.5,
            (float(bounds["minlon"]) + float(bounds["maxlon"])) * 0.5,
        )
    return None


def is_bus_stop_element(tags: dict[str, str]) -> bool:
    highway = tags.get("highway", "")
    pt = tags.get("public_transport", "")
    if highway == "bus_stop":
        return True
    if pt not in ("platform", "stop_position"):
        return False
    if tags.get("bus") == "yes":
        return True
    is_rail = (
        tags.get("railway") in RAIL_PLATFORMS
        or tags.get("train") == "yes"
        or tags.get("tram") == "yes"
        or tags.get("subway") == "yes"
    )
    return not is_rail


def stop_richness_score(stop: StopCandidate) -> tuple[int, int, str, int]:
    tags = stop.tags
    score = 0
    name = tags.get("name", "").lower()
    if name and name not in ("ponto de ônibus", "ponto de onibus", "bus stop"):
        score += 100
    if tags.get("highway") == "bus_stop":
        score += 20
    if tags.get("public_transport") == "platform":
        score += 15
    for key in ("ref", "route_ref", "operator", "network", "shelter", "bench", "covered", "addr:street", "street"):
        if key in tags:
            score += 10
    if stop.osm_type == "node":
        score += 5
    # Descending score, then deterministic ascending type/id
    return (-score, 0 if stop.osm_type == "node" else 1, stop.osm_type, stop.osm_id)


def merge_stop_tags(primary: dict[str, str], secondary: dict[str, str]) -> None:
    merge_keys = (
        "name",
        "ref",
        "route_ref",
        "operator",
        "network",
        "shelter",
        "bench",
        "covered",
        "addr:street",
        "street",
        "alt_name",
        "old_name",
    )
    for key in merge_keys:
        if key not in primary and key in secondary:
            primary[key] = secondary[key]


def extract_and_dedup_stops(
    elements: list[dict[str, Any]],
    bbox: tuple[float, float, float, float],
    nodes_by_id: dict[int, tuple[float, float]],
) -> list[StopCandidate]:
    s, w, n, e = bbox
    candidates_by_key: dict[tuple[str, int], StopCandidate] = {}

    for el in elements:
        osm_type = el.get("type")
        osm_id = el.get("id")
        if osm_type not in ("node", "way", "relation") or not isinstance(osm_id, int):
            continue
        tags = normalize_tags(el.get("tags"))
        if not is_bus_stop_element(tags):
            continue
        center = resolve_element_center(el, nodes_by_id)
        if center is None:
            continue
        lat, lon = center
        if not (s <= lat <= n and w <= lon <= e):
            continue
        key = (osm_type, osm_id)
        candidates_by_key[key] = StopCandidate(
            osm_type=osm_type,
            osm_id=osm_id,
            lat=lat,
            lon=lon,
            tags=dict(tags),
        )

    ordered = sorted(candidates_by_key.values(), key=stop_richness_score)
    kept: list[StopCandidate] = []
    for cand in ordered:
        merged = False
        for rep in kept:
            if haversine_m(cand.lat, cand.lon, rep.lat, rep.lon) < DEDUP_RADIUS_METERS:
                merge_stop_tags(rep.tags, cand.tags)
                merged = True
                break
        if not merged:
            kept.append(cand)
    return kept


def build_unique_aliases(items: list[str]) -> list[str]:
    seen: set[str] = set()
    aliases: list[str] = []
    for raw in items:
        clean = " ".join(raw.strip().split())
        if not clean:
            continue
        lower = clean.lower()
        if lower not in seen:
            seen.add(lower)
            aliases.append(lower)
    return aliases


def format_stop_feature(
    stop: StopCandidate,
    campus_id: str,
    used_ids: set[str],
) -> dict[str, Any]:
    tags = stop.tags
    base_id = f"OSM_BUS_STOP_{campus_id}_{stop.osm_id}"
    feat_id = base_id
    if feat_id in used_ids:
        feat_id = f"OSM_BUS_STOP_{campus_id}_{stop.osm_type[0].upper()}{stop.osm_id}"
    used_ids.add(feat_id)

    raw_name = tags.get("name", "").strip()
    ref = tags.get("ref", "").strip()
    route_ref = tags.get("route_ref", "").strip()
    operator = tags.get("operator", "").strip()
    shelter = tags.get("shelter", "").strip().lower()
    street = tags.get("addr:street") or tags.get("street") or ""

    if raw_name:
        if raw_name.lower() in ("ponto de ônibus", "ponto de onibus", "bus stop"):
            display_name = "Ponto de Ônibus"
        else:
            display_name = raw_name
    elif street and ref:
        display_name = f"Ponto de Ônibus — {street} ({ref})"
    elif street:
        display_name = f"Ponto de Ônibus — {street}"
    elif ref:
        display_name = f"Ponto de Ônibus {ref}"
    else:
        display_name = "Ponto de Ônibus"

    alias_candidates: list[str] = [
        "ponto de onibus",
        "parada de onibus",
        raw_name,
        tags.get("alt_name", ""),
        tags.get("old_name", ""),
        ref,
        street,
    ]
    if route_ref:
        for line_code in route_ref.replace(",", ";").split(";"):
            code = line_code.strip()
            if code:
                alias_candidates.append(code)
                alias_candidates.append(f"linha {code}")

    notes_parts: list[str] = []
    if ref:
        notes_parts.append(f"Código: {ref}")
    if route_ref:
        notes_parts.append(f"Linhas: {route_ref}")
    if operator:
        notes_parts.append(f"Operadora: {operator}")
    if shelter == "yes":
        notes_parts.append("Com abrigo")
    elif shelter == "no":
        notes_parts.append("Sem abrigo")

    props: dict[str, Any] = {
        "id": feat_id,
        "layer": "poi",
        "poi_type": "bus_stop",
        "category": "bus_stop",
        "name": display_name,
        "floor": None,
        "min_zoom": 0.6,
        "is_mock": False,
        "source": OSM_TRANSIT_SOURCE,
        "osm_id": f"{stop.osm_type}/{stop.osm_id}",
    }
    aliases = build_unique_aliases(alias_candidates)
    if aliases:
        props["aliases"] = aliases
    if notes_parts:
        props["notes"] = " · ".join(notes_parts)

    return {
        "type": "Feature",
        "id": feat_id,
        "properties": props,
        "geometry": {
            "type": "Point",
            "coordinates": [round(stop.lon, 6), round(stop.lat, 6)],
        },
    }


def clip_segment_liang_barsky(
    x0: float,
    y0: float,
    x1: float,
    y1: float,
    xmin: float,
    ymin: float,
    xmax: float,
    ymax: float,
) -> tuple[tuple[float, float], tuple[float, float]] | None:
    dx = x1 - x0
    dy = y1 - y0
    t0 = 0.0
    t1 = 1.0

    for p, q in (
        (-dx, x0 - xmin),
        (dx, xmax - x0),
        (-dy, y0 - ymin),
        (dy, ymax - y0),
    ):
        if p == 0.0:
            if q < 0.0:
                return None
        else:
            r = q / p
            if p < 0.0:
                if r > t1:
                    return None
                if r > t0:
                    t0 = r
            else:
                if r < t0:
                    return None
                if r < t1:
                    t1 = r

    return (x0 + t0 * dx, y0 + t0 * dy), (x0 + t1 * dx, y0 + t1 * dy)


def points_close(a: tuple[float, float], b: tuple[float, float], tol: float = 1e-7) -> bool:
    return abs(a[0] - b[0]) <= tol and abs(a[1] - b[1]) <= tol


def clip_polyline_to_bbox(
    coords: list[tuple[float, float]],
    bbox: tuple[float, float, float, float],
) -> list[list[tuple[float, float]]]:
    s, w, n, e = bbox
    clipped_lines: list[list[tuple[float, float]]] = []
    current: list[tuple[float, float]] = []

    for idx in range(len(coords) - 1):
        x0, y0 = coords[idx]
        x1, y1 = coords[idx + 1]
        seg = clip_segment_liang_barsky(x0, y0, x1, y1, w, s, e, n)
        if seg is None:
            if len(current) >= 2:
                clipped_lines.append(current)
            current = []
            continue

        c0, c1 = seg
        if points_close(c0, c1, tol=1e-9):
            continue

        if not current:
            current = [c0, c1]
        elif points_close(current[-1], c0, tol=1e-8):
            current.append(c1)
        else:
            if len(current) >= 2:
                clipped_lines.append(current)
            current = [c0, c1]

    if len(current) >= 2:
        clipped_lines.append(current)
    return clipped_lines


def stitch_polylines(lines: list[list[tuple[float, float]]]) -> list[list[tuple[float, float]]]:
    if not lines:
        return []
    merged: list[list[tuple[float, float]]] = [list(lines[0])]
    for line in lines[1:]:
        if len(line) < 2:
            continue
        prev = merged[-1]
        if points_close(prev[-1], line[0]):
            prev.extend(line[1:])
        elif points_close(prev[-1], line[-1]):
            prev.extend(reversed(line[:-1]))
        elif points_close(prev[0], line[-1]):
            merged[-1] = list(line) + prev[1:]
        else:
            merged.append(list(line))

    cleaned: list[list[tuple[float, float]]] = []
    for line in merged:
        rounded: list[tuple[float, float]] = []
        for lon, lat in line:
            pt = (round(lon, 6), round(lat, 6))
            if not rounded or rounded[-1] != pt:
                rounded.append(pt)
        if len(rounded) >= 2:
            cleaned.append(rounded)
    return cleaned


def resolve_way_member_coords(
    member: dict[str, Any],
    ways_by_id: dict[int, dict[str, Any]],
    nodes_by_id: dict[int, tuple[float, float]],
) -> list[tuple[float, float]]:
    geom = member.get("geometry")
    if isinstance(geom, list) and geom:
        return [
            (float(p["lon"]), float(p["lat"]))
            for p in geom
            if isinstance(p, dict) and "lat" in p and "lon" in p
        ]

    ref = member.get("ref")
    if not isinstance(ref, int):
        return []
    way_el = ways_by_id.get(ref)
    if not way_el:
        return []

    way_geom = way_el.get("geometry")
    if isinstance(way_geom, list) and way_geom:
        return [
            (float(p["lon"]), float(p["lat"]))
            for p in way_geom
            if isinstance(p, dict) and "lat" in p and "lon" in p
        ]

    node_ids = way_el.get("nodes")
    if isinstance(node_ids, list):
        coords: list[tuple[float, float]] = []
        for nid in node_ids:
            if isinstance(nid, int) and nid in nodes_by_id:
                lat, lon = nodes_by_id[nid]
                coords.append((lon, lat))
        return coords
    return []


def format_route_name(tags: dict[str, str], rel_id: int) -> str:
    ref = tags.get("ref", "").strip()
    name = tags.get("name", "").strip()
    route_from = tags.get("from", "").strip()
    route_to = tags.get("to", "").strip()

    if not name and route_from and route_to:
        name = f"{route_from} — {route_to}"

    if ref and name:
        low = name.lower()
        if low.startswith(f"linha {ref.lower()}") or low.startswith(f"{ref.lower()} ") or low.startswith(f"{ref.lower()}-") or low.startswith(f"{ref.lower()}:"):
            return name
        return f"Linha {ref} — {name}"
    if ref:
        return f"Linha {ref}"
    if name:
        return name
    return f"Linha de Ônibus {rel_id}"


def extract_bus_routes(
    elements: list[dict[str, Any]],
    bbox: tuple[float, float, float, float],
    campus_id: str,
    nodes_by_id: dict[int, tuple[float, float]],
    ways_by_id: dict[int, dict[str, Any]],
) -> list[dict[str, Any]]:
    relations: dict[int, dict[str, Any]] = {}
    for el in elements:
        if el.get("type") != "relation" or not isinstance(el.get("id"), int):
            continue
        tags = normalize_tags(el.get("tags"))
        if tags.get("type") == "route" and tags.get("route") == "bus":
            relations[el["id"]] = el

    features: list[dict[str, Any]] = []
    for rel_id in sorted(relations.keys()):
        rel = relations[rel_id]
        tags = normalize_tags(rel.get("tags"))
        raw_clipped: list[list[tuple[float, float]]] = []

        for member in rel.get("members") or []:
            if not isinstance(member, dict) or member.get("type") != "way":
                continue
            role = str(member.get("role") or "").strip().lower()
            if role in SKIP_ROUTE_ROLES or role.startswith("platform") or role.startswith("stop"):
                continue
            way_coords = resolve_way_member_coords(member, ways_by_id, nodes_by_id)
            if len(way_coords) < 2:
                continue
            raw_clipped.extend(clip_polyline_to_bbox(way_coords, bbox))

        polylines = stitch_polylines(raw_clipped)
        if not polylines:
            continue

        if len(polylines) == 1:
            geometry: dict[str, Any] = {
                "type": "LineString",
                "coordinates": [[lon, lat] for lon, lat in polylines[0]],
            }
        else:
            geometry = {
                "type": "MultiLineString",
                "coordinates": [[[lon, lat] for lon, lat in line] for line in polylines],
            }

        feat_id = f"OSM_BUS_ROUTE_{campus_id}_{rel_id}"
        ref = tags.get("ref", "").strip()
        display_name = format_route_name(tags, rel_id)
        route_from = tags.get("from", "").strip()
        route_to = tags.get("to", "").strip()
        via = tags.get("via", "").strip()
        operator = tags.get("operator", "").strip()
        network = tags.get("network", "").strip()

        alias_candidates = [
            "onibus",
            "linha de onibus",
            "rota de onibus",
            display_name,
            tags.get("name", ""),
            ref,
            f"linha {ref}" if ref else "",
            route_from,
            route_to,
            operator,
            network,
        ]
        if via:
            alias_candidates.extend(part.strip() for part in via.split(";"))

        notes_parts: list[str] = []
        if route_from and route_to:
            notes_parts.append(f"Trajeto: {route_from} → {route_to}")
        elif route_from:
            notes_parts.append(f"Origem: {route_from}")
        elif route_to:
            notes_parts.append(f"Destino: {route_to}")
        if via:
            notes_parts.append(f"Via: {via.replace(';', ', ')}")
        if operator:
            notes_parts.append(f"Operadora: {operator}")
        if network:
            notes_parts.append(f"Rede: {network}")

        props: dict[str, Any] = {
            "id": feat_id,
            "layer": "bus_route",
            "category": "bus_route",
            "name": display_name,
            "floor": None,
            "min_zoom": 0.0,
            "is_mock": False,
            "source": OSM_TRANSIT_SOURCE,
            "osm_id": f"relation/{rel_id}",
        }
        if ref:
            props["code"] = ref
        aliases = build_unique_aliases(alias_candidates)
        if aliases:
            props["aliases"] = aliases
        if notes_parts:
            props["notes"] = " · ".join(notes_parts)

        features.append(
            {
                "type": "Feature",
                "id": feat_id,
                "properties": props,
                "geometry": geometry,
            }
        )

    return features


def build_element_indexes(
    elements: list[dict[str, Any]],
) -> tuple[dict[int, tuple[float, float]], dict[int, dict[str, Any]]]:
    nodes_by_id: dict[int, tuple[float, float]] = {}
    ways_by_id: dict[int, dict[str, Any]] = {}
    for el in elements:
        etype = el.get("type")
        eid = el.get("id")
        if not isinstance(eid, int):
            continue
        if etype == "node" and "lat" in el and "lon" in el:
            nodes_by_id[eid] = (float(el["lat"]), float(el["lon"]))
        elif etype == "way":
            ways_by_id[eid] = el
    return nodes_by_id, ways_by_id


def process_campus(
    campus_id: str,
    geojson_path: Path,
    buffer_m: float,
    dry_run: bool,
    offline_payload: dict[str, Any] | None,
) -> tuple[int, int]:
    data = json.loads(geojson_path.read_text(encoding="utf-8"))
    if data.get("type") != "FeatureCollection" or not isinstance(data.get("features"), list):
        raise ValueError(f"{geojson_path} is not a valid GeoJSON FeatureCollection")
    if "metadata" not in data or not isinstance(data["metadata"], dict):
        raise ValueError(f"{geojson_path} is missing root 'metadata' object")

    existing_features: list[dict[str, Any]] = data["features"]
    preserved_features = [
        ft
        for ft in existing_features
        if (ft.get("properties") or {}).get("source") != OSM_TRANSIT_SOURCE
    ]
    used_ids: set[str] = {
        str(ft.get("id") or (ft.get("properties") or {}).get("id") or "")
        for ft in preserved_features
    }
    used_ids.discard("")

    base_bbox = compute_campus_bbox(preserved_features)
    buffered_bbox = expand_bbox(base_bbox, buffer_m)

    if offline_payload is not None:
        if campus_id in offline_payload and isinstance(offline_payload[campus_id], dict):
            payload = offline_payload[campus_id]
        else:
            payload = offline_payload
        elements = payload.get("elements")
        if not isinstance(elements, list):
            raise ValueError(f"Offline JSON for {campus_id} is missing 'elements' list")
    else:
        query = build_overpass_query(buffered_bbox)
        payload = fetch_overpass_json(query)
        elements = payload["elements"]

    nodes_by_id, ways_by_id = build_element_indexes(elements)
    stops = extract_and_dedup_stops(elements, buffered_bbox, nodes_by_id)
    stop_features = [format_stop_feature(stop, campus_id, used_ids) for stop in stops]
    route_features = extract_bus_routes(elements, buffered_bbox, campus_id, nodes_by_id, ways_by_id)

    transit_features = sorted(
        route_features + stop_features,
        key=lambda ft: (
            0 if (ft.get("properties") or {}).get("layer") == "bus_route" else 1,
            str(ft.get("id") or ""),
        ),
    )

    if not dry_run:
        updated = dict(data)
        updated["features"] = preserved_features + transit_features
        geojson_path.write_text(
            json.dumps(updated, ensure_ascii=False, separators=(",", ":")),
            encoding="utf-8",
        )

    return len(stop_features), len(route_features)


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Fetch OSM bus stops and bus routes for UFOP campus GeoJSONs."
    )
    parser.add_argument(
        "--campus",
        default="all",
        help="Target campus ID (OP_MC, JM_ICEA, MA_ICHS, MA_ICSA) or 'all' (default: all).",
    )
    parser.add_argument(
        "--buffer-m",
        type=float,
        default=250.0,
        help="Buffer radius in meters around each campus GeoJSON bbox (default: 250).",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Fetch and process OSM transit data without modifying GeoJSON files.",
    )
    parser.add_argument(
        "--offline-json",
        type=Path,
        default=None,
        help="Path to a saved Overpass JSON payload to load instead of querying the network.",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    if args.buffer_m < 0:
        print("Error: --buffer-m must be >= 0.", file=sys.stderr)
        return 2

    campus_arg = args.campus.strip()
    if campus_arg.lower() == "all":
        selected_campuses = list(CAMPUS_FILES.keys())
    else:
        normalized = campus_arg.upper()
        if normalized not in CAMPUS_FILES:
            valid = ", ".join(["all", *CAMPUS_FILES.keys()])
            print(f"Error: unknown --campus '{campus_arg}'. Expected one of: {valid}.", file=sys.stderr)
            return 2
        selected_campuses = [normalized]

    offline_payload: dict[str, Any] | None = None
    if args.offline_json is not None:
        raw_bytes = args.offline_json.read_bytes()
        parsed = json.loads(raw_bytes.decode("utf-8"))
        if not isinstance(parsed, dict):
            print("Error: --offline-json root must be a JSON object.", file=sys.stderr)
            return 2
        if "elements" in parsed:
            offline_payload = validate_overpass_payload(raw_bytes, str(args.offline_json))
        elif all(isinstance(v, dict) and "elements" in v for v in parsed.values()):
            offline_payload = parsed
        else:
            print("Error: --offline-json must contain an Overpass 'elements' list.", file=sys.stderr)
            return 2

    mode_label = "DRY-RUN" if args.dry_run else "WRITE"
    print(f"[{mode_label}] buffer={args.buffer_m:.0f}m campuses={','.join(selected_campuses)}", flush=True)

    for idx, campus_id in enumerate(selected_campuses):
        if idx > 0 and offline_payload is None:
            time.sleep(1.5)
        geojson_path = MAPS_DIR / CAMPUS_FILES[campus_id]
        stop_count, route_count = process_campus(
            campus_id=campus_id,
            geojson_path=geojson_path,
            buffer_m=args.buffer_m,
            dry_run=args.dry_run,
            offline_payload=offline_payload,
        )
        print(
            f"  {campus_id} ({CAMPUS_FILES[campus_id]}): "
            f"bus_stop={stop_count}, bus_route={route_count}",
            flush=True,
        )

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
