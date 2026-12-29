#[cfg(feature = "legacy-sqlite")]
pub mod db;
pub mod domain;
pub mod ffi;
#[cfg(feature = "legacy-sqlite")]
mod legacy_models;
pub mod models;
#[cfg(feature = "legacy-sqlite")]
pub mod repository;

#[cfg(all(test, feature = "legacy-sqlite"))]
mod tests;

#[cfg(feature = "legacy-sqlite")]
pub use ffi::CampusEngine;
pub use ffi::{
    CampusError, CampusMapEngine, calculate_max_absences, compute_transcript_cre_report,
    curriculum_consecutive_window_info, curriculum_course_status, curriculum_evaluate_all_statuses,
    curriculum_evaluate_all_statuses_with_options, curriculum_parse_semester_term,
    curriculum_resolve_matrix_version, curriculum_sanitize_completed,
    curriculum_sanitize_completed_with_options, curriculum_search_matrices,
    curriculum_summarize_progress, curriculum_summarize_progress_with_options,
    curriculum_toggle_course, curriculum_toggle_course_with_options,
    curriculum_ufop_default_weekly_hours_limit, decode_ufop_grade_qr, derive_course_code_fallback,
    encode_ufop_grade_qr, extract_department_acronym, format_academic_assessment_title,
    normalize_ufop_portuguese_text, parse_academic_calendar_text, parse_academic_transcript_text,
    parse_enrollment_certificate_text, parse_syllabus_auto_detect_text, parse_syllabus_text,
    parse_ufop_grade_preview, sanitize_grade_filename_token, strip_diacritics_lower,
    suggested_grade_filename, validate_overlay,
};
#[cfg(feature = "legacy-sqlite")]
pub use models::{
    AbsenceHistoryEntry, AcademicCalendarEvent, AcademicProfileSummary, AgendaDayOverview,
    AgendaTimelineItem, AssessmentItem, AssessmentWithCourse, AttendanceStatus,
    CampusSearchResults, ClassCheckInDetail, CourseScheduleSlotItem, DayPillItem,
    DepartmentColorOption, DisciplineDetail, DisciplineSummaryCard, TimelineItemKind,
    TimetableCell, TimetableDayCell, TimetableRow, UfopCampusInfo, UfopCurriculumTemplate,
    WeeklyTimetable,
};
pub use models::{
    CameraFocus, CampusMapSummary, CurriculumConsecutiveWindowInfo, CurriculumCourseException,
    CurriculumCourseNode, CurriculumCourseRoleOverride, CurriculumCourseState,
    CurriculumCourseStateV2, CurriculumCourseStatus, CurriculumEvaluationOptions,
    CurriculumGridSummary, CurriculumMatrixSpec, CurriculumMatrixVersionMatch,
    CurriculumPeriodProgress, CurriculumSemesterTerm, CurriculumToggleAction,
    CurriculumToggleResult, FeatureInfo, FloorLabel, GradeBundlePreview, GradeCourseRecord,
    GradeSlotRecord, IndoorStatus, MapHit, MapLayer, OccupancyStatus, OverlayValidationReport,
    ParsedCalendarEvent, ParsedEnrollmentCertificate, ParsedEnrollmentCourse,
    ParsedEnrollmentGridToken, ParsedEnrollmentMergedSlot, ParsedSyllabusAssessment,
    ParsedSyllabusReport, ParsedTranscriptDocument, ParsedTranscriptEntry, PoiType, Rect2D,
    RenderBatch, RenderFeature, RenderGeomKind, RenderOccupancyKind, Resolution, RoomOccupancyItem,
    SearchResult, SlotInfo, SyllabusCourseCandidate, TranscriptCreReport,
    TranscriptSemesterSummary, TranscriptSimulationCourse,
};

uniffi::setup_scaffolding!();

#[cfg(test)]
mod default_tests {
    use super::*;

    #[test]
    fn test_ufop_absence_limits() {
        assert_eq!(calculate_max_absences(30), 9);
        assert_eq!(calculate_max_absences(60), 18);
        assert_eq!(calculate_max_absences(90), 27);
    }
}
