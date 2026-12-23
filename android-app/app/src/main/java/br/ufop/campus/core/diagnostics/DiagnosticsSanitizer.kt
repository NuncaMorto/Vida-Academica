package br.ufop.campus.core.diagnostics

import java.security.MessageDigest
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale

/**
 * Sanitizador estrito de textos e stack traces para relatórios locais de diagnóstico.
 *
 * Garante que nenhum dado pessoal (e-mail, CPF, matrícula UFOP, nomes de arquivos/caminhos
 * locais ou segredos) seja gravado em disco ou incluído em envios opt-in.
 */
object DiagnosticsSanitizer {

    private const val DEFAULT_MAX_TEXT_CHARS = 400
    private const val DEFAULT_MAX_FRAMES_PER_LEVEL = 50
    private const val DEFAULT_MAX_CAUSE_DEPTH = 4
    private const val DEFAULT_MAX_STACK_CHARS = 14_000

    private val EMAIL_REGEX = Regex(
        pattern = """[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}"""
    )
    private val CPF_REGEX = Regex(
        pattern = """(?<!\d)\d{3}\.?\d{3}\.?\d{3}-?\d{2}(?!\d)"""
    )
    private val UFOP_REGISTRATION_REGEX = Regex(
        pattern = """(?<!\d)\d{2}\.[12]\.\d{4}(?!\d)"""
    )
    private val URI_REGEX = Regex(
        pattern = """(?i)(?:content|file)://[^\s'"\])},;]+"""
    )
    private val UNIX_SENSITIVE_PATH_REGEX = Regex(
        pattern = """/(?:storage|sdcard|data/user|data/data|mnt|Users|home)/[^\s'"\])},;]+"""
    )
    private val WINDOWS_PATH_REGEX = Regex(
        pattern = """[A-Za-z]:\\[^\s'"\])},;]+"""
    )
    private val SECRET_ASSIGNMENT_REGEX = Regex(
        pattern = """(?i)\b(bearer|token|password|passwd|senha|secret|apikey|api_key|authorization)\b\s*[:=]\s*[^\s,;]+"""
    )
    private val SAFE_IDENTIFIER_REGEX = Regex(
        pattern = """[^A-Za-z0-9_.:/\-]"""
    )
    private val CONTROL_CHARS_REGEX = Regex(
        pattern = """[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]"""
    )

    fun sanitizeText(
        raw: String?,
        maxChars: Int = DEFAULT_MAX_TEXT_CHARS,
        preserveNewlines: Boolean = false
    ): String {
        if (raw.isNullOrBlank()) return ""
        var cleaned = CONTROL_CHARS_REGEX.replace(raw, " ")
        cleaned = SECRET_ASSIGNMENT_REGEX.replace(cleaned) { match ->
            "${match.groupValues[1]}=[segredo]"
        }
        cleaned = EMAIL_REGEX.replace(cleaned, "[email]")
        cleaned = URI_REGEX.replace(cleaned, "[uri]")
        cleaned = UNIX_SENSITIVE_PATH_REGEX.replace(cleaned, "[caminho]")
        cleaned = WINDOWS_PATH_REGEX.replace(cleaned, "[caminho]")
        cleaned = CPF_REGEX.replace(cleaned, "[cpf]")
        cleaned = UFOP_REGISTRATION_REGEX.replace(cleaned, "[matricula]")

        cleaned = if (preserveNewlines) {
            cleaned
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .trim()
        } else {
            cleaned
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        if (maxChars > 0 && cleaned.length > maxChars) {
            val suffix = "… [truncado]"
            val cut = (maxChars - suffix.length).coerceAtLeast(16)
            return cleaned.take(cut).trimEnd() + suffix
        }
        return cleaned
    }

    fun sanitizeCodeIdentifier(raw: String, maxChars: Int = 64): String {
        val compact = SAFE_IDENTIFIER_REGEX.replace(raw.trim(), "_")
            .replace(Regex("""_+"""), "_")
            .trim('_')
        if (compact.isEmpty()) return "evento"
        return compact.take(maxChars.coerceAtLeast(8))
    }

    fun extractTopAppFrame(throwable: Throwable): String {
        val frames = throwable.stackTrace.orEmpty()
        val appFrame = frames.firstOrNull { it.className.startsWith("br.ufop.campus.") }
            ?: frames.firstOrNull()
        return appFrame?.let { frame ->
            val filePart = frame.fileName?.let { fn ->
                if (frame.lineNumber >= 0) "$fn:${frame.lineNumber}" else fn
            } ?: "Unknown"
            "${frame.className}.${frame.methodName}($filePart)"
        } ?: "sem_frame"
    }

    fun formatSanitizedStackTrace(
        throwable: Throwable,
        maxFramesPerLevel: Int = DEFAULT_MAX_FRAMES_PER_LEVEL,
        maxCauseDepth: Int = DEFAULT_MAX_CAUSE_DEPTH,
        maxTotalChars: Int = DEFAULT_MAX_STACK_CHARS
    ): String {
        val sb = StringBuilder()
        val visited = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        var current: Throwable? = throwable
        var depth = 0

        while (current != null && depth <= maxCauseDepth && visited.add(current)) {
            if (depth > 0) {
                sb.append("Caused by: ")
            }
            val typeName = current.javaClass.name
            val msg = sanitizeText(current.message, maxChars = 320, preserveNewlines = false)
            sb.append(typeName)
            if (msg.isNotEmpty()) {
                sb.append(": ").append(msg)
            }
            sb.append('\n')

            val frames = current.stackTrace.orEmpty()
            val shown = frames.take(maxFramesPerLevel)
            for (frame in shown) {
                sb.append("\tat ")
                    .append(sanitizeText(frame.toString(), maxChars = 240, preserveNewlines = false))
                    .append('\n')
                if (sb.length >= maxTotalChars) break
            }
            if (frames.size > shown.size && sb.length < maxTotalChars) {
                sb.append("\t... mais ${frames.size - shown.size} frame(s)\n")
            }
            if (sb.length >= maxTotalChars) break
            current = current.cause
            depth++
        }

        val result = sb.toString().trimEnd()
        if (result.length > maxTotalChars) {
            val suffix = "\n… [stack trace truncado]"
            val cut = (maxTotalChars - suffix.length).coerceAtLeast(256)
            return result.take(cut).trimEnd() + suffix
        }
        return result
    }

    fun computeFingerprint(exceptionType: String, topFrame: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${exceptionType.trim()}|${topFrame.trim()}".toByteArray(Charsets.UTF_8))
        return digest.take(6).joinToString("") { byte ->
            String.format(Locale.US, "%02x", byte)
        }
    }
}
