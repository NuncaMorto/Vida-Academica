//! Parsers de texto puro para documentos acadêmicos oficiais da UFOP:
//! 1. Atestado de Matrícula (`parse_enrollment_certificate_text`)
//! 2. Plano de Ensino / Ementa (`parse_syllabus_text`, `parse_syllabus_auto_detect_text`)
//! 3. Histórico Escolar + CRE (`parse_academic_transcript_text`, `compute_transcript_cre_report`)
//! 4. Calendário Acadêmico (`parse_academic_calendar_text`)
//!
//! A extração de PDF → texto permanece nativa (PDFBox no Android, PDFKit no iOS).
//! Rust recebe `String` e retorna estruturas tipadas via UniFFI com paridade 100% Android ↔ iOS.

use std::collections::{BTreeMap, HashMap, HashSet};
use std::sync::OnceLock;

use chrono::{Datelike, NaiveDate};
use regex_lite::Regex;

use crate::CampusError;
use crate::domain::grade_codec::department_id_for_course_code;
use crate::domain::text_normalizer::{
    derive_course_code_fallback, normalize_search_text, normalize_ufop_portuguese_text,
    strip_diacritics_lower,
};

// ── Modelos UniFFI Exportados ──────────────────────────────────────────────────────────────────

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct ParsedEnrollmentCourse {
    pub code: String,
    pub turma: String,
    pub name: String,
    pub building: String,
    pub language: String,
    pub is_ead: bool,
    pub department_id: String,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct ParsedEnrollmentGridToken {
    pub course_code: String,
    pub turma: String,
    pub kind: String,
    pub day_of_week: u32,
    pub start_time: String,
    pub end_time: String,
    pub has_ead_marker: bool,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct ParsedEnrollmentMergedSlot {
    pub course_code: String,
    pub turma: String,
    pub day_of_week: u32,
    pub start_time: String,
    pub end_time: String,
    pub kind: String,
    pub weight: u32,
    pub has_ead_marker: bool,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct ParsedEnrollmentCertificate {
    pub semester: String,
    pub student_name: Option<String>,
    pub registration_number: Option<String>,
    pub course_name: Option<String>,
    pub campus_id: Option<String>,
    pub campus_name: Option<String>,
    pub semester_start_date: Option<String>,
    pub semester_end_date: Option<String>,
    pub courses: Vec<ParsedEnrollmentCourse>,
    pub grid_tokens: Vec<ParsedEnrollmentGridToken>,
    pub merged_slots: Vec<ParsedEnrollmentMergedSlot>,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct SyllabusCourseCandidate {
    pub course_id: String,
    pub code: String,
    pub name: String,
    pub notes: String,
    pub semester: String,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct ParsedSyllabusAssessment {
    pub title: String,
    pub kind: String,
    pub due_date: String,
    pub due_time: String,
    pub day_number: String,
    pub month_short: String,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct ParsedSyllabusReport {
    pub matched_course: bool,
    pub matched_course_id: Option<String>,
    pub detected_code: Option<String>,
    pub detected_title: Option<String>,
    pub extracted_professor: String,
    pub has_grade_distribution: bool,
    pub has_assessment_dates: bool,
    pub assessments: Vec<ParsedSyllabusAssessment>,
    pub warning_message: Option<String>,
    pub error_message: Option<String>,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq)]
pub struct ParsedTranscriptEntry {
    pub id: String,
    pub semester: String,
    pub code: String,
    pub name: String,
    pub workload_hours: u32,
    pub grade: Option<f64>,
    pub absences: u32,
    pub total_classes: u32,
    pub status: String,
    pub professor: String,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq)]
pub struct ParsedTranscriptDocument {
    pub full_name: Option<String>,
    pub registration_number: Option<String>,
    pub course_name: Option<String>,
    pub total_required_hours: Option<u32>,
    pub completed_hours: Option<u32>,
    pub entries: Vec<ParsedTranscriptEntry>,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq)]
pub struct TranscriptSimulationCourse {
    pub workload_hours: u32,
    pub grade: f64,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq)]
pub struct TranscriptSemesterSummary {
    pub semester: String,
    pub cre: f64,
    pub total_workload_hours: u32,
    pub approved_count: u32,
    pub failed_count: u32,
    pub in_progress_count: u32,
    pub courses: Vec<ParsedTranscriptEntry>,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq)]
pub struct TranscriptCreReport {
    pub overall_cre: f64,
    pub total_required_hours: u32,
    pub completed_hours: u32,
    pub total_approved: u32,
    pub total_failed_by_grade: u32,
    pub total_failed_by_absence: u32,
    pub semesters: Vec<TranscriptSemesterSummary>,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct ParsedCalendarEvent {
    pub id: String,
    pub semester: String,
    pub event_date: String,
    pub day_number: String,
    pub month_short: String,
    pub title: String,
    pub category: String,
}

// ── Helpers Compartilhados ─────────────────────────────────────────────────────────────────────

const NON_COURSE_CODE_PREFIXES: &[&str] = &[
    "CEP", "CPF", "CNPJ", "UFOP", "ICEB", "ICEA", "ICHS", "ICSA", "MEC", "SISU", "ENEM", "SALA",
    "BLOC", "BLOCO", "LAB",
];

fn collapse_whitespace(raw: &str) -> String {
    raw.split_whitespace().collect::<Vec<_>>().join(" ")
}

fn is_ead_indicator(raw: &str) -> bool {
    let norm = normalize_search_text(raw);
    if norm.is_empty() {
        return false;
    }
    static RE_EAD: OnceLock<Regex> = OnceLock::new();
    let re = RE_EAD.get_or_init(|| {
        Regex::new(r"(?i)\b(?:ensino\s+a\s+distancia|educacao\s+a\s+distancia|a\s+distancia|e\.?\s*a\.?\s*d\.?|cead|ava|moodle|online|virtual|remot[ao])\b")
            .expect("re")
    });
    re.is_match(&norm)
}

fn parse_portuguese_month_number(raw: &str) -> Option<u32> {
    match normalize_search_text(raw).trim_end_matches('.') {
        "janeiro" | "jan" => Some(1),
        "fevereiro" | "fev" => Some(2),
        "marco" | "mar" => Some(3),
        "abril" | "abr" => Some(4),
        "maio" | "mai" => Some(5),
        "junho" | "jun" => Some(6),
        "julho" | "jul" => Some(7),
        "agosto" | "ago" => Some(8),
        "setembro" | "set" => Some(9),
        "outubro" | "out" => Some(10),
        "novembro" | "nov" => Some(11),
        "dezembro" | "dez" => Some(12),
        _ => None,
    }
}

fn month_short_pt(month: u32) -> &'static str {
    match month {
        1 => "JAN",
        2 => "FEV",
        3 => "MAR",
        4 => "ABR",
        5 => "MAI",
        6 => "JUN",
        7 => "JUL",
        8 => "AGO",
        9 => "SET",
        10 => "OUT",
        11 => "NOV",
        12 => "DEZ",
        _ => "",
    }
}

fn parse_due_date_parts(iso_date: &str) -> Option<(String, String, String)> {
    let trimmed = iso_date.trim();
    let prefix = trimmed.get(..10).unwrap_or(trimmed);
    let d = NaiveDate::parse_from_str(prefix, "%Y-%m-%d").ok()?;
    let day = format!("{:02}", d.day());
    let month_short = month_short_pt(d.month());
    if month_short.is_empty() {
        return None;
    }
    Some((
        d.format("%Y-%m-%d").to_string(),
        day,
        month_short.to_string(),
    ))
}

fn parse_portuguese_long_date(day_str: &str, month_str: &str, year_str: &str) -> Option<String> {
    let day: u32 = day_str.trim().parse().ok()?;
    let year: i32 = year_str.trim().parse().ok()?;
    let month = parse_portuguese_month_number(month_str)?;
    NaiveDate::from_ymd_opt(year, month, day).map(|d| d.format("%Y-%m-%d").to_string())
}

fn normalize_year(raw: Option<&str>, default_year: u32) -> i32 {
    let Some(s) = raw.map(str::trim).filter(|s| !s.is_empty()) else {
        return default_year as i32;
    };
    let Ok(parsed) = s.parse::<i32>() else {
        return default_year as i32;
    };
    if (0..=99).contains(&parsed) {
        2000 + parsed
    } else if (1900..=2100).contains(&parsed) {
        parsed
    } else {
        default_year as i32
    }
}

fn parse_minutes(hhmm: &str) -> Option<u32> {
    let (h_str, m_str) = hhmm.trim().split_once(':')?;
    let h: u32 = h_str.parse().ok()?;
    let m: u32 = m_str.parse().ok()?;
    if h > 23 || m > 59 {
        return None;
    }
    Some(h * 60 + m)
}

fn normalize_dedup_key(raw: &str) -> String {
    normalize_search_text(raw)
        .split(|c: char| !c.is_ascii_alphanumeric())
        .filter(|s| !s.is_empty())
        .collect::<Vec<_>>()
        .join(" ")
}

fn resolve_campus_from_text(text: &str) -> Option<(&'static str, &'static str)> {
    let norm = normalize_search_text(text);
    if norm.contains("ouro preto") || norm.contains("cruzeiro") {
        Some(("op_cruzeiro", "Ouro Preto"))
    } else if norm.contains("mariana") || norm.contains("ichs") || norm.contains("icsa") {
        Some(("mar_ichs", "Mariana"))
    } else if norm.contains("monlevade") || norm.contains("icea") {
        Some(("jm_icea", "João Monlevade"))
    } else {
        None
    }
}

fn pretty_building_name(raw: &str) -> String {
    let trimmed = raw.trim();
    match normalize_search_text(trimmed).as_str() {
        "iceb" | "icea" | "ichs" | "icsa" | "emed" | "efar" | "edtm" | "enut" | "cedufop"
        | "decom" | "defis" | "demat" | "degeo" | "deart" | "depro" | "cead" => {
            trimmed.to_uppercase()
        }
        "escola de minas" | "em" => "Escola de Minas".to_string(),
        "bloco de salas" => "Bloco de Salas".to_string(),
        _ => normalize_ufop_portuguese_text(trimmed),
    }
}

fn clean_extracted_title(raw: &str) -> String {
    let mut s = raw.replace("()", " ").replace("[]", " ");
    static RE_EMPTY_PARENS: OnceLock<Regex> = OnceLock::new();
    let re_ep = RE_EMPTY_PARENS.get_or_init(|| Regex::new(r"\(\s*\)|\[\s*\]").expect("re"));
    s = re_ep.replace_all(&s, " ").into_owned();
    let trim_chars: &[char] = &[
        ' ', '\t', '\r', '\n', '.', ',', ';', ':', '-', '–', '—', '•', '·', '|', '/', '*',
    ];
    let trimmed = s.trim_matches(trim_chars);
    collapse_whitespace(trimmed)
}

fn is_bare_date_line(cleaned_title: &str) -> bool {
    if cleaned_title.trim().is_empty() {
        return true;
    }
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE.get_or_init(|| {
        Regex::new(r"^(?:seg(?:unda)?|ter(?:ca)?|qua(?:rta)?|qui(?:nta)?|sex(?:ta)?|sab(?:ado)?|dom(?:ingo)?|\d{1,2}:\d{2})$")
            .expect("re")
    });
    re.is_match(&normalize_search_text(cleaned_title))
}

fn extract_real_ufop_course_code(raw: &str) -> Option<String> {
    let clean = raw.trim().to_uppercase();
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE.get_or_init(|| Regex::new(r"^[A-Z]{2,4}\d{3,4}[A-Z]?$").expect("re"));
    if !re.is_match(&clean) {
        return None;
    }
    let prefix: String = clean
        .chars()
        .take_while(|c| c.is_ascii_alphabetic())
        .collect();
    if NON_COURSE_CODE_PREFIXES.contains(&prefix.as_str()) {
        None
    } else {
        Some(clean)
    }
}

// ── 1. Parser de Atestado de Matrícula ─────────────────────────────────────────────────────────

/// Interpreta o texto extraído de um Atestado de Matrícula da UFOP (metadados, tabela de
/// disciplinas, grade horária por colunas e slots consecutivos mesclados).
pub fn parse_enrollment_certificate_text(
    raw_text: &str,
) -> Result<ParsedEnrollmentCertificate, CampusError> {
    let raw_lines: Vec<String> = raw_text.lines().map(str::to_string).collect();
    let lines: Vec<String> = raw_lines
        .iter()
        .map(|l| collapse_whitespace(l))
        .filter(|l| !l.is_empty())
        .collect();
    if lines.is_empty() {
        return Err(CampusError::InvalidInput(
            "Texto do Atestado de Matrícula está vazio.".to_string(),
        ));
    }

    let joined = lines.join("\n");
    let collapsed = lines.join(" ");

    static RE_SEM: OnceLock<Regex> = OnceLock::new();
    let re_sem = RE_SEM.get_or_init(|| {
        Regex::new(r"(?i)ATESTADO\s+DE\s+MATR[IÍ]CULA\s+(\d{4})[/.](\d)").expect("re")
    });
    let semester = re_sem
        .captures(&collapsed)
        .map(|c| format!("{}.{}", &c[1], &c[2]))
        .unwrap_or_else(|| "2026.2".to_string());

    static RE_NAME: OnceLock<Regex> = OnceLock::new();
    let re_name = RE_NAME
        .get_or_init(|| Regex::new(r"(?i)Atestamos\s+que\s+(.+?)\s+matr[ií]cula\b").expect("re"));
    let student_name = re_name
        .captures(&collapsed)
        .and_then(|c| c.get(1))
        .map(|m| m.as_str().trim())
        .filter(|s| !s.is_empty())
        .map(normalize_ufop_portuguese_text);

    static RE_REG1: OnceLock<Regex> = OnceLock::new();
    static RE_REG2: OnceLock<Regex> = OnceLock::new();
    let re_reg1 = RE_REG1
        .get_or_init(|| Regex::new(r"(?i)matr[ií]cula\s+n[º°o.]+\s*([\d.\-/]+)").expect("re"));
    let re_reg2 = RE_REG2.get_or_init(|| Regex::new(r"\b(\d{2}\.\d\.\d{3,5})\b").expect("re"));
    let registration_number = re_reg1
        .captures(&collapsed)
        .or_else(|| re_reg2.captures(&collapsed))
        .and_then(|c| c.get(1))
        .map(|m| m.as_str().trim_end_matches([',', '.', ';']).to_string())
        .filter(|s| !s.is_empty());

    static RE_COURSE: OnceLock<Regex> = OnceLock::new();
    let re_course =
        RE_COURSE.get_or_init(|| Regex::new(r"(?i)no\s+curso\s+de\s+(.+?),\s*cuja\b").expect("re"));
    let course_name = re_course
        .captures(&collapsed)
        .and_then(|c| c.get(1))
        .map(|m| m.as_str().trim())
        .filter(|s| !s.is_empty())
        .map(normalize_ufop_portuguese_text);

    static RE_CAMPUS: OnceLock<Regex> = OnceLock::new();
    let re_campus = RE_CAMPUS.get_or_init(|| {
        Regex::new(r"(?i)no\s+campus\s+([A-Za-zÀ-ú\s]+?)(?:\.|,|\s+Hor[aá]rio|$)").expect("re")
    });
    let (campus_id, campus_name) = re_campus
        .captures(&collapsed)
        .and_then(|c| c.get(1))
        .and_then(|m| resolve_campus_from_text(m.as_str()))
        .map(|(id, city)| (Some(id.to_string()), Some(city.to_string())))
        .unwrap_or((None, None));

    static RE_START: OnceLock<Regex> = OnceLock::new();
    static RE_END: OnceLock<Regex> = OnceLock::new();
    let re_start = RE_START.get_or_init(|| {
        Regex::new(r"(?i)In[ií]cio\s+das\s+Aulas:\s*(\d{1,2})\s+de\s+([A-Za-zÀ-ú]+)\s+de\s+(\d{4})")
            .expect("re")
    });
    let re_end = RE_END.get_or_init(|| {
        Regex::new(
            r"(?i)T[eé]rmino\s+das\s+Aulas:\s*(\d{1,2})\s+de\s+([A-Za-zÀ-ú]+)\s+de\s+(\d{4})",
        )
        .expect("re")
    });
    let semester_start_date = re_start
        .captures(&joined)
        .and_then(|c| parse_portuguese_long_date(&c[1], &c[2], &c[3]));
    let semester_end_date = re_end
        .captures(&joined)
        .and_then(|c| parse_portuguese_long_date(&c[1], &c[2], &c[3]));

    let mut courses = parse_enrollment_course_table(&lines);
    let grid_tokens = parse_enrollment_grid_tokens(&raw_lines);

    if courses.is_empty() && !grid_tokens.is_empty() {
        let mut seen = HashSet::new();
        for tok in &grid_tokens {
            if seen.insert(tok.course_code.clone()) {
                courses.push(ParsedEnrollmentCourse {
                    code: tok.course_code.clone(),
                    turma: tok.turma.clone(),
                    name: tok.course_code.clone(),
                    building: if tok.has_ead_marker {
                        "A distância (EAD)".to_string()
                    } else {
                        "Campus UFOP".to_string()
                    },
                    language: "PORTUGUÊS".to_string(),
                    is_ead: tok.has_ead_marker,
                    department_id: department_id_for_course_code(&tok.course_code).to_string(),
                });
            }
        }
    }

    if courses.is_empty() {
        return Err(CampusError::InvalidInput(
            "Não foi possível identificar disciplinas neste Atestado de Matrícula da UFOP."
                .to_string(),
        ));
    }

    let merged_slots = merge_consecutive_grid_tokens(&grid_tokens);

    Ok(ParsedEnrollmentCertificate {
        semester,
        student_name,
        registration_number,
        course_name,
        campus_id,
        campus_name,
        semester_start_date,
        semester_end_date,
        courses,
        grid_tokens,
        merged_slots,
    })
}

fn parse_enrollment_course_table(lines: &[String]) -> Vec<ParsedEnrollmentCourse> {
    static RE_STRICT: OnceLock<Regex> = OnceLock::new();
    static RE_FALLBACK: OnceLock<Regex> = OnceLock::new();
    let re_strict = RE_STRICT.get_or_init(|| {
        let known_buildings = concat!(
            r"ENSINO\s+[AÀ]\s+DIST[AÂ]NCIA|[AÀ]\s+DIST[AÂ]NCIA|E\.A\.D\.|EAD|CEAD|AVA|MOODLE|",
            r"ONLINE|VIRTUAL|REMOT[AO]|ICEB(?:\s*\(?(?:I|II|III)\)?)?|BLOCO\s+DE\s+SALAS|",
            r"ESCOLA\s+DE\s+MINAS|ICHS|ICSA|ICEA|EMED|EFAR|EDTM|ENUT|CEDUFOP|DECOM|DEFIS|",
            r"DEMAT|DEGEO|DEPRO|DECAT|DECIV|DEURB|DEART|DEMUS|DELET|DEEDU|DEPED|DEFAR|DENUT|",
            r"DEENF|DEMED|DEBIO|DEQUI|DEAMB|DEARQ|DEHIS|DEDIR|DEECO|DEJOR|DESSO|DETUR|DEELT|",
            r"DEMEC|DEMET|DEMIN|DECSI|DECEA|DEENP|DEALI|DEFIL|EM"
        );
        let pat = format!(
            r"(?i)^([A-Z]{{3}}\d{{3}}[A-Z]?)\s+(\d{{1,3}})\s+(.+?)\s+({known_buildings})\s+(PORTUGU[EÊ]S|INGL[EÊ]S|ESPANHOL)\b"
        );
        Regex::new(&pat).expect("re")
    });
    let re_fallback = RE_FALLBACK.get_or_init(|| {
        Regex::new(r"(?i)^([A-Z]{3}\d{3}[A-Z]?)\s+(\d{1,3})\s+(.+?)\s+([A-Z0-9]{2,12})\s+(PORTUGU[EÊ]S|INGL[EÊ]S|ESPANHOL)\b")
            .expect("re")
    });

    let mut out = Vec::new();
    let mut seen = HashSet::new();
    for line in lines {
        let Some(caps) = re_strict
            .captures(line)
            .or_else(|| re_fallback.captures(line))
        else {
            continue;
        };
        let code = caps[1].to_uppercase();
        if !seen.insert(code.clone()) {
            continue;
        }
        let turma = caps[2].trim().to_string();
        let raw_title = caps[3].trim();
        let raw_building = caps[4].trim();
        let language = caps[5].trim().to_string();
        let is_ead =
            is_ead_indicator(raw_building) || is_ead_indicator(raw_title) || is_ead_indicator(line);
        let building = if is_ead {
            "A distância (EAD)".to_string()
        } else {
            pretty_building_name(raw_building)
        };
        out.push(ParsedEnrollmentCourse {
            department_id: department_id_for_course_code(&code).to_string(),
            code,
            turma,
            name: normalize_ufop_portuguese_text(raw_title),
            building,
            language,
            is_ead,
        });
    }
    out
}

fn parse_enrollment_grid_tokens(raw_lines: &[String]) -> Vec<ParsedEnrollmentGridToken> {
    let header_line = raw_lines.iter().find(|line| {
        let norm = normalize_search_text(line);
        norm.contains("segunda") && norm.contains("terca")
    });

    let mut header_day_centers: Vec<(u32, f32)> = Vec::new();
    if let Some(hl) = header_line {
        let norm_header = strip_diacritics_lower(hl);
        let day_names = [
            (1u32, "segunda"),
            (2, "terca"),
            (3, "quarta"),
            (4, "quinta"),
            (5, "sexta"),
            (6, "sabado"),
        ];
        for (day, name) in day_names {
            if let Some(byte_idx) = norm_header.find(name) {
                let char_idx = norm_header[..byte_idx].chars().count();
                header_day_centers.push((day, (char_idx as f32) + (name.len() as f32) * 0.5));
            }
        }
    }
    let has_aligned = header_line
        .map(|h| h.contains("  ") || h.contains('\t'))
        .unwrap_or(false);

    static RE_ROW: OnceLock<Regex> = OnceLock::new();
    static RE_TOK: OnceLock<Regex> = OnceLock::new();
    let re_row =
        RE_ROW.get_or_init(|| Regex::new(r"^\s*(\d{2}:\d{2})\s*-\s*(\d{2}:\d{2})\b").expect("re"));
    let re_tok = RE_TOK.get_or_init(|| {
        Regex::new(r"(?i)([A-Z]{3}\d{3}[A-Z]?)\s*-\s*(\d{1,3})\s*([TP])").expect("re")
    });

    let mut tokens = Vec::new();
    for line in raw_lines {
        let Some(row_caps) = re_row.captures(line) else {
            continue;
        };
        let start_time = row_caps[1].to_string();
        let end_time = row_caps[2].to_string();
        let matches: Vec<_> = re_tok.captures_iter(line).collect();
        for (idx, caps) in matches.iter().enumerate() {
            let full = caps.get(0).unwrap();
            let day_of_week = if has_aligned && !header_day_centers.is_empty() {
                let start_char = line[..full.start()].chars().count();
                let len_char = full.as_str().chars().count();
                let center = (start_char as f32) + (len_char as f32) * 0.5;
                header_day_centers
                    .iter()
                    .min_by(|a, b| (a.1 - center).abs().total_cmp(&(b.1 - center).abs()))
                    .map(|(d, _)| *d)
                    .unwrap_or(((idx + 1) as u32).clamp(1, 6))
            } else {
                ((idx + 1) as u32).clamp(1, 6)
            };
            let slice_end = matches
                .get(idx + 1)
                .and_then(|next| next.get(0))
                .map(|m| m.start())
                .unwrap_or(line.len());
            let local_slice = &line[full.start()..slice_end];
            tokens.push(ParsedEnrollmentGridToken {
                course_code: caps[1].to_uppercase(),
                turma: caps[2].to_string(),
                kind: caps[3].to_uppercase(),
                day_of_week,
                start_time: start_time.clone(),
                end_time: end_time.clone(),
                has_ead_marker: is_ead_indicator(local_slice),
            });
        }
    }
    tokens
}

fn merge_consecutive_grid_tokens(
    tokens: &[ParsedEnrollmentGridToken],
) -> Vec<ParsedEnrollmentMergedSlot> {
    if tokens.is_empty() {
        return Vec::new();
    }
    let mut by_course: BTreeMap<String, Vec<&ParsedEnrollmentGridToken>> = BTreeMap::new();
    for t in tokens {
        by_course.entry(t.course_code.clone()).or_default().push(t);
    }

    let mut all_merged = Vec::new();
    for (course_code, mut list) in by_course {
        let mut seen = HashSet::new();
        list.retain(|t| {
            seen.insert(format!(
                "{}|{}|{}|{}",
                t.day_of_week, t.start_time, t.end_time, t.kind
            ))
        });
        list.sort_by(|a, b| {
            a.day_of_week
                .cmp(&b.day_of_week)
                .then_with(|| {
                    parse_minutes(&a.start_time)
                        .unwrap_or(u32::MAX)
                        .cmp(&parse_minutes(&b.start_time).unwrap_or(u32::MAX))
                })
                .then_with(|| a.start_time.cmp(&b.start_time))
        });

        let mut merged: Vec<ParsedEnrollmentMergedSlot> = Vec::new();
        for tok in list {
            let can_merge = merged.last().is_some_and(|prev| {
                prev.day_of_week == tok.day_of_week
                    && prev.kind == tok.kind
                    && parse_minutes(&prev.end_time)
                        .zip(parse_minutes(&tok.start_time))
                        .is_some_and(|(pe, ns)| ns >= pe && ns - pe <= 20)
            });
            if can_merge {
                if let Some(prev) = merged.last_mut() {
                    prev.end_time = tok.end_time.clone();
                    prev.weight += 1;
                    prev.has_ead_marker = prev.has_ead_marker || tok.has_ead_marker;
                }
            } else {
                merged.push(ParsedEnrollmentMergedSlot {
                    course_code: course_code.clone(),
                    turma: tok.turma.clone(),
                    day_of_week: tok.day_of_week,
                    start_time: tok.start_time.clone(),
                    end_time: tok.end_time.clone(),
                    kind: tok.kind.clone(),
                    weight: 1,
                    has_ead_marker: tok.has_ead_marker,
                });
            }
        }
        all_merged.extend(merged);
    }
    all_merged
}

// ── 2. Extração de Datas (compartilhada entre Calendário e Ementa) ─────────────────────────────

#[derive(Debug, Clone)]
struct ParsedLineDate {
    iso_date: String,
    remaining_title: String,
    is_bare_date: bool,
    extracted_time: Option<String>,
}

fn find_valid_date_ranges_in_segment(segment: &str, default_year: u32) -> Vec<(usize, usize)> {
    let mut ranges: Vec<(usize, usize)> = Vec::new();

    static RE_LONG: OnceLock<Regex> = OnceLock::new();
    let re_long = RE_LONG.get_or_init(|| {
        Regex::new(r"(?i)\b(\d{1,2})(?:\s*(?:a|e|at[eé]|-|–)\s*\d{1,2})?\s+de\s+([A-Za-zÀ-ú]{3,12})\.?(?:\s+de\s+(\d{2,4}))?\b")
            .expect("re")
    });
    for caps in re_long.captures_iter(segment) {
        let Some(full) = caps.get(0) else { continue };
        let Ok(day) = caps[1].parse::<u32>() else {
            continue;
        };
        let Some(month) = parse_portuguese_month_number(&caps[2]) else {
            continue;
        };
        let year = normalize_year(caps.get(3).map(|m| m.as_str()), default_year);
        if NaiveDate::from_ymd_opt(year, month, day).is_some() {
            ranges.push((full.start(), full.end()));
        }
    }

    static RE_NUM: OnceLock<Regex> = OnceLock::new();
    static RE_SCORE_SUFFIX: OnceLock<Regex> = OnceLock::new();
    static RE_SCORE_PREFIX: OnceLock<Regex> = OnceLock::new();
    static RE_RANGE_TAIL: OnceLock<Regex> = OnceLock::new();
    let re_num =
        RE_NUM.get_or_init(|| Regex::new(r"(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?").expect("re"));
    let re_score_suffix =
        RE_SCORE_SUFFIX.get_or_init(|| Regex::new(r"(?i)^\s*(?:pts?|pontos?|%)\b").expect("re"));
    let re_score_prefix = RE_SCORE_PREFIX.get_or_init(|| {
        Regex::new(r"(?i)(?:nota|valor|peso|escore|pontua[çc][aã]o)\s*[:=]?\s*$").expect("re")
    });
    let re_range_tail = RE_RANGE_TAIL.get_or_init(|| {
        Regex::new(r"(?i)^\s*(?:a|at[eé]|-|–|—)\s*\d{1,2}/\d{1,2}(?:/\d{2,4})?\b").expect("re")
    });

    let bytes = segment.as_bytes();
    let mut skip_until = 0usize;
    for caps in re_num.captures_iter(segment) {
        let Some(full) = caps.get(0) else { continue };
        if full.start() < skip_until {
            continue;
        }
        if full.start() > 0 && bytes[full.start() - 1].is_ascii_digit() {
            continue;
        }
        if full.end() < bytes.len() && bytes[full.end()].is_ascii_digit() {
            continue;
        }
        let before = &segment[..full.start()];
        let after = &segment[full.end()..];
        if re_score_prefix.is_match(before) || re_score_suffix.is_match(after) {
            continue;
        }
        let Ok(day) = caps[1].parse::<u32>() else {
            continue;
        };
        let Ok(month) = caps[2].parse::<u32>() else {
            continue;
        };
        let year = normalize_year(caps.get(3).map(|m| m.as_str()), default_year);
        if NaiveDate::from_ymd_opt(year, month, day).is_none() {
            continue;
        }
        let end = if let Some(rt) = re_range_tail.find(after) {
            full.end() + rt.end()
        } else {
            full.end()
        };
        skip_until = end;
        ranges.push((full.start(), end));
    }

    static RE_ISO: OnceLock<Regex> = OnceLock::new();
    let re_iso = RE_ISO.get_or_init(|| Regex::new(r"\b(20\d{2})-(\d{2})-(\d{2})\b").expect("re"));
    for m in re_iso.find_iter(segment) {
        if NaiveDate::parse_from_str(m.as_str(), "%Y-%m-%d").is_ok()
            && !ranges.iter().any(|&(s, e)| s < m.end() && m.start() < e)
        {
            ranges.push((m.start(), m.end()));
        }
    }

    ranges.sort_by_key(|r| r.0);
    ranges
}

fn extract_date_from_segment(
    segment: &str,
    default_year: u32,
    fallback_month: Option<u32>,
) -> Option<ParsedLineDate> {
    static RE_TIME: OnceLock<Regex> = OnceLock::new();
    let re_time =
        RE_TIME.get_or_init(|| Regex::new(r"\b([01]?\d|2[0-3]):([0-5]\d)\b").expect("re"));
    let extracted_time = re_time.captures(segment).map(|c| {
        let h: u32 = c[1].parse().unwrap_or(0);
        format!("{h:02}:{}", &c[2])
    });

    // 1. Data por extenso PT-BR
    static RE_LONG: OnceLock<Regex> = OnceLock::new();
    let re_long = RE_LONG.get_or_init(|| {
        Regex::new(r"(?i)\b(\d{1,2})(?:\s*(?:a|e|at[eé]|-|–)\s*\d{1,2})?\s+de\s+([A-Za-zÀ-ú]{3,12})\.?(?:\s+de\s+(\d{2,4}))?\b")
            .expect("re")
    });
    for caps in re_long.captures_iter(segment) {
        let Some(full) = caps.get(0) else { continue };
        let Ok(day) = caps[1].parse::<u32>() else {
            continue;
        };
        let Some(month) = parse_portuguese_month_number(&caps[2]) else {
            continue;
        };
        let year = normalize_year(caps.get(3).map(|m| m.as_str()), default_year);
        if let Some(date) = NaiveDate::from_ymd_opt(year, month, day) {
            let stripped = format!("{}{}", &segment[..full.start()], &segment[full.end()..]);
            let title = clean_extracted_title(&stripped);
            let bare = is_bare_date_line(&title);
            return Some(ParsedLineDate {
                iso_date: date.format("%Y-%m-%d").to_string(),
                remaining_title: title,
                is_bare_date: bare,
                extracted_time,
            });
        }
    }

    // 2. Data numérica DD/MM ou DD/MM/YYYY
    static RE_NUM: OnceLock<Regex> = OnceLock::new();
    static RE_SCORE_SUFFIX: OnceLock<Regex> = OnceLock::new();
    static RE_SCORE_PREFIX: OnceLock<Regex> = OnceLock::new();
    static RE_RANGE_TAIL: OnceLock<Regex> = OnceLock::new();
    let re_num =
        RE_NUM.get_or_init(|| Regex::new(r"(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?").expect("re"));
    let re_score_suffix =
        RE_SCORE_SUFFIX.get_or_init(|| Regex::new(r"(?i)^\s*(?:pts?|pontos?|%)\b").expect("re"));
    let re_score_prefix = RE_SCORE_PREFIX.get_or_init(|| {
        Regex::new(r"(?i)(?:nota|valor|peso|escore|pontua[çc][aã]o)\s*[:=]?\s*$").expect("re")
    });
    let re_range_tail = RE_RANGE_TAIL.get_or_init(|| {
        Regex::new(r"(?i)^\s*(?:a|at[eé]|-|–|—)\s*\d{1,2}/\d{1,2}(?:/\d{2,4})?\b").expect("re")
    });

    let bytes = segment.as_bytes();
    for caps in re_num.captures_iter(segment) {
        let Some(full) = caps.get(0) else { continue };
        if full.start() > 0 && bytes[full.start() - 1].is_ascii_digit() {
            continue;
        }
        if full.end() < bytes.len() && bytes[full.end()].is_ascii_digit() {
            continue;
        }
        let before = &segment[..full.start()];
        let after = &segment[full.end()..];
        if re_score_prefix.is_match(before) || re_score_suffix.is_match(after) {
            continue;
        }
        let Ok(day) = caps[1].parse::<u32>() else {
            continue;
        };
        let Ok(month) = caps[2].parse::<u32>() else {
            continue;
        };
        let year = normalize_year(caps.get(3).map(|m| m.as_str()), default_year);
        let Some(date) = NaiveDate::from_ymd_opt(year, month, day) else {
            continue;
        };
        let remove_end = if let Some(rt) = re_range_tail.find(after) {
            full.end() + rt.end()
        } else {
            full.end()
        };
        let stripped = format!("{}{}", &segment[..full.start()], &segment[remove_end..]);
        let title = clean_extracted_title(&stripped);
        let bare = is_bare_date_line(&title);
        return Some(ParsedLineDate {
            iso_date: date.format("%Y-%m-%d").to_string(),
            remaining_title: title,
            is_bare_date: bare,
            extracted_time,
        });
    }

    // 3. Data ISO YYYY-MM-DD
    static RE_ISO: OnceLock<Regex> = OnceLock::new();
    let re_iso = RE_ISO.get_or_init(|| Regex::new(r"\b(20\d{2})-(\d{2})-(\d{2})\b").expect("re"));
    if let Some(m) = re_iso.find(segment)
        && let Ok(date) = NaiveDate::parse_from_str(m.as_str(), "%Y-%m-%d")
    {
        let stripped = format!("{}{}", &segment[..m.start()], &segment[m.end()..]);
        let title = clean_extracted_title(&stripped);
        let bare = is_bare_date_line(&title);
        return Some(ParsedLineDate {
            iso_date: date.format("%Y-%m-%d").to_string(),
            remaining_title: title,
            is_bare_date: bare,
            extracted_time,
        });
    }

    // 4. Linha sob cabeçalho mensal no calendário (ex.: "02 - Finados")
    if let Some(month) = fallback_month {
        static RE_SEC_DAY: OnceLock<Regex> = OnceLock::new();
        static RE_UNIT_GUARD: OnceLock<Regex> = OnceLock::new();
        let re_sec = RE_SEC_DAY.get_or_init(|| {
            Regex::new(r"(?i)^\s*[•*-]?\s*(\d{1,2})(?:\s*(?:a|e|at[eé]|-|–)\s*\d{1,2})?\s*(?:[-–—:.|]|\s+)\s*([A-Za-zÀ-ú].+)$")
                .expect("re")
        });
        let re_guard = RE_UNIT_GUARD.get_or_init(|| {
            Regex::new(r"(?i)^(?:horas?|dias?|vagas?|pontos?|meses|anos?|%)\b").expect("re")
        });
        if let Some(caps) = re_sec.captures(segment) {
            let tail = caps[2].trim();
            if !re_guard.is_match(tail)
                && let Ok(day) = caps[1].parse::<u32>()
                && let Some(date) = NaiveDate::from_ymd_opt(default_year as i32, month, day)
            {
                let title = clean_extracted_title(tail);
                let bare = is_bare_date_line(&title);
                return Some(ParsedLineDate {
                    iso_date: date.format("%Y-%m-%d").to_string(),
                    remaining_title: title,
                    is_bare_date: bare,
                    extracted_time,
                });
            }
        }
    }

    None
}

// ── 3. Parser de Plano de Ensino / Ementa ──────────────────────────────────────────────────────

fn syllabus_eval_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?i)\b(?:prova|provas|p[1-9]|exame|exames|teste|testes|quiz|quizzes|tp\d*|trabalho|trabalhos|lista|listas|projeto|projetos|relatorio|relatorios|seminario|seminarios|avaliacao|avaliacoes|substitutiva|entrega|entregas|apresentacao)\b")
            .expect("re")
    })
}

fn syllabus_core_eval_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?i)\b(?:prova|provas|p[1-9]|exame|exames|teste|testes|quiz|quizzes|tp\d*|trabalho|trabalhos|lista|listas|projeto|projetos|relatorio|relatorios|seminario|seminarios|avaliacao|avaliacoes|substitutiva|reposicao|recuperacao|apresentacao)\b")
            .expect("re")
    })
}

fn syllabus_hard_noise_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(concat!(
            r"(?i)\b(?:bibliografia|referencias?|ementa|objetivos?|metodologia|criterios?|",
            r"media\s+final|media\s+semestral|nota\s+minima|calculo\s+da\s+(?:media|nota)|",
            r"frequencia|reprovad[oa]|reprovacao|aprovad[oa]|aprovacao|atestado|revisao|",
            r"segunda\s+chamada|2[aª]?\s+chamada|duvidas?|plantao|atendimento\s+ao\s+aluno|",
            r"vista\s+de\s+prova|devolucao\s+de\s+prova|divulgacao\s+de\s+notas|lancamento\s+de\s+notas|",
            r"feriado|recesso|nao\s+havera\s+aula|sem\s+aula|suspensao|resolucao|cepe|prograd|",
            r"regimento|plagio|plano\s+de\s+ensino|",
            r"apresentacao\s+d[eao]s?\s+(?:disciplina|curso|ementa|programa|professor|professora|docente|turma|alunos|estudantes|calendario|cronograma)|",
            r"sistema\s+de\s+avaliacao|forma\s+de\s+avaliacao|metodo\s+de\s+avaliacao|instrumentos?\s+de\s+avaliacao|distribuicao\s+de\s+pontos)\b"
        ))
        .expect("re")
    })
}

fn syllabus_leading_obs_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?i)^\s*(?:observac(?:ao|oes)|obs\.?|atencao|importante|nota)\s*[:\-]")
            .expect("re")
    })
}

fn syllabus_prose_clause_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(concat!(
            r"(?i)\b(?:sera\s+calculad|sera\s+atribuid|sera\s+considerad|sera\s+realizad[oa]|",
            r"serao\s+realizad[oa]s|devera\s+|deverao\s+|podera\s+|tera\s+direito|caso\s+o\s+aluno|",
            r"em\s+caso\s+de|no\s+caso\s+de|o\s+aluno\s+que|o\s+estudante\s+que|os\s+alunos\s+que|",
            r"nao\s+sera|mediante\s+|conforme\s+[oa]s?\b|nota\s+zero|totalizando\s+|composta\s+por|",
            r"equivalente\s+a\s+nota|salvo\s+justificativa|peso\s+na\s+media)\b"
        ))
        .expect("re")
    })
}

fn syllabus_prose_fragment_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(concat!(
            r"(?i)\b(?:a\s+entrega|as\s+entregas|pelos\s+alunos|pelas\s+alunas|os\s+alunos|as\s+alunas|",
            r"o\s+aluno|o\s+estudante|os\s+estudantes|devera\s+ser|deverao\s+ser|",
            r"sera\s+realizad[oa]|serao\s+realizad[oa]s|no\s+caso\s+de|em\s+caso\s+de|conforme\s+[oa]s?)\b"
        ))
        .expect("re")
    })
}

fn syllabus_structured_anchor_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(concat!(
            r"(?i)^\s*(?:(?:aula|semana|encontro|unidade|modulo|cap\.?)\s*\d+[a-zº°ª]?\s*[-–—:|.]*\s*)?",
            r"(?:p[1-9]\b|prova\b|exame\b|tp\d*\b|trabalho\b|seminario\b|lista\b|relatorio\b|projeto\b|teste\b|quiz\b|",
            r"(?:1|2|3|4|5)[aªºo]?\s+(?:prova|avaliacao|trabalho|lista|relatorio|seminario|teste)\b|",
            r"(?:primeira|segunda|terceira|quarta|quinta)\s+(?:prova|avaliacao|trabalho|lista|relatorio|seminario)\b|",
            r"avaliacao\s*(?:\d|i{1,3}|iv|final|substitutiva)\b|",
            r"entrega\s+d[eao]s?\s+(?:trabalho|tp|lista|relatorio|projeto)\b|",
            r"apresentacao\s+d[eao]s?\s+(?:seminario|trabalho|projeto)\b)"
        ))
        .expect("re")
    })
}

const DANGLING_TAIL_WORDS: &[&str] = &[
    "pelos", "pelas", "pelo", "pela", "das", "dos", "com", "para", "por", "de", "da", "do", "em",
    "na", "no", "nas", "nos", "a", "o", "as", "os", "ao", "aos", "que", "se", "ou", "e", "ate",
    "sobre", "entre", "sem", "sob",
];

fn extract_course_level_numeral(raw: &str) -> Option<u32> {
    static RE_LEAD_CODE: OnceLock<Regex> = OnceLock::new();
    static RE_LEVEL: OnceLock<Regex> = OnceLock::new();
    let re_lead = RE_LEAD_CODE
        .get_or_init(|| Regex::new(r"(?i)^\s*[A-Z]{2,4}\d{3,4}[A-Z]?\s*[-–—:]?\s*").expect("re"));
    let re_level =
        RE_LEVEL.get_or_init(|| Regex::new(r"\b(iv|iii|ii|i|v|1|2|3|4|5)\s*$").expect("re"));
    let cleaned = re_lead.replace(raw, "");
    let norm = normalize_search_text(&cleaned);
    let caps = re_level.captures(&norm)?;
    match &caps[1] {
        "i" | "1" => Some(1),
        "ii" | "2" => Some(2),
        "iii" | "3" => Some(3),
        "iv" | "4" => Some(4),
        "v" | "5" => Some(5),
        _ => None,
    }
}

fn extract_professor_from_syllabus(lines: &[String]) -> String {
    static RE_PROF: OnceLock<Regex> = OnceLock::new();
    static RE_NEXT_GUARD: OnceLock<Regex> = OnceLock::new();
    static RE_EMAIL: OnceLock<Regex> = OnceLock::new();
    static RE_TAIL: OnceLock<Regex> = OnceLock::new();
    static RE_PAREN_NOISE: OnceLock<Regex> = OnceLock::new();

    let re_prof = RE_PROF.get_or_init(|| {
        Regex::new(r"(?i)^(?:professor(?:\(a\)|a)?(?:\s+(?:respons[áa]vel|ministrante))?|docente(?:\(s\)|(?:\s+(?:respons[áa]vel|ministrante)))?|ministrante|respons[áa]vel(?:\s+pela\s+disciplina)?)\s*[:\-–]\s*(.*)$")
            .expect("re")
    });
    let re_next_guard = RE_NEXT_GUARD.get_or_init(|| {
        Regex::new(r"^(?:disciplina|codigo|turma|semestre|periodo|carga|ementa|departamento|horario|campus|objetivos?)\b")
            .expect("re")
    });
    let re_email = RE_EMAIL.get_or_init(|| Regex::new(r"\S+@\S+").expect("re"));
    let re_tail = RE_TAIL.get_or_init(|| {
        Regex::new(r"(?i)\s+(?:e-?mail|siape|carga\s+hor[áa]ria|turma|semestre|per[íi]odo|hor[áa]rio|departamento|depto\.?|campus|sala)\b.*$")
            .expect("re")
    });
    let re_paren = RE_PAREN_NOISE
        .get_or_init(|| Regex::new(r"(?i)\([^)]*(?:@|depto|ufop|siape)[^)]*\)").expect("re"));

    let noise = [
        "a definir",
        "nao informado",
        "sem professor",
        "pendente",
        "n/a",
        "ufop",
        "departamento",
        "colegiado",
        "coordenacao",
        "assinatura",
        "chefia",
    ];

    let limit = lines.len().min(60);
    for i in 0..limit {
        let Some(caps) = re_prof.captures(&lines[i]) else {
            continue;
        };
        let mut candidate = caps[1].trim().to_string();
        if candidate.is_empty() && i + 1 < lines.len() {
            let next = &lines[i + 1];
            if !next.contains(':') && !re_next_guard.is_match(&normalize_search_text(next)) {
                candidate = next.clone();
            }
        }
        candidate = re_email.replace_all(&candidate, " ").into_owned();
        candidate = re_tail.replace(&candidate, "").into_owned();
        if let Some((before, _)) = candidate.split_once('|') {
            candidate = before.to_string();
        }
        if let Some((before, _)) = candidate.split_once(';') {
            candidate = before.to_string();
        }
        candidate = re_paren.replace_all(&candidate, "").into_owned();
        candidate = collapse_whitespace(&candidate)
            .trim_matches([' ', ':', '-', '–', '—', '|', ';', ',', '_'])
            .to_string();

        let norm = normalize_search_text(&candidate);
        let letters = candidate.chars().filter(|c| c.is_alphabetic()).count();
        if (3..=80).contains(&candidate.chars().count())
            && letters >= 3
            && !noise.contains(&norm.as_str())
            && !norm.starts_with("a definir")
            && !norm.starts_with("nao informado")
            && !norm.contains("assinatura")
        {
            return normalize_ufop_portuguese_text(&candidate);
        }
    }
    String::new()
}

fn detect_grade_distribution_in_syllabus(raw_text: &str) -> bool {
    let norm = normalize_search_text(raw_text);
    static RE1: OnceLock<Regex> = OnceLock::new();
    static RE2: OnceLock<Regex> = OnceLock::new();
    static RE3: OnceLock<Regex> = OnceLock::new();
    static RE_SCORE: OnceLock<Regex> = OnceLock::new();
    static RE_CRIT: OnceLock<Regex> = OnceLock::new();
    static RE_DETAIL: OnceLock<Regex> = OnceLock::new();
    static RE_TBD: OnceLock<Regex> = OnceLock::new();

    if RE1
        .get_or_init(|| {
            Regex::new(r"\b(?:distribuicao\s+d[eao]s?\s+(?:pontos|notas)|composicao\s+d[aeo]s?\s+(?:nota|notas|media)|divisao\s+d[eao]s?\s+(?:pontos|notas))\b")
                .expect("re")
        })
        .is_match(&norm)
    {
        return true;
    }
    if RE2
        .get_or_init(|| {
            Regex::new(r"\b(?:peso\s*[:=]?\s*\d+(?:[.,]\d+)?|valendo\s+\d+(?:[.,]\d+)?|valor\s*[:=]?\s*\d+(?:[.,]\d+)?)\b")
                .expect("re")
        })
        .is_match(&norm)
    {
        return true;
    }
    if RE3
        .get_or_init(|| {
            Regex::new(r"\b(?:p[1-9]|n[1-9]|t[1-9]|ap[1-9])\s*(?:\+|\*|=)\s*(?:p[1-9]|n[1-9]|t[1-9]|\d)|\bm[fs]?\s*=\s*")
                .expect("re")
        })
        .is_match(&norm)
    {
        return true;
    }

    let re_score = RE_SCORE
        .get_or_init(|| Regex::new(r"\b\d+(?:[.,]\d+)?\s*(?:pts?\.?|pontos?|%)\b").expect("re"));
    for m in re_score.find_iter(&norm) {
        let mut s = m.start().saturating_sub(36);
        while s > 0 && !norm.is_char_boundary(s) {
            s -= 1;
        }
        let mut e = (m.end() + 28).min(norm.len());
        while e < norm.len() && !norm.is_char_boundary(e) {
            e += 1;
        }
        let ctx = &norm[s..e];
        if !ctx.contains("frequencia")
            && !ctx.contains("presenca")
            && !ctx.contains("faltas")
            && !ctx.contains("assiduidade")
        {
            return true;
        }
    }

    if RE_CRIT
        .get_or_init(|| {
            Regex::new(r"\b(?:criterios?\s+de\s+avaliacao|sistema\s+de\s+avaliacao|calculo\s+da\s+(?:media|nota)|media\s+(?:semestral|final))\b")
                .expect("re")
        })
        .is_match(&norm)
    {
        let has_details = RE_DETAIL
            .get_or_init(|| {
                Regex::new(r"\b(?:p[1-9]|prova|trabalho|seminario|relatorio|lista|peso|pontos|valendo|igual\s+valor|media)\b")
                    .expect("re")
            })
            .is_match(&norm);
        let is_tbd = RE_TBD
            .get_or_init(|| {
                Regex::new(r"\b(?:criterios?\s+de\s+avaliacao|sistema\s+de\s+avaliacao)\s*[:\-]?\s*a\s+definir\b")
                    .expect("re")
            })
            .is_match(&norm);
        if has_details && !is_tbd {
            return true;
        }
    }
    false
}

fn split_syllabus_line_into_segments(raw_line: &str, default_year: u32) -> Vec<String> {
    let cleaned = collapse_whitespace(raw_line);
    if cleaned.is_empty() {
        return Vec::new();
    }
    let initial_date_count = find_valid_date_ranges_in_segment(&cleaned, default_year).len();
    let normalized = if cleaned.contains('|') && initial_date_count <= 1 {
        cleaned.replace('|', " - ")
    } else {
        cleaned
    };

    let pieces: Vec<String> = if initial_date_count >= 2 {
        normalized
            .split([';', '•', '|'])
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_string)
            .collect()
    } else {
        normalized
            .split([';', '•'])
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_string)
            .collect()
    };

    let mut out = Vec::new();
    for piece in pieces {
        out.extend(split_multi_date_segment(&piece, default_year));
    }
    out
}

fn split_multi_date_segment(piece: &str, default_year: u32) -> Vec<String> {
    let ranges = find_valid_date_ranges_in_segment(piece, default_year);
    if ranges.len() <= 1 {
        return vec![piece.to_string()];
    }

    let sep_split = split_at_date_separators(piece, default_year);
    if sep_split.len() > 1
        && sep_split
            .iter()
            .all(|s| find_valid_date_ranges_in_segment(s, default_year).len() <= 1)
    {
        return sep_split;
    }

    static RE_LEAD_HDR: OnceLock<Regex> = OnceLock::new();
    let re_hdr = RE_LEAD_HDR.get_or_init(|| {
        Regex::new(r"(?i)^\s*(?:avalia[çc][õo]es(?:\s+(?:pr[áa]ticas?|te[óo]ricas?|previstas?|parciais?|da\s+disciplina))?|provas(?:\s+previstas)?|datas(?:\s+d[eao]s?\s+(?:provas?|avalia[çc][õo]es))?|cronograma(?:\s+de\s+avalia[çc][õo]es)?|calend[áa]rio(?:\s+de\s+(?:provas?|avalia[çc][õo]es))?)\s*[:\-]\s*")
            .expect("re")
    });
    let leading = re_hdr.replace(&piece[..ranges[0].0], "").trim().to_string();
    let is_label_first =
        !leading.is_empty() && syllabus_eval_regex().is_match(&normalize_search_text(&leading));

    let trim_chars: &[char] = &[' ', ',', ';', '-', '–', '—', '·', '|'];
    let mut slices = Vec::new();
    if is_label_first {
        static RE_CLOSE: OnceLock<Regex> = OnceLock::new();
        static RE_SCORE_PAREN: OnceLock<Regex> = OnceLock::new();
        let re_close = RE_CLOSE.get_or_init(|| Regex::new(r"^\s*\)").expect("re"));
        let re_score_p = RE_SCORE_PAREN.get_or_init(|| {
            Regex::new(r"(?i)^\s*\([^)]*(?:pts?|pontos?|peso|valor|%)[^)]*\)").expect("re")
        });
        let mut cursor = 0usize;
        for (idx, &(_, r_end)) in ranges.iter().enumerate() {
            let mut end = r_end;
            let after = &piece[end..];
            if let Some(m) = re_close.find(after) {
                end += m.end();
            } else if let Some(m) = re_score_p.find(after)
                && (idx + 1 >= ranges.len() || end + m.end() <= ranges[idx + 1].0)
            {
                end += m.end();
            }
            let slice = piece[cursor..end].trim_matches(trim_chars);
            if !slice.is_empty() {
                slices.push(slice.to_string());
            }
            cursor = end;
        }
    } else {
        for (idx, &(r_start, _)) in ranges.iter().enumerate() {
            let end = if idx + 1 < ranges.len() {
                ranges[idx + 1].0
            } else {
                piece.len()
            };
            let slice = piece[r_start..end].trim_matches(trim_chars);
            if !slice.is_empty() {
                slices.push(slice.to_string());
            }
        }
    }
    if slices.is_empty() {
        vec![piece.to_string()]
    } else {
        slices
    }
}

fn split_at_date_separators(piece: &str, default_year: u32) -> Vec<String> {
    static RE_SEP: OnceLock<Regex> = OnceLock::new();
    let re_sep = RE_SEP.get_or_init(|| Regex::new(r"(?i)\s*,\s*|\s+·\s+|\s+e\s+").expect("re"));
    let bytes = piece.as_bytes();
    let mut cuts = Vec::new();
    for m in re_sep.find_iter(piece) {
        if m.as_str() == ","
            && m.start() > 0
            && bytes[m.start() - 1].is_ascii_digit()
            && m.end() < bytes.len()
            && bytes[m.end()].is_ascii_digit()
        {
            continue;
        }
        let left = &piece[..m.start()];
        let right = &piece[m.end()..];
        if !find_valid_date_ranges_in_segment(left, default_year).is_empty()
            && !find_valid_date_ranges_in_segment(right, default_year).is_empty()
        {
            cuts.push((m.start(), m.end()));
        }
    }
    if cuts.is_empty() {
        return vec![piece.to_string()];
    }
    let mut out = Vec::new();
    let mut start = 0usize;
    for (cs, ce) in cuts {
        let part = piece[start..cs].trim();
        if !part.is_empty() {
            out.push(part.to_string());
        }
        start = ce;
    }
    let tail = piece[start..].trim();
    if !tail.is_empty() {
        out.push(tail.to_string());
    }
    out
}

fn strip_parens_and_brackets(raw: &str) -> String {
    static RE_P: OnceLock<Regex> = OnceLock::new();
    static RE_B: OnceLock<Regex> = OnceLock::new();
    let s1 = RE_P
        .get_or_init(|| Regex::new(r"\([^)]*\)").expect("re"))
        .replace_all(raw, " ");
    let s2 = RE_B
        .get_or_init(|| Regex::new(r"\[[^\]]*\]").expect("re"))
        .replace_all(&s1, " ");
    collapse_whitespace(&s2)
}

fn strip_syllabus_clutter(raw: &str) -> String {
    static RE_LEAD: OnceLock<Regex> = OnceLock::new();
    static RE_PAREN_CLUTTER: OnceLock<Regex> = OnceLock::new();
    static RE_BRACKET_CLUTTER: OnceLock<Regex> = OnceLock::new();
    static RE_SCORE_KV: OnceLock<Regex> = OnceLock::new();
    static RE_SCORE_BARE: OnceLock<Regex> = OnceLock::new();
    static RE_TIME1: OnceLock<Regex> = OnceLock::new();
    static RE_TIME2: OnceLock<Regex> = OnceLock::new();
    static RE_WD1: OnceLock<Regex> = OnceLock::new();
    static RE_WD2: OnceLock<Regex> = OnceLock::new();
    static RE_HDR: OnceLock<Regex> = OnceLock::new();
    static RE_AULA: OnceLock<Regex> = OnceLock::new();
    static RE_NUM_LEAD: OnceLock<Regex> = OnceLock::new();
    static RE_TAIL1: OnceLock<Regex> = OnceLock::new();
    static RE_TAIL2: OnceLock<Regex> = OnceLock::new();
    static RE_END_PREP: OnceLock<Regex> = OnceLock::new();
    static RE_START_PREP: OnceLock<Regex> = OnceLock::new();

    let mut s = RE_LEAD
        .get_or_init(|| Regex::new(r"^[\s.,;:\-–—•·|/]+").expect("re"))
        .replace(raw, "")
        .into_owned();
    s = RE_PAREN_CLUTTER
        .get_or_init(|| {
            Regex::new(r"(?i)\(\s*[^)]*(?:pts?\.?|pontos?|peso|valor|valendo|%|horas?|h\b|aula|obs\.?|todo\s+o\s+conte[uú]do|sem\s+consulta|com\s+consulta|individual|em\s+grupo|dupla|unidades?|cap[ií]tulos?|seg(?:unda)?|ter(?:[çc]a)?|qua(?:rta)?|qui(?:nta)?|sex(?:ta)?|s[aá]b(?:ado)?|\d{1,2}:\d{2})[^)]*\)")
                .expect("re")
        })
        .replace_all(&s, " ")
        .into_owned();
    s = RE_BRACKET_CLUTTER
        .get_or_init(|| {
            Regex::new(r"(?i)\[\s*[^\]]*(?:pts?\.?|pontos?|peso|valor|%|horas?|obs\.?)[^\]]*\]")
                .expect("re")
        })
        .replace_all(&s, " ")
        .into_owned();
    s = RE_SCORE_KV
        .get_or_init(|| {
            Regex::new(r"(?i)\b(?:valor|valendo|peso|nota|pontua[çc][aã]o)\s*[:=]?\s*\d+(?:[.,]\d+)?\s*(?:pts?\.?|pontos?|%)?\b")
                .expect("re")
        })
        .replace_all(&s, " ")
        .into_owned();
    s = RE_SCORE_BARE
        .get_or_init(|| Regex::new(r"(?i)\b\d+(?:[.,]\d+)?\s*(?:pts?\.?|pontos?|%)\b").expect("re"))
        .replace_all(&s, " ")
        .into_owned();
    s = RE_TIME1
        .get_or_init(|| {
            Regex::new(r"(?i)\b(?:[àa]s?\s*)?(?:[01]?\d|2[0-3]):[0-5]\d(?:\s*[-–a]\s*(?:[01]?\d|2[0-3]):[0-5]\d)?\b")
                .expect("re")
        })
        .replace_all(&s, " ")
        .into_owned();
    s = RE_TIME2
        .get_or_init(|| {
            Regex::new(r"(?i)\b(?:[àa]s?\s*)?(?:[01]?\d|2[0-3])h(?:[0-5]\d)?\b").expect("re")
        })
        .replace_all(&s, " ")
        .into_owned();
    s = RE_WD1
        .get_or_init(|| {
            Regex::new(
                r"(?i)\b(?:segunda|ter[çc]a|quarta|quinta|sexta|s[aá]bado|domingo)(?:-feira)?\b",
            )
            .expect("re")
        })
        .replace_all(&s, " ")
        .into_owned();
    s = RE_WD2
        .get_or_init(|| Regex::new(r"(?i)\b(?:seg|ter|qua|qui|sex|s[aá]b|dom)\.\s*").expect("re"))
        .replace_all(&s, " ")
        .into_owned();
    s = RE_HDR
        .get_or_init(|| {
            Regex::new(r"(?i)^\s*(?:avalia[çc][õo]es(?:\s+(?:pr[áa]ticas?|te[óo]ricas?|previstas?|parciais?|da\s+disciplina))?|provas(?:\s+previstas)?|datas(?:\s+d[eao]s?\s+(?:provas?|avalia[çc][õo]es))?|cronograma(?:\s+de\s+avalia[çc][õo]es)?|calend[áa]rio(?:\s+de\s+(?:provas?|avalia[çc][õo]es))?)\s*[:\-]\s*")
                .expect("re")
        })
        .replace(&s, "")
        .into_owned();
    s = RE_AULA
        .get_or_init(|| {
            Regex::new(r"(?i)^\s*(?:aula|semana|encontro|unidade|m[óo]dulo|cap[ií]tulo|cap\.?)\s*\d+[a-zº°ª]?\s*[-–—:|.]*\s*")
                .expect("re")
        })
        .replace(&s, "")
        .into_owned();
    s = RE_NUM_LEAD
        .get_or_init(|| Regex::new(r"^\s*\d{1,2}\s*[.)]\s+").expect("re"))
        .replace(&s, "")
        .into_owned();
    s = RE_TAIL1
        .get_or_init(|| {
            Regex::new(r"(?i)\s*[-–—|]?\s*\b(?:conte[uú]do|unidades?|cap[ií]tulos?|m[óo]dulos?|assunto|t[óo]picos?)\s*[:=\-].*$")
                .expect("re")
        })
        .replace(&s, "")
        .into_owned();
    s = RE_TAIL2
        .get_or_init(|| {
            Regex::new(r"(?i)\s*[-–—|]\s*(?:unidades?|cap\.?|m[óo]dulos?)\s+\d+.*$").expect("re")
        })
        .replace(&s, "")
        .into_owned();
    s = RE_END_PREP
        .get_or_init(|| Regex::new(r"(?i)\b(?:no\s+dia|dia|em)\s*$").expect("re"))
        .replace(&s, "")
        .into_owned();
    s = RE_START_PREP
        .get_or_init(|| Regex::new(r"(?i)^\s*(?:no\s+dia|dia|data\s*:?)\s+").expect("re"))
        .replace(&s, "")
        .into_owned();
    clean_extracted_title(&s)
}

fn is_syllabus_noise_or_prose(raw_segment: &str, cleaned_without_date: &str) -> bool {
    let lead_trim: &[char] = &[
        ' ', '\t', '.', ',', ';', ':', '-', '–', '—', '•', '·', '|', '/',
    ];
    let stripped_raw = raw_segment.trim_start_matches(lead_trim);
    let stripped_no_date = cleaned_without_date.trim_start_matches(lead_trim);

    let outside_raw = strip_parens_and_brackets(stripped_raw);
    let norm_outside = normalize_search_text(&outside_raw);
    let norm_no_date = normalize_search_text(&strip_parens_and_brackets(stripped_no_date));
    let norm_outside_words = normalize_dedup_key(&norm_outside);
    let norm_no_date_words = normalize_dedup_key(&norm_no_date);
    let clutter_stripped = strip_syllabus_clutter(stripped_no_date);
    let norm_cand_words = normalize_dedup_key(&clutter_stripped);

    if norm_cand_words.is_empty() {
        return true;
    }
    if syllabus_leading_obs_regex().is_match(&norm_outside)
        || syllabus_leading_obs_regex().is_match(&norm_no_date)
    {
        return true;
    }
    if syllabus_hard_noise_regex().is_match(&norm_outside)
        || syllabus_hard_noise_regex().is_match(&norm_no_date)
        || syllabus_hard_noise_regex().is_match(&norm_outside_words)
        || syllabus_hard_noise_regex().is_match(&norm_no_date_words)
    {
        return true;
    }
    if syllabus_prose_fragment_regex().is_match(&norm_outside_words)
        || syllabus_prose_fragment_regex().is_match(&norm_no_date_words)
        || syllabus_prose_fragment_regex().is_match(&norm_cand_words)
    {
        return true;
    }
    let cand_tokens: Vec<&str> = norm_cand_words.split_whitespace().collect();
    if cand_tokens.is_empty() || DANGLING_TAIL_WORDS.contains(&cand_tokens[cand_tokens.len() - 1]) {
        return true;
    }
    if !syllabus_core_eval_regex().is_match(&norm_cand_words) {
        return true;
    }

    static RE_LEAD_DATE: OnceLock<Regex> = OnceLock::new();
    let norm_outside_no_lead_date = RE_LEAD_DATE
        .get_or_init(|| Regex::new(r"^\s*\d{1,2}/\d{1,2}(?:/\d{2,4})?\s*[-–—:|]*\s*").expect("re"))
        .replace(&norm_outside, "");
    let has_anchor = syllabus_structured_anchor_regex().is_match(&norm_no_date)
        || syllabus_structured_anchor_regex().is_match(&norm_outside_no_lead_date);

    let words_no_date: Vec<&str> = norm_no_date_words.split_whitespace().collect();
    if (syllabus_prose_clause_regex().is_match(&norm_outside_words)
        || syllabus_prose_clause_regex().is_match(&norm_no_date_words))
        && !has_anchor
    {
        return true;
    }
    if words_no_date.len() > 14 && !has_anchor {
        return true;
    }
    if words_no_date.len() >= 10 && outside_raw.trim_end().ends_with('.') && !has_anchor {
        return true;
    }
    false
}

fn extract_syllabus_eval_number(norm: &str) -> Option<u32> {
    static RE1: OnceLock<Regex> = OnceLock::new();
    static RE2: OnceLock<Regex> = OnceLock::new();
    static RE3: OnceLock<Regex> = OnceLock::new();
    static RE4: OnceLock<Regex> = OnceLock::new();
    if let Some(c) = RE1
        .get_or_init(|| Regex::new(r"\b(?:p|tp)\s*([1-9])\b").expect("re"))
        .captures(norm)
    {
        return c[1].parse().ok();
    }
    if let Some(c) = RE2
        .get_or_init(|| {
            Regex::new(r"\b(?:prova|avaliacao|trabalho|lista|relatorio|seminario|projeto|teste|quiz|atividade)\s*(?:n[º°o.]?\s*)?([1-9])\b")
                .expect("re")
        })
        .captures(norm)
    {
        return c[1].parse().ok();
    }
    if let Some(c) = RE3
        .get_or_init(|| {
            Regex::new(r"\b(?:prova|avaliacao|trabalho|lista|relatorio|seminario|projeto|teste)\s+(i{1,3}|iv|v)\b")
                .expect("re")
        })
        .captures(norm)
    {
        return match &c[1] {
            "i" => Some(1),
            "ii" => Some(2),
            "iii" => Some(3),
            "iv" => Some(4),
            "v" => Some(5),
            _ => None,
        };
    }
    if let Some(c) = RE4
        .get_or_init(|| {
            Regex::new(r"\b([1-5])\s*[aªºo]\s*(?:prova|avaliacao|trabalho|lista|relatorio|seminario|projeto|teste)\b")
                .expect("re")
        })
        .captures(norm)
    {
        return c[1].parse().ok();
    }
    if norm.contains("primeir") {
        return Some(1);
    }
    if norm.contains("segund") {
        return Some(2);
    }
    if norm.contains("terceir") {
        return Some(3);
    }
    if norm.contains("quart") {
        return Some(4);
    }
    if norm.contains("quint") {
        return Some(5);
    }
    None
}

fn build_course_short_tag(course_name: &str, resolved_course_code: &str) -> String {
    static RE_LEAD_CODE: OnceLock<Regex> = OnceLock::new();
    static RE_ROMAN: OnceLock<Regex> = OnceLock::new();
    static RE_INTRO: OnceLock<Regex> = OnceLock::new();

    let stripped_code = RE_LEAD_CODE
        .get_or_init(|| Regex::new(r"(?i)^\s*[A-Z]{2,4}\d{3,4}[A-Z]?\s*[-–—:]?\s*").expect("re"))
        .replace(course_name, "")
        .trim()
        .to_string();
    let norm = normalize_search_text(&stripped_code);

    let extract_trailing_roman = || -> Option<&'static str> {
        let re = RE_ROMAN.get_or_init(|| Regex::new(r"(?i)\b(i{1,3}|iv|v|1|2|3|4)\b").expect("re"));
        let last = re.find_iter(&norm).last()?.as_str().to_uppercase();
        match last.as_str() {
            "1" | "I" => Some("I"),
            "2" | "II" => Some("II"),
            "3" | "III" => Some("III"),
            "4" | "IV" => Some("IV"),
            "V" => Some("V"),
            _ => None,
        }
    };

    if norm.contains("equacoes diferenciais ordinarias")
        || norm.contains("equacao diferencial ordinaria")
        || norm == "edo"
    {
        return "EDO".to_string();
    }
    if norm.contains("equacoes diferenciais parciais") || norm == "edp" {
        return "EDP".to_string();
    }
    if norm.contains("geometria analitica e algebra linear") || norm == "gaal" {
        return "GAAL".to_string();
    }
    if norm.contains("calculo diferencial e integral") {
        return match extract_trailing_roman() {
            Some(r) => format!("CÁLCULO {r}"),
            None => "CÁLCULO".to_string(),
        };
    }
    if norm.contains("estruturas de dados") || norm.contains("estrutura de dados") {
        return match extract_trailing_roman() {
            Some(r) => format!("ED {r}"),
            None => "ED".to_string(),
        };
    }
    if norm.contains("banco de dados") {
        return match extract_trailing_roman() {
            Some(r) => format!("BD {r}"),
            None => "BD".to_string(),
        };
    }
    if norm.contains("sistemas operacionais") {
        return "SO".to_string();
    }
    if norm.contains("inteligencia artificial") {
        return "IA".to_string();
    }
    if norm.contains("programacao orientada a objetos") {
        return "POO".to_string();
    }

    let trimmed_prefix = RE_INTRO
        .get_or_init(|| {
            Regex::new(concat!(
                r"(?i)^(?:introdu[çc][aã]o\s+(?:[àa]s?|[àa]os?|de|da|do)\s+|",
                r"fundamentos\s+(?:de|da|do|das|dos)\s+|",
                r"an[áa]lise\s+(?:de|da|do|das|dos)\s+|",
                r"princ[íi]pios\s+(?:de|da|do|das|dos)\s+|",
                r"no[çc][õo]es\s+(?:de|da|do|das|dos)\s+|",
                r"elementos\s+(?:de|da|do|das|dos)\s+)"
            ))
            .expect("re")
        })
        .replace(&stripped_code, "");
    let trimmed_clean = collapse_whitespace(&trimmed_prefix);
    let base = if trimmed_clean.is_empty() {
        stripped_code
    } else {
        trimmed_clean
    };
    let upper = base.to_uppercase();
    if upper.chars().count() <= 24 {
        return upper;
    }
    let compact: String = upper
        .split_whitespace()
        .take(3)
        .collect::<Vec<_>>()
        .join(" ");
    if compact.chars().count() <= 24 {
        return compact;
    }
    let fallback = resolved_course_code.trim().to_uppercase();
    if !fallback.is_empty() {
        fallback
    } else {
        compact
            .chars()
            .take(24)
            .collect::<String>()
            .trim_end()
            .to_string()
    }
}

fn extract_descriptive_topic(
    cleaned: &str,
    kind_keyword_regex: &Regex,
    course_tag: &str,
    course_name: &str,
) -> Option<String> {
    static RE_LEAD_ACT: OnceLock<Regex> = OnceLock::new();
    static RE_TP: OnceLock<Regex> = OnceLock::new();
    static RE_MODS: OnceLock<Regex> = OnceLock::new();
    static RE_ORD: OnceLock<Regex> = OnceLock::new();
    static RE_LEAD_PUNCT: OnceLock<Regex> = OnceLock::new();
    static RE_LEAD_PREP: OnceLock<Regex> = OnceLock::new();
    static RE_FORBID: OnceLock<Regex> = OnceLock::new();

    let mut rem = RE_LEAD_ACT
        .get_or_init(|| {
            Regex::new(r"(?i)^\s*(?:entrega\s+d[eao]s?\s+|apresenta[çc][aã]o\s+d[eao]s?\s+)")
                .expect("re")
        })
        .replace(cleaned, "")
        .into_owned();
    rem = RE_TP
        .get_or_init(|| Regex::new(r"(?i)\btp\s*\d*\b").expect("re"))
        .replace_all(&rem, " ")
        .into_owned();
    rem = kind_keyword_regex.replace_all(&rem, " ").into_owned();
    rem = RE_MODS
        .get_or_init(|| {
            Regex::new(r"(?i)\b(?:pr[áa]tic[oa]s?|te[óo]ric[oa]s?|escrit[oa]s?|orais?|oral|final|parcial|avaliativ[oa]s?|em\s+grupo|individual|duplas?|equipes?|exerc[íi]cios?|moodle|online|presencial)\b")
                .expect("re")
        })
        .replace_all(&rem, " ")
        .into_owned();
    rem = RE_ORD
        .get_or_init(|| {
            Regex::new(r"(?i)\b(?:[1-5]\s*[aªºo]|primeir[ao]|segund[ao]|terceir[ao]|quart[ao]|quint[ao])\b")
                .expect("re")
        })
        .replace_all(&rem, " ")
        .into_owned();
    rem = RE_LEAD_PUNCT
        .get_or_init(|| Regex::new(r"^[\s\-–—:|,.\d]+").expect("re"))
        .replace(&rem, "")
        .into_owned();
    rem = RE_LEAD_PREP
        .get_or_init(|| Regex::new(r"(?i)^(?:sobre|acerca\s+de|de|da|do|das|dos)\s+").expect("re"))
        .replace(&rem, "")
        .into_owned();
    rem = collapse_whitespace(
        rem.trim_matches([' ', '-', '–', '—', ':', '|', ',', '.', '"', '\'', ';']),
    );

    let len = rem.chars().count();
    if rem.is_empty() || len > 34 {
        return None;
    }

    let norm_rem = normalize_search_text(&rem);
    if norm_rem == normalize_search_text(course_tag)
        || norm_rem == normalize_search_text(course_name)
    {
        return None;
    }
    if RE_FORBID
        .get_or_init(|| {
            Regex::new(r"\b(?:sera|deve|devera|entregar|enviar|realizar|fazer|valendo|nota|media|conteudo|unidade|capitulo|todo|disciplina|curso|turma|lab\s*\d+)\b")
                .expect("re")
        })
        .is_match(&norm_rem)
    {
        return None;
    }

    let stopwords = [
        "de", "da", "do", "das", "dos", "e", "em", "na", "no", "nas", "nos", "para", "com",
        "sobre", "a", "o", "as", "os", "pelos", "pelas", "pelo", "pela",
    ];
    let norm_words = normalize_dedup_key(&norm_rem);
    let norm_tokens: Vec<&str> = norm_words.split_whitespace().collect();
    if norm_tokens.is_empty() || DANGLING_TAIL_WORDS.contains(&norm_tokens[norm_tokens.len() - 1]) {
        return None;
    }
    let meaningful: Vec<&str> = norm_tokens
        .into_iter()
        .filter(|t| t.len() >= 2 && !stopwords.contains(t))
        .collect();
    if meaningful.is_empty() || meaningful.len() > 4 {
        return None;
    }

    let final_len = rem.chars().count();
    if (3..=32).contains(&final_len) {
        Some(rem)
    } else {
        None
    }
}

fn format_syllabus_assessment_title_and_kind(
    raw_title: &str,
    keyword_source: &str,
    course_tag: &str,
    course_name: &str,
) -> Option<(String, &'static str)> {
    let source = if raw_title.trim().is_empty() {
        keyword_source
    } else {
        raw_title
    };
    let cleaned = strip_syllabus_clutter(source);
    if cleaned.is_empty() {
        return None;
    }
    let norm = normalize_search_text(&cleaned);
    let norm_words = normalize_dedup_key(&norm);
    if norm_words.is_empty() || !syllabus_core_eval_regex().is_match(&norm_words) {
        return None;
    }
    let norm_tokens: Vec<&str> = norm_words.split_whitespace().collect();
    if norm_tokens.is_empty() || DANGLING_TAIL_WORDS.contains(&norm_tokens[norm_tokens.len() - 1]) {
        return None;
    }
    let norm_source = normalize_search_text(keyword_source);
    let eval_num =
        extract_syllabus_eval_number(&norm).or_else(|| extract_syllabus_eval_number(&norm_source));

    static RE_EXAME: OnceLock<Regex> = OnceLock::new();
    static RE_SUB: OnceLock<Regex> = OnceLock::new();
    static RE_FINAL: OnceLock<Regex> = OnceLock::new();
    static RE_SEM: OnceLock<Regex> = OnceLock::new();
    static RE_TRAB: OnceLock<Regex> = OnceLock::new();
    static RE_PROJ: OnceLock<Regex> = OnceLock::new();
    static RE_LISTA: OnceLock<Regex> = OnceLock::new();
    static RE_REL: OnceLock<Regex> = OnceLock::new();
    static RE_PROVA: OnceLock<Regex> = OnceLock::new();
    static RE_TESTE: OnceLock<Regex> = OnceLock::new();
    static RE_AVAL: OnceLock<Regex> = OnceLock::new();
    static RE_APRES: OnceLock<Regex> = OnceLock::new();

    let (title, kind) = if RE_EXAME
        .get_or_init(|| Regex::new(r"\bexame\s+(?:especial|final)\b|\bexame\b").expect("re"))
        .is_match(&norm)
    {
        (format!("EXAME ESPECIAL {course_tag}"), "Prova")
    } else if RE_SUB
        .get_or_init(|| {
            Regex::new(r"\bsubstitutiva\b|\breposicao\b|\bprova\s+de\s+recuperacao\b").expect("re")
        })
        .is_match(&norm)
    {
        (format!("PROVA SUBSTITUTIVA {course_tag}"), "Prova")
    } else if RE_FINAL
        .get_or_init(|| Regex::new(r"\b(?:prova|avaliacao)\s+final\b").expect("re"))
        .is_match(&norm)
    {
        (format!("PROVA FINAL {course_tag}"), "Prova")
    } else if RE_SEM
        .get_or_init(|| Regex::new(r"\bseminarios?\b").expect("re"))
        .is_match(&norm)
    {
        static RE_KW_SEM: OnceLock<Regex> = OnceLock::new();
        let topic = extract_descriptive_topic(
            &cleaned,
            RE_KW_SEM.get_or_init(|| Regex::new(r"(?i)\bsemin[áa]rios?\b").expect("re")),
            course_tag,
            course_name,
        );
        let t = match (topic, eval_num) {
            (Some(tp), _) => format!("SEMINÁRIO DE {}", tp.to_uppercase()),
            (None, Some(n)) => format!("SEMINÁRIO {n} {course_tag}"),
            (None, None) => format!("SEMINÁRIO {course_tag}"),
        };
        (t, "Seminário")
    } else if RE_TRAB
        .get_or_init(|| Regex::new(r"\btp\d*\b|\btrabalhos?\b").expect("re"))
        .is_match(&norm)
    {
        static RE_KW_TRAB: OnceLock<Regex> = OnceLock::new();
        let topic = extract_descriptive_topic(
            &cleaned,
            RE_KW_TRAB.get_or_init(|| Regex::new(r"(?i)\btrabalhos?\b").expect("re")),
            course_tag,
            course_name,
        );
        let t = match (topic, eval_num) {
            (Some(tp), _) => format!("TRABALHO DE {}", tp.to_uppercase()),
            (None, Some(n)) => format!("TRABALHO {n} {course_tag}"),
            (None, None) if norm.contains("final") => format!("TRABALHO FINAL {course_tag}"),
            (None, None) => format!("TRABALHO {course_tag}"),
        };
        (t, "Trabalho")
    } else if RE_PROJ
        .get_or_init(|| Regex::new(r"\bprojetos?\b").expect("re"))
        .is_match(&norm)
    {
        static RE_KW_PROJ: OnceLock<Regex> = OnceLock::new();
        let topic = extract_descriptive_topic(
            &cleaned,
            RE_KW_PROJ.get_or_init(|| Regex::new(r"(?i)\bprojetos?\b").expect("re")),
            course_tag,
            course_name,
        );
        let t = match (topic, eval_num) {
            (Some(tp), _) => format!("PROJETO DE {}", tp.to_uppercase()),
            (None, Some(n)) => format!("PROJETO {n} {course_tag}"),
            (None, None) if norm.contains("final") => format!("PROJETO FINAL {course_tag}"),
            (None, None) => format!("PROJETO {course_tag}"),
        };
        (t, "Trabalho")
    } else if RE_LISTA
        .get_or_init(|| Regex::new(r"\blistas?\b").expect("re"))
        .is_match(&norm)
    {
        let t = match eval_num {
            Some(n) => format!("LISTA {n} {course_tag}"),
            None => format!("LISTA {course_tag}"),
        };
        (t, "Trabalho")
    } else if RE_REL
        .get_or_init(|| Regex::new(r"\brelatorios?\b").expect("re"))
        .is_match(&norm)
    {
        static RE_KW_REL: OnceLock<Regex> = OnceLock::new();
        let topic = if eval_num.is_none() {
            extract_descriptive_topic(
                &cleaned,
                RE_KW_REL.get_or_init(|| Regex::new(r"(?i)\brelat[óo]rios?\b").expect("re")),
                course_tag,
                course_name,
            )
        } else {
            None
        };
        let t = match (eval_num, topic) {
            (Some(n), _) => format!("RELATÓRIO {n} {course_tag}"),
            (None, Some(tp)) => format!("RELATÓRIO DE {}", tp.to_uppercase()),
            (None, None) => format!("RELATÓRIO {course_tag}"),
        };
        (t, "Trabalho")
    } else if RE_PROVA
        .get_or_init(|| Regex::new(r"\bp[1-9]\b|\bprovas?\b").expect("re"))
        .is_match(&norm)
    {
        let t = match eval_num {
            Some(n) => format!("PROVA {n} {course_tag}"),
            None => format!("PROVA {course_tag}"),
        };
        (t, "Prova")
    } else if RE_TESTE
        .get_or_init(|| Regex::new(r"\b(?:testes?|quizzes?|quiz)\b").expect("re"))
        .is_match(&norm)
    {
        let t = match eval_num {
            Some(n) => format!("TESTE {n} {course_tag}"),
            None => format!("TESTE {course_tag}"),
        };
        (t, "Prova")
    } else if RE_AVAL
        .get_or_init(|| Regex::new(r"\bavaliac(?:ao|oes)\b").expect("re"))
        .is_match(&norm)
    {
        let t = match eval_num {
            Some(n) => format!("PROVA {n} {course_tag}"),
            None => format!("AVALIAÇÃO {course_tag}"),
        };
        (t, "Prova")
    } else if RE_APRES
        .get_or_init(|| Regex::new(r"\bapresentacao\b").expect("re"))
        .is_match(&norm)
    {
        static RE_KW_APR: OnceLock<Regex> = OnceLock::new();
        let topic = extract_descriptive_topic(
            &cleaned,
            RE_KW_APR.get_or_init(|| Regex::new(r"(?i)\bapresenta[çc][aã]o\b").expect("re")),
            course_tag,
            course_name,
        );
        let t = match (topic, eval_num) {
            (Some(tp), _) => format!("SEMINÁRIO DE {}", tp.to_uppercase()),
            (None, Some(n)) => format!("SEMINÁRIO {n} {course_tag}"),
            (None, None) => format!("SEMINÁRIO {course_tag}"),
        };
        (t, "Seminário")
    } else {
        return None;
    };

    let final_title: String = collapse_whitespace(&title.to_uppercase())
        .chars()
        .take(64)
        .collect::<String>()
        .trim_end()
        .to_string();
    if final_title.is_empty() {
        None
    } else {
        Some((final_title, kind))
    }
}

fn match_syllabus_to_course(
    target_code: &str,
    target_name: &str,
    target_notes: &str,
    lines: &[String],
) -> (bool, Option<String>, Option<String>) {
    static RE_PREREQ: OnceLock<Regex> = OnceLock::new();
    static RE_CODE: OnceLock<Regex> = OnceLock::new();
    static RE_NOTES_CODE: OnceLock<Regex> = OnceLock::new();
    static RE_LABEL: OnceLock<Regex> = OnceLock::new();
    static RE_CODE_TITLE: OnceLock<Regex> = OnceLock::new();

    let re_prereq =
        RE_PREREQ.get_or_init(|| Regex::new(r"pre-?requisit|co-?requisit").expect("re"));
    let re_code = RE_CODE.get_or_init(|| Regex::new(r"\b([A-Z]{2,4}\d{3,4}[A-Z]?)\b").expect("re"));
    let re_notes_code = RE_NOTES_CODE
        .get_or_init(|| Regex::new(r"(?i)c[oó]digo:\s*([A-Z]{2,4}\d{3,4}[A-Z]?)").expect("re"));
    let re_label = RE_LABEL.get_or_init(|| {
        Regex::new(r"(?i)^(?:disciplina|componente\s+curricular|mat[eé]ria|unidade\s+curricular|plano\s+de\s+ensino(?:\s+d[aeo]\s+disciplina)?)\s*[:\-–]\s*(.*)$")
            .expect("re")
    });
    let re_code_title = RE_CODE_TITLE.get_or_init(|| {
        Regex::new(r"(?i)^([A-Z]{2,4}\d{3,4}[A-Z]?)\s*[-–—:]\s*(.+)$").expect("re")
    });

    let header_lines: Vec<&String> = lines
        .iter()
        .take(40)
        .filter(|l| !re_prereq.is_match(&normalize_search_text(l)))
        .collect();
    let non_prereq_lines: Vec<&String> = lines
        .iter()
        .filter(|l| !re_prereq.is_match(&normalize_search_text(l)))
        .collect();

    let target_real_code = extract_real_ufop_course_code(target_code)
        .or_else(|| {
            re_notes_code
                .captures(target_notes)
                .and_then(|c| extract_real_ufop_course_code(&c[1]))
        })
        .or_else(|| {
            re_code
                .captures(&target_name.to_uppercase())
                .and_then(|c| extract_real_ufop_course_code(&c[1]))
        });

    let find_codes = |src: &[&String]| -> Vec<String> {
        let mut out = Vec::new();
        for l in src {
            let up = l.to_uppercase();
            for c in re_code.captures_iter(&up) {
                if let Some(code) = extract_real_ufop_course_code(&c[1])
                    && !out.contains(&code)
                {
                    out.push(code);
                }
            }
        }
        out
    };

    let header_codes = find_codes(&header_lines);
    let body_codes = if !header_codes.is_empty() {
        header_codes.clone()
    } else {
        find_codes(&non_prereq_lines)
    };

    let target_code_matched = target_real_code.as_ref().is_some_and(|tc| {
        header_codes.iter().any(|c| c.eq_ignore_ascii_case(tc))
            || body_codes.iter().any(|c| c.eq_ignore_ascii_case(tc))
    });

    let mut detected_header_code = header_codes.first().or_else(|| body_codes.first()).cloned();
    let mut detected_header_title: Option<String> = None;

    for (i, line) in header_lines.iter().enumerate() {
        if let Some(caps) = re_label.captures(line) {
            let mut cand = caps[1].trim().to_string();
            if cand.is_empty() && i + 1 < header_lines.len() && !header_lines[i + 1].contains(':') {
                cand = header_lines[i + 1].clone();
            }
            if !cand.is_empty() {
                if let Some(cc) = re_code
                    .captures(&cand.to_uppercase())
                    .and_then(|c| extract_real_ufop_course_code(&c[1]))
                {
                    detected_header_code = Some(cc);
                }
                let stripped = re_code
                    .replace_all(&cand, "")
                    .trim_matches([' ', '-', '–', '—', ':', '|', ';'])
                    .to_string();
                if stripped.chars().count() >= 3 {
                    detected_header_title = Some(normalize_ufop_portuguese_text(&stripped));
                    break;
                }
            }
        }
        if let Some(caps) = re_code_title.captures(line)
            && let Some(cc) = extract_real_ufop_course_code(&caps[1])
        {
            detected_header_code = Some(cc);
            let stripped = caps[2].trim_matches([' ', '-', '–', '—', ':', '|', ';']);
            if stripped.chars().count() >= 3 {
                detected_header_title = Some(normalize_ufop_portuguese_text(stripped));
                break;
            }
        }
    }

    let detected_other_code = header_codes
        .iter()
        .chain(body_codes.iter())
        .find(|c| {
            target_real_code
                .as_ref()
                .map(|tc| !c.eq_ignore_ascii_case(tc))
                .unwrap_or(true)
        })
        .cloned();

    let stripped_name = re_code.replace(target_name, "").trim().to_string();
    let stopwords = [
        "das", "dos", "com", "para", "por", "que", "uma", "uns", "umas", "nos", "nas", "aos",
        "sobre", "entre", "sem", "sob",
    ];
    let norm_name = normalize_search_text(&stripped_name);
    let all_tokens: Vec<&str> = norm_name
        .split(|c: char| !c.is_ascii_alphanumeric())
        .filter(|s| !s.is_empty())
        .collect();
    let mut sig: Vec<&str> = all_tokens
        .iter()
        .copied()
        .filter(|t| t.len() >= 3 && !stopwords.contains(t))
        .collect();
    sig.sort_unstable();
    sig.dedup();
    if sig.is_empty() {
        sig = all_tokens;
        sig.sort_unstable();
        sig.dedup();
    }

    let searchable_norm = normalize_search_text(
        &non_prereq_lines
            .iter()
            .map(|s| s.as_str())
            .collect::<Vec<_>>()
            .join(" "),
    );
    let searchable_tokens: HashSet<&str> = searchable_norm
        .split(|c: char| !c.is_ascii_alphanumeric())
        .filter(|s| !s.is_empty())
        .collect();
    let matched_tokens = sig
        .iter()
        .filter(|t| searchable_tokens.contains(**t))
        .count();
    let has_name_match = !sig.is_empty() && (matched_tokens * 2 >= sig.len());

    let target_level = extract_course_level_numeral(target_name);
    let header_level = detected_header_title
        .as_deref()
        .and_then(extract_course_level_numeral);
    let has_level_conflict = !target_code_matched
        && target_level.is_some()
        && header_level.is_some()
        && target_level != header_level;

    let declared_other_code_mismatch =
        target_real_code.is_some() && !target_code_matched && detected_other_code.is_some();
    let neither_matched = !target_code_matched && !has_name_match;
    let matched = !(declared_other_code_mismatch || neither_matched || has_level_conflict);

    let out_code = if matched {
        target_real_code.or(detected_header_code)
    } else {
        detected_other_code.or(detected_header_code)
    };
    (matched, out_code, detected_header_title)
}

/// Interpreta o texto de um Plano de Ensino (ementa) da UFOP para uma disciplina alvo:
/// valida correspondência de disciplina, extrai docente, detecta divisão de notas e extrai avaliações com datas.
pub fn parse_syllabus_text(
    raw_text: &str,
    target_course_code: &str,
    target_course_name: &str,
    target_course_notes: &str,
    semester: &str,
) -> ParsedSyllabusReport {
    let lines: Vec<String> = raw_text
        .lines()
        .map(collapse_whitespace)
        .filter(|l| !l.is_empty())
        .collect();

    if lines.is_empty() {
        return ParsedSyllabusReport {
            matched_course: false,
            matched_course_id: None,
            detected_code: None,
            detected_title: None,
            extracted_professor: String::new(),
            has_grade_distribution: false,
            has_assessment_dates: false,
            assessments: Vec::new(),
            warning_message: None,
            error_message: Some("O PDF do plano de ensino está vazio ou ilegível.".to_string()),
        };
    }

    let (matched, detected_code, detected_title) = match_syllabus_to_course(
        target_course_code,
        target_course_name,
        target_course_notes,
        &lines,
    );

    if !matched {
        let info = [detected_code.as_deref(), detected_title.as_deref()]
            .into_iter()
            .flatten()
            .collect::<Vec<_>>()
            .join(" · ");
        let info_label = if info.is_empty() {
            "disciplina não reconhecida".to_string()
        } else {
            info
        };
        return ParsedSyllabusReport {
            matched_course: false,
            matched_course_id: None,
            detected_code,
            detected_title,
            extracted_professor: String::new(),
            has_grade_distribution: false,
            has_assessment_dates: false,
            assessments: Vec::new(),
            warning_message: None,
            error_message: Some(format!(
                "Este plano de ensino parece ser de outra disciplina ({info_label}), e não de {target_course_name}."
            )),
        };
    }

    let extracted_professor = extract_professor_from_syllabus(&lines);
    let has_grade_distribution = detect_grade_distribution_in_syllabus(raw_text);
    let default_year: u32 = semester
        .split('.')
        .next()
        .and_then(|s| s.parse().ok())
        .unwrap_or(2026);
    let resolved_code = derive_course_code_fallback(
        if target_course_code.trim().is_empty() {
            None
        } else {
            Some(target_course_code)
        },
        target_course_notes,
        target_course_code,
        target_course_name,
    );
    let course_tag = build_course_short_tag(target_course_name, &resolved_code);

    let segments: Vec<String> = raw_text
        .lines()
        .flat_map(|l| split_syllabus_line_into_segments(l, default_year))
        .filter(|s| !s.is_empty())
        .collect();

    let mut assessments = Vec::new();
    let mut seen_keys: HashSet<(String, String)> = HashSet::new();
    let mut consumed: HashSet<usize> = HashSet::new();

    let mut try_add =
        |iso_date: String, raw_title: &str, keyword_src: &str, due_time: Option<String>| {
            let norm_src = normalize_search_text(keyword_src);
            if !syllabus_eval_regex().is_match(&norm_src) {
                return;
            }
            if is_syllabus_noise_or_prose(keyword_src, raw_title) {
                return;
            }
            let Some((formatted_title, kind)) = format_syllabus_assessment_title_and_kind(
                raw_title,
                keyword_src,
                &course_tag,
                target_course_name,
            ) else {
                return;
            };
            let dedup = (iso_date.clone(), normalize_dedup_key(&formatted_title));
            if !seen_keys.insert(dedup) {
                return;
            }
            let Some((norm_iso, day_number, month_short)) = parse_due_date_parts(&iso_date) else {
                return;
            };
            assessments.push(ParsedSyllabusAssessment {
                title: formatted_title,
                kind: kind.to_string(),
                due_date: norm_iso,
                due_time: due_time.unwrap_or_else(|| "18:00".to_string()),
                day_number,
                month_short,
            });
        };

    for i in 0..segments.len() {
        if consumed.contains(&i) {
            continue;
        }
        let line = &segments[i];
        let parsed = extract_date_from_segment(line, default_year, None);
        if let Some(p) = parsed {
            if !p.is_bare_date {
                try_add(p.iso_date, &p.remaining_title, line, p.extracted_time);
                consumed.insert(i);
            } else if i + 1 < segments.len()
                && !consumed.contains(&(i + 1))
                && extract_date_from_segment(&segments[i + 1], default_year, None).is_none()
                && syllabus_eval_regex().is_match(&normalize_search_text(&segments[i + 1]))
            {
                let next_title = clean_extracted_title(&segments[i + 1]);
                try_add(p.iso_date, &next_title, &segments[i + 1], p.extracted_time);
                consumed.insert(i);
                consumed.insert(i + 1);
            } else if i > 0
                && !consumed.contains(&(i - 1))
                && extract_date_from_segment(&segments[i - 1], default_year, None).is_none()
                && syllabus_eval_regex().is_match(&normalize_search_text(&segments[i - 1]))
            {
                let prev_title = clean_extracted_title(&segments[i - 1]);
                try_add(p.iso_date, &prev_title, &segments[i - 1], p.extracted_time);
                consumed.insert(i);
                consumed.insert(i - 1);
            }
        } else if syllabus_eval_regex().is_match(&normalize_search_text(line))
            && i + 1 < segments.len()
            && !consumed.contains(&(i + 1))
            && let Some(np) = extract_date_from_segment(&segments[i + 1], default_year, None)
            && np.is_bare_date
        {
            let cur_title = clean_extracted_title(line);
            try_add(np.iso_date, &cur_title, line, np.extracted_time);
            consumed.insert(i);
            consumed.insert(i + 1);
        }
    }

    let has_assessment_dates = !assessments.is_empty();
    let warning_message = if !has_grade_distribution && !has_assessment_dates {
        Some("Apenas a informação de disciplina e professor foi achada neste plano (sem divisão de notas nem datas de avaliações). Adicione as datas manualmente depois.".to_string())
    } else if !has_grade_distribution {
        Some("Apenas professor, disciplina e algumas datas foram achadas, sem detalhamento claro da divisão de notas. Revise manualmente se necessário.".to_string())
    } else if !has_assessment_dates {
        Some("Apenas a informação do professor, disciplina e divisão de notas foi achada, sem datas explícitas. Adicione as datas manualmente depois.".to_string())
    } else {
        None
    };

    ParsedSyllabusReport {
        matched_course: true,
        matched_course_id: None,
        detected_code,
        detected_title: detected_title.or_else(|| Some(target_course_name.to_string())),
        extracted_professor,
        has_grade_distribution,
        has_assessment_dates,
        assessments,
        warning_message,
        error_message: None,
    }
}

/// Detecta automaticamente qual disciplina matriculada corresponde a um Plano de Ensino e o analisa.
pub fn parse_syllabus_auto_detect_text(
    raw_text: &str,
    candidates: &[SyllabusCourseCandidate],
    semester: &str,
) -> ParsedSyllabusReport {
    let trimmed = raw_text.trim();
    if trimmed.is_empty() {
        return ParsedSyllabusReport {
            matched_course: false,
            matched_course_id: None,
            detected_code: None,
            detected_title: None,
            extracted_professor: String::new(),
            has_grade_distribution: false,
            has_assessment_dates: false,
            assessments: Vec::new(),
            warning_message: None,
            error_message: Some("O PDF do plano de ensino está vazio ou ilegível.".to_string()),
        };
    }

    let target_sem = semester.trim();
    let active: Vec<&SyllabusCourseCandidate> = candidates
        .iter()
        .filter(|c| target_sem.is_empty() || c.semester.eq_ignore_ascii_case(target_sem))
        .collect();

    if active.is_empty() {
        return ParsedSyllabusReport {
            matched_course: false,
            matched_course_id: None,
            detected_code: None,
            detected_title: None,
            extracted_professor: String::new(),
            has_grade_distribution: false,
            has_assessment_dates: false,
            assessments: Vec::new(),
            warning_message: None,
            error_message: Some(
                "Nenhuma disciplina matriculada neste semestre para vincular o plano.".to_string(),
            ),
        };
    }

    let evals: Vec<(&SyllabusCourseCandidate, ParsedSyllabusReport)> = active
        .into_iter()
        .map(|c| {
            let sem = if target_sem.is_empty() {
                c.semester.as_str()
            } else {
                target_sem
            };
            let rep = parse_syllabus_text(trimmed, &c.code, &c.name, &c.notes, sem);
            (c, rep)
        })
        .collect();

    let matched: Vec<&(&SyllabusCourseCandidate, ParsedSyllabusReport)> =
        evals.iter().filter(|(_, r)| r.matched_course).collect();

    let code_matched: Vec<&(&SyllabusCourseCandidate, ParsedSyllabusReport)> = matched
        .iter()
        .copied()
        .filter(|(c, r)| {
            let cand_code = extract_real_ufop_course_code(&c.code);
            match (cand_code, r.detected_code.as_deref()) {
                (Some(cc), Some(dc)) => cc.eq_ignore_ascii_case(dc),
                _ => false,
            }
        })
        .collect();

    if code_matched.len() == 1 {
        let (c, r) = code_matched[0];
        let mut out = r.clone();
        out.matched_course_id = Some(c.course_id.clone());
        out.detected_title = Some(c.name.clone());
        return out;
    }
    if matched.len() == 1 {
        let (c, r) = matched[0];
        let mut out = r.clone();
        out.matched_course_id = Some(c.course_id.clone());
        out.detected_title = Some(c.name.clone());
        return out;
    }
    if matched.is_empty() {
        let sample = &evals[0].1;
        let info = [
            sample.detected_code.as_deref(),
            sample.detected_title.as_deref(),
        ]
        .into_iter()
        .flatten()
        .collect::<Vec<_>>()
        .join(" · ");
        let info_label = if info.is_empty() {
            "disciplina não reconhecida".to_string()
        } else {
            info
        };
        return ParsedSyllabusReport {
            matched_course: false,
            matched_course_id: None,
            detected_code: sample.detected_code.clone(),
            detected_title: sample.detected_title.clone(),
            extracted_professor: String::new(),
            has_grade_distribution: false,
            has_assessment_dates: false,
            assessments: Vec::new(),
            warning_message: None,
            error_message: Some(format!(
                "Não foi possível vincular este Plano de Ensino ({info_label}) a nenhuma disciplina matriculada. Nenhuma alteração foi feita."
            )),
        };
    }

    ParsedSyllabusReport {
        matched_course: false,
        matched_course_id: None,
        detected_code: matched[0].1.detected_code.clone(),
        detected_title: matched[0].1.detected_title.clone(),
        extracted_professor: String::new(),
        has_grade_distribution: false,
        has_assessment_dates: false,
        assessments: Vec::new(),
        warning_message: None,
        error_message: Some(
            "Mais de uma disciplina matriculada corresponde a este plano. Selecione a disciplina manualmente abaixo."
                .to_string(),
        ),
    }
}

// ── 4. Parser de Histórico Escolar & Calculadora de CRE ────────────────────────────────────────

fn clean_transcript_professor_name(raw: &str) -> String {
    static RE_TP: OnceLock<Regex> = OnceLock::new();
    let stripped = RE_TP
        .get_or_init(|| Regex::new(r"(?i)\s*\(\s*(?:T\s*\+\s*P|T|P)\s*\)").expect("re"))
        .replace_all(raw, "");
    normalize_ufop_portuguese_text(&collapse_whitespace(&stripped))
}

/// Interpreta o texto extraído de um Histórico Escolar da UFOP (metadados, disciplinas cursadas,
/// notas, faltas, status e seção de professores ministrantes).
pub fn parse_academic_transcript_text(
    raw_text: &str,
) -> Result<ParsedTranscriptDocument, CampusError> {
    let lines: Vec<String> = raw_text
        .lines()
        .map(collapse_whitespace)
        .filter(|l| !l.is_empty())
        .collect();
    if lines.is_empty() {
        return Err(CampusError::InvalidInput(
            "Texto do Histórico Escolar vazio.".to_string(),
        ));
    }

    let collapsed = lines.join(" ");

    static RE_REG1: OnceLock<Regex> = OnceLock::new();
    static RE_REG2: OnceLock<Regex> = OnceLock::new();
    let registration_number = RE_REG1
        .get_or_init(|| Regex::new(r"\b(\d{2}\.\d\.\d{3,5})\b").expect("re"))
        .captures(&collapsed)
        .or_else(|| {
            RE_REG2
                .get_or_init(|| Regex::new(r"(?i)Matr[ií]cula\s*:?\s*([\d.\-/]+)").expect("re"))
                .captures(&collapsed)
        })
        .and_then(|c| c.get(1))
        .map(|m| m.as_str().trim_end_matches([',', '.', ';']).to_string())
        .filter(|s| !s.is_empty());

    static RE_NOME_INLINE: OnceLock<Regex> = OnceLock::new();
    static RE_NOME_HDR: OnceLock<Regex> = OnceLock::new();
    static RE_MAT_TAIL: OnceLock<Regex> = OnceLock::new();
    let re_nome_inline =
        RE_NOME_INLINE.get_or_init(|| Regex::new(r"(?i)^Nome\s*:\s*(.+)$").expect("re"));
    let re_nome_hdr =
        RE_NOME_HDR.get_or_init(|| Regex::new(r"(?i)^Nome(?:\s+Matr[ií]cula)?\s*$").expect("re"));
    let re_mat_tail =
        RE_MAT_TAIL.get_or_init(|| Regex::new(r"(?i)\bMatr[ií]cula\b.*$").expect("re"));
    let re_reg_strip = RE_REG1.get().unwrap();

    let mut full_name: Option<String> = None;
    for (i, line) in lines.iter().enumerate() {
        if let Some(caps) = re_nome_inline.captures(line) {
            let s1 = re_mat_tail.replace(&caps[1], "");
            let s2 = re_reg_strip.replace_all(&s1, "");
            let cand = s2.trim();
            if !cand.is_empty() {
                full_name = Some(normalize_ufop_portuguese_text(cand));
                break;
            }
        } else if re_nome_hdr.is_match(line) && i + 1 < lines.len() {
            let s1 = re_reg_strip.replace_all(&lines[i + 1], "");
            let s2 = re_mat_tail.replace(&s1, "");
            let cand = s2.trim();
            let norm = normalize_search_text(cand);
            if !cand.is_empty() && norm != "matricula" && norm != "filiacao" && norm != "historico"
            {
                full_name = Some(normalize_ufop_portuguese_text(cand));
                break;
            }
        }
    }

    static RE_CURSO: OnceLock<Regex> = OnceLock::new();
    static RE_SIT: OnceLock<Regex> = OnceLock::new();
    let re_curso = RE_CURSO.get_or_init(|| Regex::new(r"(?i)CURSO:\s*(.+)$").expect("re"));
    let re_sit = RE_SIT.get_or_init(|| Regex::new(r"(?i)\s+Situa[çc][aã]o\b.*$").expect("re"));
    let course_name = lines.iter().find_map(|l| {
        let caps = re_curso.captures(l)?;
        let cleaned = re_sit.replace(&caps[1], "").trim().to_string();
        if cleaned.is_empty() {
            None
        } else {
            Some(normalize_ufop_portuguese_text(&cleaned))
        }
    });

    static RE_CARGA: OnceLock<Regex> = OnceLock::new();
    static RE_TOTAL: OnceLock<Regex> = OnceLock::new();
    let total_required_hours: Option<u32> = RE_CARGA
        .get_or_init(|| Regex::new(r"(?i)CARGA\s+CURSO\s+(\d{3,5})\b").expect("re"))
        .captures(&collapsed)
        .and_then(|c| c[1].parse().ok());
    let completed_hours: Option<u32> = lines
        .iter()
        .find(|l| normalize_search_text(l).contains("obr:"))
        .and_then(|l| {
            RE_TOTAL
                .get_or_init(|| Regex::new(r"(?i)\bTOTAL\s*:\s*(\d{1,5})\b").expect("re"))
                .captures(l)
                .and_then(|c| c[1].parse().ok())
        })
        .or_else(|| {
            RE_TOTAL
                .get_or_init(|| Regex::new(r"(?i)\bTOTAL\s*:\s*(\d{1,5})\b").expect("re"))
                .captures(&collapsed)
                .and_then(|c| c[1].parse().ok())
        });

    static RE_ROW: OnceLock<Regex> = OnceLock::new();
    static RE_PROF_ROW: OnceLock<Regex> = OnceLock::new();
    static RE_PENDING: OnceLock<Regex> = OnceLock::new();
    static RE_ROW_GUARD: OnceLock<Regex> = OnceLock::new();
    static RE_TP_MARKER: OnceLock<Regex> = OnceLock::new();

    // Nota sem lookahead `(?!/)`: capturamos a sequência opcional entre `CH/CH` e o status,
    // e parseamos `grade` e `absences/total` de forma determinística no match!
    let re_row = RE_ROW.get_or_init(|| {
        Regex::new(r"(?i)^(\d{4})[/.-]([1234])\s+([A-Z]{2,4}\d{3,4}[A-Z]?)\s*-\s*(.+?)\s+(\d+)/\d+(?:\s+(.*?))?\s+(AP|RN|RF|NF|CS|TR|DP|AE|DE|DJ|EA|PF|X)\b")
            .expect("re")
    });
    let re_prof_row = RE_PROF_ROW.get_or_init(|| {
        Regex::new(r"(?i)^(\d{4})[/.-]([1234])\s+([A-Z]{2,4}\d{3,4}[A-Z]?)\s+(.+?)$").expect("re")
    });
    let re_pending = RE_PENDING.get_or_init(|| {
        Regex::new(r"(?i)^\d{4}[/.-][1234]\s+[A-Z]{2,4}\d{3,4}[A-Z]?\s*-").expect("re")
    });
    let re_row_guard = RE_ROW_GUARD.get_or_init(|| {
        Regex::new(r"(?i)\d+/\d+\s+(?:AP|RN|RF|NF|CS|TR|DP|AE|DE|DJ|EA|PF|X)\b").expect("re")
    });
    let re_tp_marker =
        RE_TP_MARKER.get_or_init(|| Regex::new(r"(?i)\(\s*(?:T\s*\+\s*P|T|P)\s*\)").expect("re"));

    let mut entries: Vec<ParsedTranscriptEntry> = Vec::new();
    let mut profs_by_sem_code: HashMap<(String, String), String> = HashMap::new();
    let mut seen_ids: HashSet<String> = HashSet::new();
    let mut in_profs_section = false;
    let mut idx = 0usize;

    while idx < lines.len() {
        let line = &lines[idx];
        let norm_line = normalize_search_text(line);
        if norm_line.contains("professores ministrantes") {
            in_profs_section = true;
            idx += 1;
            continue;
        }
        if in_profs_section
            && (norm_line.starts_with("abreviaturas usadas")
                || norm_line.starts_with("situacao na disciplina")
                || norm_line.starts_with("criterio de avaliacao"))
        {
            in_profs_section = false;
        }

        let combined_buf;
        let mut consumed_next = false;
        let row_caps = if let Some(c) = re_row.captures(line) {
            Some(c)
        } else if !in_profs_section && re_pending.is_match(line) && idx + 1 < lines.len() {
            combined_buf = format!("{line} {}", lines[idx + 1]);
            if let Some(c) = re_row.captures(&combined_buf) {
                consumed_next = true;
                Some(c)
            } else {
                None
            }
        } else {
            None
        };

        if let Some(caps) = row_caps {
            let semester = format!("{}.{}", &caps[1], &caps[2]);
            let code = caps[3].to_uppercase();
            let name = normalize_ufop_portuguese_text(&caps[4]);
            let workload_hours = caps[5].parse::<u32>().unwrap_or(60).max(1);
            let middle = caps.get(6).map(|m| m.as_str()).unwrap_or("");
            let (grade, absences, total_classes) = parse_transcript_middle(middle, workload_hours);
            let status = caps[7].to_uppercase();

            let sem_slug = semester.replace('.', "_");
            let mut entry_id = format!("tx_{sem_slug}_{}", code.to_lowercase());
            if !seen_ids.insert(entry_id.clone()) {
                entry_id = format!("{entry_id}_{}", entries.len() + 1);
                seen_ids.insert(entry_id.clone());
            }

            entries.push(ParsedTranscriptEntry {
                id: entry_id,
                semester,
                code,
                name,
                workload_hours,
                grade,
                absences,
                total_classes,
                status,
                professor: String::new(),
            });
            idx += if consumed_next { 2 } else { 1 };
            continue;
        }

        if let Some(pcaps) = re_prof_row.captures(line) {
            let raw_rest = pcaps[4].trim();
            let looks_like_p1 = raw_rest.starts_with('-') || re_row_guard.is_match(raw_rest);
            if !looks_like_p1 && (in_profs_section || re_tp_marker.is_match(raw_rest)) {
                let sem = format!("{}.{}", &pcaps[1], &pcaps[2]);
                let code = pcaps[3].to_uppercase();
                let prof = clean_transcript_professor_name(raw_rest);
                if !prof.is_empty() {
                    profs_by_sem_code.insert((sem, code), prof);
                }
            }
        }
        idx += 1;
    }

    if entries.is_empty() {
        return Err(CampusError::InvalidInput(
            "Não foi possível identificar disciplinas neste Histórico Escolar da UFOP.".to_string(),
        ));
    }

    for entry in &mut entries {
        if let Some(prof) = profs_by_sem_code.get(&(entry.semester.clone(), entry.code.clone())) {
            entry.professor = prof.clone();
        }
    }

    Ok(ParsedTranscriptDocument {
        full_name,
        registration_number,
        course_name,
        total_required_hours,
        completed_hours,
        entries,
    })
}

fn parse_transcript_middle(middle: &str, workload_hours: u32) -> (Option<f64>, u32, u32) {
    let mut grade: Option<f64> = None;
    let mut absences: u32 = 0;
    let mut total_classes: u32 = (workload_hours * 12) / 10;

    for token in middle.split_whitespace() {
        if token == "--" || token == "-" {
            continue;
        }
        if let Some((a_str, t_str)) = token.split_once('/') {
            if let (Ok(a), Ok(t)) = (a_str.parse::<u32>(), t_str.parse::<u32>()) {
                absences = a;
                total_classes = t;
            }
        } else if grade.is_none()
            && let Ok(g) = token.replace(',', ".").parse::<f64>()
        {
            grade = Some(g.clamp(0.0, 10.0));
        }
    }
    (grade, absences, total_classes)
}

fn round_cre_2(val: f64) -> f64 {
    if !val.is_finite() {
        0.0
    } else {
        (val * 100.0).round() / 100.0
    }
}

/// Calcula o relatório oficial de CRE (Coeficiente de Rendimento Escolar) geral e por semestre,
/// suportando disciplinas extras de simulação.
pub fn compute_transcript_cre_report(
    entries: &[ParsedTranscriptEntry],
    total_required_hours: u32,
    extra_courses: &[TranscriptSimulationCourse],
) -> TranscriptCreReport {
    let mut weighted_sum = 0.0f64;
    let mut weighted_hours = 0u32;
    let mut completed = 0u32;
    let mut approved = 0u32;
    let mut failed_grade = 0u32;
    let mut failed_abs = 0u32;

    for e in entries {
        match e.status.as_str() {
            "AP" | "AE" | "DP" => {
                completed += e.workload_hours;
                approved += 1;
            }
            "RN" => failed_grade += 1,
            "RF" => failed_abs += 1,
            "NF" => {
                failed_grade += 1;
                failed_abs += 1;
            }
            _ => {}
        }
        if let Some(g) = e.grade
            && e.workload_hours > 0
        {
            weighted_sum += g * (e.workload_hours as f64);
            weighted_hours += e.workload_hours;
        }
    }

    for extra in extra_courses {
        if extra.workload_hours > 0 {
            weighted_sum += extra.grade.clamp(0.0, 10.0) * (extra.workload_hours as f64);
            weighted_hours += extra.workload_hours;
        }
    }

    let overall_cre = if weighted_hours > 0 {
        round_cre_2(weighted_sum / (weighted_hours as f64))
    } else {
        0.0
    };

    let mut grouped: BTreeMap<String, Vec<ParsedTranscriptEntry>> = BTreeMap::new();
    for e in entries {
        grouped
            .entry(e.semester.clone())
            .or_default()
            .push(e.clone());
    }

    let semesters: Vec<TranscriptSemesterSummary> = grouped
        .into_iter()
        .rev()
        .map(|(semester, list)| {
            let mut s_sum = 0.0f64;
            let mut s_hrs = 0u32;
            let mut s_app = 0u32;
            let mut s_fail = 0u32;
            let mut s_prog = 0u32;
            let mut total_w = 0u32;
            for e in &list {
                total_w += e.workload_hours;
                match e.status.as_str() {
                    "AP" | "AE" | "DP" => s_app += 1,
                    "RN" | "RF" | "NF" => s_fail += 1,
                    "CS" => s_prog += 1,
                    _ => {}
                }
                if let Some(g) = e.grade
                    && e.workload_hours > 0
                {
                    s_sum += g * (e.workload_hours as f64);
                    s_hrs += e.workload_hours;
                }
            }
            TranscriptSemesterSummary {
                semester,
                cre: if s_hrs > 0 {
                    round_cre_2(s_sum / (s_hrs as f64))
                } else {
                    0.0
                },
                total_workload_hours: total_w,
                approved_count: s_app,
                failed_count: s_fail,
                in_progress_count: s_prog,
                courses: list,
            }
        })
        .collect();

    TranscriptCreReport {
        overall_cre,
        total_required_hours: if total_required_hours > 0 {
            total_required_hours
        } else {
            3610
        },
        completed_hours: completed,
        total_approved: approved,
        total_failed_by_grade: failed_grade,
        total_failed_by_absence: failed_abs,
        semesters,
    }
}

// ── 5. Parser de Calendário Acadêmico ──────────────────────────────────────────────────────────

fn classify_calendar_event_category(norm_title: &str) -> &'static str {
    static RE_HOL: OnceLock<Regex> = OnceLock::new();
    static RE_REC: OnceLock<Regex> = OnceLock::new();
    static RE_EVAL: OnceLock<Regex> = OnceLock::new();
    static RE_SEM: OnceLock<Regex> = OnceLock::new();
    static RE_ENS: OnceLock<Regex> = OnceLock::new();

    if RE_HOL
        .get_or_init(|| {
            Regex::new(r"feriado|ponto\s+facultativo|carnaval|finados|tiradentes|natal|consciencia|republica|independencia|padroeira|pascoa|corpus")
                .expect("re")
        })
        .is_match(norm_title)
    {
        "Feriado"
    } else if RE_REC
        .get_or_init(|| Regex::new(r"recesso|ferias|pausa").expect("re"))
        .is_match(norm_title)
    {
        "Recesso"
    } else if RE_EVAL
        .get_or_init(|| Regex::new(r"exame|prova|avaliac").expect("re"))
        .is_match(norm_title)
    {
        "Avaliação"
    } else if RE_SEM
        .get_or_init(|| Regex::new(r"inicio|termino|encerramento|semestre|letivo|letiva").expect("re"))
        .is_match(norm_title)
    {
        "Semestre"
    } else if RE_ENS
        .get_or_init(|| Regex::new(r"estudo|semana|mostra|seminario").expect("re"))
        .is_match(norm_title)
    {
        "Ensino"
    } else {
        "Acadêmico"
    }
}

/// Interpreta o texto de um Calendário Acadêmico oficial da UFOP, filtrando cabeçalhos/ruído,
/// deduplicando e classificando eventos por categoria.
pub fn parse_academic_calendar_text(
    raw_text: &str,
    semester: &str,
    default_year: u32,
) -> Vec<ParsedCalendarEvent> {
    static RE_KEEP: OnceLock<Regex> = OnceLock::new();
    static RE_BOILER: OnceLock<Regex> = OnceLock::new();
    static RE_MONTH_HDR: OnceLock<Regex> = OnceLock::new();

    let re_keep = RE_KEEP.get_or_init(|| {
        Regex::new(r"feriado|recesso|facultativo|ponto\s+facultativo|matricula|trancamento|exame|especial|especiais|inicio|termino|encerramento|prazo|ajuste|inscricao|colacao|semana|letivo|letiva|aula|aulas|suspensao|calendario|ferias|requerimento|solicitacao|divulgacao|sabado\s+letivo|natal|finados|tiradentes|carnaval|consciencia|republica|independencia|padroeira|pascoa|corpus")
            .expect("re")
    });
    let re_boiler = RE_BOILER.get_or_init(|| {
        Regex::new(r"^\s*(?:resolucao|portaria|edital|pagina|pag\.|cep\b|cnpj\b|documento\s+assinado|codigo\s+verificador|publicado\s+em|aprovado\s+em|universidade\s+federal|pro-?reitoria|conselho)")
            .expect("re")
    });
    let re_month_hdr = RE_MONTH_HDR.get_or_init(|| {
        Regex::new(r"(?i)^(janeiro|fevereiro|mar[çc]o|abril|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro)(?:\s*(?:de|/|-)?\s*(\d{4}))?$")
            .expect("re")
    });

    let lines: Vec<String> = raw_text
        .lines()
        .map(collapse_whitespace)
        .filter(|l| !l.is_empty())
        .collect();

    let mut section_month: Option<u32> = None;
    let mut section_year: u32 = default_year;

    struct Cand {
        iso_date: String,
        title: String,
        category: String,
        matches_kw: bool,
    }
    let mut cands = Vec::new();

    for line in &lines {
        if let Some(caps) = re_month_hdr.captures(line) {
            section_month = parse_portuguese_month_number(&caps[1]);
            section_year = normalize_year(caps.get(2).map(|m| m.as_str()), default_year) as u32;
            continue;
        }
        let norm_line = normalize_search_text(line);
        if re_boiler.is_match(&norm_line) && !re_keep.is_match(&norm_line) {
            continue;
        }
        let Some(parsed) = extract_date_from_segment(line, section_year, section_month) else {
            continue;
        };
        if parsed.is_bare_date || parsed.remaining_title.chars().count() < 3 {
            continue;
        }
        let title = if parsed.remaining_title.chars().count() > 110 {
            let cut: String = parsed.remaining_title.chars().take(107).collect();
            format!("{}...", cut.trim_end())
        } else {
            parsed.remaining_title
        };
        let norm_title = normalize_search_text(&title);
        let matches_kw = re_keep.is_match(&norm_title);
        cands.push(Cand {
            iso_date: parsed.iso_date,
            title,
            category: classify_calendar_event_category(&norm_title).to_string(),
            matches_kw,
        });
    }

    let has_any_kw = cands.iter().any(|c| c.matches_kw);
    let mut filtered: Vec<Cand> = if has_any_kw {
        cands.into_iter().filter(|c| c.matches_kw).collect()
    } else {
        cands
    };

    let mut seen: HashSet<(String, String)> = HashSet::new();
    filtered.retain(|c| seen.insert((c.iso_date.clone(), normalize_dedup_key(&c.title))));
    filtered.sort_by(|a, b| a.iso_date.cmp(&b.iso_date));

    let sem_slug = semester.replace('.', "_");
    filtered
        .into_iter()
        .enumerate()
        .filter_map(|(idx, item)| {
            let (norm_iso, day_number, month_short) = parse_due_date_parts(&item.iso_date)?;
            Some(ParsedCalendarEvent {
                id: format!("cal_{}_{}_{}", sem_slug, idx + 1, norm_iso.replace('-', "")),
                semester: semester.to_string(),
                event_date: norm_iso,
                day_number,
                month_short,
                title: item.title,
                category: item.category,
            })
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn enrollment_certificate_parses_meta_courses_ead_and_merged_grid() {
        let sample = "\
UNIVERSIDADE FEDERAL DE OURO PRETO
ATESTADO DE MATRÍCULA 2026/2
Atestamos que MARIA CLARA SANTOS matrícula nº 24.1.4022 está regularmente matriculada no curso de CIÊNCIA DA COMPUTAÇÃO, cuja oferta ocorre no campus Ouro Preto.
Início das Aulas: 24 de agosto de 2026
Término das Aulas: 23 de dezembro de 2026
BCC202 11 ESTRUTURAS DE DADOS I ICEB PORTUGUÊS
MTM122 21 CÁLCULO DIFERENCIAL E INTEGRAL I BLOCO DE SALAS PORTUGUÊS
CSI105 11 INTRODUÇÃO À COMPUTAÇÃO EAD PORTUGUÊS
Horário       Segunda           Terça             Quarta
08:00 - 08:50 BCC202-11T        MTM122-21T
08:50 - 09:40 BCC202-11T        MTM122-21T
";
        let res = parse_enrollment_certificate_text(sample).expect("parse enrollment");
        assert_eq!(res.semester, "2026.2");
        assert_eq!(res.student_name.as_deref(), Some("Maria Clara Santos"));
        assert_eq!(res.registration_number.as_deref(), Some("24.1.4022"));
        assert_eq!(res.course_name.as_deref(), Some("Ciência da Computação"));
        assert_eq!(res.campus_id.as_deref(), Some("op_cruzeiro"));
        assert_eq!(res.semester_start_date.as_deref(), Some("2026-08-24"));
        assert_eq!(res.semester_end_date.as_deref(), Some("2026-12-23"));
        assert_eq!(res.courses.len(), 3);
        assert_eq!(res.courses[0].code, "BCC202");
        assert!(!res.courses[0].is_ead);
        assert_eq!(res.courses[2].code, "CSI105");
        assert!(res.courses[2].is_ead);
        assert_eq!(res.merged_slots.len(), 2);
        let bcc_slot = res
            .merged_slots
            .iter()
            .find(|s| s.course_code == "BCC202")
            .unwrap();
        assert_eq!(bcc_slot.start_time, "08:00");
        assert_eq!(bcc_slot.end_time, "09:40");
        assert_eq!(bcc_slot.weight, 2);
    }

    #[test]
    fn syllabus_parser_extracts_professor_distribution_assessments_and_rejects_mismatch() {
        let syllabus = "\
UNIVERSIDADE FEDERAL DE OURO PRETO
PLANO DE ENSINO - 2026.2
Disciplina: BCC202 - Estruturas de Dados I
Docente: Prof. Dr. Carlos Eduardo (carlos@ufop.edu.br)
Critérios de avaliação:
Prova 1 - 15/10/2026 - 30 pontos
Trabalho Prático 1 - 12/11/2026 - 40 pontos
Exame Especial - 18/12/2026
Observação: Em caso de falta o aluno terá direito à segunda chamada em 20/11/2026.
";
        let report = parse_syllabus_text(syllabus, "BCC202", "Estruturas de Dados I", "", "2026.2");
        assert!(report.matched_course);
        assert_eq!(report.detected_code.as_deref(), Some("BCC202"));
        assert!(report.extracted_professor.contains("Carlos Eduardo"));
        assert!(report.has_grade_distribution);
        assert!(report.has_assessment_dates);
        assert_eq!(report.assessments.len(), 3);
        assert_eq!(report.assessments[0].due_date, "2026-10-15");
        assert_eq!(report.assessments[0].title, "PROVA 1 ED I");
        assert_eq!(report.assessments[0].kind, "Prova");
        assert_eq!(report.assessments[1].kind, "Trabalho");

        let edo_syllabus = "\
PLANO DE ENSINO - 2026.2
Disciplina: MTM125 - Introdução às Equações Diferenciais Ordinárias
Prova 1 - 10/10/2026
Trabalho de Circuitos Digitais - 20/11/2026
";
        let edo_rep = parse_syllabus_text(
            edo_syllabus,
            "MTM125",
            "Introdução às Equações Diferenciais Ordinárias",
            "",
            "2026.2",
        );
        assert!(edo_rep.matched_course);
        assert_eq!(edo_rep.assessments[0].title, "PROVA 1 EDO");
        assert_eq!(
            edo_rep.assessments[1].title,
            "TRABALHO DE CIRCUITOS DIGITAIS"
        );

        let comma_syllabus = "\
PLANO DE ENSINO - 2026.2
Disciplina: CAT101 - Circuitos Elétricos
10/11/2026 - Prova 1 (3,5 pts), 24/11/2026 - Prova 2 (3,5 pts)
";
        let comma_rep = parse_syllabus_text(
            comma_syllabus,
            "CAT101",
            "Circuitos Elétricos",
            "",
            "2026.2",
        );
        assert!(comma_rep.matched_course);
        assert_eq!(comma_rep.assessments.len(), 2);
        assert_eq!(comma_rep.assessments[0].due_date, "2026-11-10");
        assert_eq!(comma_rep.assessments[1].due_date, "2026-11-24");

        let mismatch = parse_syllabus_text(syllabus, "MTM122", "Cálculo I", "", "2026.2");
        assert!(!mismatch.matched_course);
        assert!(mismatch.error_message.is_some());

        let auto = parse_syllabus_auto_detect_text(
            syllabus,
            &[
                SyllabusCourseCandidate {
                    course_id: "c_mtm".into(),
                    code: "MTM122".into(),
                    name: "Cálculo I".into(),
                    notes: String::new(),
                    semester: "2026.2".into(),
                },
                SyllabusCourseCandidate {
                    course_id: "c_bcc".into(),
                    code: "BCC202".into(),
                    name: "Estruturas de Dados I".into(),
                    notes: String::new(),
                    semester: "2026.2".into(),
                },
            ],
            "2026.2",
        );
        assert!(auto.matched_course);
        assert_eq!(auto.matched_course_id.as_deref(), Some("c_bcc"));
    }

    #[test]
    fn transcript_parser_and_cre_calculator_match_ufop_rules() {
        let tx = "\
HISTÓRICO ESCOLAR
Nome: LUCAS FERREIRA
Matrícula: 22.2.4010
CURSO: CIÊNCIA DA COMPUTAÇÃO
CARGA CURSO 3200
2025/1 BCC201 - INTRODUÇÃO À PROGRAMAÇÃO 60/60 8,5 2/60 AP
2025/1 MTM122 - CÁLCULO I 60/60 5,5 6/60 RN
2025/2 BCC202 - ESTRUTURAS DE DADOS I 60/60 -- 0/60 CS
PROFESSORES MINISTRANTES
2025/1 BCC201 JOAO ANTONIO GONCALVES (T+P)
";
        let doc = parse_academic_transcript_text(tx).expect("parse transcript");
        assert_eq!(doc.full_name.as_deref(), Some("Lucas Ferreira"));
        assert_eq!(doc.registration_number.as_deref(), Some("22.2.4010"));
        assert_eq!(doc.total_required_hours, Some(3200));
        assert_eq!(doc.entries.len(), 3);
        assert_eq!(doc.entries[0].professor, "João Antônio Gonçalves");
        assert_eq!(doc.entries[0].grade, Some(8.5));
        assert_eq!(doc.entries[2].status, "CS");

        let report = compute_transcript_cre_report(&doc.entries, 3200, &[]);
        assert!((report.overall_cre - 7.0).abs() < 0.01);
        assert_eq!(report.completed_hours, 60);
        assert_eq!(report.total_approved, 1);
        assert_eq!(report.total_failed_by_grade, 1);

        let sim = compute_transcript_cre_report(
            &doc.entries,
            3200,
            &[TranscriptSimulationCourse {
                workload_hours: 60,
                grade: 10.0,
            }],
        );
        assert!((sim.overall_cre - 8.0).abs() < 0.01);

        // Verifica que nota manual em disciplina CS entra no CRE e NF incrementa nota + falta
        let manual_entries = vec![
            ParsedTranscriptEntry {
                id: "t1".into(),
                semester: "2026.2".into(),
                code: "BCC202".into(),
                name: "ED I".into(),
                workload_hours: 60,
                grade: Some(9.0),
                absences: 0,
                total_classes: 72,
                status: "CS".into(),
                professor: String::new(),
            },
            ParsedTranscriptEntry {
                id: "t2".into(),
                semester: "2025.2".into(),
                code: "FIS105".into(),
                name: "Física I".into(),
                workload_hours: 60,
                grade: Some(3.0),
                absences: 30,
                total_classes: 72,
                status: "NF".into(),
                professor: String::new(),
            },
        ];
        let manual_rep = compute_transcript_cre_report(&manual_entries, 3200, &[]);
        assert!((manual_rep.overall_cre - 6.0).abs() < 0.01);
        assert_eq!(manual_rep.total_failed_by_grade, 1);
        assert_eq!(manual_rep.total_failed_by_absence, 1);
    }

    #[test]
    fn academic_calendar_parser_handles_month_headers_dates_boilerplate_and_categories() {
        let cal = "\
UNIVERSIDADE FEDERAL DE OURO PRETO
Resolução CEPE nº 9999 - publicada em 10/07/2026
Agosto 2026
24 - Início do período letivo 2026/2
Novembro 2026
02 - Finados (Feriado Nacional)
15 de novembro de 2026 - Proclamação da República (Feriado)
18/12/2026 a 22/12/2026 - Período de Exames Especiais
";
        let events = parse_academic_calendar_text(cal, "2026.2", 2026);
        assert_eq!(events.len(), 4);
        assert_eq!(events[0].event_date, "2026-08-24");
        assert_eq!(events[0].category, "Semestre");
        assert_eq!(events[1].event_date, "2026-11-02");
        assert_eq!(events[1].category, "Feriado");
        assert_eq!(events[2].event_date, "2026-11-15");
        assert_eq!(events[2].category, "Feriado");
        assert_eq!(events[3].event_date, "2026-12-18");
        assert_eq!(events[3].category, "Avaliação");
    }

    #[test]
    fn parse_due_date_parts_rejects_invalid_dates_without_hardcoded_fallback() {
        assert_eq!(
            Some((
                "2026-09-15".to_string(),
                "15".to_string(),
                "SET".to_string()
            )),
            parse_due_date_parts("2026-09-15")
        );
        assert_eq!(None, parse_due_date_parts(""));
        assert_eq!(None, parse_due_date_parts("invalid-date"));
        assert_eq!(None, parse_due_date_parts("2026-02-31"));
    }
}
