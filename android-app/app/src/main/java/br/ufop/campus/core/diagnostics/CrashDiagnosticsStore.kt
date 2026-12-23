package br.ufop.campus.core.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import br.ufop.campus.BuildConfig
import br.ufop.campus.core.security.CampusCryptoEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class CrashKind(
    val wireName: String,
    val displayLabel: String
) {
    UNCAUGHT_JVM("UNCAUGHT_JVM", "Encerramento inesperado do app"),
    NATIVE_CRASH("NATIVE_CRASH", "Erro no motor nativo (Rust/JNI)"),
    ANR("ANR", "Travamento sem resposta (ANR)"),
    NON_FATAL("NON_FATAL", "Erro interno capturado");

    companion object {
        fun fromWireName(raw: String?): CrashKind =
            entries.firstOrNull { it.wireName.equals(raw?.trim(), ignoreCase = true) }
                ?: UNCAUGHT_JVM
    }
}

data class BreadcrumbEntry(
    val timestampMs: Long,
    val category: String,
    val event: String
)

data class CrashReportRecord(
    val id: String,
    val occurredAtEpochMs: Long,
    val kind: CrashKind,
    val exceptionType: String,
    val summary: String,
    val threadName: String,
    val stackTrace: String,
    val breadcrumbs: List<BreadcrumbEntry>,
    val appVersion: String,
    val versionCode: Int,
    val device: String,
    val androidSdkInt: Int,
    val fingerprint: String
) {
    fun formattedTimestampBr(): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("pt", "BR"))
        return fmt.format(Date(occurredAtEpochMs))
    }

    fun formattedTimestampUtc(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(occurredAtEpochMs))
    }

    fun shortSummaryForEmail(): String {
        val cleanSummary = DiagnosticsSanitizer.sanitizeText(summary, maxChars = 220)
        return buildString {
            append("[${kind.wireName}] $exceptionType")
            if (cleanSummary.isNotBlank()) {
                append(" — $cleanSummary")
            }
            append(" (v$appVersion/$versionCode · ${formattedTimestampBr()} · id:$fingerprint)")
        }
    }

    fun toTechnicalReportText(userNotes: String = ""): String {
        val cleanNotes = DiagnosticsSanitizer.sanitizeText(
            userNotes,
            maxChars = 1_200,
            preserveNewlines = true
        )
        return buildString {
            appendLine("=== Relatório Técnico — Vida Acadêmica UFOP ===")
            appendLine("Tipo: ${kind.displayLabel} (${kind.wireName})")
            appendLine("Assinatura: $fingerprint")
            appendLine("Data/Hora (local): ${formattedTimestampBr()}")
            appendLine("Data/Hora (UTC): ${formattedTimestampUtc()}")
            appendLine("Versão do app: $appVersion (code $versionCode)")
            appendLine("Dispositivo: $device (API $androidSdkInt)")
            appendLine("Thread: $threadName")
            appendLine("Exceção: $exceptionType")
            if (summary.isNotBlank()) {
                appendLine("Resumo: $summary")
            }
            if (cleanNotes.isNotBlank()) {
                appendLine()
                appendLine("--- Descrição informada pelo usuário ---")
                appendLine(cleanNotes)
            }
            if (breadcrumbs.isNotEmpty()) {
                appendLine()
                appendLine("--- Últimas ações no app (sem dados pessoais) ---")
                val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
                breadcrumbs.forEach { crumb ->
                    appendLine("${timeFmt.format(Date(crumb.timestampMs))} [${crumb.category}] ${crumb.event}")
                }
            }
            appendLine()
            appendLine("--- Stack trace sanitizado ---")
            appendLine(stackTrace.ifBlank { "(sem stack trace disponível)" })
        }.trimEnd()
    }
}

/**
 * Armazenamento local, privado e 100% opt-in de relatórios de crash e erros técnicos recentes.
 *
 * - Nenhum dado é enviado automaticamente.
 * - Todo conteúdo é sanitizado antes de tocar o disco.
 * - Criptografado com AES-256-GCM via [CampusCryptoEngine]; se o próprio AndroidKeyStore for a
 *   origem da falha, grava fallback sanitizado com prefixo [PLAIN_FALLBACK_PREFIX] para não perder
 *   diagnósticos críticos de Keystore.
 */
object CrashDiagnosticsStore {

    const val CRASH_REPORTS_DIR_NAME = "crash_reports"
    private const val PENDING_CRASH_FILENAME = "pending_crash.dat"
    private const val RECENT_ERRORS_FILENAME = "recent_errors.dat"
    private const val EXIT_CURSOR_FILENAME = "exit_info_cursor.txt"
    private const val PLAIN_FALLBACK_PREFIX = "UFOPCRASH1:"
    private const val MAX_BREADCRUMBS = 25
    private const val MAX_RECENT_NON_FATAL = 10
    private const val MAX_STORED_FILE_BYTES = 32 * 1024

    private val PLAIN_FALLBACK_PREFIX_BYTES: ByteArray =
        PLAIN_FALLBACK_PREFIX.toByteArray(Charsets.US_ASCII)

    private val handlerInstalled = AtomicBoolean(false)
    private val handlingUncaughtCrash = AtomicBoolean(false)
    private val breadcrumbLock = Any()
    private val recentErrorsLock = Any()
    private val breadcrumbs = ArrayDeque<BreadcrumbEntry>(MAX_BREADCRUMBS)

    fun crashReportsDir(context: Context): File =
        File(context.applicationContext.filesDir, CRASH_REPORTS_DIR_NAME)

    fun installUncaughtExceptionHandler(context: Context) {
        if (!handlerInstalled.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (handlingUncaughtCrash.compareAndSet(false, true)) {
                try {
                    recordUncaughtCrashToDir(
                        crashDir = crashReportsDir(appContext),
                        threadName = thread.name.orEmpty().ifBlank { "unknown" },
                        throwable = throwable,
                        appVersion = safeAppVersionName(),
                        versionCode = safeAppVersionCode(),
                        device = safeDeviceDescription(),
                        androidSdkInt = safeSdkInt()
                    )
                } catch (_: Throwable) {
                    // Nunca interrompe ou cria loop no encerramento de crash.
                } finally {
                    handlingUncaughtCrash.set(false)
                }
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun recordBreadcrumb(
        category: String,
        event: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val safeCategory = DiagnosticsSanitizer.sanitizeCodeIdentifier(category, maxChars = 32)
        val safeEvent = DiagnosticsSanitizer.sanitizeCodeIdentifier(event, maxChars = 64)
        synchronized(breadcrumbLock) {
            if (breadcrumbs.size >= MAX_BREADCRUMBS) {
                breadcrumbs.removeFirst()
            }
            breadcrumbs.addLast(
                BreadcrumbEntry(
                    timestampMs = nowMs,
                    category = safeCategory,
                    event = safeEvent
                )
            )
        }
    }

    fun snapshotBreadcrumbs(): List<BreadcrumbEntry> = synchronized(breadcrumbLock) {
        breadcrumbs.toList()
    }

    internal fun clearBreadcrumbsForTest() {
        synchronized(breadcrumbLock) {
            breadcrumbs.clear()
        }
    }

    fun recordNonFatal(
        context: Context,
        tag: String,
        throwable: Throwable
    ) {
        runCatching {
            val safeTag = DiagnosticsSanitizer.sanitizeCodeIdentifier(tag, maxChars = 48)
            recordBreadcrumb("error", safeTag)
            recordNonFatalToDir(
                crashDir = crashReportsDir(context),
                tag = safeTag,
                throwable = throwable,
                appVersion = safeAppVersionName(),
                versionCode = safeAppVersionCode(),
                device = safeDeviceDescription(),
                androidSdkInt = safeSdkInt()
            )
        }
    }

    fun loadPendingCrash(context: Context): CrashReportRecord? =
        loadPendingCrashFromDir(crashReportsDir(context))

    fun dismissPendingCrash(context: Context) {
        dismissPendingCrashInDir(crashReportsDir(context))
    }

    fun loadRecentNonFatalErrors(context: Context): List<CrashReportRecord> =
        loadRecentNonFatalErrorsFromDir(crashReportsDir(context))

    fun getRecentNonFatalCount(context: Context): Int =
        loadRecentNonFatalErrors(context).size

    fun buildRecentDiagnosticsBundleText(context: Context): String? =
        buildRecentDiagnosticsBundleTextFromDir(crashReportsDir(context))

    fun clearAll(context: Context) {
        clearAllInDir(crashReportsDir(context))
    }

    /**
     * No Android 11+ (API 30+), inspeciona saídas anteriores do processo para detectar crashes
     * nativos (Rust/JNI) e ANRs nos quais o handler JVM não chega a rodar.
     */
    fun checkAndRecordHistoricalExitCrash(context: Context): CrashReportRecord? {
        if (safeSdkInt() < Build.VERSION_CODES.R) {
            return loadPendingCrash(context)
        }
        val appContext = context.applicationContext
        val crashDir = crashReportsDir(appContext)
        val existingPending = loadPendingCrashFromDir(crashDir)

        runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return@runCatching
            val reasons = am.getHistoricalProcessExitReasons(appContext.packageName, 0, 6)
            val lastProcessedTs = readExitCursor(crashDir)
            val newestTrackedTs = reasons.maxOfOrNull { it.timestamp } ?: lastProcessedTs

            val latestRelevant = reasons
                .filter { info ->
                    info.timestamp > lastProcessedTs &&
                        (info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                            info.reason == ApplicationExitInfo.REASON_ANR)
                }
                .maxByOrNull { it.timestamp }

            if (newestTrackedTs > lastProcessedTs) {
                writeExitCursor(crashDir, newestTrackedTs)
            }

            if (latestRelevant != null) {
                val shouldWrite = existingPending == null ||
                    latestRelevant.timestamp > existingPending.occurredAtEpochMs
                if (shouldWrite) {
                    val kind = if (latestRelevant.reason == ApplicationExitInfo.REASON_ANR) {
                        CrashKind.ANR
                    } else {
                        CrashKind.NATIVE_CRASH
                    }
                    val desc = DiagnosticsSanitizer.sanitizeText(
                        latestRelevant.description,
                        maxChars = 320
                    )
                    val tracePreview = runCatching {
                        latestRelevant.traceInputStream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                            val buf = CharArray(8_192)
                            val read = reader.read(buf)
                            if (read > 0) String(buf, 0, read) else ""
                        }.orEmpty()
                    }.getOrDefault("")
                    val cleanTrace = DiagnosticsSanitizer.sanitizeText(
                        tracePreview,
                        maxChars = 12_000,
                        preserveNewlines = true
                    ).ifBlank {
                        "Motivo do sistema: ${kind.displayLabel} (status=${latestRelevant.status}, importance=${latestRelevant.importance})."
                    }
                    val exceptionType = if (kind == CrashKind.ANR) {
                        "ApplicationNotResponding"
                    } else {
                        "NativeCrash(status=${latestRelevant.status})"
                    }
                    val record = CrashReportRecord(
                        id = "exit_${latestRelevant.timestamp}_${UUID.randomUUID().toString().take(6)}",
                        occurredAtEpochMs = latestRelevant.timestamp,
                        kind = kind,
                        exceptionType = exceptionType,
                        summary = desc.ifBlank { kind.displayLabel },
                        threadName = "process_exit",
                        stackTrace = cleanTrace,
                        breadcrumbs = emptyList(),
                        appVersion = safeAppVersionName(),
                        versionCode = safeAppVersionCode(),
                        device = safeDeviceDescription(),
                        androidSdkInt = safeSdkInt(),
                        fingerprint = DiagnosticsSanitizer.computeFingerprint(
                            exceptionType,
                            "${kind.wireName}:${latestRelevant.status}"
                        )
                    )
                    writePendingCrashToDir(crashDir, record)
                }
            }
        }
        return loadPendingCrashFromDir(crashDir)
    }

    // ── Internos testáveis em JVM pura ──────────────────────────────────────────────────────────

    internal fun recordUncaughtCrashToDir(
        crashDir: File,
        threadName: String,
        throwable: Throwable,
        appVersion: String,
        versionCode: Int,
        device: String,
        androidSdkInt: Int,
        nowMs: Long = System.currentTimeMillis()
    ): CrashReportRecord? {
        val exceptionType = throwable.javaClass.name
        val topFrame = DiagnosticsSanitizer.extractTopAppFrame(throwable)
        val record = CrashReportRecord(
            id = "crash_${nowMs}_${UUID.randomUUID().toString().take(6)}",
            occurredAtEpochMs = nowMs,
            kind = CrashKind.UNCAUGHT_JVM,
            exceptionType = exceptionType,
            summary = DiagnosticsSanitizer.sanitizeText(throwable.message, maxChars = 320),
            threadName = DiagnosticsSanitizer.sanitizeCodeIdentifier(threadName, maxChars = 48),
            stackTrace = DiagnosticsSanitizer.formatSanitizedStackTrace(throwable),
            breadcrumbs = snapshotBreadcrumbs(),
            appVersion = DiagnosticsSanitizer.sanitizeText(appVersion, maxChars = 32),
            versionCode = versionCode,
            device = DiagnosticsSanitizer.sanitizeText(device, maxChars = 80),
            androidSdkInt = androidSdkInt,
            fingerprint = DiagnosticsSanitizer.computeFingerprint(exceptionType, topFrame)
        )
        return if (writePendingCrashToDir(crashDir, record)) record else null
    }

    internal fun recordNonFatalToDir(
        crashDir: File,
        tag: String,
        throwable: Throwable,
        appVersion: String,
        versionCode: Int,
        device: String,
        androidSdkInt: Int,
        nowMs: Long = System.currentTimeMillis()
    ): CrashReportRecord? {
        val exceptionType = throwable.javaClass.name
        val topFrame = DiagnosticsSanitizer.extractTopAppFrame(throwable)
        val cleanTag = DiagnosticsSanitizer.sanitizeCodeIdentifier(tag, maxChars = 48)
        val cleanMsg = DiagnosticsSanitizer.sanitizeText(throwable.message, maxChars = 280)
        val summary = if (cleanMsg.isNotBlank()) "[$cleanTag] $cleanMsg" else "[$cleanTag]"
        val record = CrashReportRecord(
            id = "nf_${nowMs}_${UUID.randomUUID().toString().take(6)}",
            occurredAtEpochMs = nowMs,
            kind = CrashKind.NON_FATAL,
            exceptionType = exceptionType,
            summary = summary,
            threadName = DiagnosticsSanitizer.sanitizeCodeIdentifier(
                Thread.currentThread().name.orEmpty().ifBlank { "worker" },
                maxChars = 48
            ),
            stackTrace = DiagnosticsSanitizer.formatSanitizedStackTrace(
                throwable = throwable,
                maxFramesPerLevel = 25,
                maxCauseDepth = 3,
                maxTotalChars = 4_000
            ),
            breadcrumbs = snapshotBreadcrumbs().takeLast(10),
            appVersion = DiagnosticsSanitizer.sanitizeText(appVersion, maxChars = 32),
            versionCode = versionCode,
            device = DiagnosticsSanitizer.sanitizeText(device, maxChars = 80),
            androidSdkInt = androidSdkInt,
            fingerprint = DiagnosticsSanitizer.computeFingerprint(exceptionType, "$cleanTag|$topFrame")
        )
        synchronized(recentErrorsLock) {
            val existing = loadRecentNonFatalErrorsFromDir(crashDir).toMutableList()
            existing.add(record)
            val trimmed = if (existing.size > MAX_RECENT_NON_FATAL) {
                existing.takeLast(MAX_RECENT_NON_FATAL)
            } else {
                existing
            }
            val array = JSONArray()
            trimmed.forEach { array.put(recordToJson(it)) }
            val bytes = JSONObject()
                .put("schema", 1)
                .put("items", array)
                .toString()
                .toByteArray(Charsets.UTF_8)
            val ok = writeProtectedBytes(File(crashDir, RECENT_ERRORS_FILENAME), bytes)
            return if (ok) record else null
        }
    }

    internal fun loadPendingCrashFromDir(crashDir: File): CrashReportRecord? {
        val file = File(crashDir, PENDING_CRASH_FILENAME)
        val rawJson = readProtectedText(file) ?: return null
        return runCatching {
            jsonToRecord(JSONObject(rawJson))
        }.getOrNull()
    }

    internal fun writePendingCrashToDir(crashDir: File, record: CrashReportRecord): Boolean {
        val bytes = recordToJson(record).toString().toByteArray(Charsets.UTF_8)
        return writeProtectedBytes(File(crashDir, PENDING_CRASH_FILENAME), bytes)
    }

    internal fun dismissPendingCrashInDir(crashDir: File) {
        runCatching { File(crashDir, PENDING_CRASH_FILENAME).delete() }
        runCatching { File(crashDir, "$PENDING_CRASH_FILENAME.tmp").delete() }
    }

    internal fun loadRecentNonFatalErrorsFromDir(crashDir: File): List<CrashReportRecord> {
        val file = File(crashDir, RECENT_ERRORS_FILENAME)
        val rawJson = readProtectedText(file) ?: return emptyList()
        return runCatching {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("items") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    runCatching { jsonToRecord(obj) }.getOrNull()?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    internal fun buildRecentDiagnosticsBundleTextFromDir(crashDir: File): String? {
        val recent = loadRecentNonFatalErrorsFromDir(crashDir)
        val crumbs = snapshotBreadcrumbs()
        if (recent.isEmpty() && crumbs.isEmpty()) return null

        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        return buildString {
            appendLine("=== Log Técnico Recente — Vida Acadêmica UFOP ===")
            appendLine("Versão do app: ${safeAppVersionName()} (code ${safeAppVersionCode()})")
            appendLine("Dispositivo: ${safeDeviceDescription()} (API ${safeSdkInt()})")
            appendLine("Erros não-fatais registrados: ${recent.size}")
            if (crumbs.isNotEmpty()) {
                appendLine()
                appendLine("--- Últimas ações no app (sem dados pessoais) ---")
                crumbs.forEach { crumb ->
                    appendLine("${timeFmt.format(Date(crumb.timestampMs))} [${crumb.category}] ${crumb.event}")
                }
            }
            if (recent.isNotEmpty()) {
                recent.asReversed().forEachIndexed { idx, entry ->
                    appendLine()
                    appendLine("--- Erro #${idx + 1} (${entry.formattedTimestampBr()} · ${entry.fingerprint}) ---")
                    appendLine("Exceção: ${entry.exceptionType}")
                    if (entry.summary.isNotBlank()) {
                        appendLine("Resumo: ${entry.summary}")
                    }
                    appendLine(entry.stackTrace)
                }
            }
        }.trimEnd().take(24_000)
    }

    internal fun clearAllInDir(crashDir: File) {
        synchronized(breadcrumbLock) {
            breadcrumbs.clear()
        }
        synchronized(recentErrorsLock) {
            runCatching { crashDir.deleteRecursively() }
        }
    }

    // ── Serialização & Armazenamento Protegido ──────────────────────────────────────────────────

    private fun writeProtectedBytes(targetFile: File, utf8JsonBytes: ByteArray): Boolean {
        return try {
            val parent = targetFile.parentFile ?: return false
            if (!parent.exists()) parent.mkdirs()

            val boundedBytes = if (utf8JsonBytes.size > MAX_STORED_FILE_BYTES) {
                utf8JsonBytes.copyOf(MAX_STORED_FILE_BYTES)
            } else {
                utf8JsonBytes
            }

            val payloadToWrite = try {
                CampusCryptoEngine.encryptBytes(boundedBytes)
            } catch (_: Throwable) {
                // Fallback seguro quando o AndroidKeyStore está indisponível ou originou o crash.
                // O JSON já passou integralmente pelo DiagnosticsSanitizer.
                PLAIN_FALLBACK_PREFIX_BYTES + boundedBytes
            }

            val tmpFile = File(parent, "${targetFile.name}.tmp")
            tmpFile.writeBytes(payloadToWrite)
            if (targetFile.exists() && !targetFile.delete()) {
                // Fallback para sobrescrita direta caso rename não substitua no sistema de arquivos.
                targetFile.writeBytes(payloadToWrite)
                tmpFile.delete()
            } else if (!tmpFile.renameTo(targetFile)) {
                targetFile.writeBytes(payloadToWrite)
                tmpFile.delete()
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun readProtectedText(file: File): String? {
        if (!file.exists() || !file.isFile || file.length() == 0L) return null
        val raw = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (hasPrefix(raw, PLAIN_FALLBACK_PREFIX_BYTES)) {
            return raw.copyOfRange(PLAIN_FALLBACK_PREFIX_BYTES.size, raw.size)
                .toString(Charsets.UTF_8)
        }
        return runCatching {
            CampusCryptoEngine.decryptBytesIfNeeded(raw).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    private fun hasPrefix(bytes: ByteArray, prefix: ByteArray): Boolean {
        if (bytes.size < prefix.size) return false
        for (i in prefix.indices) {
            if (bytes[i] != prefix[i]) return false
        }
        return true
    }

    private fun readExitCursor(crashDir: File): Long {
        val file = File(crashDir, EXIT_CURSOR_FILENAME)
        if (!file.exists()) return 0L
        return runCatching { file.readText(Charsets.UTF_8).trim().toLong() }.getOrDefault(0L)
    }

    private fun writeExitCursor(crashDir: File, timestampMs: Long) {
        runCatching {
            if (!crashDir.exists()) crashDir.mkdirs()
            File(crashDir, EXIT_CURSOR_FILENAME).writeText(timestampMs.toString(), Charsets.UTF_8)
        }
    }

    private fun recordToJson(record: CrashReportRecord): JSONObject {
        val crumbsArray = JSONArray()
        record.breadcrumbs.forEach { crumb ->
            crumbsArray.put(
                JSONObject()
                    .put("ts", crumb.timestampMs)
                    .put("cat", crumb.category)
                    .put("ev", crumb.event)
            )
        }
        return JSONObject()
            .put("id", record.id)
            .put("ts", record.occurredAtEpochMs)
            .put("kind", record.kind.wireName)
            .put("type", record.exceptionType)
            .put("summary", record.summary)
            .put("thread", record.threadName)
            .put("stack", record.stackTrace)
            .put("breadcrumbs", crumbsArray)
            .put("appVersion", record.appVersion)
            .put("versionCode", record.versionCode)
            .put("device", record.device)
            .put("sdkInt", record.androidSdkInt)
            .put("fingerprint", record.fingerprint)
    }

    private fun jsonToRecord(obj: JSONObject): CrashReportRecord {
        val crumbs = mutableListOf<BreadcrumbEntry>()
        val arr = obj.optJSONArray("breadcrumbs")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                crumbs.add(
                    BreadcrumbEntry(
                        timestampMs = c.optLong("ts", 0L),
                        category = c.optString("cat", "app"),
                        event = c.optString("ev", "evento")
                    )
                )
            }
        }
        return CrashReportRecord(
            id = obj.optString("id", UUID.randomUUID().toString()),
            occurredAtEpochMs = obj.optLong("ts", System.currentTimeMillis()),
            kind = CrashKind.fromWireName(obj.optString("kind")),
            exceptionType = obj.optString("type", "Throwable"),
            summary = obj.optString("summary", ""),
            threadName = obj.optString("thread", "unknown"),
            stackTrace = obj.optString("stack", ""),
            breadcrumbs = crumbs,
            appVersion = obj.optString("appVersion", safeAppVersionName()),
            versionCode = obj.optInt("versionCode", safeAppVersionCode()),
            device = obj.optString("device", safeDeviceDescription()),
            androidSdkInt = obj.optInt("sdkInt", safeSdkInt()),
            fingerprint = obj.optString("fingerprint", "000000000000")
        )
    }

    private fun safeAppVersionName(): String =
        runCatching { BuildConfig.VERSION_NAME }.getOrDefault("unknown")

    private fun safeAppVersionCode(): Int =
        runCatching { BuildConfig.VERSION_CODE }.getOrDefault(0)

    private fun safeSdkInt(): Int =
        runCatching { Build.VERSION.SDK_INT }.getOrDefault(0)

    private fun safeDeviceDescription(): String = runCatching {
        val manufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: "Android"
        val model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Device"
        val release = Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "?"
        "$manufacturer $model (Android $release)"
    }.getOrDefault("Dispositivo Android")
}
