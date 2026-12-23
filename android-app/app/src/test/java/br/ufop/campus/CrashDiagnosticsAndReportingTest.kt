package br.ufop.campus

import br.ufop.campus.core.diagnostics.CrashDiagnosticsStore
import br.ufop.campus.core.diagnostics.CrashKind
import br.ufop.campus.core.diagnostics.DiagnosticsSanitizer
import br.ufop.campus.core.security.CampusCryptoEngine
import br.ufop.campus.ui.profile.DIAGNOSTIC_LOG_FILENAME
import br.ufop.campus.ui.profile.FeedbackPayload
import br.ufop.campus.ui.profile.QueuedPayloadReadResult
import br.ufop.campus.ui.profile.buildMultipartBody
import br.ufop.campus.ui.profile.enqueuePayloadToDir
import br.ufop.campus.ui.profile.readQueuedPayload
import br.ufop.campus.ui.profile.retryPendingFeedbackInDir
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import javax.crypto.spec.SecretKeySpec

class CrashDiagnosticsAndReportingTest {

    private lateinit var testKey: SecretKeySpec
    private val tempDirs = mutableListOf<File>()

    @Before
    fun setUp() {
        testKey = SecretKeySpec(ByteArray(32) { idx -> (idx * 13 + 7).toByte() }, "AES")
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest(null)
        CampusCryptoEngine.setTestKeyOverrideForJvm(testKey)
        CrashDiagnosticsStore.clearBreadcrumbsForTest()
    }

    @After
    fun tearDown() {
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest(null)
        CampusCryptoEngine.setTestKeyOverrideForJvm(null)
        CrashDiagnosticsStore.clearBreadcrumbsForTest()
        tempDirs.forEach { runCatching { it.deleteRecursively() } }
        tempDirs.clear()
    }

    private fun newTempDir(prefix: String): File =
        Files.createTempDirectory(prefix).toFile().also { tempDirs.add(it) }

    @Test
    fun sanitizerRedactsEmailsCpfsRegistrationsPathsUrisAndSecrets() {
        val sensitive =
            "Falha ao abrir content://com.android.providers/doc/historico_joao.pdf para " +
                "estudante.teste@exemplo.edu.br CPF 123.456.789-01 matricula 23.1.4021 em " +
                "/storage/emulated/0/Download/atestado_maria.pdf token=abc123XYZ senha=segredo"

        val cleaned = DiagnosticsSanitizer.sanitizeText(sensitive, maxChars = 600)

        assertFalse("E-mail não deve vazar: $cleaned", cleaned.contains("estudante.teste@exemplo.edu.br"))
        assertFalse("CPF não deve vazar: $cleaned", cleaned.contains("123.456.789-01"))
        assertFalse("Matrícula não deve vazar: $cleaned", cleaned.contains("23.1.4021"))
        assertFalse("URI não deve vazar: $cleaned", cleaned.contains("historico_joao.pdf"))
        assertFalse("Caminho local não deve vazar: $cleaned", cleaned.contains("atestado_maria.pdf"))
        assertFalse("Token não deve vazar: $cleaned", cleaned.contains("abc123XYZ"))
        assertFalse("Senha não deve vazar: $cleaned", cleaned.contains("=segredo"))

        assertTrue(cleaned.contains("[email]"))
        assertTrue(cleaned.contains("[cpf]"))
        assertTrue(cleaned.contains("[matricula]"))
        assertTrue(cleaned.contains("[uri]"))
        assertTrue(cleaned.contains("[caminho]"))
        assertTrue(cleaned.contains("[segredo]"))

        assertEquals("nav_CAMPUS-1", DiagnosticsSanitizer.sanitizeCodeIdentifier(" nav CAMPUS-1!@# "))
    }

    @Test
    fun sanitizerFormatsNestedCausesAndTruncatesLargeTrace() {
        val root = IllegalArgumentException("Erro em /data/user/0/io.github.nuncamorto.vidaacademica/files/a.json")
        val outer = IllegalStateException("Falha ao carregar 24.2.8012", root)

        val formatted = DiagnosticsSanitizer.formatSanitizedStackTrace(
            throwable = outer,
            maxFramesPerLevel = 5,
            maxCauseDepth = 3,
            maxTotalChars = 2_000
        )

        assertTrue(formatted.contains("java.lang.IllegalStateException"))
        assertTrue(formatted.contains("Caused by: java.lang.IllegalArgumentException"))
        assertFalse(formatted.contains("24.2.8012"))
        assertFalse(formatted.contains("/data/user/0/"))
        assertTrue(formatted.length <= 2_000)

        val fp1 = DiagnosticsSanitizer.computeFingerprint("java.lang.NullPointerException", "Foo.bar(Foo.kt:12)")
        val fp2 = DiagnosticsSanitizer.computeFingerprint("java.lang.NullPointerException", "Foo.bar(Foo.kt:12)")
        assertEquals(12, fp1.length)
        assertEquals(fp1, fp2)
    }

    @Test
    fun crashStorePersistsEncryptedPendingCrashAndDismissesCleanly() {
        val crashDir = newTempDir("crash_reports_enc_")
        CrashDiagnosticsStore.recordBreadcrumb("nav", "CAMPUS", nowMs = 1_700_000_000_000L)
        CrashDiagnosticsStore.recordBreadcrumb("map", "open_sheet", nowMs = 1_700_000_005_000L)

        val recorded = CrashDiagnosticsStore.recordUncaughtCrashToDir(
            crashDir = crashDir,
            threadName = "main",
            throwable = IllegalStateException("Falha simulada para aluno 22.1.1234"),
            appVersion = "1.9.36",
            versionCode = 53,
            device = "Pixel 8 (Android 15)",
            androidSdkInt = 35,
            nowMs = 1_700_000_010_000L
        )
        assertNotNull(recorded)

        val pendingFile = File(crashDir, "pending_crash.dat")
        assertTrue(pendingFile.exists())
        val rawOnDisk = pendingFile.readBytes().toString(Charsets.UTF_8)
        assertTrue("Arquivo deve estar criptografado com UFOPBIN1:", rawOnDisk.startsWith(CampusCryptoEngine.BINARY_PREFIX))
        assertFalse(rawOnDisk.contains("Falha simulada"))

        val loaded = CrashDiagnosticsStore.loadPendingCrashFromDir(crashDir)
        assertNotNull(loaded)
        assertEquals(CrashKind.UNCAUGHT_JVM, loaded!!.kind)
        assertEquals("java.lang.IllegalStateException", loaded.exceptionType)
        assertFalse(loaded.summary.contains("22.1.1234"))
        assertTrue(loaded.summary.contains("[matricula]"))
        assertEquals(2, loaded.breadcrumbs.size)
        assertEquals("CAMPUS", loaded.breadcrumbs[0].event)

        val technicalText = loaded.toTechnicalReportText(userNotes = "Estava abrindo o mapa 2D")
        assertTrue(technicalText.contains("Relatório Técnico"))
        assertTrue(technicalText.contains("Estava abrindo o mapa 2D"))
        assertTrue(technicalText.contains("[nav] CAMPUS"))

        CrashDiagnosticsStore.dismissPendingCrashInDir(crashDir)
        assertNull(CrashDiagnosticsStore.loadPendingCrashFromDir(crashDir))
    }

    @Test
    fun crashStoreFallsBackToSanitizedFormatWhenKeystoreFailsDuringCrash() {
        val crashDir = newTempDir("crash_reports_fallback_")

        CampusCryptoEngine.setTestKeyOverrideForJvm(null)
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest {
            throw SecurityException("AndroidKeyStore indisponível no boot")
        }

        val recorded = CrashDiagnosticsStore.recordUncaughtCrashToDir(
            crashDir = crashDir,
            threadName = "main",
            throwable = SecurityException("Erro no Keystore para usuario@exemplo.com CPF 111.222.333-44"),
            appVersion = "1.9.36",
            versionCode = 53,
            device = "Moto G (Android 14)",
            androidSdkInt = 34,
            nowMs = 1_700_000_100_000L
        )
        assertNotNull(recorded)

        val pendingFile = File(crashDir, "pending_crash.dat")
        assertTrue(pendingFile.exists())
        val rawOnDisk = pendingFile.readText(Charsets.UTF_8)
        assertTrue("Fallback deve usar prefixo UFOPCRASH1:", rawOnDisk.startsWith("UFOPCRASH1:"))
        assertFalse("Mesmo em fallback, e-mail não pode ir para disco", rawOnDisk.contains("usuario@exemplo.com"))
        assertFalse("Mesmo em fallback, CPF não pode ir para disco", rawOnDisk.contains("111.222.333-44"))

        val loaded = CrashDiagnosticsStore.loadPendingCrashFromDir(crashDir)
        assertNotNull(loaded)
        assertEquals("java.lang.SecurityException", loaded!!.exceptionType)
        assertTrue(loaded.summary.contains("[email]"))
        assertTrue(loaded.summary.contains("[cpf]"))
    }

    @Test
    fun crashStoreCapsBreadcrumbsAndNonFatalRingBufferAndClearsAll() {
        val crashDir = newTempDir("crash_reports_ring_")

        for (i in 1..35) {
            CrashDiagnosticsStore.recordBreadcrumb("nav", "tab_$i", nowMs = 1_700_000_000_000L + i)
        }
        val crumbs = CrashDiagnosticsStore.snapshotBreadcrumbs()
        assertEquals(25, crumbs.size)
        assertEquals("tab_11", crumbs.first().event)
        assertEquals("tab_35", crumbs.last().event)

        for (i in 1..14) {
            CrashDiagnosticsStore.recordNonFatalToDir(
                crashDir = crashDir,
                tag = "pdf_import_$i",
                throwable = RuntimeException("Erro #$i"),
                appVersion = "1.9.36",
                versionCode = 53,
                device = "Pixel 8",
                androidSdkInt = 35,
                nowMs = 1_700_000_000_000L + i * 1_000L
            )
        }

        val recent = CrashDiagnosticsStore.loadRecentNonFatalErrorsFromDir(crashDir)
        assertEquals(10, recent.size)
        assertTrue(recent.first().summary.contains("pdf_import_5"))
        assertTrue(recent.last().summary.contains("pdf_import_14"))

        val bundle = CrashDiagnosticsStore.buildRecentDiagnosticsBundleTextFromDir(crashDir)
        assertNotNull(bundle)
        assertTrue(bundle!!.contains("Erros não-fatais registrados: 10"))
        assertTrue(bundle.contains("pdf_import_14"))

        CrashDiagnosticsStore.clearAllInDir(crashDir)
        assertTrue(CrashDiagnosticsStore.snapshotBreadcrumbs().isEmpty())
        assertTrue(CrashDiagnosticsStore.loadRecentNonFatalErrorsFromDir(crashDir).isEmpty())
        assertFalse(crashDir.exists())
    }

    @Test
    fun feedbackSenderBuildsMultipartWithLogAttachmentAndRetriesOfflineQueue() {
        val boundary = "----TestBoundary123"
        val crashPayload = FeedbackPayload(
            category = "Relatório de Erro / Crash",
            message = "Resumo do erro",
            senderName = "Anônimo",
            campusLabel = "Ouro Preto · Morro do Cruzeiro",
            device = "Pixel 8 (Android 15)",
            screenshots = emptyList(),
            subjectOverride = "[Vida Acadêmica] Relatório de Erro: NullPointerException",
            technicalSummary = "[UNCAUGHT_JVM] NullPointerException",
            technicalLogFilename = DIAGNOSTIC_LOG_FILENAME,
            technicalLogText = "=== Relatório Técnico ===\njava.lang.NullPointerException"
        )
        val crashMultipart = buildMultipartBody(crashPayload, boundary).toString(Charsets.UTF_8)
        assertTrue(crashMultipart.contains("[Vida Acadêmica] Relatório de Erro: NullPointerException"))
        assertTrue(crashMultipart.contains("name=\"resumo_tecnico\""))
        assertTrue(crashMultipart.contains("name=\"attachment\"; filename=\"diagnostico_erro.txt\""))
        assertTrue(crashMultipart.contains("Content-Type: text/plain; charset=UTF-8"))
        assertTrue(crashMultipart.contains("java.lang.NullPointerException"))

        // Quando há 2 prints + log técnico, o anexo de log vira attachment3 sem colidir
        val mixedPayload = FeedbackPayload(
            category = "Bug / Erro",
            message = "Tela travou ao trocar aba",
            senderName = "",
            campusLabel = "Ouro Preto",
            device = "Pixel 8",
            screenshots = listOf(byteArrayOf(1, 2, 3), byteArrayOf(4, 5, 6)),
            technicalLogFilename = DIAGNOSTIC_LOG_FILENAME,
            technicalLogText = "Log tecnico sanitizado"
        )
        val mixedMultipart = buildMultipartBody(mixedPayload, boundary).toString(Charsets.UTF_8)
        assertTrue(mixedMultipart.contains("name=\"attachment\"; filename=\"print_1.jpg\""))
        assertTrue(mixedMultipart.contains("name=\"attachment2\"; filename=\"print_2.jpg\""))
        assertTrue(mixedMultipart.contains("name=\"attachment3\"; filename=\"diagnostico_erro.txt\""))

        // Enfileiramento offline criptografado + preservação em falha transitória + reenvio
        val queueRoot = newTempDir("feedback_crash_queue_")
        assertTrue(enqueuePayloadToDir(queueRoot, crashPayload))
        val entryDir = queueRoot.listFiles()!!.single()
        val logOnDisk = File(entryDir, "log.txt").readBytes().toString(Charsets.UTF_8)
        assertTrue("log.txt na fila deve estar criptografado", logOnDisk.startsWith(CampusCryptoEngine.BINARY_PREFIX))

        // Falha transitória do Keystore preserva item
        CampusCryptoEngine.setTestKeyOverrideForJvm(null)
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest {
            throw SecurityException("Keystore travado")
        }
        assertEquals(QueuedPayloadReadResult.TransientFailure, readQueuedPayload(entryDir))

        // Recuperação do Keystore envia e remove da fila
        CampusCryptoEngine.setAndroidKeyStoreLoaderForTest(null)
        CampusCryptoEngine.setTestKeyOverrideForJvm(testKey)
        val delivered = mutableListOf<FeedbackPayload>()
        val result = retryPendingFeedbackInDir(queueRoot) { delivered.add(it) }
        assertTrue(result.sentImmediately)
        assertEquals(1, delivered.size)
        assertEquals("[Vida Acadêmica] Relatório de Erro: NullPointerException", delivered.single().subjectOverride)
        assertEquals(DIAGNOSTIC_LOG_FILENAME, delivered.single().technicalLogFilename)
        assertTrue(delivered.single().technicalLogText!!.contains("NullPointerException"))
        assertFalse(entryDir.exists())
    }
}
