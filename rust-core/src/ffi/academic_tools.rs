//! Exports UniFFI dos 4 módulos acadêmicos puros compartilhados entre Android e iOS:
//! - Codec `.ufopgrade` + QR compacto `UFOPG1:` (`domain::grade_codec`)
//! - Normalizador PT-BR UFOP (`domain::text_normalizer`)
//! - Motor da Grade Dinâmica Interativa (`domain::curriculum_grid`)
//! - Parsers de Matrícula, Ementa, Histórico Escolar (+ CRE) e Calendário (`domain::parsers`)

use crate::CampusError;
use crate::domain::{curriculum_grid, grade_codec, parsers, text_normalizer};
use crate::models::{
    CurriculumConsecutiveWindowInfo, CurriculumCourseState, CurriculumCourseStateV2,
    CurriculumCourseStatus, CurriculumEvaluationOptions, CurriculumGridSummary,
    CurriculumMatrixSpec, CurriculumMatrixVersionMatch, CurriculumSemesterTerm,
    CurriculumToggleResult, GradeBundlePreview, ParsedCalendarEvent, ParsedEnrollmentCertificate,
    ParsedSyllabusReport, ParsedTranscriptDocument, ParsedTranscriptEntry, SyllabusCourseCandidate,
    TranscriptCreReport, TranscriptSimulationCourse,
};

// ── 1. Grade Codec (.ufopgrade + QR UFOPG1:) ───────────────────────────────────────────────────

#[uniffi::export]
pub fn parse_ufop_grade_preview(
    raw_text: String,
    source_label: String,
) -> Result<GradeBundlePreview, CampusError> {
    grade_codec::parse_ufop_grade_preview(&raw_text, &source_label)
}

#[uniffi::export]
pub fn encode_ufop_grade_qr(bundle_json: String) -> Result<String, CampusError> {
    grade_codec::encode_ufop_grade_qr(&bundle_json)
}

#[uniffi::export]
pub fn decode_ufop_grade_qr(qr_text: String) -> Result<String, CampusError> {
    grade_codec::decode_ufop_grade_qr(&qr_text)
}

#[uniffi::export]
pub fn sanitize_grade_filename_token(raw: String) -> String {
    grade_codec::sanitize_grade_filename_token(&raw)
}

#[uniffi::export]
pub fn suggested_grade_filename(student_name: String) -> String {
    grade_codec::suggested_grade_filename(&student_name)
}

// ── 2. Normalizador PT-BR UFOP ─────────────────────────────────────────────────────────────────

#[uniffi::export]
pub fn normalize_ufop_portuguese_text(raw: String) -> String {
    text_normalizer::normalize_ufop_portuguese_text(&raw)
}

#[uniffi::export]
pub fn strip_diacritics_lower(value: String) -> String {
    text_normalizer::strip_diacritics_lower(&value)
}

#[uniffi::export]
pub fn format_academic_assessment_title(raw: String) -> String {
    text_normalizer::format_academic_assessment_title(&raw)
}

#[uniffi::export]
pub fn extract_department_acronym(raw: String) -> String {
    text_normalizer::extract_department_acronym(&raw)
}

#[uniffi::export]
pub fn derive_course_code_fallback(
    explicit_code: Option<String>,
    notes: String,
    course_id: String,
    course_name: String,
) -> String {
    text_normalizer::derive_course_code_fallback(
        explicit_code.as_deref(),
        &notes,
        &course_id,
        &course_name,
    )
}

// ── 3. Motor da Grade Dinâmica Interativa ──────────────────────────────────────────────────────

#[uniffi::export]
pub fn curriculum_sanitize_completed(
    matrix: CurriculumMatrixSpec,
    completed_codes: Vec<String>,
) -> Vec<String> {
    curriculum_grid::curriculum_sanitize_completed(&matrix, &completed_codes)
}

#[uniffi::export]
pub fn curriculum_course_status(
    matrix: CurriculumMatrixSpec,
    course_code: String,
    completed_codes: Vec<String>,
) -> CurriculumCourseStatus {
    curriculum_grid::curriculum_course_status(&matrix, &course_code, &completed_codes)
}

#[uniffi::export]
pub fn curriculum_evaluate_all_statuses(
    matrix: CurriculumMatrixSpec,
    completed_codes: Vec<String>,
) -> Vec<CurriculumCourseState> {
    curriculum_grid::curriculum_evaluate_all_statuses(&matrix, &completed_codes)
}

#[uniffi::export]
pub fn curriculum_toggle_course(
    matrix: CurriculumMatrixSpec,
    course_code: String,
    completed_codes: Vec<String>,
) -> CurriculumToggleResult {
    curriculum_grid::curriculum_toggle_course(&matrix, &course_code, &completed_codes)
}

#[uniffi::export]
pub fn curriculum_summarize_progress(
    matrix: CurriculumMatrixSpec,
    completed_codes: Vec<String>,
    already_sanitized: bool,
) -> CurriculumGridSummary {
    curriculum_grid::curriculum_summarize_progress(&matrix, &completed_codes, already_sanitized)
}

#[uniffi::export]
pub fn curriculum_sanitize_completed_with_options(
    matrix: CurriculumMatrixSpec,
    completed_codes: Vec<String>,
    options: CurriculumEvaluationOptions,
) -> Vec<String> {
    curriculum_grid::curriculum_sanitize_completed_with_options(&matrix, &completed_codes, &options)
}

#[uniffi::export]
pub fn curriculum_evaluate_all_statuses_with_options(
    matrix: CurriculumMatrixSpec,
    completed_codes: Vec<String>,
    options: CurriculumEvaluationOptions,
) -> Vec<CurriculumCourseStateV2> {
    curriculum_grid::curriculum_evaluate_all_statuses_with_options(
        &matrix,
        &completed_codes,
        &options,
    )
}

#[uniffi::export]
pub fn curriculum_toggle_course_with_options(
    matrix: CurriculumMatrixSpec,
    course_code: String,
    completed_codes: Vec<String>,
    options: CurriculumEvaluationOptions,
) -> CurriculumToggleResult {
    curriculum_grid::curriculum_toggle_course_with_options(
        &matrix,
        &course_code,
        &completed_codes,
        &options,
    )
}

#[uniffi::export]
pub fn curriculum_summarize_progress_with_options(
    matrix: CurriculumMatrixSpec,
    completed_codes: Vec<String>,
    options: CurriculumEvaluationOptions,
    already_sanitized: bool,
) -> CurriculumGridSummary {
    curriculum_grid::curriculum_summarize_progress_with_options(
        &matrix,
        &completed_codes,
        &options,
        already_sanitized,
    )
}

#[uniffi::export]
pub fn curriculum_consecutive_window_info(
    matrix: CurriculumMatrixSpec,
    completed_codes: Vec<String>,
    options: CurriculumEvaluationOptions,
) -> CurriculumConsecutiveWindowInfo {
    curriculum_grid::curriculum_consecutive_window_info(&matrix, &completed_codes, &options)
}

#[uniffi::export]
pub fn curriculum_ufop_default_weekly_hours_limit(course_code: String, course_name: String) -> u32 {
    curriculum_grid::curriculum_ufop_default_weekly_hours_limit(&course_code, &course_name)
}

#[uniffi::export]
pub fn curriculum_parse_semester_term(raw: String) -> Option<CurriculumSemesterTerm> {
    curriculum_grid::curriculum_parse_semester_term(&raw)
}

#[uniffi::export]
pub fn curriculum_search_matrices(
    matrices: Vec<CurriculumMatrixSpec>,
    query: String,
) -> Vec<String> {
    curriculum_grid::curriculum_search_matrices(&matrices, &query)
}

#[uniffi::export]
pub fn curriculum_resolve_matrix_version(
    matrices: Vec<CurriculumMatrixSpec>,
    course_name: String,
    registration_number: String,
    earliest_transcript_semester: Option<String>,
) -> Option<CurriculumMatrixVersionMatch> {
    curriculum_grid::curriculum_resolve_matrix_version(
        &matrices,
        &course_name,
        &registration_number,
        earliest_transcript_semester.as_deref(),
    )
}

// ── 4. Parsers Acadêmicos UFOP (Texto Puro) ────────────────────────────────────────────────────

#[uniffi::export]
pub fn parse_enrollment_certificate_text(
    raw_text: String,
) -> Result<ParsedEnrollmentCertificate, CampusError> {
    parsers::parse_enrollment_certificate_text(&raw_text)
}

#[uniffi::export]
pub fn parse_syllabus_text(
    raw_text: String,
    target_course_code: String,
    target_course_name: String,
    target_course_notes: String,
    semester: String,
) -> ParsedSyllabusReport {
    parsers::parse_syllabus_text(
        &raw_text,
        &target_course_code,
        &target_course_name,
        &target_course_notes,
        &semester,
    )
}

#[uniffi::export]
pub fn parse_syllabus_auto_detect_text(
    raw_text: String,
    candidates: Vec<SyllabusCourseCandidate>,
    semester: String,
) -> ParsedSyllabusReport {
    parsers::parse_syllabus_auto_detect_text(&raw_text, &candidates, &semester)
}

#[uniffi::export]
pub fn parse_academic_transcript_text(
    raw_text: String,
) -> Result<ParsedTranscriptDocument, CampusError> {
    parsers::parse_academic_transcript_text(&raw_text)
}

#[uniffi::export]
pub fn compute_transcript_cre_report(
    entries: Vec<ParsedTranscriptEntry>,
    total_required_hours: u32,
    extra_courses: Vec<TranscriptSimulationCourse>,
) -> TranscriptCreReport {
    parsers::compute_transcript_cre_report(&entries, total_required_hours, &extra_courses)
}

#[uniffi::export]
pub fn parse_academic_calendar_text(
    raw_text: String,
    semester: String,
    default_year: u32,
) -> Vec<ParsedCalendarEvent> {
    parsers::parse_academic_calendar_text(&raw_text, &semester, default_year)
}
