pub use crate::domain::curriculum_grid::{
    CurriculumConsecutiveWindowInfo, CurriculumCourseException, CurriculumCourseNode,
    CurriculumCourseRoleOverride, CurriculumCourseState, CurriculumCourseStateV2,
    CurriculumCourseStatus, CurriculumEvaluationOptions, CurriculumGridSummary,
    CurriculumMatrixSpec, CurriculumMatrixVersionMatch, CurriculumPeriodProgress,
    CurriculumSemesterTerm, CurriculumToggleAction, CurriculumToggleResult,
};
pub use crate::domain::grade_codec::{GradeBundlePreview, GradeCourseRecord, GradeSlotRecord};
pub use crate::domain::map::types::{
    CameraFocus, CampusMapSummary, FeatureInfo, FloorLabel, IndoorStatus, MapHit, MapLayer,
    OccupancyStatus, OverlayValidationReport, PoiType, Rect2D, RenderBatch, RenderFeature,
    RenderGeomKind, RenderOccupancyKind, Resolution, RoomOccupancyItem, SearchResult, SlotInfo,
};
pub use crate::domain::parsers::{
    ParsedCalendarEvent, ParsedEnrollmentCertificate, ParsedEnrollmentCourse,
    ParsedEnrollmentGridToken, ParsedEnrollmentMergedSlot, ParsedSyllabusAssessment,
    ParsedSyllabusReport, ParsedTranscriptDocument, ParsedTranscriptEntry, SyllabusCourseCandidate,
    TranscriptCreReport, TranscriptSemesterSummary, TranscriptSimulationCourse,
};

#[cfg(feature = "legacy-sqlite")]
pub use crate::legacy_models::*;
