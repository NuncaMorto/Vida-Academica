package br.ufop.campus.ui.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.ufop.campus.core.diagnostics.CrashKind
import br.ufop.campus.core.diagnostics.CrashReportRecord
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.CampusPillRadius
import br.ufop.campus.ui.theme.CampusSheetRadius
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import kotlinx.coroutines.launch

/**
 * Janela exibida na próxima abertura do app após um encerramento inesperado (crash/ANR).
 *
 * 100% opt-in: nenhum dado é enviado automaticamente. O usuário pode inspecionar exatamente
 * o texto técnico sanitizado que será enviado, adicionar contexto opcional e escolher entre
 * enviar diretamente (via mesmo canal do Feedback) ou dispensar e apagar o registro local.
 */
@Composable
internal fun CrashReportDialog(
    report: CrashReportRecord,
    campusLabel: String,
    onReportConsumed: () -> Unit,
    onDismissDialog: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val a11y = LocalCampusAccessibility.current.settings
    val minTouch = if (a11y.largeTouchTargets) 56.dp else 48.dp
    val accentText = campusAccentTextColor()

    var userNotes by rememberSaveable(report.id) { mutableStateOf("") }
    var senderName by rememberSaveable(report.id) { mutableStateOf("") }
    var showTechnicalDetails by rememberSaveable(report.id) { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }
    var hasCompletedSend by rememberSaveable(report.id) { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    val endpointConfigured = remember { isFeedbackEndpointConfigured() }
    val technicalPreview = remember(report.id, userNotes) {
        report.toTechnicalReportText(userNotes = userNotes)
    }

    val headerTitle = when (report.kind) {
        CrashKind.ANR -> "O app travou na última sessão"
        CrashKind.NATIVE_CRASH -> "O motor interno fechou inesperadamente"
        else -> "O app fechou inesperadamente"
    }
    val shortException = remember(report.exceptionType) {
        report.exceptionType.substringAfterLast('.').ifBlank { report.exceptionType }
    }

    val dismissAndClear: () -> Unit = {
        if (!isSending) {
            onReportConsumed()
            onDismissDialog()
        }
    }

    Dialog(
        onDismissRequest = dismissAndClear,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 560.dp),
            shape = RoundedCornerShape(CampusSheetRadius),
            color = MaterialTheme.colorScheme.surface,
            border = if (a11y.highContrastMode) {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            } else {
                campusCardBorder()
            },
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Cabeçalho
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = "Deseja enviar o relatório técnico para ajudar a corrigir o problema?",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = dismissAndClear,
                        enabled = !isSending,
                        modifier = Modifier
                            .defaultMinSize(minWidth = minTouch, minHeight = minTouch)
                            .semantics { contentDescription = "Fechar e dispensar relatório de erro" }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Conteúdo rolável
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Aviso de privacidade
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(CampusCardRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = campusCardBorder()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = accentText,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(18.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Envio opcional e sem dados pessoais",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Não inclui nome, matrícula, notas, disciplinas nem PDFs. Apenas versão, aparelho, ações genéricas e o erro técnico sanitizado.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Resumo curto da ocorrência
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = campusCardBorder()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = shortException,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(CampusPillRadius),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "v${report.appVersion}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Ocorrido em ${report.formattedTimestampBr()} · ID ${report.fingerprint}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (report.summary.isNotBlank()) {
                                Text(
                                    text = report.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (!hasCompletedSend) {
                        OutlinedTextField(
                            value = userNotes,
                            onValueChange = { userNotes = it },
                            enabled = !isSending,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("O que você estava fazendo? (opcional)") },
                            placeholder = { Text("Ex.: abri a aba do Mapa ou importei o histórico...") },
                            minLines = 2,
                            maxLines = 5,
                            shape = RoundedCornerShape(16.dp)
                        )

                        OutlinedTextField(
                            value = senderName,
                            onValueChange = { senderName = it },
                            enabled = !isSending,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Seu nome (opcional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp)
                        )
                    }

                    // Detalhes técnicos expansíveis
                    Surface(
                        onClick = { showTechnicalDetails = !showTechnicalDetails },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = minTouch),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = campusCardBorder()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (showTechnicalDetails) {
                                    "Ocultar detalhes técnicos"
                                } else {
                                    "Ver detalhes técnicos que serão enviados"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = accentText,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (showTechnicalDetails) {
                                    Icons.Outlined.ExpandLess
                                } else {
                                    Icons.Outlined.ExpandMore
                                },
                                contentDescription = null,
                                tint = accentText
                            )
                        }
                    }

                    if (showTechnicalDetails) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = campusCardBorder()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = technicalPreview,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OutlinedButton(
                                    onClick = {
                                        copyDiagnosticTextToClipboard(context, technicalPreview)
                                        statusIsError = false
                                        statusMessage = "Detalhes técnicos copiados para a área de transferência."
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = minTouch),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Copiar detalhes técnicos",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    if (statusMessage != null) {
                        StatusFeedbackBanner(
                            message = statusMessage!!,
                            isError = statusIsError,
                            onDismiss = { statusMessage = null }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Rodapé com ações
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasCompletedSend) {
                        Button(
                            onClick = onDismissDialog,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = minTouch),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Text(
                                text = "Concluir",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        if (endpointConfigured) {
                            Button(
                                onClick = {
                                    isSending = true
                                    statusMessage = null
                                    scope.launch {
                                        val result = sendCrashReport(
                                            context = context,
                                            report = report,
                                            userNotes = userNotes,
                                            senderName = senderName,
                                            campusLabel = campusLabel
                                        )
                                        isSending = false
                                        statusIsError = result.isError
                                        statusMessage = result.statusMessage
                                        if (result.sentImmediately || result.queuedOffline) {
                                            hasCompletedSend = true
                                            onReportConsumed()
                                        }
                                    }
                                },
                                enabled = !isSending,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = minTouch),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                if (isSending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Enviando relatório...",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Enviar relatório",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    copyDiagnosticTextToClipboard(context, technicalPreview)
                                    statusIsError = false
                                    statusMessage = "Detalhes técnicos copiados. Envio direto indisponível nesta compilação."
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = minTouch),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Copiar relatório técnico",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        TextButton(
                            onClick = dismissAndClear,
                            enabled = !isSending,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = minTouch),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Text(
                                text = "Não enviar",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun copyDiagnosticTextToClipboard(context: Context, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        clipboard.setPrimaryClip(
            ClipData.newPlainText("Relatório técnico Vida Acadêmica", text)
        )
    }
}
