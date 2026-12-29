package br.ufop.campus.core.curriculum

import br.ufop.campus.core.ffi.AcademicCreReport
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.InMemoryCampusRepository
import br.ufop.campus.core.ffi.TranscriptCourseEntry
import br.ufop.campus.core.uniffi.CurriculumConsecutiveWindowInfo
import br.ufop.campus.core.uniffi.CurriculumCourseException
import br.ufop.campus.core.uniffi.CurriculumCourseNode
import br.ufop.campus.core.uniffi.CurriculumCourseRoleOverride
import br.ufop.campus.core.uniffi.CurriculumCourseStateV2
import br.ufop.campus.core.uniffi.CurriculumCourseStatus
import br.ufop.campus.core.uniffi.CurriculumEvaluationOptions
import br.ufop.campus.core.uniffi.CurriculumGridSummary
import br.ufop.campus.core.uniffi.CurriculumMatrixSpec
import br.ufop.campus.core.uniffi.CurriculumSemesterTerm
import br.ufop.campus.core.uniffi.CurriculumToggleAction
import br.ufop.campus.core.uniffi.CurriculumToggleResult
import br.ufop.campus.core.uniffi.curriculumConsecutiveWindowInfo
import br.ufop.campus.core.uniffi.curriculumCourseStatus
import br.ufop.campus.core.uniffi.curriculumEvaluateAllStatuses
import br.ufop.campus.core.uniffi.curriculumEvaluateAllStatusesWithOptions
import br.ufop.campus.core.uniffi.curriculumParseSemesterTerm
import br.ufop.campus.core.uniffi.curriculumResolveMatrixVersion
import br.ufop.campus.core.uniffi.curriculumSanitizeCompleted
import br.ufop.campus.core.uniffi.curriculumSanitizeCompletedWithOptions
import br.ufop.campus.core.uniffi.curriculumSearchMatrices
import br.ufop.campus.core.uniffi.curriculumSummarizeProgress
import br.ufop.campus.core.uniffi.curriculumSummarizeProgressWithOptions
import br.ufop.campus.core.uniffi.curriculumToggleCourse
import br.ufop.campus.core.uniffi.curriculumToggleCourseWithOptions
import br.ufop.campus.core.uniffi.curriculumUfopDefaultWeeklyHoursLimit
import br.ufop.campus.core.uniffi.stripDiacriticsLower

/**
 * Ano e semestre de ingresso / vigência curricular (ex.: 2024/1).
 */
data class DynamicSemesterTerm(
    val year: Int,
    val semester: Int
) : Comparable<DynamicSemesterTerm> {
    override fun compareTo(other: DynamicSemesterTerm): Int =
        compareValuesBy(this, other, { it.year }, { it.semester })

    fun formatLabel(): String = "$year/$semester"
}

/**
 * Nó de disciplina na Grade Dinâmica interativa com pré-requisitos e carga horária.
 */
data class DynamicCourseNode(
    val code: String,
    val name: String,
    val workloadHours: Int,
    val period: Int,
    val prerequisites: List<String> = emptyList(),
    val minHoursRequired: Int = 0,
    val isElective: Boolean = false
)

/**
 * Definição completa de uma matriz curricular compatível com a Grade Dinâmica interativa.
 */
data class DynamicCurriculumMatrix(
    val id: String,
    val courseName: String,
    val curriculumLabel: String,
    val totalPeriods: Int,
    val requiredActivitiesHours: Int,
    val totalCourseHours: Int,
    val courses: List<DynamicCourseNode>,
    val courseCode: String = "",
    val courseAliases: List<String> = emptyList(),
    val effectiveFrom: DynamicSemesterTerm = DynamicSemesterTerm(2024, 1),
    val effectiveUntil: DynamicSemesterTerm? = null,
    val legacyIds: List<String> = emptyList(),
    val campus: String = ""
) {
    val totalGridHours: Int
        get() = courses.sumOf { it.workloadHours }

    fun validityLabel(): String = if (effectiveUntil != null) {
        "${effectiveFrom.formatLabel()}–${effectiveUntil.formatLabel()}"
    } else {
        "${effectiveFrom.formatLabel()}+"
    }
}

/**
 * Resultado da seleção automática de matriz conforme curso e semestre de ingresso do estudante.
 */
data class DynamicMatrixResolution(
    val matrix: DynamicCurriculumMatrix,
    val studentEntryTerm: DynamicSemesterTerm?,
    val isCourseMatched: Boolean,
    val isExactVersionMatch: Boolean,
    val note: String?
)

enum class DynamicCourseStatus {
    COMPLETED,
    AVAILABLE,
    LOCKED
}

enum class DynamicCourseRoleOverride(val key: String, val label: String) {
    MATRIX_DEFAULT("matrix_default", "Padrão"),
    MANDATORY("mandatory", "Obrigatória"),
    ELECTIVE("elective", "Eletiva"),
    FACULTATIVE("facultative", "Facultativa"),
    WAIVED("waived", "Dispensada");

    companion object {
        fun fromKey(raw: String?): DynamicCourseRoleOverride {
            val clean = raw?.trim()?.lowercase() ?: return MATRIX_DEFAULT
            return entries.firstOrNull { it.key == clean || it.name.lowercase() == clean } ?: MATRIX_DEFAULT
        }
    }
}

enum class DynamicSeatRequestType(val key: String, val label: String) {
    NONE("none", "Nenhum"),
    SEAT_OPENING("seat_opening", "Abertura de vaga"),
    CLASS_OPENING("class_opening", "Abertura de turma");

    companion object {
        fun fromKey(raw: String?): DynamicSeatRequestType {
            val clean = raw?.trim()?.lowercase() ?: return NONE
            return entries.firstOrNull { it.key == clean || it.name.lowercase() == clean } ?: NONE
        }
    }
}

enum class DynamicEnrollmentRequestStatus(val key: String, val label: String) {
    PLANNED("planned", "Planejado"),
    SUBMITTED("submitted", "Protocolado"),
    APPROVED("approved", "Deferido");

    companion object {
        fun fromKey(raw: String?): DynamicEnrollmentRequestStatus {
            val clean = raw?.trim()?.lowercase() ?: return PLANNED
            return entries.firstOrNull { it.key == clean || it.name.lowercase() == clean } ?: PLANNED
        }
    }
}

data class DynamicCourseOverride(
    val code: String,
    val prerequisiteWaived: Boolean = false,
    val consecutivePeriodWaived: Boolean = false,
    val seatOrClassRequest: DynamicSeatRequestType = DynamicSeatRequestType.NONE,
    val requestStatus: DynamicEnrollmentRequestStatus = DynamicEnrollmentRequestStatus.PLANNED,
    val roleOverride: DynamicCourseRoleOverride = DynamicCourseRoleOverride.MATRIX_DEFAULT,
    val countsAsPrereqWhenWaived: Boolean = true,
    val note: String = ""
) {
    val isDefault: Boolean
        get() = !prerequisiteWaived &&
            !consecutivePeriodWaived &&
            seatOrClassRequest == DynamicSeatRequestType.NONE &&
            requestStatus == DynamicEnrollmentRequestStatus.PLANNED &&
            roleOverride == DynamicCourseRoleOverride.MATRIX_DEFAULT &&
            countsAsPrereqWhenWaived &&
            note.isBlank()

    val hasActiveRequest: Boolean
        get() = prerequisiteWaived ||
            consecutivePeriodWaived ||
            seatOrClassRequest != DynamicSeatRequestType.NONE
}

data class DynamicGridRuleSettings(
    val weeklyHoursLimitOverride: Int? = null,
    val weeklyHoursIncreaseRequested: Boolean = false,
    val consecutivePeriodsWindow: Int = 4,
    val showConsecutivePeriodsAlert: Boolean = true,
    val weeklyHoursLimitByCourse: Map<String, Int> = emptyMap()
) {
    val effectiveConsecutiveWindow: Int
        get() = if (showConsecutivePeriodsAlert) consecutivePeriodsWindow.coerceIn(1, 12) else 0

    fun effectiveWeeklyLimitFor(courseCode: String, defaultLimit: Int): Int {
        val key = courseCode.trim().uppercase()
        if (key.isNotEmpty()) {
            val saved = weeklyHoursLimitByCourse[key]
                ?: weeklyHoursLimitByCourse.entries
                    .firstOrNull { it.key.trim().uppercase() == key }
                    ?.value
            if (saved != null && saved > 0) {
                return saved.coerceIn(8, 60)
            }
        }
        val legacy = weeklyHoursLimitOverride
        if (weeklyHoursLimitByCourse.isEmpty() && legacy != null && legacy > 0) {
            return legacy.coerceIn(8, 60)
        }
        return defaultLimit
    }

    fun withWeeklyLimitFor(
        courseCode: String,
        limit: Int?,
        defaultLimit: Int
    ): DynamicGridRuleSettings {
        val key = courseCode.trim().uppercase()
        val nextMap = LinkedHashMap<String, Int>()
        weeklyHoursLimitByCourse.forEach { (rawKey, rawValue) ->
            val cleanKey = rawKey.trim().uppercase()
            if (cleanKey.isNotEmpty() && rawValue > 0) {
                nextMap[cleanKey] = rawValue.coerceIn(8, 60)
            }
        }
        val normalizedLimit = limit?.coerceIn(8, 60)
        if (key.isNotEmpty()) {
            if (normalizedLimit == null || normalizedLimit == defaultLimit) {
                nextMap.remove(key)
            } else {
                nextMap[key] = normalizedLimit
            }
        }
        return copy(
            weeklyHoursLimitOverride = null,
            weeklyHoursIncreaseRequested = nextMap.isNotEmpty(),
            weeklyHoursLimitByCourse = nextMap
        )
    }
}

data class DynamicConsecutiveWindowInfo(
    val earliestPendingMandatoryPeriod: Int?,
    val maxRegularPeriod: Int?,
    val windowSize: Int
)

data class DynamicCourseEvaluation(
    val code: String,
    val status: DynamicCourseStatus,
    val missingPrerequisites: List<String> = emptyList(),
    val missingHours: Int = 0,
    val unlockedByWaiver: Boolean = false,
    val exceedsConsecutivePeriods: Boolean = false,
    val consecutivePeriodWaived: Boolean = false,
    val effectiveRole: DynamicCourseRoleOverride = DynamicCourseRoleOverride.MATRIX_DEFAULT
)

enum class DynamicGridToggleAction {
    MARKED_COMPLETED,
    UNMARKED_WITH_CASCADE,
    BLOCKED_BY_PREREQUISITES,
    NO_CHANGE
}

data class DynamicGridToggleResult(
    val updatedCompletedCodes: Set<String>,
    val action: DynamicGridToggleAction,
    val affectedCode: String,
    val cascadeRemovedCodes: List<String> = emptyList(),
    val missingPrerequisites: List<String> = emptyList(),
    val missingHours: Int = 0
)

data class DynamicGridPeriodCompletionResult(
    val period: Int,
    val updatedCompletedCodes: Set<String>,
    val newlyCompletedCodes: List<String> = emptyList(),
    val alreadyCompletedCodes: List<String> = emptyList(),
    val blockedCodes: List<String> = emptyList()
)

data class DynamicGridSummary(
    val completedHours: Int,
    val totalGridHours: Int,
    val completionPercent: Int,
    val completedCount: Int,
    val totalCount: Int
)

/**
 * Catálogo das matrizes curriculares disponíveis para simulação na Grade Dinâmica.
 */
object DynamicCurriculumCatalog {

    val APPROVED_TRANSCRIPT_STATUSES: Set<String> = setOf("AP", "AE", "DE", "DJ", "DI")

    private val PREREQ_CODE_REGEX = Regex("""\b([A-Z]{2,5}\d{3,4}[A-Z]?)\b""")
    private val MIN_HOURS_REGEX = Regex("""\b(\d{1,5})\s*(?:h|hs|hora|horas)\b""", RegexOption.IGNORE_CASE)
    private val CURRICULUM_PAREN_REGEX = Regex("""\(\s*curr[ií]culo\s+(\d+)\s*\)""", RegexOption.IGNORE_CASE)
    private val CURRICULUM_NUMBER_REGEX = Regex("""curr[ií]culo\s+(\d+)""", RegexOption.IGNORE_CASE)
    private val PAREN_SUFFIX_REGEX = Regex("""\s*\([^)]*\)""")
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    private fun extractCurriculumNumber(raw: String): Int? =
        CURRICULUM_NUMBER_REGEX.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()

    private val AUTOMACAO_ALIASES = listOf(
        "engenharia de controle e automacao",
        "eng. de controle e automacao",
        "controle e automacao",
        "aut"
    )

    val engControleAutomacao2024_1: DynamicCurriculumMatrix = DynamicCurriculumMatrix(
        id = "eng_controle_automacao_2024_1",
        courseName = "Eng. de Controle e Automação",
        curriculumLabel = "2024/1 · Currículo 2",
        totalPeriods = 10,
        requiredActivitiesHours = 640,
        totalCourseHours = 3610,
        courseCode = "AUT",
        courseAliases = AUTOMACAO_ALIASES,
        effectiveFrom = DynamicSemesterTerm(2024, 1),
        effectiveUntil = DynamicSemesterTerm(2025, 2),
        legacyIds = listOf("eng_controle_automacao_2023"),
        campus = "Ouro Preto",
        courses = listOf(
            // Período 1
            DynamicCourseNode("BCC701", "Programação de Computadores I", 60, 1),
            DynamicCourseNode("CSO117", "Metodologia de Pesquisa", 30, 1),
            DynamicCourseNode("MTM122", "Cálculo Diferencial e Integral I", 90, 1),
            DynamicCourseNode("MTM730", "Geometria Analítica e Álgebra Linear", 60, 1),
            DynamicCourseNode("QUI701", "Química Fundamental", 60, 1),

            // Período 2
            DynamicCourseNode("ARQ205", "Representação Gráfica", 60, 2),
            DynamicCourseNode("BCC702", "Programação de Computadores II", 60, 2, listOf("BCC701")),
            DynamicCourseNode("EST202", "Estatística e Probabilidade", 60, 2),
            DynamicCourseNode("FIS106", "Fundamentos de Mecânica", 60, 2, listOf("MTM122", "MTM730")),
            DynamicCourseNode("MTM123", "Cálculo Diferencial e Integral II", 60, 2, listOf("MTM122")),

            // Período 3
            DynamicCourseNode("BCC760", "Cálculo Numérico", 60, 3),
            DynamicCourseNode("FIS107", "Fundamentos de Termodinâmica", 30, 3, listOf("FIS106", "MTM123")),
            DynamicCourseNode("FIS108", "Fundamentos de Fluidos, Oscilações e Ondas", 30, 3, listOf("FIS106", "MTM123")),
            DynamicCourseNode("FIS109", "Fundamentos de Eletromagnetismo", 60, 3, listOf("FIS106", "MTM123")),
            DynamicCourseNode("MTM124", "Cálculo Diferencial e Integral III", 60, 3, listOf("MTM123")),
            DynamicCourseNode("MTM125", "Introdução às Equações Diferenciais Ordinárias", 60, 3, listOf("MTM123")),

            // Período 4
            DynamicCourseNode("BCC720", "Sistemas de Computação para Controle e Automação", 60, 4, listOf("BCC702")),
            DynamicCourseNode("CAT176", "Análise de Circuitos Elétricos", 60, 4),
            DynamicCourseNode("FIS105", "Fundamentos de Física Experimental", 30, 4, listOf("FIS109", "MTM124")),
            DynamicCourseNode("FIS110", "Fundamentos de Óptica e Quântica", 30, 4, listOf("FIS109", "MTM124")),
            DynamicCourseNode("MEC124", "Fenômenos de Transporte", 60, 4, listOf("FIS107", "FIS108")),
            DynamicCourseNode("MTM146", "Matemática Aplicada à Eng. de Controle e Automação", 60, 4, listOf("MTM124", "MTM125", "MTM730")),

            // Período 5
            DynamicCourseNode("BCC721", "Circuitos Digitais", 60, 5, listOf("BCC720")),
            DynamicCourseNode("CAT141", "Teoria de Controle I", 60, 5),
            DynamicCourseNode("CAT164", "Eletrotécnica para Controle e Automação", 60, 5),
            DynamicCourseNode("CAT165", "Circuitos e Dispositivos Eletrônicos", 60, 5),
            DynamicCourseNode("CIV107", "Resistência dos Materiais e Estruturas", 60, 5),

            // Período 6
            DynamicCourseNode("BCC342", "Introdução à Otimização", 60, 6, listOf("BCC702", "BCC760")),
            DynamicCourseNode("CAT163", "Instrumentação", 60, 6),
            DynamicCourseNode("CAT169", "Acionamentos Elétricos", 60, 6),
            DynamicCourseNode("CAT183", "Teoria de Controle II", 60, 6),
            DynamicCourseNode("MET702", "Engenharia nos Processos de Metalurgia", 60, 6),

            // Período 7
            DynamicCourseNode("BCC425", "Sistemas Embutidos", 60, 7, listOf("BCC721")),
            DynamicCourseNode("BCC740", "Inteligência Artificial", 60, 7, listOf("BCC702")),
            DynamicCourseNode("CAT166", "Teoria de Controle III", 60, 7),
            DynamicCourseNode("CAT175", "Informática Industrial", 60, 7),
            DynamicCourseNode("MIN107", "Engenharia nos Processos de Mineração", 60, 7),

            // Período 8
            DynamicCourseNode("BCC722", "Programação de Sistemas em Tempo Real", 60, 8, listOf("BCC425")),
            DynamicCourseNode("CAT167", "Sistemas Integrados de Manufatura", 60, 8),
            DynamicCourseNode("CAT181", "Elementos de Robótica", 60, 8),
            DynamicCourseNode("CAT490", "Trabalho Final de Curso I", 30, 8),
            DynamicCourseNode("DIR250", "Introdução ao Direito e Legislação", 30, 8),
            DynamicCourseNode("MEC142", "Acionamentos Fluidomecânicos", 60, 8),

            // Período 9
            DynamicCourseNode("CAT168", "Interfaceamento de Sistemas", 60, 9),
            DynamicCourseNode("CAT491", "Trabalho Final de Curso II", 30, 9, listOf("CAT490")),
            DynamicCourseNode("PRO243", "Organização e Administração I", 30, 9),
            DynamicCourseNode("ELT001", "Disciplina Eletiva I", 60, 9, isElective = true),
            DynamicCourseNode("ELT002", "Disciplina Eletiva II", 60, 9, isElective = true),

            // Período 10
            DynamicCourseNode("AMB111", "Engenharia Ambiental Básica M", 30, 10),
            DynamicCourseNode("PRO215", "Planejamento e Controle da Produção I", 60, 10),
            DynamicCourseNode("PRO224", "Economia da Engenharia", 60, 10),
            DynamicCourseNode("ELT003", "Disciplina Eletiva III", 60, 10, isElective = true),
            DynamicCourseNode("ELT004", "Disciplina Eletiva IV", 60, 10, isElective = true),
            DynamicCourseNode("ELT005", "Disciplina Eletiva V", 60, 10, isElective = true)
        )
    )

    val engControleAutomacao2026_1: DynamicCurriculumMatrix = DynamicCurriculumMatrix(
        id = "eng_controle_automacao_2026_1",
        courseName = "Eng. de Controle e Automação",
        curriculumLabel = "2026/1 · Currículo 3",
        totalPeriods = 10,
        requiredActivitiesHours = 510,
        totalCourseHours = 3390,
        courseCode = "AUT",
        courseAliases = AUTOMACAO_ALIASES,
        effectiveFrom = DynamicSemesterTerm(2026, 1),
        effectiveUntil = null,
        campus = "Ouro Preto",
        courses = listOf(
            // Período 1
            DynamicCourseNode("ARQ700", "Expressão Gráfica", 60, 1),
            DynamicCourseNode("BCC703", "Fundamentos de Programação", 60, 1),
            DynamicCourseNode("CAT410", "Introdução à Eng. de Controle e Automação", 30, 1),
            DynamicCourseNode("MTM122", "Cálculo Diferencial e Integral I", 90, 1),
            DynamicCourseNode("MTM730", "Geometria Analítica e Álgebra Linear", 60, 1),

            // Período 2
            DynamicCourseNode("BCC704", "Algoritmos e Estruturas de Dados", 60, 2, listOf("BCC703")),
            DynamicCourseNode("CAT411", "Introdução à Aquisição de Dados e Controle", 30, 2, listOf("BCC703")),
            DynamicCourseNode("FIS106", "Fundamentos de Mecânica", 60, 2, listOf("MTM122", "MTM730")),
            DynamicCourseNode("FIS107", "Fundamentos de Termodinâmica", 30, 2),
            DynamicCourseNode("MTM123", "Cálculo Diferencial e Integral II", 60, 2, listOf("MTM122")),
            DynamicCourseNode("QUI022", "Química Geral Experimental AB", 30, 2),
            DynamicCourseNode("QUI075", "Química Geral B", 30, 2),

            // Período 3
            DynamicCourseNode("AMB111", "Engenharia Ambiental Básica M", 30, 3),
            DynamicCourseNode("BCC721", "Circuitos Digitais", 60, 3),
            DynamicCourseNode("BCC760", "Cálculo Numérico", 60, 3, listOf("BCC704")),
            DynamicCourseNode("FIS108", "Fundamentos de Fluidos, Oscilações e Ondas", 30, 3, listOf("FIS106")),
            DynamicCourseNode("MTM124", "Cálculo Diferencial e Integral III", 60, 3, listOf("MTM123")),
            DynamicCourseNode("MTM125", "Introdução às Equações Diferenciais Ordinárias", 60, 3, listOf("MTM122")),

            // Período 4
            DynamicCourseNode("BCC705", "Sistemas Computacionais para Engenharia", 30, 4, listOf("BCC721")),
            DynamicCourseNode("CAT176", "Análise de Circuitos Elétricos", 60, 4),
            DynamicCourseNode("FIS105", "Fundamentos de Física Experimental", 30, 4, listOf("FIS106", "FIS107", "FIS108")),
            DynamicCourseNode("FIS109", "Fundamentos de Eletromagnetismo", 60, 4, listOf("MTM123")),
            DynamicCourseNode("MEC124", "Fenômenos de Transporte", 60, 4, listOf("FIS108")),
            DynamicCourseNode("MTM146", "Matemática Aplicada à Eng. de Controle e Automação", 60, 4, listOf("MTM125")),

            // Período 5
            DynamicCourseNode("BCC425", "Sistemas Embutidos", 60, 5, listOf("BCC704")),
            DynamicCourseNode("CAT412", "Teoria de Controle I", 60, 5, listOf("MTM125")),
            DynamicCourseNode("CAT413", "Eletrotécnica para Controle e Automação", 60, 5, listOf("CAT176")),
            DynamicCourseNode("CAT414", "Circuitos e Dispositivos Eletrônicos", 60, 5, listOf("CAT176")),
            DynamicCourseNode("EST202", "Estatística e Probabilidade", 60, 5),

            // Período 6
            DynamicCourseNode("CAT163", "Instrumentação", 60, 6, listOf("CAT176")),
            DynamicCourseNode("CAT415", "Máquinas Elétricas", 60, 6, listOf("CAT413")),
            DynamicCourseNode("CAT416", "Acionamentos Elétricos", 60, 6, listOf("CAT413", "CAT414")),
            DynamicCourseNode("CAT417", "Teoria de Controle II", 60, 6, listOf("CAT412")),
            DynamicCourseNode("CAT418", "Laboratório de Controle I", 60, 6, listOf("CAT412")),

            // Período 7
            DynamicCourseNode("BCC740", "Inteligência Artificial", 60, 7, listOf("BCC703")),
            DynamicCourseNode("CAT182", "Elementos de Robótica", 60, 7, listOf("CAT418", "MTM730")),
            DynamicCourseNode("CAT420", "Informática Industrial", 60, 7, listOf("BCC721", "CAT416")),
            DynamicCourseNode("CAT421", "Teoria de Controle III", 60, 7, listOf("CAT417")),
            DynamicCourseNode("CAT422", "Sistemas Integrados de Manufatura", 30, 7),
            DynamicCourseNode("CIV049", "Resistência dos Materiais para Controle e Automação", 30, 7, listOf("FIS105")),

            // Período 8
            DynamicCourseNode("BCC722", "Programação de Sistemas em Tempo Real", 60, 8, listOf("BCC703", "BCC704", "BCC721")),
            DynamicCourseNode("CAT423", "Instrumentação Inteligente", 60, 8, listOf("CAT163")),
            DynamicCourseNode("CAT424", "Redes Industriais", 60, 8, listOf("CAT420")),
            DynamicCourseNode("MEC142", "Acionamentos Fluidomecânicos", 60, 8),
            DynamicCourseNode("ELT001", "Disciplina Eletiva I", 60, 8, isElective = true),

            // Período 9
            DynamicCourseNode("CAT425", "Trabalho Final de Curso I", 30, 9, minHoursRequired = 2000),
            DynamicCourseNode("DIR250", "Introdução ao Direito e Legislação", 30, 9),
            DynamicCourseNode("MET702", "Engenharia nos Processos de Metalurgia", 60, 9),
            DynamicCourseNode("MIN107", "Engenharia nos Processos de Mineração", 60, 9),
            DynamicCourseNode("PRO224", "Economia da Engenharia", 60, 9),
            DynamicCourseNode("ELT002", "Disciplina Eletiva II", 60, 9, isElective = true),

            // Período 10
            DynamicCourseNode("CAT491", "Trabalho Final de Curso II", 30, 10, listOf("CAT425")),
            DynamicCourseNode("PRO215", "Planejamento e Controle da Produção I", 60, 10),
            DynamicCourseNode("PRO243", "Organização e Administração I", 30, 10),
            DynamicCourseNode("ELT003", "Disciplina Eletiva III", 60, 10, isElective = true)
        )
    )

    val engControleAutomacao2023: DynamicCurriculumMatrix
        get() = engControleAutomacao2024_1

    val curatedMatrices: List<DynamicCurriculumMatrix> = listOf(
        engControleAutomacao2024_1,
        engControleAutomacao2026_1
    )

    private val curatedByCode: Map<String, List<DynamicCurriculumMatrix>> = curatedMatrices
        .groupBy { it.courseCode.trim().uppercase() }
        .filterKeys { it.isNotEmpty() }

    private val curatedCodes: Set<String> = curatedByCode.keys

    private data class CachedAllMatricesEntry(
        val sourceRef: List<UfopCourseCurriculum>,
        val courseRefs: List<UfopCourseCurriculum>,
        val legacyCatalogRevision: Int,
        val matrices: List<DynamicCurriculumMatrix>
    )

    private data class SingleCourseCacheEntry(
        val courseRef: UfopCourseCurriculum,
        val matrix: DynamicCurriculumMatrix?
    )

    private val matricesCacheLock = Any()

    @Volatile
    private var lastAllMatricesEntry: CachedAllMatricesEntry? = null

    private val allMatricesCache = ArrayDeque<CachedAllMatricesEntry>()
    private val singleCourseCache = HashMap<Int, MutableList<SingleCourseCacheEntry>>()

    @Volatile
    internal var buildAllMatricesBuildCountForTest: Int = 0

    internal fun clearCachesForTesting() {
        synchronized(matricesCacheLock) {
            lastAllMatricesEntry = null
            allMatricesCache.clear()
            singleCourseCache.clear()
            buildAllMatricesBuildCountForTest = 0
        }
    }

    val allMatrices: List<DynamicCurriculumMatrix> = curatedMatrices

    val defaultMatrix: DynamicCurriculumMatrix = engControleAutomacao2024_1

    fun fromCourseCurriculum(course: UfopCourseCurriculum): DynamicCurriculumMatrix? {
        if (course.subjects.isEmpty()) return null
        val cleanCourseCode = course.code.trim().uppercase()
        val cleanCourseName = course.name.trim()
        if (cleanCourseCode.isEmpty() || cleanCourseName.isEmpty()) return null

        // Exclui atividades curriculares (já contabilizadas em requiredActivitiesHours) e deduplica códigos
        val seenSubjectCodes = HashSet<String>()
        val curriculumSubjects = course.subjects.filter { subject ->
            val typeNorm = subject.type.trim().lowercase()
            if (typeNorm == "atividade" || typeNorm == "atv") return@filter false
            val code = subject.code.trim().uppercase()
            code.isNotEmpty() && seenSubjectCodes.add(code)
        }
        if (curriculumSubjects.isEmpty()) return null

        val totalPeriods = curriculumSubjects.maxOfOrNull { it.period }?.takeIf { it > 0 } ?: 1
        val validSubjectCodes = curriculumSubjects.mapTo(HashSet()) { it.code.trim().uppercase() }

        // Constrói o grafo de pré-requisitos verificando alcançabilidade para impedir ciclos
        val acceptedPrereqs = linkedMapOf<String, MutableList<String>>()
        fun canReach(start: String, target: String): Boolean {
            val stack = ArrayDeque<String>()
            val visited = HashSet<String>()
            stack.addLast(start)
            while (stack.isNotEmpty()) {
                val curr = stack.removeLast()
                if (curr == target) return true
                if (!visited.add(curr)) continue
                acceptedPrereqs[curr]?.forEach { next ->
                    if (next !in visited) stack.addLast(next)
                }
            }
            return false
        }

        val orderedSubjects = curriculumSubjects
            .mapIndexed { index, subject ->
                val resolvedPeriod = if (subject.period > 0) subject.period.coerceAtMost(totalPeriods) else totalPeriods
                Triple(resolvedPeriod, index, subject)
            }
            .sortedWith(compareBy<Triple<Int, Int, UfopCurriculumSubject>> { it.first }.thenBy { it.second })

        val nodes = ArrayList<DynamicCourseNode>(orderedSubjects.size + 8)
        for ((resolvedPeriod, _, subject) in orderedSubjects) {
            val nodeCode = subject.code.trim().uppercase()
            val workloadHours = (if (subject.chs > 0) subject.chs else subject.cha).coerceAtLeast(0)
            var minHoursRequired = 0
            val candidatePrereqs = LinkedHashSet<String>()

            for (rawPrereq in subject.prerequisites) {
                val upperPrereq = rawPrereq.uppercase()
                PREREQ_CODE_REGEX.findAll(upperPrereq).forEach { match ->
                    val code = match.groupValues[1]
                    if (code != nodeCode && code in validSubjectCodes) {
                        candidatePrereqs.add(code)
                    }
                }
                MIN_HOURS_REGEX.findAll(rawPrereq).forEach { match ->
                    val hours = match.groupValues[1].toIntOrNull() ?: 0
                    if (hours > minHoursRequired) {
                        minHoursRequired = hours
                    }
                }
            }

            val acceptedForNode = acceptedPrereqs.getOrPut(nodeCode) { mutableListOf() }
            for (prereq in candidatePrereqs) {
                if (!canReach(prereq, nodeCode)) {
                    acceptedForNode.add(prereq)
                }
            }

            nodes.add(
                DynamicCourseNode(
                    code = nodeCode,
                    name = subject.name.trim(),
                    workloadHours = workloadHours,
                    period = resolvedPeriod,
                    prerequisites = acceptedForNode.toList(),
                    minHoursRequired = minHoursRequired,
                    isElective = false
                )
            )
        }

        // Sintetiza blocos de optativas (OPT001..) e eletivas (ELT001..) distribuídos nos períodos finais
        val usedNodeCodes = nodes.mapTo(HashSet()) { it.code }
        val synthesizedSpecs = mutableListOf<Triple<String, String, Int>>()
        if (course.chOptional > 0) {
            val blocks = splitWorkloadIntoSlots(course.chOptional)
            var nextNum = 1
            blocks.forEachIndexed { idx, hours ->
                var code: String
                do {
                    code = "OPT%03d".format(nextNum++)
                } while (code in usedNodeCodes)
                usedNodeCodes.add(code)
                synthesizedSpecs.add(Triple(code, "Disciplina Optativa ${toRomanOrDecimal(idx + 1)}", hours))
            }
        }
        if (course.chElective > 0) {
            val blocks = splitWorkloadIntoSlots(course.chElective)
            var nextNum = 1
            blocks.forEachIndexed { idx, hours ->
                var code: String
                do {
                    code = "ELT%03d".format(nextNum++)
                } while (code in usedNodeCodes)
                usedNodeCodes.add(code)
                synthesizedSpecs.add(Triple(code, "Disciplina Eletiva ${toRomanOrDecimal(idx + 1)}", hours))
            }
        }

        if (synthesizedSpecs.isNotEmpty()) {
            val windowSize = when {
                synthesizedSpecs.size <= 2 -> minOf(2, totalPeriods)
                synthesizedSpecs.size <= 6 -> minOf(3, totalPeriods)
                else -> minOf(4, totalPeriods)
            }
            val startPeriod = (totalPeriods - windowSize + 1).coerceAtLeast(1)
            synthesizedSpecs.forEachIndexed { index, (code, title, hours) ->
                val targetPeriod = (startPeriod + (index * windowSize) / synthesizedSpecs.size)
                    .coerceIn(1, totalPeriods)
                nodes.add(
                    DynamicCourseNode(
                        code = code,
                        name = title,
                        workloadHours = hours,
                        period = targetPeriod,
                        isElective = true
                    )
                )
            }
        }

        val computedGridHours = nodes.sumOf { it.workloadHours }
        val (requiredActivitiesHours, totalCourseHours) = if (course.chTotal > computedGridHours) {
            val actHours = if (course.chActivities > 0 && computedGridHours + course.chActivities == course.chTotal) {
                course.chActivities
            } else {
                course.chTotal - computedGridHours
            }
            actHours to (computedGridHours + actHours)
        } else {
            val actHours = course.chActivities.coerceAtLeast(0)
            actHours to (computedGridHours + actHours)
        }

        val versionTerm = parseSemesterTerm(course.curriculumVersion)
        val curriculumNum = extractCurriculumNumber(course.curriculumVersion)
        val versionSlug = if (versionTerm != null) {
            val baseTermSlug = "${versionTerm.first}_${versionTerm.second}"
            if (curriculumNum != null) "${baseTermSlug}_c$curriculumNum" else baseTermSlug
        } else {
            val rawSlug = normalizeLookupText(course.curriculumVersion).replace(' ', '_')
            rawSlug.ifEmpty { "2026_2" }
        }
        val matrixId = "ufop_${cleanCourseCode.lowercase()}_$versionSlug"
        val legacyIds = if (versionTerm != null && curriculumNum != null && course.effectiveUntilYear == null) {
            listOf("ufop_${cleanCourseCode.lowercase()}_${versionTerm.first}_${versionTerm.second}")
        } else {
            emptyList()
        }
        val curriculumLabel = formatCurriculumLabel(course.curriculumVersion)
        val versionKey = versionTerm?.let { it.first * 10 + it.second }
        val courseFromKey = course.effectiveFromYear * 10 + course.effectiveFromSemester
        val effectiveFrom = if (versionTerm != null && versionKey != null && versionKey < courseFromKey) {
            DynamicSemesterTerm(versionTerm.first, versionTerm.second)
        } else {
            DynamicSemesterTerm(course.effectiveFromYear, course.effectiveFromSemester)
        }
        val effectiveUntil = course.effectiveUntilYear?.let { untilYear ->
            DynamicSemesterTerm(untilYear, course.effectiveUntilSemester ?: 2)
        }

        return DynamicCurriculumMatrix(
            id = matrixId,
            courseName = cleanCourseName,
            curriculumLabel = curriculumLabel,
            totalPeriods = totalPeriods,
            requiredActivitiesHours = requiredActivitiesHours,
            totalCourseHours = totalCourseHours,
            courses = nodes,
            courseCode = cleanCourseCode,
            courseAliases = buildCourseAliases(cleanCourseCode, cleanCourseName),
            effectiveFrom = effectiveFrom,
            effectiveUntil = effectiveUntil,
            legacyIds = legacyIds,
            campus = course.campus.trim()
        )
    }

    private fun matchesCatalogList(
        entry: CachedAllMatricesEntry,
        catalogCourses: List<UfopCourseCurriculum>
    ): Boolean {
        if (entry.legacyCatalogRevision != UfopCurriculumCatalog.legacyCatalogRevision) return false
        if (entry.sourceRef === catalogCourses) return true
        val refs = entry.courseRefs
        if (refs.size != catalogCourses.size) return false
        for (i in refs.indices) {
            if (refs[i] !== catalogCourses[i]) return false
        }
        return true
    }

    private fun fromCourseCurriculumCached(course: UfopCourseCurriculum): DynamicCurriculumMatrix? {
        val identity = System.identityHashCode(course)
        synchronized(matricesCacheLock) {
            singleCourseCache[identity]?.firstOrNull { it.courseRef === course }?.let { return it.matrix }
        }
        val built = fromCourseCurriculum(course)
        synchronized(matricesCacheLock) {
            if (singleCourseCache.size > 256) {
                singleCourseCache.clear()
            }
            val bucket = singleCourseCache.getOrPut(identity) { mutableListOf() }
            if (bucket.none { it.courseRef === course }) {
                bucket.add(SingleCourseCacheEntry(course, built))
            }
        }
        return built
    }

    fun peekBuiltMatrices(catalogCourses: List<UfopCourseCurriculum>): List<DynamicCurriculumMatrix>? {
        if (catalogCourses.isEmpty()) return curatedMatrices
        val fast = lastAllMatricesEntry
        if (fast != null && matchesCatalogList(fast, catalogCourses)) return fast.matrices
        return synchronized(matricesCacheLock) {
            allMatricesCache.firstOrNull { matchesCatalogList(it, catalogCourses) }?.matrices
        }
    }

    fun buildAllMatrices(catalogCourses: List<UfopCourseCurriculum>): List<DynamicCurriculumMatrix> {
        if (catalogCourses.isEmpty()) return curatedMatrices
        val fast = lastAllMatricesEntry
        if (fast != null && matchesCatalogList(fast, catalogCourses)) {
            return fast.matrices
        }
        return synchronized(matricesCacheLock) {
            val cached = allMatricesCache.firstOrNull { matchesCatalogList(it, catalogCourses) }
            if (cached != null) {
                lastAllMatricesEntry = cached
                return@synchronized cached.matrices
            }

            val revisionSnapshot = UfopCurriculumCatalog.legacyCatalogRevision
            val seenMatrixIds = HashSet<String>(catalogCourses.size * 2)
            curatedMatrices.forEach { seenMatrixIds.add(it.id) }
            val generated = ArrayList<DynamicCurriculumMatrix>(catalogCourses.size)
            catalogCourses.forEach { course ->
                val code = course.code.trim().uppercase()
                if (code in curatedCodes) return@forEach
                UfopCurriculumCatalog.getCourseVersions(course).forEach { version ->
                    val matrix = fromCourseCurriculumCached(version) ?: return@forEach
                    if (seenMatrixIds.add(matrix.id)) {
                        generated.add(matrix)
                    }
                }
            }

            val sorted = (curatedMatrices + generated).sortedWith(
                compareBy<DynamicCurriculumMatrix> { normalizeLookupText(it.courseName) }
                    .thenBy { it.effectiveFrom }
                    .thenBy { extractCurriculumNumber(it.curriculumLabel) ?: Int.MAX_VALUE }
                    .thenBy { it.curriculumLabel }
            )
            val entry = CachedAllMatricesEntry(
                sourceRef = catalogCourses,
                courseRefs = catalogCourses.toList(),
                legacyCatalogRevision = revisionSnapshot,
                matrices = sorted
            )
            if (allMatricesCache.size >= 8) {
                allMatricesCache.removeFirst()
            }
            allMatricesCache.addLast(entry)
            lastAllMatricesEntry = entry
            buildAllMatricesBuildCountForTest += 1
            sorted
        }
    }

    fun findById(
        id: String?,
        catalogCourses: List<UfopCourseCurriculum> = emptyList()
    ): DynamicCurriculumMatrix? {
        val cleanId = id?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        curatedMatrices.firstOrNull { matrix ->
            matrix.id.equals(cleanId, ignoreCase = true) ||
                matrix.legacyIds.any { it.equals(cleanId, ignoreCase = true) }
        }?.let { return it }
        if (catalogCourses.isEmpty()) return null
        val matrices = buildAllMatrices(catalogCourses)
        return matrices.firstOrNull { matrix ->
            matrix.id.equals(cleanId, ignoreCase = true) ||
                matrix.legacyIds.any { it.equals(cleanId, ignoreCase = true) }
        }
    }

    fun searchMatrices(
        matrices: List<DynamicCurriculumMatrix>,
        query: String
    ): List<DynamicCurriculumMatrix> {
        if (query.isBlank()) return matrices
        val byId = matrices.associateBy { it.id }
        val rankedIds = curriculumSearchMatrices(
            matrices = matrices.map { it.toUniffi() },
            query = query
        )
        return rankedIds.mapNotNull { byId[it] }
    }

    fun loadCompletedCodesWithLegacyFallback(
        matrix: DynamicCurriculumMatrix,
        reader: (String) -> Set<String>
    ): Set<String> {
        val primary = reader(matrix.id)
        if (primary.isNotEmpty()) return primary
        for (legacyId in matrix.legacyIds) {
            val legacy = reader(legacyId)
            if (legacy.isNotEmpty()) return legacy
        }
        return emptySet()
    }

    fun extractApprovedTranscriptCodes(entries: Collection<TranscriptCourseEntry>): Set<String> {
        val approved = LinkedHashSet<String>()
        for (entry in entries) {
            val status = entry.status.trim().uppercase()
            if (status in APPROVED_TRANSCRIPT_STATUSES) {
                val code = entry.code.trim().uppercase()
                if (code.isNotEmpty()) {
                    approved.add(code)
                }
            }
        }
        return approved
    }

    fun extractApprovedTranscriptCodes(creReport: AcademicCreReport): Set<String> {
        val approved = LinkedHashSet<String>()
        for (semester in creReport.semesters) {
            for (entry in semester.courses) {
                val status = entry.status.trim().uppercase()
                if (status in APPROVED_TRANSCRIPT_STATUSES) {
                    val code = entry.code.trim().uppercase()
                    if (code.isNotEmpty()) {
                        approved.add(code)
                    }
                }
            }
        }
        return approved
    }

    fun buildTranscriptSyncSignature(approvedCodes: Set<String>): String =
        approvedCodes.asSequence().map { it.trim().uppercase() }.filter { it.isNotEmpty() }.sorted().joinToString(",")

    fun computeTranscriptSyncCodesForMatrix(
        matrix: DynamicCurriculumMatrix,
        existingCompleted: Set<String>,
        approvedTranscriptCodes: Set<String>
    ): Set<String> {
        if (approvedTranscriptCodes.isEmpty()) {
            return DynamicGridEngine.sanitizeCompleted(matrix, existingCompleted)
        }
        val matrixCodes = matrix.courses.mapTo(HashSet()) { it.code.trim().uppercase() }
        val matchingApproved = approvedTranscriptCodes
            .asSequence()
            .map { it.trim().uppercase() }
            .filter { it in matrixCodes }
            .toSet()
        if (matchingApproved.isEmpty()) {
            return DynamicGridEngine.sanitizeCompleted(matrix, existingCompleted)
        }
        val merged = LinkedHashSet<String>(existingCompleted.size + matchingApproved.size)
        existingCompleted.forEach { merged.add(it.trim().uppercase()) }
        merged.addAll(matchingApproved)
        return DynamicGridEngine.sanitizeCompleted(matrix, merged)
    }

    fun markTranscriptSyncHandledForMatrix(
        repository: CampusCoreRepository,
        matrixId: String,
        approvedTranscriptCodes: Set<String>
    ) {
        val cleanId = matrixId.trim()
        if (cleanId.isEmpty()) return
        val signature = buildTranscriptSyncSignature(approvedTranscriptCodes)
        if (repository is InMemoryCampusRepository) {
            synchronized(repository.lock) {
                repository.dynamicGridSyncedTranscriptSignatureByMatrix[cleanId] = signature
            }
        }
    }

    /**
     * Sincroniza automaticamente as disciplinas aprovadas do Histórico Escolar com a Grade Dinâmica
     * quando o curso está mapeado e o usuário ainda não personalizou/limpou a matriz para o histórico atual.
     */
    fun syncTranscriptApprovedCodesIfNeeded(
        repository: CampusCoreRepository,
        resolution: DynamicMatrixResolution,
        creReport: AcademicCreReport
    ): Set<String> {
        val matrix = resolution.matrix
        val persisted = loadCompletedCodesWithLegacyFallback(matrix) { id ->
            repository.getDynamicGridCompletedCodes(id)
        }
        if (!resolution.isCourseMatched) return persisted

        val approvedCodes = extractApprovedTranscriptCodes(creReport)
        if (approvedCodes.isEmpty()) return persisted

        val signature = buildTranscriptSyncSignature(approvedCodes)
        val alreadySyncedSignature = if (repository is InMemoryCampusRepository) {
            synchronized(repository.lock) {
                repository.dynamicGridSyncedTranscriptSignatureByMatrix[matrix.id]
            }
        } else {
            null
        }
        if (alreadySyncedSignature == signature) {
            return persisted
        }

        // Só aplica merge automático se a grade da matriz ainda não tiver marcações manuais
        // (evita sobrescrever escolhas manuais do usuário), gravando a assinatura para que
        // desmarcações ou "Limpar" posteriores sejam respeitados.
        val computed = if (persisted.isEmpty()) {
            computeTranscriptSyncCodesForMatrix(
                matrix = matrix,
                existingCompleted = persisted,
                approvedTranscriptCodes = approvedCodes
            )
        } else {
            persisted
        }

        if (computed != persisted && computed.isNotEmpty()) {
            repository.saveDynamicGridCompletedCodes(
                matrixId = matrix.id,
                completedCodes = computed,
                legacyIdsToClear = matrix.legacyIds
            )
        }
        markTranscriptSyncHandledForMatrix(repository, matrix.id, approvedCodes)
        return computed
    }

    fun resolveMatrixForStudent(
        courseName: String,
        registrationNumber: String,
        earliestTranscriptSemester: String? = null,
        catalogCourses: List<UfopCourseCurriculum> = emptyList(),
        campusHint: String? = null,
        preferredCurriculumVersion: String? = null
    ): DynamicMatrixResolution {
        val cleanCourse = courseName.trim()
        val matchedCatalog = if (catalogCourses.isNotEmpty() && cleanCourse.isNotEmpty()) {
            UfopCurriculumCatalog.findCourse(catalogCourses, cleanCourse, campusHint)
        } else {
            null
        }

        val (candidateMatrices, lookupCourseName) = if (matchedCatalog != null) {
            val matchedCodeUpper = matchedCatalog.code.trim().uppercase()
            val curatedMatches = curatedByCode[matchedCodeUpper]
            val byCatalogCode = if (!curatedMatches.isNullOrEmpty()) {
                curatedMatches
            } else {
                val expanded = LinkedHashMap<String, DynamicCurriculumMatrix>()
                UfopCurriculumCatalog.getCourseVersions(matchedCatalog).forEach { version ->
                    fromCourseCurriculumCached(version)?.let { matrix ->
                        expanded.putIfAbsent(matrix.id, matrix)
                    }
                }
                catalogCourses.forEach { course ->
                    if (course.code.trim().equals(matchedCodeUpper, ignoreCase = true)) {
                        UfopCurriculumCatalog.getCourseVersions(course).forEach { version ->
                            fromCourseCurriculumCached(version)?.let { matrix ->
                                expanded.putIfAbsent(matrix.id, matrix)
                            }
                        }
                    }
                }
                expanded.values.toList()
            }
            if (byCatalogCode.isEmpty()) {
                val fallbackMatch = curriculumResolveMatrixVersion(
                    matrices = listOf(defaultMatrix.toUniffi()),
                    courseName = "",
                    registrationNumber = registrationNumber,
                    earliestTranscriptSemester = earliestTranscriptSemester
                )
                return DynamicMatrixResolution(
                    matrix = defaultMatrix,
                    studentEntryTerm = fallbackMatch?.studentEntryTerm?.toDomain(),
                    isCourseMatched = false,
                    isExactVersionMatch = false,
                    note = "O detalhamento curricular de ${matchedCatalog.name} ainda está pendente no catálogo. Escolha outro curso no seletor acima para explorar."
                )
            }
            byCatalogCode to matchedCatalog.code
        } else if (cleanCourse.isEmpty() || catalogCourses.isEmpty()) {
            curatedMatrices to cleanCourse
        } else {
            buildAllMatrices(catalogCourses) to cleanCourse
        }

        val match = curriculumResolveMatrixVersion(
            matrices = candidateMatrices.map { it.toUniffi() },
            courseName = lookupCourseName,
            registrationNumber = registrationNumber,
            earliestTranscriptSemester = earliestTranscriptSemester
        )
        val resolvedMatrix = if (match != null && match.isCourseMatched) {
            candidateMatrices.firstOrNull { it.id == match.matrixId } ?: defaultMatrix
        } else {
            defaultMatrix
        }
        val cleanPreferred = preferredCurriculumVersion?.trim()?.takeIf { it.isNotEmpty() }
        val preferredMatrix = if (cleanPreferred != null && (match?.isCourseMatched == true)) {
            val preferredNum = extractCurriculumNumber(cleanPreferred)
            val preferredFormatted = formatCurriculumLabel(cleanPreferred)
            candidateMatrices.firstOrNull { candidate ->
                candidate.curriculumLabel.equals(cleanPreferred, ignoreCase = true) ||
                    candidate.curriculumLabel.equals(preferredFormatted, ignoreCase = true) ||
                    (preferredNum != null && extractCurriculumNumber(candidate.curriculumLabel) == preferredNum)
            }
        } else {
            null
        }
        val finalMatrix = preferredMatrix ?: resolvedMatrix
        val finalNote = if (preferredMatrix != null && preferredMatrix.id != resolvedMatrix.id) {
            "Currículo ${preferredMatrix.curriculumLabel} selecionado na Matriz Curricular."
        } else {
            match?.note
        }
        return DynamicMatrixResolution(
            matrix = finalMatrix,
            studentEntryTerm = match?.studentEntryTerm?.toDomain(),
            isCourseMatched = match?.isCourseMatched ?: false,
            isExactVersionMatch = if (preferredMatrix != null) true else (match?.isExactVersionMatch ?: false),
            note = finalNote
        )
    }

    private fun splitWorkloadIntoSlots(totalHours: Int): List<Int> {
        if (totalHours <= 0) return emptyList()
        val slots = mutableListOf<Int>()
        var remaining = totalHours
        while (remaining >= 60) {
            slots.add(60)
            remaining -= 60
        }
        if (remaining > 0) {
            slots.add(remaining)
        }
        return slots
    }

    private fun toRomanOrDecimal(n: Int): String = when (n) {
        1 -> "I"
        2 -> "II"
        3 -> "III"
        4 -> "IV"
        5 -> "V"
        6 -> "VI"
        7 -> "VII"
        8 -> "VIII"
        9 -> "IX"
        10 -> "X"
        11 -> "XI"
        12 -> "XII"
        13 -> "XIII"
        14 -> "XIV"
        15 -> "XV"
        16 -> "XVI"
        17 -> "XVII"
        18 -> "XVIII"
        19 -> "XIX"
        20 -> "XX"
        else -> n.toString()
    }

    private fun formatCurriculumLabel(rawVersion: String): String {
        val trimmed = rawVersion.trim()
        if (trimmed.isEmpty()) return "2026/2"
        return CURRICULUM_PAREN_REGEX.replace(trimmed) { match ->
            "· Currículo ${match.groupValues[1]}"
        }.replace(WHITESPACE_REGEX, " ").trim()
    }

    private fun buildCourseAliases(courseCode: String, courseName: String): List<String> {
        val aliases = LinkedHashSet<String>()
        if (courseCode.isNotBlank()) aliases.add(courseCode.trim())
        if (courseName.isNotBlank()) aliases.add(courseName.trim())
        val baseName = PAREN_SUFFIX_REGEX.replace(courseName, " ").replace(WHITESPACE_REGEX, " ").trim()
        if (baseName.isNotEmpty()) aliases.add(baseName)
        if (courseName.startsWith("Engenharia ", ignoreCase = true)) {
            aliases.add("eng. " + courseName.substring("Engenharia ".length).trim())
        }
        if (baseName.startsWith("Engenharia ", ignoreCase = true)) {
            aliases.add("eng. " + baseName.substring("Engenharia ".length).trim())
        }
        return aliases.toList()
    }

    fun parseSemesterTerm(raw: String?): Pair<Int, Int>? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val term = curriculumParseSemesterTerm(clean) ?: return null
        return term.year.toInt() to term.semester.toInt()
    }

    private fun normalizeLookupText(raw: String): String =
        stripDiacriticsLower(raw.trim())
            .replace("eng.", "engenharia")
            .replace(NON_ALNUM_REGEX, " ")
            .trim()
}

/**
 * Motor determinístico de cálculo de pré-requisitos, desbloqueios, remoção em cascata e resumo
 * da Grade Dinâmica interativa (delegado ao Rust Core via UniFFI).
 */
object DynamicGridEngine {

    private fun normalizeCode(raw: String): String = raw.trim().uppercase()

    fun completedHours(matrix: DynamicCurriculumMatrix, completedCodes: Set<String>): Int {
        val normalized = completedCodes.mapTo(HashSet()) { normalizeCode(it) }
        return matrix.courses
            .filter { normalizeCode(it.code) in normalized }
            .sumOf { it.workloadHours }
    }

    private fun buildEvaluationOptions(
        overrides: Map<String, DynamicCourseOverride>,
        ruleSettings: DynamicGridRuleSettings
    ): CurriculumEvaluationOptions {
        val exceptions = overrides.values
            .filter { !it.isDefault }
            .map { ov ->
                CurriculumCourseException(
                    code = normalizeCode(ov.code),
                    prerequisiteWaived = ov.prerequisiteWaived,
                    consecutivePeriodWaived = ov.consecutivePeriodWaived,
                    roleOverride = ov.roleOverride.toUniffi(),
                    countsAsPrereqWhenWaived = ov.countsAsPrereqWhenWaived
                )
            }
        return CurriculumEvaluationOptions(
            exceptions = exceptions,
            consecutivePeriodWindow = ruleSettings.effectiveConsecutiveWindow.coerceAtLeast(0).toUInt()
        )
    }

    private fun normalizedOverridesMap(
        overrides: Map<String, DynamicCourseOverride>
    ): Map<String, DynamicCourseOverride> {
        if (overrides.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, DynamicCourseOverride>(overrides.size)
        for ((k, v) in overrides) {
            val key = normalizeCode(v.code.ifBlank { k })
            if (key.isNotEmpty() && !v.isDefault) {
                map[key] = v.copy(code = key)
            }
        }
        return map
    }

    private fun effectiveRoleJvm(
        course: DynamicCourseNode,
        overrides: Map<String, DynamicCourseOverride>
    ): DynamicCourseRoleOverride {
        val explicit = overrides[normalizeCode(course.code)]?.roleOverride
        return if (explicit == null || explicit == DynamicCourseRoleOverride.MATRIX_DEFAULT) {
            if (course.isElective) DynamicCourseRoleOverride.ELECTIVE else DynamicCourseRoleOverride.MANDATORY
        } else {
            explicit
        }
    }

    private fun isCountedInGridTotals(role: DynamicCourseRoleOverride): Boolean =
        role != DynamicCourseRoleOverride.FACULTATIVE && role != DynamicCourseRoleOverride.WAIVED

    private fun satisfiedPrereqsJvm(
        matrix: DynamicCurriculumMatrix,
        completedUpper: Set<String>,
        overrides: Map<String, DynamicCourseOverride>
    ): Set<String> {
        if (overrides.isEmpty()) return completedUpper
        val satisfied = HashSet<String>(completedUpper)
        for (course in matrix.courses) {
            val codeUpper = normalizeCode(course.code)
            val ov = overrides[codeUpper]
            if (ov != null &&
                ov.roleOverride == DynamicCourseRoleOverride.WAIVED &&
                ov.countsAsPrereqWhenWaived
            ) {
                satisfied.add(codeUpper)
            }
        }
        return satisfied
    }

    private fun sanitizeCompletedSetJvm(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: Map<String, DynamicCourseOverride>
    ): Set<String> {
        val normInput = completedCodes.mapTo(HashSet()) { normalizeCode(it) }
        val valid = LinkedHashSet<String>()
        for (course in matrix.courses) {
            val codeUpper = normalizeCode(course.code)
            if (codeUpper in normInput) {
                valid.add(codeUpper)
            }
        }
        var didPrune = true
        while (didPrune) {
            didPrune = false
            val currentHours = matrix.courses
                .filter { normalizeCode(it.code) in valid }
                .sumOf { it.workloadHours }
            val satisfied = satisfiedPrereqsJvm(matrix, valid, overrides)
            for (course in matrix.courses) {
                val codeUpper = normalizeCode(course.code)
                if (codeUpper !in valid) continue
                if (overrides[codeUpper]?.prerequisiteWaived == true) continue
                val hasMissingPrereq = course.prerequisites.any { normalizeCode(it) !in satisfied }
                val hoursExcludingSelf = (currentHours - course.workloadHours).coerceAtLeast(0)
                val lacksHours = course.minHoursRequired > hoursExcludingSelf
                if (hasMissingPrereq || lacksHours) {
                    valid.remove(codeUpper)
                    didPrune = true
                }
            }
        }
        return valid
    }

    private fun orderedCodesFromSet(
        matrix: DynamicCurriculumMatrix,
        validUpper: Set<String>
    ): Set<String> {
        val ordered = LinkedHashSet<String>()
        for (course in matrix.courses) {
            if (normalizeCode(course.code) in validUpper) {
                ordered.add(course.code)
            }
        }
        return ordered
    }

    private fun earliestPendingMandatoryPeriodJvm(
        matrix: DynamicCurriculumMatrix,
        completedUpper: Set<String>,
        overrides: Map<String, DynamicCourseOverride>
    ): Int? = matrix.courses
        .filter { course ->
            course.period > 0 &&
                normalizeCode(course.code) !in completedUpper &&
                effectiveRoleJvm(course, overrides) == DynamicCourseRoleOverride.MANDATORY
        }
        .minOfOrNull { it.period }

    fun ufopDefaultWeeklyHoursLimit(courseCode: String, courseName: String): Int {
        return try {
            curriculumUfopDefaultWeeklyHoursLimit(courseCode, courseName).toInt()
        } catch (_: LinkageError) {
            ufopDefaultWeeklyHoursLimitJvm(courseCode, courseName)
        }
    }

    private fun ufopDefaultWeeklyHoursLimitJvm(courseCode: String, courseName: String): Int {
        val code = courseCode.trim().uppercase()
        val normName = courseName.trim().lowercase()
            .replace("ã", "a").replace("á", "a").replace("â", "a").replace("à", "a")
            .replace("é", "e").replace("ê", "e").replace("í", "i")
            .replace("ó", "o").replace("ô", "o").replace("õ", "o").replace("ú", "u")
            .replace("ç", "c")
            .replace("eng.", "engenharia")
        if (code == "MED" || normName.trim() == "medicina") return 34
        if (code == "AUT" ||
            code == "PRO" ||
            normName.contains("controle e automacao") ||
            (normName.contains("engenharia de producao") &&
                !normName.contains("monlevade") &&
                !normName.contains("jm"))
        ) {
            return 24
        }
        return 32
    }

    fun consecutiveWindowInfo(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: Map<String, DynamicCourseOverride> = emptyMap(),
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ): DynamicConsecutiveWindowInfo {
        val normOverrides = normalizedOverridesMap(overrides)
        return try {
            val info = curriculumConsecutiveWindowInfo(
                matrix = matrix.toUniffi(),
                completedCodes = completedCodes.toList(),
                options = buildEvaluationOptions(normOverrides, ruleSettings)
            )
            info.toDomain()
        } catch (_: LinkageError) {
            val sanitized = sanitizeCompletedSetJvm(matrix, completedCodes, normOverrides)
            val earliest = earliestPendingMandatoryPeriodJvm(matrix, sanitized, normOverrides)
            val window = ruleSettings.effectiveConsecutiveWindow
            val maxRegular = if (window <= 0) null else earliest?.plus((window - 1).coerceAtLeast(0))
            DynamicConsecutiveWindowInfo(
                earliestPendingMandatoryPeriod = earliest,
                maxRegularPeriod = maxRegular,
                windowSize = window
            )
        }
    }

    fun evaluateAll(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>
    ): Map<String, DynamicCourseEvaluation> {
        val states = try {
            curriculumEvaluateAllStatuses(matrix.toUniffi(), completedCodes.toList())
        } catch (_: LinkageError) {
            return evaluateAllWithOptionsJvm(matrix, completedCodes, emptyMap(), DynamicGridRuleSettings(showConsecutivePeriodsAlert = false))
        }
        val indexed = LinkedHashMap<String, DynamicCourseEvaluation>(states.size)
        for (state in states) {
            val key = normalizeCode(state.code)
            indexed[key] = DynamicCourseEvaluation(
                code = state.code,
                status = state.status.toDomain(),
                missingPrerequisites = state.missingPrerequisites,
                missingHours = state.missingHours.toInt()
            )
        }
        return indexed
    }

    fun evaluateAll(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: Map<String, DynamicCourseOverride>,
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ): Map<String, DynamicCourseEvaluation> {
        val normOverrides = normalizedOverridesMap(overrides)
        return try {
            val states = curriculumEvaluateAllStatusesWithOptions(
                matrix = matrix.toUniffi(),
                completedCodes = completedCodes.toList(),
                options = buildEvaluationOptions(normOverrides, ruleSettings)
            )
            val indexed = LinkedHashMap<String, DynamicCourseEvaluation>(states.size)
            for (state in states) {
                val key = normalizeCode(state.code)
                indexed[key] = state.toDomain()
            }
            indexed
        } catch (_: LinkageError) {
            evaluateAllWithOptionsJvm(matrix, completedCodes, normOverrides, ruleSettings)
        }
    }

    private fun evaluateAllWithOptionsJvm(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: Map<String, DynamicCourseOverride>,
        ruleSettings: DynamicGridRuleSettings
    ): Map<String, DynamicCourseEvaluation> {
        val sanitized = sanitizeCompletedSetJvm(matrix, completedCodes, overrides)
        val currentHours = matrix.courses
            .filter { normalizeCode(it.code) in sanitized }
            .sumOf { it.workloadHours }
        val satisfied = satisfiedPrereqsJvm(matrix, sanitized, overrides)
        val earliest = earliestPendingMandatoryPeriodJvm(matrix, sanitized, overrides)
        val window = ruleSettings.effectiveConsecutiveWindow

        val indexed = LinkedHashMap<String, DynamicCourseEvaluation>(matrix.courses.size)
        for (course in matrix.courses) {
            val codeUpper = normalizeCode(course.code)
            val ov = overrides[codeUpper]
            val role = effectiveRoleJvm(course, overrides)
            val prereqWaived = ov?.prerequisiteWaived == true
            val pcWaived = ov?.consecutivePeriodWaived == true
            val isCompleted = codeUpper in sanitized
            val missingPrereqs = course.prerequisites.filter { normalizeCode(it) !in satisfied }
            val hoursForCheck = if (isCompleted) (currentHours - course.workloadHours).coerceAtLeast(0) else currentHours
            val missingHours = (course.minHoursRequired - hoursForCheck).coerceAtLeast(0)
            val hasUnmet = missingPrereqs.isNotEmpty() || missingHours > 0
            val exceedsPc = window > 0 &&
                course.period > 0 &&
                !isCompleted &&
                role != DynamicCourseRoleOverride.WAIVED &&
                !pcWaived &&
                earliest != null &&
                course.period >= earliest + window

            val eval = when {
                isCompleted -> DynamicCourseEvaluation(
                    code = course.code,
                    status = DynamicCourseStatus.COMPLETED,
                    missingPrerequisites = missingPrereqs,
                    missingHours = missingHours,
                    unlockedByWaiver = prereqWaived && hasUnmet,
                    exceedsConsecutivePeriods = false,
                    consecutivePeriodWaived = pcWaived,
                    effectiveRole = role
                )
                role == DynamicCourseRoleOverride.WAIVED -> DynamicCourseEvaluation(
                    code = course.code,
                    status = DynamicCourseStatus.AVAILABLE,
                    missingPrerequisites = missingPrereqs,
                    missingHours = missingHours,
                    unlockedByWaiver = false,
                    exceedsConsecutivePeriods = false,
                    consecutivePeriodWaived = pcWaived,
                    effectiveRole = role
                )
                else -> DynamicCourseEvaluation(
                    code = course.code,
                    status = if (!hasUnmet || prereqWaived) DynamicCourseStatus.AVAILABLE else DynamicCourseStatus.LOCKED,
                    missingPrerequisites = missingPrereqs,
                    missingHours = missingHours,
                    unlockedByWaiver = prereqWaived && hasUnmet,
                    exceedsConsecutivePeriods = exceedsPc,
                    consecutivePeriodWaived = pcWaived,
                    effectiveRole = role
                )
            }
            indexed[codeUpper] = eval
        }
        return indexed
    }

    fun missingPrerequisites(
        matrix: DynamicCurriculumMatrix,
        courseCode: String,
        completedCodes: Set<String>
    ): List<String> {
        val cleanCode = normalizeCode(courseCode)
        return evaluateAll(matrix, completedCodes)[cleanCode]?.missingPrerequisites ?: emptyList()
    }

    fun statusOf(
        matrix: DynamicCurriculumMatrix,
        courseCode: String,
        completedCodes: Set<String>
    ): DynamicCourseStatus = try {
        curriculumCourseStatus(
            matrix = matrix.toUniffi(),
            courseCode = courseCode,
            completedCodes = completedCodes.toList()
        ).toDomain()
    } catch (_: LinkageError) {
        evaluateAll(matrix, completedCodes)[normalizeCode(courseCode)]?.status ?: DynamicCourseStatus.LOCKED
    }

    fun sanitizeCompleted(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>
    ): Set<String> = try {
        curriculumSanitizeCompleted(
            matrix = matrix.toUniffi(),
            completedCodes = completedCodes.toList()
        ).toCollection(LinkedHashSet())
    } catch (_: LinkageError) {
        orderedCodesFromSet(matrix, sanitizeCompletedSetJvm(matrix, completedCodes, emptyMap()))
    }

    fun sanitizeCompleted(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: Map<String, DynamicCourseOverride>,
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ): Set<String> {
        val normOverrides = normalizedOverridesMap(overrides)
        return try {
            curriculumSanitizeCompletedWithOptions(
                matrix = matrix.toUniffi(),
                completedCodes = completedCodes.toList(),
                options = buildEvaluationOptions(normOverrides, ruleSettings)
            ).toCollection(LinkedHashSet())
        } catch (_: LinkageError) {
            orderedCodesFromSet(matrix, sanitizeCompletedSetJvm(matrix, completedCodes, normOverrides))
        }
    }

    fun toggleCourse(
        matrix: DynamicCurriculumMatrix,
        courseCode: String,
        currentCompleted: Set<String>
    ): DynamicGridToggleResult = try {
        curriculumToggleCourse(
            matrix = matrix.toUniffi(),
            courseCode = courseCode,
            completedCodes = currentCompleted.toList()
        ).toDomain()
    } catch (_: LinkageError) {
        toggleCourseWithOptionsJvm(matrix, courseCode, currentCompleted, emptyMap())
    }

    fun toggleCourse(
        matrix: DynamicCurriculumMatrix,
        courseCode: String,
        currentCompleted: Set<String>,
        overrides: Map<String, DynamicCourseOverride>,
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ): DynamicGridToggleResult {
        val normOverrides = normalizedOverridesMap(overrides)
        return try {
            curriculumToggleCourseWithOptions(
                matrix = matrix.toUniffi(),
                courseCode = courseCode,
                completedCodes = currentCompleted.toList(),
                options = buildEvaluationOptions(normOverrides, ruleSettings)
            ).toDomain()
        } catch (_: LinkageError) {
            toggleCourseWithOptionsJvm(matrix, courseCode, currentCompleted, normOverrides)
        }
    }

    private fun toggleCourseWithOptionsJvm(
        matrix: DynamicCurriculumMatrix,
        courseCode: String,
        currentCompleted: Set<String>,
        overrides: Map<String, DynamicCourseOverride>
    ): DynamicGridToggleResult {
        val cleanCode = normalizeCode(courseCode)
        val sanitized = sanitizeCompletedSetJvm(matrix, currentCompleted, overrides)
        val course = matrix.courses.firstOrNull { normalizeCode(it.code) == cleanCode }
            ?: return DynamicGridToggleResult(
                updatedCompletedCodes = orderedCodesFromSet(matrix, sanitized),
                action = DynamicGridToggleAction.NO_CHANGE,
                affectedCode = cleanCode
            )
        val courseUpper = normalizeCode(course.code)
        if (courseUpper in sanitized) {
            val remaining = LinkedHashSet(sanitized)
            remaining.remove(courseUpper)
            val cascade = HashSet<String>()
            var didRemove = true
            while (didRemove) {
                didRemove = false
                val currentHours = matrix.courses
                    .filter { normalizeCode(it.code) in remaining }
                    .sumOf { it.workloadHours }
                val satisfied = satisfiedPrereqsJvm(matrix, remaining, overrides)
                for (candidate in matrix.courses) {
                    val candUpper = normalizeCode(candidate.code)
                    if (candUpper !in remaining || overrides[candUpper]?.prerequisiteWaived == true) continue
                    val missingPrereq = candidate.prerequisites.any { normalizeCode(it) !in satisfied }
                    val hoursExcludingSelf = (currentHours - candidate.workloadHours).coerceAtLeast(0)
                    val lacksHours = candidate.minHoursRequired > hoursExcludingSelf
                    if (missingPrereq || lacksHours) {
                        remaining.remove(candUpper)
                        cascade.add(candUpper)
                        didRemove = true
                    }
                }
            }
            val orderedCascade = matrix.courses
                .filter { normalizeCode(it.code) in cascade }
                .map { it.code }
                .sorted()
            return DynamicGridToggleResult(
                updatedCompletedCodes = orderedCodesFromSet(matrix, remaining),
                action = DynamicGridToggleAction.UNMARKED_WITH_CASCADE,
                affectedCode = course.code,
                cascadeRemovedCodes = orderedCascade
            )
        }

        val satisfied = satisfiedPrereqsJvm(matrix, sanitized, overrides)
        val missingPrereqs = course.prerequisites.filter { normalizeCode(it) !in satisfied }
        val currentHours = matrix.courses
            .filter { normalizeCode(it.code) in sanitized }
            .sumOf { it.workloadHours }
        val missingHours = (course.minHoursRequired - currentHours).coerceAtLeast(0)
        val waived = overrides[courseUpper]?.prerequisiteWaived == true

        if ((missingPrereqs.isNotEmpty() || missingHours > 0) && !waived) {
            return DynamicGridToggleResult(
                updatedCompletedCodes = orderedCodesFromSet(matrix, sanitized),
                action = DynamicGridToggleAction.BLOCKED_BY_PREREQUISITES,
                affectedCode = course.code,
                missingPrerequisites = missingPrereqs,
                missingHours = missingHours
            )
        }

        val updated = LinkedHashSet(sanitized)
        updated.add(courseUpper)
        return DynamicGridToggleResult(
            updatedCompletedCodes = orderedCodesFromSet(matrix, updated),
            action = DynamicGridToggleAction.MARKED_COMPLETED,
            affectedCode = course.code
        )
    }

    fun completePeriod(
        matrix: DynamicCurriculumMatrix,
        period: Int,
        currentCompleted: Set<String>,
        overrides: Map<String, DynamicCourseOverride> = emptyMap(),
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings()
    ): DynamicGridPeriodCompletionResult {
        val normOverrides = normalizedOverridesMap(overrides)
        val sanitizedInitial = if (normOverrides.isEmpty()) {
            sanitizeCompleted(matrix, currentCompleted)
        } else {
            sanitizeCompleted(matrix, currentCompleted, normOverrides, ruleSettings)
        }
        val periodCourses = matrix.courses.filter { it.period == period }
        if (periodCourses.isEmpty()) {
            return DynamicGridPeriodCompletionResult(
                period = period,
                updatedCompletedCodes = sanitizedInitial,
                newlyCompletedCodes = emptyList(),
                alreadyCompletedCodes = emptyList(),
                blockedCodes = emptyList()
            )
        }

        val initialNormalized = sanitizedInitial.mapTo(HashSet()) { normalizeCode(it) }
        val workingCompleted = LinkedHashSet<String>(sanitizedInitial)
        val workingNormalized = HashSet<String>(initialNormalized)
        val newlyCompletedNormalized = LinkedHashSet<String>()

        var progressed = true
        while (progressed) {
            progressed = false
            val currentHours = completedHours(matrix, workingCompleted)
            val satisfied = satisfiedPrereqsJvm(matrix, workingNormalized, normOverrides)
            for (course in periodCourses) {
                val normalizedCode = normalizeCode(course.code)
                if (normalizedCode in workingNormalized) continue
                val ov = normOverrides[normalizedCode]
                if (ov?.roleOverride == DynamicCourseRoleOverride.WAIVED) continue
                val waived = ov?.prerequisiteWaived == true
                val prereqsSatisfied = course.prerequisites.all { normalizeCode(it) in satisfied }
                val hoursSatisfied = currentHours >= course.minHoursRequired
                if (waived || (prereqsSatisfied && hoursSatisfied)) {
                    workingCompleted.add(normalizedCode)
                    workingNormalized.add(normalizedCode)
                    newlyCompletedNormalized.add(normalizedCode)
                    progressed = true
                }
            }
        }

        val alreadyCompletedCodes = periodCourses
            .filter { normalizeCode(it.code) in initialNormalized }
            .map { normalizeCode(it.code) }
        val newlyCompletedCodes = periodCourses
            .filter { normalizeCode(it.code) in newlyCompletedNormalized }
            .map { normalizeCode(it.code) }
        val blockedCodes = periodCourses
            .filter {
                val code = normalizeCode(it.code)
                code !in workingNormalized && normOverrides[code]?.roleOverride != DynamicCourseRoleOverride.WAIVED
            }
            .map { normalizeCode(it.code) }

        return DynamicGridPeriodCompletionResult(
            period = period,
            updatedCompletedCodes = workingCompleted,
            newlyCompletedCodes = newlyCompletedCodes,
            alreadyCompletedCodes = alreadyCompletedCodes,
            blockedCodes = blockedCodes
        )
    }

    fun summarize(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        alreadySanitized: Boolean = false
    ): DynamicGridSummary = try {
        curriculumSummarizeProgress(
            matrix = matrix.toUniffi(),
            completedCodes = completedCodes.toList(),
            alreadySanitized = alreadySanitized
        ).toDomain()
    } catch (_: LinkageError) {
        summarizeWithOptionsJvm(matrix, completedCodes, emptyMap(), alreadySanitized)
    }

    fun summarize(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: Map<String, DynamicCourseOverride>,
        ruleSettings: DynamicGridRuleSettings = DynamicGridRuleSettings(),
        alreadySanitized: Boolean = false
    ): DynamicGridSummary {
        val normOverrides = normalizedOverridesMap(overrides)
        return try {
            curriculumSummarizeProgressWithOptions(
                matrix = matrix.toUniffi(),
                completedCodes = completedCodes.toList(),
                options = buildEvaluationOptions(normOverrides, ruleSettings),
                alreadySanitized = alreadySanitized
            ).toDomain()
        } catch (_: LinkageError) {
            summarizeWithOptionsJvm(matrix, completedCodes, normOverrides, alreadySanitized)
        }
    }

    private fun summarizeWithOptionsJvm(
        matrix: DynamicCurriculumMatrix,
        completedCodes: Set<String>,
        overrides: Map<String, DynamicCourseOverride>,
        alreadySanitized: Boolean
    ): DynamicGridSummary {
        val validUpper = if (alreadySanitized) {
            val norm = completedCodes.mapTo(HashSet()) { normalizeCode(it) }
            matrix.courses.map { normalizeCode(it.code) }.filter { it in norm }.toSet()
        } else {
            sanitizeCompletedSetJvm(matrix, completedCodes, overrides)
        }
        var completedHours = 0
        var totalGridHours = 0
        var completedCount = 0
        var totalCount = 0
        for (course in matrix.courses) {
            val role = effectiveRoleJvm(course, overrides)
            if (!isCountedInGridTotals(role)) continue
            totalGridHours += course.workloadHours
            totalCount += 1
            if (normalizeCode(course.code) in validUpper) {
                completedHours += course.workloadHours
                completedCount += 1
            }
        }
        val pct = if (totalGridHours == 0) 0 else {
            Math.round((completedHours * 100.0) / totalGridHours.toDouble()).toInt().coerceIn(0, 100)
        }
        return DynamicGridSummary(
            completedHours = completedHours,
            totalGridHours = totalGridHours,
            completionPercent = pct,
            completedCount = completedCount,
            totalCount = totalCount
        )
    }
}

private fun DynamicSemesterTerm.toUniffi(): CurriculumSemesterTerm = CurriculumSemesterTerm(
    year = year.coerceAtLeast(0).toUInt(),
    semester = semester.coerceAtLeast(0).toUInt()
)

private fun CurriculumSemesterTerm.toDomain(): DynamicSemesterTerm = DynamicSemesterTerm(
    year = year.toInt(),
    semester = semester.toInt()
)

private fun DynamicCourseNode.toUniffi(): CurriculumCourseNode = CurriculumCourseNode(
    code = code,
    name = name,
    workloadHours = workloadHours.coerceAtLeast(0).toUInt(),
    period = period.coerceAtLeast(0).toUInt(),
    prerequisites = prerequisites,
    minHoursRequired = minHoursRequired.coerceAtLeast(0).toUInt(),
    isElective = isElective
)

private fun DynamicCurriculumMatrix.toUniffi(): CurriculumMatrixSpec = CurriculumMatrixSpec(
    id = id,
    courseName = courseName,
    curriculumLabel = curriculumLabel,
    totalPeriods = totalPeriods.coerceAtLeast(0).toUInt(),
    requiredActivitiesHours = requiredActivitiesHours.coerceAtLeast(0).toUInt(),
    totalCourseHours = totalCourseHours.coerceAtLeast(0).toUInt(),
    courses = courses.map { it.toUniffi() },
    courseCode = courseCode,
    courseAliases = courseAliases,
    effectiveFrom = effectiveFrom.toUniffi(),
    effectiveUntil = effectiveUntil?.toUniffi(),
    legacyIds = legacyIds,
    campus = campus
)

private fun CurriculumCourseStatus.toDomain(): DynamicCourseStatus = when (this) {
    CurriculumCourseStatus.COMPLETED -> DynamicCourseStatus.COMPLETED
    CurriculumCourseStatus.AVAILABLE -> DynamicCourseStatus.AVAILABLE
    CurriculumCourseStatus.LOCKED -> DynamicCourseStatus.LOCKED
}

private fun CurriculumToggleAction.toDomain(): DynamicGridToggleAction = when (this) {
    CurriculumToggleAction.MARKED_COMPLETED -> DynamicGridToggleAction.MARKED_COMPLETED
    CurriculumToggleAction.UNMARKED_WITH_CASCADE -> DynamicGridToggleAction.UNMARKED_WITH_CASCADE
    CurriculumToggleAction.BLOCKED_BY_PREREQUISITES -> DynamicGridToggleAction.BLOCKED_BY_PREREQUISITES
    CurriculumToggleAction.NO_CHANGE -> DynamicGridToggleAction.NO_CHANGE
}

private fun CurriculumToggleResult.toDomain(): DynamicGridToggleResult = DynamicGridToggleResult(
    updatedCompletedCodes = updatedCompletedCodes.toCollection(LinkedHashSet()),
    action = action.toDomain(),
    affectedCode = affectedCode,
    cascadeRemovedCodes = cascadeRemovedCodes,
    missingPrerequisites = missingPrerequisites,
    missingHours = missingHours.toInt()
)

private fun CurriculumGridSummary.toDomain(): DynamicGridSummary = DynamicGridSummary(
    completedHours = completedHours.toInt(),
    totalGridHours = totalGridHours.toInt(),
    completionPercent = completionPercent.toInt(),
    completedCount = completedCount.toInt(),
    totalCount = totalCount.toInt()
)

private fun DynamicCourseRoleOverride.toUniffi(): CurriculumCourseRoleOverride = when (this) {
    DynamicCourseRoleOverride.MATRIX_DEFAULT -> CurriculumCourseRoleOverride.MATRIX_DEFAULT
    DynamicCourseRoleOverride.MANDATORY -> CurriculumCourseRoleOverride.MANDATORY
    DynamicCourseRoleOverride.ELECTIVE -> CurriculumCourseRoleOverride.ELECTIVE
    DynamicCourseRoleOverride.FACULTATIVE -> CurriculumCourseRoleOverride.FACULTATIVE
    DynamicCourseRoleOverride.WAIVED -> CurriculumCourseRoleOverride.WAIVED
}

private fun CurriculumCourseRoleOverride.toDomain(): DynamicCourseRoleOverride = when (this) {
    CurriculumCourseRoleOverride.MATRIX_DEFAULT -> DynamicCourseRoleOverride.MATRIX_DEFAULT
    CurriculumCourseRoleOverride.MANDATORY -> DynamicCourseRoleOverride.MANDATORY
    CurriculumCourseRoleOverride.ELECTIVE -> DynamicCourseRoleOverride.ELECTIVE
    CurriculumCourseRoleOverride.FACULTATIVE -> DynamicCourseRoleOverride.FACULTATIVE
    CurriculumCourseRoleOverride.WAIVED -> DynamicCourseRoleOverride.WAIVED
}

private fun CurriculumCourseStateV2.toDomain(): DynamicCourseEvaluation = DynamicCourseEvaluation(
    code = code,
    status = status.toDomain(),
    missingPrerequisites = missingPrerequisites,
    missingHours = missingHours.toInt(),
    unlockedByWaiver = unlockedByWaiver,
    exceedsConsecutivePeriods = exceedsConsecutivePeriods,
    consecutivePeriodWaived = consecutivePeriodWaived,
    effectiveRole = effectiveRole.toDomain()
)

private fun CurriculumConsecutiveWindowInfo.toDomain(): DynamicConsecutiveWindowInfo = DynamicConsecutiveWindowInfo(
    earliestPendingMandatoryPeriod = earliestPendingMandatoryPeriod?.toInt(),
    maxRegularPeriod = maxRegularPeriod?.toInt(),
    windowSize = windowSize.toInt()
)
