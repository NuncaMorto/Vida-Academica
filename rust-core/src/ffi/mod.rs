pub mod academic_tools;
#[cfg(feature = "legacy-sqlite")]
pub mod campus_engine;
pub mod map_engine;

use crate::domain;

pub use academic_tools::{
    compute_transcript_cre_report, curriculum_consecutive_window_info, curriculum_course_status,
    curriculum_evaluate_all_statuses, curriculum_evaluate_all_statuses_with_options,
    curriculum_parse_semester_term, curriculum_resolve_matrix_version,
    curriculum_sanitize_completed, curriculum_sanitize_completed_with_options,
    curriculum_search_matrices, curriculum_summarize_progress,
    curriculum_summarize_progress_with_options, curriculum_toggle_course,
    curriculum_toggle_course_with_options, curriculum_ufop_default_weekly_hours_limit,
    decode_ufop_grade_qr, derive_course_code_fallback, encode_ufop_grade_qr,
    extract_department_acronym, format_academic_assessment_title, normalize_ufop_portuguese_text,
    parse_academic_calendar_text, parse_academic_transcript_text,
    parse_enrollment_certificate_text, parse_syllabus_auto_detect_text, parse_syllabus_text,
    parse_ufop_grade_preview, sanitize_grade_filename_token, strip_diacritics_lower,
    suggested_grade_filename,
};
#[cfg(feature = "legacy-sqlite")]
pub use campus_engine::CampusEngine;
pub use map_engine::{CampusMapEngine, validate_overlay};

#[derive(uniffi::Error, thiserror::Error, Debug)]
#[uniffi(flat_error)]
pub enum CampusError {
    #[error("Erro de banco de dados SQLite: {0}")]
    Database(String),
    #[error("Registro não encontrado: {0}")]
    NotFound(String),
    #[error("Parâmetro inválido: {0}")]
    InvalidInput(String),
}

#[cfg(feature = "legacy-sqlite")]
impl From<rusqlite::Error> for CampusError {
    fn from(err: rusqlite::Error) -> Self {
        Self::Database(err.to_string())
    }
}

/// Calcula o limite máximo de faltas no padrão UFOP (25% da carga horária em horas-aula de 50 min).
#[uniffi::export]
pub fn calculate_max_absences(workload_hours: u32) -> u32 {
    domain::attendance::calculate_max_absences(workload_hours)
}
