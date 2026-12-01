package br.ufop.campus.core.ffi

import br.ufop.campus.core.uniffi.deriveCourseCodeFallback as rustDeriveCourseCodeFallback
import br.ufop.campus.core.uniffi.extractDepartmentAcronym as rustExtractDepartmentAcronym
import br.ufop.campus.core.uniffi.formatAcademicAssessmentTitle as rustFormatAcademicAssessmentTitle
import br.ufop.campus.core.uniffi.normalizeUfopPortugueseText as rustNormalizeUfopPortugueseText
import br.ufop.campus.core.uniffi.stripDiacriticsLower as rustStripDiacriticsLower
import java.util.concurrent.ConcurrentHashMap

private const val NORMALIZE_CACHE_MAX_SIZE = 4096
private val normalizedTextCache = ConcurrentHashMap<String, String>(512)

internal fun stripDiacriticsLower(value: String): String =
    rustStripDiacriticsLower(value)

/**
 * Normaliza textos acadêmicos da UFOP (Atestados, Históricos, nomes de cursos e disciplinas),
 * aplicando Title Case em português e restaurando acentuação, cedilhas e crases.
 */
fun normalizeUfopPortugueseText(raw: String): String {
    if (raw.isBlank()) return ""
    normalizedTextCache[raw]?.let { return it }
    val normalized = rustNormalizeUfopPortugueseText(raw)
    if (normalizedTextCache.size < NORMALIZE_CACHE_MAX_SIZE) {
        normalizedTextCache[raw] = normalized
    }
    return normalized
}

internal fun deriveCourseCodeFallback(
    explicitCode: String?,
    notes: String,
    courseId: String,
    courseName: String
): String = rustDeriveCourseCodeFallback(
    explicitCode = explicitCode,
    notes = notes,
    courseId = courseId,
    courseName = courseName
)

/**
 * Extrai apenas a sigla do departamento antes de separadores como `·`, `-` ou `/`.
 * Exemplo: `"DECOM · Ciência da Computação"` -> `"DECOM"`.
 */
fun extractDepartmentAcronym(raw: String): String =
    rustExtractDepartmentAcronym(raw)

/**
 * Formata títulos de avaliações (provas, trabalhos, listas) para exibição visual amigável.
 * Converte CAIXA ALTA importada de PDFs (ex.: "TRABALHO CIRCUITOS DIGITAIS" ->
 * "Trabalho Circuitos Digitais") mantendo siglas (EDO, P1, P2, TP1, TCC, BCC721),
 * algarismos romanos (I..XII) e partículas em minúsculo (de, da, do, em).
 */
fun formatAcademicAssessmentTitle(raw: String): String =
    rustFormatAcademicAssessmentTitle(raw)
