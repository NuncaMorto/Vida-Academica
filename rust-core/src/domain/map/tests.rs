use std::collections::HashSet;

use serde::Deserialize;

use super::assets::{
    MORRO_DO_CRUZEIRO_GEOJSON, OVERLAY_BSA_GEOJSON, OVERLAY_EM_GEOJSON, OVERLAY_ICEB_GEOJSON,
};
use super::occupancy::expand_section_tokens;
use super::types::{
    IndoorStatus, MapLayer, OccupancyStatus, PoiType, RenderOccupancyKind, Resolution,
};
use super::{CampusMapEngine, validate_overlay};

const TEST_RESOLUTIONS_JSON: &str =
    include_str!("../../../assets/map_data/schema/test_schedule_resolutions_2026_2.json");

#[derive(Debug, Deserialize)]
struct TestResolutionDoc {
    test_cases_expected_resolutions: Vec<TestResolutionCase>,
}

#[derive(Debug, Deserialize)]
struct TestResolutionCase {
    course_code: String,
    section: String,
    atestado_building: String,
    weekday: u32,
    start: String,
    expected_building: String,
    expected_room_id: String,
    expected_floor: i32,
}

#[test]
fn loads_all_four_campuses_and_overlays_without_duplicates() {
    let engine = CampusMapEngine::new_bundled().expect("bundled map engine should load");
    let campuses = engine.list_campuses();
    let ids: Vec<&str> = campuses.iter().map(|c| c.campus_id.as_str()).collect();
    assert_eq!(ids, vec!["OP_MC", "JM_ICEA", "MA_ICHS", "MA_ICSA"]);

    // Verifica que todas as feições do campus ativo têm IDs únicos após merge dos overlays.
    let batch_floor1 = engine
        .get_render_batch(1, Some("2026-11-17T21:15:00-03:00".to_string()))
        .expect("render batch floor 1");
    let mut seen = HashSet::new();
    for item in &batch_floor1.items {
        assert!(
            seen.insert(item.id.clone()),
            "ID duplicado no render batch: {}",
            item.id
        );
    }
    assert_eq!(batch_floor1.floor_labels.len(), 2);

    // Verifica indoor_status calculado dinamicamente.
    let em = engine.get_feature("EM".to_string()).expect("EM feature");
    assert_eq!(em.indoor_status, IndoorStatus::PartialFloorplan);

    let iceb = engine
        .get_feature("ICEB".to_string())
        .expect("ICEB feature");
    assert_eq!(iceb.indoor_status, IndoorStatus::Provisional);

    let bsa = engine.get_feature("BSA".to_string()).expect("BSA feature");
    assert_eq!(bsa.indoor_status, IndoorStatus::Provisional);

    let efar = engine
        .get_feature("EFAR".to_string())
        .expect("EFAR feature");
    assert_eq!(efar.indoor_status, IndoorStatus::ExteriorOnly);

    // Salas do 2º Pav da EM são reais; do 1º Pav da EM são provisórias.
    let em_11 = engine.get_feature("EM_11".to_string()).expect("EM_11");
    assert!(!em_11.is_mock);
    assert_eq!(em_11.floor, Some(1));

    let em_04 = engine.get_feature("EM_04".to_string()).expect("EM_04");
    assert!(em_04.is_mock);
    assert_eq!(em_04.floor, Some(0));

    // Ocupação no batch de EM_11 às 21:15 de terça (CAT163-T21/22).
    let em_11_render = batch_floor1
        .items
        .iter()
        .find(|i| i.id == "EM_11")
        .expect("EM_11 in floor 1 batch");
    assert_eq!(em_11_render.occupancy, RenderOccupancyKind::Occupied);
    assert!(
        em_11_render
            .occupancy_label
            .as_deref()
            .is_some_and(|l| l.contains("CAT163"))
    );

    // #14: Verifica preservação de holes (EM com 1 exterior + 2 pátios = 3 anéis) e eixo Y invertido.
    let em_render = batch_floor1
        .items
        .iter()
        .find(|i| i.id == "EM")
        .expect("EM in floor 1 batch");
    assert_eq!(em_render.ring_count, 3);
    assert!(
        em.label_y > 0.0,
        "EM ao sul da origem deve ter Y positivo para Canvas"
    );
    assert!(
        iceb.label_y < 0.0,
        "ICEB ao norte da origem deve ter Y negativo para Canvas"
    );

    // Trocar campus para JM_ICEA e validar andares e sala ICEA_H102.
    let jm_summary = engine
        .set_active_campus("JM_ICEA".to_string())
        .expect("switch to JM_ICEA");
    assert_eq!(jm_summary.available_floors, vec![0, 1, 2, 3]);
    let icea_h102 = engine
        .get_feature("ICEA_H102".to_string())
        .expect("ICEA_H102");
    assert_eq!(icea_h102.floor, Some(1));
    assert!(icea_h102.is_mock);
}

#[test]
fn plug_and_play_overlay_replaces_mock_floor_without_code_changes() {
    // Simula adição futura de planta real para o 1º andar (floor 0) da EM.
    let custom_em_floor0_overlay = r#"{
      "type": "FeatureCollection",
      "metadata": {
        "schema_version": "2.0.0",
        "campus_id": "OP_MC",
        "building_id": "EM",
        "replaces_mock_floors": [0]
      },
      "features": [
        {
          "type": "Feature",
          "id": "EM_04",
          "properties": {
            "id": "EM_04",
            "layer": "room",
            "parent_id": "EM",
            "building_id": "EM",
            "code": "04",
            "name": "Sala 04 — Escola de Minas",
            "category": "classroom",
            "floor": 0,
            "min_zoom": 1.8,
            "is_mock": false
          },
          "geometry": {
            "type": "Polygon",
            "coordinates": [[
              [-43.509149, -20.398496],
              [-43.509149, -20.398421],
              [-43.509225, -20.398421],
              [-43.509225, -20.398496],
              [-43.509149, -20.398496]
            ]]
          }
        }
      ]
    }"#;

    let engine = CampusMapEngine::load_with_overlays(
        MORRO_DO_CRUZEIRO_GEOJSON.to_string(),
        vec![
            OVERLAY_EM_GEOJSON.to_string(),
            custom_em_floor0_overlay.to_string(),
        ],
    )
    .expect("load_with_overlays");

    // EM_04 agora deve ser real (is_mock = false), EM_01 (do mock antigo do floor 0) foi removida e EM passa a Floorplan.
    let em_04 = engine.get_feature("EM_04".to_string()).expect("EM_04");
    assert!(!em_04.is_mock);
    assert_eq!(em_04.indoor_status, IndoorStatus::Floorplan);
    assert!(engine.get_feature("EM_01".to_string()).is_none());

    let em = engine.get_feature("EM".to_string()).expect("EM");
    assert_eq!(em.indoor_status, IndoorStatus::Floorplan);
}

#[test]
fn validates_all_11_real_schedule_resolutions_and_fallbacks() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");
    let doc: TestResolutionDoc =
        serde_json::from_str(TEST_RESOLUTIONS_JSON).expect("parse test resolutions");
    assert_eq!(doc.test_cases_expected_resolutions.len(), 11);

    for case in &doc.test_cases_expected_resolutions {
        let res = engine.resolve_meeting(
            case.course_code.clone(),
            case.section.clone(),
            case.weekday,
            case.start.clone(),
            case.atestado_building.clone(),
        );
        match res {
            Resolution::ExactRoom {
                building_id,
                room_id,
                floor,
                camera_focus,
                ..
            } => {
                assert_eq!(
                    building_id, case.expected_building,
                    "building mismatch for {}-{}",
                    case.course_code, case.section
                );
                assert_eq!(
                    room_id, case.expected_room_id,
                    "room_id mismatch for {}-{}",
                    case.course_code, case.section
                );
                assert_eq!(
                    floor, case.expected_floor,
                    "floor mismatch for {}-{}",
                    case.course_code, case.section
                );
                assert_eq!(camera_focus.target_floor, case.expected_floor);
                assert_eq!(camera_focus.feature_id, case.expected_room_id);
            }
            other => panic!(
                "Expected ExactRoom for {}-{} (weekday={} {}), got {:?}",
                case.course_code, case.section, case.weekday, case.start, other
            ),
        }
    }

    // Fallback por alias do Atestado quando não houver alocação na grade.
    let fallback = engine.resolve_meeting(
        "FAR999".to_string(),
        "11".to_string(),
        2,
        "08:20".to_string(),
        "Escola de Farmácia".to_string(),
    );
    match fallback {
        Resolution::BuildingFallback {
            campus_id,
            building_id,
            camera_focus,
        } => {
            assert_eq!(campus_id, "OP_MC");
            assert_eq!(building_id, "EFAR");
            assert_eq!(camera_focus.feature_id, "EFAR");
        }
        other => panic!("Expected BuildingFallback to EFAR, got {other:?}"),
    }

    // Caso desconhecido -> Unmapped.
    let unmapped = engine.resolve_meeting(
        "XXX999".to_string(),
        "11".to_string(),
        2,
        "08:20".to_string(),
        "Prédio Inexistente".to_string(),
    );
    assert_eq!(unmapped, Resolution::Unmapped);

    // #15: Expansão de turmas agrupadas ("21/22", "T21|22", "41 a 44", "31a33").
    let expanded = expand_section_tokens(&[
        "21/22".to_string(),
        "T21|22".to_string(),
        "41 a 44".to_string(),
        "31a33".to_string(),
    ]);
    assert!(expanded.contains(&"41".to_string()));
    assert!(expanded.contains(&"42".to_string()));
    assert!(expanded.contains(&"43".to_string()));
    assert!(expanded.contains(&"44".to_string()));
    assert!(expanded.contains(&"31".to_string()));
    assert!(expanded.contains(&"32".to_string()));
    assert!(expanded.contains(&"33".to_string()));

    // Múltiplas disciplinas na mesma célula (CBI197 e EFD131 quarta 19:00 -> BSA_103).
    match engine.resolve_meeting(
        "EFD131".to_string(),
        "".to_string(),
        3,
        "19:00".to_string(),
        "BSA".to_string(),
    ) {
        Resolution::ExactRoom { room_id, .. } => assert_eq!(room_id, "BSA_103"),
        other => panic!("Expected BSA_103 for EFD131, got {other:?}"),
    }

    // Aliases do Atestado: ESCOLA DE MINAS -> EM, PAVILHAO DE AULAS -> BSA, CEDUFOP -> EEF.
    for (raw_alias, expected_bid) in [
        ("ESCOLA DE MINAS", "EM"),
        ("PAVILHAO DE AULAS", "BSA"),
        ("CEDUFOP", "EEF"),
    ] {
        match engine.resolve_meeting(
            "ZZZ999".to_string(),
            "11".to_string(),
            2,
            "08:20".to_string(),
            raw_alias.to_string(),
        ) {
            Resolution::BuildingFallback { building_id, .. } => {
                assert_eq!(building_id, expected_bid);
            }
            other => {
                panic!("Expected BuildingFallback {expected_bid} for '{raw_alias}', got {other:?}")
            }
        }
    }
}

#[test]
fn hit_test_handles_real_em_rooms_bibem_courtyard_holes_and_bsa() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");

    // 1. EM_11 (2º Pav real, floor = 1).
    let em_11 = engine.get_feature("EM_11".to_string()).expect("EM_11");
    let hit_11 = engine
        .hit_test(em_11.label_x, em_11.label_y, 1, 3.0)
        .expect("hit EM_11");
    assert_eq!(hit_11.feature.id, "EM_11");
    assert!(!hit_11.feature.is_mock);

    // 2. EM_BIBEM em ponto dentro do polígono longe do pino POI_EM_1_BIBEM.
    let bibem = engine
        .get_feature("EM_BIBEM".to_string())
        .expect("EM_BIBEM");
    let hit_bibem = engine
        .hit_test(bibem.label_x, bibem.bounds.min_y + 4.0, 1, 3.0)
        .expect("hit EM_BIBEM");
    assert_eq!(hit_bibem.feature.id, "EM_BIBEM");
    assert!(!hit_bibem.feature.is_mock);

    // 3. Prioridade POI -> Room sobre o pino da BIBEM.
    let poi_bibem = engine
        .get_feature("POI_EM_1_BIBEM".to_string())
        .expect("POI_EM_1_BIBEM");
    let hit_poi = engine
        .hit_test(poi_bibem.label_x, poi_bibem.label_y, 1, 3.0)
        .expect("hit POI_EM_1_BIBEM");
    assert_eq!(hit_poi.feature.id, "POI_EM_1_BIBEM");
    assert_eq!(hit_poi.feature.layer, MapLayer::Poi);

    // 4. Pátio interno leste da EM (hole): NÃO deve dar hit em sala nem no prédio EM.
    assert!(
        engine.hit_test(71.6, 165.6, 1, 3.0).is_none(),
        "pátio interno leste da EM não pode retornar hit"
    );
    assert!(
        engine.hit_test(-20.0, 166.0, 1, 3.0).is_none(),
        "pátio interno oeste da EM não pode retornar hit"
    );

    // 5. BSA_205 (2º andar provisório).
    let bsa_205 = engine.get_feature("BSA_205".to_string()).expect("BSA_205");
    let hit_bsa = engine
        .hit_test(bsa_205.label_x, bsa_205.label_y, 1, 3.0)
        .expect("hit BSA_205");
    assert_eq!(hit_bsa.feature.id, "BSA_205");
    assert!(hit_bsa.feature.is_mock);

    // 6. #20: Filtro de min_zoom (zoom = 0.5 < 1.8 ignora EM_11 e acerta o prédio EM) + CameraFocus.
    let hit_zoom_out = engine
        .hit_test(em_11.label_x, em_11.label_y, 1, 0.5)
        .expect("hit building EM when zoomed out");
    assert_eq!(hit_zoom_out.feature.id, "EM");
    assert_eq!(hit_zoom_out.feature.layer, MapLayer::Building);

    let focus = engine
        .get_camera_focus("EM_11".to_string())
        .expect("camera focus EM_11");
    assert_eq!(focus.target_floor, 1);
    assert!(focus.bounds.max_x > focus.bounds.min_x);
    assert!(focus.bounds.max_y > focus.bounds.min_y);
}

#[test]
fn room_occupancy_covers_op_jm_free_nodata_and_out_of_term() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");

    // 1. Sala ocupada em Ouro Preto (EM_11, terça 2026-11-17 21:15 -03:00 -> CAT163-T21/22 21:00..21:50).
    let op_occ = engine
        .get_room_occupancy("EM_11".to_string(), "2026-11-17T21:15:00-03:00".to_string())
        .expect("OP occupancy");
    match op_occ {
        OccupancyStatus::Occupied { slot } => {
            assert_eq!(slot.room_id, "EM_11");
            assert!(slot.course_codes.contains(&"CAT163".to_string()));
        }
        other => panic!("Expected Occupied for EM_11, got {other:?}"),
    }

    // Mesma consulta via epoch UTC em segundos (2026-11-17 21:15 -03:00 == 2026-11-18T00:15:00Z = 1794960900).
    let op_epoch = engine
        .get_room_occupancy("EM_11".to_string(), "1794960900".to_string())
        .expect("OP occupancy epoch");
    assert!(matches!(op_epoch, OccupancyStatus::Occupied { .. }));

    // 2. Sala ocupada em João Monlevade (ICEA_C103, segunda 2026-11-16 16:00 -03:00 -> bloco 15:25-17:05).
    let jm_occ = engine
        .get_room_occupancy(
            "ICEA_C103".to_string(),
            "2026-11-16T16:00:00-03:00".to_string(),
        )
        .expect("JM occupancy");
    match jm_occ {
        OccupancyStatus::Occupied { slot } => {
            assert_eq!(slot.room_id, "ICEA_C103");
            assert_eq!(slot.start_time, "15:25");
            assert_eq!(slot.end_time, "17:05");
            assert!(slot.course_codes.contains(&"ELT562".to_string()));
        }
        other => panic!("Expected Occupied for ICEA_C103, got {other:?}"),
    }

    // 3. Sala sem aula regular no horário de almoço em dia coberto.
    let op_free = engine
        .get_room_occupancy("EM_11".to_string(), "2026-11-17T12:15:00-03:00".to_string())
        .expect("EM_11 lunch");
    assert_eq!(op_free, OccupancyStatus::NoRegularClass);

    // 4. Sábado no BSA (BSA só cobre seg-sex) -> obrigatoriamente NoData.
    let bsa_sat = engine
        .get_room_occupancy(
            "BSA_205".to_string(),
            "2026-11-21T10:00:00-03:00".to_string(),
        )
        .expect("BSA saturday");
    assert_eq!(bsa_sat, OccupancyStatus::NoData);

    // 5. Prédio sem grade importada (EFAR / EMED) em dia útil -> NoData.
    let efar_tue = engine
        .get_room_occupancy(
            "EFAR_01".to_string(),
            "2026-11-17T10:00:00-03:00".to_string(),
        )
        .expect("EFAR tuesday");
    assert_eq!(efar_tue, OccupancyStatus::NoData);

    // 6. Feriado (2026-11-20 Consciência Negra), domingo (2026-11-22) e fora do período letivo -> OutOfTerm.
    assert_eq!(
        engine
            .get_room_occupancy("EM_11".to_string(), "2026-11-20T14:00:00-03:00".to_string())
            .expect("holiday"),
        OccupancyStatus::OutOfTerm
    );
    assert_eq!(
        engine
            .get_room_occupancy("EM_11".to_string(), "2026-11-22T14:00:00-03:00".to_string())
            .expect("sunday"),
        OccupancyStatus::OutOfTerm
    );
    assert_eq!(
        engine
            .get_room_occupancy("EM_11".to_string(), "2026-08-10T14:00:00-03:00".to_string())
            .expect("before term"),
        OccupancyStatus::OutOfTerm
    );
    assert_eq!(
        engine
            .get_room_occupancy("EM_11".to_string(), "2026-12-28T14:00:00-03:00".to_string())
            .expect("after term"),
        OccupancyStatus::OutOfTerm
    );

    // 7. list_building_occupancy em BSA terça às 15:30 deve incluir BSA_205 como Occupied (BCC721-11).
    let bsa_list = engine
        .list_building_occupancy("BSA".to_string(), "2026-11-17T15:30:00-03:00".to_string())
        .expect("list BSA occupancy");
    assert_eq!(bsa_list.len(), 20);
    let item_205 = bsa_list
        .iter()
        .find(|i| i.room_id == "BSA_205")
        .expect("BSA_205 in building list");
    assert!(matches!(item_205.status, OccupancyStatus::Occupied { .. }));

    // 8. #16: Reserva institucional (BSA_102 quarta 13:30-14:20 -> kind="reservation", label="EFD").
    let reservation = engine
        .get_room_occupancy(
            "BSA_102".to_string(),
            "2026-11-18T13:45:00-03:00".to_string(),
        )
        .expect("reservation occupancy");
    match reservation {
        OccupancyStatus::Occupied { slot } => {
            assert_eq!(slot.kind, "reservation");
            assert_eq!(slot.label, "EFD");
        }
        other => panic!("Expected Occupied reservation EFD for BSA_102, got {other:?}"),
    }
}

#[test]
fn search_supports_accents_aliases_and_poi_filters() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");
    let libs = engine.search("biblioteca".to_string(), Some(PoiType::Library), 1);
    assert!(
        libs.iter()
            .any(|r| r.feature.id == "EM_BIBEM" || r.feature.id == "POI_EM_1_BIBEM"),
        "search for 'biblioteca' with Library filter should match BIBEM"
    );

    let cg_labs = engine.search("computacao".to_string(), None, 1);
    assert!(
        cg_labs.iter().any(|r| r.feature.id == "EM_LAB_DEARQ_1"),
        "search for 'computacao' without diacritics should match EM_LAB_DEARQ_1"
    );

    let depts = engine.search("decom".to_string(), None, 0);
    assert!(
        depts.iter().any(|r| r.feature.id == "ICEB"),
        "search for 'decom' should match ICEB via departments/aliases"
    );
}

#[test]
fn validate_overlay_accepts_official_overlays_and_rejects_broken_ones() {
    for ov in [
        OVERLAY_EM_GEOJSON,
        OVERLAY_ICEB_GEOJSON,
        OVERLAY_BSA_GEOJSON,
    ] {
        let rep = validate_overlay(MORRO_DO_CRUZEIRO_GEOJSON.to_string(), ov.to_string())
            .expect("official overlay must pass validation");
        assert!(rep.checked_features > 0);
    }

    // Rejeita ID duplicado.
    let duplicate_id_overlay = r#"{
      "type": "FeatureCollection",
      "metadata": {
        "schema_version": "2.0.0",
        "campus_id": "OP_MC",
        "building_id": "BSA",
        "replaces_mock_floors": [0]
      },
      "features": [
        {
          "type": "Feature",
          "id": "BSA_101",
          "properties": { "id": "BSA_101", "layer": "room", "building_id": "BSA", "code": "101", "floor": 0, "is_mock": false },
          "geometry": { "type": "Polygon", "coordinates": [[[-43.511828,-20.397508],[-43.511828,-20.397385],[-43.511954,-20.397385],[-43.511954,-20.397508],[-43.511828,-20.397508]]] }
        },
        {
          "type": "Feature",
          "id": "BSA_101",
          "properties": { "id": "BSA_101", "layer": "room", "building_id": "BSA", "code": "101", "floor": 0, "is_mock": false },
          "geometry": { "type": "Polygon", "coordinates": [[[-43.511828,-20.397508],[-43.511828,-20.397385],[-43.511954,-20.397385],[-43.511954,-20.397508],[-43.511828,-20.397508]]] }
        }
      ]
    }"#;
    let dup_err = validate_overlay(
        MORRO_DO_CRUZEIRO_GEOJSON.to_string(),
        duplicate_id_overlay.to_string(),
    )
    .expect_err("duplicate ID must be rejected");
    assert!(dup_err.to_string().contains("duplicado"));

    // Rejeita geometria fora do polígono do prédio (coordenadas no outro extremo do campus).
    let outside_overlay = r#"{
      "type": "FeatureCollection",
      "metadata": {
        "schema_version": "2.0.0",
        "campus_id": "OP_MC",
        "building_id": "BSA",
        "replaces_mock_floors": [0]
      },
      "features": [
        {
          "type": "Feature",
          "id": "BSA_999",
          "properties": { "id": "BSA_999", "layer": "room", "building_id": "BSA", "code": "999", "floor": 0, "is_mock": false },
          "geometry": { "type": "Polygon", "coordinates": [[[-43.5089,-20.3984],[-43.5089,-20.3983],[-43.5088,-20.3983],[-43.5088,-20.3984],[-43.5089,-20.3984]]] }
        }
      ]
    }"#;
    let out_err = validate_overlay(
        MORRO_DO_CRUZEIRO_GEOJSON.to_string(),
        outside_overlay.to_string(),
    )
    .expect_err("out-of-bounds room must be rejected");
    assert!(out_err.to_string().contains("fora do polígono"));

    // Rejeita andar inválido.
    let bad_floor_overlay = r#"{
      "type": "FeatureCollection",
      "metadata": {
        "schema_version": "2.0.0",
        "campus_id": "OP_MC",
        "building_id": "BSA",
        "replaces_mock_floors": [9]
      },
      "features": [
        {
          "type": "Feature",
          "id": "BSA_901",
          "properties": { "id": "BSA_901", "layer": "room", "building_id": "BSA", "code": "901", "floor": 9, "is_mock": false },
          "geometry": { "type": "Polygon", "coordinates": [[[-43.511828,-20.397508],[-43.511828,-20.397385],[-43.511954,-20.397385],[-43.511954,-20.397508],[-43.511828,-20.397508]]] }
        }
      ]
    }"#;
    let floor_err = validate_overlay(
        MORRO_DO_CRUZEIRO_GEOJSON.to_string(),
        bad_floor_overlay.to_string(),
    )
    .expect_err("invalid floor must be rejected");
    assert!(floor_err.to_string().contains("Andar inválido"));
}

#[test]
fn resolve_meeting_handles_composite_building_fallbacks() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");

    for (raw_building, expected_campus, expected_building) in [
        ("Bloco de Salas · Sala 205", "OP_MC", "BSA"),
        ("ICEB (III) · Sala 105", "OP_MC", "ICEB"),
        ("Escola de Minas - Sala 11", "OP_MC", "EM"),
        ("Pavilhão de Aulas, Sala 101", "OP_MC", "BSA"),
        ("CEDUFOP • Quadra", "OP_MC", "EEF"),
    ] {
        match engine.resolve_meeting(
            "ZZZ999".to_string(),
            "11".to_string(),
            2,
            "08:20".to_string(),
            raw_building.to_string(),
        ) {
            Resolution::BuildingFallback {
                campus_id,
                building_id,
                camera_focus,
            } => {
                assert_eq!(
                    campus_id, expected_campus,
                    "campus mismatch for '{raw_building}'"
                );
                assert_eq!(
                    building_id, expected_building,
                    "building mismatch for '{raw_building}'"
                );
                assert_eq!(camera_focus.feature_id, expected_building);
            }
            other => panic!(
                "Expected BuildingFallback {expected_building} for '{raw_building}', got {other:?}"
            ),
        }
    }

    // Garante que find_building_focus normaliza underscores/espaços ao casar id, code, name e aliases.
    let loaded = engine.loaded_campuses();
    let bsa = engine.get_feature("BSA".to_string()).expect("BSA feature");
    let norm_name_with_underscore = bsa.name.to_ascii_uppercase().replace(' ', "_");
    let by_name = super::resolver::find_building_focus(&loaded, &norm_name_with_underscore)
        .expect("find_building_focus by underscore-normalized name");
    assert_eq!(by_name.feature_id, "BSA");

    if let Some(spaced_alias) = bsa.aliases.iter().find(|a| a.contains(' ')) {
        let alias_with_underscore = spaced_alias.to_ascii_uppercase().replace(' ', "_");
        let by_alias = super::resolver::find_building_focus(&loaded, &alias_with_underscore)
            .expect("find_building_focus by underscore-normalized spaced alias");
        assert_eq!(by_alias.feature_id, "BSA");
    }
}

#[test]
fn search_empty_query_behavior_and_poi_floor_ranking() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");

    // Busca vazia sem filtro não deve despejar resultados arbitrários.
    assert!(engine.search("".to_string(), None, 0).is_empty());
    assert!(engine.search("   ".to_string(), None, 1).is_empty());

    let floor_tier = |floor: Option<i32>, active: i32| match floor {
        Some(f) if f == active => 0u8,
        None => 1,
        Some(_) => 2,
    };

    for filter in [PoiType::Toilet, PoiType::Library] {
        let results = engine.search("".to_string(), Some(filter), 1);
        assert!(
            !results.is_empty(),
            "search(\"\", Some({filter:?}), 1) should return results"
        );
        for item in &results {
            let expected_score = match item.feature.floor {
                Some(1) => 80,
                None => 70,
                Some(_) => 50,
            };
            assert_eq!(
                item.score, expected_score,
                "unexpected score for {:?} ({}) on floor {:?}",
                filter, item.feature.id, item.feature.floor
            );
        }
        for pair in results.windows(2) {
            assert!(pair[0].score >= pair[1].score);
            assert!(
                floor_tier(pair[0].feature.floor, 1) <= floor_tier(pair[1].feature.floor, 1),
                "ranking order violated for {filter:?}: {:?} ({:?}) before {:?} ({:?})",
                pair[0].feature.id,
                pair[0].feature.floor,
                pair[1].feature.id,
                pair[1].feature.floor
            );
        }
    }

    // Valida que bibliotecas do andar ativo (1) ficam à frente das demais.
    let libs_floor1 = engine.search("".to_string(), Some(PoiType::Library), 1);
    assert_eq!(libs_floor1[0].feature.floor, Some(1));
}

#[test]
fn list_building_occupancy_distinguishes_all_occupancy_statuses() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");

    // Dia letivo com salas ocupadas e salas sem aula regular no mesmo prédio.
    let bsa_tue = engine
        .list_building_occupancy("BSA".to_string(), "2026-11-17T15:30:00-03:00".to_string())
        .expect("BSA tuesday occupancy");
    assert_eq!(bsa_tue.len(), 20);
    assert!(
        bsa_tue
            .iter()
            .any(|i| matches!(i.status, OccupancyStatus::Occupied { .. })),
        "BSA tuesday 15:30 should have at least one Occupied room"
    );
    assert!(
        bsa_tue
            .iter()
            .any(|i| matches!(i.status, OccupancyStatus::NoRegularClass)),
        "BSA tuesday 15:30 should have at least one NoRegularClass room"
    );

    // Sábado no BSA (cobertura apenas seg-sex) -> todas NoData.
    let bsa_sat = engine
        .list_building_occupancy("BSA".to_string(), "2026-11-21T10:00:00-03:00".to_string())
        .expect("BSA saturday occupancy");
    assert_eq!(bsa_sat.len(), 20);
    assert!(
        bsa_sat
            .iter()
            .all(|i| matches!(i.status, OccupancyStatus::NoData)),
        "BSA saturday should report NoData for all rooms"
    );

    // Feriado oficial (2026-11-20 Consciência Negra) -> todas OutOfTerm.
    let bsa_holiday = engine
        .list_building_occupancy("BSA".to_string(), "2026-11-20T14:00:00-03:00".to_string())
        .expect("BSA holiday occupancy");
    assert_eq!(bsa_holiday.len(), 20);
    assert!(
        bsa_holiday
            .iter()
            .all(|i| matches!(i.status, OccupancyStatus::OutOfTerm)),
        "BSA holiday should report OutOfTerm for all rooms"
    );
}

#[test]
fn lazy_loading_materializes_only_active_campus_and_resolves_cross_campus_on_demand() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");
    assert_eq!(engine.loaded_campus_ids(), vec!["OP_MC"]);

    // list_campuses permanece leve e já enumera os 4 campi sem materializar os demais.
    let summaries = engine.list_campuses();
    let ids: Vec<&str> = summaries.iter().map(|c| c.campus_id.as_str()).collect();
    assert_eq!(ids, vec!["OP_MC", "JM_ICEA", "MA_ICHS", "MA_ICSA"]);
    assert_eq!(engine.loaded_campus_ids(), vec!["OP_MC"]);

    // resolve_meeting com fallback em outro campus carrega sob demanda apenas até encontrar (JM_ICEA).
    match engine.resolve_meeting(
        "ZZZ999".to_string(),
        "11".to_string(),
        2,
        "08:20".to_string(),
        "ICEA".to_string(),
    ) {
        Resolution::BuildingFallback {
            campus_id,
            building_id,
            ..
        } => {
            assert_eq!(campus_id, "JM_ICEA");
            assert_eq!(building_id, "CAMPUS_ICEA");
        }
        other => panic!("Expected BuildingFallback to JM_ICEA, got {other:?}"),
    }
    assert_eq!(engine.loaded_campus_ids(), vec!["OP_MC", "JM_ICEA"]);

    // Trocar campus para MA_ICHS materializa somente esse campus adicional.
    let ichs_summary = engine
        .set_active_campus("MA_ICHS".to_string())
        .expect("switch to MA_ICHS");
    assert_eq!(ichs_summary.campus_id, "MA_ICHS");
    assert_eq!(
        engine.loaded_campus_ids(),
        vec!["OP_MC", "JM_ICEA", "MA_ICHS"]
    );
    let ichs_batch = engine
        .get_render_batch(
            ichs_summary.default_floor,
            Some("2026-11-17T21:15:00-03:00".to_string()),
        )
        .expect("render batch MA_ICHS");
    assert_eq!(ichs_batch.campus_id, "MA_ICHS");
    assert!(!ichs_batch.items.is_empty());

    // Consulta direta de sala em JM_ICEA num motor novo carrega somente JM_ICEA sem tocar Mariana.
    let fresh_engine = CampusMapEngine::new_bundled().expect("fresh bundled engine");
    assert_eq!(fresh_engine.loaded_campus_ids(), vec!["OP_MC"]);
    let jm_occ = fresh_engine
        .get_room_occupancy(
            "ICEA_C103".to_string(),
            "2026-11-16T16:00:00-03:00".to_string(),
        )
        .expect("ICEA_C103 occupancy");
    assert!(matches!(jm_occ, OccupancyStatus::Occupied { .. }));
    assert_eq!(fresh_engine.loaded_campus_ids(), vec!["OP_MC", "JM_ICEA"]);
}

#[test]
fn render_batch_is_idempotent_presorted_and_matches_occupancy() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");
    let ts = "2026-11-17T21:15:00-03:00".to_string();

    let batch_a = engine
        .get_render_batch(1, Some(ts.clone()))
        .expect("first batch");
    let batch_b = engine
        .get_render_batch(1, Some(ts.clone()))
        .expect("second batch");
    assert_eq!(batch_a, batch_b);

    // Verifica pré-ordenação estrita por (layer.z_order(), id).
    for pair in batch_a.items.windows(2) {
        let lhs = (pair[0].layer.z_order(), pair[0].id.as_str());
        let rhs = (pair[1].layer.z_order(), pair[1].id.as_str());
        assert!(lhs <= rhs, "batch order violated: {lhs:?} > {rhs:?}");
    }

    // Verifica paridade exata entre RenderBatch (com parse único) e get_room_occupancy individual.
    let mut checked_rooms = 0usize;
    for item in batch_a.items.iter().filter(|i| i.layer == MapLayer::Room) {
        checked_rooms += 1;
        let expected = engine
            .get_room_occupancy(item.id.clone(), ts.clone())
            .expect("room occupancy");
        match expected {
            OccupancyStatus::Occupied { slot } => {
                assert_eq!(item.occupancy, RenderOccupancyKind::Occupied);
                assert_eq!(item.occupancy_label.as_deref(), Some(slot.label.as_str()));
            }
            OccupancyStatus::NoRegularClass => {
                assert_eq!(item.occupancy, RenderOccupancyKind::NoRegularClass);
            }
            OccupancyStatus::NoData => {
                assert_eq!(item.occupancy, RenderOccupancyKind::NoData);
            }
            OccupancyStatus::OutOfTerm => {
                assert_eq!(item.occupancy, RenderOccupancyKind::OutOfTerm);
            }
        }
    }
    assert!(checked_rooms > 0);

    // Timestamp inválido deve falhar imediatamente antes do loop.
    assert!(engine.get_render_batch(1, Some(String::new())).is_err());
}

#[test]
fn simplify_reduces_external_redundancy_and_preserves_building_and_room_contours() {
    use geo::{Coord, LineString, MultiPolygon, Polygon};

    use super::projection::{ProjectedGeometry, point_to_segment_distance_sq};
    use super::simplify::{MAX_SIMPLIFY_TOLERANCE_M, simplify_geometry_for_layer};

    const { assert!(MAX_SIMPLIFY_TOLERANCE_M <= 0.35) };

    // Polyline extensa em Walkway com pontos duplicados e quase colineares (<= 0.05m).
    let walkway_pts = vec![
        Coord { x: 0.0, y: 0.0 },
        Coord { x: 0.0, y: 0.0 },
        Coord { x: 25.0, y: 0.05 },
        Coord { x: 50.0, y: 0.0 },
        Coord { x: 50.0, y: 0.0001 },
        Coord { x: 75.0, y: 12.0 },
    ];
    let walkway_geom = ProjectedGeometry::Polyline(vec![LineString::new(walkway_pts.clone())]);
    let simplified_walkway = simplify_geometry_for_layer(MapLayer::Walkway, walkway_geom);
    match simplified_walkway {
        ProjectedGeometry::Polyline(lines) => {
            assert_eq!(lines.len(), 1);
            assert!(
                lines[0].0.len() < walkway_pts.len(),
                "expected walkway vertices to be reduced, got {}",
                lines[0].0.len()
            );
            assert_eq!(lines[0].0.first().copied(), Some(Coord { x: 0.0, y: 0.0 }));
            assert_eq!(lines[0].0.last().copied(), Some(Coord { x: 75.0, y: 12.0 }));
        }
        other => panic!("Expected Polyline, got {other:?}"),
    }

    // Polígono em GreenArea mantém anel fechado e distância máxima <= MAX_SIMPLIFY_TOLERANCE_M.
    let green_ring = LineString::new(vec![
        Coord { x: 0.0, y: 0.0 },
        Coord { x: 10.0, y: 0.05 },
        Coord { x: 20.0, y: 0.0 },
        Coord { x: 20.0, y: 20.0 },
        Coord { x: 10.0, y: 20.02 },
        Coord { x: 0.0, y: 20.0 },
        Coord { x: 0.0, y: 0.0 },
    ]);
    let green_poly = ProjectedGeometry::Polygon(MultiPolygon::new(vec![Polygon::new(
        green_ring.clone(),
        vec![],
    )]));
    match simplify_geometry_for_layer(MapLayer::GreenArea, green_poly) {
        ProjectedGeometry::Polygon(mp) => {
            let ext = &mp.0[0].exterior().0;
            assert!(ext.len() < green_ring.0.len());
            assert_eq!(ext.first(), ext.last());
            assert!(ext.len() >= 4);
            for orig in &green_ring.0 {
                let mut best_sq = f64::INFINITY;
                for seg in ext.windows(2) {
                    let d_sq = point_to_segment_distance_sq(
                        orig.x, orig.y, seg[0].x, seg[0].y, seg[1].x, seg[1].y,
                    );
                    best_sq = best_sq.min(d_sq);
                }
                assert!(best_sq.sqrt() <= MAX_SIMPLIFY_TOLERANCE_M + 1e-6);
            }
        }
        other => panic!("Expected Polygon, got {other:?}"),
    }

    // Contornos de Building e Room devem permanecer 100% intactos (mesmos vértices exatos).
    let room_ring = LineString::new(vec![
        Coord { x: 0.0, y: 0.0 },
        Coord { x: 5.0, y: 0.01 },
        Coord { x: 10.0, y: 0.0 },
        Coord { x: 10.0, y: 8.0 },
        Coord { x: 0.0, y: 8.0 },
        Coord { x: 0.0, y: 0.0 },
    ]);
    for preserved_layer in [MapLayer::Building, MapLayer::Room] {
        let geom = ProjectedGeometry::Polygon(MultiPolygon::new(vec![Polygon::new(
            room_ring.clone(),
            vec![],
        )]));
        match simplify_geometry_for_layer(preserved_layer, geom) {
            ProjectedGeometry::Polygon(mp) => {
                assert_eq!(mp.0[0].exterior().0, room_ring.0);
            }
            other => panic!("Expected Polygon for {preserved_layer:?}, got {other:?}"),
        }
    }
}

#[test]
fn search_matches_portuguese_category_aliases() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");

    let lab_results = engine.search("laboratório".to_string(), None, 0);
    assert!(
        lab_results
            .iter()
            .any(|res| res.feature.category.as_deref() == Some("lab")),
        "expected 'laboratório' to match features categorized as 'lab'"
    );

    let dining_results = engine.search("alimentação".to_string(), None, 0);
    assert!(
        dining_results
            .iter()
            .any(|res| res.feature.category.as_deref() == Some("dining")),
        "expected 'alimentação' to match features categorized as 'dining'"
    );

    let classroom_results = engine.search("sala de aula".to_string(), None, 0);
    assert!(
        classroom_results
            .iter()
            .any(|res| res.feature.category.as_deref() == Some("classroom")),
        "expected 'sala de aula' to match features categorized as 'classroom'"
    );

    let sports_results = engine.search("esportes".to_string(), None, 0);
    assert!(
        sports_results.iter().any(|res| matches!(
            res.feature.category.as_deref(),
            Some("sports" | "sports_building" | "soccer" | "beachvolleyball")
        )),
        "expected 'esportes' to match sports categories"
    );
}

// ============================================================================
// Unit tests: projection.rs
// ============================================================================

#[test]
fn projection_local_projector_origin_axes_scaling_and_roundtrip_precision() {
    use super::projection::LocalProjector;

    let origin_lat = -20.398_250;
    let origin_lon = -43.511_420;
    let projector = LocalProjector::new(origin_lat, origin_lon);

    // Origem mapeia exatamente para (0, 0).
    let (ox, oy) = projector.project(origin_lon, origin_lat);
    assert!(ox.abs() < 1e-12);
    assert!(oy.abs() < 1e-12);

    // Inversão de eixo Y (Y-down para Canvas): Norte -> y < 0, Sul -> y > 0; Leste -> x > 0, Oeste -> x < 0.
    let (east_x, north_y) = projector.project(origin_lon + 0.001, origin_lat + 0.001);
    let (west_x, south_y) = projector.project(origin_lon - 0.001, origin_lat - 0.001);
    assert!(east_x > 0.0);
    assert!(north_y < 0.0);
    assert!(west_x < 0.0);
    assert!(south_y > 0.0);
    assert!((east_x + west_x).abs() < 1e-9);
    assert!((north_y + south_y).abs() < 1e-9);

    // Escala longitudinal proporcional a cos(origin_lat): Equador vs 60° (cos 60° = 0.5) vs Polo (cos 90° ~= 0).
    let eq_proj = LocalProjector::new(0.0, 0.0);
    let lat60_proj = LocalProjector::new(60.0, 0.0);
    let pole_proj = LocalProjector::new(90.0, 0.0);

    let (x_eq, y_eq) = eq_proj.project(1.0, 1.0);
    let (x_60, y_60) = lat60_proj.project(1.0, 61.0);
    let (x_pole, y_pole) = pole_proj.project(1.0, 89.0);

    assert!((x_eq - 111_320.0).abs() < 1e-6);
    assert!((y_eq + 110_540.0).abs() < 1e-6);
    assert!((x_60 - x_eq * 0.5).abs() < 1e-6);
    assert!((y_60 - y_eq).abs() < 1e-6);
    assert!(x_pole.abs() < 1e-9, "pole x should collapse near 0");
    assert!((y_pole - 110_540.0).abs() < 1e-6);

    // Round-trip numérico de alta precisão (sub-metro até vários km ao redor da UFOP).
    let cos_lat0 = origin_lat.to_radians().cos();
    for (dlon, dlat) in [
        (0.000_005, -0.000_005),
        (-0.002_500, 0.003_200),
        (0.050_000, -0.040_000),
    ] {
        let lon = origin_lon + dlon;
        let lat = origin_lat + dlat;
        let (x, y) = projector.project(lon, lat);
        let inv_lon = origin_lon + x / (111_320.0 * cos_lat0);
        let inv_lat = origin_lat - y / 110_540.0;
        assert!((inv_lon - lon).abs() < 1e-12);
        assert!((inv_lat - lat).abs() < 1e-12);
    }
}

#[test]
fn projection_ring_polygon_and_geojson_degenerate_inputs() {
    use super::projection::{LocalProjector, ProjectedGeometry, project_geojson_geometry};

    let projector = LocalProjector::new(-20.40, -43.51);
    let pos = |coords: Vec<f64>| geojson::Position::from(coords);

    // Anéis degenerados (< 3 pontos válidos) retornam None.
    assert!(projector.project_ring(&[]).is_none());
    assert!(
        projector
            .project_ring(&[pos(vec![-43.51, -20.40])])
            .is_none()
    );
    assert!(
        projector
            .project_ring(&[pos(vec![-43.51, -20.40]), pos(vec![-43.50, -20.40])])
            .is_none()
    );
    assert!(
        projector
            .project_ring(&[
                pos(vec![-43.51]),
                pos(vec![-43.50, -20.40]),
                pos(vec![-43.50, -20.39]),
                pos(vec![]),
            ])
            .is_none()
    );

    // Anel aberto com 3 vértices é fechado automaticamente; anel já fechado não duplica vértice.
    let open_tri = vec![
        pos(vec![-43.51, -20.40]),
        pos(vec![-43.50, -20.40]),
        pos(vec![-43.50, -20.39]),
    ];
    let closed_ring = projector.project_ring(&open_tri).expect("valid open ring");
    assert_eq!(closed_ring.0.len(), 4);
    assert_eq!(closed_ring.0.first(), closed_ring.0.last());

    let mut already_closed = open_tri.clone();
    already_closed.push(pos(vec![-43.51, -20.40]));
    let kept_ring = projector
        .project_ring(&already_closed)
        .expect("valid closed ring");
    assert_eq!(kept_ring.0.len(), 4);
    assert_eq!(kept_ring.0.first(), kept_ring.0.last());

    // Polígono sem anéis -> None; buraco degenerado é descartado silenciosamente mantendo exterior.
    assert!(projector.project_polygon(&[]).is_none());
    let poly_with_bad_hole = projector
        .project_polygon(&[open_tri.clone(), vec![pos(vec![-43.505, -20.395])]])
        .expect("exterior valid");
    assert!(poly_with_bad_hole.interiors().is_empty());

    // project_geojson_geometry cobre Point, LineString, MultiLineString, Polygon, MultiPolygon e não suportado.
    let bad_point = geojson::Geometry::new(geojson::GeometryValue::Point {
        coordinates: pos(vec![-43.51]),
    });
    assert!(project_geojson_geometry(&bad_point, &projector).is_none());

    let ok_point = geojson::Geometry::new(geojson::GeometryValue::Point {
        coordinates: pos(vec![-43.51, -20.40]),
    });
    assert!(matches!(
        project_geojson_geometry(&ok_point, &projector),
        Some(ProjectedGeometry::Point(_))
    ));

    let short_line = geojson::Geometry::new(geojson::GeometryValue::LineString {
        coordinates: vec![pos(vec![-43.51, -20.40])],
    });
    assert!(project_geojson_geometry(&short_line, &projector).is_none());

    let mixed_multiline = geojson::Geometry::new(geojson::GeometryValue::MultiLineString {
        coordinates: vec![
            vec![pos(vec![-43.51, -20.40])],
            vec![pos(vec![-43.51, -20.40]), pos(vec![-43.50, -20.40])],
        ],
    });
    match project_geojson_geometry(&mixed_multiline, &projector) {
        Some(ProjectedGeometry::Polyline(lines)) => assert_eq!(lines.len(), 1),
        other => panic!("expected single valid polyline, got {other:?}"),
    }

    let empty_multiline = geojson::Geometry::new(geojson::GeometryValue::MultiLineString {
        coordinates: vec![vec![pos(vec![-43.51])]],
    });
    assert!(project_geojson_geometry(&empty_multiline, &projector).is_none());

    let empty_multipoly = geojson::Geometry::new(geojson::GeometryValue::MultiPolygon {
        coordinates: vec![vec![]],
    });
    assert!(project_geojson_geometry(&empty_multipoly, &projector).is_none());

    let unsupported = geojson::Geometry::new(geojson::GeometryValue::MultiPoint {
        coordinates: vec![pos(vec![-43.51, -20.40])],
    });
    assert!(project_geojson_geometry(&unsupported, &projector).is_none());
}

#[test]
fn projection_bounds_area_contains_and_degenerate_geometries() {
    use geo::{Coord, LineString, MultiPolygon, Point, Polygon};

    use super::projection::ProjectedGeometry;

    // Point: bbox colapsada (zero-area), área 0, contains_point sempre false, âncora no próprio ponto.
    let pt = ProjectedGeometry::Point(Point::new(12.5, -7.25));
    let pt_bounds = pt.bounds();
    assert_eq!(pt_bounds.min_x, 12.5);
    assert_eq!(pt_bounds.max_x, 12.5);
    assert_eq!(pt_bounds.min_y, -7.25);
    assert_eq!(pt_bounds.max_y, -7.25);
    assert_eq!(pt.unsigned_area(), 0.0);
    assert!(!pt.contains_point(12.5, -7.25));
    assert_eq!(pt.compute_label_anchor(), (12.5, -7.25));

    // Polyline vazia: bbox zerada e âncora (0, 0).
    let empty_line = ProjectedGeometry::Polyline(vec![]);
    let empty_bounds = empty_line.bounds();
    assert_eq!(
        (
            empty_bounds.min_x,
            empty_bounds.min_y,
            empty_bounds.max_x,
            empty_bounds.max_y
        ),
        (0.0, 0.0, 0.0, 0.0)
    );
    assert_eq!(empty_line.compute_label_anchor(), (0.0, 0.0));

    // Multi-polyline: bbox cobre todas as linhas, âncora é ponto médio da primeira linha.
    let lines = ProjectedGeometry::Polyline(vec![
        LineString::new(vec![
            Coord { x: -10.0, y: 0.0 },
            Coord { x: 5.0, y: 10.0 },
            Coord { x: 20.0, y: 0.0 },
        ]),
        LineString::new(vec![
            Coord { x: 30.0, y: -15.0 },
            Coord { x: 40.0, y: 25.0 },
        ]),
    ]);
    let line_bounds = lines.bounds();
    assert_eq!(line_bounds.min_x, -10.0);
    assert_eq!(line_bounds.min_y, -15.0);
    assert_eq!(line_bounds.max_x, 40.0);
    assert_eq!(line_bounds.max_y, 25.0);
    assert_eq!(lines.unsigned_area(), 0.0);
    assert!(!lines.contains_point(5.0, 10.0));
    assert_eq!(lines.compute_label_anchor(), (5.0, 10.0));

    // MultiPolygon vazio -> bbox zerada e âncora (0, 0).
    let empty_mp = ProjectedGeometry::Polygon(MultiPolygon::new(vec![]));
    let emp_bounds = empty_mp.bounds();
    assert_eq!(
        (
            emp_bounds.min_x,
            emp_bounds.min_y,
            emp_bounds.max_x,
            emp_bounds.max_y
        ),
        (0.0, 0.0, 0.0, 0.0)
    );
    assert_eq!(empty_mp.compute_label_anchor(), (0.0, 0.0));

    // Polígono 20x20 com buraco central 10x10 (área = 400 - 100 = 300) + polígono menor 4x4 distante.
    let big_with_hole = Polygon::new(
        LineString::new(vec![
            Coord { x: 0.0, y: 0.0 },
            Coord { x: 20.0, y: 0.0 },
            Coord { x: 20.0, y: 20.0 },
            Coord { x: 0.0, y: 20.0 },
            Coord { x: 0.0, y: 0.0 },
        ]),
        vec![LineString::new(vec![
            Coord { x: 5.0, y: 5.0 },
            Coord { x: 15.0, y: 5.0 },
            Coord { x: 15.0, y: 15.0 },
            Coord { x: 5.0, y: 15.0 },
            Coord { x: 5.0, y: 5.0 },
        ])],
    );
    let small_poly = Polygon::new(
        LineString::new(vec![
            Coord { x: 100.0, y: 100.0 },
            Coord { x: 104.0, y: 100.0 },
            Coord { x: 104.0, y: 104.0 },
            Coord { x: 100.0, y: 104.0 },
            Coord { x: 100.0, y: 100.0 },
        ]),
        vec![],
    );
    let mp = ProjectedGeometry::Polygon(MultiPolygon::new(vec![small_poly, big_with_hole]));
    assert!((mp.unsigned_area() - 316.0).abs() < 1e-6);
    assert!(mp.contains_point(2.0, 10.0), "inside solid frame");
    assert!(!mp.contains_point(10.0, 10.0), "inside courtyard hole");
    assert!(!mp.contains_point(-5.0, -5.0), "outside bounds");

    // Âncora deve escolher o maior polígono e cair fora do buraco central.
    let (lx, ly) = mp.compute_label_anchor();
    assert!(
        mp.contains_point(lx, ly),
        "label anchor ({lx}, {ly}) must lie inside solid polygon, not hole"
    );
    assert!(lx <= 20.0 && ly <= 20.0, "must pick larger polygon");
}

#[test]
fn projection_point_to_segment_distance_and_polylabel_edge_cases() {
    use geo::{Contains, Coord, LineString, Point, Polygon};

    use super::projection::{
        compute_polylabel, distance_to_polygon_outline, point_to_segment_distance_sq,
    };

    // Segmento degenerado (A == B) retorna distância euclidiana ao ponto.
    assert!((point_to_segment_distance_sq(3.0, 4.0, 0.0, 0.0, 0.0, 0.0) - 25.0).abs() < 1e-12);
    // Clamp antes de A (t = 0) e depois de B (t = 1).
    assert!((point_to_segment_distance_sq(-3.0, 4.0, 0.0, 0.0, 10.0, 0.0) - 25.0).abs() < 1e-12);
    assert!((point_to_segment_distance_sq(13.0, 4.0, 0.0, 0.0, 10.0, 0.0) - 25.0).abs() < 1e-12);
    // Projeção ortogonal no meio do segmento e ponto sobre o segmento.
    assert!((point_to_segment_distance_sq(5.0, 3.0, 0.0, 0.0, 10.0, 0.0) - 9.0).abs() < 1e-12);
    assert!(point_to_segment_distance_sq(5.0, 0.0, 0.0, 0.0, 10.0, 0.0) < 1e-12);

    // Distância à borda de polígono vazio retorna INFINITY.
    let empty_poly = Polygon::new(LineString::new(vec![]), vec![]);
    assert!(distance_to_polygon_outline(0.0, 0.0, &empty_poly).is_infinite());
    assert_eq!(compute_polylabel(&empty_poly, 0.25), (0.0, 0.0));

    // Polígono colapsado (altura zero) retorna ponto médio da bbox sem loop infinito.
    let collapsed = Polygon::new(
        LineString::new(vec![
            Coord { x: 10.0, y: 5.0 },
            Coord { x: 30.0, y: 5.0 },
            Coord { x: 20.0, y: 5.0 },
            Coord { x: 10.0, y: 5.0 },
        ]),
        vec![],
    );
    let (cx, cy) = compute_polylabel(&collapsed, 0.25);
    assert!((cx - 20.0).abs() < 1e-9);
    assert!((cy - 5.0).abs() < 1e-9);

    // Polígono côncavo em formato de L: centro da bbox (15, 15) fica fora, mas polylabel fica dentro.
    let l_shape = Polygon::new(
        LineString::new(vec![
            Coord { x: 0.0, y: 0.0 },
            Coord { x: 20.0, y: 0.0 },
            Coord { x: 20.0, y: 6.0 },
            Coord { x: 6.0, y: 6.0 },
            Coord { x: 6.0, y: 20.0 },
            Coord { x: 0.0, y: 20.0 },
            Coord { x: 0.0, y: 0.0 },
        ]),
        vec![],
    );
    assert!(!l_shape.contains(&Point::new(15.0, 15.0)));
    let (lx, ly) = compute_polylabel(&l_shape, 0.1);
    assert!(
        l_shape.contains(&Point::new(lx, ly)),
        "polylabel ({lx}, {ly}) must lie inside concave L-shape"
    );
    assert!(distance_to_polygon_outline(lx, ly, &l_shape) > 2.5);

    // Polígono minúsculo (< 0.05m) termina de forma determinística dentro da bbox.
    let tiny = Polygon::new(
        LineString::new(vec![
            Coord { x: 1.0, y: 2.0 },
            Coord { x: 1.01, y: 2.0 },
            Coord { x: 1.01, y: 2.01 },
            Coord { x: 1.0, y: 2.01 },
            Coord { x: 1.0, y: 2.0 },
        ]),
        vec![],
    );
    let (tx, ty) = compute_polylabel(&tiny, 0.25);
    assert!((1.0..=1.01).contains(&tx));
    assert!((2.0..=2.01).contains(&ty));
}

// ============================================================================
// Unit tests: simplify.rs
// ============================================================================

#[test]
fn simplify_polyline_edge_cases_zero_one_two_three_and_collinear() {
    use geo::{Coord, LineString};

    use super::projection::ProjectedGeometry;
    use super::simplify::{MAX_SIMPLIFY_TOLERANCE_M, simplify_geometry_for_layer};

    // Polilinhas com 0, 1, 2 pontos e pontos totalmente duplicados são preservadas com segurança.
    for pts in [
        vec![],
        vec![Coord { x: 1.0, y: 2.0 }],
        vec![Coord { x: 0.0, y: 0.0 }, Coord { x: 10.0, y: 0.0 }],
        vec![
            Coord { x: 3.0, y: 3.0 },
            Coord { x: 3.0, y: 3.0 },
            Coord { x: 3.0, y: 3.0 },
        ],
    ] {
        let input = ProjectedGeometry::Polyline(vec![LineString::new(pts.clone())]);
        match simplify_geometry_for_layer(MapLayer::Walkway, input) {
            ProjectedGeometry::Polyline(lines) => {
                assert_eq!(lines.len(), 1);
                assert_eq!(lines[0].0, pts);
            }
            other => panic!("expected Polyline, got {other:?}"),
        }
    }

    // 3 pontos colineares -> reduz para 2 pontos preservando início e fim.
    let collinear = ProjectedGeometry::Polyline(vec![LineString::new(vec![
        Coord { x: 0.0, y: 0.0 },
        Coord { x: 50.0, y: 0.0 },
        Coord { x: 100.0, y: 0.0 },
    ])]);
    match simplify_geometry_for_layer(MapLayer::Walkway, collinear) {
        ProjectedGeometry::Polyline(lines) => {
            assert_eq!(
                lines[0].0,
                vec![Coord { x: 0.0, y: 0.0 }, Coord { x: 100.0, y: 0.0 }]
            );
        }
        other => panic!("expected Polyline, got {other:?}"),
    }

    // Desvio logo abaixo da tolerância (<= MAX_SIMPLIFY_TOLERANCE_M) é removido; logo acima é mantido.
    let below_tol = MAX_SIMPLIFY_TOLERANCE_M - 0.02;
    let above_tol = MAX_SIMPLIFY_TOLERANCE_M + 0.02;

    let subtle_bend = ProjectedGeometry::Polyline(vec![LineString::new(vec![
        Coord { x: 0.0, y: 0.0 },
        Coord {
            x: 50.0,
            y: below_tol,
        },
        Coord { x: 100.0, y: 0.0 },
    ])]);
    match simplify_geometry_for_layer(MapLayer::Walkway, subtle_bend) {
        ProjectedGeometry::Polyline(lines) => assert_eq!(lines[0].0.len(), 2),
        other => panic!("expected Polyline, got {other:?}"),
    }

    let sharp_bend = ProjectedGeometry::Polyline(vec![LineString::new(vec![
        Coord { x: 0.0, y: 0.0 },
        Coord {
            x: 50.0,
            y: above_tol,
        },
        Coord { x: 100.0, y: 0.0 },
    ])]);
    match simplify_geometry_for_layer(MapLayer::Walkway, sharp_bend) {
        ProjectedGeometry::Polyline(lines) => {
            assert_eq!(lines[0].0.len(), 3);
            assert_eq!(lines[0].0[0], Coord { x: 0.0, y: 0.0 });
            assert_eq!(lines[0].0[2], Coord { x: 100.0, y: 0.0 });
        }
        other => panic!("expected Polyline, got {other:?}"),
    }
}

#[test]
fn simplify_polygon_rings_holes_and_degenerate_shapes() {
    use geo::{Coord, LineString, MultiPolygon, Polygon};

    use super::projection::ProjectedGeometry;
    use super::simplify::simplify_geometry_for_layer;

    // Triângulo mínimo (3 vértices + fechamento) permanece fechado com 4 coords.
    let triangle = Polygon::new(
        LineString::new(vec![
            Coord { x: 0.0, y: 0.0 },
            Coord { x: 10.0, y: 0.0 },
            Coord { x: 5.0, y: 8.0 },
            Coord { x: 0.0, y: 0.0 },
        ]),
        vec![],
    );
    match simplify_geometry_for_layer(
        MapLayer::CampusGround,
        ProjectedGeometry::Polygon(MultiPolygon::new(vec![triangle])),
    ) {
        ProjectedGeometry::Polygon(mp) => {
            let ext = &mp.0[0].exterior().0;
            assert_eq!(ext.len(), 4);
            assert_eq!(ext.first(), ext.last());
        }
        other => panic!("expected Polygon, got {other:?}"),
    }

    // Anel degenerado (< 3 pontos distintos) retorna sem panic.
    let degenerate = Polygon::new(
        LineString::new(vec![
            Coord { x: 0.0, y: 0.0 },
            Coord { x: 1.0, y: 0.0 },
            Coord { x: 0.0, y: 0.0 },
        ]),
        vec![],
    );
    match simplify_geometry_for_layer(
        MapLayer::GreenArea,
        ProjectedGeometry::Polygon(MultiPolygon::new(vec![degenerate.clone()])),
    ) {
        ProjectedGeometry::Polygon(mp) => {
            assert_eq!(mp.0[0].exterior().0, degenerate.exterior().0);
        }
        other => panic!("expected Polygon, got {other:?}"),
    }

    // Polígono com pontos colineares no exterior E no buraco interno: ambos simplificam mantendo fechamento.
    let exterior = LineString::new(vec![
        Coord { x: 0.0, y: 0.0 },
        Coord { x: 25.0, y: 0.0 },
        Coord { x: 50.0, y: 0.0 },
        Coord { x: 50.0, y: 25.0 },
        Coord { x: 50.0, y: 50.0 },
        Coord { x: 25.0, y: 50.0 },
        Coord { x: 0.0, y: 50.0 },
        Coord { x: 0.0, y: 25.0 },
        Coord {
            x: 0.0001,
            y: 0.0001,
        },
    ]);
    let hole = LineString::new(vec![
        Coord { x: 10.0, y: 10.0 },
        Coord { x: 20.0, y: 10.0 },
        Coord { x: 30.0, y: 10.0 },
        Coord { x: 30.0, y: 30.0 },
        Coord { x: 20.0, y: 30.05 },
        Coord { x: 10.0, y: 30.0 },
        Coord { x: 10.0, y: 10.0 },
    ]);
    let poly_with_hole = Polygon::new(exterior, vec![hole]);

    match simplify_geometry_for_layer(
        MapLayer::GreenArea,
        ProjectedGeometry::Polygon(MultiPolygon::new(vec![poly_with_hole])),
    ) {
        ProjectedGeometry::Polygon(mp) => {
            let ext = &mp.0[0].exterior().0;
            assert_eq!(
                ext.len(),
                5,
                "rectangle with midpoints should simplify to 4 corners + close"
            );
            assert_eq!(ext.first(), ext.last());

            let inner = &mp.0[0].interiors()[0].0;
            assert_eq!(
                inner.len(),
                5,
                "hole with collinear/near-collinear midpoints should simplify"
            );
            assert_eq!(inner.first(), inner.last());
        }
        other => panic!("expected Polygon, got {other:?}"),
    }

    // Anel colinear de 4 vértices onde RDP reduziria para < 3 vértices aciona fallback seguro (>= 4 coords).
    let flat_ring = Polygon::new(
        LineString::new(vec![
            Coord { x: 0.0, y: 0.0 },
            Coord { x: 5.0, y: 0.0 },
            Coord { x: 10.0, y: 0.0 },
            Coord { x: 15.0, y: 0.0 },
            Coord { x: 0.0, y: 0.0 },
        ]),
        vec![],
    );
    match simplify_geometry_for_layer(
        MapLayer::CampusGround,
        ProjectedGeometry::Polygon(MultiPolygon::new(vec![flat_ring])),
    ) {
        ProjectedGeometry::Polygon(mp) => {
            let ext = &mp.0[0].exterior().0;
            assert!(ext.len() >= 4);
            assert_eq!(ext.first(), ext.last());
        }
        other => panic!("expected Polygon, got {other:?}"),
    }
}

#[test]
fn simplify_layer_filtering_preserves_non_external_layers_and_points() {
    use geo::{Coord, LineString, Point};

    use super::projection::ProjectedGeometry;
    use super::simplify::simplify_geometry_for_layer;

    let redundant_line = vec![
        Coord { x: 0.0, y: 0.0 },
        Coord { x: 5.0, y: 0.0 },
        Coord { x: 10.0, y: 0.0 },
    ];

    // Camadas que NÃO devem ser simplificadas mantêm vértices idênticos.
    for untouched_layer in [
        MapLayer::CampusZone,
        MapLayer::Parking,
        MapLayer::Sports,
        MapLayer::Building,
        MapLayer::Room,
        MapLayer::Poi,
    ] {
        let geom = ProjectedGeometry::Polyline(vec![LineString::new(redundant_line.clone())]);
        match simplify_geometry_for_layer(untouched_layer, geom) {
            ProjectedGeometry::Polyline(lines) => assert_eq!(lines[0].0, redundant_line),
            other => panic!("expected Polyline for {untouched_layer:?}, got {other:?}"),
        }
    }

    // Pontos permanecem intactos mesmo em camadas simplificáveis.
    for simplified_layer in [
        MapLayer::CampusGround,
        MapLayer::GreenArea,
        MapLayer::Walkway,
        MapLayer::BusRoute,
    ] {
        let pt = ProjectedGeometry::Point(Point::new(42.0, -17.5));
        match simplify_geometry_for_layer(simplified_layer, pt) {
            ProjectedGeometry::Point(out) => assert_eq!((out.x(), out.y()), (42.0, -17.5)),
            other => panic!("expected Point, got {other:?}"),
        }
    }
}

// ============================================================================
// Unit tests: occupancy.rs
// ============================================================================

#[test]
fn occupancy_parse_hhmm_and_section_token_normalization() {
    use super::occupancy::{normalize_single_section, parse_hhmm_to_minutes};

    assert_eq!(parse_hhmm_to_minutes("00:00"), Some(0));
    assert_eq!(parse_hhmm_to_minutes("23:59"), Some(1439));
    assert_eq!(parse_hhmm_to_minutes(" 08 : 20 "), Some(500));
    assert_eq!(parse_hhmm_to_minutes("24:00"), None);
    assert_eq!(parse_hhmm_to_minutes("12:60"), None);
    assert_eq!(parse_hhmm_to_minutes("-1:00"), None);
    assert_eq!(parse_hhmm_to_minutes("08:00:00"), None);
    assert_eq!(parse_hhmm_to_minutes(""), None);
    assert_eq!(parse_hhmm_to_minutes("abc"), None);

    assert_eq!(normalize_single_section("06"), "6");
    assert_eq!(normalize_single_section("00"), "0");
    assert_eq!(normalize_single_section("T21"), "21");
    assert_eq!(normalize_single_section("Turma 04"), "4");
    assert_eq!(normalize_single_section("Turma T09"), "9");
    assert_eq!(normalize_single_section("  "), "");
    assert_eq!(normalize_single_section("ab"), "AB");

    // Expansão de separadores, faixas e proteção contra faixa invertida/muito grande (> 30).
    assert_eq!(
        expand_section_tokens(&["21/22".into(), "T06|07".into(), "41 a 43".into()]),
        vec!["21", "22", "6", "7", "41", "42", "43"]
    );
    assert_eq!(
        expand_section_tokens(&["31A33".into(), "01, 02; 03".into()]),
        vec!["31", "32", "33", "1", "2", "3"]
    );
    // Faixa invertida ou > 30 não expande em dezenas de números.
    let reversed = expand_section_tokens(&["44 a 41".into()]);
    assert!(!reversed.contains(&"42".to_string()));
    let too_wide = expand_section_tokens(&["1 a 50".into()]);
    assert!(too_wide.len() < 10);
}

#[test]
fn occupancy_brt_boundaries_start_end_and_contiguous_transitions() {
    use super::occupancy::OccupancyIndex;

    let json = r#"{
        "term": "2026/2",
        "term_start": "2026-08-24",
        "term_end": "2026-12-23",
        "holidays": [],
        "coverage": {
            "BLOCO_A": { "campus_id": "OP_MC", "covered_weekdays": [1, 2, 3, 4, 5] }
        },
        "slots": [
            {
                "campus_id": "OP_MC",
                "building_id": "BLOCO_A",
                "room_id": "BLOCO_A_101",
                "room_code": "101",
                "weekday": 1,
                "start": "08:20",
                "end": "10:00",
                "kind": "class",
                "courses": [{ "code": "MAT101", "sections": ["1"] }],
                "label": "MAT101"
            },
            {
                "campus_id": "OP_MC",
                "building_id": "BLOCO_A",
                "room_id": "BLOCO_A_101",
                "room_code": "101",
                "weekday": 1,
                "start": "10:00",
                "end": "11:40",
                "kind": "class",
                "courses": [{ "code": "FIS102", "sections": ["1"] }],
                "label": "FIS102"
            }
        ]
    }"#;
    let index = OccupancyIndex::from_json(json).expect("valid occupancy json");

    // 1 min antes do início -> livre.
    assert_eq!(
        index
            .get_room_occupancy(
                "BLOCO_A_101",
                Some("BLOCO_A"),
                true,
                "2026-08-31T08:19:00-03:00"
            )
            .unwrap(),
        OccupancyStatus::NoRegularClass
    );
    // Exatamente no minuto de início (inclusivo) -> MAT101.
    match index
        .get_room_occupancy(
            "BLOCO_A_101",
            Some("BLOCO_A"),
            true,
            "2026-08-31T08:20:00-03:00",
        )
        .unwrap()
    {
        OccupancyStatus::Occupied { slot } => assert_eq!(slot.label, "MAT101"),
        other => panic!("expected MAT101 at exact start minute, got {other:?}"),
    }
    // 1 min antes do término -> ainda MAT101.
    match index
        .get_room_occupancy(
            "BLOCO_A_101",
            Some("BLOCO_A"),
            true,
            "2026-08-31T09:59:59-03:00",
        )
        .unwrap()
    {
        OccupancyStatus::Occupied { slot } => assert_eq!(slot.label, "MAT101"),
        other => panic!("expected MAT101 at 09:59, got {other:?}"),
    }
    // Transição contígua exata às 10:00 (término exclusivo de MAT101 / início inclusivo de FIS102).
    match index
        .get_room_occupancy(
            "BLOCO_A_101",
            Some("BLOCO_A"),
            true,
            "2026-08-31T10:00:00-03:00",
        )
        .unwrap()
    {
        OccupancyStatus::Occupied { slot } => assert_eq!(slot.label, "FIS102"),
        other => panic!("expected FIS102 at contiguous handoff 10:00, got {other:?}"),
    }
    // Exatamente no minuto de término da última aula (exclusivo) -> livre.
    assert_eq!(
        index
            .get_room_occupancy(
                "BLOCO_A_101",
                Some("BLOCO_A"),
                true,
                "2026-08-31T11:40:00-03:00"
            )
            .unwrap(),
        OccupancyStatus::NoRegularClass
    );
}

#[test]
fn occupancy_utc_to_brt_midnight_rollover_and_timestamp_formats() {
    use chrono::NaiveDate;

    use super::occupancy::OccupancyIndex;

    // Virada de dia UTC -> BRT (UTC-3): terça 01:30Z corresponde a segunda 22:30 BRT.
    let (d1, w1, m1) =
        OccupancyIndex::parse_timestamp_sao_paulo("2026-09-01T01:30:00Z").expect("valid utc");
    assert_eq!(d1, NaiveDate::from_ymd_opt(2026, 8, 31).unwrap());
    assert_eq!(w1, 1); // Segunda-feira
    assert_eq!(m1, 22 * 60 + 30);

    // 02:59Z ainda é 23:59 BRT do dia anterior; 03:00Z vira 00:00 BRT do novo dia.
    let (d_prev, w_prev, m_prev) =
        OccupancyIndex::parse_timestamp_sao_paulo("2026-09-01T02:59:00Z").expect("valid utc");
    assert_eq!(d_prev, NaiveDate::from_ymd_opt(2026, 8, 31).unwrap());
    assert_eq!(w_prev, 1);
    assert_eq!(m_prev, 23 * 60 + 59);

    let (d_next, w_next, m_next) =
        OccupancyIndex::parse_timestamp_sao_paulo("2026-09-01T03:00:00Z").expect("valid utc");
    assert_eq!(d_next, NaiveDate::from_ymd_opt(2026, 9, 1).unwrap());
    assert_eq!(w_next, 2); // Terça-feira
    assert_eq!(m_next, 0);

    // Epoch em segundos e milissegundos equivalem ao mesmo instante BRT.
    // 2026-09-01T01:30:00Z == 1788226200 segundos.
    let from_sec = OccupancyIndex::parse_timestamp_sao_paulo("1788226200").expect("epoch sec");
    let from_ms = OccupancyIndex::parse_timestamp_sao_paulo("1788226200000").expect("epoch ms");
    assert_eq!(from_sec, (d1, w1, m1));
    assert_eq!(from_ms, (d1, w1, m1));

    // Formatos ISO locais sem offset (espaço, sem segundos, com fração) assumem America/Sao_Paulo.
    let local_min = OccupancyIndex::parse_timestamp_sao_paulo("2026-08-31T22:30").unwrap();
    let local_space = OccupancyIndex::parse_timestamp_sao_paulo("2026-08-31 22:30:00").unwrap();
    let local_frac = OccupancyIndex::parse_timestamp_sao_paulo("2026-08-31T22:30:00.750").unwrap();
    assert_eq!(local_min, (d1, w1, m1));
    assert_eq!(local_space, (d1, w1, m1));
    assert_eq!(local_frac, (d1, w1, m1));

    // Aula noturna de segunda 22:00..23:30 deve constar ocupada em 2026-09-01T01:30:00Z.
    let json = r#"{
        "term": "2026/2",
        "term_start": "2026-08-24",
        "term_end": "2026-12-23",
        "coverage": { "NOTURNO": { "campus_id": "OP_MC", "covered_weekdays": [1] } },
        "slots": [{
            "campus_id": "OP_MC",
            "building_id": "NOTURNO",
            "room_id": "NOTURNO_01",
            "room_code": "01",
            "weekday": 1,
            "start": "22:00",
            "end": "23:30",
            "label": "DIR301"
        }]
    }"#;
    let index = OccupancyIndex::from_json(json).unwrap();
    match index
        .get_room_occupancy("NOTURNO_01", Some("NOTURNO"), true, "2026-09-01T01:30:00Z")
        .unwrap()
    {
        OccupancyStatus::Occupied { slot } => assert_eq!(slot.label, "DIR301"),
        other => panic!("expected Monday night class during UTC rollover, got {other:?}"),
    }

    // Entradas inválidas retornam erro.
    assert!(OccupancyIndex::parse_timestamp_sao_paulo("").is_err());
    assert!(OccupancyIndex::parse_timestamp_sao_paulo("   ").is_err());
    assert!(OccupancyIndex::parse_timestamp_sao_paulo("nao-e-data").is_err());
    assert!(OccupancyIndex::parse_timestamp_sao_paulo("999999999999999999").is_err());
}

#[test]
fn occupancy_weekends_holidays_term_bounds_overlapping_slots_and_inference() {
    use super::occupancy::OccupancyIndex;

    // Slots fora de ordem cronológica e com sobreposição na mesma sala + prédio com prefixo composto.
    let json = r#"{
        "term": "2026/2",
        "term_start": "2026-08-24",
        "term_end": "2026-12-23",
        "holidays": ["2026-09-15"],
        "coverage": {
            "EM": { "campus_id": "OP_MC", "covered_weekdays": [1, 2, 3, 4, 5] },
            "EM_ANEXO": { "campus_id": "OP_MC", "covered_weekdays": [1, 2, 3, 4, 5, 6] }
        },
        "slots": [
            {
                "campus_id": "OP_MC",
                "building_id": "EM_ANEXO",
                "room_id": "EM_ANEXO_201",
                "room_code": "201",
                "weekday": 1,
                "start": "09:00",
                "end": "11:00",
                "label": "SLOT_B"
            },
            {
                "campus_id": "OP_MC",
                "building_id": "EM_ANEXO",
                "room_id": "EM_ANEXO_201",
                "room_code": "201",
                "weekday": 1,
                "start": "08:00",
                "end": "10:00",
                "label": "SLOT_A"
            },
            {
                "campus_id": "OP_MC",
                "building_id": "EM_ANEXO",
                "room_id": "EM_ANEXO_201",
                "room_code": "201",
                "weekday": 1,
                "start": "99:99",
                "end": "10:00",
                "label": "INVALID_IGNORED"
            }
        ]
    }"#;
    let index = OccupancyIndex::from_json(json).expect("valid json");

    // Limites exatos do semestre (2026-08-24 inclusivo e 2026-12-23 inclusivo).
    assert_eq!(
        index
            .get_room_occupancy("EM_ANEXO_201", None, true, "2026-08-23T09:00:00-03:00")
            .unwrap(),
        OccupancyStatus::OutOfTerm
    );
    assert!(matches!(
        index
            .get_room_occupancy("EM_ANEXO_201", None, true, "2026-08-24T09:00:00-03:00")
            .unwrap(),
        OccupancyStatus::Occupied { .. }
    ));
    assert_eq!(
        index
            .get_room_occupancy("EM_ANEXO_201", None, true, "2026-12-23T09:00:00-03:00")
            .unwrap(),
        OccupancyStatus::NoRegularClass
    );
    assert_eq!(
        index
            .get_room_occupancy("EM_ANEXO_201", None, true, "2026-12-24T09:00:00-03:00")
            .unwrap(),
        OccupancyStatus::OutOfTerm
    );

    // Domingo (weekday 7), feriado customizado (2026-09-15) e feriado oficial 2026/2 (2026-09-07) -> OutOfTerm.
    for out_ts in [
        "2026-08-30T10:00:00-03:00", // Domingo
        "2026-09-15T09:00:00-03:00", // Feriado customizado
        "2026-09-07T09:00:00-03:00", // 7 de setembro oficial 2026/2
    ] {
        assert_eq!(
            index
                .get_room_occupancy("EM_ANEXO_201", None, true, out_ts)
                .unwrap(),
            OccupancyStatus::OutOfTerm,
            "expected OutOfTerm for {out_ts}"
        );
    }

    // Sábado: EM (coberto seg-sex) -> NoData; EM_ANEXO (coberto seg-sab) -> NoRegularClass.
    assert_eq!(
        index
            .get_room_occupancy("EM_101", Some("EM"), true, "2026-08-29T10:00:00-03:00")
            .unwrap(),
        OccupancyStatus::NoData
    );
    assert_eq!(
        index
            .get_room_occupancy("EM_ANEXO_201", None, true, "2026-08-29T10:00:00-03:00")
            .unwrap(),
        OccupancyStatus::NoRegularClass
    );

    // Sobreposição simultânea (08:00-10:00 SLOT_A e 09:00-11:00 SLOT_B):
    // como slots são ordenados por start_min, às 09:30 vence SLOT_A deterministicamente; às 10:00 vence SLOT_B.
    match index
        .get_room_occupancy("EM_ANEXO_201", None, true, "2026-08-31T09:30:00-03:00")
        .unwrap()
    {
        OccupancyStatus::Occupied { slot } => assert_eq!(slot.label, "SLOT_A"),
        other => panic!("expected SLOT_A at overlap 09:30, got {other:?}"),
    }
    match index
        .get_room_occupancy("EM_ANEXO_201", None, true, "2026-08-31T10:00:00-03:00")
        .unwrap()
    {
        OccupancyStatus::Occupied { slot } => assert_eq!(slot.label, "SLOT_B"),
        other => panic!("expected SLOT_B after SLOT_A ends at 10:00, got {other:?}"),
    }

    // Inferência de prédio prefere o prefixo mais longo conhecido (EM_ANEXO sobre EM).
    assert_eq!(index.infer_building_id("EM_ANEXO_201", None), "EM_ANEXO");
    assert_eq!(index.infer_building_id("em_anexo_999", None), "EM_ANEXO");
    assert_eq!(index.infer_building_id("EM_101", None), "EM");
    assert_eq!(index.infer_building_id("QUALQUER_1", Some("  em ")), "EM");
    assert_eq!(index.campus_for_building("em_anexo"), Some("OP_MC"));
    assert_eq!(index.campus_for_building(""), None);
    assert_eq!(
        index.campus_for_room_or_building("EM_ANEXO_201"),
        Some("OP_MC")
    );
    assert_eq!(index.campus_for_room_or_building(""), None);

    // Sala inexistente no mapa e desconhecida na grade -> NoData; prédio sem cobertura -> NoData.
    assert_eq!(
        index
            .get_room_occupancy(
                "EM_ANEXO_FANTASMA",
                None,
                false,
                "2026-08-31T09:00:00-03:00"
            )
            .unwrap(),
        OccupancyStatus::NoData
    );
    assert_eq!(
        index
            .get_room_occupancy("SEM_COBERTURA_01", None, true, "2026-08-31T09:00:00-03:00")
            .unwrap(),
        OccupancyStatus::NoData
    );

    // JSON/datas inválidos retornam erro; term diferente de 2026/2 não injeta feriados 2026/2.
    assert!(OccupancyIndex::from_json("{invalid").is_err());
    assert!(OccupancyIndex::from_json(r#"{"term_start":"bad","term_end":"2026-12-23"}"#).is_err());
    assert!(OccupancyIndex::from_json(r#"{"term_start":"2026-08-24","term_end":"bad"}"#).is_err());

    let other_term = OccupancyIndex::from_json(
        r#"{
            "term": "2027/1",
            "term_start": "2026-08-24",
            "term_end": "2026-12-23",
            "coverage": { "EM": { "campus_id": "OP_MC", "covered_weekdays": [1] } }
        }"#,
    )
    .unwrap();
    assert_eq!(
        other_term
            .get_room_occupancy("EM_101", Some("EM"), true, "2026-09-07T09:00:00-03:00")
            .unwrap(),
        OccupancyStatus::NoRegularClass
    );
}

// ============================================================================
// Unit tests: resolver.rs
// ============================================================================

#[test]
fn resolver_normalize_lookup_key_accents_punctuation_and_whitespace() {
    use super::resolver::normalize_lookup_key;

    assert_eq!(normalize_lookup_key(""), "");
    assert_eq!(normalize_lookup_key("   \t\n  "), "");
    assert_eq!(normalize_lookup_key("---___///...,,,"), "");
    assert_eq!(
        normalize_lookup_key("  Pavilhão de Aulas / Bloco-B, Sala_101.2  "),
        "PAVILHAO DE AULAS BLOCO B SALA 101 2"
    );
    assert_eq!(
        normalize_lookup_key("áàâãä éèêë íìîï óòôõö úùûü ç ñ"),
        "AAAAA EEEE IIII OOOOO UUUU C N"
    );
    assert_eq!(
        normalize_lookup_key("ÁÀÂÃÄ ÉÈÊË ÍÌÎÏ ÓÒÔÕÖ ÚÙÛÜ Ç Ñ"),
        "AAAAA EEEE IIII OOOOO UUUU C N"
    );
}

#[test]
fn resolver_focus_for_bounds_min_span_expansion_and_preservation() {
    use super::resolver::focus_for_bounds;
    use super::types::Rect2D;

    // Bounds menores que 16x16 (inclusive ponto colapsado) são expandidos simetricamente para 16x16.
    let collapsed = focus_for_bounds(
        "OP_MC",
        "POI_1",
        0,
        Rect2D {
            min_x: 10.0,
            min_y: 20.0,
            max_x: 10.0,
            max_y: 20.0,
        },
    );
    assert_eq!(collapsed.bounds.min_x, 2.0);
    assert_eq!(collapsed.bounds.max_x, 18.0);
    assert_eq!(collapsed.bounds.min_y, 12.0);
    assert_eq!(collapsed.bounds.max_y, 28.0);

    // Se largura OU altura já for >= 16m, preserva bounds originais intactos.
    let wide_corridor = Rect2D {
        min_x: 0.0,
        min_y: 0.0,
        max_x: 24.0,
        max_y: 4.0,
    };
    let wide_focus = focus_for_bounds("OP_MC", "CORREDOR", 1, wide_corridor);
    assert_eq!(wide_focus.bounds, wide_corridor);

    let tall_corridor = Rect2D {
        min_x: 0.0,
        min_y: 0.0,
        max_x: 4.0,
        max_y: 24.0,
    };
    let tall_focus = focus_for_bounds("OP_MC", "ESCADA", 2, tall_corridor);
    assert_eq!(tall_focus.bounds, tall_corridor);
}

#[test]
fn resolver_find_matching_slot_tiebreakers_and_ambiguity() {
    use super::occupancy::OccupancyIndex;
    use super::resolver::find_matching_slot_for_meeting;

    let json = r#"{
        "term": "2026/2",
        "term_start": "2026-08-24",
        "term_end": "2026-12-23",
        "coverage": {
            "B1": { "campus_id": "OP_MC", "covered_weekdays": [1, 2, 3, 4, 5] }
        },
        "slots": [
            {
                "campus_id": "OP_MC",
                "building_id": "B1",
                "room_id": "B1_ONGOING",
                "room_code": "ONGOING",
                "weekday": 1,
                "start": "08:00",
                "end": "10:00",
                "courses": [{ "code": "BCC201", "sections": ["1"] }],
                "label": "BCC201"
            },
            {
                "campus_id": "OP_MC",
                "building_id": "B1",
                "room_id": "B1_EXACT",
                "room_code": "EXACT",
                "weekday": 1,
                "start": "09:00",
                "end": "11:00",
                "courses": [{ "code": "BCC201", "sections": ["1"] }],
                "label": "BCC201"
            },
            {
                "campus_id": "OP_MC",
                "building_id": "B1",
                "room_id": "B1_WILDCARD",
                "room_code": "WILD",
                "weekday": 2,
                "start": "10:00",
                "end": "12:00",
                "courses": [{ "code": "BCC202", "sections": [] }],
                "label": "BCC202"
            },
            {
                "campus_id": "OP_MC",
                "building_id": "B1",
                "room_id": "B1_GROUPED",
                "room_code": "GRP",
                "weekday": 2,
                "start": "10:00",
                "end": "12:00",
                "courses": [{ "code": "BCC202", "sections": ["21/22", "41 a 43"] }],
                "label": "BCC202"
            },
            {
                "campus_id": "OP_MC",
                "building_id": "B1",
                "room_id": "B1_SAME",
                "room_code": "SAME",
                "weekday": 3,
                "start": "14:00",
                "end": "16:00",
                "courses": [{ "code": "BCC203", "sections": ["11"] }],
                "label": "BCC203-11"
            },
            {
                "campus_id": "OP_MC",
                "building_id": "B1",
                "room_id": "B1_SAME",
                "room_code": "SAME",
                "weekday": 3,
                "start": "14:00",
                "end": "16:00",
                "courses": [{ "code": "BCC203", "sections": ["12"] }],
                "label": "BCC203-12"
            },
            {
                "campus_id": "OP_MC",
                "building_id": "B1",
                "room_id": "B1_CONFLICT_A",
                "room_code": "CA",
                "weekday": 4,
                "start": "14:00",
                "end": "16:00",
                "courses": [{ "code": "BCC204", "sections": ["11"] }],
                "label": "BCC204-11"
            },
            {
                "campus_id": "OP_MC",
                "building_id": "B1",
                "room_id": "B1_CONFLICT_B",
                "room_code": "CB",
                "weekday": 4,
                "start": "14:00",
                "end": "16:00",
                "courses": [{ "code": "BCC204", "sections": ["12"] }],
                "label": "BCC204-12"
            }
        ]
    }"#;
    let index = OccupancyIndex::from_json(json).expect("valid json");

    // 1. Horário exato (09:00) tem prioridade sobre slot em andamento (08:00..10:00).
    let exact = find_matching_slot_for_meeting(&index, " bcc201 ", "T01", 1, "09:00")
        .expect("exact start_time wins");
    assert_eq!(exact.raw.room_id, "B1_EXACT");

    // 2. Sem início exato às 08:30, casa slot em andamento (08:00..10:00).
    let mid =
        find_matching_slot_for_meeting(&index, "BCC201", "1", 1, "08:30").expect("mid-slot match");
    assert_eq!(mid.raw.room_id, "B1_ONGOING");

    // 3. Correspondência explícita de turma agrupada ("42" em "41 a 43") vence slot sem turma (wildcard).
    let explicit = find_matching_slot_for_meeting(&index, "BCC202", "42", 2, "10:00")
        .expect("grouped section match");
    assert_eq!(explicit.raw.room_id, "B1_GROUPED");

    // 4. Turma não listada explicitamente cai no slot wildcard (sections vazio).
    let wildcard = find_matching_slot_for_meeting(&index, "BCC202", "99", 2, "10:00")
        .expect("wildcard fallback");
    assert_eq!(wildcard.raw.room_id, "B1_WILDCARD");

    // 5. Sem turma informada: todas as candidatas na MESMA sala -> resolve; salas DIFERENTES -> None (não chuta).
    let unanimous = find_matching_slot_for_meeting(&index, "BCC203", "", 3, "14:00")
        .expect("unanimous room resolves without section");
    assert_eq!(unanimous.raw.room_id, "B1_SAME");

    assert!(
        find_matching_slot_for_meeting(&index, "BCC204", "", 4, "14:00").is_none(),
        "ambiguous rooms without section must not guess"
    );

    // 6. Entradas vazias/inválidas retornam None.
    assert!(find_matching_slot_for_meeting(&index, "   ", "1", 1, "09:00").is_none());
    assert!(find_matching_slot_for_meeting(&index, "BCC201", "1", 1, "99:99").is_none());
    assert!(find_matching_slot_for_meeting(&index, "INEXISTENTE", "1", 1, "09:00").is_none());
}

#[test]
fn resolver_deterministic_layer_priority_and_building_fallback_conflicts() {
    use geo::Point;

    use super::occupancy::OccupancyIndex;
    use super::overlay::{LoadedCampus, LoadedFeature};
    use super::projection::{LocalProjector, ProjectedGeometry};
    use super::resolver::{MeetingResolver, find_building_focus, find_feature_focus};
    use super::types::{CampusMapSummary, FeatureInfo, FloorLabel, Rect2D};

    let make_feature = |id: &str,
                        layer: MapLayer,
                        code: Option<&str>,
                        name: &str,
                        aliases: Vec<&str>,
                        floor: Option<i32>,
                        bounds: Rect2D|
     -> LoadedFeature {
        LoadedFeature {
            info: FeatureInfo {
                id: id.to_string(),
                campus_id: "TEST_CAMPUS".to_string(),
                layer,
                code: code.map(str::to_string),
                name: name.to_string(),
                category: None,
                building_id: if layer == MapLayer::Room {
                    Some("BLOCO_PRINCIPAL".to_string())
                } else {
                    None
                },
                parent_id: None,
                floor,
                available_floors: vec![0, 1],
                floor_labels: vec![],
                default_floor: Some(0),
                poi_type: None,
                indoor_status: IndoorStatus::Floorplan,
                is_mock: false,
                aliases: aliases.into_iter().map(str::to_string).collect(),
                departments: vec![],
                notes: None,
                min_zoom: 1.0,
                bounds,
                label_x: bounds.min_x,
                label_y: bounds.min_y,
            },
            geometry: ProjectedGeometry::Point(Point::new(
                f64::from(bounds.min_x),
                f64::from(bounds.min_y),
            )),
            area_m2: 0.0,
        }
    };

    let campus = LoadedCampus {
        summary: CampusMapSummary {
            campus_id: "TEST_CAMPUS".to_string(),
            name: "Campus Teste".to_string(),
            city: "Ouro Preto".to_string(),
            default_floor: 0,
            available_floors: vec![0, 1],
            floor_labels: vec![
                FloorLabel {
                    floor: 0,
                    label: "Térreo".to_string(),
                },
                FloorLabel {
                    floor: 1,
                    label: "2º Pav".to_string(),
                },
            ],
            bounds: Rect2D {
                min_x: 0.0,
                min_y: 0.0,
                max_x: 200.0,
                max_y: 200.0,
            },
            attribution: "Test".to_string(),
        },
        projector: LocalProjector::new(-20.4, -43.5),
        features: vec![
            // CampusGround e CampusZone aparecem ANTES de Building para provar prioridade determinística de camada.
            make_feature(
                "ZONA_COMPARTILHADA",
                MapLayer::CampusGround,
                Some("PAV"),
                "Pavilhão Central",
                vec!["Pavilhão"],
                None,
                Rect2D {
                    min_x: 0.0,
                    min_y: 0.0,
                    max_x: 100.0,
                    max_y: 100.0,
                },
            ),
            make_feature(
                "ZONA_ACADEMICA",
                MapLayer::CampusZone,
                Some("PAV"),
                "Pavilhão Central",
                vec!["Setor A"],
                None,
                Rect2D {
                    min_x: 10.0,
                    min_y: 10.0,
                    max_x: 60.0,
                    max_y: 60.0,
                },
            ),
            make_feature(
                "BLOCO_PRINCIPAL",
                MapLayer::Building,
                Some("PAV"),
                "Pavilhão Central",
                vec!["Prédio Principal"],
                None,
                Rect2D {
                    min_x: 20.0,
                    min_y: 20.0,
                    max_x: 50.0,
                    max_y: 50.0,
                },
            ),
            make_feature(
                "BLOCO_PRINCIPAL_SALA_101",
                MapLayer::Room,
                Some("101"),
                "Sala 101",
                vec![],
                Some(1),
                Rect2D {
                    min_x: 25.0,
                    min_y: 25.0,
                    max_x: 31.0,
                    max_y: 31.0,
                },
            ),
        ],
    };
    let campuses = [&campus];

    // Prioridade determinística: Building vence CampusZone e CampusGround mesmo aparecendo depois no Vec.
    let by_name = find_building_focus(&campuses, "  pavilhão-central ").expect("building wins");
    assert_eq!(by_name.feature_id, "BLOCO_PRINCIPAL");

    let by_code = find_building_focus(&campuses, "pav").expect("code matches building first");
    assert_eq!(by_code.feature_id, "BLOCO_PRINCIPAL");

    // Match por ID em CampusZone quando não existe Building com o mesmo ID.
    let by_zone_id = find_building_focus(&campuses, "zona_academica").expect("zone id match");
    assert_eq!(by_zone_id.feature_id, "ZONA_ACADEMICA");

    // Busca vazia ou inexistente -> None.
    assert!(find_building_focus(&campuses, "   ").is_none());
    assert!(find_building_focus(&campuses, "NAO_EXISTE").is_none());
    assert!(find_feature_focus(&campuses, "NAO_EXISTE").is_none());

    // Resolver com contrato de aliases e ocupação sintética cobrindo 4 cenários:
    // (1) sala exata no mapa, (2) slot existe mas sala não está desenhada -> foco no prédio,
    // (3) fallback composto de prédio, (4) inexistente -> Unmapped.
    let resolver = MeetingResolver::from_contract_json(
        r#"{ "atestado_building_aliases": { "Pavilhao / Principal": "BLOCO_PRINCIPAL" } }"#,
    );
    let occupancy = OccupancyIndex::from_json(
        r#"{
            "term": "2026/2",
            "term_start": "2026-08-24",
            "term_end": "2026-12-23",
            "coverage": { "BLOCO_PRINCIPAL": { "campus_id": "TEST_CAMPUS", "covered_weekdays": [1] } },
            "slots": [
                {
                    "campus_id": "TEST_CAMPUS",
                    "building_id": "BLOCO_PRINCIPAL",
                    "room_id": "BLOCO_PRINCIPAL_SALA_101",
                    "room_code": "101",
                    "weekday": 1,
                    "start": "08:00",
                    "end": "10:00",
                    "courses": [{ "code": "MAT001", "sections": ["1"] }],
                    "label": "MAT001"
                },
                {
                    "campus_id": "TEST_CAMPUS",
                    "building_id": "BLOCO_PRINCIPAL",
                    "room_id": "BLOCO_PRINCIPAL_SALA_NAO_DESENHADA",
                    "room_code": "999",
                    "weekday": 1,
                    "start": "10:00",
                    "end": "12:00",
                    "courses": [{ "code": "MAT002", "sections": ["1"] }],
                    "label": "MAT002"
                }
            ]
        }"#,
    )
    .expect("valid occupancy");

    // (1) Sala exata desenhada no mapa (bounds 6x6 expandidos para min_span 16x16, floor = 1).
    match resolver.resolve_meeting(&occupancy, &campuses, "MAT001", "1", 1, "08:00", "") {
        Resolution::ExactRoom {
            campus_id,
            building_id,
            room_id,
            floor,
            camera_focus,
        } => {
            assert_eq!(campus_id, "TEST_CAMPUS");
            assert_eq!(building_id, "BLOCO_PRINCIPAL");
            assert_eq!(room_id, "BLOCO_PRINCIPAL_SALA_101");
            assert_eq!(floor, 1);
            assert_eq!(camera_focus.feature_id, "BLOCO_PRINCIPAL_SALA_101");
            assert!((camera_focus.bounds.max_x - camera_focus.bounds.min_x - 16.0).abs() < 1e-4);
        }
        other => panic!("expected ExactRoom on mapped room, got {other:?}"),
    }

    // (2) Slot conhecido, mas sala ausente do GeoJSON -> retorna ExactRoom focado no prédio pai.
    match resolver.resolve_meeting(&occupancy, &campuses, "MAT002", "1", 1, "10:00", "") {
        Resolution::ExactRoom {
            building_id,
            room_id,
            camera_focus,
            ..
        } => {
            assert_eq!(building_id, "BLOCO_PRINCIPAL");
            assert_eq!(room_id, "BLOCO_PRINCIPAL_SALA_NAO_DESENHADA");
            assert_eq!(camera_focus.feature_id, "BLOCO_PRINCIPAL");
        }
        other => panic!("expected ExactRoom focused on parent building, got {other:?}"),
    }

    // (3) Sem slot correspondente, resolve BuildingFallback via alias normalizado e separadores compostos.
    for composite in [
        "Pavilhão / Principal · Sala Inexistente",
        "Prédio Principal (2º Andar)",
        "Pavilhão Central - Anexo Sul",
    ] {
        match resolver.resolve_meeting(&occupancy, &campuses, "ZZZ999", "1", 5, "19:00", composite)
        {
            Resolution::BuildingFallback {
                campus_id,
                building_id,
                ..
            } => {
                assert_eq!(campus_id, "TEST_CAMPUS");
                assert_eq!(building_id, "BLOCO_PRINCIPAL");
            }
            other => panic!("expected BuildingFallback for '{composite}', got {other:?}"),
        }
    }

    // (4) Inexistente e vazio -> Unmapped; contrato JSON malformado não entra em pânico.
    assert_eq!(
        resolver.resolve_meeting(&occupancy, &campuses, "ZZZ999", "1", 5, "19:00", ""),
        Resolution::Unmapped
    );
    assert_eq!(
        resolver.resolve_meeting(
            &occupancy,
            &campuses,
            "ZZZ999",
            "1",
            5,
            "19:00",
            "Prédio Fantasma · Sala 0"
        ),
        Resolution::Unmapped
    );

    let broken_contract = MeetingResolver::from_contract_json("{not valid json");
    assert_eq!(
        broken_contract.resolve_building_fallback(&campuses, "Pavilhão / Principal"),
        None
    );
}

#[test]
fn bus_stop_poi_type_parses_and_filters_in_search() {
    assert_eq!(
        PoiType::from_geojson_str("bus_stop"),
        Some(PoiType::BusStop)
    );
    assert_eq!(
        PoiType::from_geojson_str("  BUS_STOP "),
        Some(PoiType::BusStop)
    );

    let geojson = r#"{
        "type": "FeatureCollection",
        "metadata": {
            "schema_version": "2.0.0",
            "campus_id": "TEST_BUS",
            "name": "Campus Teste",
            "city": "Ouro Preto - MG",
            "origin_lat": -20.396,
            "origin_lon": -43.509,
            "available_floors": [0],
            "default_floor": 0,
            "attribution": "Teste"
        },
        "features": [
            {
                "type": "Feature",
                "id": "POI_BUS_ICEB",
                "properties": {
                    "id": "POI_BUS_ICEB",
                    "layer": "poi",
                    "name": "Ponto de Ônibus — ICEB",
                    "poi_type": "bus_stop",
                    "category": "bus_stop",
                    "floor": 0,
                    "min_zoom": 0.6
                },
                "geometry": { "type": "Point", "coordinates": [-43.5095, -20.3960] }
            }
        ]
    }"#;

    let loaded = super::overlay::load_campus_with_overlays(geojson, &[]).expect("load campus");
    assert_eq!(loaded.features.len(), 1);
    assert_eq!(loaded.features[0].info.poi_type, Some(PoiType::BusStop));

    let by_filter = super::search::search_features(&loaded.features, "", Some(PoiType::BusStop), 0);
    assert_eq!(by_filter.len(), 1);
    assert_eq!(by_filter[0].feature.id, "POI_BUS_ICEB");

    let by_alias = super::search::search_features(&loaded.features, "parada", None, 0);
    assert_eq!(by_alias.len(), 1);
    assert_eq!(by_alias[0].feature.id, "POI_BUS_ICEB");
}

#[test]
fn bus_route_layer_parsing_z_order_and_render_batch_placement() {
    assert_eq!(
        MapLayer::from_geojson_str("bus_route"),
        Some(MapLayer::BusRoute)
    );
    assert_eq!(
        MapLayer::from_geojson_str("  BUS_ROUTE "),
        Some(MapLayer::BusRoute)
    );
    assert_eq!(MapLayer::Walkway.z_order(), 5);
    assert_eq!(MapLayer::BusRoute.z_order(), 6);
    assert_eq!(MapLayer::Building.z_order(), 7);
    assert_eq!(MapLayer::Room.z_order(), 8);
    assert_eq!(MapLayer::Poi.z_order(), 9);
    assert!(MapLayer::Walkway.z_order() < MapLayer::BusRoute.z_order());
    assert!(MapLayer::BusRoute.z_order() < MapLayer::Building.z_order());

    let geojson = r#"{
        "type": "FeatureCollection",
        "metadata": {
            "schema_version": "2.0.0",
            "campus_id": "TEST_BUS_RENDER",
            "name": "Campus Teste",
            "city": "Ouro Preto - MG",
            "origin_lat": -20.396,
            "origin_lon": -43.509,
            "available_floors": [0],
            "default_floor": 0,
            "attribution": "Teste"
        },
        "features": [
            {
                "type": "Feature",
                "id": "BLDG_A",
                "properties": { "id": "BLDG_A", "layer": "building", "name": "Prédio A" },
                "geometry": {
                    "type": "Polygon",
                    "coordinates": [[
                        [-43.5091, -20.3961],
                        [-43.5089, -20.3961],
                        [-43.5089, -20.3959],
                        [-43.5091, -20.3959],
                        [-43.5091, -20.3961]
                    ]]
                }
            },
            {
                "type": "Feature",
                "id": "ROUTE_01",
                "properties": {
                    "id": "ROUTE_01",
                    "layer": "bus_route",
                    "category": "bus_route",
                    "name": "Linha Circular Campus"
                },
                "geometry": {
                    "type": "LineString",
                    "coordinates": [[-43.5095, -20.3960], [-43.5085, -20.3960]]
                }
            },
            {
                "type": "Feature",
                "id": "WALK_01",
                "properties": { "id": "WALK_01", "layer": "walkway", "name": "Passeio" },
                "geometry": {
                    "type": "LineString",
                    "coordinates": [[-43.5094, -20.3962], [-43.5086, -20.3962]]
                }
            }
        ]
    }"#;

    let loaded = super::overlay::load_campus_with_overlays(geojson, &[]).expect("load campus");
    let empty_occ = super::occupancy::OccupancyIndex::from_json(
        r#"{"term":"2026/2","term_start":"2026-08-24","term_end":"2026-12-23","slots":[]}"#,
    )
    .unwrap();
    let batch = super::render::build_render_batch(&loaded, &empty_occ, 0, None).expect("batch");
    let layers: Vec<MapLayer> = batch.items.iter().map(|i| i.layer).collect();
    assert_eq!(
        layers,
        vec![MapLayer::Walkway, MapLayer::BusRoute, MapLayer::Building]
    );
}

#[test]
fn bus_route_simplify_reduces_redundant_polyline_points() {
    use geo::{Coord, LineString};

    use super::projection::ProjectedGeometry;
    use super::simplify::simplify_geometry_for_layer;

    let route_pts = vec![
        Coord { x: 0.0, y: 0.0 },
        Coord { x: 0.0, y: 0.0 },
        Coord { x: 15.0, y: 0.05 },
        Coord { x: 30.0, y: 0.0 },
        Coord { x: 50.0, y: 12.0 },
    ];
    let geom = ProjectedGeometry::Polyline(vec![LineString::new(route_pts.clone())]);
    match simplify_geometry_for_layer(MapLayer::BusRoute, geom) {
        ProjectedGeometry::Polyline(lines) => {
            assert_eq!(lines.len(), 1);
            assert!(
                lines[0].0.len() < route_pts.len(),
                "expected bus_route vertices to be reduced, got {}",
                lines[0].0.len()
            );
            assert_eq!(
                lines[0].0,
                vec![
                    Coord { x: 0.0, y: 0.0 },
                    Coord { x: 30.0, y: 0.0 },
                    Coord { x: 50.0, y: 12.0 },
                ]
            );
        }
        other => panic!("expected Polyline, got {other:?}"),
    }
}

#[test]
fn bus_route_search_supports_bus_stop_filter_ranking_and_pt_aliases() {
    let geojson = r#"{
        "type": "FeatureCollection",
        "metadata": {
            "schema_version": "2.0.0",
            "campus_id": "TEST_BUS_SEARCH",
            "name": "Campus Teste",
            "city": "Ouro Preto - MG",
            "origin_lat": -20.396,
            "origin_lon": -43.509,
            "available_floors": [0],
            "default_floor": 0,
            "attribution": "Teste"
        },
        "features": [
            {
                "type": "Feature",
                "id": "OSM_BUS_ROUTE_OP_MC_1",
                "properties": {
                    "id": "OSM_BUS_ROUTE_OP_MC_1",
                    "layer": "bus_route",
                    "category": "bus_route",
                    "code": "401",
                    "name": "Linha 401 — Bauxita / Centro",
                    "min_zoom": 0.0
                },
                "geometry": {
                    "type": "LineString",
                    "coordinates": [[-43.5095, -20.3960], [-43.5085, -20.3960]]
                }
            },
            {
                "type": "Feature",
                "id": "POI_BUS_STOP_1",
                "properties": {
                    "id": "POI_BUS_STOP_1",
                    "layer": "poi",
                    "poi_type": "bus_stop",
                    "category": "bus_stop",
                    "name": "Ponto de Ônibus — Portaria",
                    "floor": null,
                    "min_zoom": 0.6
                },
                "geometry": { "type": "Point", "coordinates": [-43.5092, -20.3961] }
            }
        ]
    }"#;

    let loaded = super::overlay::load_campus_with_overlays(geojson, &[]).expect("load campus");

    // Filtro PoiType::BusStop com busca vazia retorna POI antes de BusRoute.
    let by_filter = super::search::search_features(&loaded.features, "", Some(PoiType::BusStop), 0);
    assert_eq!(by_filter.len(), 2);
    assert_eq!(by_filter[0].feature.id, "POI_BUS_STOP_1");
    assert_eq!(by_filter[1].feature.id, "OSM_BUS_ROUTE_OP_MC_1");
    assert!(by_filter[0].score > by_filter[1].score);

    // Consultas em PT-BR para rotas de ônibus encontram a feição BusRoute.
    for query in [
        "linha",
        "trajeto",
        "rota de onibus",
        "circular",
        "transporte",
    ] {
        let hits = super::search::search_features(&loaded.features, query, None, 0);
        assert!(
            hits.iter().any(|r| r.feature.id == "OSM_BUS_ROUTE_OP_MC_1"),
            "query '{query}' should match BusRoute"
        );
    }

    // Busca por código da linha.
    let by_code = super::search::search_features(&loaded.features, "401", None, 0);
    assert_eq!(by_code.len(), 1);
    assert_eq!(by_code[0].feature.id, "OSM_BUS_ROUTE_OP_MC_1");
}

#[test]
fn bus_route_spatial_hit_test_and_layer_priority() {
    use geo::{Coord, LineString, MultiPolygon, Point, Polygon};

    use super::overlay::LoadedFeature;
    use super::projection::ProjectedGeometry;
    use super::spatial::CampusSpatialIndex;
    use super::types::{FeatureInfo, Rect2D};

    let make_info = |id: &str, layer: MapLayer, bounds: Rect2D, floor: Option<i32>| FeatureInfo {
        id: id.to_string(),
        campus_id: "TEST".to_string(),
        layer,
        code: None,
        name: id.to_string(),
        category: None,
        building_id: None,
        parent_id: None,
        floor,
        available_floors: vec![0],
        floor_labels: vec![],
        default_floor: Some(0),
        poi_type: None,
        indoor_status: IndoorStatus::ExteriorOnly,
        is_mock: false,
        aliases: vec![],
        departments: vec![],
        notes: None,
        min_zoom: 0.0,
        bounds,
        label_x: (bounds.min_x + bounds.max_x) * 0.5,
        label_y: (bounds.min_y + bounds.max_y) * 0.5,
    };

    let poly_feat =
        |id: &str, layer: MapLayer, x0: f64, y0: f64, x1: f64, y1: f64, floor: Option<i32>| {
            let geom = ProjectedGeometry::Polygon(MultiPolygon::new(vec![Polygon::new(
                LineString::new(vec![
                    Coord { x: x0, y: y0 },
                    Coord { x: x1, y: y0 },
                    Coord { x: x1, y: y1 },
                    Coord { x: x0, y: y1 },
                    Coord { x: x0, y: y0 },
                ]),
                vec![],
            )]));
            let bounds = geom.bounds();
            let area_m2 = geom.unsigned_area();
            LoadedFeature {
                info: make_info(id, layer, bounds, floor),
                geometry: geom,
                area_m2,
            }
        };

    // Rota horizontal de x=0..100 em y=0.
    let route_geom = ProjectedGeometry::Polyline(vec![LineString::new(vec![
        Coord { x: 0.0, y: 0.0 },
        Coord { x: 100.0, y: 0.0 },
    ])]);
    let route_bounds = route_geom.bounds();
    let route_feat = LoadedFeature {
        info: make_info("ROUTE_MAIN", MapLayer::BusRoute, route_bounds, None),
        geometry: route_geom,
        area_m2: 0.0,
    };

    // Zona cobre x=15..35, y=-10..10.
    let zone_feat = poly_feat(
        "ZONE_1",
        MapLayer::CampusZone,
        15.0,
        -10.0,
        35.0,
        10.0,
        None,
    );
    // Prédio cobre x=40..60, y=-10..10.
    let building_feat = poly_feat("BLDG_1", MapLayer::Building, 40.0, -10.0, 60.0, 10.0, None);
    // Sala dentro do prédio x=45..55, y=-5..5 (andar 0).
    let room_feat = poly_feat("ROOM_1", MapLayer::Room, 45.0, -5.0, 55.0, 5.0, Some(0));
    // POI exatamente sobre a rota e dentro da sala em (50, 0).
    let poi_geom = ProjectedGeometry::Point(Point::new(50.0, 0.0));
    let poi_feat = LoadedFeature {
        info: make_info("POI_1", MapLayer::Poi, poi_geom.bounds(), Some(0)),
        geometry: poi_geom,
        area_m2: 0.0,
    };

    let features = vec![route_feat, zone_feat, building_feat, room_feat, poi_feat];
    let index = CampusSpatialIndex::build(&features);

    // 1. Área aberta a 3.5m da rota em zoom=1.0 (limiar = clamp(10/1, 2.0, 4.5) = 4.5m) -> BusRoute.
    let open_hit = index
        .hit_test(&features, 5.0, 3.5, 0, 1.0)
        .expect("hit BusRoute in open area");
    assert_eq!(open_hit.feature.id, "ROUTE_MAIN");
    assert_eq!(open_hit.feature.layer, MapLayer::BusRoute);
    assert!((open_hit.distance_m - 3.5).abs() < 1e-4);

    // 2. Além do limiar (5.0m > 4.5m) -> None.
    assert!(index.hit_test(&features, 5.0, 5.0, 0, 1.0).is_none());

    // 3. Prioridade estrita Poi > Room > Building > CampusZone > BusRoute sobre a mesma linha y=0.
    // Em (50, 0): POI está a 0m -> ganha Poi.
    let hit_poi = index
        .hit_test(&features, 50.0, 0.0, 0, 2.0)
        .expect("hit Poi");
    assert_eq!(hit_poi.feature.layer, MapLayer::Poi);

    // Em (46, 0): fora do raio do POI (4m > 2.5m), dentro de Room, Building e na BusRoute -> ganha Room.
    let hit_room = index
        .hit_test(&features, 46.0, 0.0, 0, 2.0)
        .expect("hit Room");
    assert_eq!(hit_room.feature.layer, MapLayer::Room);

    // Em (42, 0): dentro de Building e na BusRoute -> ganha Building.
    let hit_building = index
        .hit_test(&features, 42.0, 0.0, 0, 2.0)
        .expect("hit Building");
    assert_eq!(hit_building.feature.layer, MapLayer::Building);

    // Em (25, 0): dentro de CampusZone e na BusRoute -> ganha CampusZone.
    let hit_zone = index
        .hit_test(&features, 25.0, 0.0, 0, 2.0)
        .expect("hit CampusZone");
    assert_eq!(hit_zone.feature.layer, MapLayer::CampusZone);
}

#[test]
fn em_complete_overlay_passes_validation_and_exposes_key_spaces() {
    let report = validate_overlay(
        MORRO_DO_CRUZEIRO_GEOJSON.to_string(),
        OVERLAY_EM_GEOJSON.to_string(),
    )
    .expect("complete EM overlay must pass validate_overlay");
    assert_eq!(report.building_id, "EM");
    assert!(
        report.checked_features >= 200,
        "expected >= 200 EM overlay features, got {}",
        report.checked_features
    );

    let engine = CampusMapEngine::new_bundled().expect("bundled engine");
    assert!(
        engine.get_feature("EM_GABINETES_N".to_string()).is_none(),
        "EM_GABINETES_N should be removed from base map"
    );
    assert!(
        engine.get_feature("EM_GABINETES_S".to_string()).is_none(),
        "EM_GABINETES_S should be removed from base map"
    );

    for (id, expected_floor) in [
        ("EM_BIBEM_T", 0),
        ("EM_BIBEM", 1),
        ("EM_LANCHONETE", 0),
        ("EM_CAS", 0),
        ("EM_EMPRESAS_JR", 0),
        ("EM_RAMPA_CENTRAL_0", 0),
        ("EM_ESCADA_CENTRAL_0", 0),
        ("EM_RAMPA_CENTRAL_1", 1),
        ("EM_ESCADA_CENTRAL_1", 1),
        ("EM_RECEPCAO_POS", 1),
        ("EM_COZINHA_2PAV", 1),
        ("EM_DECIV", 1),
        ("EM_DEMEC", 1),
        ("EM_DEPRO", 1),
        ("POI_EM_0_ENTRADA_OESTE", 0),
        ("POI_EM_0_LANCHONETE", 0),
        ("POI_EM_0_BIBEM", 0),
        ("POI_EM_0_JARDIM_OESTE", 0),
    ] {
        let feat = engine
            .get_feature(id.to_string())
            .unwrap_or_else(|| panic!("expected feature {id}"));
        assert_eq!(
            feat.floor,
            Some(expected_floor),
            "unexpected floor for {id}"
        );
    }
}

#[test]
fn em_search_finds_faculty_sectors_dining_ramp_bibem_and_junior_enterprises() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");

    let cases: &[(&str, i32, &str)] = &[
        ("Flora Lopes", 0, "EM_SE0_S_02"),
        ("Thaysa", 0, "EM_LESTE_0_THAYSA"),
        ("REMIN", 0, "EM_SE0_S_16"),
        ("Secretaria dos Colegiados", 0, "EM_LESTE_0_SEC_COLEGIADOS"),
        ("lanchonete", 0, "EM_LANCHONETE"),
        ("rampa", 0, "EM_RAMPA_CENTRAL_0"),
        ("metal jr", 0, "EM_EMPRESAS_JR"),
        ("empresas juniores", 0, "EM_EMPRESAS_JR"),
        ("bibem", 0, "EM_BIBEM_T"),
        ("Geraldo", 1, "EM_SE1_S_02"),
        ("PROPEM", 1, "EM_SE1_S_14"),
        ("copa", 1, "EM_COZINHA_2PAV"),
        ("escada", 1, "EM_ESCADA_CENTRAL_1"),
    ];

    for &(query, floor, expected_id) in cases {
        let results = engine.search(query.to_string(), None, floor);
        assert!(
            results.iter().any(|r| r.feature.id == expected_id),
            "search('{query}', floor={floor}) did not return '{expected_id}'; got: {:?}",
            results
                .iter()
                .take(5)
                .map(|r| r.feature.id.as_str())
                .collect::<Vec<_>>()
        );
    }
}

#[test]
fn em_occupancy_and_render_batch_restrict_free_status_to_schedulable_rooms() {
    let engine = CampusMapEngine::new_bundled().expect("bundled engine");
    let ts = "2026-11-17T21:15:00-03:00";

    let occ = engine
        .list_building_occupancy("EM".to_string(), ts.to_string())
        .expect("list_building_occupancy EM");
    assert!(
        occ.iter().any(|r| r.room_id == "EM_11"),
        "EM_11 must be in EM occupancy list"
    );
    assert!(
        occ.iter().any(|r| r.room_id == "EM_04"),
        "EM_04 must be in EM occupancy list"
    );

    let non_schedulable = [
        "EM_BIBEM",
        "EM_BIBEM_T",
        "EM_LANCHONETE",
        "EM_CAS",
        "EM_EMPRESAS_JR",
        "EM_DEMEC",
        "EM_DECAT",
        "EM_SE0_S_02",
        "EM_RAMPA_CENTRAL_0",
        "EM_ESCADA_CENTRAL_1",
        "EM_COZINHA_2PAV",
    ];
    for id in non_schedulable {
        assert!(
            !occ.iter().any(|r| r.room_id == id),
            "non-schedulable room '{id}' must not appear in list_building_occupancy"
        );
    }

    for (floor, id) in [
        (0, "EM_LANCHONETE"),
        (0, "EM_BIBEM_T"),
        (0, "EM_EMPRESAS_JR"),
        (0, "EM_SE0_S_02"),
        (1, "EM_BIBEM"),
        (1, "EM_DECAT"),
        (1, "EM_COZINHA_2PAV"),
    ] {
        let batch = engine
            .get_render_batch(floor, Some(ts.to_string()))
            .expect("render batch");
        let item = batch
            .items
            .iter()
            .find(|i| i.id == id)
            .unwrap_or_else(|| panic!("{id} missing from floor {floor} batch"));
        assert_eq!(
            item.occupancy,
            RenderOccupancyKind::NoData,
            "non-schedulable room '{id}' must render with Occupancy=NoData"
        );
    }
}
