package br.ufop.campus.ui.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import br.ufop.campus.BuildConfig
import br.ufop.campus.core.diagnostics.CrashDiagnosticsStore
import br.ufop.campus.core.diagnostics.CrashReportRecord
import br.ufop.campus.core.diagnostics.DiagnosticsSanitizer
import br.ufop.campus.core.security.CampusCryptoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.GeneralSecurityException
import java.util.UUID

/**
 * Envio de feedback com prints de tela via HTTPS multipart/form-data em segundo plano.
 *
 * Nenhum compositor de e-mail é aberto e o destinatário NUNCA é exibido na interface,
 * em mensagens de status ou em erros.
 */

private val FEEDBACK_APP_VERSION: String
    get() = BuildConfig.VERSION_NAME
private const val MAX_SCREENSHOTS = 3
private const val MAX_SCREENSHOT_SIDE_PX = 1280
private const val SCREENSHOT_JPEG_QUALITY = 75
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 25_000

internal const val FEEDBACK_MAX_SCREENSHOTS = MAX_SCREENSHOTS
internal const val DIAGNOSTIC_LOG_FILENAME = "diagnostico_erro.txt"

private fun feedbackEndpoint(): String = BuildConfig.FEEDBACK_ENDPOINT.trim()

fun isFeedbackEndpointConfigured(): Boolean = feedbackEndpoint().isNotBlank()

data class FeedbackSendResult(
    val sentImmediately: Boolean,
    val queuedOffline: Boolean,
    val statusMessage: String
) {
    val isError: Boolean get() = !sentImmediately && !queuedOffline
}

internal fun resolveFeedbackAppVersionField(includeAppVersion: Boolean): String =
    if (includeAppVersion) FEEDBACK_APP_VERSION else "Omitida"

internal fun resolveFeedbackUserAgent(includeAppVersion: Boolean): String =
    if (includeAppVersion) "VidaAcademica-Android/$FEEDBACK_APP_VERSION" else "VidaAcademica-Android"

internal class FeedbackPayload(
    val category: String,
    val message: String,
    val senderName: String,
    val campusLabel: String,
    val device: String,
    val screenshots: List<ByteArray>,
    val subjectOverride: String? = null,
    val technicalSummary: String? = null,
    val technicalLogFilename: String? = null,
    val technicalLogText: String? = null,
    val includeAppVersion: Boolean = true
)

internal sealed interface QueuedPayloadReadResult {
    data class Loaded(val payload: FeedbackPayload) : QueuedPayloadReadResult
    data object PermanentlyCorrupt : QueuedPayloadReadResult
    data object TransientFailure : QueuedPayloadReadResult
}

private fun queueDir(context: Context): File =
    File(context.filesDir, "feedback_queue").apply { if (!exists()) mkdirs() }

/** Reduz o print para no máximo 1280px no maior lado e comprime em JPEG 75%. */
internal fun compressScreenshotToJpeg(context: Context, uri: Uri): ByteArray? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxDim <= 0) return null
        var sampleSize = 1
        while ((maxDim / sampleSize) > MAX_SCREENSHOT_SIDE_PX) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, SCREENSHOT_JPEG_QUALITY, out)
        bitmap.recycle()
        out.toByteArray()
    } catch (_: Throwable) {
        null
    }
}

private fun deviceDescription(): String = runCatching {
    val manufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: "Android"
    val model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Device"
    val release = Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "?"
    "$manufacturer $model (Android $release)"
}.getOrDefault("Dispositivo Android")

internal fun buildMultipartBody(payload: FeedbackPayload, boundary: String): ByteArray {
    val out = ByteArrayOutputStream()
    fun writeText(text: String) = out.write(text.toByteArray(Charsets.UTF_8))
    fun field(name: String, value: String) {
        writeText("--$boundary\r\n")
        writeText("Content-Disposition: form-data; name=\"$name\"\r\n")
        writeText("Content-Type: text/plain; charset=UTF-8\r\n\r\n")
        writeText(value)
        writeText("\r\n")
    }

    val subject = payload.subjectOverride?.takeIf { it.isNotBlank() }
        ?: "[Vida Acadêmica] Feedback: ${payload.category}"
    field("_subject", subject)
    field("_captcha", "false")
    field("_template", "table")
    field("categoria", payload.category)
    field("mensagem", payload.message)
    field("remetente", payload.senderName.ifBlank { "Anônimo" })
    field("versao_app", resolveFeedbackAppVersionField(payload.includeAppVersion))
    field("dispositivo", payload.device)
    field("campus", payload.campusLabel)

    val summaryField = payload.technicalSummary?.takeIf { it.isNotBlank() }
        ?: payload.technicalLogText?.takeIf { it.isNotBlank() }?.let { raw ->
            DiagnosticsSanitizer.sanitizeText(raw, maxChars = 700, preserveNewlines = true)
        }
    if (!summaryField.isNullOrBlank()) {
        field("resumo_tecnico", summaryField)
    }

    val attachedScreenshots = payload.screenshots.take(MAX_SCREENSHOTS)
    attachedScreenshots.forEachIndexed { index, bytes ->
        val fieldName = if (index == 0) "attachment" else "attachment${index + 1}"
        writeText("--$boundary\r\n")
        writeText("Content-Disposition: form-data; name=\"$fieldName\"; filename=\"print_${index + 1}.jpg\"\r\n")
        writeText("Content-Type: image/jpeg\r\n\r\n")
        out.write(bytes)
        writeText("\r\n")
    }

    val logText = payload.technicalLogText?.takeIf { it.isNotBlank() }
    if (logText != null) {
        val logFieldName = if (attachedScreenshots.isEmpty()) {
            "attachment"
        } else {
            "attachment${attachedScreenshots.size + 1}"
        }
        val safeFilename = payload.technicalLogFilename
            ?.takeIf { it.isNotBlank() }
            ?: DIAGNOSTIC_LOG_FILENAME
        writeText("--$boundary\r\n")
        writeText("Content-Disposition: form-data; name=\"$logFieldName\"; filename=\"$safeFilename\"\r\n")
        writeText("Content-Type: text/plain; charset=UTF-8\r\n\r\n")
        out.write(logText.toByteArray(Charsets.UTF_8))
        writeText("\r\n")
    }

    writeText("--$boundary--\r\n")
    return out.toByteArray()
}

/** Retorna true se o servidor aceitou o envio; lança IOException em falhas de rede/servidor. */
private fun postPayload(payload: FeedbackPayload) {
    val endpoint = feedbackEndpoint()
    if (endpoint.isBlank()) {
        throw IOException("Envio de feedback não configurado nesta compilação.")
    }
    val boundary = "----VidaAcademica${UUID.randomUUID().toString().replace("-", "")}"
    val body = buildMultipartBody(payload, boundary)
    val connection = (URL(endpoint).openConnection() as HttpURLConnection)
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.doOutput = true
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", resolveFeedbackUserAgent(payload.includeAppVersion))
        connection.setRequestProperty("Origin", "https://nuncamorto.github.io")
        connection.setRequestProperty("Referer", "https://nuncamorto.github.io/Vida-Academica/")
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }

        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val responseText = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
        if (code !in 200..299) {
            throw IOException("Servidor de feedback indisponível (HTTP $code).")
        }
        if (responseText.contains("\"success\":\"false\"", ignoreCase = true) ||
            responseText.contains("\"success\":false", ignoreCase = true)
        ) {
            throw IOException("Servidor de feedback recusou o envio.")
        }
    } finally {
        connection.disconnect()
    }
}

private fun enqueuePayload(context: Context, payload: FeedbackPayload): Boolean =
    enqueuePayloadToDir(queueDir(context), payload)

internal fun enqueuePayloadToDir(queueRoot: File, payload: FeedbackPayload): Boolean {
    return try {
        if (!queueRoot.exists()) queueRoot.mkdirs()
        val dir = File(queueRoot, "fb_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}")
        dir.mkdirs()
        val hasLog = !payload.technicalLogText.isNullOrBlank()
        val meta = JSONObject()
            .put("category", payload.category)
            .put("message", payload.message)
            .put("sender", payload.senderName)
            .put("campus", payload.campusLabel)
            .put("device", payload.device)
            .put("screenshots", payload.screenshots.size)
            .put("hasTechnicalLog", hasLog)
            .put("includeAppVersion", payload.includeAppVersion)
        payload.subjectOverride?.takeIf { it.isNotBlank() }?.let { meta.put("subjectOverride", it) }
        payload.technicalSummary?.takeIf { it.isNotBlank() }?.let { meta.put("technicalSummary", it) }
        payload.technicalLogFilename?.takeIf { it.isNotBlank() }?.let { meta.put("technicalLogFilename", it) }

        payload.screenshots.forEachIndexed { index, bytes ->
            File(dir, "img$index.jpg").writeBytes(CampusCryptoEngine.encryptBytes(bytes))
        }
        if (hasLog) {
            File(dir, "log.txt").writeBytes(
                CampusCryptoEngine.encryptBytes(payload.technicalLogText!!.toByteArray(Charsets.UTF_8))
            )
        }
        File(dir, "meta.json").writeBytes(
            CampusCryptoEngine.encryptBytes(meta.toString().toByteArray(Charsets.UTF_8))
        )
        true
    } catch (_: Throwable) {
        false
    }
}

internal fun readQueuedPayload(dir: File): QueuedPayloadReadResult {
    val metaFile = File(dir, "meta.json")
    if (!metaFile.exists() || !metaFile.isFile || metaFile.length() == 0L) {
        return QueuedPayloadReadResult.PermanentlyCorrupt
    }

    val rawMetaBytes = try {
        metaFile.readBytes()
    } catch (_: IOException) {
        return QueuedPayloadReadResult.TransientFailure
    } catch (_: SecurityException) {
        return QueuedPayloadReadResult.TransientFailure
    } catch (_: Throwable) {
        return QueuedPayloadReadResult.TransientFailure
    }

    val decryptedMetaBytes = try {
        CampusCryptoEngine.decryptBytesIfNeeded(rawMetaBytes)
    } catch (_: SecurityException) {
        return QueuedPayloadReadResult.TransientFailure
    } catch (_: GeneralSecurityException) {
        return QueuedPayloadReadResult.TransientFailure
    } catch (_: Throwable) {
        return QueuedPayloadReadResult.TransientFailure
    }

    val meta = try {
        JSONObject(decryptedMetaBytes.toString(Charsets.UTF_8))
    } catch (_: JSONException) {
        return QueuedPayloadReadResult.PermanentlyCorrupt
    } catch (_: Throwable) {
        return QueuedPayloadReadResult.PermanentlyCorrupt
    }

    val count = meta.optInt("screenshots", 0).coerceIn(0, MAX_SCREENSHOTS)
    val shots = mutableListOf<ByteArray>()
    for (index in 0 until count) {
        val shotFile = File(dir, "img$index.jpg")
        if (!shotFile.exists() || !shotFile.isFile) continue
        val rawShot = try {
            shotFile.readBytes()
        } catch (_: Throwable) {
            return QueuedPayloadReadResult.TransientFailure
        }
        val decryptedShot = try {
            CampusCryptoEngine.decryptBytesIfNeeded(rawShot)
        } catch (_: SecurityException) {
            return QueuedPayloadReadResult.TransientFailure
        } catch (_: GeneralSecurityException) {
            return QueuedPayloadReadResult.TransientFailure
        } catch (_: Throwable) {
            return QueuedPayloadReadResult.TransientFailure
        }
        shots.add(decryptedShot)
    }

    var technicalLogText: String? = null
    if (meta.optBoolean("hasTechnicalLog", false)) {
        val logFile = File(dir, "log.txt")
        if (logFile.exists() && logFile.isFile) {
            val rawLog = try {
                logFile.readBytes()
            } catch (_: Throwable) {
                return QueuedPayloadReadResult.TransientFailure
            }
            val decryptedLog = try {
                CampusCryptoEngine.decryptBytesIfNeeded(rawLog)
            } catch (_: SecurityException) {
                return QueuedPayloadReadResult.TransientFailure
            } catch (_: GeneralSecurityException) {
                return QueuedPayloadReadResult.TransientFailure
            } catch (_: Throwable) {
                return QueuedPayloadReadResult.TransientFailure
            }
            technicalLogText = decryptedLog.toString(Charsets.UTF_8)
        }
    }

    return QueuedPayloadReadResult.Loaded(
        FeedbackPayload(
            category = meta.optString("category", "Outro"),
            message = meta.optString("message"),
            senderName = meta.optString("sender"),
            campusLabel = meta.optString("campus"),
            device = meta.optString("device", deviceDescription()),
            screenshots = shots,
            subjectOverride = meta.optString("subjectOverride").takeIf { it.isNotBlank() },
            technicalSummary = meta.optString("technicalSummary").takeIf { it.isNotBlank() },
            technicalLogFilename = meta.optString("technicalLogFilename").takeIf { it.isNotBlank() },
            technicalLogText = technicalLogText,
            includeAppVersion = meta.optBoolean("includeAppVersion", true)
        )
    )
}

fun getPendingFeedbackCount(context: Context): Int {
    val dirs = File(context.filesDir, "feedback_queue").listFiles() ?: return 0
    return dirs.count { it.isDirectory && File(it, "meta.json").exists() }
}

/** Envia o feedback (com até 3 prints comprimidos e log técnico opcional). Em caso de falha de rede, enfileira localmente. */
suspend fun sendFeedback(
    context: Context,
    category: String,
    message: String,
    senderName: String,
    campusLabel: String,
    screenshotUris: List<Uri>,
    includeRecentDiagnosticLog: Boolean = false,
    includeAppVersion: Boolean = true
): FeedbackSendResult = withContext(Dispatchers.IO) {
    if (feedbackEndpoint().isBlank()) {
        return@withContext FeedbackSendResult(
            sentImmediately = false,
            queuedOffline = false,
            statusMessage = "Envio de feedback não configurado nesta compilação."
        )
    }
    val appContext = context.applicationContext
    val screenshots = screenshotUris.take(MAX_SCREENSHOTS).mapNotNull {
        compressScreenshotToJpeg(appContext, it)
    }
    val recentDiagnosticLog = if (includeRecentDiagnosticLog) {
        CrashDiagnosticsStore.buildRecentDiagnosticsBundleText(appContext)
    } else {
        null
    }
    val payload = FeedbackPayload(
        category = category,
        message = message.trim(),
        senderName = senderName.trim(),
        campusLabel = campusLabel,
        device = deviceDescription(),
        screenshots = screenshots,
        technicalLogFilename = if (recentDiagnosticLog != null) DIAGNOSTIC_LOG_FILENAME else null,
        technicalLogText = recentDiagnosticLog,
        includeAppVersion = includeAppVersion
    )
    try {
        postPayload(payload)
        FeedbackSendResult(
            sentImmediately = true,
            queuedOffline = false,
            statusMessage = "Feedback enviado! Obrigado por ajudar a melhorar o app."
        )
    } catch (_: Throwable) {
        if (enqueuePayload(appContext, payload)) {
            FeedbackSendResult(
                sentImmediately = false,
                queuedOffline = true,
                statusMessage = "Sem conexão agora. Feedback salvo no aparelho e pode ser reenviado depois em \"Reenviar pendentes\"."
            )
        } else {
            FeedbackSendResult(
                sentImmediately = false,
                queuedOffline = false,
                statusMessage = "Não foi possível enviar nem salvar o feedback. Tente novamente."
            )
        }
    }
}

/**
 * Envia relatório de crash/erro sanitizado para o mesmo canal do Feedback (com fila offline se sem rede).
 */
suspend fun sendCrashReport(
    context: Context,
    report: CrashReportRecord,
    userNotes: String,
    senderName: String,
    campusLabel: String
): FeedbackSendResult = withContext(Dispatchers.IO) {
    if (feedbackEndpoint().isBlank()) {
        return@withContext FeedbackSendResult(
            sentImmediately = false,
            queuedOffline = false,
            statusMessage = "Envio direto não configurado nesta compilação. Você pode copiar os detalhes técnicos."
        )
    }
    val appContext = context.applicationContext
    val cleanNotes = DiagnosticsSanitizer.sanitizeText(
        userNotes,
        maxChars = 1_200,
        preserveNewlines = true
    )
    val shortException = report.exceptionType.substringAfterLast('.').ifBlank { "Erro" }
    val summaryForBody = report.shortSummaryForEmail()
    val technicalReportText = report.toTechnicalReportText(userNotes = cleanNotes)
    val messageBody = buildString {
        if (cleanNotes.isNotBlank()) {
            appendLine("Relato do usuário:")
            appendLine(cleanNotes)
            appendLine()
        }
        appendLine("Resumo automático:")
        appendLine(summaryForBody)
        val firstLines = report.stackTrace.lineSequence().take(8).joinToString("\n")
        if (firstLines.isNotBlank()) {
            appendLine()
            appendLine("Trecho inicial do stack trace:")
            append(firstLines)
        }
    }.trim()

    val payload = FeedbackPayload(
        category = "Relatório de Erro / Crash",
        message = messageBody,
        senderName = senderName.trim(),
        campusLabel = campusLabel.ifBlank { "Não informado" },
        device = report.device.ifBlank { deviceDescription() },
        screenshots = emptyList(),
        subjectOverride = "[Vida Acadêmica] Relatório de Erro: $shortException",
        technicalSummary = summaryForBody,
        technicalLogFilename = DIAGNOSTIC_LOG_FILENAME,
        technicalLogText = technicalReportText
    )

    try {
        postPayload(payload)
        FeedbackSendResult(
            sentImmediately = true,
            queuedOffline = false,
            statusMessage = "Relatório de erro enviado! Obrigado por ajudar a corrigir o problema."
        )
    } catch (_: Throwable) {
        if (enqueuePayload(appContext, payload)) {
            FeedbackSendResult(
                sentImmediately = false,
                queuedOffline = true,
                statusMessage = "Sem conexão agora. Relatório salvo na fila offline e pode ser reenviado em Perfil → Feedback & Suporte."
            )
        } else {
            FeedbackSendResult(
                sentImmediately = false,
                queuedOffline = false,
                statusMessage = "Não foi possível enviar nem salvar o relatório agora. Tente copiar os detalhes técnicos."
            )
        }
    }
}

/**
 * Envia diagnóstico sanitizado quando o app abre na tela de recuperação de persistência.
 */
suspend fun sendPersistenceErrorReport(
    context: Context,
    reason: String?,
    quarantinedFiles: List<String>,
    userNotes: String = ""
): FeedbackSendResult {
    val cleanReason = DiagnosticsSanitizer.sanitizeText(
        reason ?: "Falha ao descriptografar ou decodificar dados locais na inicialização.",
        maxChars = 320
    )
    val safeQuarantined = quarantinedFiles.map { fileName ->
        DiagnosticsSanitizer.sanitizeCodeIdentifier(fileName.substringAfterLast('/').substringAfterLast('\\'), 64)
    }
    val recentBundle = withContext(Dispatchers.IO) {
        CrashDiagnosticsStore.buildRecentDiagnosticsBundleText(context)
    }
    val traceBody = buildString {
        appendLine("Tela: PersistenceRecoveryScreen")
        appendLine("Motivo: $cleanReason")
        if (safeQuarantined.isNotEmpty()) {
            appendLine("Arquivos em quarentena: ${safeQuarantined.joinToString(", ")}")
        }
        if (!recentBundle.isNullOrBlank()) {
            appendLine()
            appendLine(recentBundle)
        }
    }.trim()

    val syntheticReport = CrashReportRecord(
        id = "persist_${System.currentTimeMillis()}",
        occurredAtEpochMs = System.currentTimeMillis(),
        kind = br.ufop.campus.core.diagnostics.CrashKind.NON_FATAL,
        exceptionType = "PersistenceLoadError",
        summary = cleanReason,
        threadName = "startup_persistence",
        stackTrace = traceBody,
        breadcrumbs = CrashDiagnosticsStore.snapshotBreadcrumbs(),
        appVersion = FEEDBACK_APP_VERSION,
        versionCode = runCatching { BuildConfig.VERSION_CODE }.getOrDefault(0),
        device = deviceDescription(),
        androidSdkInt = runCatching { Build.VERSION.SDK_INT }.getOrDefault(0),
        fingerprint = DiagnosticsSanitizer.computeFingerprint("PersistenceLoadError", cleanReason)
    )
    return sendCrashReport(
        context = context,
        report = syntheticReport,
        userNotes = userNotes,
        senderName = "",
        campusLabel = "Recuperação de dados"
    )
}

/** Reenvia todos os relatórios pendentes na fila local. */
suspend fun retryPendingFeedback(context: Context): FeedbackSendResult = withContext(Dispatchers.IO) {
    retryPendingFeedbackInDir(
        queueRoot = File(context.applicationContext.filesDir, "feedback_queue"),
        sender = ::postPayload
    )
}

internal fun retryPendingFeedbackInDir(
    queueRoot: File,
    sender: (FeedbackPayload) -> Unit
): FeedbackSendResult {
    val dirs = queueRoot
        .listFiles()
        ?.filter { it.isDirectory }
        .orEmpty()
    if (dirs.isEmpty()) {
        return FeedbackSendResult(true, false, "Nenhum feedback pendente.")
    }
    var sent = 0
    var failed = 0
    for (dir in dirs) {
        when (val readResult = readQueuedPayload(dir)) {
            QueuedPayloadReadResult.PermanentlyCorrupt -> {
                // Remove apenas pastas com corrupção estrutural permanente (ex.: meta.json ausente/JSON inválido).
                dir.deleteRecursively()
            }
            QueuedPayloadReadResult.TransientFailure -> {
                // Preserva a pasta na fila quando o Keystore/I/O falha transitoriamente.
                failed++
            }
            is QueuedPayloadReadResult.Loaded -> {
                try {
                    sender(readResult.payload)
                    dir.deleteRecursively()
                    sent++
                } catch (_: Throwable) {
                    failed++
                }
            }
        }
    }
    return when {
        failed == 0 && sent == 0 -> FeedbackSendResult(
            sentImmediately = true,
            queuedOffline = false,
            statusMessage = "Nenhum feedback pendente."
        )
        failed == 0 -> FeedbackSendResult(
            sentImmediately = true,
            queuedOffline = false,
            statusMessage = "$sent feedback(s) pendente(s) enviado(s) com sucesso!"
        )
        else -> FeedbackSendResult(
            sentImmediately = false,
            queuedOffline = true,
            statusMessage = "$sent enviado(s); $failed ainda pendente(s). Verifique sua conexão e tente novamente."
        )
    }
}
