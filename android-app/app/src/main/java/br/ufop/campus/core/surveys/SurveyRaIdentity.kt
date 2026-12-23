package br.ufop.campus.core.surveys

import java.security.MessageDigest

/**
 * Normalização e derivação anônima do RA UFOP para Pesquisas da Comunidade.
 *
 * O RA original (ex.: "26.1.4018") nunca sai do aparelho: apenas o digest SHA-256
 * com prefixo de domínio ("vida-academica:ra:v1:") é enviado ao Worker, que aplica
 * uma segunda camada HMAC-SHA256 por pesquisa com chave secreta no servidor.
 */
object SurveyRaIdentity {
    private const val HASH_PREFIX = "vida-academica:ra:v1:"
    private val UFOP_RA_REGEX = Regex("""^\d{2}\.[12]\.\d{4}$""")

    fun normalizeRa(raw: String): String? {
        val trimmed = raw.trim()
        return trimmed.takeIf { UFOP_RA_REGEX.matches(it) }
    }

    fun isValidRa(raw: String): Boolean = normalizeRa(raw) != null

    fun computeClientRaHash(rawRa: String): String? {
        val normalized = normalizeRa(rawRa) ?: return null
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest((HASH_PREFIX + normalized).toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        for (byte in bytes) {
            val unsigned = byte.toInt() and 0xFF
            if (unsigned < 16) sb.append('0')
            sb.append(unsigned.toString(16))
        }
        return sb.toString()
    }
}
