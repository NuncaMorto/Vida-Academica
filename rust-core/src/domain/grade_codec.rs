//! Codec compartilhado para compartilhamento de grades UFOP (`.ufopgrade` / `ufopgrade-v1`)
//! e QR Code compacto (`UFOPG1:` = Base64URL sem padding de Raw DEFLATE RFC 1951).
//!
//! Mantém paridade comportamental completa com `UfopGradeCodec.kt` (Android) e
//! `UfopGradeCodec.swift` (iOS), incluindo payloads legados Android, Rust e iOS.

use std::io::{Read, Write};

use base64::Engine;
use base64::engine::general_purpose::{STANDARD, URL_SAFE, URL_SAFE_NO_PAD};
use flate2::Compression;
use flate2::read::{DeflateDecoder, ZlibDecoder};
use flate2::write::DeflateEncoder;
use serde_json::{Map, Value, json};

use crate::CampusError;
use crate::domain::attendance::calculate_max_absences;
use crate::domain::text_normalizer::{derive_course_code_fallback, strip_diacritics_lower};

pub const FORMAT_V1: &str = "ufopgrade-v1";
pub const QR_PREFIX: &str = "UFOPG1:";
pub const MAX_PAYLOAD_BYTES: usize = 5 * 1024 * 1024;

const DEFAULT_SOURCE_LABEL: &str = "Arquivo .ufopgrade";
const DEFAULT_FRIEND_NAME: &str = "Amigo UFOP";
const DEFAULT_SEMESTER: &str = "2026.2";
const DEFAULT_CAMPUS_ID: &str = "op_cruzeiro";
const DEFAULT_START_TIME: &str = "08:00";
const DEFAULT_END_TIME: &str = "09:40";
const DEFAULT_SHORT_LOCATION: &str = "UFOP";

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct GradeCourseRecord {
    pub course_id: String,
    pub code: String,
    pub name: String,
    pub department_id: String,
    pub department_name: String,
    pub color_hex: String,
    pub workload_hours: u32,
    pub max_absences: u32,
    pub professor: String,
    pub building_and_room: String,
    pub short_location: String,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct GradeSlotRecord {
    pub slot_id: String,
    pub course_id: String,
    pub day_of_week: u32,
    pub start_time: String,
    pub end_time: String,
    pub building: String,
    pub room: String,
    pub short_location: String,
    pub class_weight: u32,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct GradeBundlePreview {
    pub friend_name: String,
    pub course_name: String,
    pub semester: String,
    pub campus_id: String,
    pub course_count: u32,
    pub slot_count: u32,
    pub avatar_base64: Option<String>,
    pub canonical_json: String,
    pub source_label: String,
    pub courses: Vec<GradeCourseRecord>,
    pub slots: Vec<GradeSlotRecord>,
}

struct NormalizedBundle {
    friend_name: String,
    course_name: String,
    semester: String,
    campus_id: String,
    avatar_base64: Option<String>,
    courses: Vec<GradeCourseRecord>,
    slots: Vec<GradeSlotRecord>,
}

/// Sanitiza um nome de estudante para token seguro de nome de arquivo.
pub fn sanitize_grade_filename_token(raw: &str) -> String {
    let folded = strip_diacritics_lower(raw.trim());
    let mut out = String::with_capacity(folded.len());
    let mut last_was_underscore = false;
    for ch in folded.chars() {
        if ch.is_ascii_lowercase() || ch.is_ascii_digit() {
            out.push(ch);
            last_was_underscore = false;
        } else if !last_was_underscore && !out.is_empty() {
            out.push('_');
            last_was_underscore = true;
        }
    }
    while out.ends_with('_') {
        out.pop();
    }
    if out.is_empty() {
        "estudante_ufop".to_string()
    } else {
        out
    }
}

/// Sugere o nome de arquivo `.ufopgrade` para o estudante informado.
pub fn suggested_grade_filename(student_name: &str) -> String {
    format!(
        "grade_{}.ufopgrade",
        sanitize_grade_filename_token(student_name)
    )
}

/// Valida e interpreta uma grade `.ufopgrade` (JSON canônico ou legado Android/iOS/Rust)
/// ou um QR Code compacto (`UFOPG1:...`), retornando o preview completo e o JSON canônico `ufopgrade-v1`.
pub fn parse_ufop_grade_preview(
    raw_text: &str,
    source_label: &str,
) -> Result<GradeBundlePreview, CampusError> {
    if raw_text.len() > MAX_PAYLOAD_BYTES {
        return Err(CampusError::InvalidInput(
            "O arquivo ou código excede o limite máximo de 5 MB.".to_string(),
        ));
    }
    let trimmed = raw_text.trim_start_matches('\u{FEFF}').trim();
    if trimmed.is_empty() {
        return Err(CampusError::InvalidInput(
            "O conteúdo da grade está vazio.".to_string(),
        ));
    }

    let is_qr = trimmed.starts_with(QR_PREFIX);
    let effective_source_label = if is_qr
        && (source_label.trim().is_empty() || source_label.trim() == DEFAULT_SOURCE_LABEL)
    {
        "QR Code".to_string()
    } else {
        let s = source_label.trim();
        if s.is_empty() {
            DEFAULT_SOURCE_LABEL.to_string()
        } else {
            s.to_string()
        }
    };

    let bundle = if is_qr {
        decode_compact_qr_to_bundle(trimmed)?
    } else {
        let root: Map<String, Value> = parse_json_object(
            trimmed,
            "JSON inválido. Use um arquivo .ufopgrade ou QR Code válido do Vida Acadêmica.",
        )?;
        parse_json_to_normalized_bundle(&root)?
    };

    let canonical_json = to_canonical_json_string(&bundle)?;
    Ok(GradeBundlePreview {
        friend_name: bundle.friend_name,
        course_name: bundle.course_name,
        semester: bundle.semester,
        campus_id: bundle.campus_id,
        course_count: bundle.courses.len() as u32,
        slot_count: bundle.slots.len() as u32,
        avatar_base64: bundle.avatar_base64,
        canonical_json,
        source_label: effective_source_label,
        courses: bundle.courses,
        slots: bundle.slots,
    })
}

/// Codifica um JSON de grade em QR Code compacto (`UFOPG1:` + Base64URL sem padding de Raw DEFLATE).
/// Remove o avatar para manter o QR denso e legível (< 600 chars em grades típicas).
pub fn encode_ufop_grade_qr(bundle_json: &str) -> Result<String, CampusError> {
    if bundle_json.len() > MAX_PAYLOAD_BYTES {
        return Err(CampusError::InvalidInput(
            "O conteúdo da grade excede o limite máximo de 5 MB.".to_string(),
        ));
    }
    let trimmed = bundle_json.trim_start_matches('\u{FEFF}').trim();
    if trimmed.is_empty() {
        return Err(CampusError::InvalidInput(
            "JSON da grade não pode ser vazio.".to_string(),
        ));
    }

    let root = parse_json_object(trimmed, "JSON inválido para geração do QR Code.")?;
    let bundle = parse_json_to_normalized_bundle(&root)?;

    let compact_courses: Vec<Value> = bundle
        .courses
        .iter()
        .map(|c| {
            json!({
                "i": c.course_id,
                "k": c.code,
                "t": c.name,
                "p": c.department_id,
            })
        })
        .collect();

    let compact_slots: Vec<Value> = bundle
        .slots
        .iter()
        .map(|s| {
            json!({
                "c": s.course_id,
                "w": s.day_of_week,
                "a": s.start_time,
                "b": s.end_time,
                "l": s.short_location,
            })
        })
        .collect();

    let compact_root = json!({
        "v": 1,
        "n": bundle.friend_name,
        "c": bundle.course_name,
        "s": bundle.semester,
        "m": bundle.campus_id,
        "d": compact_courses,
        "h": compact_slots,
    });

    let compact_bytes = serde_json::to_vec(&compact_root)
        .map_err(|e| CampusError::InvalidInput(format!("Falha ao serializar QR Code: {e}")))?;
    if compact_bytes.len() > MAX_PAYLOAD_BYTES {
        return Err(CampusError::InvalidInput(
            "O conteúdo da grade excede o limite máximo de 5 MB.".to_string(),
        ));
    }

    let compressed = deflate_raw(&compact_bytes)?;
    let encoded = URL_SAFE_NO_PAD.encode(compressed);
    Ok(format!("{QR_PREFIX}{encoded}"))
}

/// Decodifica um QR Code compacto (`UFOPG1:...`) para JSON canônico `ufopgrade-v1`.
pub fn decode_ufop_grade_qr(qr_text: &str) -> Result<String, CampusError> {
    let bundle = decode_compact_qr_to_bundle(qr_text)?;
    to_canonical_json_string(&bundle)
}

fn decode_compact_qr_to_bundle(qr_text: &str) -> Result<NormalizedBundle, CampusError> {
    if qr_text.len() > MAX_PAYLOAD_BYTES {
        return Err(CampusError::InvalidInput(
            "Código QR excede o limite máximo de 5 MB.".to_string(),
        ));
    }
    let trimmed = qr_text.trim_start_matches('\u{FEFF}').trim();
    if trimmed.is_empty() {
        return Err(CampusError::InvalidInput(
            "O conteúdo da grade está vazio.".to_string(),
        ));
    }
    let Some(rest) = trimmed.strip_prefix(QR_PREFIX) else {
        return Err(CampusError::InvalidInput(format!(
            "Código QR inválido: prefixo {QR_PREFIX} ausente."
        )));
    };
    let encoded: String = rest.chars().filter(|c| !c.is_whitespace()).collect();
    if encoded.is_empty() {
        return Err(CampusError::InvalidInput(format!(
            "Código QR vazio após prefixo {QR_PREFIX}."
        )));
    }

    let compressed = decode_base64_flexible(&encoded)?;
    let decompressed = inflate_safely(&compressed)?;
    let text = String::from_utf8(decompressed).map_err(|_| {
        CampusError::InvalidInput("Conteúdo interno do QR Code não é UTF-8 válido.".to_string())
    })?;

    let compact_root =
        parse_json_object(&text, "Conteúdo interno do QR Code não é um JSON válido.")?;
    let version = opt_int(&compact_root, "v").unwrap_or(-1);
    if version != 1 {
        return Err(CampusError::InvalidInput(format!(
            "Versão do QR Code não suportada: {version}."
        )));
    }

    parse_compact_qr_to_normalized_bundle(&compact_root)
}

fn decode_base64_flexible(encoded: &str) -> Result<Vec<u8>, CampusError> {
    if let Ok(bytes) = URL_SAFE_NO_PAD.decode(encoded) {
        return Ok(bytes);
    }
    if let Ok(bytes) = URL_SAFE.decode(encoded) {
        return Ok(bytes);
    }
    let standard = encoded.replace('-', "+").replace('_', "/");
    let padded = match standard.len() % 4 {
        0 => standard,
        2 => format!("{standard}=="),
        3 => format!("{standard}="),
        _ => {
            return Err(CampusError::InvalidInput(
                "Código QR corrompido (Base64URL inválido).".to_string(),
            ));
        }
    };
    STANDARD.decode(padded).map_err(|_| {
        CampusError::InvalidInput("Código QR corrompido (Base64URL inválido).".to_string())
    })
}

fn deflate_raw(input: &[u8]) -> Result<Vec<u8>, CampusError> {
    let mut encoder = DeflateEncoder::new(Vec::with_capacity(input.len()), Compression::default());
    encoder
        .write_all(input)
        .map_err(|e| CampusError::InvalidInput(format!("Falha ao comprimir QR Code: {e}")))?;
    encoder
        .finish()
        .map_err(|e| CampusError::InvalidInput(format!("Falha ao finalizar compressão QR: {e}")))
}

fn inflate_safely(compressed: &[u8]) -> Result<Vec<u8>, CampusError> {
    if compressed.is_empty() {
        return Err(CampusError::InvalidInput(
            "Payload QR comprimido está vazio.".to_string(),
        ));
    }

    // Tenta primeiro Raw DEFLATE (RFC 1951 — padrão Android Deflater(nowrap=true) e Apple zlib).
    if let Ok(bytes) = read_bounded(DeflateDecoder::new(compressed)) {
        return Ok(bytes);
    }
    // Fallback para stream zlib com header (0x78 ...) caso algum produtor antigo tenha gerado assim.
    read_bounded(ZlibDecoder::new(compressed)).map_err(|e| match e {
        CampusError::InvalidInput(msg) if msg.contains("5 MB") => CampusError::InvalidInput(msg),
        _ => CampusError::InvalidInput("Payload QR comprimido inválido ou truncado.".to_string()),
    })
}

fn read_bounded<R: Read>(reader: R) -> Result<Vec<u8>, CampusError> {
    let mut out = Vec::new();
    let mut limited = reader.take((MAX_PAYLOAD_BYTES + 1) as u64);
    limited.read_to_end(&mut out).map_err(|_| {
        CampusError::InvalidInput("Payload QR comprimido inválido ou truncado.".to_string())
    })?;
    if out.len() > MAX_PAYLOAD_BYTES {
        return Err(CampusError::InvalidInput(
            "Payload QR descomprimido excede o limite máximo de 5 MB.".to_string(),
        ));
    }
    Ok(out)
}

fn parse_json_object(raw: &str, err_msg: &str) -> Result<Map<String, Value>, CampusError> {
    match serde_json::from_str::<Value>(raw) {
        Ok(Value::Object(map)) => Ok(map),
        _ => Err(CampusError::InvalidInput(err_msg.to_string())),
    }
}

fn parse_json_to_normalized_bundle(
    root: &Map<String, Value>,
) -> Result<NormalizedBundle, CampusError> {
    let format = opt_safe_string(root, "format");
    if !format.is_empty() && format != FORMAT_V1 {
        return Err(CampusError::InvalidInput(format!(
            "Formato de grade não suportado: {format}."
        )));
    }

    let friend_name = first_non_empty(&[
        opt_safe_string(root, "friendName"),
        opt_safe_string(root, "friend_name"),
        opt_safe_string(root, "studentName"),
        opt_safe_string(root, "name"),
    ])
    .unwrap_or_else(|| DEFAULT_FRIEND_NAME.to_string());

    let course_name = first_non_empty(&[
        opt_safe_string(root, "courseName"),
        opt_safe_string(root, "course_name"),
    ])
    .unwrap_or_default();

    let semester = first_non_empty(&[opt_safe_string(root, "semester")])
        .unwrap_or_else(|| DEFAULT_SEMESTER.to_string());

    let campus_id = first_non_empty(&[
        opt_safe_string(root, "campusId"),
        opt_safe_string(root, "campus_id"),
        opt_safe_string(root, "activeCampusId"),
        opt_safe_string(root, "active_campus_id"),
    ])
    .unwrap_or_else(|| DEFAULT_CAMPUS_ID.to_string());

    let avatar_base64 = first_non_empty(&[
        opt_safe_string(root, "avatarBase64"),
        opt_safe_string(root, "avatar_base64"),
    ]);

    let courses = parse_courses_array(root);
    let slots = parse_slots_array(root);

    if courses.is_empty() && slots.is_empty() {
        return Err(CampusError::InvalidInput(
            "Nenhuma disciplina ou horário encontrado na grade.".to_string(),
        ));
    }

    Ok(NormalizedBundle {
        friend_name,
        course_name,
        semester,
        campus_id,
        avatar_base64,
        courses,
        slots,
    })
}

fn parse_courses_array(root: &Map<String, Value>) -> Vec<GradeCourseRecord> {
    if let Some(Value::Array(arr)) = root.get("courses") {
        let mut out = Vec::with_capacity(arr.len());
        for item in arr {
            let Some(obj) = item.as_object() else {
                continue;
            };
            let course_id = first_non_empty(&[
                opt_safe_string(obj, "courseId"),
                opt_safe_string(obj, "course_id"),
                opt_safe_string(obj, "id"),
            ])
            .unwrap_or_default();
            let name =
                first_non_empty(&[opt_safe_string(obj, "name"), opt_safe_string(obj, "title")])
                    .unwrap_or_default();
            if course_id.is_empty() || name.is_empty() {
                continue;
            }
            let notes = opt_safe_string(obj, "notes");
            let explicit_code = opt_safe_string(obj, "code");
            let code = derive_course_code_fallback(
                if explicit_code.is_empty() {
                    None
                } else {
                    Some(explicit_code.as_str())
                },
                &notes,
                &course_id,
                &name,
            );
            let raw_dept = first_non_empty(&[
                opt_safe_string(obj, "departmentId"),
                opt_safe_string(obj, "department_id"),
                opt_safe_string(obj, "department"),
                opt_safe_string(obj, "departmentName"),
                opt_safe_string(obj, "department_name"),
            ])
            .unwrap_or_default();
            let department_id = resolve_normalized_department_id(&raw_dept, &code, "");
            let (default_dept_name, default_color_hex) = department_display_info(&department_id);
            let department_name = first_non_empty(&[
                opt_safe_string(obj, "departmentName"),
                opt_safe_string(obj, "department_name"),
            ])
            .unwrap_or_else(|| default_dept_name.to_string());
            let color_hex = first_non_empty(&[
                opt_safe_string(obj, "colorHex"),
                opt_safe_string(obj, "color_hex"),
            ])
            .unwrap_or_else(|| default_color_hex.to_string());
            let workload_hours = opt_int(obj, "workloadHours")
                .or_else(|| opt_int(obj, "workload_hours"))
                .map(|v| v.max(1) as u32)
                .unwrap_or(60);
            let max_absences = opt_int(obj, "maxAbsences")
                .or_else(|| opt_int(obj, "max_absences"))
                .map(|v| v.max(0) as u32)
                .unwrap_or_else(|| calculate_max_absences(workload_hours));
            let professor = opt_safe_string(obj, "professor");
            let building_and_room = first_non_empty(&[
                opt_safe_string(obj, "buildingAndRoom"),
                opt_safe_string(obj, "building_and_room"),
                opt_safe_string(obj, "location"),
            ])
            .unwrap_or_else(|| "Campus UFOP".to_string());
            let short_location = first_non_empty(&[
                opt_safe_string(obj, "shortLocation"),
                opt_safe_string(obj, "short_location"),
            ])
            .unwrap_or_else(|| build_short_location(&building_and_room, ""));

            out.push(GradeCourseRecord {
                course_id,
                code,
                name,
                department_id,
                department_name,
                color_hex,
                workload_hours,
                max_absences,
                professor,
                building_and_room,
                short_location,
            });
        }
        return out;
    }

    if let Some(Value::Array(arr)) = root.get("disciplines") {
        let mut out = Vec::with_capacity(arr.len());
        for item in arr {
            let Some(obj) = item.as_object() else {
                continue;
            };
            let course_id =
                first_non_empty(&[opt_safe_string(obj, "id"), opt_safe_string(obj, "courseId")])
                    .unwrap_or_default();
            let name = opt_safe_string(obj, "name");
            if course_id.is_empty() || name.is_empty() {
                continue;
            }
            let explicit_code = opt_safe_string(obj, "code");
            let code = derive_course_code_fallback(
                if explicit_code.is_empty() {
                    None
                } else {
                    Some(explicit_code.as_str())
                },
                "",
                &course_id,
                &name,
            );
            let raw_dept = first_non_empty(&[
                opt_safe_string(obj, "department"),
                opt_safe_string(obj, "departmentId"),
            ])
            .unwrap_or_default();
            let color_key = opt_safe_string(obj, "colorKey");
            let department_id = resolve_normalized_department_id(&raw_dept, &code, &color_key);
            let (default_dept_name, default_color_hex) = department_display_info(&department_id);
            let department_name = if raw_dept.is_empty() {
                default_dept_name.to_string()
            } else {
                raw_dept
            };
            let color_hex = color_hex_from_color_key(&color_key)
                .unwrap_or(default_color_hex)
                .to_string();
            let workload_hours = opt_int(obj, "workloadHours")
                .map(|v| v.max(1) as u32)
                .unwrap_or(60);
            let max_absences = opt_int(obj, "maxAbsences")
                .map(|v| v.max(0) as u32)
                .unwrap_or_else(|| calculate_max_absences(workload_hours));
            let professor = opt_safe_string(obj, "professor");
            let location = first_non_empty(&[opt_safe_string(obj, "location")])
                .unwrap_or_else(|| "Campus UFOP".to_string());
            let short_location = build_short_location(&location, "");

            out.push(GradeCourseRecord {
                course_id,
                code,
                name,
                department_id,
                department_name,
                color_hex,
                workload_hours,
                max_absences,
                professor,
                building_and_room: location,
                short_location,
            });
        }
        return out;
    }

    Vec::new()
}

fn parse_slots_array(root: &Map<String, Value>) -> Vec<GradeSlotRecord> {
    if let Some(Value::Array(arr)) = root.get("slots").or_else(|| root.get("schedule_slots")) {
        return parse_standard_slots(arr);
    }
    if let Some(Value::Array(arr)) = root.get("courseScheduleSlots") {
        let mapped = parse_standard_slots(arr);
        if !mapped.is_empty() {
            return mapped;
        }
    }
    if let Some(Value::Array(arr)) = root.get("timetableSlots") {
        let mut out = Vec::with_capacity(arr.len());
        for (i, item) in arr.iter().enumerate() {
            let Some(obj) = item.as_object() else {
                continue;
            };
            let course_id = first_non_empty(&[
                opt_safe_string(obj, "disciplineId"),
                opt_safe_string(obj, "courseId"),
            ])
            .unwrap_or_default();
            if course_id.is_empty() {
                continue;
            }
            let slot_id =
                first_non_empty(&[opt_safe_string(obj, "id"), opt_safe_string(obj, "slotId")])
                    .unwrap_or_else(|| format!("slot_{}", i + 1));
            let day_of_week = parse_weekday_short(&opt_safe_string(obj, "weekdayShort"));
            let (start_time, end_time) = parse_time_range(&opt_safe_string(obj, "timeRange"));
            let short_location = first_non_empty(&[
                opt_safe_string(obj, "roomLabel"),
                opt_safe_string(obj, "shortLocation"),
            ])
            .unwrap_or_else(|| DEFAULT_SHORT_LOCATION.to_string());
            out.push(GradeSlotRecord {
                slot_id,
                course_id,
                day_of_week,
                start_time,
                end_time,
                building: short_location.clone(),
                room: String::new(),
                short_location,
                class_weight: 1,
            });
        }
        return out;
    }
    Vec::new()
}

fn parse_standard_slots(arr: &[Value]) -> Vec<GradeSlotRecord> {
    let mut out = Vec::with_capacity(arr.len());
    for (i, item) in arr.iter().enumerate() {
        let Some(obj) = item.as_object() else {
            continue;
        };
        let course_id = first_non_empty(&[
            opt_safe_string(obj, "courseId"),
            opt_safe_string(obj, "course_id"),
        ])
        .unwrap_or_default();
        if course_id.is_empty() {
            continue;
        }
        let slot_id = first_non_empty(&[
            opt_safe_string(obj, "slotId"),
            opt_safe_string(obj, "slot_id"),
            opt_safe_string(obj, "id"),
        ])
        .unwrap_or_else(|| format!("slot_{}", i + 1));
        let day_of_week = opt_int(obj, "dayOfWeek")
            .or_else(|| opt_int(obj, "day_of_week"))
            .unwrap_or(1)
            .clamp(1, 7) as u32;
        let start_time = first_non_empty(&[
            opt_safe_string(obj, "startTime"),
            opt_safe_string(obj, "start_time"),
        ])
        .unwrap_or_else(|| DEFAULT_START_TIME.to_string());
        let end_time = first_non_empty(&[
            opt_safe_string(obj, "endTime"),
            opt_safe_string(obj, "end_time"),
        ])
        .unwrap_or_else(|| DEFAULT_END_TIME.to_string());
        let building = opt_safe_string(obj, "building");
        let room = opt_safe_string(obj, "room");
        let short_location = first_non_empty(&[
            opt_safe_string(obj, "shortLocation"),
            opt_safe_string(obj, "short_location"),
            opt_safe_string(obj, "roomLabel"),
        ])
        .unwrap_or_else(|| {
            let built = build_short_location(&building, &room);
            if built.is_empty() {
                DEFAULT_SHORT_LOCATION.to_string()
            } else {
                built
            }
        });
        let class_weight = opt_int(obj, "classWeight")
            .or_else(|| opt_int(obj, "class_weight"))
            .map(|v| v.max(1) as u32)
            .unwrap_or(1);

        out.push(GradeSlotRecord {
            slot_id,
            course_id,
            day_of_week,
            start_time,
            end_time,
            building,
            room,
            short_location,
            class_weight,
        });
    }
    out
}

fn parse_compact_qr_to_normalized_bundle(
    compact_root: &Map<String, Value>,
) -> Result<NormalizedBundle, CampusError> {
    let friend_name = first_non_empty(&[opt_safe_string(compact_root, "n")])
        .unwrap_or_else(|| DEFAULT_FRIEND_NAME.to_string());
    let course_name = opt_safe_string(compact_root, "c");
    let semester = first_non_empty(&[opt_safe_string(compact_root, "s")])
        .unwrap_or_else(|| DEFAULT_SEMESTER.to_string());
    let campus_id = first_non_empty(&[opt_safe_string(compact_root, "m")])
        .unwrap_or_else(|| DEFAULT_CAMPUS_ID.to_string());

    let mut courses = Vec::new();
    if let Some(Value::Array(arr)) = compact_root.get("d") {
        for item in arr {
            let Some(obj) = item.as_object() else {
                continue;
            };
            let course_id = opt_safe_string(obj, "i");
            let raw_code = opt_safe_string(obj, "k");
            let name =
                first_non_empty(&[opt_safe_string(obj, "t"), raw_code.clone()]).unwrap_or_default();
            if course_id.is_empty() || name.is_empty() {
                continue;
            }
            let code = derive_course_code_fallback(
                if raw_code.is_empty() {
                    None
                } else {
                    Some(raw_code.as_str())
                },
                "",
                &course_id,
                &name,
            );
            let department_id =
                resolve_normalized_department_id(&opt_safe_string(obj, "p"), &code, "");
            let (dept_name, color_hex) = department_display_info(&department_id);
            courses.push(GradeCourseRecord {
                course_id,
                code,
                name,
                department_id,
                department_name: dept_name.to_string(),
                color_hex: color_hex.to_string(),
                workload_hours: 60,
                max_absences: 18,
                professor: String::new(),
                building_and_room: "Campus UFOP".to_string(),
                short_location: DEFAULT_SHORT_LOCATION.to_string(),
            });
        }
    }

    let mut slots = Vec::new();
    if let Some(Value::Array(arr)) = compact_root.get("h") {
        for (i, item) in arr.iter().enumerate() {
            let Some(obj) = item.as_object() else {
                continue;
            };
            let course_id = opt_safe_string(obj, "c");
            if course_id.is_empty() {
                continue;
            }
            let day_of_week = opt_int(obj, "w").unwrap_or(1).clamp(1, 7) as u32;
            let start_time = first_non_empty(&[opt_safe_string(obj, "a")])
                .unwrap_or_else(|| DEFAULT_START_TIME.to_string());
            let end_time = first_non_empty(&[opt_safe_string(obj, "b")])
                .unwrap_or_else(|| DEFAULT_END_TIME.to_string());
            let short_location = first_non_empty(&[opt_safe_string(obj, "l")])
                .unwrap_or_else(|| DEFAULT_SHORT_LOCATION.to_string());
            slots.push(GradeSlotRecord {
                slot_id: format!("qr_{}", i + 1),
                course_id,
                day_of_week,
                start_time,
                end_time,
                building: short_location.clone(),
                room: String::new(),
                short_location,
                class_weight: 1,
            });
        }
    }

    if courses.is_empty() && slots.is_empty() {
        return Err(CampusError::InvalidInput(
            "Nenhuma disciplina ou horário encontrado no QR Code.".to_string(),
        ));
    }

    Ok(NormalizedBundle {
        friend_name,
        course_name,
        semester,
        campus_id,
        avatar_base64: None,
        courses,
        slots,
    })
}

fn to_canonical_json_string(bundle: &NormalizedBundle) -> Result<String, CampusError> {
    let courses_arr: Vec<Value> = bundle
        .courses
        .iter()
        .map(|c| {
            json!({
                "courseId": c.course_id,
                "code": c.code,
                "name": c.name,
                "departmentId": c.department_id,
            })
        })
        .collect();

    let slots_arr: Vec<Value> = bundle
        .slots
        .iter()
        .map(|s| {
            json!({
                "slotId": s.slot_id,
                "courseId": s.course_id,
                "dayOfWeek": s.day_of_week,
                "startTime": s.start_time,
                "endTime": s.end_time,
                "shortLocation": s.short_location,
            })
        })
        .collect();

    let mut root = Map::new();
    root.insert("format".to_string(), Value::String(FORMAT_V1.to_string()));
    root.insert(
        "friendName".to_string(),
        Value::String(bundle.friend_name.clone()),
    );
    root.insert(
        "courseName".to_string(),
        Value::String(bundle.course_name.clone()),
    );
    root.insert(
        "semester".to_string(),
        Value::String(bundle.semester.clone()),
    );
    root.insert(
        "campusId".to_string(),
        Value::String(bundle.campus_id.clone()),
    );
    if let Some(ref avatar) = bundle.avatar_base64
        && !avatar.trim().is_empty()
    {
        root.insert("avatarBase64".to_string(), Value::String(avatar.clone()));
    }
    root.insert("courses".to_string(), Value::Array(courses_arr));
    root.insert("slots".to_string(), Value::Array(slots_arr));

    serde_json::to_string(&Value::Object(root))
        .map_err(|e| CampusError::InvalidInput(format!("Falha ao serializar JSON canônico: {e}")))
}

pub(crate) fn build_short_location(building: &str, room: &str) -> String {
    let lower_b = strip_diacritics_lower(building);
    if lower_b.contains("ensino a distancia")
        || lower_b.contains("a distancia")
        || lower_b == "ead"
        || lower_b.contains("cead")
        || lower_b.contains("moodle")
        || lower_b.contains("remoto")
        || lower_b.contains("remota")
    {
        return "EAD".to_string();
    }
    let short_b = building
        .trim()
        .strip_prefix("Prédio ")
        .unwrap_or(building.trim())
        .strip_prefix("Bloco ")
        .unwrap_or_else(|| {
            building
                .trim()
                .strip_prefix("Prédio ")
                .unwrap_or(building.trim())
        })
        .trim();
    let short_r_raw = room
        .trim()
        .strip_prefix("Sala ")
        .unwrap_or(room.trim())
        .replace("Laboratório ", "Lab ");
    let short_r = short_r_raw.trim();
    match (!short_b.is_empty(), !short_r.is_empty()) {
        (true, true) => format!("{short_b} · {short_r}"),
        (true, false) => short_b.to_string(),
        (false, true) => short_r.to_string(),
        (false, false) => DEFAULT_SHORT_LOCATION.to_string(),
    }
}

pub(crate) fn resolve_normalized_department_id(
    raw_department: &str,
    course_code: &str,
    fallback_color_key: &str,
) -> String {
    for candidate in [raw_department, fallback_color_key] {
        let clean = candidate.trim();
        if clean.is_empty() {
            continue;
        }
        if let Some(known) = normalize_known_department_id(clean) {
            return known.to_string();
        }
        if let Some(mapped) = map_ios_department_or_color_key(clean) {
            return mapped.to_string();
        }
    }
    if !course_code.trim().is_empty() {
        return department_id_for_course_code(course_code).to_string();
    }
    "decom".to_string()
}

pub(crate) fn normalize_known_department_id(raw: &str) -> Option<&'static str> {
    let lower = raw.trim().to_lowercase();
    if lower.is_empty() {
        return None;
    }
    if let Some(id) = lookup_dept_id(&lower) {
        return Some(id);
    }
    if let Some((sigla, _)) = lower.split_once('·')
        && let Some(id) = lookup_dept_id(sigla.trim())
    {
        return Some(id);
    }
    None
}

fn lookup_dept_id(token: &str) -> Option<&'static str> {
    match token {
        "deabi" => Some("deabi"),
        "deacl" => Some("deacl"),
        "deali" => Some("deali"),
        "deamb" => Some("deamb"),
        "dearq" => Some("dearq"),
        "deart" => Some("deart"),
        "debio" => Some("debio"),
        "decad" => Some("decad"),
        "decat" | "cat" => Some("decat"),
        "decbi" => Some("decbi"),
        "decea" => Some("decea"),
        "decgp" => Some("decgp"),
        "deciv" | "em" => Some("deciv"),
        "decom" | "comp" => Some("decom"),
        "decpa" => Some("decpa"),
        "decsi" => Some("decsi"),
        "decso" => Some("decso"),
        "dedir" => Some("dedir"),
        "deeco" => Some("deeco"),
        "deedu" => Some("deedu"),
        "deefd" => Some("deefd"),
        "deelt" => Some("deelt"),
        "deema" => Some("deema"),
        "deenp" => Some("deenp"),
        "deest" => Some("deest"),
        "deete" => Some("deete"),
        "defar" => Some("defar"),
        "defil" => Some("defil"),
        "defis" | "phys" => Some("defis"),
        "degeo" => Some("degeo"),
        "degep" => Some("degep"),
        "dehis" => Some("dehis"),
        "deish" => Some("deish"),
        "dejor" => Some("dejor"),
        "delet" => Some("delet"),
        "demat" | "math" => Some("demat"),
        "demec" => Some("demec"),
        "demet" => Some("demet"),
        "demin" => Some("demin"),
        "demsc" => Some("demsc"),
        "demul" => Some("demul"),
        "demus" => Some("demus"),
        "dencs" => Some("dencs"),
        "depro" => Some("depro"),
        "dequi" => Some("dequi"),
        "desso" => Some("desso"),
        "detur" => Some("detur"),
        "deurb" => Some("deurb"),
        _ => None,
    }
}

fn map_ios_department_or_color_key(raw: &str) -> Option<&'static str> {
    match strip_diacritics_lower(raw.trim()).as_str() {
        "comp_purple" | "comp" | "computacao" | "ciencia da computacao" => Some("decom"),
        "math_blue" | "math" | "matematica" => Some("demat"),
        "physics_amber" | "phys" | "fisica" => Some("defis"),
        "algebra_green" | "algebra" | "algebra linear" => Some("decat"),
        _ => None,
    }
}

pub(crate) fn department_id_for_course_code(code: &str) -> &'static str {
    let upper = code.trim().to_uppercase();
    let prefix: String = upper.chars().take(3).collect();
    match prefix.as_str() {
        "BCC" | "COM" => "decom",
        "CSI" => "decsi",
        "MTM" | "MAT" => "demat",
        "FIS" => "defis",
        "CAT" => "decat",
        "CEA" => "decea",
        "CIV" => "deciv",
        "PRO" => "depro",
        "QUI" => "dequi",
        "BIO" | "CBI" => "debio",
        "GEO" => "degeo",
        "MIN" => "demin",
        "MET" => "demet",
        "ECO" => "deeco",
        "DIR" => "dedir",
        "HIS" => "dehis",
        "LET" => "delet",
        "EDU" => "deedu",
        "FAR" => "defar",
        "ARQ" => "dearq",
        "ART" => "deart",
        "MUS" => "demus",
        "JOR" => "dejor",
        "TUR" => "detur",
        "FIL" => "defil",
        "EST" => "deest",
        "ELT" => "deelt",
        "MEC" => "demec",
        "ENP" => "deenp",
        "AMB" => "deamb",
        "ALI" => "deali",
        "URB" => "deurb",
        "CAD" | "ADM" => "decad",
        "SSO" => "desso",
        _ => {
            let candidate = format!("de{}", prefix.to_lowercase());
            lookup_dept_id(&candidate).unwrap_or("decom")
        }
    }
}

fn department_display_info(dept_id: &str) -> (&'static str, &'static str) {
    match dept_id {
        "decom" => ("DECOM · Computação", "#6E56CF"),
        "decsi" => ("DECSI · Computação e Sistemas", "#5B5CE6"),
        "demat" => ("DEMAT · Matemática", "#3B68FF"),
        "defis" => ("DEFIS · Física", "#8D5B16"),
        "decat" => ("DECAT · Controle e Automação", "#2E7D32"),
        "deciv" => ("DECIV · Engenharia Civil", "#00897B"),
        "decea" => ("DECEA · Engenharia Elétrica", "#D97706"),
        "depro" => ("DEPRO · Engenharia de Produção", "#0284C7"),
        "dequi" => ("DEQUI · Química", "#0F766E"),
        "debio" => ("DEBIO · Ciências Biológicas", "#15803D"),
        "degeo" => ("DEGEO · Geologia", "#9A3412"),
        "demin" => ("DEMIN · Engenharia de Minas", "#7C2D12"),
        "demet" => ("DEMET · Engenharia Metalúrgica", "#475569"),
        _ => ("UFOP · Departamento", "#6E56CF"),
    }
}

fn color_hex_from_color_key(raw: &str) -> Option<&'static str> {
    match raw.trim().to_uppercase().as_str() {
        "COMP_PURPLE" => Some("#6E56CF"),
        "ALGEBRA_GREEN" => Some("#2E7D32"),
        "PHYSICS_AMBER" => Some("#8D5B16"),
        "MATH_BLUE" => Some("#3B68FF"),
        _ => None,
    }
}

fn parse_weekday_short(raw: &str) -> u32 {
    match strip_diacritics_lower(raw.trim()).as_str() {
        "seg" | "segunda" | "segunda-feira" => 1,
        "ter" | "terca" | "terca-feira" => 2,
        "qua" | "quarta" | "quarta-feira" => 3,
        "qui" | "quinta" | "quinta-feira" => 4,
        "sex" | "sexta" | "sexta-feira" => 5,
        "sab" | "sabado" => 6,
        "dom" | "domingo" => 7,
        _ => 1,
    }
}

fn parse_time_range(raw: &str) -> (String, String) {
    let mut parts = raw.split(['–', '—', '-']);
    let start = parts
        .next()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(DEFAULT_START_TIME)
        .to_string();
    let end = parts
        .next()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(DEFAULT_END_TIME)
        .to_string();
    (start, end)
}

fn opt_safe_string(obj: &Map<String, Value>, key: &str) -> String {
    match obj.get(key) {
        Some(Value::String(s)) => {
            let trimmed = s.trim();
            if trimmed.eq_ignore_ascii_case("null") {
                String::new()
            } else {
                trimmed.to_string()
            }
        }
        Some(Value::Number(n)) => n.to_string(),
        Some(Value::Bool(b)) => b.to_string(),
        _ => String::new(),
    }
}

fn opt_int(obj: &Map<String, Value>, key: &str) -> Option<i64> {
    match obj.get(key) {
        Some(Value::Number(n)) => n.as_i64().or_else(|| n.as_f64().map(|f| f as i64)),
        Some(Value::String(s)) => s.trim().parse::<i64>().ok(),
        _ => None,
    }
}

fn first_non_empty(candidates: &[String]) -> Option<String> {
    candidates
        .iter()
        .map(|s| s.trim())
        .find(|s| !s.is_empty())
        .map(str::to_string)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_canonical_v1(avatar: Option<&str>) -> String {
        let mut obj = json!({
            "format": FORMAT_V1,
            "friendName": "Mariana Souza",
            "courseName": "Ciência da Computação",
            "semester": "2026.2",
            "campusId": "op_cruzeiro",
            "courses": [
                {
                    "courseId": "bcc202_2026_2",
                    "code": "BCC202",
                    "name": "Estruturas de Dados I",
                    "departmentId": "decom"
                },
                {
                    "courseId": "mtm125_2026_2",
                    "code": "MTM125",
                    "name": "Equações Diferenciais",
                    "departmentId": "demat"
                }
            ],
            "slots": [
                {
                    "slotId": "slot_1",
                    "courseId": "bcc202_2026_2",
                    "dayOfWeek": 1,
                    "startTime": "08:00",
                    "endTime": "09:40",
                    "shortLocation": "ICEB · 101"
                },
                {
                    "slotId": "slot_2",
                    "courseId": "mtm125_2026_2",
                    "dayOfWeek": 3,
                    "startTime": "10:00",
                    "endTime": "11:40",
                    "shortLocation": "ICEB · 204"
                }
            ]
        });
        if let Some(av) = avatar {
            obj["avatarBase64"] = Value::String(av.to_string());
        }
        obj.to_string()
    }

    #[test]
    fn parse_canonical_v1_with_avatar_succeeds() {
        let av = STANDARD.encode(b"fake-png-avatar");
        let payload = sample_canonical_v1(Some(&av));
        let preview =
            parse_ufop_grade_preview(&payload, "grade_mariana.ufopgrade").expect("valid preview");

        assert_eq!(preview.friend_name, "Mariana Souza");
        assert_eq!(preview.course_name, "Ciência da Computação");
        assert_eq!(preview.semester, "2026.2");
        assert_eq!(preview.campus_id, "op_cruzeiro");
        assert_eq!(preview.course_count, 2);
        assert_eq!(preview.slot_count, 2);
        assert_eq!(preview.avatar_base64.as_deref(), Some(av.as_str()));
        assert_eq!(preview.source_label, "grade_mariana.ufopgrade");
    }

    #[test]
    fn parse_legacy_android_rust_and_ios_payloads() {
        let legacy_rust = r#"{
            "semester": "2027.1",
            "courses": [{
                "id": "fis105_2027_1",
                "department_id": "phys",
                "name": "Física I",
                "notes": "Código: FIS105"
            }],
            "schedule_slots": [{
                "id": "slot_r1",
                "course_id": "fis105_2027_1",
                "day_of_week": 4,
                "start_time": "13:30",
                "end_time": "15:10",
                "building": "ICEB",
                "room": "Sala 301",
                "short_location": ""
            }]
        }"#;
        let rust_preview = parse_ufop_grade_preview(legacy_rust, "").expect("legacy rust");
        assert_eq!(rust_preview.friend_name, "Amigo UFOP");
        assert_eq!(rust_preview.courses[0].code, "FIS105");
        assert_eq!(rust_preview.courses[0].department_id, "defis");
        assert_eq!(rust_preview.slots[0].short_location, "ICEB · 301");

        let legacy_ios = r#"{
            "semester": "2026.2",
            "activeCampusId": "op_cruzeiro",
            "disciplines": [
                {"id": "disc_bcc", "code": "BCC202", "name": "Estruturas de Dados I", "department": "Computação", "colorKey": "COMP_PURPLE"},
                {"id": "disc_fis", "code": "FIS105", "name": "Física I", "department": "Física", "colorKey": "PHYSICS_AMBER"}
            ],
            "timetableSlots": [
                {"id": "tt_1", "weekdayShort": "SEG", "timeRange": "08:00–09:40", "disciplineId": "disc_bcc", "roomLabel": "ICEB · 101"},
                {"id": "tt_2", "weekdayShort": "SÁB", "timeRange": "10:00-11:40", "disciplineId": "disc_fis", "roomLabel": "ICEB · 202"}
            ]
        }"#;
        let ios_preview = parse_ufop_grade_preview(legacy_ios, "").expect("legacy ios");
        assert_eq!(ios_preview.course_count, 2);
        assert_eq!(ios_preview.courses[0].department_id, "decom");
        assert_eq!(ios_preview.courses[1].department_id, "defis");
        assert_eq!(ios_preview.slots[0].day_of_week, 1);
        assert_eq!(ios_preview.slots[1].day_of_week, 6);
    }

    #[test]
    fn encode_and_decode_compact_qr_roundtrip_is_raw_deflate_and_strips_avatar() {
        let big_avatar = STANDARD.encode(vec![0x42u8; 4096]);
        let payload = sample_canonical_v1(Some(&big_avatar));
        let qr = encode_ufop_grade_qr(&payload).expect("encode qr");

        assert!(qr.starts_with(QR_PREFIX));
        assert!(qr.len() < 500, "QR inesperado: {} chars", qr.len());
        let body = qr.strip_prefix(QR_PREFIX).unwrap();
        assert!(!body.contains('='));
        assert!(!body.contains('+'));
        assert!(!body.contains('/'));

        // Confirma ausência de header zlib (0x78 0x9C) -> RFC 1951 raw deflate puro
        let compressed = URL_SAFE_NO_PAD.decode(body).unwrap();
        assert!(compressed.len() > 2);
        assert!(!(compressed[0] == 0x78 && compressed[1] == 0x9C));

        let decoded = decode_ufop_grade_qr(&qr).expect("decode qr");
        let parsed_val: Value = serde_json::from_str(&decoded).unwrap();
        assert!(parsed_val.get("avatarBase64").is_none());
        assert_eq!(parsed_val["format"], FORMAT_V1);
        assert_eq!(parsed_val["friendName"], "Mariana Souza");
        assert_eq!(parsed_val["slots"][0]["slotId"], "qr_1");

        let preview = parse_ufop_grade_preview(&qr, "").expect("preview from qr");
        assert_eq!(preview.source_label, "QR Code");
        assert_eq!(preview.avatar_base64, None);
        assert_eq!(preview.course_count, 2);
        assert_eq!(preview.slot_count, 2);
    }

    #[test]
    fn rejects_empty_invalid_oversized_and_null_strings() {
        assert!(parse_ufop_grade_preview("", "").is_err());
        assert!(parse_ufop_grade_preview("   \n\t ", "").is_err());
        assert!(parse_ufop_grade_preview("not json", "").is_err());
        assert!(
            parse_ufop_grade_preview(r#"{"format":"ufopgrade-v2","courses":[],"slots":[]}"#, "")
                .is_err()
        );
        assert!(
            parse_ufop_grade_preview(r#"{"format":"ufopgrade-v1","courses":[],"slots":[]}"#, "")
                .is_err()
        );
        assert!(decode_ufop_grade_qr("INVALID:abc").is_err());
        assert!(decode_ufop_grade_qr(QR_PREFIX).is_err());
        assert!(decode_ufop_grade_qr("UFOPG1:!!!bad!!!").is_err());
        assert!(decode_ufop_grade_qr("UFOPG1:YWJjZGVm").is_err());

        let oversized = "x".repeat(MAX_PAYLOAD_BYTES + 1);
        assert!(parse_ufop_grade_preview(&oversized, "").is_err());

        let null_fields = r#"{
            "format": "ufopgrade-v1",
            "friendName": null,
            "courseName": "null",
            "avatarBase64": "null",
            "semester": null,
            "courses": [{"courseId":"bcc101","code":"BCC101","name":"Algoritmos","departmentId":"decom"}],
            "slots": []
        }"#;
        let preview = parse_ufop_grade_preview(null_fields, "").expect("null fields");
        assert_eq!(preview.friend_name, "Amigo UFOP");
        assert_eq!(preview.course_name, "");
        assert_eq!(preview.semester, "2026.2");
        assert_eq!(preview.avatar_base64, None);
    }

    #[test]
    fn filename_sanitization_matches_ios_parity() {
        assert_eq!(
            sanitize_grade_filename_token("João André da Silva"),
            "joao_andre_da_silva"
        );
        assert_eq!(sanitize_grade_filename_token("   "), "estudante_ufop");
        assert_eq!(
            suggested_grade_filename("Ana Clara"),
            "grade_ana_clara.ufopgrade"
        );
    }
}
