package br.ufop.campus.ui.timetable

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.saveable.rememberSaveable
import br.ufop.campus.ui.designsystem.SyncDialogSystemBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.ufop.campus.core.ffi.CampusCoreRepository
import br.ufop.campus.core.ffi.FriendScheduleInfo
import br.ufop.campus.core.ffi.UfopGradeCodec
import br.ufop.campus.core.storage.GradeExportStorage
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSquircleIconTile
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import br.ufop.campus.ui.theme.StatusAttendingGreen
import br.ufop.campus.ui.theme.accessibleTextColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareGradeDialog(
    repository: CampusCoreRepository,
    effectiveSemester: String,
    courseTitle: String = "",
    coursesCount: Int = 0,
    weeklySlotsCount: Int = 0,
    pendingExportJson: String,
    pendingSuggestedFilename: String,
    minTouchTarget: Dp,
    coroutineScope: CoroutineScope,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit,
    onOpenMyQrCode: () -> Unit = {},
    onOpenQrScanner: () -> Unit = {},
    onImportFile: () -> Unit = {},
    onOpenImportTextDialog: () -> Unit = {}
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isExportingGrade by remember { mutableStateOf(false) }
    val formattedSemester = effectiveSemester.replace('.', '/')
    val resolvedCourse = courseTitle.ifBlank { "UFOP" }
    val resolvedCoursesLabel = when (coursesCount) {
        0 -> "Suas disciplinas"
        1 -> "1 disciplina"
        else -> "$coursesCount disciplinas"
    }
    val resolvedSlotsLabel = when (weeklySlotsCount) {
        0 -> "Grade semanal"
        1 -> "1 aula semanal"
        else -> "$weeklySlotsCount aulas semanais"
    }
    val tileMinHeight = maxOf(76.dp, minTouchTarget)
    val accentTint = campusAccentTextColor()

    ModalBottomSheet(
        onDismissRequest = { if (!isExportingGrade) onDismiss() },
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding(),
        scrimColor = Color.Black.copy(alpha = 0.56f),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = CampusRadius.SheetTopShape
    ) {
        SyncDialogSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Compartilhar minha grade",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (coursesCount > 0) {
                        "Envie suas $coursesCount disciplinas de $formattedSemester para abrir em outro aparelho ou dividir com colegas."
                    } else {
                        "Envie suas disciplinas e horários de $formattedSemester para abrir em outro aparelho ou dividir com colegas."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Card resumo V2 (square redondo 16.dp + squircle 12.dp para ícone)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CampusRadius.ControlShape,
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CampusSquircleIconTile(
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        size = 36.dp,
                        iconSize = 18.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Grade $formattedSemester · $resolvedCourse",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$resolvedCoursesLabel · $resolvedSlotsLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Bloco 1: Enviar minha grade (3 tiles tonais vinho suaves iguais)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Enviar minha grade",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ShareGradeActionTile(
                        label = "QR Code",
                        icon = Icons.Outlined.QrCode2,
                        isTonal = true,
                        isLoading = false,
                        enabled = !isExportingGrade,
                        accentTint = accentTint,
                        minHeight = tileMinHeight,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenMyQrCode()
                        }
                    )
                    ShareGradeActionTile(
                        label = "Arquivo",
                        icon = Icons.Outlined.Share,
                        isTonal = true,
                        isLoading = isExportingGrade,
                        enabled = !isExportingGrade,
                        accentTint = accentTint,
                        minHeight = tileMinHeight,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (isExportingGrade) return@ShareGradeActionTile
                            coroutineScope.launch {
                                isExportingGrade = true
                                val shareUriResult = try {
                                    runCatching {
                                        val payload = pendingExportJson.ifBlank {
                                            withContext(Dispatchers.IO) {
                                                repository.exportMyGradeBundleJson(effectiveSemester)
                                            }
                                        }
                                        withContext(Dispatchers.IO) {
                                            GradeExportStorage.createShareableFileUri(
                                                context = context,
                                                filename = pendingSuggestedFilename,
                                                jsonPayload = payload
                                            )
                                        }
                                    }
                                } finally {
                                    isExportingGrade = false
                                }
                                shareUriResult.onSuccess { shareUri ->
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/octet-stream"
                                        putExtra(Intent.EXTRA_SUBJECT, pendingSuggestedFilename)
                                        putExtra(Intent.EXTRA_STREAM, shareUri)
                                        clipData = ClipData.newRawUri(pendingSuggestedFilename, shareUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    val chooser = Intent.createChooser(
                                        sendIntent,
                                        "Enviar arquivo da grade"
                                    ).apply {
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching {
                                        context.startActivity(chooser)
                                    }.onSuccess {
                                        onDismiss()
                                        onFeedback("Arquivo da grade pronto para envio!")
                                    }.onFailure { err ->
                                        onDismiss()
                                        onFeedback(
                                            err.message
                                                ?: "Não foi possível abrir o compartilhamento do arquivo."
                                        )
                                    }
                                }.onFailure { err ->
                                    onDismiss()
                                    onFeedback(
                                        err.message
                                            ?: "Erro ao preparar o arquivo da grade para envio."
                                    )
                                }
                            }
                        }
                    )
                    ShareGradeActionTile(
                        label = "Copiar",
                        icon = Icons.Outlined.ContentCopy,
                        isTonal = true,
                        isLoading = false,
                        enabled = !isExportingGrade,
                        accentTint = accentTint,
                        minHeight = tileMinHeight,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val payload = pendingExportJson.ifBlank {
                                repository.exportMyGradeBundleJson(effectiveSemester)
                            }
                            val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("Código de backup da grade", payload)
                            )
                            onDismiss()
                            onFeedback("Código de backup copiado para a área de transferência!")
                        }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

            // Bloco 2: Importar de amigo (3 tiles outline limpos iguais)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Importar de amigo",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ShareGradeActionTile(
                        label = "Ler QR",
                        icon = Icons.Outlined.QrCodeScanner,
                        isTonal = false,
                        isLoading = false,
                        enabled = !isExportingGrade,
                        accentTint = accentTint,
                        minHeight = tileMinHeight,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenQrScanner()
                        }
                    )
                    ShareGradeActionTile(
                        label = "Arquivo",
                        icon = Icons.Outlined.Folder,
                        isTonal = false,
                        isLoading = false,
                        enabled = !isExportingGrade,
                        accentTint = accentTint,
                        minHeight = tileMinHeight,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onImportFile()
                        }
                    )
                    ShareGradeActionTile(
                        label = "Colar",
                        icon = Icons.Outlined.ContentPaste,
                        isTonal = false,
                        isLoading = false,
                        enabled = !isExportingGrade,
                        accentTint = accentTint,
                        minHeight = tileMinHeight,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenImportTextDialog()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareGradeActionTile(
    label: String,
    icon: ImageVector,
    isTonal: Boolean,
    isLoading: Boolean,
    enabled: Boolean,
    accentTint: Color,
    minHeight: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val containerColor = if (isTonal) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (isTonal) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val contentTint = if (isTonal) accentTint else MaterialTheme.colorScheme.onSurface

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = minHeight),
        shape = CampusRadius.ControlShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = contentTint
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentTint,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ImportFriendGradeDialog(
    repository: CampusCoreRepository,
    isDark: Boolean,
    minTouchTarget: Dp,
    onDismiss: () -> Unit,
    onImported: (FriendScheduleInfo) -> Unit
) {
    val context = LocalContext.current
    var friendNameInput by rememberSaveable { mutableStateOf("") }
    var friendJsonInput by rememberSaveable { mutableStateOf("") }
    var importFriendError by rememberSaveable { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        SyncDialogSystemBars()
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 620.dp)
                .imePadding()
                .heightIn(max = 520.dp),
            shape = RoundedCornerShape(CampusCardRadius),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            shadowElevation = campusCardElevation(4.dp),
            border = campusCardBorder()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Colar texto da grade",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Cole o texto compartilhado de um amigo (nome, curso e foto são lidos automaticamente) ou informe o nome manualmente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = friendNameInput,
                    onValueChange = {
                        friendNameInput = it
                        importFriendError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nome do amigo (opcional para .ufopgrade)") },
                    placeholder = { Text("Ex.: Lucas Mendes") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val pasted = clipboard?.primaryClip
                                ?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)
                                ?.coerceToText(context)
                                ?.toString()
                                ?.trim()
                                .orEmpty()
                            if (pasted.isNotEmpty()) {
                                friendJsonInput = pasted
                                importFriendError = null
                            } else {
                                importFriendError = "A área de transferência está vazia."
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = minTouchTarget),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Colar texto",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            friendJsonInput = ""
                            importFriendError = null
                        },
                        enabled = friendJsonInput.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = minTouchTarget),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Limpar",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                OutlinedTextField(
                    value = friendJsonInput,
                    onValueChange = {
                        friendJsonInput = it
                        importFriendError = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 210.dp),
                    label = { Text("Conteúdo .ufopgrade, JSON ou QR") },
                    placeholder = { Text("{\"format\":\"ufopgrade-v1\",\"friendName\":\"...\"} ou UFOPG1:...") },
                    minLines = 6,
                    maxLines = 10,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    shape = RoundedCornerShape(16.dp)
                )

                if (friendJsonInput.isNotBlank()) {
                    val trimmedPayload = friendJsonInput.trim()
                    val looksLikeJson = trimmedPayload.startsWith("{") && trimmedPayload.endsWith("}")
                    val looksLikeQrCode = trimmedPayload.startsWith(UfopGradeCodec.QR_PREFIX)
                    val recognizedFormat = looksLikeJson || looksLikeQrCode
                    val statusColor = if (recognizedFormat) {
                        accessibleTextColor(StatusAttendingGreen, isDark)
                    } else {
                        campusAccentTextColor()
                    }
                    val statusText = when {
                        looksLikeQrCode ->
                            "Código QR UFOP detectado (${friendJsonInput.length} caracteres)"
                        looksLikeJson ->
                            "Conteúdo carregado (${friendJsonInput.length} caracteres · formato JSON detectado)"
                        else ->
                            "Conteúdo carregado (${friendJsonInput.length} caracteres · confira se o JSON ou código QR está completo)"
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = statusColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor
                            )
                        }
                    }
                }

                if (importFriendError != null) {
                    Text(
                        text = importFriendError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = accessibleTextColor(StatusAbsentRed, isDark),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = minTouchTarget)
                    ) {
                        Text(
                            text = "Cancelar",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val cleanName = friendNameInput.trim()
                            val cleanJson = friendJsonInput.trim()
                            if (cleanJson.isEmpty()) {
                                importFriendError = "Cole o texto ou código QR da grade compartilhada."
                            } else {
                                runCatching {
                                    val payloadToImport = UfopGradeCodec.parseAndValidatePreview(
                                        rawText = cleanJson,
                                        sourceLabel = "Texto colado"
                                    ).fold(
                                        onSuccess = { preview -> preview.rawJsonPayload },
                                        onFailure = { err ->
                                            if (cleanJson.startsWith(UfopGradeCodec.QR_PREFIX)) {
                                                throw err
                                            }
                                            cleanJson
                                        }
                                    )
                                    repository.importFriendScheduleJson(
                                        friendName = cleanName,
                                        jsonPayload = payloadToImport
                                    )
                                }.onSuccess { imported ->
                                    onImported(imported)
                                    onDismiss()
                                }.onFailure { err ->
                                    importFriendError = err.message
                                        ?: "Não foi possível importar o texto informado."
                                }
                            }
                        },
                        modifier = Modifier.defaultMinSize(minHeight = minTouchTarget),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = "Importar",
                            maxLines = 1,
                            softWrap = false,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
