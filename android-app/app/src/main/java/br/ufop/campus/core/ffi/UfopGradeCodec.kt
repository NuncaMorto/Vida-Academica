package br.ufop.campus.core.ffi

import br.ufop.campus.core.uniffi.CampusException
import br.ufop.campus.core.uniffi.decodeUfopGradeQr
import br.ufop.campus.core.uniffi.encodeUfopGradeQr
import br.ufop.campus.core.uniffi.parseUfopGradePreview
import br.ufop.campus.core.uniffi.sanitizeGradeFilenameToken
import br.ufop.campus.core.uniffi.suggestedGradeFilename

data class IncomingGradePreview(
    val friendName: String,
    val courseName: String,
    val semester: String,
    val courseCount: Int,
    val slotCount: Int,
    val avatarBase64: String?,
    val rawJsonPayload: String,
    val sourceLabel: String
)

object UfopGradeCodec {
    const val FORMAT_V1 = "ufopgrade-v1"
    const val QR_PREFIX = "UFOPG1:"
    const val MAX_PAYLOAD_BYTES = 5 * 1024 * 1024

    private const val DEFAULT_SOURCE_LABEL = "Arquivo .ufopgrade"

    fun parseAndValidatePreview(
        rawText: String,
        sourceLabel: String = DEFAULT_SOURCE_LABEL
    ): Result<IncomingGradePreview> = runCatching {
        val preview = try {
            parseUfopGradePreview(rawText = rawText, sourceLabel = sourceLabel)
        } catch (err: CampusException) {
            throw IllegalArgumentException(err.message ?: "Conteúdo da grade inválido.", err)
        }
        IncomingGradePreview(
            friendName = preview.friendName,
            courseName = preview.courseName,
            semester = preview.semester,
            courseCount = preview.courseCount.toInt(),
            slotCount = preview.slotCount.toInt(),
            avatarBase64 = preview.avatarBase64,
            rawJsonPayload = preview.canonicalJson,
            sourceLabel = preview.sourceLabel
        )
    }

    fun encodeCompactQr(bundleJson: String): String = try {
        encodeUfopGradeQr(bundleJson)
    } catch (err: CampusException) {
        throw IllegalArgumentException(err.message ?: "JSON inválido para geração do QR Code.", err)
    }

    fun decodeCompactQr(qrText: String): Result<String> = runCatching {
        try {
            decodeUfopGradeQr(qrText)
        } catch (err: CampusException) {
            throw IllegalArgumentException(err.message ?: "QR Code de grade inválido.", err)
        }
    }

    fun sanitizeFilenameToken(raw: String): String = sanitizeGradeFilenameToken(raw)

    fun suggestedFilename(studentName: String): String = suggestedGradeFilename(studentName)
}
