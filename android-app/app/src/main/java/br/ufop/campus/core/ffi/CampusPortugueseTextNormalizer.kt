package br.ufop.campus.core.ffi

import br.ufop.campus.core.uniffi.deriveCourseCodeFallback as rustDeriveCourseCodeFallback
import br.ufop.campus.core.uniffi.extractDepartmentAcronym as rustExtractDepartmentAcronym
import br.ufop.campus.core.uniffi.formatAcademicAssessmentTitle as rustFormatAcademicAssessmentTitle
import br.ufop.campus.core.uniffi.normalizeUfopPortugueseText as rustNormalizeUfopPortugueseText
import br.ufop.campus.core.uniffi.stripDiacriticsLower as rustStripDiacriticsLower
import java.util.concurrent.ConcurrentHashMap

private const val NORMALIZE_CACHE_MAX_SIZE = 4096
private val normalizedTextCache = ConcurrentHashMap<String, String>(512)
private val WHITESPACE_SPLIT_REGEX = Regex("""\s+""")

private val EXTRA_PRESERVED_ACRONYMS: Set<String> = setOf(
    "AB", "CD", "EF", "QA", "BD", "UI", "UX", "ML", "DL",
    "CG", "RC", "RH", "CI",
    "TCC", "EAD", "POO", "PID", "CLP", "PLC", "CAD", "CAM", "CNC",
    "API", "SQL", "HTTP", "HTTPS", "JSON", "HTML", "CSS", "XML", "PDF", "JWT",
    "SSH", "TCP", "UDP", "DNS", "CLI", "SDK", "FFI", "JVM", "CPU", "GPU", "RAM", "ROM",
    "LED", "IOT", "NLP", "LLM", "RU", "ENEM", "SISU", "ABNT", "NBR", "ISO",
    "IEEE", "ACM", "DNA", "RNA", "ATP", "SUS", "OMS", "ONU", "OAB", "CREA",
    "BCC", "UFOP", "ICEB", "ICEA", "ICHS", "ICSA", "NTI", "CGTI",
    "PROGRAD", "PROPP", "PROEX", "PRACE",
    "DECOM", "DECAT", "DEFIS", "DEMAT", "DEQUI", "DEPRO", "DECIV", "DEMEC",
    "DEGEO", "DEMIN", "DEMET", "DEAMB", "DEELT", "DECEA", "DECSI", "DEENP"
)

private val AMBIGUOUS_PRESERVED_ACRONYMS: Set<String> = setOf(
    "IA", "TI", "SI", "AI", "ES", "LP", "SD", "IC", "DOU", "SO", "SUB", "PET"
)

private val NORMALIZER_NON_COURSE_CODE_PREFIXES: Set<String> = setOf(
    "CEP", "CPF", "CNPJ", "UFOP", "ICEB", "ICEA", "ICHS", "ICSA",
    "MEC", "SISU", "ENEM", "SALA", "BLOC", "BLOCO", "LAB"
)

private val PORTUGUESE_LOWERCASE_PARTICLES: Set<String> = setOf(
    "A", "O", "E", "AS", "OS", "AO", "AOS", "DE", "DA", "DO", "DAS", "DOS",
    "EM", "NA", "NO", "NAS", "NOS", "OU", "UM", "UMA", "SE", "COM", "POR",
    "PARA", "PELA", "PELO", "SOB", "SEM"
)

private val TITLE_ABBREVIATION_PREFIXES: Set<String> = setOf(
    "prof", "profa", "dr", "dra", "sr", "sra", "eng", "me", "msc", "phd"
)

internal fun stripDiacriticsLower(value: String): String =
    rustStripDiacriticsLower(value)

/**
 * Normaliza textos acadêmicos da UFOP (Atestados, Históricos, nomes de cursos e disciplinas),
 * aplicando Title Case em português e restaurando acentuação, cedilhas e crases, preservando
 * siglas conhecidas (ex.: `AB`, `QA`, `TCC`, `II`, `BCC`, `DECOM`) e siglas curtas em caixa alta
 * digitadas pelo estudante em textos com capitalização mista.
 */
fun normalizeUfopPortugueseText(raw: String): String {
    if (raw.isBlank()) return ""
    normalizedTextCache[raw]?.let { return it }
    val rustNormalized = rustNormalizeUfopPortugueseText(raw)
    val normalized = restorePreservedAcronyms(raw = raw, normalized = rustNormalized)
    if (normalizedTextCache.size < NORMALIZE_CACHE_MAX_SIZE) {
        normalizedTextCache[raw] = normalized
    }
    return normalized
}

private fun hasMixedCaseProseContext(rawTokens: List<String>): Boolean {
    return rawTokens.any { token ->
        val core = extractAlnumCore(token) ?: return@any false
        val hasLower = core.any { it.isLowerCase() }
        if (!hasLower) return@any false
        if (core.any { it.isDigit() }) return@any false
        val asciiLower = rustStripDiacriticsLower(core)
        val isAbbrev = token.contains('.') && asciiLower in TITLE_ABBREVIATION_PREFIXES
        !isAbbrev && core.length >= 2
    }
}

private fun extractAlnumCore(token: String): String? {
    val first = token.indexOfFirst { it.isLetterOrDigit() }
    if (first < 0) return null
    val last = token.indexOfLast { it.isLetterOrDigit() }
    return token.substring(first, last + 1)
}

private fun isAsciiUpperAcronymCore(core: String): Boolean =
    core.length in 2..5 && core.all { it in 'A'..'Z' }

private fun isAllCapsText(value: String): Boolean {
    var hasLetter = false
    for (ch in value) {
        if (ch.isLetter()) {
            hasLetter = true
            if (ch.isLowerCase()) return false
        }
    }
    return hasLetter
}

private fun isExcludedNonCourseCode(code: String): Boolean {
    val prefix = code.trim().uppercase().takeWhile { it in 'A'..'Z' }
    return prefix in NORMALIZER_NON_COURSE_CODE_PREFIXES
}

private fun restoreAcronymsInSubTokens(
    rawToken: String,
    normalizedToken: String,
    preserveUserShortUpper: Boolean,
    rawIsAllCaps: Boolean
): String {
    if (rawToken == normalizedToken) return normalizedToken
    val delimiterRegex = Regex("""[-/]""")
    val rawParts = rawToken.split(delimiterRegex)
    val normParts = normalizedToken.split(delimiterRegex)
    if (rawParts.size != normParts.size) {
        return restoreSingleTokenAcronym(rawToken, normalizedToken, preserveUserShortUpper, rawIsAllCaps)
    }
    if (rawParts.size == 1) {
        return restoreSingleTokenAcronym(rawToken, normalizedToken, preserveUserShortUpper, rawIsAllCaps)
    }
    val delimiters = delimiterRegex.findAll(normalizedToken).map { it.value }.toList()
    val sb = StringBuilder(normalizedToken.length)
    for (i in normParts.indices) {
        if (i > 0) sb.append(delimiters[i - 1])
        sb.append(restoreSingleTokenAcronym(rawParts[i], normParts[i], preserveUserShortUpper, rawIsAllCaps))
    }
    return sb.toString()
}

private fun restoreSingleTokenAcronym(
    rawToken: String,
    normalizedToken: String,
    preserveUserShortUpper: Boolean,
    rawIsAllCaps: Boolean
): String {
    val normFirst = normalizedToken.indexOfFirst { it.isLetterOrDigit() }
    if (normFirst < 0) return normalizedToken
    val normLast = normalizedToken.indexOfLast { it.isLetterOrDigit() }
    val normPrefix = normalizedToken.substring(0, normFirst)
    val normCore = normalizedToken.substring(normFirst, normLast + 1)
    val normSuffix = normalizedToken.substring(normLast + 1)

    val normCoreUpper = normCore.uppercase()
    if (normCoreUpper in EXTRA_PRESERVED_ACRONYMS && normCore != normCoreUpper) {
        return "$normPrefix$normCoreUpper$normSuffix"
    }

    val rawCore = extractAlnumCore(rawToken)
    if (normCoreUpper in AMBIGUOUS_PRESERVED_ACRONYMS &&
        (rawIsAllCaps || (rawCore != null && isAllCapsText(rawCore)))
    ) {
        if (normCore != normCoreUpper) {
            return "$normPrefix$normCoreUpper$normSuffix"
        }
        return normalizedToken
    }

    if (preserveUserShortUpper) {
        if (rawCore != null &&
            isAsciiUpperAcronymCore(rawCore) &&
            rawCore !in PORTUGUESE_LOWERCASE_PARTICLES &&
            normCore.equals(rawCore, ignoreCase = true)
        ) {
            return "$normPrefix$rawCore$normSuffix"
        }
    }
    return normalizedToken
}

private fun restorePreservedAcronyms(raw: String, normalized: String): String {
    val rawTokens = raw.trim().split(WHITESPACE_SPLIT_REGEX).filter { it.isNotEmpty() }
    val normTokens = normalized.trim().split(WHITESPACE_SPLIT_REGEX).filter { it.isNotEmpty() }
    if (rawTokens.size != normTokens.size || normTokens.isEmpty()) {
        return normalized
    }
    val preserveUserShortUpper = hasMixedCaseProseContext(rawTokens)
    val rawIsAllCaps = isAllCapsText(raw)
    var changed = false
    val result = ArrayList<String>(normTokens.size)
    for (i in normTokens.indices) {
        val updated = restoreAcronymsInSubTokens(
            rawToken = rawTokens[i],
            normalizedToken = normTokens[i],
            preserveUserShortUpper = preserveUserShortUpper,
            rawIsAllCaps = rawIsAllCaps
        )
        if (updated != normTokens[i]) changed = true
        result.add(updated)
    }
    return if (changed) result.joinToString(" ") else normalized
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
private val LEADING_UFOP_CODE_REGEX = Regex("""^([A-Z]{2,4}\d{3,4}[A-Z]?)\s*[-–—·:|]\s*(.+)$""", RegexOption.IGNORE_CASE)

/**
 * Remove prefixo redundante de código de disciplina do título (ex.: `"BCC704 - Algoritmos"` -> `"Algoritmos"`)
 * quando o código já está sendo exibido em badge/pílula dedicada.
 */
fun stripLeadingCourseCodePrefix(courseName: String, courseCode: String = ""): String {
    val trimmed = courseName.trim()
    if (trimmed.isEmpty()) return trimmed
    val cleanCode = courseCode.trim()
    if (cleanCode.isNotEmpty() && !isExcludedNonCourseCode(cleanCode)) {
        val exactPattern = Regex(
            """^${Regex.escape(cleanCode)}\s*[-–—·:|]\s*(.+)$""",
            RegexOption.IGNORE_CASE
        )
        exactPattern.matchEntire(trimmed)?.let { match ->
            val rest = match.groupValues[1].trim()
            if (rest.isNotEmpty()) return rest
        }
    }
    LEADING_UFOP_CODE_REGEX.matchEntire(trimmed)?.let { match ->
        val detectedCode = match.groupValues[1].trim()
        val rest = match.groupValues[2].trim()
        if (!isExcludedNonCourseCode(detectedCode) &&
            rest.isNotEmpty() &&
            (cleanCode.isEmpty() || detectedCode.equals(cleanCode, ignoreCase = true))
        ) {
            return rest
        }
    }
    return trimmed
}

/**
 * Extrai o código UFOP inicial de um título no formato `"BCC704 - Nome"` caso não tenha sido informado separado.
 */
fun extractLeadingCourseCode(courseName: String): String {
    val trimmed = courseName.trim()
    val detected = LEADING_UFOP_CODE_REGEX.matchEntire(trimmed)
        ?.groupValues
        ?.getOrNull(1)
        ?.trim()
        .orEmpty()
    if (detected.isEmpty() || isExcludedNonCourseCode(detected)) return ""
    return detected.uppercase()
}

fun formatAcademicAssessmentTitle(raw: String): String {
    if (raw.isBlank()) return ""
    val rustFormatted = rustFormatAcademicAssessmentTitle(raw)
    return restorePreservedAcronyms(raw = raw, normalized = rustFormatted)
}
