package br.ufop.campus.ui.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.ufop.campus.BuildConfig
import br.ufop.campus.core.diagnostics.CrashDiagnosticsStore
import br.ufop.campus.ui.designsystem.CampusGroupedList
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSquircleIconTile
import br.ufop.campus.ui.theme.CampusCardRadius
import br.ufop.campus.ui.theme.LocalCampusThemeController
import br.ufop.campus.ui.theme.StatusAbsentRed
import br.ufop.campus.ui.theme.accessibleTextColor
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.campusCardElevation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun FeedbackSupportCard(
    campusLabel: String,
    onOpenFaq: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalCampusThemeController.current.isDark
    val minTouchTarget = campusMinTouchTarget()
    val ctaHeight = maxOf(52.dp, minTouchTarget)
    val accessibleAccent = accessibleTextColor(MaterialTheme.colorScheme.primary, isDark, MaterialTheme.colorScheme.surface)

    var selectedCategory by rememberSaveable { mutableStateOf("Bug / Erro") }
    var senderName by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var includeAppVersion by rememberSaveable { mutableStateOf(true) }
    var showOptionalAttachments by rememberSaveable { mutableStateOf(false) }
    var hasUserToggledAttachments by rememberSaveable { mutableStateOf(false) }
    val screenshots = remember { mutableStateListOf<Uri>() }
    var isSendingFeedback by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var pendingFeedbackCount by remember { mutableIntStateOf(0) }
    var includeDiagnosticLog by rememberSaveable { mutableStateOf(false) }
    var showDiagnosticPreview by rememberSaveable { mutableStateOf(false) }
    var recentDiagnosticCount by remember { mutableIntStateOf(0) }
    var recentDiagnosticPreview by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val (pendingCount, diagCount, diagPreview) = withContext(Dispatchers.IO) {
            Triple(
                getPendingFeedbackCount(context),
                CrashDiagnosticsStore.getRecentNonFatalCount(context),
                CrashDiagnosticsStore.buildRecentDiagnosticsBundleText(context)
            )
        }
        pendingFeedbackCount = pendingCount
        recentDiagnosticCount = diagCount
        recentDiagnosticPreview = diagPreview
        if (diagCount > 0 && !hasUserToggledAttachments) {
            showOptionalAttachments = true
        }
    }

    val screenshotPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult
        val room = FEEDBACK_MAX_SCREENSHOTS - screenshots.size
        uris.filter { it !in screenshots }.take(room.coerceAtLeast(0)).forEach { screenshots.add(it) }
        if (uris.size > room) {
            statusIsError = false
            statusMessage = "Máximo de $FEEDBACK_MAX_SCREENSHOTS prints por feedback."
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Encontrou algum erro ou quer sugerir uma melhoria? Escolha um canal ou envie sua mensagem abaixo.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Card 1: Canais agrupados com squircles 12.dp (Figma 9:9)
        CampusGroupedList(itemCount = 3) { index ->
            when (index) {
                0 -> FeedbackChannelRow(
                    icon = Icons.Outlined.BugReport,
                    title = "Reportar um problema",
                    subtitle = "Erros de sincronização, notas ou horários",
                    selected = selectedCategory == "Bug / Erro",
                    isActionLink = false,
                    onClick = { selectedCategory = "Bug / Erro" }
                )
                1 -> FeedbackChannelRow(
                    icon = Icons.Outlined.Lightbulb,
                    title = "Sugerir uma melhoria",
                    subtitle = "Novas funções ou ajustes na rotina acadêmica",
                    selected = selectedCategory == "Sugestão",
                    isActionLink = false,
                    onClick = { selectedCategory = "Sugestão" }
                )
                else -> FeedbackChannelRow(
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    title = "Perguntas frequentes",
                    subtitle = "Dúvidas sobre Minha UFOP, offline e avisos",
                    selected = false,
                    isActionLink = true,
                    onClick = { onOpenFaq?.invoke() }
                )
            }
        }

        // Card 2: Sua mensagem + switch versão + anexos opcionais colapsáveis (Figma 9:9)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CampusRadius.CardShape,
            color = MaterialTheme.colorScheme.surface,
            border = campusCardBorder(),
            shadowElevation = campusCardElevation(1.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Sua mensagem",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text("Descreva o que aconteceu e em qual tela você estava...")
                    },
                    minLines = 4,
                    maxLines = 8,
                    shape = CampusRadius.InputShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minTouchTarget),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Anexar versão do app (${BuildConfig.VERSION_NAME})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = includeAppVersion,
                        onCheckedChange = { includeAppVersion = it },
                        enabled = !isSendingFeedback,
                        colors = campusSwitchColors()
                    )
                }

                // Anexos opcionais discretos e colapsáveis (prints, nome, log técnico)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                val attachmentsSummary = buildList {
                    if (screenshots.isNotEmpty()) {
                        add(if (screenshots.size == 1) "1 print" else "${screenshots.size} prints")
                    }
                    if (includeDiagnosticLog) {
                        add("log técnico")
                    } else if (recentDiagnosticCount > 0) {
                        add(if (recentDiagnosticCount == 1) "1 erro recente" else "$recentDiagnosticCount erros recentes")
                    }
                    if (senderName.isNotBlank()) add("nome")
                }.joinToString(" · ")

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minTouchTarget)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            hasUserToggledAttachments = true
                            showOptionalAttachments = !showOptionalAttachments
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (attachmentsSummary.isNotBlank()) {
                            "Anexos opcionais ($attachmentsSummary)"
                        } else {
                            "Anexar prints, nome ou diagnóstico"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showOptionalAttachments) {
                            Icons.Outlined.ExpandLess
                        } else {
                            Icons.Outlined.ExpandMore
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                CampusAnimatedVisibility(visible = showOptionalAttachments) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = senderName,
                            onValueChange = { senderName = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Seu nome (opcional)") },
                            singleLine = true,
                            shape = CampusRadius.InputShape
                        )

                        OutlinedButton(
                            onClick = { screenshotPickerLauncher.launch("image/*") },
                            enabled = !isSendingFeedback && screenshots.size < FEEDBACK_MAX_SCREENSHOTS,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouchTarget),
                            shape = CampusRadius.InputShape,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = accessibleAccent
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddPhotoAlternate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Anexar prints (até 3)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        if (screenshots.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                screenshots.toList().forEach { uri ->
                                    FeedbackScreenshotThumbnail(
                                        uri = uri,
                                        enabled = !isSendingFeedback,
                                        onRemove = { screenshots.remove(uri) }
                                    )
                                }
                            }
                        }

                        if (recentDiagnosticPreview != null) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = CampusRadius.InputShape,
                                color = MaterialTheme.colorScheme.background,
                                border = campusCardBorder()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = minTouchTarget),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Anexar log técnico recente",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (recentDiagnosticCount > 0) {
                                                    if (recentDiagnosticCount == 1) {
                                                        "1 erro recente, sem dados pessoais."
                                                    } else {
                                                        "$recentDiagnosticCount erros recentes, sem dados pessoais."
                                                    }
                                                } else {
                                                    "Apenas modelo, versão e eventos genéricos."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = includeDiagnosticLog,
                                            onCheckedChange = { includeDiagnosticLog = it },
                                            enabled = !isSendingFeedback,
                                            colors = campusSwitchColors()
                                        )
                                    }

                                    if (includeDiagnosticLog) {
                                        Surface(
                                            onClick = { showDiagnosticPreview = !showDiagnosticPreview },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = if (showDiagnosticPreview) "Ocultar prévia" else "Ver o que será anexado",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = accessibleAccent
                                                )
                                                Icon(
                                                    imageVector = if (showDiagnosticPreview) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                                    contentDescription = null,
                                                    tint = accessibleAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        if (showDiagnosticPreview) {
                                            Text(
                                                text = recentDiagnosticPreview.orEmpty(),
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 14,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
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

        // CTA principal largura total square redondo 16.dp (Figma 9:9)
        Button(
            onClick = {
                isSendingFeedback = true
                statusMessage = null
                val picked = screenshots.toList()
                val attachLog = includeDiagnosticLog && recentDiagnosticPreview != null
                scope.launch {
                    val result = sendFeedback(
                        context = context,
                        category = selectedCategory,
                        message = message,
                        senderName = senderName,
                        campusLabel = campusLabel,
                        screenshotUris = picked,
                        includeRecentDiagnosticLog = attachLog,
                        includeAppVersion = includeAppVersion
                    )
                    isSendingFeedback = false
                    statusIsError = result.isError
                    statusMessage = result.statusMessage
                    if (result.sentImmediately || result.queuedOffline) {
                        message = ""
                        screenshots.clear()
                        includeDiagnosticLog = false
                        showDiagnosticPreview = false
                    }
                    pendingFeedbackCount = withContext(Dispatchers.IO) { getPendingFeedbackCount(context) }
                }
            },
            enabled = !isSendingFeedback && message.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ctaHeight),
            shape = CampusRadius.ControlShape
        ) {
            if (isSendingFeedback) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Enviando...",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    text = "Enviar feedback",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (pendingFeedbackCount > 0) {
            OutlinedButton(
                onClick = {
                    isSendingFeedback = true
                    statusMessage = null
                    scope.launch {
                        val result = retryPendingFeedback(context)
                        isSendingFeedback = false
                        statusIsError = false
                        statusMessage = result.statusMessage
                        pendingFeedbackCount = withContext(Dispatchers.IO) { getPendingFeedbackCount(context) }
                    }
                },
                enabled = !isSendingFeedback,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minTouchTarget),
                shape = CampusRadius.ControlShape
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Reenviar pendentes ($pendingFeedbackCount)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun FeedbackChannelRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    isActionLink: Boolean,
    onClick: () -> Unit
) {
    val minTouchTarget = campusMinTouchTarget()
    val reduceMotion = LocalCampusAccessibility.current.settings.reduceMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val tileScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.94f else 1f,
        animationSpec = CampusMotion.pressSpring(reduceMotion),
        label = "FeedbackChannelTileScale"
    )
    val tileBg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "FeedbackChannelTileBg"
    )
    val tileFg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else campusAccentTextColor(),
        animationSpec = CampusMotion.fastTween(reduceMotion),
        label = "FeedbackChannelTileFg"
    )
    val showCheck = selected && !isActionLink

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minTouchTarget)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CampusSquircleIconTile(
            icon = icon,
            size = 40.dp,
            iconSize = 20.dp,
            selected = selected,
            containerColor = tileBg,
            contentColor = tileFg,
            modifier = Modifier.graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        AnimatedContent(
            targetState = showCheck,
            transitionSpec = { CampusMotion.iconPopTransform(reduceMotion) },
            label = "FeedbackChannelTrailingIcon"
        ) { checked ->
            Icon(
                imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = if (checked) campusAccentTextColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
@Composable
private fun FeedbackScreenshotThumbnail(
    uri: Uri,
    enabled: Boolean,
    onRemove: () -> Unit
) {
    val minTouchTarget = campusMinTouchTarget()
    val thumbnail = rememberUriThumbnail(uri, maxSidePx = 160)
    Box(modifier = Modifier.size(width = 104.dp, height = 108.dp)) {
        Surface(
            modifier = Modifier
                .size(88.dp)
                .align(Alignment.BottomStart),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail,
                    contentDescription = "Print anexado",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
        }
        IconButton(
            onClick = onRemove,
            enabled = enabled,
            modifier = Modifier
                .size(minTouchTarget)
                .align(Alignment.TopEnd)
        ) {
            Surface(
                modifier = Modifier.size(28.dp),
                shape = CircleShape,
                color = StatusAbsentRed,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remover print anexado",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
