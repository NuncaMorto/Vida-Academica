use super::overlay::LoadedFeature;
use super::resolver::normalize_lookup_key;
use super::types::{MapLayer, PoiType, SearchResult};

fn category_pt_aliases(raw_cat: &str) -> &'static [&'static str] {
    match raw_cat {
        "classroom" => &["SALA", "SALA DE AULA", "SALAS", "AULA"],
        "lab" | "laboratory" => &["LABORATORIO", "LABORATORIOS", "LAB"],
        "library" => &["BIBLIOTECA", "BIBLIOTECAS"],
        "dining" => &[
            "ALIMENTACAO",
            "RESTAURANTE",
            "CANTINA",
            "LANCHONETE",
            "RU",
            "REFEITORIO",
        ],
        "faculty_office" => &[
            "SECRETARIA",
            "DOCENTES",
            "PROFESSOR",
            "PROFESSORES",
            "GABINETE",
            "COLEGIADO",
            "DEPARTAMENTO",
        ],
        "administrative" => &["ADMINISTRATIVO", "ADMINISTRACAO", "REITORIA", "DIRETORIA"],
        "academic" | "academic_zone" => &[
            "ACADEMICO",
            "BLOCO ACADEMICO",
            "ENSINO",
            "INSTITUTO",
            "ESCOLA",
        ],
        "parking" | "parking_aisle" => &["ESTACIONAMENTO", "VAGAS"],
        "sports" | "sports_building" | "soccer" | "beachvolleyball" => {
            &["ESPORTE", "ESPORTES", "QUADRA", "GINASIO", "CAMPO", "AREIA"]
        }
        "health" => &["SAUDE", "CENTRO DE SAUDE", "AMBULATORIO", "MEDICO"],
        "housing" => &["MORADIA", "ALOJAMENTO", "RESIDENCIA"],
        "support" => &[
            "APOIO",
            "SERVICOS",
            "MANUTENCAO",
            "PORTARIA",
            "GUARITA",
            "EMPRESA JUNIOR",
            "EMPRESAS JUNIORES",
            "COPA",
            "COZINHA",
            "CA",
        ],
        "steps" => &["ESCADA", "ESCADAS", "RAMPA"],
        "toilet" | "wc" => &["BANHEIRO", "SANITARIO", "WC"],
        "auditorium" => &["AUDITORIO", "ANFITEATRO"],
        "entrance" => &["ENTRADA", "ACESSO", "PORTARIA"],
        "bus_stop" => &["ONIBUS", "PONTO DE ONIBUS", "PARADA", "CIRCULAR", "PONTO"],
        "bus_route" => &[
            "ONIBUS",
            "LINHA",
            "TRAJETO",
            "ROTA",
            "ROTA DE ONIBUS",
            "CIRCULAR",
            "TRANSPORTE",
        ],
        "park" | "grass" => &["PRACA", "PARQUE", "GRAMADO", "AREA VERDE"],
        _ => &[],
    }
}

struct SearchableFeature {
    feature_idx: usize,
    layer: MapLayer,
    floor: Option<i32>,
    poi_type: Option<PoiType>,
    category_lower: String,
    norm_category: String,
    norm_code: Option<String>,
    norm_id: String,
    norm_name: String,
    norm_aliases: Vec<String>,
    norm_departments: Vec<String>,
}

/// Índice de busca pré-normalizado construído uma única vez na carga do campus.
pub struct CampusSearchIndex {
    entries: Vec<SearchableFeature>,
}

impl CampusSearchIndex {
    pub fn build(features: &[LoadedFeature]) -> Self {
        let mut entries = Vec::with_capacity(features.len());
        for (feature_idx, feat) in features.iter().enumerate() {
            let category_lower = feat
                .info
                .category
                .as_deref()
                .unwrap_or("")
                .to_ascii_lowercase();
            let norm_category = feat
                .info
                .category
                .as_deref()
                .map(normalize_lookup_key)
                .unwrap_or_default();
            entries.push(SearchableFeature {
                feature_idx,
                layer: feat.info.layer,
                floor: feat.info.floor,
                poi_type: feat.info.poi_type,
                category_lower,
                norm_category,
                norm_code: feat
                    .info
                    .code
                    .as_deref()
                    .map(normalize_lookup_key)
                    .filter(|s| !s.is_empty()),
                norm_id: normalize_lookup_key(&feat.info.id),
                norm_name: normalize_lookup_key(&feat.info.name),
                norm_aliases: feat
                    .info
                    .aliases
                    .iter()
                    .map(|a| normalize_lookup_key(a))
                    .filter(|s| !s.is_empty())
                    .collect(),
                norm_departments: feat
                    .info
                    .departments
                    .iter()
                    .map(|d| normalize_lookup_key(d))
                    .filter(|s| !s.is_empty())
                    .collect(),
            });
        }
        Self { entries }
    }

    pub fn search(
        &self,
        features: &[LoadedFeature],
        query: &str,
        poi_type_filter: Option<PoiType>,
        active_floor: i32,
    ) -> Vec<SearchResult> {
        let norm_query = normalize_lookup_key(query);
        if norm_query.is_empty() && poi_type_filter.is_none() {
            return Vec::new();
        }
        let mut results: Vec<SearchResult> = Vec::new();

        for entry in &self.entries {
            let is_primary_layer = matches!(
                entry.layer,
                MapLayer::Poi
                    | MapLayer::Room
                    | MapLayer::Building
                    | MapLayer::CampusZone
                    | MapLayer::BusRoute
            );
            let is_secondary_searchable = matches!(
                entry.layer,
                MapLayer::Parking | MapLayer::Sports | MapLayer::GreenArea
            );
            if !is_primary_layer
                && poi_type_filter != Some(PoiType::Parking)
                && !(is_secondary_searchable && !norm_query.is_empty())
            {
                continue;
            }
            if let Some(filter) = poi_type_filter
                && !matches_poi_filter_indexed(entry, filter)
            {
                continue;
            }

            if norm_query.is_empty() {
                let floor_bonus = match entry.floor {
                    Some(floor) if floor == active_floor => 30,
                    None => 20,
                    Some(_) => 0,
                };
                let base_score = if entry.layer == MapLayer::BusRoute {
                    20
                } else {
                    50
                };
                results.push(SearchResult {
                    feature: features[entry.feature_idx].info.clone(),
                    score: base_score + floor_bonus,
                    matched_field: "poi_type".to_string(),
                });
                continue;
            }

            let mut best: Option<(u32, &'static str)> = None;

            if let Some(nc) = &entry.norm_code {
                if nc == &norm_query {
                    best = Some((1000, "code"));
                } else if nc.starts_with(&norm_query) {
                    best = Some((850, "code"));
                } else if nc.contains(&norm_query) {
                    best = Some((650, "code"));
                }
            }

            if entry.norm_id == norm_query {
                best = Some(best.map_or((980, "id"), |b| b.max((980, "id"))));
            }

            if entry.norm_name == norm_query {
                best = Some(best.map_or((920, "name"), |b| b.max((920, "name"))));
            } else if entry.norm_name.contains(&norm_query) {
                best = Some(best.map_or((700, "name"), |b| b.max((700, "name"))));
            }

            for na in &entry.norm_aliases {
                if na == &norm_query {
                    best = Some(best.map_or((880, "aliases"), |b| b.max((880, "aliases"))));
                } else if na.contains(&norm_query) {
                    best = Some(best.map_or((620, "aliases"), |b| b.max((620, "aliases"))));
                }
            }

            for nd in &entry.norm_departments {
                if nd == &norm_query {
                    best = Some(best.map_or((820, "departments"), |b| b.max((820, "departments"))));
                } else if nd.contains(&norm_query) {
                    best = Some(best.map_or((580, "departments"), |b| b.max((580, "departments"))));
                }
            }

            if norm_query.len() >= 2 && !entry.category_lower.is_empty() {
                if entry.norm_category == norm_query {
                    best = Some(best.map_or((760, "category"), |b| b.max((760, "category"))));
                } else {
                    for alias in category_pt_aliases(&entry.category_lower) {
                        if *alias == norm_query {
                            best =
                                Some(best.map_or((760, "category"), |b| b.max((760, "category"))));
                        } else if alias.contains(&norm_query)
                            || (alias.len() >= 4 && norm_query.contains(alias))
                        {
                            best =
                                Some(best.map_or((540, "category"), |b| b.max((540, "category"))));
                        }
                    }
                }
            }

            if let Some((mut score, field)) = best {
                if entry.floor == Some(active_floor) {
                    score += 25;
                }
                if entry.layer == MapLayer::Room {
                    score += 10;
                } else if is_secondary_searchable {
                    score = score.saturating_sub(40);
                }
                results.push(SearchResult {
                    feature: features[entry.feature_idx].info.clone(),
                    score,
                    matched_field: field.to_string(),
                });
            }
        }

        results.sort_by(|a, b| {
            b.score
                .cmp(&a.score)
                .then_with(|| a.feature.name.cmp(&b.feature.name))
        });
        results.truncate(30);
        results
    }
}

fn matches_poi_filter_indexed(entry: &SearchableFeature, filter: PoiType) -> bool {
    if entry.poi_type == Some(filter) {
        return true;
    }
    let cat = entry.category_lower.as_str();
    match filter {
        PoiType::Library => cat == "library",
        PoiType::Dining => cat == "dining",
        PoiType::Parking => entry.layer == MapLayer::Parking || cat == "parking",
        PoiType::FacultyOffice => cat == "faculty_office",
        PoiType::Academic => {
            matches!(
                entry.layer,
                MapLayer::Building | MapLayer::CampusZone | MapLayer::Room
            ) && (cat == "academic"
                || cat == "academic_zone"
                || cat == "classroom"
                || cat == "lab"
                || cat == "laboratory")
        }
        PoiType::BusStop => {
            cat == "bus_stop" || entry.layer == MapLayer::BusRoute || cat == "bus_route"
        }
        PoiType::Toilet => cat == "toilet" || cat == "wc",
        PoiType::Entrance => cat == "entrance",
    }
}

#[allow(dead_code)]
pub fn search_features(
    features: &[LoadedFeature],
    query: &str,
    poi_type_filter: Option<PoiType>,
    active_floor: i32,
) -> Vec<SearchResult> {
    CampusSearchIndex::build(features).search(features, query, poi_type_filter, active_floor)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_entry(layer: MapLayer, category_lower: &str) -> SearchableFeature {
        SearchableFeature {
            feature_idx: 0,
            layer,
            floor: Some(0),
            poi_type: None,
            category_lower: category_lower.to_string(),
            norm_category: normalize_lookup_key(category_lower),
            norm_code: None,
            norm_id: "sample".to_string(),
            norm_name: "SAMPLE".to_string(),
            norm_aliases: Vec::new(),
            norm_departments: Vec::new(),
        }
    }

    #[test]
    fn matches_poi_filter_indexed_supports_laboratory_toilet_wc_and_entrance() {
        let lab_room = sample_entry(MapLayer::Room, "laboratory");
        assert!(matches_poi_filter_indexed(&lab_room, PoiType::Academic));
        assert!(!matches_poi_filter_indexed(&lab_room, PoiType::Toilet));

        let toilet_poi = sample_entry(MapLayer::Poi, "toilet");
        let wc_room = sample_entry(MapLayer::Room, "wc");
        assert!(matches_poi_filter_indexed(&toilet_poi, PoiType::Toilet));
        assert!(matches_poi_filter_indexed(&wc_room, PoiType::Toilet));
        assert!(!matches_poi_filter_indexed(&toilet_poi, PoiType::Entrance));

        let entrance_poi = sample_entry(MapLayer::Poi, "entrance");
        assert!(matches_poi_filter_indexed(&entrance_poi, PoiType::Entrance));
        assert!(!matches_poi_filter_indexed(&entrance_poi, PoiType::Toilet));
    }
}
