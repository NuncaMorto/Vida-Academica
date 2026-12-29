//! Motor da Grade Dinâmica Interativa UFOP (pré-requisitos, cascata de bloqueio/remoção,
//! carga horária mínima, vigência curricular, progresso por período/geral e busca ranqueada).
//!
//! Mantém paridade comportamental exata com `DynamicCurriculumGrid.kt` (Android) e
//! `DynamicCurriculumGridEngine.swift` / `DynamicCurriculumGridModels.swift` (iOS).

use std::collections::{BTreeMap, HashMap, HashSet};
use std::sync::OnceLock;

use regex_lite::Regex;

use crate::domain::text_normalizer::strip_diacritics_lower;

#[derive(uniffi::Record, Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord)]
pub struct CurriculumSemesterTerm {
    pub year: u32,
    pub semester: u32,
}

impl CurriculumSemesterTerm {
    pub fn format_label(&self) -> String {
        format!("{}/{}", self.year, self.semester)
    }
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumCourseNode {
    pub code: String,
    pub name: String,
    pub workload_hours: u32,
    pub period: u32,
    pub prerequisites: Vec<String>,
    pub min_hours_required: u32,
    pub is_elective: bool,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumMatrixSpec {
    pub id: String,
    pub course_name: String,
    pub curriculum_label: String,
    pub total_periods: u32,
    pub required_activities_hours: u32,
    pub total_course_hours: u32,
    pub courses: Vec<CurriculumCourseNode>,
    pub course_code: String,
    pub course_aliases: Vec<String>,
    pub effective_from: CurriculumSemesterTerm,
    pub effective_until: Option<CurriculumSemesterTerm>,
    pub legacy_ids: Vec<String>,
    pub campus: String,
}

impl CurriculumMatrixSpec {
    pub fn total_grid_hours(&self) -> u32 {
        self.courses.iter().map(|c| c.workload_hours).sum()
    }

    pub fn course_by_code(&self, code: &str) -> Option<&CurriculumCourseNode> {
        let norm = code.trim().to_uppercase();
        self.courses
            .iter()
            .find(|c| c.code.trim().to_uppercase() == norm)
    }
}

#[derive(uniffi::Enum, Debug, Clone, Copy, PartialEq, Eq)]
pub enum CurriculumCourseStatus {
    Completed,
    Available,
    Locked,
}

#[derive(uniffi::Enum, Debug, Clone, Copy, PartialEq, Eq)]
pub enum CurriculumToggleAction {
    MarkedCompleted,
    UnmarkedWithCascade,
    BlockedByPrerequisites,
    NoChange,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumToggleResult {
    pub updated_completed_codes: Vec<String>,
    pub action: CurriculumToggleAction,
    pub affected_code: String,
    pub cascade_removed_codes: Vec<String>,
    pub missing_prerequisites: Vec<String>,
    pub missing_hours: u32,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumPeriodProgress {
    pub period: u32,
    pub completed_hours: u32,
    pub total_hours: u32,
    pub completed_count: u32,
    pub total_count: u32,
    pub completion_percent: u32,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumGridSummary {
    pub completed_hours: u32,
    pub total_grid_hours: u32,
    pub completion_percent: u32,
    pub completed_count: u32,
    pub total_count: u32,
    pub periods: Vec<CurriculumPeriodProgress>,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumCourseState {
    pub code: String,
    pub status: CurriculumCourseStatus,
    pub missing_prerequisites: Vec<String>,
    pub missing_hours: u32,
}

#[derive(uniffi::Enum, Debug, Clone, Copy, PartialEq, Eq)]
pub enum CurriculumCourseRoleOverride {
    MatrixDefault,
    Mandatory,
    Elective,
    Facultative,
    Waived,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumCourseException {
    pub code: String,
    pub prerequisite_waived: bool,
    pub consecutive_period_waived: bool,
    pub role_override: CurriculumCourseRoleOverride,
    pub counts_as_prereq_when_waived: bool,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumEvaluationOptions {
    pub exceptions: Vec<CurriculumCourseException>,
    /// Largura da janela de períodos consecutivos (ex.: 4 -> [menor, menor + 3]). 0 desativa o alerta.
    pub consecutive_period_window: u32,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumCourseStateV2 {
    pub code: String,
    pub status: CurriculumCourseStatus,
    pub missing_prerequisites: Vec<String>,
    pub missing_hours: u32,
    pub unlocked_by_waiver: bool,
    pub exceeds_consecutive_periods: bool,
    pub consecutive_period_waived: bool,
    pub effective_role: CurriculumCourseRoleOverride,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumConsecutiveWindowInfo {
    pub earliest_pending_mandatory_period: Option<u32>,
    pub max_regular_period: Option<u32>,
    pub window_size: u32,
}

#[derive(uniffi::Record, Debug, Clone, PartialEq, Eq)]
pub struct CurriculumMatrixVersionMatch {
    pub matrix_id: String,
    pub student_entry_term: Option<CurriculumSemesterTerm>,
    pub is_course_matched: bool,
    pub is_exact_version_match: bool,
    pub note: Option<String>,
}

fn normalized_code_set(codes: &[String]) -> HashSet<String> {
    codes
        .iter()
        .map(|c| c.trim().to_uppercase())
        .filter(|c| !c.is_empty())
        .collect()
}

fn completed_hours_for_set(
    matrix: &CurriculumMatrixSpec,
    completed_upper: &HashSet<String>,
) -> u32 {
    matrix
        .courses
        .iter()
        .filter(|c| completed_upper.contains(&c.code.trim().to_uppercase()))
        .map(|c| c.workload_hours)
        .sum()
}

fn missing_prereqs_for_set(
    course: &CurriculumCourseNode,
    completed_upper: &HashSet<String>,
) -> Vec<String> {
    course
        .prerequisites
        .iter()
        .filter(|p| !completed_upper.contains(&p.trim().to_uppercase()))
        .cloned()
        .collect()
}

fn sanitize_completed_set(
    matrix: &CurriculumMatrixSpec,
    completed_codes: &[String],
) -> HashSet<String> {
    let norm_input = normalized_code_set(completed_codes);
    let mut valid_upper: HashSet<String> = matrix
        .courses
        .iter()
        .map(|c| c.code.trim().to_uppercase())
        .filter(|code| norm_input.contains(code))
        .collect();

    let mut did_prune = true;
    while did_prune {
        did_prune = false;
        let current_hours = completed_hours_for_set(matrix, &valid_upper);
        for course in &matrix.courses {
            let code_upper = course.code.trim().to_uppercase();
            if !valid_upper.contains(&code_upper) {
                continue;
            }
            let has_missing_prereq = course
                .prerequisites
                .iter()
                .any(|p| !valid_upper.contains(&p.trim().to_uppercase()));
            let hours_excluding_self = current_hours.saturating_sub(course.workload_hours);
            let lacks_hours = course.min_hours_required > hours_excluding_self;
            if has_missing_prereq || lacks_hours {
                valid_upper.remove(&code_upper);
                did_prune = true;
            }
        }
    }
    valid_upper
}

fn ordered_codes_from_set(
    matrix: &CurriculumMatrixSpec,
    valid_upper: &HashSet<String>,
) -> Vec<String> {
    matrix
        .courses
        .iter()
        .filter(|c| valid_upper.contains(&c.code.trim().to_uppercase()))
        .map(|c| c.code.clone())
        .collect()
}

/// Remove disciplinas concluídas cujos pré-requisitos ou carga horária mínima não são satisfeitos
/// (ponto fixo determinístico), preservando a ordem canônica da matriz.
pub fn curriculum_sanitize_completed(
    matrix: &CurriculumMatrixSpec,
    completed_codes: &[String],
) -> Vec<String> {
    let valid = sanitize_completed_set(matrix, completed_codes);
    ordered_codes_from_set(matrix, &valid)
}

/// Retorna o status (`Completed`, `Available`, `Locked`) de uma disciplina específica na matriz.
pub fn curriculum_course_status(
    matrix: &CurriculumMatrixSpec,
    course_code: &str,
    completed_codes: &[String],
) -> CurriculumCourseStatus {
    let Some(course) = matrix.course_by_code(course_code) else {
        return CurriculumCourseStatus::Locked;
    };
    let sanitized = sanitize_completed_set(matrix, completed_codes);
    let code_upper = course.code.trim().to_uppercase();
    if sanitized.contains(&code_upper) {
        return CurriculumCourseStatus::Completed;
    }
    let missing_prereqs = missing_prereqs_for_set(course, &sanitized);
    let current_hours = completed_hours_for_set(matrix, &sanitized);
    if missing_prereqs.is_empty() && current_hours >= course.min_hours_required {
        CurriculumCourseStatus::Available
    } else {
        CurriculumCourseStatus::Locked
    }
}

/// Avalia todas as disciplinas da matriz em lote (evita recomputar `sanitize_completed` por card na UI).
pub fn curriculum_evaluate_all_statuses(
    matrix: &CurriculumMatrixSpec,
    completed_codes: &[String],
) -> Vec<CurriculumCourseState> {
    let sanitized = sanitize_completed_set(matrix, completed_codes);
    let current_hours = completed_hours_for_set(matrix, &sanitized);

    matrix
        .courses
        .iter()
        .map(|course| {
            let code_upper = course.code.trim().to_uppercase();
            if sanitized.contains(&code_upper) {
                return CurriculumCourseState {
                    code: course.code.clone(),
                    status: CurriculumCourseStatus::Completed,
                    missing_prerequisites: Vec::new(),
                    missing_hours: 0,
                };
            }
            let missing_prerequisites = missing_prereqs_for_set(course, &sanitized);
            let missing_hours = course.min_hours_required.saturating_sub(current_hours);
            let status = if missing_prerequisites.is_empty() && missing_hours == 0 {
                CurriculumCourseStatus::Available
            } else {
                CurriculumCourseStatus::Locked
            };
            CurriculumCourseState {
                code: course.code.clone(),
                status,
                missing_prerequisites,
                missing_hours,
            }
        })
        .collect()
}

/// Alterna a conclusão de uma disciplina:
/// - Se já concluída: desmarca e remove em cascata todas as dependentes (pré-requisito ou CH mínima).
/// - Se bloqueada: retorna `BlockedByPrerequisites` com `missing_prerequisites` e `missing_hours`.
/// - Se disponível: marca como concluída.
pub fn curriculum_toggle_course(
    matrix: &CurriculumMatrixSpec,
    course_code: &str,
    completed_codes: &[String],
) -> CurriculumToggleResult {
    let clean_code = course_code.trim().to_uppercase();
    let sanitized = sanitize_completed_set(matrix, completed_codes);

    let Some(course) = matrix.course_by_code(&clean_code) else {
        return CurriculumToggleResult {
            updated_completed_codes: ordered_codes_from_set(matrix, &sanitized),
            action: CurriculumToggleAction::NoChange,
            affected_code: clean_code,
            cascade_removed_codes: Vec::new(),
            missing_prerequisites: Vec::new(),
            missing_hours: 0,
        };
    };

    let course_upper = course.code.trim().to_uppercase();
    if sanitized.contains(&course_upper) {
        let mut remaining = sanitized;
        remaining.remove(&course_upper);

        let mut cascade_upper: HashSet<String> = HashSet::new();
        let mut did_remove = true;
        while did_remove {
            did_remove = false;
            let current_hours = completed_hours_for_set(matrix, &remaining);
            for candidate in &matrix.courses {
                let cand_upper = candidate.code.trim().to_uppercase();
                if !remaining.contains(&cand_upper) {
                    continue;
                }
                let missing_prereq = candidate
                    .prerequisites
                    .iter()
                    .any(|p| !remaining.contains(&p.trim().to_uppercase()));
                let hours_excluding_self = current_hours.saturating_sub(candidate.workload_hours);
                let lacks_hours = candidate.min_hours_required > hours_excluding_self;
                if missing_prereq || lacks_hours {
                    remaining.remove(&cand_upper);
                    cascade_upper.insert(cand_upper);
                    did_remove = true;
                }
            }
        }

        let mut ordered_cascade: Vec<String> = matrix
            .courses
            .iter()
            .filter(|c| cascade_upper.contains(&c.code.trim().to_uppercase()))
            .map(|c| c.code.clone())
            .collect();
        ordered_cascade.sort();

        return CurriculumToggleResult {
            updated_completed_codes: ordered_codes_from_set(matrix, &remaining),
            action: CurriculumToggleAction::UnmarkedWithCascade,
            affected_code: course.code.clone(),
            cascade_removed_codes: ordered_cascade,
            missing_prerequisites: Vec::new(),
            missing_hours: 0,
        };
    }

    let missing_prerequisites = missing_prereqs_for_set(course, &sanitized);
    let current_hours = completed_hours_for_set(matrix, &sanitized);
    let missing_hours = course.min_hours_required.saturating_sub(current_hours);

    if !missing_prerequisites.is_empty() || missing_hours > 0 {
        return CurriculumToggleResult {
            updated_completed_codes: ordered_codes_from_set(matrix, &sanitized),
            action: CurriculumToggleAction::BlockedByPrerequisites,
            affected_code: course.code.clone(),
            cascade_removed_codes: Vec::new(),
            missing_prerequisites,
            missing_hours,
        };
    }

    let mut updated = sanitized;
    updated.insert(course_upper);
    CurriculumToggleResult {
        updated_completed_codes: ordered_codes_from_set(matrix, &updated),
        action: CurriculumToggleAction::MarkedCompleted,
        affected_code: course.code.clone(),
        cascade_removed_codes: Vec::new(),
        missing_prerequisites: Vec::new(),
        missing_hours: 0,
    }
}

fn compute_percent(completed: u32, total: u32) -> u32 {
    if total == 0 {
        return 0;
    }
    let raw = ((completed as f64) * 100.0 / (total as f64)).round();
    (raw as i64).clamp(0, 100) as u32
}

/// Calcula resumo geral e por período de horas e disciplinas concluídas na matriz.
pub fn curriculum_summarize_progress(
    matrix: &CurriculumMatrixSpec,
    completed_codes: &[String],
    already_sanitized: bool,
) -> CurriculumGridSummary {
    let valid_upper = if already_sanitized {
        let norm = normalized_code_set(completed_codes);
        matrix
            .courses
            .iter()
            .map(|c| c.code.trim().to_uppercase())
            .filter(|code| norm.contains(code))
            .collect()
    } else {
        sanitize_completed_set(matrix, completed_codes)
    };

    let completed_hours = completed_hours_for_set(matrix, &valid_upper);
    let total_grid_hours = matrix.total_grid_hours();
    let completion_percent = compute_percent(completed_hours, total_grid_hours);

    let mut by_period: BTreeMap<u32, (u32, u32, u32, u32)> = BTreeMap::new();
    for course in &matrix.courses {
        let entry = by_period.entry(course.period).or_insert((0, 0, 0, 0));
        entry.1 += course.workload_hours;
        entry.3 += 1;
        if valid_upper.contains(&course.code.trim().to_uppercase()) {
            entry.0 += course.workload_hours;
            entry.2 += 1;
        }
    }

    let periods = by_period
        .into_iter()
        .map(
            |(period, (c_hrs, t_hrs, c_cnt, t_cnt))| CurriculumPeriodProgress {
                period,
                completed_hours: c_hrs,
                total_hours: t_hrs,
                completed_count: c_cnt,
                total_count: t_cnt,
                completion_percent: compute_percent(c_hrs, t_hrs),
            },
        )
        .collect();

    CurriculumGridSummary {
        completed_hours,
        total_grid_hours,
        completion_percent,
        completed_count: valid_upper.len() as u32,
        total_count: matrix.courses.len() as u32,
        periods,
    }
}

fn exception_map_from_options(
    options: &CurriculumEvaluationOptions,
) -> HashMap<String, &CurriculumCourseException> {
    let mut map = HashMap::with_capacity(options.exceptions.len());
    for ex in &options.exceptions {
        let key = ex.code.trim().to_uppercase();
        if !key.is_empty() {
            map.insert(key, ex);
        }
    }
    map
}

fn effective_role_for(
    course: &CurriculumCourseNode,
    exceptions: &HashMap<String, &CurriculumCourseException>,
) -> CurriculumCourseRoleOverride {
    let key = course.code.trim().to_uppercase();
    match exceptions.get(&key).map(|e| e.role_override) {
        Some(CurriculumCourseRoleOverride::MatrixDefault) | None => {
            if course.is_elective {
                CurriculumCourseRoleOverride::Elective
            } else {
                CurriculumCourseRoleOverride::Mandatory
            }
        }
        Some(explicit) => explicit,
    }
}

fn is_prereq_waived(
    code_upper: &str,
    exceptions: &HashMap<String, &CurriculumCourseException>,
) -> bool {
    exceptions
        .get(code_upper)
        .map(|e| e.prerequisite_waived)
        .unwrap_or(false)
}

fn is_consecutive_period_waived(
    code_upper: &str,
    exceptions: &HashMap<String, &CurriculumCourseException>,
) -> bool {
    exceptions
        .get(code_upper)
        .map(|e| e.consecutive_period_waived)
        .unwrap_or(false)
}

fn is_counted_in_grid_totals(role: CurriculumCourseRoleOverride) -> bool {
    !matches!(
        role,
        CurriculumCourseRoleOverride::Facultative | CurriculumCourseRoleOverride::Waived
    )
}

fn satisfied_prereq_codes(
    matrix: &CurriculumMatrixSpec,
    completed_upper: &HashSet<String>,
    exceptions: &HashMap<String, &CurriculumCourseException>,
) -> HashSet<String> {
    let mut satisfied = completed_upper.clone();
    for course in &matrix.courses {
        let code_upper = course.code.trim().to_uppercase();
        if let Some(ex) = exceptions.get(&code_upper)
            && ex.role_override == CurriculumCourseRoleOverride::Waived
            && ex.counts_as_prereq_when_waived
        {
            satisfied.insert(code_upper);
        }
    }
    satisfied
}

fn sanitize_completed_set_with_options(
    matrix: &CurriculumMatrixSpec,
    completed_codes: &[String],
    options: &CurriculumEvaluationOptions,
) -> HashSet<String> {
    let exceptions = exception_map_from_options(options);
    let norm_input = normalized_code_set(completed_codes);
    let mut valid_upper: HashSet<String> = matrix
        .courses
        .iter()
        .map(|c| c.code.trim().to_uppercase())
        .filter(|code| norm_input.contains(code))
        .collect();

    let mut did_prune = true;
    while did_prune {
        did_prune = false;
        let current_hours = completed_hours_for_set(matrix, &valid_upper);
        let satisfied = satisfied_prereq_codes(matrix, &valid_upper, &exceptions);
        for course in &matrix.courses {
            let code_upper = course.code.trim().to_uppercase();
            if !valid_upper.contains(&code_upper) {
                continue;
            }
            if is_prereq_waived(&code_upper, &exceptions) {
                continue;
            }
            let has_missing_prereq = course
                .prerequisites
                .iter()
                .any(|p| !satisfied.contains(&p.trim().to_uppercase()));
            let hours_excluding_self = current_hours.saturating_sub(course.workload_hours);
            let lacks_hours = course.min_hours_required > hours_excluding_self;
            if has_missing_prereq || lacks_hours {
                valid_upper.remove(&code_upper);
                did_prune = true;
            }
        }
    }
    valid_upper
}

fn earliest_pending_mandatory_period_for(
    matrix: &CurriculumMatrixSpec,
    completed_upper: &HashSet<String>,
    exceptions: &HashMap<String, &CurriculumCourseException>,
) -> Option<u32> {
    matrix
        .courses
        .iter()
        .filter(|c| c.period > 0)
        .filter(|c| {
            let code_upper = c.code.trim().to_uppercase();
            !completed_upper.contains(&code_upper)
                && effective_role_for(c, exceptions) == CurriculumCourseRoleOverride::Mandatory
        })
        .map(|c| c.period)
        .min()
}

/// Remove disciplinas concluídas inválidas respeitando quebras de pré-requisito/CH ativa.
pub fn curriculum_sanitize_completed_with_options(
    matrix: &CurriculumMatrixSpec,
    completed_codes: &[String],
    options: &CurriculumEvaluationOptions,
) -> Vec<String> {
    let valid = sanitize_completed_set_with_options(matrix, completed_codes, options);
    ordered_codes_from_set(matrix, &valid)
}

/// Calcula a janela regular de períodos consecutivos com base no menor período com obrigatória pendente.
pub fn curriculum_consecutive_window_info(
    matrix: &CurriculumMatrixSpec,
    completed_codes: &[String],
    options: &CurriculumEvaluationOptions,
) -> CurriculumConsecutiveWindowInfo {
    let exceptions = exception_map_from_options(options);
    let sanitized = sanitize_completed_set_with_options(matrix, completed_codes, options);
    let earliest = earliest_pending_mandatory_period_for(matrix, &sanitized, &exceptions);
    let max_regular = if options.consecutive_period_window == 0 {
        None
    } else {
        earliest.map(|e| e.saturating_add(options.consecutive_period_window.saturating_sub(1)))
    };
    CurriculumConsecutiveWindowInfo {
        earliest_pending_mandatory_period: earliest,
        max_regular_period: max_regular,
        window_size: options.consecutive_period_window,
    }
}

/// Avalia todas as disciplinas considerando quebras de pré-requisito/CH, períodos consecutivos e caráter adaptado.
pub fn curriculum_evaluate_all_statuses_with_options(
    matrix: &CurriculumMatrixSpec,
    completed_codes: &[String],
    options: &CurriculumEvaluationOptions,
) -> Vec<CurriculumCourseStateV2> {
    let exceptions = exception_map_from_options(options);
    let sanitized = sanitize_completed_set_with_options(matrix, completed_codes, options);
    let current_hours = completed_hours_for_set(matrix, &sanitized);
    let satisfied = satisfied_prereq_codes(matrix, &sanitized, &exceptions);
    let earliest = earliest_pending_mandatory_period_for(matrix, &sanitized, &exceptions);

    matrix
        .courses
        .iter()
        .map(|course| {
            let code_upper = course.code.trim().to_uppercase();
            let role = effective_role_for(course, &exceptions);
            let prereq_waived = is_prereq_waived(&code_upper, &exceptions);
            let pc_waived = is_consecutive_period_waived(&code_upper, &exceptions);
            let is_completed = sanitized.contains(&code_upper);
            let missing_prerequisites = missing_prereqs_for_set(course, &satisfied);
            let hours_for_check = if is_completed {
                current_hours.saturating_sub(course.workload_hours)
            } else {
                current_hours
            };
            let missing_hours = course.min_hours_required.saturating_sub(hours_for_check);
            let has_unmet_requirements = !missing_prerequisites.is_empty() || missing_hours > 0;
            let exceeds_pc = options.consecutive_period_window > 0
                && course.period > 0
                && !is_completed
                && role != CurriculumCourseRoleOverride::Waived
                && !pc_waived
                && earliest
                    .map(|e| course.period >= e.saturating_add(options.consecutive_period_window))
                    .unwrap_or(false);

            if is_completed {
                return CurriculumCourseStateV2 {
                    code: course.code.clone(),
                    status: CurriculumCourseStatus::Completed,
                    missing_prerequisites,
                    missing_hours,
                    unlocked_by_waiver: prereq_waived && has_unmet_requirements,
                    exceeds_consecutive_periods: false,
                    consecutive_period_waived: pc_waived,
                    effective_role: role,
                };
            }

            if role == CurriculumCourseRoleOverride::Waived {
                return CurriculumCourseStateV2 {
                    code: course.code.clone(),
                    status: CurriculumCourseStatus::Available,
                    missing_prerequisites,
                    missing_hours,
                    unlocked_by_waiver: false,
                    exceeds_consecutive_periods: false,
                    consecutive_period_waived: pc_waived,
                    effective_role: role,
                };
            }

            let status = if !has_unmet_requirements || prereq_waived {
                CurriculumCourseStatus::Available
            } else {
                CurriculumCourseStatus::Locked
            };
            CurriculumCourseStateV2 {
                code: course.code.clone(),
                status,
                missing_prerequisites,
                missing_hours,
                unlocked_by_waiver: prereq_waived && has_unmet_requirements,
                exceeds_consecutive_periods: exceeds_pc,
                consecutive_period_waived: pc_waived,
                effective_role: role,
            }
        })
        .collect()
}

/// Alterna a conclusão de uma disciplina respeitando quebras de pré-requisito/CH e proteção contra cascata.
pub fn curriculum_toggle_course_with_options(
    matrix: &CurriculumMatrixSpec,
    course_code: &str,
    completed_codes: &[String],
    options: &CurriculumEvaluationOptions,
) -> CurriculumToggleResult {
    let clean_code = course_code.trim().to_uppercase();
    let exceptions = exception_map_from_options(options);
    let sanitized = sanitize_completed_set_with_options(matrix, completed_codes, options);

    let Some(course) = matrix.course_by_code(&clean_code) else {
        return CurriculumToggleResult {
            updated_completed_codes: ordered_codes_from_set(matrix, &sanitized),
            action: CurriculumToggleAction::NoChange,
            affected_code: clean_code,
            cascade_removed_codes: Vec::new(),
            missing_prerequisites: Vec::new(),
            missing_hours: 0,
        };
    };

    let course_upper = course.code.trim().to_uppercase();
    if sanitized.contains(&course_upper) {
        let mut remaining = sanitized;
        remaining.remove(&course_upper);

        let mut cascade_upper: HashSet<String> = HashSet::new();
        let mut did_remove = true;
        while did_remove {
            did_remove = false;
            let current_hours = completed_hours_for_set(matrix, &remaining);
            let satisfied = satisfied_prereq_codes(matrix, &remaining, &exceptions);
            for candidate in &matrix.courses {
                let cand_upper = candidate.code.trim().to_uppercase();
                if !remaining.contains(&cand_upper) || is_prereq_waived(&cand_upper, &exceptions) {
                    continue;
                }
                let missing_prereq = candidate
                    .prerequisites
                    .iter()
                    .any(|p| !satisfied.contains(&p.trim().to_uppercase()));
                let hours_excluding_self = current_hours.saturating_sub(candidate.workload_hours);
                let lacks_hours = candidate.min_hours_required > hours_excluding_self;
                if missing_prereq || lacks_hours {
                    remaining.remove(&cand_upper);
                    cascade_upper.insert(cand_upper);
                    did_remove = true;
                }
            }
        }

        let mut ordered_cascade: Vec<String> = matrix
            .courses
            .iter()
            .filter(|c| cascade_upper.contains(&c.code.trim().to_uppercase()))
            .map(|c| c.code.clone())
            .collect();
        ordered_cascade.sort();

        return CurriculumToggleResult {
            updated_completed_codes: ordered_codes_from_set(matrix, &remaining),
            action: CurriculumToggleAction::UnmarkedWithCascade,
            affected_code: course.code.clone(),
            cascade_removed_codes: ordered_cascade,
            missing_prerequisites: Vec::new(),
            missing_hours: 0,
        };
    }

    let satisfied = satisfied_prereq_codes(matrix, &sanitized, &exceptions);
    let missing_prerequisites = missing_prereqs_for_set(course, &satisfied);
    let current_hours = completed_hours_for_set(matrix, &sanitized);
    let missing_hours = course.min_hours_required.saturating_sub(current_hours);
    let waived = is_prereq_waived(&course_upper, &exceptions);

    if (!missing_prerequisites.is_empty() || missing_hours > 0) && !waived {
        return CurriculumToggleResult {
            updated_completed_codes: ordered_codes_from_set(matrix, &sanitized),
            action: CurriculumToggleAction::BlockedByPrerequisites,
            affected_code: course.code.clone(),
            cascade_removed_codes: Vec::new(),
            missing_prerequisites,
            missing_hours,
        };
    }

    let mut updated = sanitized;
    updated.insert(course_upper);
    CurriculumToggleResult {
        updated_completed_codes: ordered_codes_from_set(matrix, &updated),
        action: CurriculumToggleAction::MarkedCompleted,
        affected_code: course.code.clone(),
        cascade_removed_codes: Vec::new(),
        missing_prerequisites: Vec::new(),
        missing_hours: 0,
    }
}

/// Resumo de progresso considerando disciplinas reclassificadas (Facultativas/Dispensadas saem do denominador).
pub fn curriculum_summarize_progress_with_options(
    matrix: &CurriculumMatrixSpec,
    completed_codes: &[String],
    options: &CurriculumEvaluationOptions,
    already_sanitized: bool,
) -> CurriculumGridSummary {
    let exceptions = exception_map_from_options(options);
    let valid_upper = if already_sanitized {
        let norm = normalized_code_set(completed_codes);
        matrix
            .courses
            .iter()
            .map(|c| c.code.trim().to_uppercase())
            .filter(|code| norm.contains(code))
            .collect()
    } else {
        sanitize_completed_set_with_options(matrix, completed_codes, options)
    };

    let mut completed_hours = 0u32;
    let mut total_grid_hours = 0u32;
    let mut completed_count = 0u32;
    let mut total_count = 0u32;
    let mut by_period: BTreeMap<u32, (u32, u32, u32, u32)> = BTreeMap::new();

    for course in &matrix.courses {
        let code_upper = course.code.trim().to_uppercase();
        let role = effective_role_for(course, &exceptions);
        let entry = by_period.entry(course.period).or_insert((0, 0, 0, 0));
        if !is_counted_in_grid_totals(role) {
            continue;
        }
        total_grid_hours += course.workload_hours;
        total_count += 1;
        entry.1 += course.workload_hours;
        entry.3 += 1;
        if valid_upper.contains(&code_upper) {
            completed_hours += course.workload_hours;
            completed_count += 1;
            entry.0 += course.workload_hours;
            entry.2 += 1;
        }
    }

    let periods = by_period
        .into_iter()
        .map(
            |(period, (c_hrs, t_hrs, c_cnt, t_cnt))| CurriculumPeriodProgress {
                period,
                completed_hours: c_hrs,
                total_hours: t_hrs,
                completed_count: c_cnt,
                total_count: t_cnt,
                completion_percent: compute_percent(c_hrs, t_hrs),
            },
        )
        .collect();

    CurriculumGridSummary {
        completed_hours,
        total_grid_hours,
        completion_percent: compute_percent(completed_hours, total_grid_hours),
        completed_count,
        total_count,
        periods,
    }
}

/// Retorna o limite regulamentar de horas-aula semanais na UFOP (CEPE) por curso:
/// 24h para Engenharia de Controle e Automação (AUT) e Engenharia de Produção OP (PRO),
/// 34h para Medicina (MED) e 32h padrão UFOP para os demais cursos.
pub fn curriculum_ufop_default_weekly_hours_limit(course_code: &str, course_name: &str) -> u32 {
    let code = course_code.trim().to_uppercase();
    let norm_name = normalize_lookup_text(course_name);
    if code == "MED" || norm_name == "medicina" {
        return 34;
    }
    if code == "AUT"
        || code == "PRO"
        || norm_name.contains("controle e automacao")
        || (norm_name.contains("engenharia de producao")
            && !norm_name.contains("monlevade")
            && !norm_name.contains("jm"))
    {
        return 24;
    }
    32
}

/// Extrai um termo semestral (`year/semester`, ex.: `2024/1` ou `24.1.4022` -> `(2024, 1)`).
pub fn curriculum_parse_semester_term(raw: &str) -> Option<CurriculumSemesterTerm> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return None;
    }
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE
        .get_or_init(|| Regex::new(r"(?:^|\D)(\d{4}|\d{2})\s*[./-]\s*([12])(?:\D|$)").expect("re"));
    let caps = re.captures(trimmed)?;
    let year_str = caps.get(1)?.as_str();
    let raw_year: u32 = year_str.parse().ok()?;
    let semester: u32 = caps.get(2)?.as_str().parse().ok()?;
    if semester != 1 && semester != 2 {
        return None;
    }
    let full_year = if year_str.len() == 4 {
        raw_year
    } else if raw_year >= 69 {
        1900 + raw_year
    } else {
        2000 + raw_year
    };
    if !(1969..=2099).contains(&full_year) {
        return None;
    }
    Some(CurriculumSemesterTerm {
        year: full_year,
        semester,
    })
}

fn normalize_lookup_text(raw: &str) -> String {
    let folded = strip_diacritics_lower(raw.trim()).replace("eng.", "engenharia");
    folded
        .split(|c: char| !c.is_ascii_alphanumeric())
        .filter(|s| !s.is_empty())
        .collect::<Vec<_>>()
        .join(" ")
}

fn extract_curriculum_number(label: &str) -> Option<u32> {
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE.get_or_init(|| Regex::new(r"(\d+)").expect("re"));
    re.captures(label)?.get(1)?.as_str().parse().ok()
}

fn cmp_matrix_version(
    lhs: &CurriculumMatrixSpec,
    rhs: &CurriculumMatrixSpec,
) -> std::cmp::Ordering {
    lhs.effective_from
        .cmp(&rhs.effective_from)
        .then_with(|| {
            extract_curriculum_number(&lhs.curriculum_label)
                .unwrap_or(0)
                .cmp(&extract_curriculum_number(&rhs.curriculum_label).unwrap_or(0))
        })
        .then_with(|| lhs.curriculum_label.cmp(&rhs.curriculum_label))
}

/// Busca e ordena IDs de matrizes curriculares por relevância (código exato, prefixo, nome, campus, tokens).
pub fn curriculum_search_matrices(matrices: &[CurriculumMatrixSpec], query: &str) -> Vec<String> {
    let norm_query = normalize_lookup_text(query);
    if norm_query.is_empty() {
        return matrices.iter().map(|m| m.id.clone()).collect();
    }
    let tokens: Vec<&str> = norm_query.split_whitespace().collect();

    let mut scored: Vec<(i32, &CurriculumMatrixSpec)> = matrices
        .iter()
        .filter_map(|m| {
            let norm_code = normalize_lookup_text(&m.course_code);
            let norm_name = normalize_lookup_text(&m.course_name);
            let norm_campus = normalize_lookup_text(&m.campus);
            let norm_label = normalize_lookup_text(&m.curriculum_label);
            let norm_aliases = m
                .course_aliases
                .iter()
                .map(|a| normalize_lookup_text(a))
                .collect::<Vec<_>>()
                .join(" ");
            let haystack =
                format!("{norm_name} {norm_code} {norm_campus} {norm_label} {norm_aliases}");

            let score = if norm_code == norm_query {
                1000
            } else if norm_name.starts_with(&norm_query) {
                800
            } else if norm_code.starts_with(&norm_query) {
                750
            } else if norm_name.contains(&norm_query) {
                600
            } else if norm_campus.contains(&norm_query) {
                450
            } else if !tokens.is_empty() && tokens.iter().all(|t| haystack.contains(t)) {
                350
            } else {
                0
            };
            (score > 0).then_some((score, m))
        })
        .collect();

    scored.sort_by(|(sa, a), (sb, b)| {
        sb.cmp(sa)
            .then_with(|| {
                normalize_lookup_text(&a.course_name).cmp(&normalize_lookup_text(&b.course_name))
            })
            .then_with(|| a.effective_from.cmp(&b.effective_from))
            .then_with(|| {
                extract_curriculum_number(&a.curriculum_label)
                    .unwrap_or(u32::MAX)
                    .cmp(&extract_curriculum_number(&b.curriculum_label).unwrap_or(u32::MAX))
            })
            .then_with(|| a.curriculum_label.cmp(&b.curriculum_label))
    });

    scored.into_iter().map(|(_, m)| m.id.clone()).collect()
}

/// Resolve qual versão de matriz curricular se aplica ao estudante considerando nome do curso,
/// número de matrícula e primeiro semestre do histórico escolar.
pub fn curriculum_resolve_matrix_version(
    matrices: &[CurriculumMatrixSpec],
    course_name: &str,
    registration_number: &str,
    earliest_transcript_semester: Option<&str>,
) -> Option<CurriculumMatrixVersionMatch> {
    if matrices.is_empty() {
        return None;
    }

    let reg_term = curriculum_parse_semester_term(registration_number);
    let tx_term = earliest_transcript_semester.and_then(curriculum_parse_semester_term);
    let entry_term = match (reg_term, tx_term) {
        (Some(a), Some(b)) => Some(a.min(b)),
        (Some(a), None) => Some(a),
        (None, Some(b)) => Some(b),
        (None, None) => None,
    };

    let trimmed_course = course_name.trim();
    let norm_input = normalize_lookup_text(trimmed_course);
    let course_matrices: Vec<&CurriculumMatrixSpec> = if norm_input.is_empty() {
        Vec::new()
    } else {
        matrices
            .iter()
            .filter(|m| {
                let norm_course = normalize_lookup_text(&m.course_name);
                let norm_code = normalize_lookup_text(&m.course_code);
                if norm_input == norm_code || norm_input == norm_course {
                    return true;
                }
                m.course_aliases.iter().any(|alias| {
                    let na = normalize_lookup_text(alias);
                    !na.is_empty()
                        && (norm_input == na
                            || norm_input.contains(&na)
                            || (norm_input.len() >= 6 && na.contains(&norm_input)))
                })
            })
            .collect()
    };

    if course_matrices.is_empty() {
        return Some(CurriculumMatrixVersionMatch {
            matrix_id: matrices[0].id.clone(),
            student_entry_term: entry_term,
            is_course_matched: false,
            is_exact_version_match: false,
            note: if trimmed_course.is_empty() {
                None
            } else {
                Some(format!(
                    "Matriz de {trimmed_course} ainda não cadastrada na Grade Dinâmica"
                ))
            },
        });
    }

    if let Some(term) = entry_term {
        let exact_matches: Vec<&CurriculumMatrixSpec> = course_matrices
            .iter()
            .copied()
            .filter(|m| {
                m.effective_from <= term && m.effective_until.map(|u| term <= u).unwrap_or(true)
            })
            .collect();
        if let Some(best_exact) = exact_matches
            .into_iter()
            .max_by(|a, b| cmp_matrix_version(a, b))
        {
            return Some(CurriculumMatrixVersionMatch {
                matrix_id: best_exact.id.clone(),
                student_entry_term: Some(term),
                is_course_matched: true,
                is_exact_version_match: true,
                note: Some(format!(
                    "Ingresso {} · Selecionada automaticamente",
                    term.format_label()
                )),
            });
        }

        if let Some(oldest) = course_matrices
            .iter()
            .copied()
            .min_by(|a, b| cmp_matrix_version(a, b))
            && term < oldest.effective_from
        {
            return Some(CurriculumMatrixVersionMatch {
                matrix_id: oldest.id.clone(),
                student_entry_term: Some(term),
                is_course_matched: true,
                is_exact_version_match: false,
                note: Some(format!(
                    "Ingresso {} · Matriz antiga não cadastrada; exibindo {}",
                    term.format_label(),
                    oldest.curriculum_label
                )),
            });
        }
    }

    let latest = course_matrices
        .iter()
        .copied()
        .filter(|m| m.effective_until.is_none())
        .max_by(|a, b| cmp_matrix_version(a, b))
        .or_else(|| {
            course_matrices
                .iter()
                .copied()
                .max_by(|a, b| cmp_matrix_version(a, b))
        })
        .unwrap_or(&matrices[0]);

    Some(CurriculumMatrixVersionMatch {
        matrix_id: latest.id.clone(),
        student_entry_term: entry_term,
        is_course_matched: true,
        is_exact_version_match: entry_term.is_some(),
        note: entry_term.map(|t| {
            format!(
                "Ingresso {} · {}",
                t.format_label(),
                latest.curriculum_label
            )
        }),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_matrix() -> CurriculumMatrixSpec {
        CurriculumMatrixSpec {
            id: "bcc_2024_1".to_string(),
            course_name: "Ciência da Computação".to_string(),
            curriculum_label: "Matriz 2024/1".to_string(),
            total_periods: 8,
            required_activities_hours: 200,
            total_course_hours: 3200,
            courses: vec![
                CurriculumCourseNode {
                    code: "BCC201".to_string(),
                    name: "Introdução à Programação".to_string(),
                    workload_hours: 60,
                    period: 1,
                    prerequisites: vec![],
                    min_hours_required: 0,
                    is_elective: false,
                },
                CurriculumCourseNode {
                    code: "BCC202".to_string(),
                    name: "Estruturas de Dados I".to_string(),
                    workload_hours: 60,
                    period: 2,
                    prerequisites: vec!["BCC201".to_string()],
                    min_hours_required: 0,
                    is_elective: false,
                },
                CurriculumCourseNode {
                    code: "BCC203".to_string(),
                    name: "Estruturas de Dados II".to_string(),
                    workload_hours: 60,
                    period: 3,
                    prerequisites: vec!["BCC202".to_string()],
                    min_hours_required: 0,
                    is_elective: false,
                },
                CurriculumCourseNode {
                    code: "BCC390".to_string(),
                    name: "Estágio Supervisionado".to_string(),
                    workload_hours: 120,
                    period: 6,
                    prerequisites: vec![],
                    min_hours_required: 120,
                    is_elective: false,
                },
            ],
            course_code: "BCC".to_string(),
            course_aliases: vec!["Computação".to_string()],
            effective_from: CurriculumSemesterTerm {
                year: 2024,
                semester: 1,
            },
            effective_until: None,
            legacy_ids: vec!["bcc_legacy".to_string()],
            campus: "Ouro Preto".to_string(),
        }
    }

    #[test]
    fn status_and_toggle_follow_prereqs_min_hours_and_cascade() {
        let matrix = sample_matrix();

        assert_eq!(
            curriculum_course_status(&matrix, "BCC201", &[]),
            CurriculumCourseStatus::Available
        );
        assert_eq!(
            curriculum_course_status(&matrix, "BCC202", &[]),
            CurriculumCourseStatus::Locked
        );

        let blocked = curriculum_toggle_course(&matrix, "BCC202", &[]);
        assert_eq!(
            blocked.action,
            CurriculumToggleAction::BlockedByPrerequisites
        );
        assert_eq!(blocked.missing_prerequisites, vec!["BCC201"]);
        assert!(blocked.updated_completed_codes.is_empty());

        let marked = curriculum_toggle_course(&matrix, "BCC201", &[]);
        assert_eq!(marked.action, CurriculumToggleAction::MarkedCompleted);
        assert_eq!(marked.updated_completed_codes, vec!["BCC201"]);
        assert_eq!(
            curriculum_course_status(&matrix, "BCC202", &marked.updated_completed_codes),
            CurriculumCourseStatus::Available
        );

        let blocked_hours = curriculum_toggle_course(&matrix, "BCC390", &["BCC201".to_string()]);
        assert_eq!(
            blocked_hours.action,
            CurriculumToggleAction::BlockedByPrerequisites
        );
        assert_eq!(blocked_hours.missing_hours, 60);

        let allowed_hours = curriculum_toggle_course(
            &matrix,
            "BCC390",
            &["BCC201".to_string(), "BCC202".to_string()],
        );
        assert_eq!(
            allowed_hours.action,
            CurriculumToggleAction::MarkedCompleted
        );

        let cascade = curriculum_toggle_course(
            &matrix,
            "BCC201",
            &[
                "BCC201".to_string(),
                "BCC202".to_string(),
                "BCC203".to_string(),
                "BCC390".to_string(),
            ],
        );
        assert_eq!(cascade.action, CurriculumToggleAction::UnmarkedWithCascade);
        assert!(cascade.updated_completed_codes.is_empty());
        assert_eq!(
            cascade.cascade_removed_codes,
            vec!["BCC202", "BCC203", "BCC390"]
        );
    }

    #[test]
    fn summarize_and_batch_evaluate_compute_overall_and_period_progress() {
        let matrix = sample_matrix();
        let completed = vec!["BCC201".to_string(), "BCC202".to_string()];
        let summary = curriculum_summarize_progress(&matrix, &completed, false);
        assert_eq!(summary.completed_hours, 120);
        assert_eq!(summary.total_grid_hours, 300);
        assert_eq!(summary.completion_percent, 40);
        assert_eq!(summary.completed_count, 2);
        assert_eq!(summary.total_count, 4);
        assert_eq!(summary.periods.len(), 4);
        assert_eq!(summary.periods[0].period, 1);
        assert_eq!(summary.periods[0].completion_percent, 100);
        assert_eq!(summary.periods[2].period, 3);
        assert_eq!(summary.periods[2].completion_percent, 0);

        let states = curriculum_evaluate_all_statuses(&matrix, &completed);
        assert_eq!(states.len(), 4);
        assert_eq!(states[0].status, CurriculumCourseStatus::Completed);
        assert_eq!(states[1].status, CurriculumCourseStatus::Completed);
        assert_eq!(states[2].status, CurriculumCourseStatus::Available);
        assert_eq!(states[3].status, CurriculumCourseStatus::Available);
    }

    #[test]
    fn parse_semester_term_and_resolve_matrix_version_work_for_old_and_new_entries() {
        assert_eq!(
            curriculum_parse_semester_term("24.1.4022"),
            Some(CurriculumSemesterTerm {
                year: 2024,
                semester: 1
            })
        );
        assert_eq!(
            curriculum_parse_semester_term("2019/2"),
            Some(CurriculumSemesterTerm {
                year: 2019,
                semester: 2
            })
        );

        let mut old = sample_matrix();
        old.id = "bcc_2018_1".to_string();
        old.curriculum_label = "Matriz 2018/1".to_string();
        old.effective_from = CurriculumSemesterTerm {
            year: 2018,
            semester: 1,
        };
        old.effective_until = Some(CurriculumSemesterTerm {
            year: 2023,
            semester: 2,
        });
        let current = sample_matrix();
        let all = vec![old, current];

        let m2024 =
            curriculum_resolve_matrix_version(&all, "Ciência da Computação", "24.1.4022", None)
                .expect("match");
        assert_eq!(m2024.matrix_id, "bcc_2024_1");
        assert!(m2024.is_exact_version_match);

        let m2021 =
            curriculum_resolve_matrix_version(&all, "BCC", "21.2.1234", None).expect("match");
        assert_eq!(m2021.matrix_id, "bcc_2018_1");
        assert!(m2021.is_exact_version_match);

        let m2015 = curriculum_resolve_matrix_version(&all, "Computação", "15.1.0001", None)
            .expect("match");
        assert_eq!(m2015.matrix_id, "bcc_2018_1");
        assert!(!m2015.is_exact_version_match);

        let search = curriculum_search_matrices(&all, "computacao");
        assert_eq!(search, vec!["bcc_2018_1", "bcc_2024_1"]);
    }

    #[test]
    fn prereq_and_min_hours_waiver_unlocks_and_survives_sanitize_and_cascade() {
        let matrix = sample_matrix();
        let options = CurriculumEvaluationOptions {
            exceptions: vec![
                CurriculumCourseException {
                    code: "BCC390".to_string(),
                    prerequisite_waived: true,
                    consecutive_period_waived: true,
                    role_override: CurriculumCourseRoleOverride::MatrixDefault,
                    counts_as_prereq_when_waived: false,
                },
                CurriculumCourseException {
                    code: "BCC203".to_string(),
                    prerequisite_waived: true,
                    consecutive_period_waived: false,
                    role_override: CurriculumCourseRoleOverride::MatrixDefault,
                    counts_as_prereq_when_waived: false,
                },
            ],
            consecutive_period_window: 4,
        };

        // BCC390 requires 120h, student has 0h, but waiver unlocks it and preserves missing_hours detail
        let states = curriculum_evaluate_all_statuses_with_options(&matrix, &[], &options);
        let bcc390 = states.iter().find(|s| s.code == "BCC390").expect("BCC390");
        assert_eq!(bcc390.status, CurriculumCourseStatus::Available);
        assert!(bcc390.unlocked_by_waiver);
        assert_eq!(bcc390.missing_hours, 120);
        assert!(!bcc390.exceeds_consecutive_periods);

        // Toggle BCC390 completed with 0h -> allowed
        let toggle = curriculum_toggle_course_with_options(&matrix, "BCC390", &[], &options);
        assert_eq!(toggle.action, CurriculumToggleAction::MarkedCompleted);
        assert_eq!(toggle.updated_completed_codes, vec!["BCC390"]);

        // Sanitize preserves BCC390 even without 120h
        let sanitized =
            curriculum_sanitize_completed_with_options(&matrix, &["BCC390".to_string()], &options);
        assert_eq!(sanitized, vec!["BCC390"]);

        // Unmarking BCC201 cascades BCC202, but protects waived BCC203 and BCC390!
        let cascade = curriculum_toggle_course_with_options(
            &matrix,
            "BCC201",
            &[
                "BCC201".to_string(),
                "BCC202".to_string(),
                "BCC203".to_string(),
                "BCC390".to_string(),
            ],
            &options,
        );
        assert_eq!(cascade.action, CurriculumToggleAction::UnmarkedWithCascade);
        assert_eq!(cascade.cascade_removed_codes, vec!["BCC202"]);
        assert_eq!(cascade.updated_completed_codes, vec!["BCC203", "BCC390"]);
    }

    #[test]
    fn role_override_and_consecutive_period_window_and_ufop_weekly_limits() {
        let matrix = sample_matrix();
        let options = CurriculumEvaluationOptions {
            exceptions: vec![CurriculumCourseException {
                code: "BCC201".to_string(),
                prerequisite_waived: false,
                consecutive_period_waived: false,
                role_override: CurriculumCourseRoleOverride::Waived,
                counts_as_prereq_when_waived: true,
            }],
            consecutive_period_window: 4,
        };

        // BCC201 waived + counts_as_prereq -> unlocks BCC202 and earliest pending mandatory becomes period 2
        let win = curriculum_consecutive_window_info(&matrix, &[], &options);
        assert_eq!(win.earliest_pending_mandatory_period, Some(2));
        assert_eq!(win.max_regular_period, Some(5));

        let states = curriculum_evaluate_all_statuses_with_options(&matrix, &[], &options);
        let bcc202 = states.iter().find(|s| s.code == "BCC202").expect("BCC202");
        assert_eq!(bcc202.status, CurriculumCourseStatus::Available);

        // Period 6 >= 2 + 4 -> exceeds consecutive periods!
        let bcc390 = states.iter().find(|s| s.code == "BCC390").expect("BCC390");
        assert!(bcc390.exceeds_consecutive_periods);

        // Waived BCC201 is excluded from total grid hours (300 - 60 = 240)
        let summary = curriculum_summarize_progress_with_options(&matrix, &[], &options, false);
        assert_eq!(summary.total_grid_hours, 240);
        assert_eq!(summary.total_count, 3);

        // UFOP default weekly hours limits
        assert_eq!(
            curriculum_ufop_default_weekly_hours_limit("QUI", "Química Industrial"),
            32
        );
        assert_eq!(
            curriculum_ufop_default_weekly_hours_limit("AUT", "Engenharia de Controle e Automação"),
            24
        );
        assert_eq!(
            curriculum_ufop_default_weekly_hours_limit(
                "PRO",
                "Engenharia de Produção (Ouro Preto)"
            ),
            24
        );
        assert_eq!(
            curriculum_ufop_default_weekly_hours_limit(
                "PJM",
                "Engenharia de Produção (João Monlevade)"
            ),
            32
        );
        assert_eq!(
            curriculum_ufop_default_weekly_hours_limit("MED", "Medicina"),
            34
        );
    }
}
