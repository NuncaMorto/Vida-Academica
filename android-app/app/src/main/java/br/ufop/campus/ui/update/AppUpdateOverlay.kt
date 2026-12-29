package br.ufop.campus.ui.update

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.ufop.campus.BuildConfig
import br.ufop.campus.core.update.AppUpdateManager
import br.ufop.campus.core.update.AppUpdateReleaseInfo
import br.ufop.campus.core.update.AppUpdateUiState
import br.ufop.campus.ui.designsystem.CampusMotion
import br.ufop.campus.ui.designsystem.CampusRadius
import br.ufop.campus.ui.designsystem.CampusSpacing
import br.ufop.campus.ui.theme.LocalCampusAccessibility
import br.ufop.campus.ui.theme.campusAccentTextColor
import br.ufop.campus.ui.theme.campusCardBorder
import br.ufop.campus.ui.theme.tabularNums
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
private fun updaterMinTouchTarget() =
    if (LocalCampusAccessibility.current.settings.largeTouchTargets) 56.dp else 48.dp

/**
 * Pop-up flutuante estilo notificação heads-up no topo da tela quando há atualização disponível,
 * download/verificação em segundo plano ou pacote pronto para instalar.
 */
@Composable
fun InAppUpdateBanner(
    state: AppUpdateUiState,
    onOpenDetails: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    reduceMotion: Boolean = false
) {
    val minTouch = updaterMinTouchTarget()
    val accentText = campusAccentTextColor()
    val canShowState = state.isTopPopupVisible
    val stateKey = state.availableTagName ?: state::class.simpleName.orEmpty()
    var armed by remember(stateKey) { mutableStateOf(false) }

    LaunchedEffect(stateKey, canShowState, visible) {
        if (visible && canShowState) {
            if (!reduceMotion && state is AppUpdateUiState.Available) {
                delay(280L)
            }
            armed = true
        } else {
            armed = false
        }
    }

    val enterTransition = if (reduceMotion) {
        EnterTransition.None
    } else {
        slideInVertically(
            initialOffsetY = { -it - (it / 3) },
            animationSpec = spring(
                dampingRatio = 0.80f,
                stiffness = Spring.StiffnessMediumLow
            )
        ) + fadeIn(animationSpec = tween(220))
    }

    val exitTransition = if (reduceMotion) {
        ExitTransition.None
    } else {
        slideOutVertically(
            targetOffsetY = { -it - (it / 3) },
            animationSpec = tween(190)
        ) + fadeOut(animationSpec = tween(160))
    }

    val dismissThresholdPx = with(LocalDensity.current) { 32.dp.toPx() }
    val dragOffsetY = remember(stateKey) { Animatable(0f) }
    val dragScope = rememberCoroutineScope()

    AnimatedVisibility(
        visible = visible && canShowState && armed,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier
    ) {
        when (state) {
            is AppUpdateUiState.Available -> {
                val pillTitle = if (state.info.isPrerelease) {
                    "NOVA ATUALIZAÇÃO BETA · ${state.info.tagName}"
                } else {
                    "NOVA VERSÃO · ${state.info.tagName}"
                }

                Surface(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationY = dragOffsetY.value.coerceAtMost(0f)
                        }
                        .pointerInput(state.info.tagName, reduceMotion) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffsetY.value < -dismissThresholdPx) {
                                        dragScope.launch { dragOffsetY.snapTo(0f) }
                                        onDismissBanner()
                                    } else {
                                        dragScope.launch {
                                            dragOffsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = CampusMotion.spatialSnappy(reduceMotion)
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    dragScope.launch {
                                        dragOffsetY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = CampusMotion.spatialSnappy(reduceMotion)
                                        )
                                    }
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    val next = (dragOffsetY.value + dragAmount).coerceIn(-dismissThresholdPx * 3f, 0f)
                                    dragScope.launch { dragOffsetY.snapTo(next) }
                                }
                            )
                        }
                        .clip(CampusRadius.CardShape)
                        .clickable(
                            onClickLabel = "Ver detalhes e baixar atualização ${state.info.tagName}",
                            onClick = onOpenDetails
                        ),
                    shape = CampusRadius.CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = campusCardBorder(strokeWidth = 2.dp),
                    shadowElevation = 8.dp,
                    tonalElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SystemUpdate,
                                    contentDescription = null,
                                    tint = accentText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = pillTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accentText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Atualização ${state.info.tagName} disponível",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME} → ${state.info.tagName} · Seus dados são preservados",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = onDismissBanner,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = minTouch, minHeight = minTouch)
                                    .semantics { contentDescription = "Dispensar aviso de atualização" }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Fechar",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(start = 54.dp)
                                    .width(34.dp)
                                    .height(3.5.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                            )

                            Button(
                                onClick = onOpenDetails,
                                shape = CampusRadius.ControlShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 38.dp)
                            ) {
                                Text(
                                    text = "Atualizar agora",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            is AppUpdateUiState.Downloading -> {
                val pct = (state.progress * 100f).toInt().coerceIn(0, 100)
                Surface(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .clip(CampusRadius.CardShape)
                        .clickable(onClick = onOpenDetails),
                    shape = CampusRadius.CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = campusCardBorder(),
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Baixando ${state.info.tagName} em segundo plano...",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (state.totalBytes > 0L) "$pct%" else formatBytes(state.downloadedBytes),
                                style = MaterialTheme.typography.labelMedium.tabularNums(),
                                fontWeight = FontWeight.Bold,
                                color = accentText
                            )
                        }
                        if (state.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { state.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }
            }

            is AppUpdateUiState.Verifying -> {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .clip(CampusRadius.CardShape)
                        .clickable(onClick = onOpenDetails),
                    shape = CampusRadius.CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = campusCardBorder(),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = null,
                            tint = accentText,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Verificando integridade SHA-256 de ${state.info.tagName}...",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            is AppUpdateUiState.NeedsInstallPermission -> {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenDetails),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Autorizar instalação de ${state.info.tagName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Pacote verificado · Toque para concluir a permissão",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = onOpenDetails,
                            modifier = Modifier.heightIn(min = minTouch)
                        ) {
                            Text(
                                text = "Continuar",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            is AppUpdateUiState.ReadyToInstall -> {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenDetails),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Atualização ${state.info.tagName} pronta para instalar",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Verificada (SHA-256) · Toque para abrir o instalador do Android",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onOpenDetails,
                            shape = CampusRadius.ControlShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 38.dp)
                        ) {
                            Text(
                                text = "Instalar",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            else -> Unit
        }
    }
}

/**
 * Diálogo completo de atualização com progresso, checagem SHA-256 e instalação direta.
 */
@Composable
fun AppUpdateDialog(
    state: AppUpdateUiState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val minTouch = updaterMinTouchTarget()
    val accentText = campusAccentTextColor()

    Dialog(
        onDismissRequest = {
            when (state) {
                is AppUpdateUiState.Downloading,
                is AppUpdateUiState.Verifying -> AppUpdateManager.minimizeProgressToBanner()
                else -> onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = CampusRadius.SheetShape,
            color = MaterialTheme.colorScheme.surface,
            border = campusCardBorder(),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(CampusSpacing.Xl)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDownload,
                            contentDescription = null,
                            tint = accentText,
                            modifier = Modifier.size(26.dp)
                        )
                        Column {
                            Text(
                                text = "Atualização do App",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Versão atual: v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (state is AppUpdateUiState.Downloading || state is AppUpdateUiState.Verifying) {
                                AppUpdateManager.minimizeProgressToBanner()
                            } else {
                                onDismiss()
                            }
                        },
                        modifier = Modifier.size(minTouch)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Fechar janela de atualização"
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                when (state) {
                    is AppUpdateUiState.Checking -> {
                        Text(
                            text = "Consultando lançamentos no GitHub...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }

                    is AppUpdateUiState.UpToDate -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = accentText
                            )
                            Text(
                                text = "Você já está na versão mais recente disponível (v${BuildConfig.VERSION_NAME}).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch),
                            shape = CampusRadius.ControlShape
                        ) {
                            Text("Fechar", fontWeight = FontWeight.Bold)
                        }
                    }

                    is AppUpdateUiState.Available -> {
                        ReleaseMetadataHeader(info = state.info)
                        SecurityPreservationNote()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { AppUpdateManager.dismissBannerForCurrentRelease(context) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = minTouch),
                                shape = CampusRadius.ControlShape,
                                border = campusCardBorder()
                            ) {
                                Text("Mais tarde", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    AppUpdateManager.startBackgroundDownloadAndInstall(context, state.info)
                                },
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = minTouch),
                                shape = CampusRadius.ControlShape
                            ) {
                                Text("Baixar e instalar", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    is AppUpdateUiState.Downloading -> {
                        ReleaseMetadataHeader(info = state.info)
                        val pct = (state.progress * 100f).toInt().coerceIn(0, 100)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Baixando pacote seguro...",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (state.totalBytes > 0L) {
                                        "$pct% (${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)})"
                                    } else {
                                        formatBytes(state.downloadedBytes)
                                    },
                                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                                    color = accentText,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (state.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { state.progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { AppUpdateManager.minimizeProgressToBanner() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch),
                            shape = CampusRadius.ControlShape,
                            border = campusCardBorder()
                        ) {
                            Text("Continuar usando o app em segundo plano")
                        }
                    }

                    is AppUpdateUiState.Verifying -> {
                        Text(
                            text = "Validando assinatura e checksum SHA-256 de ${state.info.apkName}...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }

                    is AppUpdateUiState.NeedsInstallPermission -> {
                        Text(
                            text = "Falta apenas autorizar \"Instalar apps desconhecidos\" para o Vida Acadêmica instalar a atualização ${state.info.tagName} diretamente.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        SecurityPreservationNote()
                        Button(
                            onClick = { AppUpdateManager.openUnknownSourcesSettings(context) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch),
                            shape = CampusRadius.ControlShape
                        ) {
                            Text("Autorizar instalação nas Configurações", fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val file = File(state.apkFilePath)
                                    if (file.isFile) {
                                        AppUpdateManager.openInstallFallbackViaFileProvider(context, file)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = minTouch),
                                shape = CampusRadius.ControlShape,
                                border = campusCardBorder()
                            ) {
                                Text("Abrir instalador")
                            }
                            Button(
                                onClick = { AppUpdateManager.retryInstallIfPermitted(context) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = minTouch),
                                shape = CampusRadius.ControlShape
                            ) {
                                Text("Já autorizei")
                            }
                        }
                    }

                    is AppUpdateUiState.ReadyToInstall -> {
                        ReleaseMetadataHeader(info = state.info)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .padding(top = 1.dp)
                                )
                                Text(
                                    text = "Pacote verificado via SHA-256. Toque em Atualizar na tela do Android, aguarde concluir e depois toque em Abrir — seus dados continuam intactos.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        Button(
                            onClick = { AppUpdateManager.installDownloadedApkWithSystemUi(context) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch),
                            shape = CampusRadius.ControlShape
                        ) {
                            Text("Abrir instalador do Android", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { AppUpdateManager.installDownloadedApkWithPackageInstallerSession(context) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch),
                            shape = CampusRadius.ControlShape,
                            border = campusCardBorder()
                        ) {
                            Text("Usar modo alternativo (sessão)")
                        }
                    }

                    is AppUpdateUiState.Installing -> {
                        Text(
                            text = "Instalando ${state.info.tagName}...\nConfirme a tela do Android para atualizar mantendo todos os seus dados.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        OutlinedButton(
                            onClick = { AppUpdateManager.installDownloadedApkWithSystemUi(context) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minTouch),
                            shape = CampusRadius.ControlShape,
                            border = campusCardBorder()
                        ) {
                            Text("Abrir instalador do Android")
                        }
                    }

                    is AppUpdateUiState.Error -> {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (AppUpdateManager.hasPendingVerifiedApk(context)) {
                            OutlinedButton(
                                onClick = { AppUpdateManager.installDownloadedApkWithSystemUi(context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = minTouch),
                                shape = CampusRadius.ControlShape,
                                border = campusCardBorder()
                            ) {
                                Text("Abrir instalador", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = minTouch),
                                shape = CampusRadius.ControlShape,
                                border = campusCardBorder()
                            ) {
                                Text("Fechar")
                            }
                            Button(
                                onClick = { AppUpdateManager.retryFromError(context) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = minTouch),
                                shape = CampusRadius.ControlShape
                            ) {
                                Text("Tentar novamente", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    is AppUpdateUiState.Idle -> Unit
                }
            }
        }
    }
}

@Composable
private fun ReleaseMetadataHeader(info: AppUpdateReleaseInfo) {
    val accentText = campusAccentTextColor()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = info.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            ) {
                Text(
                    text = if (info.isPrerelease) "BETA · ${info.tagName}" else info.tagName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        if (info.apkSizeBytes > 0L) {
            Text(
                text = "Pacote: ${info.apkName} (${formatBytes(info.apkSizeBytes)})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (info.releaseNotes.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 170.dp),
                shape = CampusRadius.ControlShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = campusCardBorder()
            ) {
                Text(
                    text = info.releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState())
                )
            }
        }
    }
}

@Composable
private fun SecurityPreservationNote() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CampusRadius.ControlShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = campusCardBorder()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Security,
                contentDescription = null,
                tint = campusAccentTextColor(),
                modifier = Modifier
                    .size(18.dp)
                    .padding(top = 1.dp)
            )
            Text(
                text = "Integridade verificada via SHA-256 antes de instalar. Suas disciplinas, faltas, notas e histórico criptografado são preservados durante a atualização.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.forLanguageTag("pt-BR"), "%.1f MB", mb)
}
